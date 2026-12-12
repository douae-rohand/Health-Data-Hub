// Données simulées de l'espace Comité (mode démo, VITE_USE_MOCKS=true).
// Reproduit les règles du backend : passage SOUMIS → EN_EVALUATION à l'ouverture,
// 404 si le projet n'existe pas, 409 si déjà décidé, commentaire obligatoire en cas de refus.
import { ApiError } from "./client";
import type { StatutProjet } from "../types/projet";
import type { Decision, DecisionRequest, DemandeDetail, DemandeResume } from "../types/comite";
import type { PerimetreRecherche } from "../types/perimetre";
import type { ChercheurResponse } from "./chercheur";

const MEMBRE_DEMO = "membre-comite-demo";

const daysAgo = (days: number) => new Date(Date.now() - days * 24 * 60 * 60 * 1000).toISOString();

const SNOMED = "http://snomed.info/sct|";
const LOINC = "http://loinc.org|";

/** Périmètre de démo : listes facultatives vides par défaut. */
function perimetre(
  valeurs: Pick<PerimetreRecherche, "regions" | "domaines"> & Partial<PerimetreRecherche>,
  anneeDebut: number,
  anneeFin: number,
): PerimetreRecherche {
  return {
    periode: { debut: `${anneeDebut}-01-01`, fin: `${anneeFin}-12-31` },
    sexes: [],
    tranchesAge: [],
    diagnostics: [],
    mesures: [],
    medicaments: [],
    ...valeurs,
  };
}

/** Profil chercheur de démo (miroir de ChercheurResponse). */
function profil(
  uid: string,
  [organisme, fonction, specialite, diplome, orcid, telephone, lienPublications, justificatifNom]: [
    string, string, string | null, string | null, string | null, string | null, string | null, string | null,
  ],
): ChercheurResponse {
  return {
    uid, organisme, fonction, specialite, diplome, orcid, telephone, lienPublications, justificatifNom,
    dateCreation: daysAgo(60),
    dateMiseAJour: daysAgo(30),
  };
}

const projets: DemandeDetail[] = [
  {
    id: 1,
    titre: "Complications du diabète de type 2 chez l'adulte",
    description:
      "Étude rétrospective des complications micro- et macrovasculaires chez les patients diabétiques de type 2 suivis dans les CHU.",
    objectif: "Identifier les facteurs associés aux amputations et aux rétinopathies sévères.",
    perimetre: "Patients de 40 à 74 ans · Rabat et Fès · 2020-2025",
    perimetreStructure: perimetre(
      {
        regions: ["RABAT_SALE_KENITRA", "FES_MEKNES"],
        tranchesAge: ["40-44", "45-49", "50-54", "55-59", "60-64", "65-69", "70-74"],
        diagnostics: [`${SNOMED}44054006`],
        mesures: [`${LOINC}4548-4`],
        domaines: ["PERSON", "CONDITION", "MEASUREMENT"],
      },
      2020,
      2025,
    ),
    chercheurId: "chercheur-elmansouri",
    chercheur: profil("chercheur-elmansouri", ["CHU Ibn Rochd — Casablanca", "Médecin épidémiologiste", "Endocrinologie", "Doctorat en médecine", "0000-0002-1825-0097", "+212 612 345 678", "https://scholar.google.com/citations?user=demo1", "diplome-elmansouri.pdf"]),
    statut: "SOUMIS",
    dateSoumission: daysAgo(6),
    dateMiseAJour: daysAgo(6),
    decisions: [],
  },
  {
    id: 2,
    titre: "Hypertension artérielle et insuffisance rénale chronique",
    description: "Analyse de la progression de l'insuffisance rénale chez les patients hypertendus.",
    objectif: "Mesurer l'effet du contrôle tensionnel sur le débit de filtration glomérulaire.",
    perimetre: "Patients hypertendus · Toutes régions · 2018-2025",
    perimetreStructure: perimetre(
      {
        regions: ["FES_MEKNES", "RABAT_SALE_KENITRA", "TANGER_TETOUAN_AL_HOCEIMA"],
        diagnostics: [`${SNOMED}59621000`],
        mesures: [`${LOINC}2160-0`],
        domaines: ["PERSON", "CONDITION", "MEASUREMENT"],
      },
      2018,
      2025,
    ),
    chercheurId: "chercheur-benali",
    chercheur: profil("chercheur-benali", ["Faculté de médecine de Rabat", "Professeure de néphrologie", "Néphrologie", "Doctorat en sciences médicales", "0000-0001-5109-3700", "+212 661 234 567", "https://www.researchgate.net/profile/demo-benali", "attestation-benali.pdf"]),
    statut: "SOUMIS",
    dateSoumission: daysAgo(4),
    dateMiseAJour: daysAgo(4),
    decisions: [],
  },
  {
    id: 3,
    titre: "Asthme pédiatrique et pollution urbaine",
    description: "Corrélation entre les pics de pollution et les hospitalisations pour crise d'asthme.",
    objectif: "Quantifier le risque d'hospitalisation lors des pics de particules fines.",
    perimetre: "Enfants de 0 à 14 ans · Tanger · 2022-2025",
    perimetreStructure: perimetre(
      {
        regions: ["TANGER_TETOUAN_AL_HOCEIMA"],
        tranchesAge: ["0-4", "5-9", "10-14"],
        diagnostics: [`${SNOMED}195967001`],
        domaines: ["PERSON", "VISIT", "CONDITION"],
      },
      2022,
      2025,
    ),
    chercheurId: "chercheur-tazi",
    chercheur: profil("chercheur-tazi", ["Institut Pasteur du Maroc", "Chercheur en santé publique", "Biostatistique", "Master en épidémiologie", null, "+212 700 112 233", null, null]),
    statut: "EN_EVALUATION",
    dateSoumission: daysAgo(10),
    dateMiseAJour: daysAgo(2),
    decisions: [],
  },
  {
    id: 4,
    titre: "Dépistage du cancer du col de l'utérus",
    description: "Évaluation de la couverture du dépistage et du délai de prise en charge.",
    objectif: "Réduire le délai entre dépistage positif et première consultation spécialisée.",
    perimetre: "Femmes de 30 à 64 ans · Fès · 2021-2025",
    perimetreStructure: perimetre(
      {
        regions: ["FES_MEKNES"],
        sexes: ["FEMME"],
        tranchesAge: ["30-34", "35-39", "40-44", "45-49", "50-54", "55-59", "60-64"],
        domaines: ["PERSON", "VISIT"],
      },
      2021,
      2025,
    ),
    chercheurId: "chercheur-alaoui",
    chercheur: profil("chercheur-alaoui", ["CHU Hassan II — Fès", "Cardiologue", "Cardiologie", "Doctorat en médecine", "0000-0003-1415-9269", null, null, "diplome-alaoui.png"]),
    statut: "ACCEPTE",
    dateSoumission: daysAgo(20),
    dateMiseAJour: daysAgo(12),
    decisions: [
      {
        id: 1,
        projetId: 4,
        decision: "ACCEPTE",
        commentaire: "Protocole clair, périmètre proportionné.",
        membreComiteId: "membre-comite-1",
        dateDecision: daysAgo(12),
      },
    ],
  },
  {
    id: 5,
    titre: "Données génétiques et maladies rares",
    description: "Constitution d'une cohorte nationale de patients atteints de maladies rares.",
    objectif: "Recenser les variants génétiques les plus fréquents.",
    perimetre: "Tous patients · Toutes régions · Sans limite de période",
    perimetreStructure: perimetre(
      {
        regions: ["FES_MEKNES", "RABAT_SALE_KENITRA", "TANGER_TETOUAN_AL_HOCEIMA"],
        domaines: ["PERSON", "VISIT", "CONDITION", "MEASUREMENT", "DRUG"],
      },
      1900,
      2025,
    ),
    chercheurId: "chercheur-idrissi",
    chercheur: null,
    statut: "REFUSE",
    dateSoumission: daysAgo(25),
    dateMiseAJour: daysAgo(18),
    decisions: [
      {
        id: 2,
        projetId: 5,
        decision: "REFUSE",
        commentaire: "Périmètre trop large : préciser la population et la période étudiées.",
        membreComiteId: "membre-comite-2",
        dateDecision: daysAgo(18),
      },
    ],
  },
];

let prochainIdDecision = 3;

/** Latence simulée pour voir les états de chargement. */
function attendre<T>(valeur: T): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(structuredClone(valeur)), 350));
}

function trouver(id: number): DemandeDetail {
  const projet = projets.find((p) => p.id === id);
  if (!projet) throw new ApiError(404, `Projet ${id} introuvable`);
  return projet;
}

export async function listerDemandesMock(statuts: StatutProjet[] = []): Promise<DemandeResume[]> {
  const resultat = projets
    .filter((p) => statuts.length === 0 || statuts.includes(p.statut))
    .sort((a, b) => a.dateSoumission.localeCompare(b.dateSoumission))
    .map(({ id, titre, chercheurId, statut, dateSoumission }) => ({ id, titre, chercheurId, statut, dateSoumission }));
  return attendre(resultat);
}

export async function getDemandeMock(id: number): Promise<DemandeDetail> {
  const projet = trouver(id);
  if (projet.statut === "SOUMIS") {
    projet.statut = "EN_EVALUATION";
    projet.dateMiseAJour = new Date().toISOString();
  }
  return attendre({ ...projet, decisions: [...projet.decisions].reverse() });
}

export async function enregistrerDecisionMock(id: number, request: DecisionRequest): Promise<Decision> {
  const projet = trouver(id);
  const commentaire = request.commentaire?.trim() || null;
  if (request.decision === "REFUSE" && !commentaire) {
    throw new ApiError(400, "Le commentaire est obligatoire en cas de refus");
  }
  if (projet.statut !== "SOUMIS" && projet.statut !== "EN_EVALUATION") {
    throw new ApiError(409, `Le projet ${id} a déjà été décidé (statut ${projet.statut})`);
  }
  const decision: Decision = {
    id: prochainIdDecision++,
    projetId: id,
    decision: request.decision,
    commentaire,
    membreComiteId: MEMBRE_DEMO,
    dateDecision: new Date().toISOString(),
  };
  projet.decisions.push(decision);
  projet.statut = request.decision;
  projet.dateMiseAJour = decision.dateDecision;
  return attendre(decision);
}
