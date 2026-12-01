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

- Backend : Java 21 et Spring Boot.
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
- Prévoir des interactions accessibles.
- Respecter l'identité graphique existante de Coach.
- Ne pas modifier une interface validée sans demande explicite.
- Préserver les dimensions et le comportement des autres sections de la page.
- Vérifier le rendu des textes longs et des données dynamiques.
- Ne pas augmenter arbitrairement les budgets Angular pour masquer une augmentation de taille du bundle.

Pour les modifications visuelles importantes, vérifier si possible le rendu réel dans un navigateur.

## 10. Sécurité

- Ne jamais ajouter de secret, mot de passe, token ou clé API dans le repository.
- Respecter les mécanismes d'authentification et d'autorisation existants.
- Ne pas se fier uniquement aux contrôles frontend pour protéger une opération.
- Vérifier côté backend l'appartenance des ressources au club ou à l'utilisateur authentifié.
- Ne pas désactiver les protections de sécurité pour faire passer un test.
- Ne pas utiliser de données ou de services de production sans autorisation.
- Ne pas exécuter de contenu externe non fiable sans vérification.

## 11. Tests et qualité

Toute évolution significative du comportement doit être accompagnée de tests adaptés.

Privilégier les tests ciblés pendant le développement.

Selon la mission, couvrir :

- Les comportements attendus.
- Les cas limites.
- Les erreurs.
- Les régressions.
- L'isolation des utilisateurs.
- L'intégrité des données.
- La concurrence et les transactions.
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

Exécuter les vérifications pertinentes après les dernières modifications de code.

Une modification exclusivement documentaire ne nécessite pas systématiquement l'exécution de toutes les suites applicatives.

Signaler les tests non exécutés et leurs raisons.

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