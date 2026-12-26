$ErrorActionPreference = 'Stop'
$collector = Join-Path $PSScriptRoot 'Invoke-CatalogCollection.ps1'
$testRoot = Join-Path ([IO.Path]::GetTempPath()) "coach-collection-test-$([Guid]::NewGuid().ToString('N'))"
$previousKey = $env:API_FOOTBALL_KEY
$env:API_FOOTBALL_KEY = 'simulated-sensitive-key'
$fake = @{ requests = [Collections.Generic.List[string]]::new(); sleeps = [Collections.Generic.List[int]]::new()
    mode = 'normal'; pages = 2; key = 'simulated-sensitive-key' }

function Assert($Condition, $Message) {
    if (!$Condition) { throw $Message }
}

$PSDefaultParameterValues = @{
    'Invoke-CatalogCollection.ps1:WaitForRateLimit' = {
        { param([int]$Milliseconds) $fake.sleeps.Add($Milliseconds) }
    }
    'Invoke-CatalogCollection.ps1:UtcNow' = {
        { [DateTimeOffset]::Parse('2026-12-10T12:00:00+00:00') }
    }
}

function Invoke-SimulatedCatalogRequest {
    param($Uri, $Headers, [switch]$UseBasicParsing, $TimeoutSec, $MaximumRedirection)
    Assert ($Headers['x-apisports-key'] -ceq $fake.key) 'En-tête absent ou priorité incorrecte.'
    $request = ([Uri]$Uri).PathAndQuery
    $fake.requests.Add($request)
    if ($fake.mode -eq '429') {
        $e = [Exception]::new($env:API_FOOTBALL_KEY)
        $e | Add-Member -NotePropertyName Response -NotePropertyValue ([pscustomobject]@{ StatusCode = 429; Headers = @{} })
        throw $e
    }
    $payload = @{ response = @(); errors = @() }
    $responseHeaders = @{}
    if ($request -match '^/leagues\?id=(\d+)$') {
        $payload.response = @(@{ league = @{ id = [int]$Matches[1] }
            seasons = @(@{ year = 2026; current = ($fake.mode -ne 'historical') }) })
    } elseif ($request -match '^/teams\?league=\d+&season=202[56]$') {
        $payload.response = @(@{ team = @{ id = 541 } }, @{ team = @{ id = 157 } })
        if ($fake.mode -eq 'restricted') { $payload.errors = @{ plan = 'Subscription restricted' } }
    } elseif ($request -match '^/players/squads\?team=(\d+)$') {
        $payload.response = @(@{ team = @{ id = [int]$Matches[1] }; players = @(@{ id = 99 }) })
    } elseif ($request -match '^/players\?league=(\d+)&page=(\d+)&season=(202[56])$') {
        $page = [int]$Matches[2]
        $payload.parameters = @{ league = $Matches[1]; page = $Matches[2]; season = $Matches[3] }
        $payload.paging = @{ current = $page; total = $fake.pages }
        $payload.response = @(@{ player = @{ id = $page }; statistics = @() })
        if ($fake.mode -eq 'duplicate') {
            $payload.response = @(@{ player = @{ id = 100 } }, @{ player = @{ id = 101 } })
        }
        if ($fake.mode -eq 'overlap') { $payload.response = @(@{ player = @{ id = 2 } }) }
        if ($fake.mode -eq 'outlier' -and $page -eq 2) {
            $payload.paging.total = 2
            $payload.response = @(@{ player = @{ id = 1 } }, @{ player = @{ id = 3 } })
        }
        if ($fake.mode -eq 'wrong-parameters') { $payload.parameters.season = '2024' }
        if ($fake.mode -eq 'replacement-total') { $payload.paging.total = 1 }
    } elseif ($request -match '^/teams/statistics\?league=(\d+)&season=(202[56])&team=(\d+)$') {
        $payload.response = @{ league = @{ id = [int]$Matches[1]; season = [int]$Matches[2] }
            team = @{ id = [int]$Matches[3] }; fixtures = @{} }
        if ($Matches[3] -eq '157' -and $fake.mode -in 'empty', 'html', 'truncated', 'malformed', 'business-error') {
            $body = switch ($fake.mode) {
                'empty' { '' }
                'html' { "<html>$($fake.key)</html>" }
                'truncated' { '{"errors":' }
                'malformed' { '{"errors":INVALID}' }
                'business-error' { '{"errors":{"upstream":"unavailable"}}' }
            }
            $bytes = [Text.Encoding]::UTF8.GetBytes([string]$body)
            $responseHeaders['Content-Type'] = if ($fake.mode -eq 'html') { 'text/html' } else { 'application/json' }
            $responseHeaders['Content-Length'] = $bytes.Length + $(if ($fake.mode -eq 'truncated') { 10 } else { 0 })
            return [pscustomobject]@{ Content = $body; StatusCode = 200; Headers = $responseHeaders
                RawContentStream = [IO.MemoryStream]::new($bytes) }
        }
    } elseif ($request -match '^/standings\?league=(\d+)&season=(202[56])$') {
        $standings = ,@(@{team = @{ id = 541 } }, @{team = @{ id = 157 } })
        $payload.response = @(@{ league = @{ id = [int]$Matches[1]; season = [int]$Matches[2]; standings = $standings } })
    } else { throw 'Requête inattendue dans le test.' }
    if ($fake.mode -eq 'quota') { $responseHeaders['x-ratelimit-requests-remaining'] = '5' }
    if ($fake.mode -eq 'echo') { $payload.echo = $fake.key }
    [pscustomobject]@{ Content = ($payload | ConvertTo-Json -Depth 10); Headers = $responseHeaders }
}

$simulated = { param($Options) Invoke-SimulatedCatalogRequest @Options }

try {
    $root = Join-Path $testRoot 'resume'
    $plan = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $root -Preview
    Assert ($plan.attempts -eq 0 -and !$plan.complete -and !(Test-Path $root)) 'Prévisualisation non passive.'
    $partial = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $root -MaxRequests 3
    Assert ($partial.attempts -eq 3 -and $partial.successes -eq 3 -and !$partial.complete) 'Budget ignoré.'
    $fake.requests.Clear()
    # Une date JSON peut déjà être un DateTime sous PowerShell 7.
    $culture = [cultureinfo]::CurrentCulture
    try {
        [cultureinfo]::CurrentCulture = [cultureinfo]::GetCultureInfo('fr-FR')
        $complete = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $root -IncludeStatistics
    } finally { [cultureinfo]::CurrentCulture = $culture }
    Assert ($complete.complete -and $complete.attempts -eq 3) 'Reprise ou pagination incorrecte.'
    Assert ($fake.requests[0] -eq '/players/squads?team=157' -and $fake.requests[2] -match 'page=2') 'Ordre ou cache incorrect.'
    Assert ($fake.sleeps.Count -gt 0 -and $fake.sleeps[0] -le 6100) 'Espacement non appliqué.'
    $again = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $root -IncludeStatistics
    Assert ($again.complete -and $again.attempts -eq 0) 'Cache valide retéléchargé.'
    $manifest = Get-Content (Join-Path $root 'manifest-2026-61-squads-and-statistics.json') -Raw | ConvertFrom-Json
    Assert ($manifest.complete -and $manifest.entries.Count -eq 6) 'Manifeste incorrect.'

    $fake.pages = 12
    $capped = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot (Join-Path $testRoot 'capped') -IncludeStatistics
    Assert ($capped.attempts -eq 7 -and !$capped.complete -and
        $capped.entries[-1].query -eq 'statistics-pages-4-to-12' -and
        $capped.entries[-1].status -eq 'configured-page-limit') 'Restriction de pagination ignorée.'

    $proRoot = Join-Path $testRoot 'pro'
    $fake.pages = 105
    $fake.sleeps.Clear()
    $large = & $collector -WebRequest $simulated -Season 2026 -League 61 -Plan Pro -Mode PlayerStatistics -CacheRoot $proRoot -MaxRequests 102 -DailyLimit 120 -RequestsPerMinute 60
    Assert ($large.attempts -eq 102 -and !$large.complete -and $large.stopReason -eq 'run-budget') 'Le budget Pro supérieur à 100 est ignoré.'
    Assert ($fake.sleeps.Count -gt 0 -and $fake.sleeps[0] -le 1017 -and $large.limits.perMinute -eq 60) 'Débit configuré ignoré.'
    $largeResume = & $collector -WebRequest $simulated -Season 2026 -League 61 -Plan Pro -Mode PlayerStatistics -CacheRoot $proRoot -DailyLimit 120
    Assert ($largeResume.complete -and $largeResume.attempts -eq 3) 'Reprise Pro incorrecte.'
    $fake.pages = 4
    $fake.requests.Clear()
    $past = & $collector -WebRequest $simulated -Season 2025 -League 61 -Plan Pro -Mode PlayerStatistics -CacheRoot $proRoot -DailyLimit 120
    Assert ($past.complete -and $past.attempts -eq 4 -and @($fake.requests | Where-Object { $_ -notmatch 'season=2025$' }).Count -eq 0) 'Saisons mélangées.'
    $localCap = & $collector -WebRequest $simulated -Season 2025 -League 39 -Plan Pro -Mode PlayerStatistics -CacheRoot $proRoot -DailyLimit 115
    Assert (!$localCap.complete -and $localCap.attempts -eq 1 -and $localCap.stopReason -eq 'local-daily-reserve') 'Quota local configurable ignoré.'

    $clubRoot = Join-Path $testRoot 'club-data'
    $clubStats = & $collector -WebRequest $simulated -Season 2025 -League 61 -Plan Pro -Mode ClubStatistics -CacheRoot $clubRoot
    Assert ($clubStats.complete -and @($clubStats.entries | Where-Object query -like 'teams/statistics*').Count -eq 2) 'Statistiques de clubs absentes.'
    $standings = & $collector -WebRequest $simulated -Season 2026 -League 61 -Plan Pro -Mode Standings -CacheRoot $clubRoot
    Assert ($standings.complete -and $standings.entries.query -contains 'standings?league=61&season=2026') 'Classement absent.'

    foreach ($case in @('quota', '429', 'restricted', 'historical', 'echo')) {
        $fake.mode = $case
        $caseRoot = Join-Path $testRoot $case
        $result = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $caseRoot
        Assert (!$result.complete) "Cas partiel présenté comme complet."
        switch ($case) {
            'quota' { Assert ($result.attempts -eq 1 -and $result.stopReason -eq 'daily-quota-reserve') 'Quota ignoré.' }
            '429' { Assert ($result.attempts -eq 1 -and $result.stopReason -eq 'http-429' -and
                $result.entries[0].details.httpStatus -eq 429 -and $result.entries[0].details.exception) '429 mal diagnostiqué.' }
            'restricted' { Assert ($result.attempts -eq 2 -and $result.entries.status -contains 'subscription-restricted') 'Restriction ignorée.' }
            'historical' { Assert ($result.attempts -eq 2 -and $result.entries.query -contains 'current-squads') 'Mélange de périodes.' }
            'echo' { Assert ($result.successes -eq 0 -and $result.entries.status -contains 'unsafe-response') 'Réponse sensible acceptée.' }
        }
        foreach ($file in (Get-ChildItem -LiteralPath $caseRoot -Filter '*.json')) {
            Assert (!((Get-Content -LiteralPath $file.FullName -Raw).Contains($env:API_FOOTBALL_KEY))) 'Clé révélée.'
        }
    }

    $legacyRoot = Join-Path $testRoot 'legacy'
    New-Item -ItemType Directory -Path (Join-Path $legacyRoot 'squads') -Force | Out-Null
    $legacy = Join-Path $legacyRoot 'squads/541.json'
    '{"errors":[],"response":[{"team":{"id":541},"players":[{"id":99}]}]}' | Set-Content -LiteralPath $legacy -Encoding UTF8
    $hash = (Get-FileHash -LiteralPath $legacy).Hash
    $fake.mode = 'normal'
    $adopted = & $collector -WebRequest $simulated -Season 2026 -League 61 -CacheRoot $legacyRoot -LegacyMaxAgeDays 7
    Assert ($adopted.complete -and $adopted.attempts -eq 3 -and $adopted.entries.status -contains 'legacy-cache') 'Cache historique non repris.'
    Assert ((Get-FileHash -LiteralPath $legacy).Hash -eq $hash) 'Cache historique modifié.'

    $repair = @{ Season = 2026; League = 39; Plan = 'Pro'; Mode = 'PlayerStatistics'; CacheRoot = (Join-Path $testRoot 'repair') }
    $fake.pages = 3
    $fake.mode = 'duplicate'
    $broken = & $collector -WebRequest $simulated @repair
    $duplicates = @($broken.entries | Where-Object status -eq 'duplicate-player-across-pages')
    Assert (!$broken.complete -and $duplicates.Count -eq 2 -and ($duplicates[0].details.pages -join ',') -eq '1,2,3') 'Diagnostic des doublons incomplet.'
    $original = Join-Path $repair.CacheRoot 'v1-players-league=39-page=2-season=2026.json'
    $originalHash = (Get-FileHash -LiteralPath $original).Hash
    $pointer = Join-Path $repair.CacheRoot 'players-39-2026-active.json'
    $fake.mode = 'normal'
    $rejected = & $collector -WebRequest $simulated @repair -RefreshPage 2
    Assert (!$rejected.complete -and $rejected.attempts -eq 1 -and !(Test-Path $pointer)) 'Rafraîchissement incohérent activé.'
    Assert ((Get-FileHash -LiteralPath $original).Hash -eq $originalHash) 'Page initiale modifiée.'
    $replacement = & $collector -WebRequest $simulated @repair -RefreshLeague
    Assert ($replacement.complete -and $replacement.attempts -eq 3 -and (Test-Path $pointer)) 'Lot isolé non activé.'
    $pointerHash = (Get-FileHash -LiteralPath $pointer).Hash
    foreach ($case in 'wrong-parameters', 'replacement-total', 'overlap') {
        $fake.mode = $case
        $failure = & $collector -WebRequest $simulated @repair -RefreshPage 1
        Assert (!$failure.complete -and $failure.attempts -eq 1 -and
            (Get-FileHash -LiteralPath $pointer).Hash -eq $pointerHash) 'Une page invalide a remplacé le lot actif.'
    }
    $fake.mode = 'normal'
    $pageRepair = & $collector -WebRequest $simulated @repair -RefreshPage 2
    Assert ($pageRepair.complete -and $pageRepair.attempts -eq 1) 'Rafraîchissement de la page refusé.'
    $published = & $collector -WebRequest $simulated @repair -Preview
    Assert ($published.complete -and $published.attempts -eq 0 -and
        (Get-FileHash -LiteralPath $original).Hash -eq $originalHash) 'Lot publié illisible ou cache initial modifié.'
    $pointerHash = (Get-FileHash -LiteralPath $pointer).Hash
    $incomplete = & $collector -WebRequest $simulated @repair -RefreshLeague -MaxRequests 2
    Assert (!$incomplete.complete -and (Get-FileHash -LiteralPath $pointer).Hash -eq $pointerHash) 'Lot isolé incomplet activé.'

    $repair.CacheRoot = Join-Path $testRoot 'outlier-page'
    $fake.mode = 'outlier'
    $outlier = & $collector -WebRequest $simulated @repair
    Assert (!$outlier.complete -and $outlier.entries.status -contains 'pagination-changed') 'Pagination incohérente acceptée.'
    $fake.mode = 'normal'
    $fake.requests.Clear()
    $fixed = & $collector -WebRequest $simulated @repair -RefreshPage 2
    Assert ($fixed.complete -and $fake.requests.Count -eq 1 -and $fake.requests[0] -match 'page=2&') 'La réparation ciblée ne corrige pas le lot.'

    $missing = @{ Season = 2026; League = 61; Plan = 'Pro'; Mode = 'ClubStatistics'; CacheRoot = (Join-Path $testRoot 'missing') }
    $diagnostics = @{empty = 'empty-response'; html = 'non-json-response'; truncated = 'truncated-response'
        malformed = 'invalid-json'; 'business-error' = 'api-error' }
    foreach ($case in $diagnostics.Keys) {
        $fake.mode = $case
        $failure = & $collector -WebRequest $simulated @missing -Team 157
        $entry = $failure.entries[-1]
        Assert ($entry.status -eq $diagnostics[$case] -and $entry.details.httpStatus -eq 200 -and
            $null -ne $entry.details.bodyBytes) 'Diagnostic HTTP ou JSON incomplet.'
        Assert (!((ConvertTo-Json $failure -Depth 20).Contains($fake.key))) 'Secret exposé dans le diagnostic.'
    }
    $null = & $collector -WebRequest $simulated @missing -Team 541
    $fake.mode = 'normal'
    $null = & $collector -WebRequest $simulated @missing -MaxRequests 1
    $recovered = & $collector -WebRequest $simulated @missing
    Assert ($recovered.complete -and $recovered.attempts -eq 1 -and
        $fake.requests[-1] -match 'team=157$') 'Réponse de club déjà valide retéléchargée.'

    $fakeRepo = Join-Path $testRoot 'fake-repo'
    $fakeScripts = Join-Path $fakeRepo 'scripts/catalog'
    New-Item -ItemType Directory -Path $fakeScripts -Force | Out-Null
    $fakeCollector = Join-Path $fakeScripts 'Invoke-CatalogCollection.ps1'
    Copy-Item -LiteralPath $collector -Destination $fakeCollector
    $fakeEnv = Join-Path $fakeRepo '.env'
    Set-Content -LiteralPath $fakeEnv -Value @('OTHER_KEY=unused', 'API_FOOTBALL_KEY = "dotenv-test-key"') -Encoding UTF8
    $keyTest = @{ Season = 2026; League = 39; Mode = 'PlayerStatistics'; MaxRequests = 1 }
    $priority = & $fakeCollector -WebRequest $simulated @keyTest -CacheRoot (Join-Path $testRoot 'env-priority')
    Assert ($priority.successes -eq 1) "La variable d’environnement doit être prioritaire."
    $env:API_FOOTBALL_KEY = $null
    $fake.key = 'dotenv-test-key'
    $fake.mode = 'echo'
    $dotenvCache = Join-Path $testRoot 'dotenv-cache'
    $dotenv = & $fakeCollector -WebRequest $simulated @keyTest -CacheRoot $dotenvCache
    Assert ($dotenv.entries.status -contains 'unsafe-response') 'Clé du .env ignorée ou divulguée.'
    foreach ($file in Get-ChildItem -LiteralPath $dotenvCache -Filter '*.json') {
        Assert (!((Get-Content -LiteralPath $file.FullName -Raw).Contains($fake.key))) 'Clé du .env persistée.'
    }
    $held = [IO.File]::Open($fakeEnv, 'Open', 'ReadWrite', 'None')
    try {
        $offline = & $fakeCollector -WebRequest $simulated @keyTest -CacheRoot (Join-Path $testRoot 'offline') -Preview
        Assert ($offline.attempts -eq 0) 'Lecture du .env en prévisualisation.'
    } finally { $held.Dispose() }
    Remove-Item -LiteralPath $fakeEnv -Force
    $missingKey = $false
    try { $null = & $fakeCollector -WebRequest $simulated @keyTest -CacheRoot (Join-Path $testRoot 'missing-key') }
    catch { $missingKey = $_.Exception.Message -like 'Clé API-Football absente*' }
    Assert $missingKey 'Message manquant pour une configuration sans clé.'
    'OK : prévisualisation, quotas, reprise, rafraîchissement, doublons, diagnostics HTTP et JSON, .env et sécurité.'
} finally {
    $env:API_FOOTBALL_KEY = $previousKey
    if (Test-Path -LiteralPath $testRoot) {
        $resolved = (Resolve-Path -LiteralPath $testRoot).ProviderPath
        if ($resolved -ceq [IO.Path]::GetFullPath($testRoot)) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
}
