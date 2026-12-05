$ErrorActionPreference = 'Stop'
$testRoot = Join-Path ([IO.Path]::GetTempPath()) "coach backend test $([Guid]::NewGuid().ToString('N'))"
$envPath = Join-Path $testRoot '.env'
$backendPath = Join-Path $testRoot 'backend'
$launcherPath = Join-Path $testRoot 'scripts\Start-CoachBackend.ps1'
$driverPath = Join-Path $testRoot 'Invoke-TestLauncher.ps1'
$shell = Join-Path ([Environment]::SystemDirectory) 'WindowsPowerShell\v1.0\powershell.exe'
$testCount = 0

function Assert($Condition, $Message) {
    if (-not $Condition) { throw $Message }
}

function Invoke-Launcher($Lines, $ExpectedExit, $ExpectedMessage, $AdditionalEnvironment = @{}) {
    if ($null -ne $Lines) { Set-Content -LiteralPath $envPath -Value $Lines -Encoding UTF8 }
    $launch = New-Object Diagnostics.ProcessStartInfo
    $launch.FileName = $shell
    $launch.Arguments = '-NoProfile -ExecutionPolicy Bypass -File "' + $driverPath + '"'
    $launch.WorkingDirectory = [IO.Path]::GetTempPath()
    $launch.UseShellExecute = $false
    $launch.RedirectStandardError = $true
    $launch.RedirectStandardOutput = $true
    $launch.EnvironmentVariables.Clear()
    foreach ($name in 'SystemRoot', 'Path', 'TEMP', 'TMP') {
        $launch.EnvironmentVariables[$name] = [Environment]::GetEnvironmentVariable($name)
    }
    $launch.EnvironmentVariables['COACH_CLUB_LOGOS_DIRECTORY'] = 'fake-logo-directory'
    foreach ($name in $AdditionalEnvironment.Keys) {
        $launch.EnvironmentVariables[$name] = $AdditionalEnvironment[$name]
    }
    $child = [Diagnostics.Process]::Start($launch)
    try {
        $stdout = $child.StandardOutput.ReadToEndAsync()
        $stderr = $child.StandardError.ReadToEndAsync()
        $child.WaitForExit()
        $output = $stdout.Result + $stderr.Result
        $script:testCount++
        Assert ($child.ExitCode -eq $ExpectedExit) "Code de sortie inattendu (cas $script:testCount, code $($child.ExitCode))."
        Assert ($output.Contains($ExpectedMessage)) "Diagnostic inattendu (cas $script:testCount)."
        Assert ($output -notmatch 'from-parent-key|from-file-key|fake\$pass|fake-user') 'Valeur de test divulguee.'
        if ($ExpectedExit -eq 1) {
            Assert (-not $output.Contains('FAKE BACKEND OK')) 'Le processus backend ne devait pas demarrer.'
        }
    } finally {
        $child.Dispose()
    }
}

try {
    New-Item -ItemType Directory -Path $backendPath, (Split-Path -Parent $launcherPath) -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Start-CoachBackend.ps1') -Destination $launcherPath
    Set-Content -LiteralPath $driverPath -Encoding ASCII -Value @'
$names = 'API_FOOTBALL_KEY', 'SPRING_DATASOURCE_URL', 'SPRING_DATASOURCE_USERNAME',
    'SPRING_DATASOURCE_PASSWORD', 'POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD'
$before = @{}
foreach ($name in $names) { $before[$name] = [Environment]::GetEnvironmentVariable($name) }
& (Join-Path $PSScriptRoot 'scripts\Start-CoachBackend.ps1')
$result = $LASTEXITCODE
foreach ($name in $names) {
    if ($before[$name] -cne [Environment]::GetEnvironmentVariable($name)) { exit 99 }
}
exit $result
'@
    Set-Content -LiteralPath (Join-Path $backendPath 'mvnw.cmd') -Encoding ASCII -Value @'
@echo off
if not "%*"=="spring-boot:run" exit /b 92
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Check-Backend.ps1"
exit /b %errorlevel%
'@
    Set-Content -LiteralPath (Join-Path $backendPath 'Check-Backend.ps1') -Encoding ASCII -Value @'
if ($env:SPRING_DATASOURCE_URL -cne 'jdbc:postgresql://127.0.0.1:5433/coach_test-01') { exit 93 }
if ($env:SPRING_DATASOURCE_USERNAME -cne 'fake-user') { exit 94 }
if ($env:SPRING_DATASOURCE_PASSWORD -cne 'fake$pass #&%!=') { exit 95 }
if (Test-Path Env:API_FOOTBALL_KEY) { exit 96 }
if ($env:COACH_CLUB_LOGOS_DIRECTORY -ne 'fake-logo-directory') { exit 97 }
if ((Get-Location).Path -ne $PSScriptRoot) { exit 98 }
'FAKE BACKEND OK'
exit 37
'@
    $valid = @(
        ' # commentaire',
        'POSTGRES_DB=coach_test-01 # commentaire',
        'POSTGRES_USER = "fake-user" # commentaire',
        'POSTGRES_PASSWORD=''fake$pass #&%!=''',
        'API_FOOTBALL_KEY=from-file-key'
    )

    Invoke-Launcher $null 1 'Fichier .env absent'
    Invoke-Launcher $valid 37 'FAKE BACKEND OK'
    Invoke-Launcher $valid 37 'FAKE BACKEND OK' @{API_FOOTBALL_KEY = 'from-parent-key'; POSTGRES_DB = 'coach_test-01'}
    foreach ($name in 'POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD') {
        $otherLines = @($valid | Where-Object { $_ -notmatch "^$name\b" })
        Invoke-Launcher $otherLines 1 "Parametre .env manquant : $name"
        foreach ($blank in '=', '=""', "='   '") {
            Invoke-Launcher ($otherLines + "$name$blank") 1 "Parametre .env vide : $name"
        }
    }
    Invoke-Launcher ($valid + 'POSTGRES_DB=duplicate') 1 'Parametre .env en double : POSTGRES_DB'
    $withoutPassword = $valid | Where-Object { $_ -notmatch '^POSTGRES_PASSWORD' }
    foreach ($unsupported in 'POSTGRES_PASSWORD=${SECRET}', 'POSTGRES_PASSWORD="$SECRET"',
            'POSTGRES_PASSWORD="abc\n"', "POSTGRES_PASSWORD='abc", 'POSTGRES_PASSWORD=raw space') {
        Invoke-Launcher ($withoutPassword + $unsupported) 1 'Syntaxe .env non prise en charge pour POSTGRES_PASSWORD'
    }
    Invoke-Launcher ($valid + "OTHER='multiline") 1 'Syntaxe .env non prise en charge a la ligne'
    $withoutDatabase = $valid | Where-Object { $_ -notmatch '^POSTGRES_DB' }
    Invoke-Launcher ($withoutDatabase + 'POSTGRES_DB="db?user=value"') 1 'Nom de base invalide pour POSTGRES_DB'
    Invoke-Launcher $valid 1 'variable heritee POSTGRES_PASSWORD' @{POSTGRES_PASSWORD = 'other-fake-value'}
    foreach ($name in 'SPRING_DATASOURCE_URL', 'SPRING_FLYWAY_URL', 'spring.flyway.url',
            'SPRING_APPLICATION_JSON', 'SPRING_CONFIG_LOCATION', 'SPRING_PROFILES_ACTIVE', 'MAVEN_OPTS', 'COMPOSE_ENV_FILES') {
        Invoke-Launcher $valid 1 "Surcharge de configuration non autorisee : $name" @{$name = 'fake-override'}
    }
    "Tests du lanceur valides : $testCount."
} finally {
    $resolved = (Resolve-Path -LiteralPath $testRoot -ErrorAction SilentlyContinue).Path
    if ($resolved -and $resolved -eq $testRoot) { Remove-Item -LiteralPath $resolved -Recurse -Force }
}
