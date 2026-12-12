package com.g3.msrecherche.service;

import com.g3.msrecherche.dto.comite.DecisionRequest;
import com.g3.msrecherche.dto.comite.DecisionResponse;
import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.dto.perimetre.PerimetreRecherche;
import com.g3.msrecherche.entity.Chercheur;
import com.g3.msrecherche.entity.DecisionComite;
import com.g3.msrecherche.entity.Projet;
import com.g3.msrecherche.entity.StatutProjet;
import com.g3.msrecherche.entity.TypeDecision;
import com.g3.msrecherche.exception.BusinessException;
import com.g3.msrecherche.exception.ResourceNotFoundException;
import com.g3.msrecherche.mapper.ComiteMapper;
import com.g3.msrecherche.repository.ChercheurRepository;
import com.g3.msrecherche.repository.DecisionComiteRepository;
import com.g3.msrecherche.repository.PerimetreRepository;
import com.g3.msrecherche.repository.ProjetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * Consultation des demandes et enregistrement des décisions du comité (espace Comité).
 * Responsable : Personne 2.
 * <p>
 */
@Service
@Transactional(readOnly = true)
public class ComiteService {

    private final ProjetRepository projetRepository;
    private final DecisionComiteRepository decisionComiteRepository;
    private final PerimetreRepository perimetreRepository;
    private final ChercheurRepository chercheurRepository;
    private final AuditService auditService;

    public ComiteService(ProjetRepository projetRepository,
                         DecisionComiteRepository decisionComiteRepository,
                         PerimetreRepository perimetreRepository,
                         ChercheurRepository chercheurRepository,
                         AuditService auditService) {
        this.projetRepository = projetRepository;
        this.decisionComiteRepository = decisionComiteRepository;
        this.perimetreRepository = perimetreRepository;
        this.chercheurRepository = chercheurRepository;
        this.auditService = auditService;
    }

    /**
     * Liste les demandes, de la plus ancienne à la plus récente (ordre d'examen).
     *
     * @param statuts statuts à garder ; vide ou null = tous les statuts
     */
    public List<DemandeResumeResponse> listerDemandes(Collection<StatutProjet> statuts) {
        Collection<StatutProjet> filtre = (statuts == null || statuts.isEmpty())
                ? Arrays.asList(StatutProjet.values())
                : statuts;
        return projetRepository.findByStatutInOrderByDateSoumissionAsc(filtre).stream()
                .map(ComiteMapper::toResume)
                .toList();
    }

    /**
     * Détail d'une demande pour l'évaluation, avec l'historique des décisions (la plus récente en premier).
     * <p>
     * Effet de bord voulu : un projet SOUMIS passe à EN_EVALUATION dès qu'un membre du comité l'ouvre.
     * Les autres statuts ne changent jamais ici, donc ouvrir plusieurs fois le détail ne change plus rien.
     *
     * @throws ResourceNotFoundException si le projet n'existe pas (404)
     */
    @Transactional
    public DemandeDetailResponse getDemande(Long id) {
        Projet projet = projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet " + id + " introuvable"));

        if (projet.getStatut() == StatutProjet.SOUMIS) {
            projet.setStatut(StatutProjet.EN_EVALUATION);
            // flush immédiat : @PreUpdate met à jour dateMiseAJour avant la construction de la réponse
            projet = projetRepository.saveAndFlush(projet);
        }

        List<DecisionComite> decisions = decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(id);
        PerimetreRecherche perimetre = perimetreRepository.trouverParProjet(id).orElse(null);
        Chercheur chercheur = chercheurRepository.findById(projet.getChercheurId()).orElse(null);
        return ComiteMapper.toDetail(projet, perimetre, chercheur, decisions);
    }

    /**
     * Chemin du justificatif de diplôme du chercheur qui a déposé le projet, pour vérification par le comité.
     *
     * @throws ResourceNotFoundException si le projet, le profil ou le justificatif n'existe pas (404)
     */
    public Chercheur getChercheurAvecJustificatif(Long id) {
        Projet projet = projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet " + id + " introuvable"));
        Chercheur chercheur = chercheurRepository.findById(projet.getChercheurId())
                .orElseThrow(() -> new ResourceNotFoundException("Profil du chercheur introuvable"));
        if (chercheur.getJustificatifChemin() == null) {
            throw new ResourceNotFoundException("Aucun justificatif fourni par le chercheur");
        }
        return chercheur;
    }

    /**
     * Enregistre la décision du comité et met à jour le statut du projet (ACCEPTE ou REFUSE).
     * <p>
     * Règles :
     * <ul>
     *     <li>possible seulement si le projet est SOUMIS ou EN_EVALUATION, sinon 409 ;</li>
     *     <li>le commentaire est obligatoire en cas de refus (validé dans {@link DecisionRequest}) ;</li>
     *     <li>le membre du comité est l'utilisateur du JWT, jamais une valeur envoyée par le client.</li>
     * </ul>
     *
     * @param id             identifiant du projet
     * @param request        décision et commentaire (déjà validés)
     * @param membreComiteId identifiant INS du membre du comité ("sub" du JWT)
     * @throws ResourceNotFoundException si le projet n'existe pas (404)
     * @throws BusinessException         si le projet a déjà été décidé (409)
     */
    @Transactional
    public DecisionResponse enregistrerDecision(Long id, DecisionRequest request, String membreComiteId) {
        Projet projet = projetRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet " + id + " introuvable"));

        if (projet.getStatut() != StatutProjet.SOUMIS && projet.getStatut() != StatutProjet.EN_EVALUATION) {
            throw new BusinessException("Le projet " + id + " a déjà été décidé (statut " + projet.getStatut() + ")");
        }

        DecisionComite decision = new DecisionComite();
        decision.setProjet(projet);
        decision.setTypeDecision(request.decision());
        decision.setCommentaire(nettoyer(request.commentaire()));
        decision.setMembreComiteId(membreComiteId);
        decision = decisionComiteRepository.save(decision);

        projet.setStatut(request.decision() == TypeDecision.ACCEPTE ? StatutProjet.ACCEPTE : StatutProjet.REFUSE);
        projetRepository.save(projet);

        auditService.tracer(membreComiteId, "COMITE_RECHERCHE", "DECISION_COMITE", "projet:" + id,
                "decision=" + request.decision());
        return ComiteMapper.toDecision(decision);
    }

    /** Espaces retirés ; un commentaire vide devient null. */
    private static String nettoyer(String commentaire) {
        if (commentaire == null || commentaire.isBlank()) {
            return null;
        }
        return commentaire.strip();
    }
}
