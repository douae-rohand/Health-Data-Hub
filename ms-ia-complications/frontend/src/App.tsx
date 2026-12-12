import { useEffect, useMemo, useState } from 'react';
import {
  Activity, AlertCircle, ArrowRight, Check, ChevronDown, CircleHelp, ClipboardList,
  HeartPulse, KeyRound, LockKeyhole, LogOut, ShieldCheck, Sparkles, Stethoscope,
} from 'lucide-react';
import brandLogo from './assets/smart-health-nation-logo.png';

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '/api/v1/complications').replace(/\/$/, '');

type ModelInfo = {
  version: string; cible: string; modele: string; seuil: number;
  colonnes_entree: string[]; nb_colonnes_entree: number; actif: boolean;
};
type ModelsResponse = { modele_actif: string | null; total: number; modeles: ModelInfo[] };
type Factor = { variable: string; valeur: number | null; contribution: number; impact: string; description?: string | null };
type Prediction = {
  version_modele: string; cible: string; probabilite_complication: number;
  risque_eleve: boolean; niveau_risque: 'FAIBLE' | 'MODERE' | 'ELEVE';
  seuil_decision: number; facteurs_explicatifs: Factor[]; avertissement?: string | null;
};

function factorOrigin(description?: string | null) {
  const match = description?.match(/\[(disponible|imputee|imputée|manquante)\]$/i);
  if (match?.[1].toLowerCase().startsWith('disponible')) return 'Renseignée';
  if (match?.[1].toLowerCase().startsWith('imput')) return 'Traitée par le modèle';
  if (match) return 'Non renseignée';
  return null;
}

function factorDirection(impact: string, description?: string | null) {
  if (description?.startsWith('Importance globale du modèle')) return 'Variable importante dans le modèle';
  if (impact === 'augmente_risque') return 'A tiré l’estimation vers le haut';
  if (impact === 'diminue_risque') return 'A tiré l’estimation vers le bas';
  return 'Influence neutre';
}

function cleanFactorDescription(description?: string | null) {
  return description?.replace(/\s*\[(disponible|imputee|imputée|manquante)\]$/i, '') || '';
}

function warningForClinician(warning?: string | null) {
  if (!warning) return null;
  if (warning.includes('cible_simulee')) {
    return 'Modèle de démonstration : cette estimation n’a pas de valeur clinique et ne doit pas guider une décision de soin.';
  }
  return warning;
}

const labels: Record<string, string> = {
  age: 'Âge', sexe_homme: 'Sexe masculin', hba1c: 'Hémoglobine glyquée (HbA1c)',
  glycemie: 'Glycémie', creatinine: 'Créatinine', dfg: 'Débit de filtration glomérulaire',
  microalbuminurie: 'Microalbuminurie', uree: 'Urée', potassium: 'Potassium', sodium: 'Sodium',
  imc: 'Indice de masse corporelle', tension_systolique: 'Tension systolique',
  tension_diastolique: 'Tension diastolique', diabete_anciennete_ans: 'Ancienneté du diabète',
  visites: 'Visites', hospitalisations: 'Hospitalisations', prescriptions: 'Traitements',
  complications: 'Antécédents de complications',
};
const suffixes: Record<string, string> = {
  derniere: 'Dernière valeur', moyenne: 'Moyenne', min: 'Minimum', max: 'Maximum',
  pente_an: 'Évolution annuelle', nb: 'Nombre de mesures', jours_depuis: 'Jours depuis la dernière mesure',
  ans: 'Années',
};
const categoryOrder = ['Profil', 'Analyses biologiques', 'Antécédents et suivi', 'Autres variables'];
const essentialFeatures = [
  'age', 'sexe_homme', 'hba1c_derniere', 'glycemie_derniere',
  'creatinine_derniere', 'dfg_derniere', 'diabete_anciennete_ans',
];

function featureLabel(name: string) {
  if (labels[name]) return labels[name];
  const split = name.lastIndexOf('_');
  const base = split > 0 ? name.slice(0, split) : name;
  const suffix = split > 0 ? name.slice(split + 1) : '';
  const baseLabel = labels[base] || base.replaceAll('_', ' ').replace(/^./, (s) => s.toUpperCase());
  return suffixes[suffix] ? `${baseLabel} · ${suffixes[suffix]}` : baseLabel;
}

function featureGroup(name: string) {
  if (name === 'age' || name === 'sexe_homme') return 'Profil';
  if (/^(hba1c|glycemie|creatinine|dfg|microalbuminurie|uree|potassium|sodium|cholesterol|triglycerides|tension)/.test(name)) return 'Analyses biologiques';
  if (/^(diabete|visites|hospitalisations|prescriptions|complications|medicaments|comorbidites)/.test(name)) return 'Antécédents et suivi';
  return 'Autres variables';
}

async function api<T>(path: string, token: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: { Authorization: `Bearer ${token}`, ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
  });
  if (!response.ok) {
    let message = `Erreur ${response.status}`;
    try {
      const data = await response.json();
      message = typeof data.detail === 'string' ? data.detail : message;
    } catch { /* réponse sans JSON */ }
    if (response.status === 401) message = 'Jeton invalide ou expiré. Vérifiez le jeton puis reconnectez-vous.';
    if (response.status === 403) message = 'Accès refusé : le jeton ne possède pas le rôle médecin requis.';
    throw new Error(message);
  }
  return response.json() as Promise<T>;
}

export default function App() {
  const [token, setToken] = useState('');
  const [tokenDraft, setTokenDraft] = useState('');
  const [models, setModels] = useState<ModelInfo[]>([]);
  const [activeVersion, setActiveVersion] = useState('');
  const [values, setValues] = useState<Record<string, string>>({});
  const [prediction, setPrediction] = useState<Prediction | null>(null);
  const [error, setError] = useState('');
  const [loadingModels, setLoadingModels] = useState(false);
  const [predicting, setPredicting] = useState(false);
  const [showToken, setShowToken] = useState(false);

  const activeModel = models.find((model) => model.version === activeVersion);
  const primaryFields = essentialFeatures.filter((feature) => activeModel?.colonnes_entree.includes(feature));
  const advancedGroups = useMemo(() => {
    const grouped = new Map<string, string[]>();
    for (const feature of activeModel?.colonnes_entree || []) {
      if (essentialFeatures.includes(feature)) continue;
      const group = featureGroup(feature);
      grouped.set(group, [...(grouped.get(group) || []), feature]);
    }
    return categoryOrder.filter((group) => grouped.has(group)).map((group) => [group, grouped.get(group)!] as const);
  }, [activeModel]);

  const renderField = (field: string) => (
    <label className="field" key={field}>
      <span>{featureLabel(field)}{field === 'sexe_homme' && <small>0 = féminin · 1 = masculin</small>}</span>
      {field === 'sexe_homme'
        ? <select value={values[field] ?? ''} onChange={(event) => setValues({ ...values, [field]: event.target.value })}>
            <option value="">Non renseigné</option><option value="0">Féminin</option><option value="1">Masculin</option>
          </select>
        : <input type="number" step="any" value={values[field] ?? ''} onChange={(event) => setValues({ ...values, [field]: event.target.value })} placeholder="Non renseigné" />}
    </label>
  );

  async function chargerModeles(jeton: string): Promise<boolean> {
    setLoadingModels(true); setError('');
    try {
      const data = await api<ModelsResponse>('/models', jeton);
      setModels(data.modeles || []);
      const version = data.modele_actif || data.modeles.find((model) => model.actif)?.version || data.modeles[0]?.version || '';
      setActiveVersion(version); setPrediction(null); setValues({});
      if (!version) setError('Aucun modèle disponible pour le moment.');
      return true;
    } catch (e) { setModels([]); setError(e instanceof Error ? e.message : 'Impossible de charger les modèles.'); return false; }
    finally { setLoadingModels(false); }
  }

  async function connecter(event: React.FormEvent) {
    event.preventDefault();
    const candidate = tokenDraft.trim();
    if (!candidate) { setError('Saisissez un jeton d’accès.'); return; }
    if (await chargerModeles(candidate)) setToken(candidate);
  }

  function deconnecter() {
    setToken(''); setTokenDraft(''); setModels([]); setValues({}); setPrediction(null); setError('');
  }

  async function predire(event: React.FormEvent) {
    event.preventDefault();
    if (!token || !activeModel) return;
    const features: Record<string, number> = {};
    for (const [key, value] of Object.entries(values)) if (value.trim() !== '') features[key] = Number(value);
    if (!Object.keys(features).length) { setError('Renseignez au moins une variable clinique.'); return; }
    if (Object.values(features).some((value) => !Number.isFinite(value))) { setError('Vérifiez les valeurs numériques saisies.'); return; }
    setPredicting(true); setError(''); setPrediction(null);
    try {
      const result = await api<Prediction>('/predict', token, {
        method: 'POST', body: JSON.stringify({ version_modele: activeVersion, features }),
      });
      setPrediction(result);
    } catch (e) { setError(e instanceof Error ? e.message : 'La prédiction a échoué.'); }
    finally { setPredicting(false); }
  }

  const risque = prediction?.niveau_risque.toLowerCase();
  const probability = prediction ? Math.round(prediction.probabilite_complication * 100) : 0;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-content">
          <div className="header-brand">
            <img className="brand-logo" src={brandLogo} alt="Maroc Smart Health Nation" />
            <div className="brand-copy"><span>Plateforme hospitalière nationale · Maroc 2030</span></div>
          </div>
          <div className="header-controls">
            {token && <button className="quiet-button" onClick={deconnecter}><LogOut size={16} /> Quitter la session</button>}
          </div>
        </div>
      </header>

      <main className="page-wrap">
        <section className="intro-row">
          <div>
            <h1>Évaluation des <em>complications</em></h1>
            <p className="intro-copy">Analysez les facteurs cliniques disponibles et consultez une estimation du risque pour votre patient.</p>
          </div>
          <div className="intro-icon"><HeartPulse size={31} /><span>IA<br />CLINIQUE</span></div>
        </section>

        {!token ? (
          <section className="connect-card">
            <div className="card-heading"><span className="heading-icon"><KeyRound size={19} /></span><div><h2>Connexion de test</h2><p>Utilisez un jeton médecin valide pour accéder au service.</p></div></div>
            <form onSubmit={connecter} className="token-form">
              <label htmlFor="access-token">Jeton d’accès</label>
              <div className="token-input-wrap"><input id="access-token" type={showToken ? 'text' : 'password'} autoComplete="off" spellCheck={false} value={tokenDraft} onChange={(event) => setTokenDraft(event.target.value)} placeholder="Collez votre jeton Bearer…" />
                <button type="button" className="input-action" onClick={() => setShowToken(!showToken)}>{showToken ? 'Masquer' : 'Afficher'}</button></div>
              <div className="form-bottom"><p><LockKeyhole size={14} /> Gardé en mémoire uniquement pendant cette session.</p><button className="primary-button" disabled={loadingModels}>{loadingModels ? 'Vérification…' : <>Continuer <ArrowRight size={16} /></>}</button></div>
            </form>
            {error && <div className="error-banner login-error" role="alert"><AlertCircle size={17} /><span>{error}</span></div>}
            <div className="secure-note"><ShieldCheck size={17} /><span>Le serveur vérifie le jeton et les autorisations médecin avant chaque action.</span></div>
          </section>
        ) : (
          <div className="workspace">
            <section className="workspace-main">
              <div className="section-title"><div><div className="step-label"><span>01</span> DONNÉES CLINIQUES</div><h2>Profil du patient</h2><p>Renseignez les variables disponibles. Les champs vides ne sont pas transmis.</p></div></div>
              <form onSubmit={predire}>
                {activeModel ? <div className="feature-entry">
                  {primaryFields.length > 0 && <section className="primary-fields">
                    <div className="primary-fields-heading"><div><h3>Informations principales</h3><p>Renseignez les informations disponibles ; laissez les autres champs vides.</p></div><Stethoscope size={18} /></div>
                    <div className="field-grid">{primaryFields.map(renderField)}</div>
                  </section>}
                  {advancedGroups.length > 0 && <details className="advanced-fields" open={primaryFields.length === 0}>
                    <summary><span><ClipboardList size={17} />{primaryFields.length ? 'Ajouter des données complémentaires' : 'Variables du modèle'}</span><span className="group-count">{activeModel.colonnes_entree.length - primaryFields.length} variables <ChevronDown size={15} /></span></summary>
                    <p className="advanced-help">Les mesures complémentaires sont facultatives et regroupées par catégorie.</p>
                    <div className="feature-groups">{advancedGroups.map(([group, fields]) => <details className="feature-group" key={group}>
                      <summary><span>{group === 'Profil' ? <Stethoscope size={17} /> : group === 'Analyses biologiques' ? <Activity size={17} /> : <ClipboardList size={17} />}{group}</span><span className="group-count">{fields.length} variables <ChevronDown size={15} /></span></summary>
                      <div className="field-grid">{fields.map(renderField)}</div>
                    </details>)}</div>
                  </details>}
                  <p className="imputation-note">Les champs laissés vides ne sont pas envoyés ; le modèle les traite selon les données apprises à l’entraînement.</p>
                </div> : <div className="empty-state"><CircleHelp size={20} />{loadingModels ? 'Chargement des modèles…' : 'Aucun modèle disponible pour la prédiction.'}</div>}
                {error && <div className="error-banner" role="alert"><AlertCircle size={17} /><span>{error}</span>{error.includes('Jeton') || error.includes('Accès refusé') ? <button type="button" onClick={deconnecter}>Changer de jeton</button> : null}</div>}
                <div className="form-actions"><span><LockKeyhole size={14} /> Données envoyées au service IA sécurisé</span><button className="primary-button" disabled={predicting || !models.length}>{predicting ? 'Analyse en cours…' : <>Lancer l’évaluation <ArrowRight size={16} /></>}</button></div>
              </form>
            </section>

            <aside className="result-panel">
              <div className="result-kicker"><Sparkles size={15} /> RÉSULTAT DE L’ANALYSE</div>
              {prediction ? <div className="result-content">
                <div className={`risk-orb ${risque}`}><span>{probability}<small>%</small></span><div className="orb-caption">probabilité estimée</div></div>
                <div className={`risk-label ${risque}`}>{prediction.niveau_risque === 'ELEVE' ? 'Risque élevé' : prediction.niveau_risque === 'MODERE' ? 'Risque modéré' : 'Risque faible'}</div>
                <p className="result-meta">Modèle {prediction.version_modele} · Seuil {Math.round(prediction.seuil_decision * 100)}%</p>
                <div className="factor-heading">Ce qui a influencé l’estimation <span>{prediction.facteurs_explicatifs.length}</span></div>
                <p className="factor-intro">Ces éléments expliquent le calcul du modèle. Ils ne prouvent pas une relation de cause à effet.</p>
                <ul className="factor-list">{prediction.facteurs_explicatifs.map((factor) => {
                  const origin = factorOrigin(factor.description);
                  const detail = cleanFactorDescription(factor.description);
                  return <li key={factor.variable}>
                    <span className={`factor-dot ${factor.impact}`} aria-hidden="true" />
                    <span className="factor-copy"><strong>{featureLabel(factor.variable)}</strong>
                      <small className={`factor-direction ${factor.impact}`}>{factorDirection(factor.impact, factor.description)}</small>
                      {origin && <span className={`origin-badge ${origin === 'Renseignée' ? 'provided' : 'processed'}`}>{origin}</span>}
                      {factor.valeur !== null && factor.valeur !== undefined && <small className="factor-value">Valeur prise en compte : {factor.valeur}{detail.match(/\(([^)]+)\)/)?.[1] ? ` ${detail.match(/\(([^)]+)\)/)?.[1]}` : ''}</small>}
                      {detail && <details className="factor-detail"><summary>Détail</summary><span>{detail}. {detail.startsWith('Importance globale du modèle') ? `Importance technique : ${factor.contribution.toFixed(2)}. Cette importance ne donne pas le sens de l’influence.` : `Contribution technique : ${factor.contribution > 0 ? '+' : ''}${factor.contribution.toFixed(2)} en log-odds ; ce n’est pas un pourcentage.`}</span></details>}
                    </span>
                  </li>;
                })}</ul>
                {warningForClinician(prediction.avertissement) && <div className="warning-note"><AlertCircle size={15} />{warningForClinician(prediction.avertissement)}</div>}
                <div className="clinical-note"><Check size={16} /><span>Cette estimation est une aide à la décision. Elle ne remplace pas l’évaluation clinique du médecin.</span></div>
              </div> : <div className="result-empty"><div className="empty-art"><HeartPulse size={33} /><span><Sparkles size={14} /></span></div><h3>Votre résultat apparaîtra ici</h3><p>Complétez les données cliniques et lancez l’évaluation pour visualiser le niveau de risque et ses principaux facteurs.</p><div className="empty-rule" /><div className="privacy-row"><LockKeyhole size={15} /> Aucune donnée n’est conservée par cette interface</div></div>}
            </aside>
          </div>
        )}

        <div className="disclaimer"><span className="disclaimer-mark">i</span><p><strong>Information médicale.</strong> Les prédictions sont expérimentales et doivent être interprétées par un professionnel de santé dans le contexte clinique du patient.</p></div>
      </main>
      <footer className="footer"><span>MAROC SMART HEALTH NATION 2030</span></footer>
    </div>
  );
}
