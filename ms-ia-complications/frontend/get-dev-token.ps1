$ErrorActionPreference = 'Stop'

# Local development helper only. The user completes the INS login/OTP in the browser.
# The authorization code and access token are kept in memory; only the access token is
# copied to the clipboard after the local callback and PKCE checks succeed.
$identity = 'http://localhost:8001'
$redirectUri = 'http://localhost:3000/callback'
$clientId = 'platform-dev-client'
$clientSecret = 'dev-secret'
$callbackPort = 3000

$random = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($random)
$verifier = [Convert]::ToBase64String($random).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$sha = [Security.Cryptography.SHA256]::Create()
$challenge = [Convert]::ToBase64String(
  $sha.ComputeHash([Text.Encoding]::ASCII.GetBytes($verifier))
).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$state = [guid]::NewGuid().ToString('N')

function Send-CallbackResponse {
  param(
    [Parameter(Mandatory = $true)][System.IO.Stream] $Stream,
    [Parameter(Mandatory = $true)][int] $StatusCode,
    [Parameter(Mandatory = $true)][string] $StatusText,
    [Parameter(Mandatory = $true)][string] $Body
  )

  $bodyBytes = [Text.Encoding]::UTF8.GetBytes($Body)
  $headers = "HTTP/1.1 $StatusCode $StatusText`r`nContent-Type: text/html; charset=utf-8`r`nContent-Length: $($bodyBytes.Length)`r`nConnection: close`r`nCache-Control: no-store`r`n`r`n"
  $headerBytes = [Text.Encoding]::ASCII.GetBytes($headers)
  $Stream.Write($headerBytes, 0, $headerBytes.Length)
  $Stream.Write($bodyBytes, 0, $bodyBytes.Length)
  $Stream.Flush()
}

$listener4 = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $callbackPort)
$listener6 = [Net.Sockets.TcpListener]::new([Net.IPAddress]::IPv6Loopback, $callbackPort)
$callbackCode = $null

try {
  $listener4.Start()
  $listener6.Start()

  $authorizeUrl = "$identity/oauth2/authorize?response_type=code&client_id=$clientId&scope=openid%20profile&redirect_uri=$([Uri]::EscapeDataString($redirectUri))&state=$state&code_challenge=$challenge&code_challenge_method=S256"

  Write-Host 'Le navigateur va ouvrir la page de connexion INS.'
  Write-Host 'Saisis le CIN et l’OTP toi-même. En profil dev, l’OTP apparaît dans le terminal INS.'
  Write-Host 'Après la connexion, le callback sera capturé automatiquement ici.'
  Start-Process $authorizeUrl

  $queryValues = $null
  while ($null -eq $queryValues) {
    if ($listener4.Pending()) {
      $client = $listener4.AcceptTcpClient()
    }
    elseif ($listener6.Pending()) {
      $client = $listener6.AcceptTcpClient()
    }
    else {
      Start-Sleep -Milliseconds 100
      continue
    }

    try {
      $stream = $client.GetStream()
      $reader = [System.IO.StreamReader]::new($stream, [Text.Encoding]::ASCII, $false, 1024, $true)
      $requestLine = $reader.ReadLine()
      while ($null -ne ($headerLine = $reader.ReadLine()) -and $headerLine.Length -gt 0) { }

      $requestTarget = ''
      if ($requestLine -match '^GET\s+(\S+)\s+HTTP/') { $requestTarget = $Matches[1] }
      if ($requestTarget -match '^/callback\?(.*)$') {
        $queryString = $Matches[1]
      }
      else {
        Send-CallbackResponse -Stream $stream -StatusCode 404 -StatusText 'Not Found' -Body '<!doctype html><html><body>Callback OAuth en attente.</body></html>'
        continue
      }

      $queryValues = @{}
      foreach ($pair in $queryString.Split('&')) {
        $parts = $pair.Split('=', 2)
        $key = [Uri]::UnescapeDataString($parts[0].Replace('+', ' '))
        $value = if ($parts.Length -gt 1) { [Uri]::UnescapeDataString($parts[1].Replace('+', ' ')) } else { '' }
        $queryValues[$key] = $value
      }

      if ($queryValues['state'] -cne $state) {
        Send-CallbackResponse -Stream $stream -StatusCode 400 -StatusText 'Bad Request' -Body '<!doctype html><html><body>État OAuth invalide. Ferme cette page et relance le script.</body></html>'
        throw 'Le state OAuth du callback ne correspond pas à cette session.'
      }
      if (-not $queryValues['code']) {
        $errorCode = $queryValues['error']
        Send-CallbackResponse -Stream $stream -StatusCode 400 -StatusText 'Bad Request' -Body '<!doctype html><html><body>La connexion n’a pas retourné de code. Relance le script.</body></html>'
        throw "L’INS n’a pas retourné de code OAuth ($errorCode)."
      }

      $callbackCode = $queryValues['code']
      Send-CallbackResponse -Stream $stream -StatusCode 200 -StatusText 'OK' -Body '<!doctype html><html lang="fr"><meta charset="utf-8"><title>Connexion terminée</title><body><h2>Connexion terminée</h2><p>Reviens au terminal PowerShell : le jeton est en cours de copie.</p></body></html>'
    }
    finally {
      if ($null -ne $client) { $client.Close(); $client = $null }
    }
  }
}
finally {
  $listener4.Stop()
  $listener6.Stop()
}

$basic = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${clientId}:${clientSecret}"))
$tokenResponse = Invoke-RestMethod -Method Post -Uri "$identity/oauth2/token" -Headers @{ Authorization = "Basic $basic" } -ContentType 'application/x-www-form-urlencoded' -Body @{
  grant_type = 'authorization_code'
  client_id = $clientId
  code = $callbackCode
  redirect_uri = $redirectUri
  code_verifier = $verifier
}

if (-not $tokenResponse.access_token) { throw 'La réponse INS ne contient pas d’access_token.' }
Set-Clipboard -Value $tokenResponse.access_token
Write-Host "Jeton médecin obtenu et copié dans le presse-papiers (validité annoncée : $($tokenResponse.expires_in) secondes)."
