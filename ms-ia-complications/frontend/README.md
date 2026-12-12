# Interface `ms-ia-complications`

Interface React autonome pour consulter les modèles et demander une estimation de risque.

## Développement local

Depuis ce dossier :

```bash
npm install
npm run dev
```

Vite sert l'interface sur `http://localhost:5180`. Par défaut, les appels `/api/**` sont relayés directement vers `ms-ia-complications` sur `http://localhost:8008`. Aucun réglage CORS n'est nécessaire en développement : le navigateur appelle Vite, qui relaie la requête au backend.

Pour utiliser une autre adresse d'API, définir `VITE_API_BASE_URL` (ex. `https://api.exemple.ma/api/v1/complications`) et ajuster la cible du proxy Vite. L'URL de base doit pointer vers le préfixe `/api/v1/complications`.

## Jeton de test

Le jeton est gardé dans l'état React en mémoire et ajouté aux requêtes sous la forme `Authorization: Bearer <jeton>`. Il n'est pas écrit dans le stockage navigateur, l'URL ou les journaux de l'interface. Recharger la page ou quitter la session l'efface. Les réponses `401` et `403` sont présentées dans l'interface ; les contrôles d'accès restent effectués par le backend.
