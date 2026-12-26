$ErrorActionPreference = 'Stop'

$downloadScript = Join-Path $PSScriptRoot 'Get-CatalogSquadCache.ps1'
$testRoot = Join-Path ([System.IO.Path]::GetTempPath()) `
    "coach-cache-download-$([guid]::NewGuid().ToString('N'))"
$cachePath = Join-Path $testRoot 'Coach/catalog-cache/squads/541.json'

$oldLocalAppData = $env:LOCALAPPDATA
$oldApiKey = $env:API_FOOTBALL_KEY

$fakeApi = @{
    Calls = 0
    Body = '{"errors":[],"response":[{"team":{"id":541},"players":[{"id":278}]}]}'
}

function Invoke-SimulatedCatalogRequest {
    param(
        [string]$Uri,
        [hashtable]$Headers,
        [switch]$UseBasicParsing,
        [int]$TimeoutSec
    )

    $fakeApi.Calls++
    [pscustomobject]@{ Content = $fakeApi.Body }
}

$simulated = { param($Options) Invoke-SimulatedCatalogRequest @Options }

try {
    $env:LOCALAPPDATA = $testRoot
    $env:API_FOOTBALL_KEY = 'test-only'

    & $downloadScript -WebRequest $simulated -ApiTeamId 541 | Out-Null

    $savedBody = Get-Content -LiteralPath $cachePath -Raw -Encoding UTF8
    if ($fakeApi.Calls -ne 1 -or $savedBody -cne $fakeApi.Body) {
        throw 'La premiere reponse valide doit etre enregistree apres un seul appel.'
    }
    'OK : cache cree depuis une reponse valide.'

    $beforeHash = (Get-FileHash -LiteralPath $cachePath).Hash
    $env:API_FOOTBALL_KEY = $null

    & $downloadScript -WebRequest $simulated -ApiTeamId 541 | Out-Null

    if ($fakeApi.Calls -ne 1 -or (Get-FileHash -LiteralPath $cachePath).Hash -ne $beforeHash) {
        throw 'Le cache existant doit etre reutilise sans appel ni modification.'
    }
    'OK : cache reutilise sans cle ni appel.'

    $env:API_FOOTBALL_KEY = 'test-only'
    $fakeApi.Body = '{"errors":{"requests":"Quota atteint"},"response":[]}'
    $refreshError = $null

    try {
        & $downloadScript -WebRequest $simulated -ApiTeamId 541 -Refresh | Out-Null
    } catch {
        $refreshError = $_.Exception.Message
    }

    if ($fakeApi.Calls -ne 2 -or $refreshError -notlike 'API-Football a renvoye une erreur*') {
        throw "Le rafraichissement devait signaler une erreur API. Recu : $refreshError"
    }
    if ((Get-FileHash -LiteralPath $cachePath).Hash -ne $beforeHash) {
        throw 'Une erreur API ne doit pas modifier le cache existant.'
    }
    'OK : erreur API signalee et dernier cache valide preserve.'
    $fakeApi.Body = '{"errors":[],"response":[{"team":{"id":541},"players":[{"id":278},{"id":653}]}]}'

    & $downloadScript -WebRequest $simulated -ApiTeamId 541 -Refresh | Out-Null

    $updatedBody = Get-Content -LiteralPath $cachePath -Raw -Encoding UTF8
    if ($fakeApi.Calls -ne 3 -or $updatedBody -cne $fakeApi.Body) {
        throw 'Le rafraichissement valide doit remplacer le cache apres un seul appel.'
    }
    'OK : rafraichissement valide, cache remplace.'
} finally {
    $env:LOCALAPPDATA = $oldLocalAppData
    $env:API_FOOTBALL_KEY = $oldApiKey
    if (Test-Path -LiteralPath $testRoot) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force
    }
}