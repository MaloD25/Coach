$ErrorActionPreference = 'Stop'

try {
    $root = Split-Path -Parent $PSScriptRoot
    $envPath = Join-Path $root '.env'
    if (-not (Test-Path -LiteralPath $envPath -PathType Leaf)) {
        throw 'Fichier .env absent a la racine du projet.'
    }

    $required = 'POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD'
    $settings = @{}
    # Compose subset: one assignment per line, optional comments, no expansion or escapes.
    $assignment = '^\s*(?<name>[A-Za-z_][A-Za-z0-9_]*)[ \t]*=[ \t]*'
    $literal = '(?:''(?<single>[^''\\]*)''|"(?<double>[^"\\$]*)"|(?<plain>[A-Za-z0-9._@%+=:/-]*))(?:[ \t]+#.*)?[ \t]*$'
    $lineNumber = 0
    foreach ($line in Get-Content -LiteralPath $envPath -Encoding UTF8) {
        $lineNumber++
        if ($line -match '^\s*(?:#.*)?$') { continue }
        if ($line -notmatch $assignment) {
            throw "Syntaxe .env non prise en charge a la ligne $lineNumber."
        }
        $name = $Matches.name
        if ($name -notin $required) {
            # Reject unsupported records so a multiline value cannot hide an assignment.
            if ($line -notmatch ($assignment + $literal)) {
                throw "Syntaxe .env non prise en charge a la ligne $lineNumber."
            }
            continue
        }
        if ($name -cnotin $required -or $line -notmatch ($assignment + $literal)) {
            throw "Syntaxe .env non prise en charge pour $name."
        }
        if ($settings.ContainsKey($name)) { throw "Parametre .env en double : $name." }
        $value = $Matches.single + $Matches.double + $Matches.plain
        if ([string]::IsNullOrWhiteSpace($value)) { throw "Parametre .env vide : $name." }
        $settings[$name] = $value
    }

    foreach ($name in $required) {
        if (-not $settings.ContainsKey($name)) { throw "Parametre .env manquant : $name." }
        $inherited = [Environment]::GetEnvironmentVariable($name, 'Process')
        if ($null -ne $inherited -and $inherited -cne $settings[$name]) {
            throw "Contradiction entre .env et la variable heritee $name."
        }
    }
    if ($settings.POSTGRES_DB -notmatch '\A[A-Za-z0-9_][A-Za-z0-9_-]{0,62}\z') {
        throw 'Nom de base invalide pour POSTGRES_DB.'
    }

    $processInfo = New-Object System.Diagnostics.ProcessStartInfo
    $processInfo.FileName = Join-Path ([Environment]::SystemDirectory) 'cmd.exe'
    $processInfo.Arguments = '/d /c .\mvnw.cmd spring-boot:run'
    $processInfo.WorkingDirectory = Join-Path $root 'backend'
    $processInfo.UseShellExecute = $false
    $childEnvironment = $processInfo.EnvironmentVariables

    $overrides = '^(SPRING_(DATASOURCE|FLYWAY|CONFIG|PROFILES|DOCKER_COMPOSE)_|SPRING_APPLICATION_JSON$|MAVEN_(ARGS|OPTS)$|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$|_JAVA_OPTIONS$|COMPOSE_(ENV_FILES|DISABLE_ENV_FILE|FILE)$)'
    foreach ($name in $childEnvironment.Keys) {
        if (($name -replace '[.-]', '_') -match $overrides) {
            throw "Surcharge de configuration non autorisee : $name."
        }
    }

    $childEnvironment.Remove('API_FOOTBALL_KEY')
    foreach ($name in $required) { $childEnvironment.Remove($name) }
    $childEnvironment['SPRING_DATASOURCE_URL'] = 'jdbc:postgresql://127.0.0.1:5433/' + $settings.POSTGRES_DB
    $childEnvironment['SPRING_DATASOURCE_USERNAME'] = $settings.POSTGRES_USER
    $childEnvironment['SPRING_DATASOURCE_PASSWORD'] = $settings.POSTGRES_PASSWORD

    $process = [Diagnostics.Process]::Start($processInfo)
    try {
        $process.WaitForExit()
        $exitCode = $process.ExitCode
    } finally {
        $process.Dispose()
    }
    exit $exitCode
} catch {
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}
