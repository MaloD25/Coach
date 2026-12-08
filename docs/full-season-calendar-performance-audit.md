# SEASON-09A — Équilibrage et performances des saisons complètes

## Périmètre et environnement

Audit sur `feature/full-season-calendar`. Au démarrage, `HEAD` était `329d829` (SEASON-07B) et les changements de SEASON-08 étaient présents dans l’index et le répertoire de travail. Le build testé les inclut. Ils sont ensuite apparus dans le commit `94cd24d` de la branche. Le benchmark utilise uniquement des comptes temporaires, une base PostgreSQL dédiée et des appels en boucle locale. Il n’effectue aucun appel à API-Football.

| Composant | Configuration observée |
|---|---|
| Poste | Windows 11 Famille, build 26300, Ryzen 5 7520U, 4 cœurs et 8 threads, environ 15,3 Gio visibles |
| Docker Desktop | Moteur 29.4.3, 8 CPU visibles et 7,40 Gio alloués |
| Logiciels | Microsoft OpenJDK 25.0.1, Node 24.13.1, npm 11.8.0, PostgreSQL 17.11, Flyway V39 |
| JVM du benchmark HTTP | Deux processus applicatifs, un par réglage d’adoption, chacun avec `-Xms256m -Xmx768m` |
| Instrumentation | Durées HTTP complètes, transactions commitées, `pg_stat_statements`, taille des relations et relevés ponctuels de ressources |

Le JAR a chargé l’overlay complet CAT-09C de recette PERF-08 au moyen des importateurs Coach. Les volumes vérifiés en PostgreSQL sont de 96 clubs et 2 977 joueurs. Les effectifs comptent au moins 25 joueurs et un gardien chacun. Aucun des 96 effectifs ne manque de joueur pour aligner un onze.

| Division | Clubs | Joueurs |
|---|---:|---:|
| Ligue 1 | 18 | 520 |
| Bundesliga | 18 | 522 |
| Premier League | 20 | 624 |
| La Liga | 20 | 667 |
| Serie A | 20 | 644 |

## Économie et supporters

`CareerEconomyService` et `CareerSupporterService` traitent les résultats officiels sous le verrou du club. Une victoire en championnat crédite 25 pièces. Les victoires en coupe nationale, C3 et C1 créditent 15, 50 et 100 pièces. Les titres créditent respectivement 1 000, 500, 2 500 et 10 000 pièces. Aucun revenu de billetterie, avantage financier domicile ou versement de fin de saison pour une position ordinaire n’apparaît dans ce chemin. Le classement influe sur le titre et les qualifications. Les niveaux 2 à 5 du stade coûtent 1 000, 5 000, 20 000 et 100 000 pièces. Le catalogue des maillots propose notamment le modèle Rayures à 2 500 pièces.

En championnat, une victoire vaut +150 supporters, une défaite −50 et un nul 0. Une victoire face à un adversaire de note supérieure à 83 ajoute 300 supporters. Les autres compétitions et les titres utilisent leurs propres bonus. Le service borne le débit au nombre de supporters disponibles. La colonne supporters ci-dessous mesure le delta théorique de championnat avant ce plancher, avec les bonus de titre. Elle ne modélise ni les achats ni les autres compétitions.

### Comparaison à niveau sportif constant

La campagne utilise des effectifs synthétiques de quatre forces de référence, avec les mêmes identités et niveaux lorsque les équipes existent dans les deux bras d’une paire. Les montants sont des moyennes de championnat en pièces. Les cellules indiquent **victoires / titre / delta supporters**. Les primes de coupe et d’Europe sont mesurées séparément dans les parcours HTTP.

| Niveau | LEGACY, 14 matchs, n=25 | FULL_18, 34 matchs, n=10 | FULL_20, 38 matchs, n=15 |
|---|---:|---:|---:|
| En difficulté, 66 | 62 / 0 / −38 | 138 / 0 / −215 | 162 / 0 / −97 |
| Moyen, 75 | 129 / 160 / +1 070 | 338 / 0 / +1 645 | 338 / 0 / +1 477 |
| Performant, 82 | 174 / 360 / +2 032 | 458 / 300 / +3 585 | 473 / 67 / +2 850 |
| Dominant, 90 | 242 / 760 / +3 844 | 585 / 900 / +6 595 | 652 / 867 / +6 717 |

Hors titres, le niveau moyen gagne 9,21, 9,93 et 8,90 pièces par match. Pour le niveau dominant, les montants convergent vers 17,3 pièces par match. Les victoires paient donc sensiblement le même montant à exposition sportive comparable. L’écart par saison tient surtout au volume de matchs et à la fréquence des titres. Les comparaisons entre tailles incluent des divisions différentes.

Sans titre ni autre compétition, le stade local requiert 40 victoires. Au rythme moyen simulé, il demande environ 101 à 113 rencontres, soit 7,75 saisons LEGACY ou environ 3 saisons complètes. Au niveau dominant avec titres, la moyenne de championnat approche 1 002 pièces par saison LEGACY et 1 485 à 1 518 en saison complète. Ces ratios sur montants moyens supposent une force constante et zéro dépense. Un titre C1 suffit à lui seul à dépasser le coût cumulé des niveaux 2 et 3, soit 6 000 pièces. Le risque d’accélération économique dépend donc autant du palmarès européen que du format national.

Sur les trois premières saisons exécutées par format via API, les recettes totales sont de 125–200 pièces en LEGACY, 190–680 en FULL_18 et 75–350 en FULL_20. Rapportées à tous les matchs utilisateur, les recettes groupées valent 8,96, 9,75 et 5,43 pièces par match. Aucun de ces parcours ne touche une prime de titre. Les deltas supporters s’étendent respectivement de +350 à +600, de +650 à +4 100 et de +100 à +1 100. Les deux carrières complètes jouées une deuxième fois cumulent +910 pièces et +4 750 supporters en FULL_18 et +515 pièces et +1 850 supporters en FULL_20. Ce sont des comptes de recette avec tirage réel et sans achats. Leur rang de ligue, leurs résultats et leur parcours européen diffèrent. Ces observations illustrent la dispersion, les quatre niveaux synthétiques fournissent la comparaison à force constante.

## Packs et durée

Le stock atteint trois packs et se recharge au rythme d’un pack par 20 minutes de temps réel. Le calendrier sportif ne fait pas avancer cette horloge. Partant d’un stock plein et avec consommation assez rapide pour éviter le plafond, une session de 30, 60 ou 120 minutes peut ouvrir au plus 4, 6 ou 9 packs. Les pauses au plafond annulent la recharge potentielle pendant leur durée. Le plafond de 30 joueurs recrutés continue de limiter l’effectif. Le nombre de packs par saison dépend donc des sessions réellement jouées et de leur espacement. On peut comparer des parcours en nombre d’actions, mais déduire une durée réelle d’un nombre de matchs exigerait des données d’usage.

## Ballon d’Or international

Le script `scripts/awards/audit_full_seasons.py` réutilise le pont Java de score et d’attribution des buts ainsi que la formule Python de calibration A2. Seuils de buts pondérés A/M/D/G 26/14/6/1, seuils défensifs G/D/M/A .627/.58/.50/.47, éligibilité à 1 800 minutes et 20 matchs, minimum de 30 % de participation pour un titre. Les composantes restent à 55/15/10/20. Les compétitions pèsent 1/.8/1.3/1.75 pour championnat/coupe/C3/C1. Le score n’ajoute aucun point pour la note d’une carte.

Cent graines consécutives, 59001 à 59100, donnent 100 paires LEGACY/complet. Les cinq divisions et quatre forces sont croisées cinq fois. Les modes NONE, C1 et C3 tournent. Le modèle garde le calendrier de rencontres et les quotas de la calibration, donne des préliminaires à la coupe complète et tient compte du terrain neutre en finale. Les joueurs sont synthétiques, le temps de jeu par apparition est fixé à 90 minutes et les égalités de coupe sont départagées aléatoirement. Ce modèle ne reproduit donc ni le tirage C1 exact ni les prolongations, les blessures, les remplacements en direct et l’hétérogénéité du catalogue CAT-09C. La campagne et les API réelles constituent deux niveaux de preuve.

| Format | Saisons | Vainqueurs A/M/D/G | Podiums A/M/D/G | Candidats médians | Buts / minutes médians du vainqueur | Vainqueurs utilisateur |
|---|---:|---|---|---:|---|---:|
| LEGACY | 100 | 67 / 16 / 9 / 8 | 154 / 82 / 46 / 18 | 897 | 19 / 4 230 | 5 |
| FULL_18 | 40 | 26 / 9 / 3 / 2 | 63 / 39 / 12 / 6 | 1 056 | 19,5 / 4 410 | 2 |
| FULL_20 | 60 | 44 / 8 / 4 / 4 | 109 / 41 / 17 / 13 | 1 056 | 20 / 4 230 | 6 |
| FULL combiné | 100 | 70 / 17 / 7 / 6 | 172 / 80 / 29 / 19 | 1 056 | 20 / 4 320 | 8 |

En FULL, les cinq divisions fournissent 18 à 23 vainqueurs chacune, répartis sur 34 identités d’équipe. Les quatre composantes du vainqueur valent en moyenne 51,91 / 9,13 / 9,95 / 9,43 points contre 50,61 / 9,28 / 9,99 / 10,51 en LEGACY. En FULL, 37 vainqueurs atteignent le plafond individuel et 93 celui de régularité. Le plafond collectif et le plafond des trophées ne sont jamais atteints par un vainqueur FULL de cet échantillon. Le score moyen du vainqueur tient ainsi nettement plus de l’individuel que d’un cumul maximal de titres.

L’intervalle Wilson à 95 % des victoires des attaquants est de 57,3–75,4 % en LEGACY, 49,5–77,9 % en FULL_18 et 61,0–82,9 % en FULL_20. Les intervalles se recouvrent. La part combinée FULL, 70 % avec intervalle 60,4–78,1 %, reste au-dessus de l’orientation de 60 % dans ce modèle. La différence de trois points avec le bras LEGACY ne démontre pas à elle seule un effet du nouveau format. Le nombre de candidats augmente de 18 % et la saturation de la régularité est observable dans les deux formats. Toute décision de recalibration demande une validation métier et un échantillon indépendant sur données réelles.

Les neuf saisons réelles passées par la préparation produisent chacune un podium de trois places et une version `A2-G0.627`. Sur les six vainqueurs FULL, quatre sont attaquants et deux milieux. Les médianes de buts et minutes sont de 18,5 et 4 470, contre 20 et 4 320 dans le modèle FULL. Le championnat réel produit en moyenne 2,60 buts par match domestique en FULL_18 et 2,51 en FULL_20, contre 2,55 par rencontre toutes compétitions du modèle. La proximité de ces moyennes confirme seulement l’ordre de grandeur des scores et de l’exposition individuelle. L’échantillon réel ne permet pas de confirmer une distribution par poste.

## Benchmarks HTTP

1 320 réponses mesurées, neuf carrières neuves et onze saisons clôturées, dont deux deuxièmes saisons. Les trois parcours séquentiels passent un match en direct. Les parcours parallèles utilisent deux propriétaires distincts par format et combinent une préparation explicite avec une transition qui prépare la récompense. Les durées utilisent une horloge monotone jusqu’à la lecture complète du corps HTTP. Une réponse de mutation suit le commit de la transaction applicative. Les lectures de dashboard et de calendrier ont été répétées cinq fois au départ de chaque parcours séquentiel. Les lectures de buteurs de cette série correspondent à des classements encore vides. Une partie de la campagne a coïncidé avec Maven et Docker sur le même poste.

Au redémarrage des JVM, les premières initialisations ont pris 677 ms en LEGACY et 1 135 ms en FULL_18. FULL_20 a pris 887 ms dans la JVM qui venait de traiter FULL_18. Les créations de club correspondantes prennent 786, 639 et 225 ms. Ce sont des mesures unitaires, avec JVM fraîche pour les deux premiers cas et PostgreSQL déjà alimenté. Elles excluent le temps de démarrage du serveur. L’initialisation après échauffement est mesurée par deux créations concurrentes par format, de médianes respectives 880, 1 880 et 777 ms. Le moteur Java de score est utilisé par la campagne synthétique. Aucun chronométrage isolé par invocation du noyau de simulation n’a été réalisé.

### Parcours séquentiels après échauffement

Cellules en millisecondes, **médiane / maximum (n)**. Le p95 n’est indiqué en dessous que lorsque l’échantillon atteint 30 observations.

| Opération | LEGACY | FULL_18 | FULL_20 |
|---|---:|---:|---:|
| Infos club pour le dashboard | 37 / 40 (6) | 36 / 76 (6) | 23 / 40 (6) |
| Prochain match du dashboard | 51 / 60 (5) | 96 / 305 (5) | 51 / 71 (5) |
| Résumé de saison | 66 / 79 (6) | 84 / 329 (6) | 60 / 73 (6) |
| Matchs du mois d’août | 79 / 102 (5) | 93 / 386 (5) | 42 / 56 (5) |
| Classement | 55 / 75 (5) | 62 / 204 (5) | 48 / 50 (5) |
| Calendrier du championnat | 70 / 78 (5) | 343 / 629 (5) | 53 / 60 (5) |
| Tableau de coupe | 71 / 78 (5) | 336 / 631 (5) | 28 / 49 (5) |
| Buteurs | 62 / 70 (5) | 75 / 246 (5) | 40 / 46 (5) |
| Simulation rapide | 373 / 996 (14) | 420 / 739 (35) | 493 / 983 (38) |
| Règlement du direct | 814 (1) | 540 (1) | 512 (1) |
| Tour neutre | — | 320 / 469 (23) | 288 / 972 (24) |
| Bilan avant cérémonie | 46 (1) | 78 (1) | 47 (1) |
| Préparation internationale explicite | 14 858 (1) | 16 116 (1) | 22 646 (1) |
| Transition après podium | 1 174 (1) | 1 101 (1) | 1 013 (1) |

Le p95 du rapide séquentiel est de 661 ms en FULL_18 et 876 ms en FULL_20. Les écarts de lecture entre tailles reflètent aussi l’ordre d’exécution et la contention locale. Les corps de la liste complète du championnat représentent 19,3, 105,3 et 134,3 kB bruts. Le classement reste sous 4 kB, et les buteurs restent sous 0,12 kB dans l’état vide mesuré.

### Deux carrières concurrentes

| Opération | LEGACY | FULL_18 | FULL_20 |
|---|---:|---:|---:|
| Rapide, médiane / p95 / max (n) | 565 / 1 227 / 1 468 (38) | 634 / 1 480 / 3 936 (83) | 432 / 614 / 709 (89) |
| Tour neutre, médiane / p95 / max (n) | — | 355 / 830 / 3 298 (35) | 209 / 478 / 599 (37) |
| Préparation internationale explicite | 23,07 s | 24,82 s | 14,33 s |
| Transition sans podium préalable | 24,16 s | 26,51 s | 15,14 s |
| Transition avec podium | 2,72 s | 1,08 s | 1,16 s |
| Deux saisons à clôturer | 15,24 s | 42,97 s | 26,32 s |

Les opérations longues et le temps de clôture ne comptent qu’un essai par format et condition. Aucun délai dépassé ni erreur HTTP dans la campagne complète. Les identifiants de saison, la clôture et la conservation du format sont vérifiés par carrière. Six relevés ponctuels sur la préparation et la progression ont observé 20 connexions PostgreSQL clientes entre les deux pools, aucune attente de verrou au moment des relevés, 100–154 Mio dans le conteneur et jusqu’à 95 % de CPU Docker. Les deux JVM occupaient environ 410–462 Mio de mémoire résidente chacune. Le heap utilisé en fin de relevé était de 55 et 124 Mio. Ces instantanés ne mesurent ni le maximum ni le taux d’utilisation du pool par requête.

Les formats complets ont nécessité 14 à 24 commandes neutres sur toute une saison, avec au plus **trois successives** et trois après la dernière rencontre utilisateur dans chaque parcours observé. La suite d’intégration exerce aussi le rejeu de la même commande et la création concurrente. Le différentiel entre transition préparée et non préparée localise le coût dans la préparation internationale, et non dans la seule génération du nouveau calendrier.

## PostgreSQL et croissance

La taille des relations de carrière et de club, index compris, passe de **2,50 à 82,27 Mio** entre les relevés de la campagne, soit environ 79,77 Mio supplémentaires pour neuf carrières neuves, onze saisons jouées et les saisons suivantes créées. Un premier passage abandonné reste dans le relevé de départ. Le référentiel fixe reste à 0,70 Mio dans les trois tables de catalogue mesurées. Après la campagne, les performances individuelles occupent 67,04 Mio et les fixtures 6,02 Mio. Les index représentent 38,59 Mio sur la table des performances, soit 57,6 % de son empreinte. Les snapshots joueurs adverses occupent 4,58 Mio.

Le coût SQL cumulé le plus élevé est l’insertion des performances. `pg_stat_statements` observe 378 686 appels du même INSERT et 169,74 secondes cumulées, devant l’insertion des rencontres à 15,40 secondes et les lectures du calcul international à 5,37 secondes sur neuf appels et 354 530 lignes retournées. Les statistiques SQL cumulent le temps serveur et comprennent le premier passage arrêté. Elles ne s’additionnent pas avec le temps de réponse HTTP en présence de parallélisme. Les insertions passent déjà par JDBC batch côté application. Le nombre d’appels côté PostgreSQL justifie de mesurer la réécriture du lot ou une insertion multiligne, avec les mêmes contraintes de couverture et d’idempotence. Les lectures d’effectifs sont en partie groupées, mais certains chemins par rencontre reviennent plusieurs milliers de fois. Ce volume motive un profil ciblé, sans établir à lui seul un N+1.

Le calendrier complet augmente les écritures nationales. Au relevé, les performances non étrangères se répartissent en 10 846 LEGACY, 39 864 FULL_18 et 46 552 FULL_20. Les éditions étrangères, différées, comptent 95 436, 95 436 et 90 552 lignes respectivement. Elles restent un coût important dans tous les formats.

En reprenant le **même mélange de carrières et de saisons** que dans la campagne, l’ordre de grandeur est de 8,86 Mio supplémentaires par nouvelle carrière, soit environ 0,087 Gio pour 10, 0,87 Gio pour 100 et 8,65 Gio pour 1 000. Cette extrapolation exclut le WAL, les sauvegardes, la rétention et le gonflement à long terme. Les snapshots adverses sont réutilisés et les performances historiques s’ajoutent chaque saison, ce qui empêche d’appliquer le même coût marginal à chaque transition.

## Frontend dans Edge

Le build Angular de production charge **834,44 kB initiaux** (181,74 kB compressés estimés par Angular) et émet cinq avertissements CSS pour le dashboard, les packs, le direct, l’effectif et le calendrier. Les seuils restent inchangés. Le benchmark Edge sert le build de production et utilise le backend réel sur CAT-09C.

| Dimensions | Dashboard avec prochain match | Calendrier et ouverture du classement | Ouverture du classement seule | Lignes |
|---|---:|---:|---:|---:|
| 1440 × 900 | 595 ms | 668 ms | 55 ms | 20 |
| 1024 × 768 | 584 ms | 349 ms | 34 ms | 20 |
| 390 × 844 | 452 ms | 319 ms | 29 ms | 20 |

Une navigation par taille dans le même profil. La première mesure bénéficie de moins de cache. Le sondage du DOM toutes les 50 ms inclut son propre délai de détection. Les mesures ne comparent donc pas causalement les largeurs. Aucun débordement horizontal du document observé. Les routes `/api/auth/me` et `/api/clubs/me` ont des contrats distincts. Aucune répétition stricte d'une même route n'apparaît dans les trois relevés de chargement initial. Le calendrier charge les deux vues européennes, soit environ 40,6 kB cumulés, et les logos. Au format 1440 × 900, les logos représentent 355,6 kB des 402,0 kB décodés, soit 88 %. Les 14–15 réponses API du calendrier totalisent 312–402 kB selon le relevé. L’onglet de classement affiche 20 lignes avec suivi par identité. Le tableau national réutilise le composant de bracket et son défilement natif. La cérémonie n’a pas fait l’objet d’un chronométrage navigateur distinct. Le coût de sa préparation est celui mesuré par HTTP.

## Progression, délais et diagnostic de test

La borne Angular de 25 commandes correspond au maximum structurel de cinq tours nationaux, treize échéances de C1 et sept de C3. Les commandes de championnat nécessitent un match utilisateur. Un tour neutralisé ne revient pas avec le même couple compétition/numéro. Un conflit entraîne une relecture et une reprise explicite. Le client Angular limite la séquence, désabonne le composant au départ de la page et ne lance aucune simulation sur GET.

`SeasonBoundAudit.java` a parcouru les calendriers 2026–2125 à 18 et 20 clubs en considérant volontairement chaque échéance nationale hors championnat et chaque échéance européenne comme neutre. Même avec cette hypothèse majorante, il trouve au plus trois commandes consécutives entre deux journées et trois après la dernière journée. Le calcul utilise le planificateur et applique la priorité de l’échéance utilisateur à date égale. La borne actuelle couvre ces plans et conserve une marge sur le maximum structurel.

Le projet n’impose pas de timeout Angular pour le Ballon d’Or, ni de délai applicatif spécifique pour la transition. Le proxy Angular est une configuration de développement. Un timeout d’API ou un proxy de production devra être vérifié contre des requêtes réellement commitées. Le délai de 180 secondes du client de mesure sert uniquement à arrêter un essai bloqué. Une coupure côté client n’implique pas l’annulation de la transaction côté serveur. Les vérifications critiques sont le rejeu, la relecture du podium et l’absence de création d’une deuxième saison.

Le journal de la suite attribue `HikariPool-1` à `CareerCalendarSchemaTest`, le pool 2 à `CareerOpponentRosterIntegrationTest` et le pool 3 à `ChampionsLeagueCareerIntegrationTest`. Les avertissements de validation de connexion des pools 1 et 2 apparaissent après leurs classes respectives et pendant les suivantes. La suite compte 77 lignes de validation de connexion échouée. Le contexte Spring mis en cache survit au conteneur PostgreSQL piloté par JUnit. SEASON-07A a aussi relevé un hook d’arrêt Spring bloqué en fermeture Hikari, avec les housekeepers et Ryuk présents. `FullSeasonEuropeanIntegrationTest` ferme son contexte en fin de classe et le log confirme la fermeture du pool 5. Aucun rapport de vidage Surefire produit lors de ce rejeu. Pour les autres fixtures, aligner la durée de vie du contexte et du conteneur, puis vérifier l’ordre effectif des fermetures dans les logs avec exécution isolée et suite complète. Ce diagnostic concerne le cycle de vie des tests et ne démontre pas une panne de connexion dans l’application.

## Recommandations et arbitrages pour SEASON-09B

| Priorité | Problème et solution proposée | Bénéfice et risques | Validation |
|---|---|---|---|
| Indispensable pour une recette fiable | Corriger le cycle de vie des fixtures dont les pools restent actifs, en commençant par les trois fixtures identifiées. Une fixture Spring propriétaire du conteneur ou une fermeture explicite vérifiée permettent de respecter l’ordre. | Moins de tentatives de reconnexion et de bruit dans Surefire. Le risque est de perdre du partage de contexte et de rallonger la suite. | Complexité moyenne. Vérifier les traces de fermeture, l’isolation et la suite complète Windows/Linux. Arbitrage technique. |
| Indispensable avant activation générale | Valider la transition et la préparation du Ballon d’Or derrière le proxy réellement retenu, notamment en cas de réponse interrompue. Vérifier les états persistés avant de proposer une nouvelle commande. | L’utilisateur peut reprendre après une coupure sans doublon. Le risque est de confondre une requête interrompue avec un échec métier. | Complexité faible à moyenne. Tester coupure après commit, double POST, relecture du podium et nouveau chargement Angular. Arbitrage technique. |
| Première optimisation à mesurer | Comparer le batch actuel et une insertion multiligne des performances sur une même préparation internationale. Les 378 686 INSERT représentent 169,74 s serveur cumulées. | Réduire les appels SQL et la latence de préparation. Une erreur de lot pourrait casser l’atomicité, l’idempotence ou le contrôle de couverture. | Complexité moyenne. Comparer plans, compteurs, transactions commitées et podiums sur le même scénario, avec deux carrières concurrentes. Aucune validation métier si les résultats sont identiques. |
| Décision métier | Choisir le rythme économique de référence. Conserver les primes par match privilégie l’effort par action. Les normaliser par longueur de championnat ralentirait l’achat par action et pénaliserait les clubs sans titre. Une autre option est d’ajuster les seuls prix ou la part des titres, qui concentre l’accélération chez le club dominant. | Chaque option change la valeur des victoires ou des objectifs de boutique. Les ratios observés par match plaident pour conserver les montants tant qu’un rythme par saison n’a pas été choisi. | Complexité faible pour un paramètre, moyenne pour sa validation. Rejouer les quatre niveaux et les carrières avec ou sans titre, suivre stade, maillots et supporters. Validation métier requise. |
| Observation avant décision | Confirmer sur plusieurs saisons réelles l’augmentation des candidatures et la saturation de la régularité. Le petit écart de part des attaquants entre bras ne justifie pas une correction immédiate. | Évite d’ajuster la formule sur du bruit de simulation ou sur des effectifs modèles. | Complexité moyenne. Séparer ligues, styles de jeu et échantillon de confirmation. Validation métier requise pour tout changement. |
| Optimisation facultative | Mesurer une variante de logo dimensionnée à l’affichage du classement. Les logos représentent 88 % du volume API décodé du calendrier à 1440 × 900, devant les deux éditions européennes cumulées. Envisager ensuite un chargement différé de l’édition secondaire. | Moins de transfert et de décodage. Les risques sont une perte de fidélité des logos ou un décalage d’affichage de la compétition secondaire. | Complexité moyenne. Comparer volume décodé, cache froid/chaud et rendu avant/après, préserver le focus et les onglets de buteurs. Arbitrage technique. |

Le périmètre proposé de SEASON-09B est la stabilisation des fixtures, la reprise des opérations longues et les optimisations dont le gain est mesuré. Les tarifs, les primes, les supporters, les packs et la formule A2 restent soumis aux arbitrages du responsable du projet.

## Reproduction

1. Construire le JAR, puis exécuter `scripts/benchmarks/prepare-season-audit.ps1` avec `-CatalogDirectory` vers un export CAT-09C local complet, `-Jar` vers le JAR et `-OutputDirectory` vers un nouveau dossier ignoré sous `backend/target`. Le conteneur jetable est nommé `coach-season09a-audit-db` et PostgreSQL écoute uniquement sur `127.0.0.1:55439`. Le mot de passe éphémère reste dans le dossier de recette local.
2. Démarrer deux backends locaux sur la base `season09a`, avec les imports désactivés et les trois propriétés de connexion explicites. Le port 18090 utilise l’adoption activée, le 18091 l’adoption désactivée. Ne jamais rediriger le client vers une autre cible.
3. Envoyer les résultats sur l’entrée standard avec `node scripts/benchmarks/season-http.mjs | python -B scripts/benchmarks/summarize-season-http.py`. Pour résumer un fichier déjà collecté sous PowerShell, utiliser `Get-Content -Raw -LiteralPath 'backend/target/season-http.json' | python -B scripts/benchmarks/summarize-season-http.py`. Exécuter `scripts/benchmarks/season-storage.sql` avec `psql` sur la base jetable avant et après le benchmark. Les mesures de la campagne synthétique se reproduisent après compilation backend avec `python -B scripts/awards/audit_full_seasons.py --pairs 100`.
4. Pour mesurer Angular, construire le frontend et démarrer un Edge headless avec un profil jetable sur le port de débogage local 19209 dans un onglet `about:blank`. Exécuter `node scripts/benchmarks/season-browser.mjs` pendant que le backend d’adoption écoute sur `127.0.0.1:18090`. Le proxy sert le build sur `127.0.0.1:14209`, relaie les cookies et les en-têtes CSRF requis, et refuse les redirections du backend. Le script crée un compte synthétique.
5. Arrêter Edge, les deux backends et le conteneur jetable, puis supprimer le fichier de mot de passe de recette. Les résultats bruts, les exports du catalogue et les journaux restent hors Git.

## Contrôles

- `mvnw.cmd -o verify` réussit avec 598 tests recensés, 597 réussis et un ignoré sous Windows.
- `npm test -- --watch=false` réussit avec 414 tests. `npm run build` réussit avec les avertissements décrits plus haut.
- La campagne synthétique, les parcours HTTP, les relevés PostgreSQL et les mesures Edge ont été exécutés localement. Les percentiles restent indicatifs sur les opérations rapides et sont omis pour les petits échantillons. Le benchmark ne caractérise pas la capacité d’un environnement de production.
- Pour reproduire la vérification des échéances, compiler `scripts/benchmarks/SeasonBoundAudit.java` avec `backend/target/classes` dans le classpath, puis exécuter `com.malo.coach.calendar.SeasonBoundAudit` avec les classes du backend et celles de l’audit dans le classpath.
