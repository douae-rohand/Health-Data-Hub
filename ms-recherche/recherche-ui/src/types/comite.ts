// Types de l'espace Comité — miroir des DTO backend (com.g3.msrecherche.dto.comite).
import type { ChercheurResponse } from "../api/chercheur";
import type { PerimetreRecherche } from "./perimetre";
import type { StatutProjet, TypeDecision } from "./projet";

/** Ligne de la liste des demandes (DemandeResumeResponse). */
export interface DemandeResume {
  id: number;
  titre: string;
  chercheurId: string;
  statut: StatutProjet;
  dateSoumission: string;
}

/** Décision enregistrée (DecisionResponse). */
export interface Decision {
  id: number;
  projetId: number;
  decision: TypeDecision;
  commentaire: string | null;
  membreComiteId: string;
  dateDecision: string;
}

/** Détail d'une demande avec l'historique des décisions (DemandeDetailResponse). */
export interface DemandeDetail {
  id: number;
  titre: string;
  description: string;
  objectif: string | null;
  /** Justification du périmètre, en texte libre. */
  perimetre: string | null;
  /** Périmètre appliqué à l'entrepôt si le projet est accepté ; null s'il n'est pas renseigné. */
  perimetreStructure: PerimetreRecherche | null;
  chercheurId: string;
  /** Profil professionnel complet du chercheur ; null s'il ne l'a pas encore renseigné. */
  chercheur: ChercheurResponse | null;
  statut: StatutProjet;
  dateSoumission: string;
  dateMiseAJour: string;
  decisions: Decision[];
}

/** Corps de PATCH /projects/{id}/decision (DecisionRequest). Commentaire obligatoire si REFUSE. */
export interface DecisionRequest {
  decision: TypeDecision;
  commentaire?: string;
}
