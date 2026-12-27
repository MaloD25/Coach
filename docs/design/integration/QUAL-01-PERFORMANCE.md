# QUAL-01 — Performances, lots 6A, 6B et 6C

Branche `feature/qual-01-quality-audit`, travail local sur 448376b. Les sections 6A et 6B décrivent la première étape. Les modifications backend autorisées ensuite figurent en section 6C.

## 6A — Distribution Angular

Référence copiée avant les modifications depuis `frontend/dist/coach-frontend/browser` (26 décembre, 19 h 43). Son commit exact et ses statistiques de compilation sont indisponibles. Le build de mesure séparé sous Node 24 a réussi en 18,870 s avec `npm run build -- --stats-json --output-path=<dossier temporaire neuf>`. Le dist partagé reste intact. La comparaison porte sur les artefacts disponibles, sans garantie de reproductibilité à l’octet de la référence.

| JS et CSS en octets | Avant | Après |
|---|---:|---:|
| Initial brut, préchargements inclus | 988 261 | 344 187 |
| Initial gzip niveau 9 par fichier | 270 099 | 107 760 |
| Initial Brotli Node | 218 074 | 95 539 |
| Différé brut | 966 | 649 782 |
| Différé gzip | 696 | 186 986 |
| Différé Brotli | 594 | 165 359 |
| Total brut | 989 227 | 993 969 |
| Fichiers initiaux / différés | 5 / 2 | 11 / 32 |

Dans `frontend/src/app/app.routes.ts`, les imports directs de douze pages entraînaient leur livraison dès l’accueil. Désormais seul l’accueil reste immédiat. Les douze routes utilisent loadComponent comme la confidentialité. Guards, providers et redirections conservés. Le test `pages/club-match/club-match.spec.ts` charge effectivement la route différée. Le coût initial baisse de 65,2 % brut et 60,1 % gzip. En contrepartie, six requêtes initiales supplémentaires, 4 742 octets bruts de plus au total et un premier accès différé à chaque page. Vérifier la latence sur réseau distant et le maintien des anciens chunks pendant les déploiements.

Principaux chunks différés en octets bruts, selon le build final — match 106 831, vie du club 68 868, calendrier 66 906, bilan 59 241. Contributions sur l’ensemble des sorties selon stats.json — Angular core 143 222, router 75 971, forms 47 940, common 34 754, RxJS 20 358 et lucide-angular 5 029. Aucune dépendance supprimable démontrée. Budgets inchangés et respectés (initial 1/1,5 MB, style de composant 20/30 kB).

### Styles et fichiers publics

Dans `frontend/src/app/app.css`, suppression des règles de l’ancien gabarit. Le template racine ne contient que router-outlet, les sélecteurs encapsulés ne ciblent pas les descendants des pages routées. Conservation de :host et du dimensionnement universel. Les ressemblances entre couleurs, fonds, animations et variantes responsive ne prouvent pas leur interchangeabilité. Aucune fusion globale.

[Inventaire par chemin, usage et taille](QUAL-01-RESSOURCES.csv) — 7 illustrations documentaires et 205 fichiers publics. Sur les parcours à 1440 px, 60 ressources ont été demandées. Parmi les autres, 29 références littérales (dont CSS), 55 dynamiques et 61 usages incertains. Une requête ne prouve pas la visibilité. Les chemins construits à partir des blasons, masques de maillots, joueurs et cinq niveaux de stade empêchent de conclure à partir d’une seule recherche textuelle.

| Public | Nombre | Octets avant | Octets après |
|---|---:|---:|---:|
| PNG | 113 | 37 664 395 | 37 188 739 |
| WebP | 23 | 5 352 732 | 5 352 732 |
| SVG | 44 | 237 081 | 237 081 |
| WOFF2 | 23 | 641 460 | 641 460 |
| ICO et JPG | 2 | 178 308 | 178 308 |
| Total | 205 | 44 073 976 | 43 598 320 |

Recompression zlib niveau 9 des données IDAT sous `frontend/public/images/` pour `match/c1-mask.png` et dans `public-auth/` pour mint.png, ses variantes 320, 430, 768, 1024, pack.png et phone.png. CRC vérifiés, flux décompressés et autres blocs identiques, transparence comprise. Économie sur disque de 475 656 octets, variable par navigation.

Aucune suppression. background-packs.png, calendar-background.png, background-locker-room.png, background-dashboard-v2.png, pack-coach.png et match-live-bg.png (environ 13,5 Mo) sans usage retrouvé, aucun coût réseau observé. Conserver les doublons des masques details et shading-overlay liés à des chemins dynamiques. Le fichier club-creation/master/stadium.png contient un JPEG identique à background-match.jpg. À clarifier avant tout renommage.

### Edge sur localhost

Builds de production servis en boucle locale, gzip 9 pour les textes et SVG, cache désactivé, Edge sans interface ni accélération GPU, API interceptées avec données fictives. Accueil à froid, un échauffement écarté et trois observations par configuration, médianes sur une fenêtre de 3,6 s. Mobile simulé par dimensions CSS et ralentissement CPU ×4, sans réseau mobile ni appareil physique.

| Indicateur | 1440 × 810 avant | Après | 390 × 844 avant | Après |
|---|---:|---:|---:|---:|
| Fin de chargement (ms) | 412,3 | 316,2 | 1 547 | 1 294,7 |
| LCP (ms) | 508 | 392 | 1 572 | 1 300 |
| ScriptDuration CDP (ms) | 68,8 | 28,5 | 332,0 | 201,8 |
| Octets transférés | 2 391 358 | 1 965 527 | 1 947 837 | 1 575 129 |
| Requêtes avec document | 22 | 28 | 22 | 28 |
| Décalages inattendus cumulés (approximation CLS) | 0,003 | 0,003 | 0 | 0 |
| Tas JS après collecte forcée (octets) | 3 224 872 | 2 221 572 | 3 221 076 | 2 217 204 |
| Rappels animation sur 3,2 s | 176 | 180 | 103 | 120 |
| Intervalles > 50 ms | 2 | 2 | 2 | 2 |

Les transferSize incluent les en-têtes estimés. Les compteurs CDP sont réinitialisés avant navigation depuis about:blank. Une première série avec soustraction entre documents a été écartée. LCP ordinateur 444–520 puis 348–464 ms, mobile 1 464–1 724 puis 1 268–1 540 ms. Les plages se chevauchent. Un essai mobile initial atteint 0,047 de décalage. Le tas exclut notamment les textures. Les rappels ne mesurent pas les images réellement affichées. Aucun gain de fluidité garanti en production.

| Accès direct 1440 × 810 | JS/CSS transférés après (octets) | Appels API simulés avant et après |
|---|---:|---:|
| Accueil | 111 060 | 0 |
| Connexion | 126 555 | 0 |
| Inscription | 126 884 | 0 |
| Création | 150 256 | 4 |
| Tableau de bord | 151 159 | 5 |
| Effectif | 164 557 | 7 |
| Packs | 160 738 | 7 |
| Calendrier | 171 270 | 10 |
| Match 42 | 180 040 | 7 |
| Vie du club | 165 804 | 6 |
| Bilan | 148 633 | 7 |
| Boutique | 151 142 | 5 |
| Confidentialité | 113 340 | 0 |
| Service indisponible | 112 093 | 0 |

Avant, 271 599 octets par accès sauf confidentialité (272 460). Comptage incluant les logos simulés. Les appels calendrier et compétitions parallèles tiennent compte de données déjà existantes. Une relecture de saison protège contre les réponses périmées. Pas de suppression sans preuve de redondance.

Revue du défilement d’accueil (450 ms, requestAnimationFrame et annulation), du nettoyage de matchMedia et des rendus de maillot périmés, de l’intervalle des packs (1 s, actualisation conditionnelle), de switchMap et forkJoin du calendrier, de l’horloge du match et de sa pause, des désabonnements de la vie du club et des minuteries du podium (1 700, 3 900, 6 700 ms, nettoyage et mouvement réduit). Aucun changement de comportement. Pas de profilage GPU ni de test d’endurance.

### Vérifications

Redimensionnement sans rechargement sur les 14 routes des deux builds à 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080. Hauteurs de document identiques sur 196 paires. Débordement horizontal préexistant de 39 px sur service indisponible à 320×680, à traiter séparément. Le contrôle du document ne couvre pas tous les défilements internes.

Captures avec mouvement réduit à 1440×810 et 390×844 identiques sur accueil, effectif, packs avec cinq cartes, calendrier, match, vie du club et bilan. Le premier jeu simulé du bilan omettait les buteurs. Contrôle dimensionnel rejoué avec une liste vide et podium testé séparément. Ces scénarios ne couvrent pas toutes les carrières ni le clavier tactile.

Depuis frontend, `npm.cmd test -- --watch=false` avec un argument `--include=**/<nom>.spec.ts` par fichier — app, home, club-guards, auth-guard, club-match, club-calendar, club-packs, club-squad, club-life et ballon-or-ceremony. **199 tests réussis dans 10 fichiers**. Suites complètes et contrôles distants à valider par le responsable.

Pour le podium, le défilement en arrière-plan différait au premier passage. À position identique, les empreintes des captures concordent sur les deux formats, avec les trois cartes visibles.

## 6B — Mesures PostgreSQL isolées

Sonde temporaire hors dépôt dans une copie du backend, Java 25, `./mvnw.cmd --batch-mode "-Dtest=FullSeasonEuropeanIntegrationTest#bench" test` (utiliser .\ sous PowerShell). Méthode bench instrumentée uniquement dans la copie, absente du dépôt. Exécution réussie en 160,9 s. Testcontainers PostgreSQL 17 Alpine avec pg_stat_statements, migrations inchangées, import désactivé. Aucune carrière réelle. Aucun changement backend à comparer.

96 clubs, 5 ligues, 31 joueurs par club, notes synthétiques de 61 à 91 et variété de postes limitée. Quatre essais catalogue et recrutement, effectif de 18 puis 19. Trois parcours français hors Europe avec les deux coupes européennes actives, scores déterminés par le double de test. Avant la dernière transition, 6 489 rencontres et 125 334 performances. Un essai direct de simulation omettait l’avancement après match et a été écarté. Les 117 mesures retenues passent par MockMvc POST /api/clubs/me/calendar/matches/{matchId}/play avec avancement. Autres opérations mesurées autour des services. Les scores contrôlés limitent l’interprétation du coût du moteur sportif.

Médianes indépendantes. Temps mural par nanoTime et durée cumulée des transactions du début à la validation. Compteurs pg_stat_statements réinitialisés entre opérations pour SELECT, INSERT, UPDATE, DELETE et WITH. Lignes renvoyées ou affectées, répétitions comprises. Allocations ThreadMXBean du fil appelant, hors mémoire PostgreSQL, sans mesure du pic ni de la rétention. Machine partagée, petit échantillon, effets de chauffe possibles.

| Opération | n | Temps ms (min–max) | Tx ms | SQL dont SELECT | Lignes | Exécution SQL ms | Octets alloués |
|---|---:|---:|---:|---:|---:|---:|---:|
| Catalogue | 4 | 111,72 (52–715) | 107,42 | 1 / 1 | 2 976 | 7,87 | 4 879 672 |
| Ouverture pack | 4 | 226,50 (129–410) | 220,62 | 11 / 5 | 3 001 | 12,86 | 5 558 936 |
| Recrutement | 4 | 113,25 (84–213) | 112,43 | 13 / 9 | 46 | 2,71 | 188 808 |
| Effectif | 4 | 19,45 (18–29) | 18,51 | 1 / 1 | 19 | 0,34 | 125 892 |
| Septembre 2026 | 3 | 72,77 (61–76) | 72,49 | 3 / 3 | 7 | 55,74 | 28 240 |
| Match et avancement | 117 | 424,20 (170–1 447) | 419,73 | 82 / 36 | 929 | 124,38 | 4 693 680 |
| Préparation Ballon d’Or | 3 | 9 515,42 (9 081–10 843) | 9 515,17 | 4 682 / 84 | 89 363 | 8 188,53 | 113 026 736 |
| Relecture | 3 | 121,37 (81–148) | 120,82 | 28 / 27 | 1 285 | 14,63 | 854 600 |
| Saison suivante | 3 | 621,56 (480–698) | 621,17 | 639 / 51 | 5 977 | 222,01 | 4 022 416 |

### Priorités à valider avant intervention

1. **Préparation du Ballon d’Or.** La transaction inclut la production des résultats manquants. Les insertions de performances déjà groupées par 128 représentent à elles seules 31 812 lignes et 6 412 ms en médiane. On relève aussi 1 446 insertions de rencontres. La relecture ne réinsère aucune performance. Examiner d’abord les coûts par lot, contraintes, index et déclencheurs, puis comparer un regroupement des rencontres préservant l’association des identifiants. Maintenir atomicité, ordre et idempotence.
2. **Statistiques des journées.** De 50 à 225 commandes par action. Médiane de 198 performances insérées en 44,35 ms. Cumul de 29 766 lignes et 6 718 ms sur 22 299 ms SQL. Isoler les journées avec rattrapage avant d’attribuer un coût à un match seul. À la transition, examiner les 306 insertions unitaires de championnat. Ces écritures répétées ne démontrent pas un N+1 de lecture.
3. **Agrégation internationale.** EXPLAIN (ANALYZE, BUFFERS) de la requête candidates d’InternationalBallonOrRepository après ANALYZE sur la base jetable. 41 778 lignes contre 6 876 estimées. Clé career_match_performances_pkey utilisée sur 1 899 boucles de 22 lignes en moyenne. Tri externe de 7 952 ko, 8 713 blocs partagés en cache, 994 blocs temporaires lus et 996 écrits. Planification 5,652 ms, exécution 148,952 ms. Comparer une agrégation ordonnée en flux seulement après traitement des écritures. Les index idx_career_performances_team_player et idx_career_fixture_season_date existent déjà. Aucun nouvel index justifié par ce plan.
4. **Pack et calendrier.** Une seule lecture pour le catalogue et pour l’effectif, sans N+1 observé. L’ouverture charge les 2 976 joueurs sous verrou du club. Évaluer une projection plus légère préservant ordre, admissibilité et verrouillage. Un cache nécessiterait une invalidation cohérente au renouvellement du catalogue et à tout changement d’éligibilité. Pour le calendrier, mesurer séparément les trois lectures sur plusieurs mois avant de conclure à partir de sept lignes.

Aucune modification de requête, transaction, migration, règle sportive ou économique. Aucun cache ajouté. Les mesures ne couvrent ni les accès concurrents ni une infrastructure distante. Les scripts temporaires et captures de laboratoire ne sont pas livrés. Toute optimisation serveur reste soumise à accord explicite.

## 6C — Regroupement ciblé des écritures JDBC

Le [rapport backend](QUAL-01-BACKEND-OPTIMIZATION.md) détaille les mesures et la comparaison fonctionnelle. Les conclusions de non-intervention en 6B décrivent l’état avant autorisation du lot 6C.

| Médiane | Référence 6B | Référence rejouée 6C | Après 6C |
|---|---:|---:|---:|
| Préparation | 9 515 ms | 13 294 ms | 10 326 ms |
| Commandes de préparation | 4 682 | 4 680 | 417 |
| Relecture | 121 ms | 119 ms | 110 ms |
| Transition | 622 ms | 762 ms | 619 ms |
| Commandes de transition | 639 | 639 | 335 |
| Match et avancement | 424 ms | 571 ms | 446 ms |

Les modifications réduisent les commandes sur les rencontres, la couverture et les joueurs adverses. Les validations de chaque performance restent le coût dominant. Les conditions de charge varient fortement entre les séries. Aucun engagement de latence en production. La cible de 3 s n’est pas atteinte. Aucune migration, modification de configuration globale, d’index, de comportement sportif ou de frontière transactionnelle.
