package com.g3.msrecherche.dto.comite;

import com.g3.msrecherche.dto.chercheur.ChercheurResponse;
import com.g3.msrecherche.dto.perimetre.PerimetreRecherche;
import com.g3.msrecherche.entity.StatutProjet;

import java.time.Instant;
import java.util.List;

/**
 * Détail d'une demande : informations nécessaires à l'évaluation par le comité,
 * avec l'historique des décisions (la plus récente en premier).
 * <p>
 * {@code perimetre} : justification en texte libre ; {@code perimetreStructure} : périmètre appliqué à l'entrepôt
 * si le comité accepte ({@code null} s'il n'est pas renseigné).
 * <p>
 * {@code chercheur} : profil professionnel complet du chercheur ({@code null} s'il n'a pas encore été créé).
 */
public record DemandeDetailResponse(
        Long id,
        String titre,
        String description,
        String objectif,
        String perimetre,
        PerimetreRecherche perimetreStructure,
        String chercheurId,
        ChercheurResponse chercheur,
        StatutProjet statut,
        Instant dateSoumission,
        Instant dateMiseAJour,
        List<DecisionResponse> decisions) {
}
