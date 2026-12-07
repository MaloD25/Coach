# PERF-07 — Validation des performances et récompenses

## Retouches avant la PR — PERF-08

Après la révélation, les cartes du podium permettent de consulter les statistiques des trois candidats dans le même panneau. Le lauréat est présélectionné. Le bilan affiche le score final et les parcours sportifs des clubs au cours de la saison concernée. L’API du bilan et la réponse de préparation ajoutent ces parcours à côté du snapshot V37, qui reste immuable. Le résultat sportif d’une équipe ne dépend pas du seuil d’attribution individuelle du bonus. Les composantes du score restent disponibles dans le journal.

Le parcours associe le classement national aux équipes de saison, reconstruit le classement des éditions étrangères à partir des résultats enregistrés, reprend le dernier tour joué en coupe et lit les tableaux éliminatoires officiels de C1 et C3. Les compétitions absentes n’ajoutent aucune ligne et les récompenses historiques sans podium détaillé gardent leur présentation. Aucune migration supplémentaire. Le build Angular mesure **828,77 kB** pour le bundle initial, avec les mêmes six avertissements de budget qu’à la fin de PERF-07.

La recette Edge avec Spring Boot et PostgreSQL 17 isolé a vérifié la révélation 3–2–1, la sélection au clavier et le focus à 1440 × 900, 1024 × 768 et 390 × 844. Elle a observé un seul POST de préparation et aucune requête lors des sélections. `Maven clean verify` donne **519 tests réussis et 1 ignoré sous Windows**. Les tests backend vérifient le parcours calculé à la bonne saison sans modifier le snapshot ni le contenu du journal. Les **404 tests Angular** passent sur 43 fichiers. Le premier passage parallèle avait dépassé le délai sur un test de packs, qui a réussi au rejeu sans modification du test ni de son délai.

## Périmètre et référence

La branche `feature/player-performance-awards` part de `dbc5627`, le SHA de `main` confirmé par `git ls-remote`. Son dernier commit au début de la revue était `c4bd684`. Le working tree était propre et les cinq fichiers ajoutés par PERF-06C étaient suivis. Le diff commité comptait 14 commits et 74 fichiers, avec 5 426 insertions et 110 suppressions.

**Verdict — prête pour ouverture de PR sous réserves.** Aucun blocage identifié après les deux corrections d’affichage. La fusion reste soumise aux contrôles de la PR. La mise en production exige notamment une validation avec le proxy cible.

La revue porte sur les classements de buteurs des quatre compétitions, la simulation et la persistance des championnats étrangers, la transition de carrière, le Ballon d’Or international et sa présentation dans le bilan et le journal. La formule A2-G0.627 et les règles sportives restent inchangées.

## Revue du code et des règles

| Parcours | Constats vérifiés |
|---|---|
| Classements | Les lectures de `CareerPlayerStatisticsService` sont limitées au club authentifié et à la saison demandée. Le classement lit les relevés officiels, conserve les égalités à la limite du Top 20 et expose la couverture. Les tests distinguent les buts du jeu, y compris en prolongation, et les tirs au but. Ils couvrent les saisons historiques, les cases vides et la couverture partielle. |
| Championnats étrangers | `CareerForeignLeagueSimulator` sélectionne les effectifs figés, génère les journées et délègue la persistance au repository. L’édition déjà enregistrée est relue. `ForeignLeagueTable` départage par points, différence de buts et buts marqués avant son critère stable. Les contraintes et les tests rejettent les doublons, les relevés incohérents et les résultats partiels. La transition fournit les classements officiels au calcul des qualifications suivantes. |
| Ballon d’Or | `InternationalBallonOrRepository` contrôle les éditions et les couvertures. `InternationalBallonOr` classe par score non arrondi et critères stables, agrège par identité de saison et prend les postes joués en compte. La revue a confirmé le barème 55/15/10/20, les seuils 26/14/6, les échelles 0,627/0,58/0,50, les coefficients 1/0,8/1,3/1,75, les minima de 1 800 minutes et 20 apparitions, le seuil de 30 % pour les trophées et le plafond de régularité à 80 %. |
| Bilan et journal | Le résultat est préparé sous verrou du club et le snapshot V37 est immuable. Le journal rapproche l’article et la récompense par les clés de saison, de club et de distinction. La publication appartient à la transaction de transition. Les composants Angular lisent les données officielles, affichent les cas pilotes ou historiques et annulent les abonnements et temporisateurs à la sortie du bilan. |

## Anomalie corrigée

**Haute — score des finales européennes après prolongation.** `EuropeanMatchRules.Result` inclut les buts des prolongations dans le total et `ChampionsLeagueCalendarRepository.saveScore` enregistre ce total dans `home_goals` et `away_goals`. Le panneau partagé C1/C3 ajoutait encore les colonnes de détail. Après alignement du test sur le véritable DTO, le scénario reproduisait **2–0 à l’écran pour un score officiel de 1–0**. La correction affiche directement le total officiel. Le test vérifie les cas à 90 et 120 minutes, la séance de tirs au but et le vainqueur. Les tests du tableau couvrent séparément le cumul et l’ordre domicile/extérieur du retour.

**Faible — libellé des buteurs du bilan.** La recette a reproduit la mention « seuls les buts […] lors des matchs en direct » sur une carrière jouée entièrement via les simulations rapides, alors que le bilan en affichait les buteurs. Le texte couvre maintenant les deux modes et précise que certaines anciennes rencontres peuvent manquer de relevés. Le test du bilan vérifie le nouveau libellé.

## Migrations et accès

- V36 ajoute le stockage des éditions et relevés étrangers. V37 ajoute le snapshot JSONB et les contrôles d’ordre, d’identité, de version et d’immutabilité. Aucun changement de migration dans PERF-07.
- Le scénario Flyway sur PostgreSQL 17 démarre en V35 avec une carrière existante, migre vers V36 puis V37 et compare les données historiques. Les tests de rollback provoquent des échecs pendant la simulation, l’attribution, la publication et la création de la saison suivante.
- Les GET du bilan et des buteurs sélectionnent une saison du club authentifié. La préparation et la transition sont protégées par Spring Security et le jeton CSRF. Les requêtes d’accès utilisent des paramètres SQL. Le journal sélectionne le club depuis le principal et ne propose pas de route publique pour les podiums.
- Gitleaks 8.30.1 a analysé les 14 commits entre `origin/main` et `HEAD`, avec masquage intégral, et n’a signalé aucune fuite. Le diff ne contient aucun export de catalogue, binaire ni rapport temporaire. Les scripts de calibration travaillent depuis la racine calculée à partir de leur propre chemin. Ils écrivent dans un nouveau répertoire temporaire privé à partir d’un nom de campagne validé. La campagne de calibration n’a pas été relancée lors de cette validation.

## Recette avec le backend réel

Angular compilé a été servi derrière un relais HTTP local vers le véritable Spring Boot. Le backend utilisait un conteneur PostgreSQL 17 créé pour la recette, accessible uniquement en loopback. Flyway a appliqué les 37 migrations sur la base vierge. Les importateurs Coach ont chargé successivement les organisations et les joueurs depuis l’export CAT-09C existant, soit **5 championnats, 96 clubs et 2 977 joueurs**. Toutes les créations et tous les matchs du parcours ont utilisé les commandes métier de Coach. Les comptes ont été inscrits et authentifiés par HTTP, puis la session a été utilisée dans Edge. Les carrières personnelles et le quota API-Football sont restés intacts.

| Scénario | Résultat |
|---|---|
| Carrière française, départ en C1 | 14 matchs nationaux, 3 de coupe et 6 de C1 du côté du club utilisateur, joués en simulation rapide. Le bilan affichait le classement national, la coupe, le parcours européen, le palmarès, les buteurs et le solde de navigation. Avant la révélation, aucune carte ni publication. Edge a vérifié la révélation 3–2–1, les statistiques, l’actualisation, la réutilisation et la transition. Le club, 3e en championnat, s’est qualifié pour la C1. Les nouvelles éditions avaient 24 participants en C1 et 16 en C3. Le snapshot du bilan historique lu par API et celui du journal étaient structurellement identiques au podium révélé. |
| Carrière anglaise, départ en C3 | Saison terminée via les API métier, puis transition directe sans cérémonie ni préparation préalable. Le snapshot et l’article ont été produits à la transition et relus à l’identique. |
| Carrière allemande, préparation et transition simultanées | Deux requêtes indépendantes ont abouti avec le même podium que l’article. Le verrou du club a sérialisé les traitements. La vérification a porté sur ces deux requêtes HTTP, avec le blocage de la concurrence dans un même écran couvert par les tests Angular. |
| Carrières espagnole et italienne, préparations simultanées | Deux résultats `AVAILABLE`, isolés et relisibles, sans article avant la transition. Le test Edge a ensuite confirmé le nouveau libellé des buteurs sur le build final. |
| Accès et idempotence | La préparation sans jeton CSRF a renvoyé 403. La lecture et la préparation d’un bilan appartenant à l’autre club ont renvoyé 404. La transition redemandée sur la nouvelle saison inachevée a renvoyé 409. |

Les quatre classements ont répondu en HTTP 200 sur la carrière française. La couverture était de **56/56** en championnat, **7/7** en coupe, **101/101** en C1 et **29/29** en C3. Les longueurs observées étaient de 20, 12, 20 et 47 joueurs. Les égalités au rang limite expliquent qu’un Top 20 puisse contenir davantage de lignes.

Le parcours navigateur, la transition sans cérémonie et la concurrence préparation–transition ont également réussi avec le JAR recompilé par `clean verify`, sur un nouveau PostgreSQL isolé. Dans ce rejeu, la carrière française a terminé 4e et s’est qualifiée en C1. Les quatre classements ont gardé la même couverture. Les trois carrières ont conservé les mêmes volumes de matchs et de relevés étrangers que lors du premier passage.

Edge a vérifié la cérémonie sur l’API réelle à 1440 × 900, 1024 × 768 et 390 × 844. Le parcours a couvert le mouvement réduit, l’ouverture au clavier et l’absence de débordement horizontal constatée sur le podium et le lecteur. Les captures locales sont conservées sous `%TEMP%/coach-perf07/real/`. Le lecteur d’écran reste à vérifier. Les matchs en direct, les tirs au but et les scénarios historiques sans récompense sont couverts par les tests existants. La recette totale au navigateur a joué des matchs rapides.

## Mesures

Les temps HTTP comprennent Spring, PostgreSQL, le commit pour les écritures et le relais local. Ce sont des mesures ponctuelles sur la même machine que les tests, sans proxy de production.

| Mesure | Résultat |
|---|---:|
| Préparation via Edge, carrière française | 13 931 ms, puis 12 084 ms avec le JAR recompilé |
| Consultation du bilan historique contenant le snapshot | 37 ms, puis 86 ms |
| Transition après préparation, via Edge | 475 ms, puis 481 ms |
| Transition sans préparation, carrière anglaise | 12 051 ms, puis 11 630 ms |
| Préparation et transition concurrentes du même club | 15 846 et 19 581 ms, puis 10 039 et 11 530 ms |
| Préparations simultanées de deux clubs | 21 518 ms au total, 21 514 et 21 017 ms par requête |
| Saison française, charge étrangère | 1 446 matchs, 31 812 relevés, 869 identités satisfaisant les deux minima |
| Saison anglaise, charge étrangère | 1 372 matchs, 30 184 relevés, 847 identités satisfaisant les deux minima |
| Taille de la valeur JSONB, sur les trois podiums | 1 158 à 1 190 octets |
| Somme des tailles de lignes de performances étrangères, saison française | 2 307 237 octets, en dehors des index |

Les éditions étrangères françaises ont donné 34 journées en Bundesliga et 38 dans chacun des trois autres championnats simulés. Le nombre de paires domicile–extérieur distinctes était égal au nombre de rencontres et tous les scores étaient renseignés. Les tests reconstruisent les classements, vérifient les champions et contrôlent les relevés. Pour la décomposition interne, les mesures synthétiques de `CareerCalendarSchemaTest` donnent **12,46 s** pour simuler et persister 1 446 matchs dans le scénario de test, **54,5 ms** pour la reconstruction, **73,4 ms** pour la relecture, **307,6 ms** pour lire et agréger 33 198 relevés et **1,8 ms** pour classer 858 candidats. La phase de persistance seule n’a pas été chronométrée. Pour CPU et mémoire, le relevé après la recette indiquait **0,60 %** et **108,3 MiB** pour PostgreSQL et un ensemble de travail de **351 MiB** pour Java. Ces valeurs instantanées ne décrivent pas les pics.

## Vérifications d’interface et de non-régression

Edge a rejoué les fenêtres du championnat, de la coupe nationale, de la C1 et de la C3 à 1440 × 900, 1024 × 768 et 390 px de large, sur données simulées pour cette partie. Le contrôle a porté sur le focus, les états vide et partiel des buteurs, le défilement dans les tableaux et les contrastes des thèmes. Les tests Angular couvrent les erreurs et nouvelles tentatives, les réponses tardives, le nettoyage des temporisateurs, l’animation passée ou réduite et les podiums incomplets. La suite intégrale couvre également les parcours de connexion, effectif, packs, composition, calendrier, matchs, palmarès et boutique selon les scénarios existants.

Le bilan de saison affiche les résultats sportifs et le solde courant via la navigation privée. Il ne dispose pas d’un relevé financier historique propre à la saison. L’API permet de relire un bilan historique, tandis que le journal et ses archives restent l’accès utilisateur au podium publié.

## Suites backend, frontend et CI

| Commande | Résultat |
|---|---|
| `.mvnw.cmd clean verify` | 518 tests recensés, 517 réussis, 1 ignoré, aucun échec ni erreur, build réussi. Le test de liens symboliques du contrôleur de logos a été ignoré parce que le compte Windows ne pouvait pas créer de lien. Le premier passage interrompu a été rejoué intégralement à la reprise. |
| `npm test -- --watch=false --include=**/champions-league-panel.spec.ts` | 2 réussites et 1 échec avec le DTO corrigé avant le correctif. 3 réussites après le correctif. |
| `npm test -- --watch=false` | 403 réussites sur 43 fichiers. |
| `npm run build` | Bundle initial de 828,17 kB contre 828,16 kB à la référence. Les six avertissements existants restent présents et aucun seuil n’a été relevé. |

GitHub Actions utilise également les commandes Angular ci-dessus, après une installation verrouillée par `npm ci --ignore-scripts`. La CI exécute `./mvnw --batch-mode clean verify` sous Linux avec Java 25 et PostgreSQL 17. La validation locale cible le même cycle Maven via le wrapper Windows. Les checks GitHub de la future PR restent à obtenir.

## Vérifications restantes

- Vérifier les délais HTTP, du proxy et la mémoire sous une charge représentative du déploiement. La préparation a dépassé 20 secondes en concurrence sur la machine de recette. Les temps relevés ne fournissent ni percentile ni capacité de production.
- Tester la cérémonie et les archives avec un lecteur d’écran. L’actualisation pendant l’appel de préparation est couverte par les mécanismes de relecture et les tests frontend de requête tardive. La recette réelle a actualisé après la révélation.
- Obtenir les contrôles de la future PR sous Linux. Le catalogue complet utilisé localement est un export distinct de la branche et sa diffusion dépend des droits documentés dans `docs/catalog-final.md`.

## Diff local après validation

Quatre fichiers Angular sont modifiés. Le panneau européen et son test portent la correction des prolongations. Le template du bilan et son test portent celle du libellé des buteurs. `git diff --stat` compte 14 insertions et 7 suppressions sur ces quatre fichiers. Le rapport est le seul nouveau fichier non suivi. Le diff des fichiers suivis depuis `origin/main` porte sur 76 fichiers, avec 5 440 insertions et 117 suppressions. Gitleaks en mode `stdin` n’a signalé aucune fuite dans le diff local et le rapport. L’historique Git reste au commit `c4bd684`.

## Proposition de Pull Request

**Titre** — `feat(career): classements de buteurs et Ballon d’Or international`

Cette branche ajoute les classements de buteurs des compétitions nationales et européennes, la simulation persistée des quatre championnats étrangers à la clôture et leur prise en compte dans les qualifications suivantes. Elle attribue le Ballon d’Or international selon A2-G0.627 lorsque la couverture est complète. Le bilan permet de découvrir le podium, puis le journal publie le même résultat à l’ouverture de la saison suivante. La branche corrige aussi l’affichage du score des finales européennes après prolongation.

Les migrations Flyway **V36 et V37** ajoutent les données étrangères et l’instantané immuable du podium. Les anciennes récompenses restent consultables avec les informations déjà enregistrées. Les résultats des suites et de la recette, les captures et les mesures figurent dans ce rapport. Les exports complets de catalogue restent locaux.

Avant déploiement, vérifier la présence du catalogue autorisé, tester les migrations sur une restauration PostgreSQL et mesurer les délais avec le proxy cible. Sauvegarder la base avant l’ouverture des écritures. En cas de retour arrière, privilégier le rétablissement du binaire précédent avec le schéma conservé si cette compatibilité a été validée. Si une restauration pré-migration est nécessaire, suspendre les écritures, identifier et traiter les données créées depuis la sauvegarde, puis restaurer et vérifier les carrières. Éviter les scripts inverses improvisés sur des migrations Flyway appliquées.
