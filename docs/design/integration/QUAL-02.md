# QUAL-02 — Sécurité, fiabilité et couverture

## Décision de validation

Branche `feature/qual-02-sonarcloud`, départ propre sur `beef83c`. Le [workflow 262](https://github.com/MaloD25/Coach/actions/runs/52391673394) de main a réussi les tests Angular, Maven et catalogue. Le scanner a importé les rapports puis annoncé `QUALITY GATE FAILED`. Aucun résultat distant sur ces corrections. Attendre la nouvelle analyse avant toute recommandation de fusion.

Selon le relevé du responsable, la sécurité globale est C (9), la fiabilité E (10), la maintenabilité A (15), la couverture globale 73,6 % et la duplication 0,1 %. Sur le nouveau code, 22 problèmes, duplication 0,06 % et trois conditions en échec (sécurité C, fiabilité D et couverture 73,56 %). Cible A/A et au moins 80 %, idéalement 82 à 85 %. Conserver Sonar way, la définition du nouveau code, les secrets et la CI.

### Inventaire exploitable

Les lignes renvoient à la base de la PR. Les intitulés décrivent les règles signalées ou le risque observé. **ND** signifie gravité distante indisponible. Le projet est privé, la requête anonyme vide ne prouve aucune absence. Les captures Sonar ne sont pas présentes dans les pièces accessibles. Aucun identifiant de règle, statut ou décompte par emplacement déduit des seuls symptômes.

| Fichier et ligne | Règle ou sujet | Gravité | Cause et risque | Décision et preuve |
|---|---|---|---|---|
| CareerCalendarRepository.java 600–659 | construction SQL | ND | filtre chaîne interne pouvant accepter un fragment arbitraire à l’avenir | suppression de leagueStandingsSql, CTE commun constant, tests calendrier |
| même fichier 662–671 | findLatestLeagueTitleBefore | ND | filtre historique, risque de compter un titre non acquis | SEASON_COMPLETED constant, club et date liés, saison incomplète et borne stricte testées |
| même fichier 674 | findPilotLeagueStandings | ND | composition du classement | filtre de saison constant, ID lié, ordre par rang conservé, test effectifs |
| même fichier 711 | findRankedLeagueIdentities | ND | identité du club joueur | même CTE, test du marqueur 0 et de l’ordre des adversaires |
| même fichier 720 | findRankedRealLeagueClubs | ND | confusion club joueur et clubs réels | filtre statique, ordre officiel exact testé |
| ClubHistoryRepository.java 63–132 | SQL des buteurs | ND | nombre variable de paramètres et limite ajoutée en chaîne | tableau bigint JDBC, ANY, indicateur et limite liés, tests doublons, vide, classement et isolation |
| LiveMatchSessionService.java 307 | prédictibilité | ND | graine influençant le résultat sportif | SecureRandom à la création, test de publication unique |
| même fichier 641 | prédictibilité | ND | temps additionnel | même source, intervalle 3 inclus à 10 exclu, tests en direct |
| SecurityConfig.java 36 | HttpOnly du cookie CSRF | ND | lecture JavaScript nécessaire, exposition en cas de XSS | revue A ci-dessous, AuthSecurityTest et auth.spec |
| AuthController.java 67 | HttpOnly après connexion | ND | révocation du jeton précédent | revue B, tests de rotation session et invalidation CSRF |
| V4__extend_player_catalog.sql 21 | UPDATE global | Blocker | toutes les lignes touchées | revue C, Flyway sur PostgreSQL jetable |
| CareerOpponentRosterIntegrationTest.java 172 | comparaison de types | ND | simple différence insuffisante | deux List<Long>, contrôle de l’ensemble et de l’ordre inverse exact de la fixture |
| build_final_catalog.py 162 | coût de recherche regex | ND | entrées malformées longues | parcours linéaire et tests de chaînes longues |
| home.html 61, 86, 113 environ | tabindex négatif | ND | destination d’ancre, risque de perdre le focus | conservé sur sections nommées, hors tabulation, revue D |
| home.html 73 | image interactive | ND | focus sans contrôle natif | bouton transparent, texte alternatif conservé, tests Home et Edge |
| kit-preview.html 2–8 | rôle du canvas | ND | sémantique dupliquée ou invalide | image nommée sur conteneur, canvas décoratif pour le lecteur, erreur distincte, test KitPreview |
| ChampionsLeagueCalendarRepository.java 63 | EUROPA et europa | ND | confusion à la lecture | isEuropaLeague et appelant ChampionsLeaguePlayService, scénario européen |
| Test-CatalogLineupCollection.ps1 11 | commande masquée | ND | interception de Write-Progress | rappel injecté dans Invoke-CatalogCollection et Invoke-CatalogLineupCollection, test hors ligne |
| kit-renderer.ts 48 | parseInt global | ND | conversion de couleurs | Number.parseInt base 16, tests de masques, alpha, cache, couleurs et logo |
| register.spec.ts 210 | assertion implicite | ND | requête pendante à la destruction | vérifier son annulation et l’absence de connexion |
| career-calendar-api.spec.ts 173 | assertion implicite | ND | lecture d’un autre bilan | vérifier saison et date retournées |
| même fichier 255 | assertion implicite | ND | solde écrasé après erreur | vérifier 409, solde inchangé et absence de rechargement |
| prepare-season-audit.ps1 61 et 63 | analyse syntaxique du scanner | journal | apostrophe typographique dans une chaîne simple | guillemets doubles, analyse syntaxique locale sans lancer le benchmark |

### Alertes non identifiées individuellement

- **Sécurité (9 au total)** — répartition entre les appels SQL, l’aléatoire, les cookies et les éventuels autres sites inconnue. Distinguer issues et Security Hotspots.
- **Fiabilité (10)** — emplacements exacts des autres éléments interactifs et éventuelles autres règles inconnus.
- **Maintenabilité (15)** — autres tests ou occurrences non attribuables. La recherche locale de blocs simples `it(...)` sans assertion explicite ne remplace pas l’analyse de Sonar.
- Impossible de rattacher les 22 nouveaux problèmes au tableau ou de soustraire ses lignes aux totaux. À la prochaine analyse, relever clé, fichier, ligne, gravité, périmètre et état résiduel pour chaque catégorie.

## Justification des choix

Aucun fragment des requêtes étudiées ne provenait directement d’une entrée utilisateur. Les variantes sont désormais fermées à la compilation. Les valeurs sont liées par JDBC. Pour les buteurs, la surcharge filtrée vide retourne immédiatement une liste vide. Les autres variantes gardent tous les joueurs ou le premier avec LIMIT NULL ou 1. Aucun changement de transaction, d’index, de schéma ou du traitement en masse QUAL-01. Aucun benchmark des plans de ce filtre sur une carrière volumineuse.

Les deux tirages sportifs peuvent affecter indirectement les récompenses. La source d’entropie initiale est renforcée sans changer les bornes. La graine persistée et la simulation déterministe par minute restent en place, ainsi que le générateur dédié aux tirs au but. Aucun changement de barème. Les tests fonctionnels ne constituent pas une étude statistique.

Le catalogue reconnaît des suites maximales ASCII de majuscules, deux-points et chiffres. Le curseur avance sans réessayer les suffixes. Le filtrage par famille et la dernière valeur d’une clé répétée restent inchangés. Les tests couvrent notamment les couples adjacents, caractères Unicode et entrées malformées jusqu’à 250 000 lettres. Aucune preuve d’exploitation de l’ancienne expression.

### Revues humaines dans SonarCloud

Dans le [projet Coach](https://sonarcloud.io/dashboard?id=MaloD25_Coach&branch=main), choisir main puis la PR après publication. Ouvrir Issues, comparer Overall Code et New Code, filtrer par fichier et ouvrir chaque ligne. Examiner aussi Security Hotspots séparément. Consigner le raisonnement avant décision. Pour une [issue](https://docs.sonarsource.com/sonarqube-cloud/managing-your-projects/issues/editing), réserver False positive à une erreur démontrée du diagnostic. Si le signalement est exact mais le risque accepté, seul le responsable peut décider Accepted. Pour un [hotspot](https://docs.sonarsource.com/sonarqube-cloud/managing-your-projects/issues/reviewing-security-hotspots), utiliser Safe uniquement après vérification effective. En cas de doute, garder ouvert. Aucun statut modifié.

- **A — SecurityConfig**. La [protection CSRF Spring](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) reste active. Angular lit XSRF-TOKEN et envoie X-XSRF-TOKEN sur les mutations relatives. GET /api/auth/csrf initialise le jeton. Rendre ce cookie HttpOnly casserait la lecture. Il ne contient pas l’identifiant de session. Le test vérifie le refus de connexion sans jeton.
- **B — AuthController**. Après authentification, changement d’identifiant de session et invalidation du jeton par la stratégie CSRF avec le même dépôt de cookies. Angular doit ensuite pouvoir lire le nouveau jeton. Vérifier séparément sous HTTPS, dans le navigateur, la rotation, l’effacement au logout, JSESSIONID HttpOnly, Secure sur les cookies sensibles et SameSite adapté au déploiement. Ne pas copier les valeurs. Ces attributs effectifs derrière proxy restent à confirmer avant qualification A/B.
- **C — V4**. Le CASE convertit 14 anciens codes de poste sur tout le catalogue avant la contrainte. ELSE conserve les autres valeurs. Le coût d’écriture global est réel et intentionnel. Conserver la migration et son checksum. Documenter cette exception historique dans l’issue et soumettre son acceptation au responsable.
- **D — Accueil**. tabindex=-1 permet le focus programmatique et les ancres sans étape supplémentaire dans Tab. Vérifier la navigation Découvrir, les ancres et le lecteur d’écran avant toute qualification d’alerte persistante.

### Avertissement PL/SQL

La [documentation Sonar sur PL/SQL](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/languages/pl-sql) décrit un dictionnaire Oracle et l’accès à SYS.ALL_TAB_COLUMNS. PostgreSQL 17 ne fournit pas ce dictionnaire. Aucune correspondance PostgreSQL prise en charge identifiée pour S3641, S3921, S3651 et S3618. Conserver cet avertissement documenté, les migrations analysées et les contrôles Flyway sur PostgreSQL réel isolé. Ne pas fournir de connexion au scanner ni simuler Oracle. Le diagnostic de syntaxe PowerShell du journal est distinct du décompte d’avertissements du tableau de bord.

## Couverture et validation locale

Le scanner du workflow 262 annonce l’import d’un rapport JaCoCo et la lecture de frontend/coverage/lcov.info, puis l’échec du Gate. Les chemins des artefacts angular-lcov et java-analysis correspondent respectivement à 103/103 entrées LCOV et 172/172 sources JaCoCo du dépôt. La CI normalise le préfixe frontend. Les sources partent de la racine et les inclusions de tests séparent les specs Angular, backend/src/test et les tests de scripts. Aucun ajustement d’exclusion. L’existence des chemins ne garantit pas l’attribution de chaque branche par Sonar.

| Origine | Lignes touchées / mesurées | Branches touchées / mesurées |
|---|---:|---:|
| Angular CI 262 | 5 510 / 6 200 | 3 540 / 4 265 |
| Angular local préexistant (104 entrées) | 5 510 / 6 197 | 3 546 / 4 275 |
| Angular local ciblé (65 entrées) | 2 817 / 3 553 | 1 904 / 2 576 |
| Java CI 262 | 7 088 / 7 460 | 3 498 / 4 136 |
| Java local préexistant | 7 087 / 7 460 | 3 497 / 4 136 |
| Java local ciblé JaCoCo | 4 911 / 7 453 | 2 215 / 4 134 |

**Frontend.** Comparaison locale par fichier, suite préexistante puis sélection ciblée. kit-renderer.ts passe de 8 à 62 lignes sur 62 et de 0 à 23 branches sur 23. auth.ts et live-match-api.ts passent chacun de 13 à 14 lignes sur 14. career-calendar-api.ts passe de 59 à 61 branches sur 79. PackApi avait déjà 10/10 lignes et 5/5 branches, les nouveaux tests vérifient les effets de bord. Dans la CI initiale, les principaux volumes non couverts (lignes + branches) sont club-creation.html (102 + 45), club-shop.html (92 + 52), club-squad.ts (67 + 49), club-match.ts (22 + 77), club-calendar.ts (31 + 49) et club-packs.ts (41 + 37). Priorité aux états de refus d’achat, reprise, erreurs réseau et limites d’effectif.

**Backend.** Manques initiaux CI dans LiveMatchSessionService (37 + 47), ChampionsLeagueCalendarService (14 + 43), LiveMatchArticle (12 + 39), LiveMatchEngine (14 + 29), CareerForeignLeagueSimulator (11 + 30) et InternationalBallonOrRepository (4 + 28). Conserver les tests de concurrence existants. Revoir ensuite les branches de reprise, élimination, égalités et données historiques manquantes selon la prochaine analyse. Après extension de la sélection, JaCoCo confirme le passage sur les quatre lectures du classement (663, 674, 711, 720), la liaison des paramètres des buteurs (123) et les deux tirages (307, 641). Une branche de la sélection Europa/C1 à la ligne 158 reste non parcourue dans cette sélection.

Les suites ciblées et complètes n’ont pas le même périmètre. LCOV et JaCoCo ne mesurent pas les scripts PowerShell et Python. Les écarts entre le rapport local préexistant et la CI ne permettent pas de les considérer identiques. Impossible de recalculer la couverture Sonar du nouveau code sans le périmètre distant et ses dénominateurs. Aucun gain global extrapolé.

### Exécutions

- Angular, 178/178 tests dans 11 fichiers (33,72 s). Couverture V8 LCOV. Tests HTTP simulés, notamment renouvellement XSRF, 401, 403, 404 contre 503, conflit 409, relecture après réponse perdue sans seconde écriture. La relecture est demandée explicitement dans le test, aucune nouvelle relance automatique.
- Java 25, première sélection 27/27 puis 27/27 avec JaCoCo dans une copie temporaire. Sélection finale élargie avec JaCoCo et assertions supplémentaires, 33/33 sans omission en 1 min 50 s, incluant la carrière européenne et les tests du Ballon d’Or. PostgreSQL 17-alpine via Testcontainers, URL de secours volontairement injoignable. Aucun accès à la base de carrière.
- Python, 8 tests réussis. PowerShell, test des compositions réussi avec transport simulé, aucun appel API-Football. Analyse syntaxique des quatre scripts modifiés sans erreur.
- Edge local sur la véritable route Angular /, redimensionnement 1440 × 810, 768 × 1024, 390 × 844. Premier passage ordinateur trop précoce avant chargement différé. Rejeu après attente du DOM, cinq boutons avec images, Tab du premier vers le deuxième avec focus visible, aucun débordement horizontal et aperçu nommé sans message d’erreur aux trois tailles. Ni comparaison pixel par pixel ni lecteur d’écran physique.
- git diff --check sans erreur. Avertissements de conversion LF/CRLF de Git sous Windows.

Sélections reproductibles, depuis la racine avec dépendances installées, Docker disponible, PowerShell 7, Java 25, Node 24 et Python avec dépendances du catalogue.

```powershell
Push-Location frontend
npm.cmd test -- --watch=false --coverage --coverage-reporters=lcov --include=**/pack-api.spec.ts --include=**/kit-renderer.spec.ts --include=**/kit-preview.spec.ts --include=**/career-calendar-api.spec.ts --include=**/live-match-api.spec.ts --include=**/auth.spec.ts --include=**/register.spec.ts --include=**/home.spec.ts --include=**/club-packs.spec.ts --include=**/club-calendar.spec.ts --include=**/club-match.spec.ts
Pop-Location
Push-Location backend
.\mvnw.cmd --batch-mode -Pcoverage "-Dtest=AuthSecurityTest,CareerOpponentRosterIntegrationTest,CareerCalendarSchemaTest#aggregatesHistoricalScorerGoalsAcrossSeasons+excludesOtherClubsGoalsFromHistoricalTopScorer+exposesHistoricalScorersInStableRankingOrder+countsCompletedLeagueTitleAndPreservesItAcrossSeasons+finishesTheLiveSessionAndPublishesTheScoreOnce+savesATiedLiveCupMatchWithItsShootout+publishesHistoricalRecordsAndWinningStreaks,ChampionsLeagueCareerIntegrationTest#playsACompleteCareerWithLiveAndQuickMatchesAndKeepsTheEuropeanChampion,InternationalBallonOrTest" test jacoco:report
Pop-Location
python -B -m unittest discover -s scripts/catalog -p 'test_build_final_catalog.py'
pwsh -NoProfile -File ./scripts/catalog/Test-CatalogLineupCollection.ps1
```

### Validation complète réservée au responsable

Dans un terminal sans surcharge Spring vers une base réelle, Docker actif, outils ci-dessus. Utiliser uniquement les bases de test jetables. Le clean Maven renouvelle la mesure après les essais ciblés.

```powershell
Set-Location C:\Users\malod\Projets\football-manager
Push-Location frontend
npm test -- --watch=false --coverage --coverage-reporters=lcov
npm run build
Pop-Location
Push-Location backend
.\mvnw.cmd --batch-mode -Pcoverage clean verify
Pop-Location
git status --short --branch
git diff --check
```

Attendre zéro échec, budgets respectés, rapports LCOV et JaCoCo XML présents et aucun changement imprévu. En cas d’échec arrêter avant publication. Transmettre uniquement les totaux, erreurs anonymisées, conditions et emplacements Sonar résiduels. Après publication autorisée, vérifier les trois jobs historiques, l’import des deux rapports et le Gate sur le SHA de la PR, puis contrôler main après fusion. Ne pas partager les journaux bruts contenant des secrets.

## Fichiers et commits proposés

Depuis la racine, uniquement après validation, index initialement vide. Examiner chaque diff indexé avant de lancer sa commande de commit. Les nouveaux fichiers sont les deux specs pack-api et kit-renderer ainsi que ce rapport.

```powershell
git add -- backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java
git add -- backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueCalendarRepository.java
git add -- backend/src/main/java/com/malo/coach/calendar/ChampionsLeaguePlayService.java
git add -- backend/src/main/java/com/malo/coach/calendar/ClubHistoryRepository.java
git add -- backend/src/main/java/com/malo/coach/calendar/LiveMatchSessionService.java
git add -- backend/src/test/java/com/malo/coach/calendar/CareerCalendarSchemaTest.java
git add -- backend/src/test/java/com/malo/coach/calendar/CareerOpponentRosterIntegrationTest.java
git diff --cached --check
git diff --cached
git commit -m "fix(calendar): bind history filters and strengthen match randomness"
```

```powershell
git add -- scripts/benchmarks/prepare-season-audit.ps1
git add -- scripts/catalog/Invoke-CatalogCollection.ps1
git add -- scripts/catalog/Invoke-CatalogLineupCollection.ps1
git add -- scripts/catalog/Test-CatalogLineupCollection.ps1
git add -- scripts/catalog/build_final_catalog.py
git add -- scripts/catalog/test_build_final_catalog.py
git diff --cached --check
git diff --cached
git commit -m "fix(catalog): parse observations linearly and isolate progress reporting"
```

```powershell
git add -- frontend/src/app/pages/home/home.css
git add -- frontend/src/app/pages/home/home.html
git add -- frontend/src/app/pages/home/home.spec.ts
git add -- frontend/src/app/shared/components/kit-preview/kit-preview.html
git add -- frontend/src/app/shared/components/kit-preview/kit-preview.spec.ts
git add -- frontend/src/app/shared/kit/kit-renderer.ts
git add -- frontend/src/app/shared/kit/kit-renderer.spec.ts
git diff --cached --check
git diff --cached
git commit -m "fix(a11y): provide keyboard controls and a named kit preview"
```

```powershell
git add -- frontend/src/app/core/auth/auth.spec.ts
git add -- frontend/src/app/core/calendar/career-calendar-api.spec.ts
git add -- frontend/src/app/core/calendar/live-match-api.spec.ts
git add -- frontend/src/app/pages/register/register.spec.ts
git add -- frontend/src/app/core/pack/pack-api.spec.ts
git diff --cached --check
git diff --cached
git commit -m "test(frontend): cover session renewal and failed game requests"
```

```powershell
git add -- docs/design/integration/QUAL-02.md
git diff --cached --check
git diff --cached
git commit -m "docs(quality): document QUAL-02 findings and validation"
```

## Proposition de PR vers main

**QUAL-02 — Sécuriser les lectures du calendrier et renforcer les tests de non-régression**

Cette PR fixe la structure des requêtes de classement et de buteurs, renforce les tirages initiaux du direct et clarifie la sélection de compétition. Elle améliore l’accès clavier aux cartes et la description du maillot, sécurise la lecture des observations du catalogue et isole les simulations PowerShell. Les tests couvrent les sessions, les erreurs réseau, le recrutement, les bilans et les classements historiques. Aucun changement de migration, de contrat HTTP, de barème sportif, de seuil ou d’exclusion Sonar.

Validation ciblée réussie (33 Java, 178 Angular, 8 Python, compositions PowerShell et contrôles Edge). À compléter par les suites complètes, le build, le résultat de la CI et les revues Sonar décrites dans QUAL-02 avant décision de fusion.
