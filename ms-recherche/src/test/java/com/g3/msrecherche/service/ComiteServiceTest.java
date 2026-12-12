package com.g3.msrecherche.service;

import com.g3.msrecherche.dto.comite.DecisionRequest;
import com.g3.msrecherche.dto.comite.DecisionResponse;
import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.dto.perimetre.Domaine;
import com.g3.msrecherche.dto.perimetre.PerimetreRecherche;
import com.g3.msrecherche.dto.perimetre.Periode;
import com.g3.msrecherche.dto.perimetre.Region;
import com.g3.msrecherche.entity.Chercheur;
import com.g3.msrecherche.entity.DecisionComite;
import com.g3.msrecherche.entity.Projet;
import com.g3.msrecherche.entity.StatutProjet;
import com.g3.msrecherche.entity.TypeDecision;
import com.g3.msrecherche.exception.BusinessException;
import com.g3.msrecherche.exception.ResourceNotFoundException;
import com.g3.msrecherche.repository.ChercheurRepository;
import com.g3.msrecherche.repository.DecisionComiteRepository;
import com.g3.msrecherche.repository.PerimetreRepository;
import com.g3.msrecherche.repository.ProjetRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComiteServiceTest {

    @Mock
    private ProjetRepository projetRepository;

    @Mock
    private DecisionComiteRepository decisionComiteRepository;

    @Mock
    private PerimetreRepository perimetreRepository;

    @Mock
    private ChercheurRepository chercheurRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private ComiteService service;

    @Test
    void sansFiltreToutesLesDemandesSontListees() {
        List<StatutProjet> tous = Arrays.asList(StatutProjet.values());
        when(projetRepository.findByStatutInOrderByDateSoumissionAsc(tous))
                .thenReturn(List.of(projet(1L, StatutProjet.SOUMIS), projet(2L, StatutProjet.ACCEPTE)));

        List<DemandeResumeResponse> demandes = service.listerDemandes(null);

        assertThat(demandes).extracting(DemandeResumeResponse::id).containsExactly(1L, 2L);
        verify(projetRepository).findByStatutInOrderByDateSoumissionAsc(tous);
    }

    @Test
    void uneListeVideEquivautASansFiltre() {
        List<StatutProjet> tous = Arrays.asList(StatutProjet.values());
        when(projetRepository.findByStatutInOrderByDateSoumissionAsc(tous)).thenReturn(List.of());

        assertThat(service.listerDemandes(List.of())).isEmpty();
        verify(projetRepository).findByStatutInOrderByDateSoumissionAsc(tous);
    }

    @Test
    void leFiltreDeStatutEstTransmisAuRepository() {
        List<StatutProjet> aExaminer = List.of(StatutProjet.SOUMIS, StatutProjet.EN_EVALUATION);
        when(projetRepository.findByStatutInOrderByDateSoumissionAsc(aExaminer))
                .thenReturn(List.of(projet(3L, StatutProjet.EN_EVALUATION)));

        List<DemandeResumeResponse> demandes = service.listerDemandes(aExaminer);

        assertThat(demandes).singleElement().satisfies(d -> {
            assertThat(d.id()).isEqualTo(3L);
            assertThat(d.statut()).isEqualTo(StatutProjet.EN_EVALUATION);
        });
    }

    // ---------- getDemande (tâche 3) ----------

    @Test
    void ouvrirUnProjetSoumisLePasseEnEvaluation() {
        Projet projet = projet(5L, StatutProjet.SOUMIS);
        when(projetRepository.findById(5L)).thenReturn(Optional.of(projet));
        when(projetRepository.saveAndFlush(projet)).thenReturn(projet);
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(5L)).thenReturn(List.of());

        DemandeDetailResponse detail = service.getDemande(5L);

        assertThat(detail.statut()).isEqualTo(StatutProjet.EN_EVALUATION);
        assertThat(projet.getStatut()).isEqualTo(StatutProjet.EN_EVALUATION);
        verify(projetRepository).saveAndFlush(projet);
    }

    @ParameterizedTest
    @EnumSource(value = StatutProjet.class, names = {"EN_EVALUATION", "ACCEPTE", "REFUSE"})
    void ouvrirUnProjetDejaPrisEnChargeNeChangePasSonStatut(StatutProjet statut) {
        Projet projet = projet(6L, statut);
        when(projetRepository.findById(6L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(6L)).thenReturn(List.of());

        DemandeDetailResponse detail = service.getDemande(6L);

        assertThat(detail.statut()).isEqualTo(statut);
        verify(projetRepository, never()).saveAndFlush(any());
    }

    @Test
    void leDetailContientLHistoriqueDesDecisions() {
        Projet projet = projet(7L, StatutProjet.REFUSE);
        DecisionComite refus = new DecisionComite();
        refus.setProjet(projet);
        refus.setTypeDecision(TypeDecision.REFUSE);
        refus.setCommentaire("Périmètre trop large");
        refus.setMembreComiteId("comite-1");
        when(projetRepository.findById(7L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(7L)).thenReturn(List.of(refus));

        DemandeDetailResponse detail = service.getDemande(7L);

        assertThat(detail.decisions()).singleElement().satisfies(d -> {
            assertThat(d.decision()).isEqualTo(TypeDecision.REFUSE);
            assertThat(d.commentaire()).isEqualTo("Périmètre trop large");
        });
    }

    @Test
    void leDetailContientLePerimetreStructure() {
        Projet projet = projet(8L, StatutProjet.EN_EVALUATION);
        PerimetreRecherche perimetre = new PerimetreRecherche(Set.of(Region.FES_MEKNES),
                new Periode(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31)),
                null, null, null, null, null, Set.of(Domaine.PERSON));
        when(projetRepository.findById(8L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(8L)).thenReturn(List.of());
        when(perimetreRepository.trouverParProjet(8L)).thenReturn(Optional.of(perimetre));

        assertThat(service.getDemande(8L).perimetreStructure()).isEqualTo(perimetre);
    }

    @Test
    void unPerimetreNonRenseigneDonneNull() {
        Projet projet = projet(9L, StatutProjet.EN_EVALUATION);
        when(projetRepository.findById(9L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(9L)).thenReturn(List.of());
        when(perimetreRepository.trouverParProjet(9L)).thenReturn(Optional.empty());

        assertThat(service.getDemande(9L).perimetreStructure()).isNull();
    }

    @Test
    void leDetailContientLeProfilCompletDuChercheur() {
        Projet projet = projet(10L, StatutProjet.EN_EVALUATION);
        Chercheur chercheur = new Chercheur();
        chercheur.setUid("chercheur-10");
        chercheur.setOrganisme("CHU Ibn Rochd");
        chercheur.setFonction("Épidémiologiste");
        chercheur.setSpecialite("Endocrinologie");
        chercheur.setDiplome("Doctorat en santé publique");
        chercheur.setOrcid("0000-0002-1825-0097");
        chercheur.setTelephone("+212 612 345 678");
        chercheur.setLienPublications("https://scholar.google.com/x");
        chercheur.setJustificatifNom("diplome.pdf");
        when(projetRepository.findById(10L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(10L)).thenReturn(List.of());
        when(chercheurRepository.findById("chercheur-10")).thenReturn(Optional.of(chercheur));

        DemandeDetailResponse detail = service.getDemande(10L);

        assertThat(detail.chercheur()).isNotNull();
        assertThat(detail.chercheur().organisme()).isEqualTo("CHU Ibn Rochd");
        assertThat(detail.chercheur().fonction()).isEqualTo("Épidémiologiste");
        assertThat(detail.chercheur().orcid()).isEqualTo("0000-0002-1825-0097");
        assertThat(detail.chercheur().justificatifNom()).isEqualTo("diplome.pdf");
    }

    @Test
    void unChercheurSansProfilDonneNull() {
        Projet projet = projet(11L, StatutProjet.EN_EVALUATION);
        when(projetRepository.findById(11L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.findByProjetIdOrderByDateDecisionDesc(11L)).thenReturn(List.of());
        when(chercheurRepository.findById("chercheur-11")).thenReturn(Optional.empty());

        assertThat(service.getDemande(11L).chercheur()).isNull();
    }

    @Test
    void unProjetInexistantDonneUneErreur404() {
        when(projetRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDemande(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Projet 99 introuvable");
        verifyNoInteractions(decisionComiteRepository);
    }

    // ---------- enregistrerDecision (tâche 4) ----------

    @Test
    void accepterUnProjetEnEvaluation() {
        Projet projet = projet(8L, StatutProjet.EN_EVALUATION);
        when(projetRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.save(any(DecisionComite.class))).thenAnswer(inv -> inv.getArgument(0));

        DecisionResponse reponse = service.enregistrerDecision(
                8L, new DecisionRequest(TypeDecision.ACCEPTE, null), "comite-1");

        assertThat(projet.getStatut()).isEqualTo(StatutProjet.ACCEPTE);
        assertThat(reponse.decision()).isEqualTo(TypeDecision.ACCEPTE);
        assertThat(reponse.projetId()).isEqualTo(8L);
        assertThat(reponse.membreComiteId()).isEqualTo("comite-1");
        assertThat(reponse.commentaire()).isNull();
        verify(projetRepository).save(projet);
        verify(auditService).tracer("comite-1", "COMITE_RECHERCHE", "DECISION_COMITE",
                "projet:8", "decision=ACCEPTE");
    }

    @Test
    void refuserUnProjetSoumisEnregistreLeCommentaireNettoye() {
        Projet projet = projet(9L, StatutProjet.SOUMIS);
        when(projetRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(projet));
        ArgumentCaptor<DecisionComite> captor = ArgumentCaptor.forClass(DecisionComite.class);
        when(decisionComiteRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        service.enregistrerDecision(9L, new DecisionRequest(TypeDecision.REFUSE, "  Périmètre trop large  "), "comite-2");

        DecisionComite enregistree = captor.getValue();
        assertThat(enregistree.getTypeDecision()).isEqualTo(TypeDecision.REFUSE);
        assertThat(enregistree.getCommentaire()).isEqualTo("Périmètre trop large");
        assertThat(enregistree.getMembreComiteId()).isEqualTo("comite-2");
        assertThat(enregistree.getProjet()).isSameAs(projet);
        assertThat(projet.getStatut()).isEqualTo(StatutProjet.REFUSE);
    }

    @Test
    void unCommentaireVideDevientNull() {
        Projet projet = projet(10L, StatutProjet.EN_EVALUATION);
        when(projetRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(projet));
        when(decisionComiteRepository.save(any(DecisionComite.class))).thenAnswer(inv -> inv.getArgument(0));

        DecisionResponse reponse = service.enregistrerDecision(
                10L, new DecisionRequest(TypeDecision.ACCEPTE, "   "), "comite-1");

        assertThat(reponse.commentaire()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = StatutProjet.class, names = {"ACCEPTE", "REFUSE"})
    void unProjetDejaDecideDonneUneErreur409(StatutProjet statut) {
        Projet projet = projet(11L, statut);
        when(projetRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(projet));

        assertThatThrownBy(() -> service.enregistrerDecision(
                11L, new DecisionRequest(TypeDecision.ACCEPTE, null), "comite-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("déjà été décidé");
        assertThat(projet.getStatut()).isEqualTo(statut);
        verifyNoInteractions(decisionComiteRepository);
        verify(projetRepository, never()).save(any());
    }

    @Test
    void deciderSurUnProjetInexistantDonneUneErreur404() {
        when(projetRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.enregistrerDecision(
                99L, new DecisionRequest(TypeDecision.ACCEPTE, null), "comite-1"))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(decisionComiteRepository);
    }

    private static Projet projet(Long id, StatutProjet statut) {
        Projet projet = new Projet();
        ReflectionTestUtils.setField(projet, "id", id);
        projet.setTitre("Projet " + id);
        projet.setDescription("Description");
        projet.setChercheurId("chercheur-" + id);
        projet.setStatut(statut);
        return projet;
    }
}
