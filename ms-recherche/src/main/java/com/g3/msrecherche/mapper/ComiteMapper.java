package com.g3.msrecherche.mapper;

import com.g3.msrecherche.dto.chercheur.ChercheurResponse;
import com.g3.msrecherche.dto.comite.DecisionResponse;
import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.dto.perimetre.PerimetreRecherche;
import com.g3.msrecherche.entity.Chercheur;
import com.g3.msrecherche.entity.DecisionComite;
import com.g3.msrecherche.entity.Projet;

import java.util.List;

/** Conversion entités → DTO de l'espace Comité (Personne 2). */
public final class ComiteMapper {

    private ComiteMapper() {
    }

    public static DemandeResumeResponse toResume(Projet projet) {
        return new DemandeResumeResponse(
                projet.getId(),
                projet.getTitre(),
                projet.getChercheurId(),
                projet.getStatut(),
                projet.getDateSoumission());
    }

    /**
     * @param perimetreStructure périmètre structuré du projet, {@code null} s'il n'est pas renseigné
     * @param chercheur          profil professionnel du chercheur, {@code null} s'il n'a pas été créé
     */
    public static DemandeDetailResponse toDetail(Projet projet, PerimetreRecherche perimetreStructure,
                                                 Chercheur chercheur, List<DecisionComite> decisions) {
        return new DemandeDetailResponse(
                projet.getId(),
                projet.getTitre(),
                projet.getDescription(),
                projet.getObjectif(),
                projet.getPerimetre(),
                perimetreStructure,
                projet.getChercheurId(),
                chercheur == null ? null : ChercheurResponse.from(chercheur),
                projet.getStatut(),
                projet.getDateSoumission(),
                projet.getDateMiseAJour(),
                decisions.stream().map(ComiteMapper::toDecision).toList());
    }

    public static DecisionResponse toDecision(DecisionComite decision) {
        return new DecisionResponse(
                decision.getId(),
                decision.getProjet().getId(),
                decision.getTypeDecision(),
                decision.getCommentaire(),
                decision.getMembreComiteId(),
                decision.getDateDecision());
    }
}
