# Frontend du service IA complications

Interface React autonome destinée au médecin pour saisir des variables cliniques et consulter une estimation produite par le backend `ms-ia-complications`.

## Services à démarrer

Pour tester le parcours complet en local, il faut démarrer ces composants :

1. **Registre de services** (`service-registry`, port `8761`), pour que l’INS puisse s’y enregistrer.
2. **MySQL de l’INS** (`ms-identite-ins/docker-compose.yml`, port local `3307` dans les commandes ci-dessous).
3. **Service d’identité INS** (`ms-identite-ins`, port `8001`), lancé en profil `dev`.
4. **Backend IA** (`ms-ia-complications`, port `8008`). Docker Compose démarre aussi sa dépendance `data-hub-postgres`.
5. **Frontend React** (Vite, port `5180`).

La gateway n’est pas nécessaire : Vite relaie les appels API directement vers le backend IA. Il faut Docker Desktop, JDK 21, Node.js avec npm, et un compte de test médecin existant dans l’INS.

## Démarrage sous Windows (PowerShell)

### 1. Démarrer le registre de services

Dans un premier terminal PowerShell, depuis la racine du dépôt :

```powershell
Set-Location C:\S5\Health-Data-Hub
docker compose up -d service-registry
```

### 2. Démarrer MySQL pour l’INS

Dans un premier terminal :

```powershell
Set-Location C:\S5\Health-Data-Hub\ms-identite-ins
$env:MYSQL_HOST_PORT = "3307"
docker compose up -d mysql
```

Si le port `3306` est libre, tu peux omettre la ligne `$env:MYSQL_HOST_PORT = "3307"` et utiliser `3306` dans `DB_URL` à l’étape suivante.

### 3. Démarrer le service INS

Dans un deuxième terminal PowerShell, garder cette fenêtre ouverte :

```powershell
Set-Location C:\S5\Health-Data-Hub\ms-identite-ins
$env:DB_URL = "jdbc:mysql://localhost:3307/identity_db?preserveInstants=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Attendre que Spring Boot soit démarré sur le port `8001`. En profil `dev` sans SMTP, le code OTP de connexion apparaît dans les logs de cette fenêtre.

### 4. Démarrer le backend IA et sa dépendance

Dans un troisième terminal PowerShell, depuis la racine du dépôt :

```powershell
Set-Location C:\S5\Health-Data-Hub
$env:DATA_HUB_IDENTITY_ISSUER = "http://localhost:8001"
$env:IDENTITY_JWK_SET_URI = "http://host.docker.internal:8001/oauth2/jwks"
$env:JWT_AUDIENCE = "platform-api"
docker compose up -d ms-ia-complications
Invoke-RestMethod "http://localhost:8008/health"
```

La réponse de santé doit indiquer `UP`. La commande démarre également `data-hub-postgres`, requis par la configuration Compose du backend IA. Le `service-registry` a été démarré à l’étape 1.

### 5. Démarrer le frontend

Dans un quatrième terminal PowerShell :

```powershell
Set-Location C:\S5\Health-Data-Hub\ms-ia-complications\frontend
npm install
npm run dev
```

Ouvrir [http://localhost:5180](http://localhost:5180).

### 6. Obtenir et utiliser un jeton médecin

Une fois l’INS disponible sur `8001`, ouvrir un cinquième terminal PowerShell et lancer le script :

```powershell
Set-Location C:\S5\Health-Data-Hub
.\ms-ia-complications\frontend\get-dev-token.ps1
```

Le navigateur ouvre la page de connexion INS. Saisir le CIN et l’OTP du compte médecin. Le script capture le retour de connexion, puis copie le jeton d’accès dans le presse-papiers. Coller ce jeton dans le formulaire du frontend IA. Le script utilise le callback local `http://localhost:3000/callback` ; ne pas ouvrir cette adresse manuellement.

### 7. Lancer une évaluation

Renseigner les variables cliniques disponibles et cliquer sur **Lancer l’évaluation**. Le frontend demande automatiquement `model_v1`. Si cette version n’est pas disponible côté backend, il affiche une erreur au lieu de basculer sur une autre version.

## Sécurité et limites

- Le jeton reste en mémoire dans l’interface et est envoyé uniquement dans l’en-tête `Authorization: Bearer …`. Il disparaît au rechargement ou à la déconnexion.
- La validation du jeton et du rôle médecin est effectuée par le backend. Les erreurs `401` et `403` sont affichées dans l’interface.
- Les facteurs affichés expliquent le calcul du modèle ; ils ne prouvent pas une relation de cause à effet.
- Les modèles fournis utilisent actuellement `cible_simulee` pour la démonstration. Les estimations ne sont pas cliniques et ne doivent pas guider une décision de soin.

## Arrêt

- Frontend : `Ctrl+C` dans le terminal Vite.
- Backend IA : depuis la racine, `docker compose stop ms-ia-complications`.
- INS : `Ctrl+C` dans le terminal Spring Boot, puis `docker compose stop mysql` depuis `ms-identite-ins`.
