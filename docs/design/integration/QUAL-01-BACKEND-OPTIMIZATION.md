# QUAL-01 — Lot 6C, préparation du Ballon d’Or

## Diagnostic

La première demande termine les championnats étrangers encore absents, inscrit les résultats et les statistiques, puis calcule et fige le podium. La relecture utilise le résultat conservé. Le verrou du club, les frontières transactionnelles, la clé unique de compétition par saison et ligue, les contraintes et la formule restent inchangés.

Décomposition de la médiane de 4 682 commandes du [lot 6B](QUAL-01-PERFORMANCE.md), rapprochée du relevé détaillé 6C. Le nombre de SELECT varie selon les parcours sportifs. Les appels comptés par pg_stat_statements sont les exécutions SQL de premier niveau. Ils ne mesurent ni les paquets réseau ni les instructions internes aux déclencheurs.

| Travail | 6B | Après regroupement à volume égal |
|---|---:|---:|
| Rencontres étrangères | 1 446 | 8 |
| Couverture | 1 446 | 8 |
| Joueurs des effectifs adverses | 1 395 | 8 |
| Performances | 251 | 251 |
| En-têtes d’effectifs | 45 | 45 |
| Compétitions, participants, équipes, récompense | 13 | 13 |
| Requêtes WITH | 2 | 2 |
| SELECT | 84 | 84 à parcours identique |
| Total calculé | 4 682 | 419 |

Le volume de 1 395 joueurs correspond à 45 effectifs de 31 joueurs manquants dans le scénario de mesure. Les joueurs sont ajoutés par groupes d’effectifs. Le nombre de commandes dépend donc aussi de la répartition des groupes. Les 31 812 performances utilisent déjà 247 lots de 128, trois de 40 et un de 76. Les lectures observées dépendent des compétitions et du podium. Aucun SELECT par performance dans le code Java.

## Changement retenu

Sous `backend/src/main/java/com/malo/coach/calendar/` :

- **CareerMultiRowInsert.java** borne chaque commande à 256 tuples (au plus 2 048 paramètres ici). Spring développe la liste d’objets en paramètres liés. Le SQL provient de constantes des dépôts. Une liste vide ne produit aucune commande.
- **CareerForeignLeagueRepository.java** regroupe les rencontres puis leur couverture. L’association aux statistiques repose toujours sur la paire domicile/extérieur de la compétition, indépendamment de l’ordre des lignes retournées.
- **CareerOpponentRosterRepository.java** regroupe les joueurs en respectant l’ordre d’origine et les références au catalogue. Les en-têtes coûtent quelques millisecondes et restent inchangés.
- **CareerCalendarRepository.java** réutilise le même mécanisme pour les 306 rencontres nationales de la saison française (deux commandes). Les dates et les équipes viennent du même générateur.

Les appels batchUpdate limitaient déjà les échanges JDBC mais le pilote exécutait une insertion par ligne dans ces chemins. Aucun changement de pilote, de configuration globale, de session Hibernate ou de flush. Ces écritures utilisent Spring JDBC directement. Les échecs remontent à la transaction appelante sans reprise partielle, IGNORE ni ON CONFLICT. Aucun changement des API ou du code sportif.

## Protocole

Reprise du banc temporaire 6B en deux exécutions successives sur la même machine, source de référence 448376b puis quatre fichiers de production remplacés dans la copie. Java 25, Testcontainers PostgreSQL 17 Alpine avec pg_stat_statements, imports désactivés, base neuve par exécution. Aucun accès à une carrière utilisateur. Même catalogue de 2 976 joueurs, trois clubs français sans participation européenne, deux compétitions européennes actives, scores de test pilotés, trois préparations, trois relectures, trois transitions et 117 actions de match par version. Les tirages et certains chemins sportifs restent variables. Les deux séries ne sont pas un test d’identité des résultats.

Commande de laboratoire dans la copie instrumentée uniquement — `./mvnw.cmd --batch-mode "-Dtest=FullSeasonEuropeanIntegrationTest#bench" test`. Compteurs réinitialisés avant chaque appel, temps mural par nanoTime, transaction du début à la validation, allocations cumulées du fil Java par ThreadMXBean. Le relevé détaillé des commandes, le contrôle des performances et le profilage d’une mise à jour annulée sur 1 320 lignes sont hors chronomètre. Les scripts temporaires ne font pas partie des tests distribués.

## Résultats du nouveau passage

Médianes, avec minimum et maximum entre parenthèses. Les valeurs sont arrondies. Les allocations du fil Java ne mesurent ni le pic du processus ni la mémoire serveur.

| Action | Avant, ms | Après, ms | SQL avant → après | Transaction ms avant → après | Allocations octets avant → après |
|---|---:|---:|---:|---:|---:|
| Préparation | 13 294 (12 207–14 230) | 10 326 (9 827–12 347) | 4 680 → 417 | 13 294 → 10 325 | 112 793 584 → 111 272 496 |
| Relecture | 119 (97–163) | 110 (107–117) | 26 → 26 | 119 → 110 | 617 920 → 571 920 |
| Transition | 762 (675–826) | 619 (483–631) | 639 → 335 | 762 → 619 | 4 022 576 → 4 027 384 |
| Match et avancement | 571 (195–2 879) | 446 (182–1 682) | 82 → 81 | 567 → 443 | 4 696 856 → 4 697 208 |

La préparation économise 4 263 commandes (91,1 %) et 2,97 s en médiane sur cette machine (22,3 %). La transition économise 304 commandes et 18,8 % de temps mural. Les plages de temps de préparation se chevauchent. Le passage 6B antérieur mesurait déjà 9,52 s sans cette correction. La durée dépend fortement de la charge de la machine. Les trois valeurs finales sont 9,83, 10,33 et 12,35 s. **Le seuil de 3 s n’est pas atteint.**

Sur cette répétition, 82 SELECT médians au lieu des 84 de 6B. Après modification, 80 puis 82 et 82. Les 31 812 performances initiales et zéro insertion à la relecture sont stables. Les lignes renvoyées ou affectées passent de 88 963 à 88 887 en médiane, notamment parce que le détail des parcours du podium varie. Aucun gain causal revendiqué sur le match ou la relecture, dont le code est inchangé. Le match conserve 198 performances et 36 SELECT médians. Pas de refonte du moteur.

| Temps SQL médian de préparation, ms | Avant | Après |
|---|---:|---:|
| Rencontres étrangères | 1 371 | 534 |
| Couvertures | 113 | 76 |
| Joueurs adverses | 213 | 97 |
| Performances | 8 527 | 7 482 |
| Ensemble des commandes | 10 801 | 8 590 |

Les médianes de chaque groupe sont indépendantes. La baisse sur les performances elles-mêmes ne peut pas être imputée au changement, leur SQL est identique. Ce poste représente encore environ 72 % du temps mural final.

### Agrégation et alternatives

Sur la troisième carrière, EXPLAIN (ANALYZE, BUFFERS) de la requête candidates après ANALYZE. Exécution de 177,5 puis 205,6 ms. Même tri externe de 7 952 ko sur la compétition, la date, la rencontre, l’équipe et le numéro du joueur. Après modification, 41 778 lignes contre 6 876 estimées, 994 blocs temporaires lus et 996 écrits. La clé primaire career_match_performances_pkey est utilisée sur 1 899 boucles de 22 lignes. L’index secondaire idx_career_performances_team_player et l’index de saison/date idx_career_fixture_season_date ne fournissent pas à eux seuls cet ordre intertables. Le lecteur Java regroupe les lignes consécutives par rencontre. Enlever le tri exposerait à une modification de la couverture et du classement.

Aucune modification de work_mem, du schéma, des index ou des réglages JDBC. L’augmentation de la mémoire par tri comporte un coût multiplicatif en concurrence. Aucun avantage démontré à agrandir les lots de 128 performances, qui resteraient soumis aux validations par ligne. Écarter COPY avec table intermédiaire, cache, asynchronisme et découpage transactionnel à ce stade. Une première demande doit toujours produire un état atomique sous verrou. Le nombre de commandes JDBC n’explique qu’une partie du temps.

### Coût résiduel et décision à prendre

Une sonde supplémentaire a copié dans une table temporaire les 1 320 performances de 60 rencontres étrangères synthétiques, puis mesuré leur réinsertion par EXPLAIN ANALYZE dans une transaction annulée. Les quatre contrôles ont été exécutés 1 320 fois chacun.

| Contrôle | Temps cumulé |
|---|---:|
| Clé étrangère vers la couverture | 57,475 ms |
| Clé étrangère vers l’équipe | 15,251 ms |
| Participation de l’équipe à la rencontre (V26) | 55,666 ms |
| Validité des performances étrangères (V36) | 69,667 ms |
| Exécution totale, contrôles inclus | 212,880 ms |

Les contrôles cumulent 198,059 ms, soit 93 % sur cet échantillon. Ce ratio local ne se transpose pas directement à toute la saison. V26 relit la rencontre pour vérifier le domicile ou l’extérieur. V36 relit la rencontre puis contrôle minutes et rattachement au joueur enregistré dans la carrière. Le profilage préliminaire d’un UPDATE annulé faisait également ressortir ces deux fonctions.

**Proposition soumise à accord, non appliquée.** Évaluer sur une copie de test une nouvelle migration regroupant les deux validations métier des INSERT avec une table de transition PostgreSQL (AFTER INSERT FOR EACH STATEMENT). Conserver les clés étrangères, les contrôles UPDATE et l’intégralité des règles, y compris les carrières anciennes et les commandes SQL directes. Cette piste éviterait deux visites procédurales par ligne. Le changement de moment du contrôle peut modifier la priorité des erreurs ou la visibilité concurrente. Comparer les erreurs SQL, les lots mixtes, les insertions invalides et les courses avec modification de l’effectif avant de décider. Rejeter la variante si l’intégrité ou les garanties d’erreur divergent. Aucun gain chiffré promis. Ne jamais modifier V26 ou V36 déjà appliquées.

## Contrôles fonctionnels

Sonde temporaire appariée FullSeasonEuropeanIntegrationTest#paired réussie sur un autre conteneur isolé. Pour la même saison terminée, exécution des méthodes d’origine de CareerForeignLeagueRepository et CareerOpponentRosterRepository issues de 448376b, rollback, contrôle de l’absence de rencontres étrangères puis rétablissement des compteurs de séquences dans cette base jetable uniquement. Seconde préparation avec les méthodes modifiées. La création initiale du calendrier est commune aux deux passages.

Égalité exacte de la vue du Ballon d’Or disponible et des contenus ordonnés des neuf tables suivantes (hors attribut technique created_at) — career_player_awards avec instantané et scores, career_fixtures, career_match_performances, career_match_coverage, career_competitions, career_competition_participants, career_teams, career_opponent_players et career_opponent_rosters. Ce contrôle compare les données elles-mêmes. Une comparaison directe des deux campagnes chronométrées donne des contenus différents en raison des tirages et ne permet pas cette conclusion. L’équivalence est établie sur la carrière appariée, sans prétendre couvrir toutes les combinaisons sportives.

### Tests du dépôt

Depuis backend, Java 25 et Docker, 29 tests réussis, aucun échec ni test ignoré. Les deux commandes exécutées utilisent le wrapper Maven.

```powershell
.\mvnw.cmd --batch-mode "-Dtest=CareerMultiRowInsertTest" test
.\mvnw.cmd --batch-mode "-Dtest=FullSeasonEuropeanIntegrationTest#concurrentAwardPreparationPersistsOneCompleteEditionAndSurvivesTransition+serializesActualApiCreationAndTransition,CareerCalendarSchemaTest#simulatesFourFullForeignLeaguesAndReusesTheirOfficialResults+rollsBackPreparedTeamsWhenAnEligibleSnapshotCannotFieldAnEleven+storesForeignResultsAndSnapshotPerformancesOutsideThePlayableCalendar+rejectsInconsistentForeignResults+rejectsADuplicateForeignPairEvenAcrossRounds+upgradesAUsedV35CareerWithoutRewritingItsHistory,InternationalBallonOrTest,BallonOrCompetitionPathsTest,CareerForeignLeagueSimulatorTest,CareerMatchPerformanceRepositoryTest,CareerCalendarRoundMatchesTest" test
```

- Nouveau CareerMultiRowInsertTest — liste vide, ordre de 513 tuples, deux commandes pleines et une partielle.
- FullSeasonEuropeanIntegrationTest enrichi — départ synchronisé de deux préparations sur une saison complète, égalité des réponses et de la relecture, une seule distinction, 1 446 rencontres couvertes de 22 performances cohérentes avec les scores, comparaison de toutes ces statistiques après transition. Le test existant de création et transition concurrentes passe aussi.
- CareerCalendarSchemaTest — 12 cas ciblés dont résultats officiels, doublons, erreurs d’intégrité, rollback après écriture d’un lot complet et migration d’une ancienne carrière synthétique. Classe en 384 s. Une lecture findPerformances de contrôle a dépassé 115 s sans attente de verrou signalée au moment du relevé. Aucun appel applicatif retrouvé à cette méthode. Ce temps ne fait pas partie du chronométrage du Ballon d’Or.
- Autres tests — scores, départages, parcours, simulateur, tour de championnat et paramètres des lots de performances.

Validation complète laissée au responsable depuis backend avec Java 25 et Docker actif — `.\mvnw.cmd verify`. Attendre BUILD SUCCESS, examiner les totaux et les éventuels avertissements. CI et Quality Gate distants non vérifiés.
