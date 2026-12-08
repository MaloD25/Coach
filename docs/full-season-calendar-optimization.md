# SEASON-09B — Optimisation PostgreSQL, fixtures et logos

## Référence et périmètre

Le [rapport SEASON-09A](full-season-calendar-performance-audit.md) identifie le coût des insertions individuelles de performances, des validations Hikari après arrêt de PostgreSQL, et le poids des PNG dans le calendrier. La comparaison prend le commit `3d4e865` comme référence. Le catalogue CAT-09C est importé hors ligne dans un PostgreSQL 17 jetable. Les configurations de sécurité et d’adoption, la formule A2, les règles sportives et les barèmes économiques restent inchangés. Flyway reste en V39.

## Écritures de performances

`JdbcTemplate.batchUpdate` regroupait les paramètres côté Java mais PostgreSQL exécutait encore un INSERT par joueur. Le repository central utilise désormais un INSERT paramétré à plusieurs lignes, de 128 lignes au maximum, soit 1 024 paramètres. Les petits lots et les fins de lot utilisent le même mécanisme. Les SQL ne contiennent que des groupes de placeholders construits à partir du nombre de lignes. Les données restent des paramètres JDBC. Les ligues étrangères transmettent leurs performances par flux après validation des scores et écriture de la couverture, ce qui évite de matérialiser une deuxième liste de toutes les lignes.

Les contraintes de clés, de composition et de cohérence de la couverture s’appliquent à chaque ligne. Les insertions ne tolèrent aucun conflit supplémentaire. La transaction englobante continue de couvrir les scores, la couverture, les performances et les récompenses. Un échec dans un lot partiel annule les lots déjà réussis, les fixtures et l’édition étrangère. Les capacités de rejeu restent celles du contrat existant. Une préparation déjà officielle relit le podium, tandis qu’un POST de transition répété une fois la saison suivante créée reçoit un conflit et ne génère aucune saison de plus.

La réécriture globale des batches du pilote et un nouvel index ont été écartés. Le changement est localisé à l’écriture dominante identifiée. L’augmentation de la taille des lots au-delà de 128 demanderait de mesurer le coût des paramètres et le gain marginal. Aucune contrainte temporelle ne s’ajoute à la CI.

## PostgreSQL de test

Les fixtures Spring avaient une source de données attachée à un conteneur géré indépendamment par JUnit. Le cache Spring pouvait donc garder Hikari actif après l’arrêt du conteneur. `@IsolatedPostgres` attribue la base à son contexte Spring et garde une clé distincte pour chaque classe qui possédait auparavant sa propre base. Les dépendances de destruction imposent la fermeture du datasource et de Flyway avant PostgreSQL. Ces contextes à portée de classe sont fermés dès la fin de leur fixture pour libérer les ressources. Le test Flyway autonome garde sa gestion JUnit. Les seuils de journalisation et les délais Surefire restent inchangés.

## Logos

L’API JSON contient des références de logos. Les octets PNG proviennent d’une route HTTP authentifiée distincte. Le composant partagé demande maintenant la variante 64 pixels à cette même route. Le générateur hors ligne lit uniquement les PNG localement installés, conserve l’alpha et publie les miniatures plus légères sous une clé liée au contenu de l’original. Si le PNG est remplacé, la clé change. Si la variante manque, une seule requête suffit pour recevoir l’original. Les blasons personnalisés et le remplacement par le blason générique fonctionnent avec les mêmes chemins. La route et le cache `no-store` restent soumis à la politique existante. Aucune infrastructure externe et aucun traitement d’images à la demande ne sont nécessaires. La [procédure d’installation](club-logos.md) décrit le prétraitement.

Sur les 96 originaux du répertoire local, 95 variantes ont été installées dans une copie de recette. Un deuxième lancement en a installé zéro. En incluant l’unique repli vers son original, le volume passe de **3 494 790 à 662 139 octets** pour ces mêmes identifiants, soit **81,1 % de moins**. Les couleurs, les liens vers l’original et l’identification des clubs dans les réponses métier sont indépendants du choix de taille.

## Protocole avant/après

Même poste Windows, Ryzen 5 7520U, Docker Desktop, Java 25.0.1, deux JVM à `-Xms256m -Xmx768m`, bases neuves PostgreSQL 17 et même export CAT-09C. Pour chaque version, le script de SEASON-09A mesure d’abord les premières créations, puis une campagne de neuf carrières et onze clôtures. Il exécute un parcours séquentiel et un groupe de deux carrières simultanées par format. Dans le groupe concurrent, une carrière prépare son podium explicitement et l’autre le prépare pendant sa transition. Les réponses HTTP incluent le commit. Les chronométrages à froid correspondent à la première création avec une JVM neuve pour LEGACY et FULL_18. FULL_20 utilise ensuite la même JVM que FULL_18. Les compteurs `pg_stat_statements` repartent de zéro après les lectures à froid. Le relevé mémoire correspond au pic de mémoire résidente du processus, hors conteneur PostgreSQL.

Les résultats sportifs ne sont pas imposés aux vraies API. Les deux campagnes utilisent les mêmes formats, pays et choix européens, avec des tirages indépendants et des volumes proches. Les temps des commandes longues ont peu de répétitions. La compilation et certains tests tournent sur le même poste. Les gains sont donc des observations locales. Les rapports distinguent le nombre d’exécutions et les lignes traitées par PostgreSQL du nombre de requêtes HTTP.

Pour reproduire, utiliser le [protocole SEASON-09A](full-season-calendar-performance-audit.md#reproduction) avec deux JAR distincts. Exécuter `node scripts/benchmarks/season-http.mjs --cold-only`, puis `SELECT pg_stat_statements_reset();` sur la base de recette avant de lancer `node scripts/benchmarks/season-http.mjs` sans option. Collecter `season-storage.sql` et sommer `calls`, `total_exec_time` et `rows` dans `pg_stat_statements` pour les requêtes commençant par `INSERT INTO career_match_performances`. Pour les logos, configurer le stockage des originaux sur la référence et une copie des mêmes originaux avec leurs variantes sur la version optimisée. Rejouer `season-browser.mjs` avec le build correspondant et un profil Edge neuf. Le script relève aussi la taille effectivement transférée, en-têtes compris.

## Résultats PostgreSQL et HTTP

| Écritures de performances | Référence | Optimisé | Écart |
|---|---:|---:|---:|
| Lignes traitées | 377 278 | 376 926 | −352 (−0,09 %) |
| Exécutions SQL | 377 278 | 6 561 | −370 717 (−98,3 %) |
| Temps SQL cumulé | 234,48 s | 119,07 s | −115,41 s (−49,2 %) |

Les deux campagnes ont clôturé onze saisons, avec 1 332 et 1 328 réponses mesurées. Le volume de lignes est comparable malgré des parcours sportifs différents. Le temps SQL est une somme serveur sur toutes les exécutions. Il ne représente ni le temps mural d’une préparation, ni le nombre de voyages sur le réseau JDBC. Les mêmes contraintes et index sont utilisés. Les pics de mémoire résidente restent proches entre les deux campagnes, autour de 506 à 523 Mio par JVM.

### Opérations longues et rapides

Les valeurs sont les durées HTTP en secondes, de la référence vers l’optimisé. Chaque mesure longue représente un essai par format et condition.

| Opération | LEGACY | FULL_18 | FULL_20 |
|---|---:|---:|---:|
| Préparation seule après échauffement | 13,79 → 15,20 | 24,63 → 14,49 | 18,19 → 12,69 |
| Préparation explicite pendant la transition d’une autre carrière | 45,56 → 18,50 | 25,71 → 13,32 | 26,23 → 13,26 |
| Transition concurrente sans podium | 49,05 → 19,09 | 26,18 → 14,24 | 28,90 → 13,61 |
| Transition séquentielle avec podium | 1,38 → 0,98 | 3,03 → 0,70 | 0,84 → 0,82 |
| Transition concurrente avec podium | 3,33 → 1,17 | 0,87 → 1,09 | 1,85 → 0,82 |
| Rapide séquentiel, médiane | 0,32 → 0,33 | 0,50 → 0,46 | 0,69 → 0,42 |
| Rapide à deux carrières, médiane | 0,52 → 0,54 | 0,75 → 0,42 | 0,59 → 0,44 |

Sans podium, le gain observé est de **29,97 s en LEGACY (61 %), 11,94 s en FULL_18 (46 %) et 15,29 s en FULL_20 (53 %)**. La préparation séquentielle LEGACY a pris 1,41 s de plus dans son unique essai. Les opérations sans préparation internationale n’exercent qu’une petite partie du changement et leurs écarts varient selon le format. Les simulations rapides séquentielles comptent 16 observations par version en LEGACY, 34 en FULL_18 et 38 puis 39 en FULL_20. Les p95 séquentiels des formats complets passent de 1,34 à 0,71 s et de 1,35 à 0,82 s.

Les premières initialisations ont pris 0,88 → 0,79 s en LEGACY, 1,45 → 2,35 s en FULL_18 et 1,11 → 1,00 s en FULL_20. La création initialise le calendrier et n’est pas le chemin d’écriture massive. Une seule mesure par format ne permet pas de déduire une évolution de l’initialisation. Le maximum observé de 19,09 s pour une transition optimisée sans podium reste à confronter à la marge du proxy de déploiement.

## Mesures navigateur des logos

Les deux builds Angular réels utilisent Edge headless, le backend et le catalogue local. Les relevés incluent l’ouverture du classement complet de 20 clubs. Les navigations suivantes réutilisent le même profil. Les API d’images appliquent toujours `no-store`, y compris quand les ressources statiques du build peuvent déjà être en cache.

| Taille | Navigation et ouverture du classement | Réponses API | Octets API décodés | Octets API transférés |
|---|---:|---:|---:|---:|
| 1440 × 900 | 3 078 → 1 120 ms | 17 → 15 | 493 134 → 95 694 | 498 234 → 100 194 |
| 1024 × 768 | 1 102 → 791 ms | 19 → 16 | 540 174 → 105 741 | 545 874 → 110 541 |
| 390 × 844 | 893 → 694 ms | 9 → 11 | 148 966 → 72 483 | 151 666 → 75 783 |

À 1440 × 900, les **sept mêmes logos** apparaissent dans les deux relevés. Leurs corps décodés passent de **355 535 à 49 190 octets** (−86,2 %). Le navigateur conserve une seule requête par logo affiché. Les nombres de réponses observés varient avec les chargements déjà terminés au moment du relevé. Les durées de navigation mélangent rendu, logo, API et charge locale. L’essai de référence a coïncidé avec une partie de la campagne HTTP, tandis que le relevé optimisé a suivi sa clôture. Les volumes sur les mêmes images sont donc la comparaison la plus solide. Le test vérifie les 20 lignes et l’absence de débordement horizontal du document aux trois dimensions.

## Points à vérifier pendant SEASON-10

- Tester le délai du reverse proxy réellement utilisé avec la préparation et la transition concurrentes. Après une réponse perdue, relire la saison courante et le podium avant une reprise manuelle. Aucune file d’attente ni augmentation de délai n’est livrée ici.
- Installer les variantes à partir des seuls originaux autorisés sur l’environnement retenu. Vérifier les logos réels et personnalisés et le repli générique en recette. Aucun prétraitement ni appel externe n’est requis au démarrage du serveur.
- Conserver la borne Angular de 25 et les tests de rejeu sur des saisons successives. Vérifier GitHub Actions et le Quality Gate SonarQube avant fusion.

## Validation finale

| Contrôle | Résultat |
|---|---|
| Maven ciblé | 13 réussis, 1 ignoré sous Windows |
| `mvnw.cmd -o verify` | 600 réussis, 1 ignoré sous Windows, aucune erreur |
| Angular complet | 414 réussis |
| Build Angular | Réussi, 834,45 kB initiaux, seuils et avertissements de budget préservés |
| Tests Python du collecteur PNG | 8 réussis, 1 ignoré sous Windows |
| Générateur de miniatures | 95 variantes, puis aucune création au rejeu |
| Edge | Deux builds réels, trois dimensions, 20 lignes de classement et aucun débordement horizontal constaté |

Dans la suite backend complète, les avertissements « Failed to validate connection » passent de **77 à 0**. Les 17 pools du rejeu complet signalent une fermeture. Aucun rapport de vidage Surefire produit. Le temps global observé passe de **13 min 46 s à 11 min 49 s**, avec variation de charge locale et changement simultané du coût des écritures. Cette différence ne peut pas être imputée entièrement à la seule consolidation des fixtures.

## Fichiers du ticket

- Production Java sous `backend/src/main/java/com/malo/coach/` — `calendar/CareerForeignLeagueRepository.java`, `calendar/CareerMatchPerformanceRepository.java`, `catalog/organization/ClubLogoController.java`.
- Tests sous `backend/src/test/java/com/malo/coach/` — `CoachBackendApplicationTests.java`, `calendar/CareerCalendarSchemaTest.java`, `calendar/CareerOpponentRosterIntegrationTest.java`, `calendar/ChampionsLeagueCareerIntegrationTest.java`, `calendar/EuropaLeagueCareerIntegrationTest.java`, `calendar/FullSeasonEuropeanIntegrationTest.java`, `calendar/FullSeasonParticipantsIntegrationTest.java`, `calendar/MatchStrengthIntegrationTest.java`, `calendar/RealOpponentSimulationIntegrationTest.java`, `catalog/importer/FootballOrganizationImportServiceTest.java`, `catalog/organization/ClubLogoControllerTest.java`, `catalog/player/PlayerRepositoryTest.java`, `club/ClubLineupPersistenceIntegrationTest.java`, `club/ClubPlayerRemovalIntegrationTest.java`, `club/ClubRepositoryTest.java`, `club/ClubTeamStrengthIntegrationTest.java`, `news/ClubNewsRepositoryTest.java`, `pack/PackAvailabilityIntegrationTest.java`.
- Nouveau code de test sous `backend/src/test/java/com/malo/coach/` — `calendar/CareerMatchPerformanceRepositoryTest.java`, `support/IsolatedPostgres.java`.
- Angular sous `frontend/src/app/` — `pages/club-calendar/champions-league-panel.spec.ts`, `pages/club-calendar/club-calendar.spec.ts`, `pages/club-calendar/competition-scorers-panel.spec.ts`, `pages/club-dashboard/club-dashboard.spec.ts`, `pages/club-life/club-journal/club-journal.spec.ts`, `pages/club-life/club-life.spec.ts`, `pages/club-season-report/ballon-or-ceremony.spec.ts`, `shared/components/club-logo/club-logo.spec.ts`, `shared/components/club-logo/club-logo.ts`, `shared/components/player-card/player-card-dialog.spec.ts`, `shared/components/player-card/player-card.spec.ts`.
- Outils — `scripts/benchmarks/season-browser.mjs`, nouveau `scripts/catalog/prepare_club_logo_thumbnails.py`.
- Documentation — `docs/club-logos.md` et le présent rapport.
