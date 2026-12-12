// API de l'espace Comité — Personne 2.
// En mode démo (VITE_USE_MOCKS=true), les appels utilisent les données simulées de comiteMock.ts.
import { ApiError, apiFetch, apiFetchResponse, MODE_DEMO } from "./client";
import { enregistrerDecisionMock, getDemandeMock, listerDemandesMock } from "./comiteMock";
import type { StatutProjet } from "../types/projet";
import type { Decision, DecisionRequest, DemandeDetail, DemandeResume } from "../types/comite";

/** GET /comite/demandes?statut=... — sans statut : toutes les demandes (plus anciennes en premier). */
export function listerDemandes(statuts: StatutProjet[] = []): Promise<DemandeResume[]> {
  if (MODE_DEMO) return listerDemandesMock(statuts);
  const query = new URLSearchParams();
  statuts.forEach((statut) => query.append("statut", statut));
  const suffixe = query.size > 0 ? `?${query}` : "";
  return apiFetch<DemandeResume[]>(`/comite/demandes${suffixe}`);
}

/**
 * GET /comite/demandes/{id} — détail et historique des décisions.
 * Attention : ouvrir un projet SOUMIS le fait passer à EN_EVALUATION.
 */
export function getDemande(id: number): Promise<DemandeDetail> {
  if (MODE_DEMO) return getDemandeMock(id);
  return apiFetch<DemandeDetail>(`/comite/demandes/${id}`);
}

/** PATCH /projects/{id}/decision — 400 si refus sans commentaire, 409 si déjà décidé. */
export function enregistrerDecision(id: number, request: DecisionRequest): Promise<Decision> {
  if (MODE_DEMO) return enregistrerDecisionMock(id, request);
  return apiFetch<Decision>(`/projects/${id}/decision`, {
    method: "PATCH",
    body: JSON.stringify(request),
  });
}

/** GET /comite/demandes/{id}/justificatif — justificatif de diplôme du chercheur (fichier binaire). */
export async function telechargerJustificatif(id: number): Promise<Blob> {
  if (MODE_DEMO) throw new ApiError(404, "Justificatif indisponible en mode démo");
  const response = await apiFetchResponse(`/comite/demandes/${id}/justificatif`);
  return response.blob();
}
