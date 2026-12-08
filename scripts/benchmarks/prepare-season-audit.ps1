param(
    [Parameter(Mandatory)][string]$CatalogDirectory,
    [Parameter(Mandatory)][string]$Jar,
    [Parameter(Mandatory)][string]$OutputDirectory
)

$ErrorActionPreference = 'Stop'
$guard = '^(SPRING_|COACH_|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$|_JAVA_OPTIONS$|POSTGRES_)'
if (Get-ChildItem Env: | Where-Object Name -Match $guard) {
    throw 'Lancer la recette dans un terminal isole sans configuration Spring, Java ou PostgreSQL heritee.'
}
$jarPath = (Resolve-Path -LiteralPath $Jar).Path
$catalogPath = (Resolve-Path -LiteralPath $CatalogDirectory).Path
if (Test-Path -LiteralPath $OutputDirectory) {
    throw 'Choisir un nouveau répertoire pour cette recette.'
}
$audit = (New-Item -ItemType Directory -Path $OutputDirectory).FullName
$overlay = (New-Item -ItemType Directory -Path (Join-Path $audit 'overlay/catalog') -Force).FullName
$expected = @{'leagues-pilot.tsv' = 5; 'clubs-pilot.tsv' = 96; 'players-pilot.tsv' = 2977}
foreach ($file in $expected.Keys) {
    $source = Join-Path $catalogPath $file
    $count = @(Get-Content -LiteralPath $source).Count - 1
    if ($count -ne $expected[$file]) { throw "Comptage inattendu pour $file ($count)." }
    Copy-Item -LiteralPath $source -Destination $overlay
    Write-Output "$file $count"
}

$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$name = 'coach-season09a-audit-db'
$dockerOptions = @('--rm','-d','--name',$name,'-p','127.0.0.1:55439:5432',
    '-e','POSTGRES_DB=season09a','-e','POSTGRES_USER=season09a','-e','POSTGRES_PASSWORD')
$container = docker run @dockerOptions postgres:17-alpine -c shared_preload_libraries=pg_stat_statements
if ($LASTEXITCODE) { throw 'Démarrage du PostgreSQL de recette impossible.' }
[IO.File]::WriteAllText((Join-Path $audit 'container-id.txt'), $container)
[IO.File]::WriteAllText((Join-Path $audit 'db-local.txt'), $env:POSTGRES_PASSWORD)
$env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:55439/season09a'
$env:SPRING_DATASOURCE_USERNAME = 'season09a'

Push-Location $audit
try {
    jar xf $jarPath BOOT-INF/classes BOOT-INF/lib
    if ($LASTEXITCODE) { throw 'Extraction du JAR impossible.' }
    @'
import com.malo.coach.CoachBackendApplication;
import org.springframework.boot.SpringApplication;
class ImportCatalog {
    public static void main(String[] args) {
        try (var context = SpringApplication.run(CoachBackendApplication.class, args)) {
            System.out.println("IMPORT_COMPLETE");
        }
    }
}
'@ | Set-Content -LiteralPath ImportCatalog.java -Encoding ASCII
    $cp = '.' + [IO.Path]::PathSeparator + 'overlay' + [IO.Path]::PathSeparator +
        'BOOT-INF/classes' + [IO.Path]::PathSeparator + 'BOOT-INF/lib/*'
    javac -encoding UTF-8 -cp $cp ImportCatalog.java
    if ($LASTEXITCODE) { throw 'Compilation du lanceur impossible.' }
    $common = @('--server.address=127.0.0.1','--server.port=0','--spring.flyway.clean-disabled=true')
    java -cp $cp ImportCatalog @common '--coach.catalog.organizations-import.enabled=true' '--coach.catalog.import.enabled=false' > org.log 2>&1
    if ($LASTEXITCODE) { throw 'Échec de l’import des organisations. Voir org.log.' }
    java -cp $cp ImportCatalog @common '--coach.catalog.organizations-import.enabled=false' '--coach.catalog.import.enabled=true' > players.log 2>&1
    if ($LASTEXITCODE) { throw 'Échec de l’import des joueurs. Voir players.log.' }
    'CREATE EXTENSION pg_stat_statements;' | docker exec -i $name psql -v ON_ERROR_STOP=1 -U season09a -d season09a
    if ($LASTEXITCODE) { throw 'Initialisation de pg_stat_statements impossible.' }
} finally {
    Pop-Location
    Remove-Item Env:POSTGRES_PASSWORD,Env:SPRING_DATASOURCE_PASSWORD,Env:SPRING_DATASOURCE_URL,Env:SPRING_DATASOURCE_USERNAME
}
