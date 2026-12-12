package com.g3.msrecherche.controller;

import com.g3.msrecherche.config.CorsConfig;
import com.g3.msrecherche.config.RechercheProperties;
import com.g3.msrecherche.config.SecurityConfig;
import com.g3.msrecherche.dto.comite.DecisionRequest;
import com.g3.msrecherche.dto.comite.DecisionResponse;
import com.g3.msrecherche.dto.comite.DemandeDetailResponse;
import com.g3.msrecherche.dto.comite.DemandeResumeResponse;
import com.g3.msrecherche.entity.StatutProjet;
import com.g3.msrecherche.entity.TypeDecision;
import com.g3.msrecherche.exception.BusinessException;
import com.g3.msrecherche.exception.GlobalExceptionHandler;
import com.g3.msrecherche.exception.ResourceNotFoundException;
import com.g3.msrecherche.service.ComiteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ComiteController.class)
@Import({SecurityConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
@EnableConfigurationProperties(RechercheProperties.class)
class ComiteControllerTest {

    private static final String URL = "/api/v1/recherche/comite/demandes";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ComiteService service;

    @Test
    void unMembreDuComiteVoitLaListe() throws Exception {
        when(service.listerDemandes(isNull())).thenReturn(List.of(new DemandeResumeResponse(
                1L, "Diabète de type 2", "chercheur-1", StatutProjet.SOUMIS, Instant.parse("2026-12-01T10:00:00Z"))));

        mvc.perform(get(URL).with(role("COMITE_RECHERCHE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].titre").value("Diabète de type 2"))
                .andExpect(jsonPath("$[0].statut").value("SOUMIS"));
    }

    @Test
    void lesFiltresDeStatutSontTransmis() throws Exception {
        mvc.perform(get(URL).param("statut", "SOUMIS", "EN_EVALUATION").with(role("COMITE_RECHERCHE")))
                .andExpect(status().isOk());

        verify(service).listerDemandes(List.of(StatutProjet.SOUMIS, StatutProjet.EN_EVALUATION));
    }

    @Test
    void unStatutInconnuDonne400() throws Exception {
        mvc.perform(get(URL).param("statut", "INCONNU").with(role("COMITE_RECHERCHE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
    }

    @Test
    void unChercheurEstRefuse() throws Exception {
        mvc.perform(get(URL).with(role("CHERCHEUR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(service);
    }

    @Test
    void sansJetonLaRequeteEstRefusee() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    // ---------- GET /comite/demandes/{id} (tâche 3) ----------

    @Test
    void unMembreDuComiteVoitLeDetail() throws Exception {
        when(service.getDemande(5L)).thenReturn(new DemandeDetailResponse(
                5L, "Diabète de type 2", "Étude des complications", "Réduire les amputations",
                "Région Rabat-Salé-Kénitra, 2020-2025", null, "chercheur-1", null, StatutProjet.EN_EVALUATION,
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-05T09:00:00Z"), List.of()));

        mvc.perform(get(URL + "/5").with(role("COMITE_RECHERCHE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.perimetre").value("Région Rabat-Salé-Kénitra, 2020-2025"))
                .andExpect(jsonPath("$.statut").value("EN_EVALUATION"))
                .andExpect(jsonPath("$.decisions").isArray());
    }

    @Test
    void unProjetInexistantDonne404() throws Exception {
        when(service.getDemande(99L)).thenThrow(new ResourceNotFoundException("Projet 99 introuvable"));

        mvc.perform(get(URL + "/99").with(role("COMITE_RECHERCHE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Projet 99 introuvable"));
    }

    @Test
    void unIdentifiantNonNumeriqueDonne400() throws Exception {
        mvc.perform(get(URL + "/abc").with(role("COMITE_RECHERCHE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));

        verifyNoInteractions(service);
    }

    @Test
    void unChercheurNePeutPasOuvrirLeDetail() throws Exception {
        mvc.perform(get(URL + "/5").with(role("CHERCHEUR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    // ---------- PATCH /projects/{id}/decision (tâche 4) ----------

    private static final String DECISION_URL = "/api/v1/recherche/projects/{id}/decision";

    @Test
    void unMembreDuComiteEnregistreUneDecision() throws Exception {
        when(service.enregistrerDecision(eq(5L), any(), eq("user-test"))).thenReturn(new DecisionResponse(
                1L, 5L, TypeDecision.ACCEPTE, null, "user-test", Instant.parse("2026-12-05T10:00:00Z")));

        mvc.perform(patch(DECISION_URL, 5).with(role("COMITE_RECHERCHE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPTE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("ACCEPTE"))
                .andExpect(jsonPath("$.projetId").value(5))
                .andExpect(jsonPath("$.membreComiteId").value("user-test"));

        // le membre du comité vient du JWT ("sub"), pas du corps de la requête
        verify(service).enregistrerDecision(5L, new DecisionRequest(TypeDecision.ACCEPTE, null), "user-test");
    }

    @Test
    void unRefusSansCommentaireDonne400() throws Exception {
        mvc.perform(patch(DECISION_URL, 5).with(role("COMITE_RECHERCHE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REFUSE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value(containsString("obligatoire en cas de refus")));

        verifyNoInteractions(service);
    }

    @Test
    void uneDecisionInconnueDonne400() throws Exception {
        mvc.perform(patch(DECISION_URL, 5).with(role("COMITE_RECHERCHE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"PEUT_ETRE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));

        verifyNoInteractions(service);
    }

    @Test
    void unProjetDejaDecideDonne409() throws Exception {
        when(service.enregistrerDecision(eq(5L), any(), any()))
                .thenThrow(new BusinessException("Le projet 5 a déjà été décidé (statut ACCEPTE)"));

        mvc.perform(patch(DECISION_URL, 5).with(role("COMITE_RECHERCHE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPTE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE"));
    }

    @Test
    void unChercheurNePeutPasDecider() throws Exception {
        mvc.perform(patch(DECISION_URL, 5).with(role("CHERCHEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPTE\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject("user-test")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
