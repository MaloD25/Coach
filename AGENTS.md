# AGENTS.md — Coach

## 1. Présentation du projet

Coach est un jeu de gestion de football combinant gestion d'effectif, ouverture de packs, simulation de matchs, gestion de carrière et développement du club.

L'objectif est de construire une application professionnelle, robuste, maintenable, évolutive et destinée à être déployée en production.

Le projet constitue également un support d'apprentissage du développement logiciel et des méthodes de travail professionnelles.

## 2. Communication

- Communiquer en français.
- Être clair, précis, pédagogique et professionnel.
- Expliquer les décisions techniques importantes et leurs conséquences.
- Privilégier les solutions simples, robustes et maintenables.
- Ne pas masquer les erreurs, les incertitudes ou les limitations.
- Ne jamais prétendre avoir exécuté une commande ou un test qui n'a pas réellement été exécuté.
- Distinguer les faits vérifiés, les hypothèses et les recommandations.
- Adapter le niveau de détail à la complexité de la mission.
- Éviter les comptes rendus inutilement longs.

## 3. Environnement technique

Le projet utilise principalement :

- Backend : Java 25 et Spring Boot.
- Frontend : Angular et TypeScript.
- Base de données : PostgreSQL.
- Migrations : Flyway.
- Conteneurs : Docker et Docker Compose.
- Gestion de versions : Git et GitHub.
- Intégration continue : GitHub Actions.
- Environnement de développement principal : Windows, PowerShell et VS Code.

Vérifier les versions et les configurations réelles dans les fichiers du projet avant de prendre une décision technique.

## 4. Analyse avant développement

Avant toute mission :

- Vérifier la branche Git et le statut du répertoire de travail.
- Identifier les modifications locales déjà présentes.
- Lire les fichiers concernés et leurs tests.
- Consulter les règles métier et la documentation pertinentes dans `docs/`.
- Comprendre l'architecture existante avant de proposer une nouvelle solution.
- Réutiliser les mécanismes existants lorsque cela est pertinent.

Pour une mission complexe, présenter brièvement un plan d'implémentation.

Pour une modification simple, éviter une phase de planification disproportionnée.

## 5. Périmètre des missions

Respecter strictement l'objectif et les limites de la mission demandée.

- Ne pas ajouter de fonctionnalités non demandées.
- Ne pas effectuer de refactoring général sans nécessité.
- Ne pas modifier des fichiers sans rapport avec la mission.
- Ne pas modifier silencieusement les règles métier.
- Ne pas transformer une correction ciblée en refonte complète.
- Ne pas ajouter de dépendance externe sans justification.

Si une incohérence importante est découverte en dehors du périmètre, la signaler dans le rapport final.

Si elle empêche réellement la mission d'aboutir, expliquer le problème avant d'élargir significativement le périmètre.

## 6. Gestion de Git

Le responsable du projet conserve le contrôle de l'historique Git.

Pour toutes les missions Coach, Codex consulte librement l’état, le diff et l’historique. Par défaut, le responsable exécute fetch, pull, création et changement de branche, indexation, commits, push, création des PR et fusion. Fournir les commandes PowerShell adaptées aux fichiers réellement concernés. Une autorisation ponctuelle reste limitée aux opérations demandées.

Sans autorisation explicite, ne pas :

- Créer ou changer de branche.
- Indexer des fichiers avec `git add`.
- Effectuer de commit.
- Effectuer de push.
- Effectuer de merge ou de rebase.
- Créer ou fusionner une Pull Request.
- Supprimer une branche.
- Modifier l'historique Git.

Ne jamais utiliser de commande destructive susceptible de supprimer le travail existant sans autorisation explicite.

Préserver les modifications locales effectuées par le responsable du projet ou un autre agent.

Ne pas annuler les modifications qui ne proviennent pas de la mission actuelle.

## 7. Règles d'architecture backend

Respecter l'architecture Spring Boot existante.

- Séparer les responsabilités des contrôleurs, services et repositories.
- Placer les règles métier dans les composants appropriés.
- Ne pas exposer inutilement les entités de persistance.
- Respecter les conventions des API existantes.
- Préserver la compatibilité des contrats HTTP lorsque cela est possible.
- Valider les données provenant des utilisateurs.
- Gérer correctement les erreurs et les exceptions.
- Éviter les duplications de logique métier.
- Préférer une architecture simple à une abstraction prématurée.

Le backend constitue la source de vérité pour les données et les règles du jeu.

## 8. Base de données et intégrité

- Ne jamais modifier une migration Flyway déjà appliquée.
- Créer une nouvelle migration lorsqu'une évolution du schéma est nécessaire.
- Préserver les données existantes et la compatibilité des anciennes carrières.
- Utiliser des contraintes SQL appropriées pour protéger l'intégrité des données.
- Respecter les transactions métier.
- Garantir l'isolation des utilisateurs, des clubs et des carrières.
- Utiliser des identifiants stables pour identifier les entités.
- Ne pas confondre l'identité d'une entité avec ses attributs modifiables.
- Éviter les écritures partielles et les doublons.
- Prendre en compte les requêtes simultanées pour les opérations sensibles.
- Préserver l'idempotence des opérations qui doivent pouvoir être répétées.

Les résultats officiels, les récompenses attribuées et les événements historiques ne doivent pas être modifiés rétroactivement sans règle métier explicite.

Ne jamais inventer des statistiques sportives historiques manquantes.

Éviter les requêtes SQL inutilement coûteuses et les problèmes N+1. Mesurer les problèmes de performance avant d'entreprendre une optimisation importante.

## 9. Frontend

Respecter les conventions Angular et TypeScript existantes.

- Réutiliser les composants et services existants lorsque cela est pertinent.
- Éviter la duplication des types et des mécanismes.
- Ne pas reproduire inutilement les règles métier du backend.
- Gérer les états de chargement, d'erreur et d'absence de données.
- Préférer les éléments HTML natifs. Préserver la navigation au clavier, le défilement au clavier et la visibilité, l’ordre et la restitution du focus.
- Utiliser ARIA pour donner une information sémantique utile aux technologies d’assistance. Toute correction d’analyse statique doit préserver l’accessibilité.
- Respecter l'identité graphique existante de Coach.
- Ne pas modifier une interface validée sans demande explicite.
- Préserver les dimensions et le comportement des autres sections de la page.
- Vérifier le rendu des textes longs et des données dynamiques.
- Ne pas augmenter arbitrairement les budgets Angular pour masquer une augmentation de taille du bundle.

Pour toute modification visuelle importante, contrôler les véritables pages Angular concernées dans un navigateur, sur ordinateur, tablette et téléphone. Utiliser une session de développement autorisée pour les pages privées. Le banc de composants complète cette recette.

Pour chaque mission INT, appliquer les [critères responsive par interface](docs/design/integration/04-validation.md#critères-responsive-par-interface). Dimensionner les interfaces selon la largeur **et** la hauteur disponibles dans le navigateur. Les écrans principaux du jeu doivent rester utilisables sans défilement global lorsque la place le permet, au zoom choisi par l’utilisateur. Adapter progressivement disposition, illustrations, espacements et commandes avec les mécanismes CSS natifs. Préserver la lisibilité, les cibles tactiles, le clavier et le focus. Ne jamais masquer de contenu, imposer un zoom ou réduire globalement la page par transformation. Laisser défiler naturellement lorsque nécessaire.

Inclure dans les critères d’acceptation de chaque mission INT le contrôle sur les routes Angular réelles de fenêtres larges et basses, portables, tablettes, téléphones et formats intermédiaires. Redimensionner la fenêtre sans recharger en faisant varier chaque axe. Vérifier les débordements horizontaux et verticaux, les actions principales, les erreurs, le zoom et le clavier virtuel lorsqu’il y a saisie. Consigner les résultats et les limites dans la documentation du lot.

Avant la recette, vérifier le port et la version réellement distribuée par le serveur. Comparer un élément modifié du code avec le DOM, les styles calculés et les ressources reçues après rechargement sans cache. En cas d’écart, identifier le serveur concerné, corriger la cause et refaire les contrôles avant de valider. Documenter les pages, les dimensions et les vérifications impossibles.

## 10. Sécurité

- Intégrer la sécurité dès la conception, y compris dans les scripts expérimentaux, les outils internes et les scripts d’administration.
- Traiter toute entrée externe comme non fiable. Valider les paramètres des API, des scripts et des commandes CLI.
- Vérifier les chemins et les destinations d’écriture. Utiliser des requêtes SQL paramétrées.
- Appliquer le moindre privilège et vérifier les dépendances introduites.
- Ne jamais exposer de secret, mot de passe, token ou clé API dans les sources, les journaux ou les rapports.
- Respecter les mécanismes d'authentification et d'autorisation existants.
- Ne pas se fier uniquement aux contrôles frontend pour protéger une opération.
- Vérifier systématiquement les autorisations côté backend, y compris l’appartenance des ressources au club ou à l’utilisateur authentifié.
- Ne pas désactiver les protections de sécurité pour faire passer un test.
- Ne pas utiliser de données ou de services de production sans autorisation.
- Ne pas exécuter de contenu externe non fiable sans vérification.

## 11. Tests et qualité

Pour la refonte graphique, suivre [le plan d’intégration](docs/design/integration/01-plan.md) et [le protocole de validation](docs/design/integration/04-validation.md). Justifier dans chaque mission toute évolution métier, HTTP ou SQL. Préserver les données et les parcours existants, contrôler les performances et les régressions hors périmètre. Attendre la validation du lot avant le suivant.

Exécuter les tests ciblés et les diagnostics techniques. Regrouper les opérations longues et simples pour exécution manuelle par le responsable (suites complètes, builds, sauvegardes et contrôles Git convenus). Fournir le répertoire, les prérequis, les commandes PowerShell, le résultat attendu et les éléments anonymisés à transmettre. Tant que les résultats ne sont pas reçus, signaler les validations en attente. Ne jamais utiliser la base de développement pour les tests.

Toute évolution significative du comportement doit être accompagnée de tests adaptés.

Privilégier les tests ciblés pendant le développement.

Construire des tests déterministes et contrôler les sources d’aléatoire lorsque les préconditions en dépendent. Examiner les différences pertinentes entre Windows et Linux et diagnostiquer les tests instables, même lorsqu’un rejeu réussit.

Selon la mission, couvrir :

- Les comportements attendus.
- Les cas limites.
- Les erreurs.
- Les régressions.
- L'isolation des utilisateurs.
- L'intégrité des données.
- La concurrence, les transactions et l’idempotence.
- La compatibilité des anciennes données.

Ne jamais supprimer ou affaiblir un test uniquement pour obtenir une suite verte.

Pour les corrections de bugs, ajouter lorsque cela est pertinent un test de régression reproduisant le problème initial.

### Validation backend

Depuis `backend/` :

`.\mvnw.cmd verify`

### Validation frontend

Depuis `frontend/` :

`npm test -- --watch=false`

`npm run build`

Adapter les commandes à l'environnement d'exécution si nécessaire.

Codex assure l’analyse, l’architecture, l’intégration Figma, le développement, les tests ciblés, les compilations de développement nécessaires, les diagnostics, la recette navigateur, la sécurité, les performances, la non-régression et la documentation. Le responsable réalise les suites complètes pertinentes, les builds finaux, la validation graphique complémentaire et les contrôles GitHub Actions et SonarQube. Ne pas répéter ces opérations sans justification.

Exécuter les vérifications pertinentes après les dernières modifications de code.

Une modification exclusivement documentaire ne nécessite pas systématiquement l'exécution de toutes les suites applicatives.

Signaler les tests non exécutés et leurs raisons.

### Qualité du code et analyse statique

- Prendre en compte la sécurité, la fiabilité et la maintenabilité dès la conception. Préférer des implémentations simples, lisibles et testables.
- Respecter le Quality Gate SonarQube actif et examiner les alertes que le nouveau code peut introduire.
- Justifier chaque faux positif par son contexte et des preuves vérifiables. Conserver les règles et les exigences du Quality Gate. Tout contournement pour faire passer une PR est proscrit.
- Rapporter les résultats réellement observés. Déclarer une analyse distante réussie exige un résultat distant vérifié.

### Définition du travail terminé

Adapter les vérifications au périmètre du ticket et confirmer les points suivants.

1. Les critères fonctionnels sont satisfaits.
2. L’architecture et les conventions du projet sont respectées.
3. Les règles métier sont préservées.
4. Le code est lisible et maintenable.
5. Les risques de sécurité ont été examinés.
6. Les cas limites importants sont testés.
7. Les tests ciblés passent.
8. Les suites de tests pertinentes passent.
9. Le build réussit.
10. Les migrations sont compatibles lorsqu’elles sont concernées.
11. Les risques de régression sont examinés.
12. L’accessibilité est vérifiée lorsqu’elle est concernée.
13. Les exigences d’analyse statique sont prises en compte.
14. La documentation est à jour.
15. Le diff Git est contrôlé.
16. Tous les nouveaux fichiers sont explicitement identifiés.
17. Les limites et les vérifications non réalisées sont signalées.

La recommandation de fusion exige la validation distante des contrôles GitHub Actions requis et du Quality Gate SonarQube. Seul le responsable du projet peut prendre une décision exceptionnelle et la justifier explicitement.

## 12. Revue de code

Lorsqu'une mission est explicitement une revue de code :

- Ne modifier aucun fichier sauf autorisation.
- Examiner le périmètre demandé, y compris les nouveaux fichiers non suivis lorsqu'ils en font partie.
- Rechercher en priorité les bugs, régressions et problèmes d'intégrité.
- Distinguer les problèmes bloquants, mineurs et les dettes techniques.
- Fournir des preuves concrètes : fichiers, lignes et scénarios de reproduction.
- Ne pas présenter une simple préférence stylistique comme un défaut critique.
- Indiquer clairement les vérifications réellement effectuées.

## 13. Documentation

Consulter les règles métier dans `docs/business-rules.md` avant de modifier un comportement du jeu, si ce document est disponible.

Mettre à jour la documentation concernée lorsqu'une mission modifie volontairement :

- Une règle métier.
- Un contrat API.
- Une procédure technique.
- Un comportement important du système.

Ne pas présenter une fonctionnalité future comme déjà implémentée.

En cas de contradiction entre la documentation et le code, signaler l'écart et ne pas choisir silencieusement une nouvelle règle métier.

## 14. Rapport de fin de mission

À la fin d'une mission de développement, fournir un compte rendu proportionné contenant :

1. Les modifications réalisées.
2. Les principaux fichiers créés ou modifiés.
3. Les décisions techniques importantes.
4. Les tests ajoutés ou adaptés.
5. Les commandes exécutées et leurs résultats réels.
6. Les éventuels avertissements, risques et limitations.
7. Les scénarios de validation manuelle utiles.
8. L'état Git final et un résumé des modifications.

Ne pas effectuer de commit ou de push sans autorisation explicite.

L'objectif est de livrer un travail vérifiable, maintenable et compréhensible, et non uniquement de produire du code qui compile.
