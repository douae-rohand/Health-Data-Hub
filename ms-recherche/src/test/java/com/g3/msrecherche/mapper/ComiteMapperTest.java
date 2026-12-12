package com.g3.msrecherche.mapper;

import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.entity.DecisionComite;
import com.g3.msrecherche.entity.Projet;
import com.g3.msrecherche.entity.StatutProjet;
import com.g3.msrecherche.entity.TypeDecision;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ComiteMapperTest {

    @Test
    void convertitUnProjetEnResume() {
        Projet projet = projet(7L);

        DemandeResumeResponse resume = ComiteMapper.toResume(projet);

        assertThat(resume.id()).isEqualTo(7L);
        assertThat(resume.titre()).isEqualTo("Diabète de type 2");
        assertThat(resume.chercheurId()).isEqualTo("chercheur-1");
        assertThat(resume.statut()).isEqualTo(StatutProjet.SOUMIS);
    }

    @Test
    void convertitUnProjetEnDetailAvecSesDecisions() {
        Projet projet = projet(7L);
        DecisionComite decision = new DecisionComite();
        ReflectionTestUtils.setField(decision, "id", 3L);
        decision.setProjet(projet);
        decision.setTypeDecision(TypeDecision.REFUSE);
        decision.setCommentaire("Périmètre trop large");
        decision.setMembreComiteId("comite-1");

        DemandeDetailResponse detail = ComiteMapper.toDetail(projet, null, null, List.of(decision));

        assertThat(detail.perimetre()).isEqualTo("Région Rabat-Salé-Kénitra, 2020-2025");
        assertThat(detail.decisions()).singleElement().satisfies(d -> {
            assertThat(d.id()).isEqualTo(3L);
            assertThat(d.projetId()).isEqualTo(7L);
            assertThat(d.decision()).isEqualTo(TypeDecision.REFUSE);
            assertThat(d.membreComiteId()).isEqualTo("comite-1");
        });
    }

    private static Projet projet(Long id) {
        Projet projet = new Projet();
        ReflectionTestUtils.setField(projet, "id", id);
        projet.setTitre("Diabète de type 2");
        projet.setDescription("Étude des complications");
        projet.setPerimetre("Région Rabat-Salé-Kénitra, 2020-2025");
        projet.setChercheurId("chercheur-1");
        projet.setStatut(StatutProjet.SOUMIS);
        return projet;
    }
}
