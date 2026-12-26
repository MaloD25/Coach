# PRE-INT-01 — État de référence

## Avancement de la refonte

### Répartition permanente

Codex assure analyse, architecture, intégration Figma, développement, tests ciblés, diagnostics, recette navigateur, sécurité, performances, non-régression et documentation. Il consulte Git et prépare les commandes PowerShell. Le responsable exécute les opérations Git courantes (actualisation, branche, indexation, commits, push et fusion), les suites complètes pertinentes et builds finaux. Il complète la validation visuelle, crée les PR et vérifie GitHub Actions et SonarQube. Toute exception exige une autorisation explicite limitée à l’opération concernée. Distinguer dans chaque lot résultats constatés, résultats communiqués et étapes en attente.

Les PR nº 61 (responsive), nº 62 ([INT-01 — Ressources et socle](INT-01.md)) et nº 63 ([INT-02 — Composants communs](INT-02.md)) sont intégrées à main. Le [manifeste INT-01](INT-01-manifest.csv) décrit la base avant les quatre SVG d’INT-02. La dernière correction locale de hauteur de la barre privée est absente de la PR nº 63 et conservée séparément.

Le responsable a validé [INT-03 — Accueil public et authentification](INT-03.md), [INT-04 — Création du club](INT-04.md) et [INT-05 — Accueil connecté](INT-05.md). Les PR nº 64 à 66 sont fusionnées dans main.

[INT-06 — Effectif](INT-06.md) et [INT-07 — Packs](INT-07.md) sont intégrés dans main. [INT-08 — Calendrier et compétitions](INT-08.md) est intégré dans main. [INT-09 — Match en direct](INT-09.md) et [INT-10 — Vie du club et boutiques](INT-10.md) sont intégrés dans main (PR nº 70). [INT-11 — Bilan de saison et récompenses](INT-11.md) est validé localement. [INT-12 — Profil et paramètres](INT-12.md) est en recette sur la même branche `feature/int-11-season` pour une PR commune vers main. Les [critères responsive par interface](04-validation.md#critères-responsive-par-interface) restent applicables.

## Résultats communiqués pour PRE-INT-02

Le responsable a confirmé le succès des suites frontend et backend et du build Angular sous PowerShell 7.7.1, Node.js 24.13.1, npm 11.8.0 et Java 25.0.1. Les totaux des suites complètes et les éventuels avertissements du build ne sont pas renseignés. Les trois suites ciblées ClubMatch, ClubLife et ClubHistory avaient déjà réussi (76 tests).

PostgreSQL 17 était opérationnel avec 41 migrations Flyway appliquées avec succès. La sauvegarde de 4 150 981 octets a été contrôlée en lecture et son empreinte SHA-256 enregistrée. Aucune restauration effective n’a été rapportée.

Les étapes ci-dessous conservent la procédure et l’état Git antérieur aux commits. La recette sur appareils réels décrite dans [le suivi responsive](../../responsive-audit.md), les contrôles GitHub Actions et le Quality Gate SonarQube restent à confirmer avant fusion.

[Plan](01-plan.md) · [Contrats](02-fonctionnel.md) · [Missions](03-missions.md) · [Validation](04-validation.md) · [Ressources](ressources.csv) · [API](api.txt) · [Inventaire](inventaire.txt)

Les sept documents sont des instantanés DESIGN-17E. Les chemins et versions décrivent cette base. Les liens Figma supposent un accès au fichier. Ne pas publier ces documents hors du projet sans revue des droits.

## Session de validation

Depuis la racine football-manager dans une **nouvelle session PowerShell 7.4 ou ultérieure** (redirections natives binaires). Exécuter les blocs dans l’ordre. Utiliser uniquement le Docker local de développement, sans surcharge Compose, profil Spring externe, configuration Maven personnalisée ni variables de production. Prévoir Docker Desktop Linux, image postgres:17 et téléchargement possible de postgres:17-alpine et des images auxiliaires Testcontainers, JDK 25, Node 24 comme en CI, dépendances frontend déjà présentes. Aucune installation automatique. Arrêter au premier échec et transmettre uniquement le diagnostic expurgé.

### 1. Racine — dépôt et outils

~~~powershell
if ($PSVersionTable.PSVersion -lt [version]'7.4') { throw 'PowerShell 7.4 minimum' }
$root = (Get-Location).Path
git status -sb -uall
git diff --stat
git diff --check
git diff --cached --stat
git rev-list --left-right --count main...HEAD
node --version
npm.cmd --version
java -version
docker context show
docker compose ps database
docker compose port database 5432
~~~

Attendu sur la base de travail initiale : feature/responsive-ui, 0 et 5, aucun fichier indexé, aucune erreur de diff. Après documentation : 24 suivis modifiés dont AGENTS.md et 9 nouveaux dont match-compact.css et les huit documents. Transmettre ces résultats, versions et état du service. Vérifier visuellement le contexte local et le port 127.0.0.1:5433. Si la base habituelle est arrêtée, confirmer le volume existant avant tout démarrage. Ne pas initialiser une nouvelle base pour la sauvegarde.

### 2. Racine — sauvegarde locale de développement

Choisir un profil Windows privé sur disque chiffré, hors synchronisation, espace suffisant. Confirmer que le service database est celui du projet et que la base contient les données attendues. Éviter les écritures concurrentes pendant la référence. Le dump contient des données sensibles. Ne jamais le joindre au rapport. Ce bloc ne restaure rien.

~~~powershell
$ErrorActionPreference = 'Stop'
if ($PSVersionTable.PSVersion -lt [version]'7.4') { throw 'Redirection binaire non sûre' }
$dest = Join-Path $env:LOCALAPPDATA ('CoachBackups/' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $dest -ErrorAction Stop | Out-Null
$dump = Join-Path $dest 'coach.dump'
docker compose exec -T database sh -ec 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > $dump
if ($LASTEXITCODE -ne 0 -or (Get-Item $dump).Length -eq 0) { throw 'Dump incomplet' }
$cid = docker compose ps -q database
if ($LASTEXITCODE -ne 0 -or @($cid).Count -ne 1 -or $cid -notmatch '^[a-f0-9]{12,64}$') { throw 'Service ambigu' }
$image = docker inspect --format '{{.Image}}' $cid
if ($LASTEXITCODE -ne 0 -or $image -notmatch '^sha256:[a-f0-9]{64}$') { throw 'Image inconnue' }
docker run --rm --network none --mount "type=bind,source=$dest,target=/backup,readonly" $image pg_restore --file=/dev/null /backup/coach.dump
if ($LASTEXITCODE -ne 0) { throw 'Archive illisible' }
(Get-FileHash $dump -Algorithm SHA256).Hash | Set-Content (Join-Path $dest 'coach.sha256')
(Get-Item $dump).Length
$dest
~~~

Attendu : taille positive, lecture intégrale par pg_restore réussie dans un conteneur éphémère sans réseau, empreinte conservée localement. Cela ne garantit pas une restauration effective. Conserver une copie chiffrée hors machine selon les règles du projet. Transmettre seulement la taille et la réussite des contrôles.

### 3. Racine — migrations de développement en lecture seule

~~~powershell
$versions = Get-ChildItem backend/src/main/resources/db/migration -Filter 'V*.sql' |
    ForEach-Object { if ($_.Name -match '^V(\d+)__') { [int]$Matches[1] } } | Sort-Object
$versions.Count
$versions[-1]
$sql = 'BEGIN READ ONLY; SELECT version,success FROM public.flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank; COMMIT;'
$sql | docker compose exec -T database sh -ec 'exec psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
if ($LASTEXITCODE -ne 0) { throw 'Historique non vérifié' }
~~~

Attendu : 41 scripts, V41 en dernier, versions 1 à 41 appliquées avec succès sur une base à jour. Signaler toute différence sans lancer migrate, repair ou clean Flyway. Ce relevé ne compare pas les checksums avec la base locale. La suite suivante valide les scripts sur PostgreSQL isolé.

### 4. frontend — tests complets puis build

~~~powershell
Set-Location (Join-Path $root 'frontend')
npm.cmd test -- --watch=false
if ($LASTEXITCODE -ne 0) { throw 'Tests Angular en échec' }
npm.cmd run build
if ($LASTEXITCODE -ne 0) { throw 'Build en échec' }
~~~

Transmettre nombres de fichiers et tests réussis, ignorés, en échec, durée, taille initiale et avertissements de budgets. En cas d’erreur, fournir le premier diagnostic et la pile utile, sans données personnelles.

### 5. backend — vérification complète

Utiliser une session sans identifiants de développement. Les contextes isolés configurent explicitement les deux connexions sur PostgreSQL Testcontainers. CoachBackendApplicationTests contrôle les URL de l’application et de Flyway. CareerUpgradeMigrationTest teste des montées de version. Ne jamais remplacer Testcontainers par le port 5433.

~~~powershell
Set-Location (Join-Path $root 'backend')
if (Get-ChildItem Env: | Where-Object Name -Match '^(SPRING_|FLYWAY_|POSTGRES_|PGHOST|PGDATABASE|PGUSER|PGPASSWORD|JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|_JAVA_OPTIONS|MAVEN_ARGS|MAVEN_OPTS|TESTCONTAINERS_REUSE_ENABLE)') { throw 'Utiliser un terminal sans surcharge de configuration' }
.\mvnw.cmd --version
if ($LASTEXITCODE -ne 0) { throw 'Wrapper indisponible' }
.\mvnw.cmd --batch-mode clean verify
if ($LASTEXITCODE -ne 0) { throw 'Échec Maven' }
Get-ChildItem target/surefire-reports -Filter '*.txt' |
    Where-Object Name -Match 'CoachBackendApplicationTests|CareerUpgradeMigrationTest' |
    Select-String 'Tests run:'
Set-Location $root
git status -sb -uall
git diff --check
~~~

Attendu : Maven 3.10.0 via wrapper, Java 25, BUILD SUCCESS, tests de démarrage et migrations réellement exécutés. clean Maven reconstruit target. Communiquer les deux résumés, le total Maven, les tests ignorés et les différences Git. Ne pas partager .env, dump, jetons, URL privées ou journaux complets.

## Revue et proposition de livraison

- RESP-06 — création, tous les fichiers modifiés de club-life et club-shop. Inclure les règles history-player-card du composant partagé et la partie RESP-06 de responsive-audit.md. Si le sélecteur commun est indivisible, conserver le CSS partagé entier ici et vérifier les deux usages. Tester noms longs, clavier et ordre visuel de l’historique à 779/780 et 1199/1200.
- RESP-07 — les sept fichiers suivis de club-match et match-compact.css indispensable, règles match-mini restantes et partie RESP-07 de l’audit. Tester focus au retour, commande compacte, défilement, 520/521 et 860/861, gardien en paysage court, zoom et reprise réseau.
- Documentation — AGENTS.md et docs/design/integration dans un commit distinct. Revoir avant indexation. Les 5 commits précédents font déjà partie de la branche.
- Après accord seulement, PR responsive vers main avec résultats, contrôles visuels et revue du diff complet depuis la base commune. Vérifier CI et SonarQube distants. Après intégration autorisée, repartir de main actualisée pour chaque branche feature/int-NN-description suivant la matrice. Aucune mission graphique avant validation.
