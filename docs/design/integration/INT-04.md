# INT-04 — Création du club

Branche `feature/int-04-club-creation` issue de `main` à `b7c252c`. Une seule PR prévue après validation. Le stash INT-02 `2af2293` reste séparé. Les corrections de hauteur de la navigation privée sont absentes de cette base.

## Parcours et ressources

La route `/create-club` conserve le menu Profil et les gardes existantes. Le composant mémorise les choix pendant les allers-retours entre Identité, Blason et Maillot. Le focus rejoint le titre de la nouvelle étape. Les transitions des étapes (230 ms), des choix et du dialogue (150 ms) respectent la réduction des mouvements.

Les références sont le [design system](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790), le [MASTER](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983) et les [écrans de création](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-2925). Les quatre SVG du fond C et le stade PNG proviennent de Figma et se trouvent dans `frontend/public/images/club-creation/master/`.

Les composants du jeu rendent les 3 blasons historiques fixes, les 9 personnalisables et les maillots Classique, Rayures et Diagonale. Les palettes du blason et du maillot sont indépendantes. Le dialogue natif propose neuf couleurs et conserve le choix libre. Ce dialogue et les listes natives peuvent différer des menus Figma. La taille apparente des motifs varie avec les marges des modèles du jeu.

## Contrat et sécurité

Le formulaire envoie `supportersName: null`. Vérification statique de CreateClubRequest (taille facultative), ClubService (gestion de null), Club et V6__create_clubs.sql (colonne nullable). Aucun changement des données existantes, du backend, des migrations ou de l’API. Les compétitions restent conditionnées aux options du serveur. Seule la confirmation finale initialise le CSRF puis appelle POST /api/clubs. Pendant la requête, le verrou de chargement bloque les nouvelles soumissions. Le succès redirige vers `/club`.

## Recette locale

Depuis `frontend`, 56 tests réussis dans 5 fichiers avec la commande suivante.

```powershell
npm.cmd test -- --watch=false --include="**/club-creation.spec.ts" --include="**/kit-preview.spec.ts" --include="**/club-logo*.spec.ts" --include="**/club-api.spec.ts"
```

Les tests couvrent notamment les retours, la personnalisation, le corps envoyé, le rejet, la nouvelle tentative, la panne réseau et la redirection. Le test simule les méthodes du dialogue absentes de jsdom. Edge a ouvert le dialogue natif sur la véritable route Angular, avec les réponses API interceptées avant navigation. Aucun compte réel utilisé. Un double clic a déclenché un seul POST simulé avec le champ supporters à null.

Serveur localhost:4200 contrôlé sans cache (DOM, thème master, styles calculés, Barlow et Barlow Condensed, fond et stade). Redimensionnement de la même fenêtre à chaque étape avec Racing Club, Lille, France, Stade des Flandres et le blason Lion. Les captures individuelles et comparatifs restent hors Git.

Les formats de référence sont 320 × 680, 390 × 844, 430 × 932, 768 × 1024, 1024 × 768, 1440 × 810, 1920 × 1080, 1280 × 600 et 1150 × 540. Contrôles supplémentaires à 650 × 880, 944 × 690 et 844 × 390. Le paysage très bas, les noms longs et les erreurs peuvent demander un défilement vertical naturel.

## Avant validation

Le zoom visuel à 150 % avec champ actif et fenêtre réduite simule une contrainte de hauteur. Vérifier encore le clavier virtuel sur téléphone physique. Contrôler la création et la redirection avec un compte neuf en environnement isolé avant toute conclusion sur la persistance réelle. Ne pas utiliser une carrière existante.

Depuis `frontend` avec les dépendances installées, exécuter `npm.cmd test -- --watch=false` puis `npm.cmd run build`. Relever les totaux, les erreurs et les avertissements de budget. GitHub Actions et le Quality Gate SonarQube restent à vérifier sur la future PR.
