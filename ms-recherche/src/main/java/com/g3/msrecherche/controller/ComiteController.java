package com.g3.msrecherche.controller;

import com.g3.msrecherche.dto.comite.DecisionRequest;
import com.g3.msrecherche.dto.comite.DecisionResponse;
import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.entity.Chercheur;
import com.g3.msrecherche.entity.StatutProjet;
import com.g3.msrecherche.exception.ResourceNotFoundException;
import com.g3.msrecherche.service.ComiteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Espace Comité — Responsable : Personne 2.
 * Endpoints :
 *   GET   /api/v1/recherche/comite/demandes        liste des demandes
 *   GET   /api/v1/recherche/comite/demandes/{id}   détails d'une demande (SOUMIS → EN_EVALUATION)
 *   PATCH /api/v1/recherche/projects/{id}/decision enregistrer la décision du comité
 */
@RestController
@RequestMapping("/api/v1/recherche")
@PreAuthorize("hasRole('COMITE_RECHERCHE')")
@Tag(name = "Comité", description = "Examen des projets de recherche par le comité")
public class ComiteController {

    private final ComiteService service;

    public ComiteController(ComiteService service) {
        this.service = service;
    }

    @GetMapping("/comite/demandes")
    @Operation(summary = "Lister les demandes",
            description = "Projets triés du plus ancien au plus récent. Sans filtre : tous les statuts. "
                    + "Plusieurs statuts possibles : ?statut=SOUMIS&statut=EN_EVALUATION")
    public List<DemandeResumeResponse> listerDemandes(
            @Parameter(description = "Filtre facultatif sur le statut (répétable)")
            @RequestParam(name = "statut", required = false) List<StatutProjet> statuts) {
        return service.listerDemandes(statuts);
    }

    @GetMapping("/comite/demandes/{id}")
    @Operation(summary = "Consulter le détail d'une demande",
            description = "Informations du projet, périmètre et historique des décisions. "
                    + "Attention : ouvrir un projet SOUMIS le fait passer à EN_EVALUATION "
                    + "(une seule fois ; les autres statuts ne changent pas).")
    @ApiResponse(responseCode = "200", description = "Détail de la demande")
    @ApiResponse(responseCode = "404", description = "Projet introuvable")
    public DemandeDetailResponse getDemande(@PathVariable Long id) {
        return service.getDemande(id);
    }

    @GetMapping("/comite/demandes/{id}/justificatif")
    @Operation(summary = "Télécharger le justificatif de diplôme du chercheur",
            description = "Fichier (PDF, JPEG ou PNG) déposé par le chercheur à l'origine de la demande.")
    @ApiResponse(responseCode = "200", description = "Fichier du justificatif")
    @ApiResponse(responseCode = "404", description = "Projet, profil ou justificatif introuvable")
    public ResponseEntity<Resource> telechargerJustificatif(@PathVariable Long id) {
        Chercheur chercheur = service.getChercheurAvecJustificatif(id);
        FileSystemResource fichier = new FileSystemResource(chercheur.getJustificatifChemin());
        if (!fichier.exists()) {
            throw new ResourceNotFoundException("Le fichier du justificatif est introuvable");
        }
        String nom = chercheur.getJustificatifNom() != null ? chercheur.getJustificatifNom() : fichier.getFilename();
        MediaType type = MediaTypeFactory.getMediaType(nom).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(nom, StandardCharsets.UTF_8).build().toString())
                .body(fichier);
    }

    @PatchMapping("/projects/{id}/decision")
    @Operation(summary = "Enregistrer la décision du comité",
            description = "Accepte ou refuse un projet SOUMIS ou EN_EVALUATION. Commentaire obligatoire en cas de refus. "
                    + "Le membre du comité est celui du jeton JWT.")
    @ApiResponse(responseCode = "200", description = "Décision enregistrée, statut du projet mis à jour")
    @ApiResponse(responseCode = "400", description = "Corps invalide (décision manquante, refus sans commentaire...)")
    @ApiResponse(responseCode = "404", description = "Projet introuvable")
    @ApiResponse(responseCode = "409", description = "Projet déjà décidé")
    public DecisionResponse enregistrerDecision(@PathVariable Long id,
                                                @Valid @RequestBody DecisionRequest request,
                                                Authentication authentication) {
        return service.enregistrerDecision(id, request, authentication.getName());
    }
}
