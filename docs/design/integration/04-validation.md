# 04 — Sécurisation et validation par lot

## Situation locale et séquence proposée

feature/responsive-ui à 7a7da3b, cinq commits devant main local a3321d5, zéro derrière. Aucun suivi distant affiché pour la branche par git branch -vv. Pas de fetch effectué. 23 fichiers suivis modifiés, 450 insertions et 151 suppressions hors fichier non suivi. Index vide. Le fichier frontend/src/app/pages/club-match/match-compact.css est non suivi et doit impérativement accompagner ses consommateurs. Autres travaux dans docs/responsive-audit.md, création, vie et historique, journal, archives, boutique, stade, vitrine, direct et séance, carte partagée et tests.

1. Après accord, garder l’arbre actuel intact jusqu’à revue du diff, des fichiers non suivis et du périmètre des tests. Avant toute manipulation, sauvegarde locale privée du diff binaire et du CSS non suivi, vérifier empreintes et restauration en copie isolée. Une branche seule ne sauvegarde pas ce travail. Ne pas nettoyer, réinitialiser ou basculer une branche sale.
2. Sur autorisation explicite, valider le responsive sur sa branche. Séparer par unités compilables vie/boutique puis match/séance avec leurs tests et la documentation associée. Examiner la carte partagée et la création avant attribution. Indexer par chemin, contrôler le diff indexé et le statut final. Vérifier la base distante avant PR dédiée. Ne pas mélanger le responsive et INT-01.
3. Après intégration approuvée de cette base, une branche courte par lot, par exemple feature/int-01-socle, puis feature/int-02-navigation. Branches fonctionnelles indépendantes pour F1 à F4. Un commit atomique par changement vérifiable, tests associés. PR par lot avec captures, contrats, poids, risques et procédure de retour. Pour les lots longs, sous-PR 09a/b/c. Éviter les chaînes de branches non validées. Aucun commit, publication ou fusion automatique.
4. Retour arrière après autorisation par correction isolée ou inversion du lot. Pour les données, déployer d’abord le contrat compatible, puis le client, conserver les colonnes durant un retour client. Nouvelle migration corrective si nécessaire, jamais de modification d’une migration appliquée.

## Protocole reproductible

Avant chaque lot, conserver la référence Git, les versions, les tests ciblés existants, les mesures et captures de départ sur données locales fixes. Relever les défauts déjà présents. Utiliser mêmes données, polices chargées, zoom 100 %, mêmes navigateurs et densité. Comparer à la fois au MASTER pour les vues touchées et à la base pour les autres.

| Format | Contrôle déterminant |
|---|---|
|320 × 680|noms longs, clavier, score double, menu et bas sûr|
|390 × 844|quatre colonnes, compteur, ticket sous le mois, actions compactes|
|430 × 932|fil plus haut, libellés, absence d’étirement|
|768 × 1024|navigation haute, sept colonnes, fenêtre calendrier|
|1024 × 768|paysage D, fil central si place, tireur latéral|
|1440 × 810|navigation 80, scène 730, trois colonnes du direct et pages longues|

Tester aussi ±1 autour de 521, 760/761, 780, 860, 1100, 1200 et 1250 selon la vue, paysage de hauteur ≤480 et rotation. Contrôler zoom 200 %, contraste sur palettes claires et sombres, Tab et Maj+Tab, Entrée, Espace, flèches, Échap, défilement, toucher, absence de survol obligatoire et restitution du focus. Chrome/Edge puis Safari iOS et Android si disponibles. Identifier explicitement ce qui a seulement été simulé.

- Angular. Depuis frontend, exécuter npm test -- --watch=false --include="src/app/pages/club-match/club-match.spec.ts" en adaptant la cible puis npm test -- --watch=false et npm run build. Garder les tests des consommateurs de composants partagés. Simuler délai, vide, erreurs 401/403/409/5xx, coupure après envoi, reprise, double clic et réponse tardive. Aucune répétition aveugle d’une mutation.
- Animation. Horloge contrôlée et fixtures stables. Comparer début, points clés et fin. Interrompre, changer de route et de vitesse, revenir d’arrière-plan. Tester préférence système et profil indépendamment. Vérifier une seule annonce et aucun double effet. Pour INT-09 rejouer les 66 cas de la matrice 285:34056.
- Spring. Si contrat ou logique touché, exécuter depuis backend .\mvnw.cmd verify avec base de test isolée. Tester contrôleur, service, repository et migrations PostgreSQL sur base vide et copie de test antérieure. Deux comptes, clubs et carrières, accès croisés refusés, concurrence, idempotence, rollback et anciennes saisons. Contrôler les différences Windows/Linux.
- Performance. Comparer trois chargements à froid et à chaud sur même profil réseau et matériel, médiane des octets transférés, requêtes, LCP, CLS, interactions, frames perdues et mémoire après boucles de navigation. Inspecter 404, MIME, fontes et images hors écran. Budgets initial 1 MB / 1,5 MB et anyComponentStyle 20 / 30 kB à conserver. Contrôler séparément public, non couvert par ces seuls budgets.
- Sortie. Parcours inscription → création → effectif → packs → calendrier → direct → vie → bilan → saison suivante, plus compte sans club et reprise ancienne carrière. Captures comparées, écarts documentés par taille, aucun défaut bloquant, commandes et résultats consignés, git diff --check et statut incluant nouveaux fichiers. Validation humaine obligatoire avant lot suivant. Vérifier GitHub Actions et Quality Gate SonarQube distants avant toute recommandation de fusion. Un succès local ne les remplace pas.
