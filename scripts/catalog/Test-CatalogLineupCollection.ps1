$ErrorActionPreference = 'Stop'
$collector = Join-Path $PSScriptRoot 'Invoke-CatalogCollection.ps1'
$testRoot = Join-Path ([IO.Path]::GetTempPath()) "coach-lineups-$([Guid]::NewGuid().ToString('N'))"
$previousKey = $env:API_FOOTBALL_KEY
$env:API_FOOTBALL_KEY = 'simulated-lineup-secret'
$fake = @{ requests = [Collections.Generic.List[string]]::new(); mode = 'normal'; count = 21; league = 39 }
$progressMessages = [Collections.Generic.List[string]]::new()

function Assert($Condition, $Message) { if (!$Condition) { throw $Message } }
$PSDefaultParameterValues = @{ 'Invoke-CatalogCollection.ps1:WaitForRateLimit' = { {} } }
function Write-Progress {
    param($Activity, $Status, [switch]$Completed)
    if (!$Completed) { $progressMessages.Add($Status) }
}

function New-Fixture($Id) {
    @{
        fixture = @{ id = [int]$Id; status = @{ short = 'FT' }; date = '2026-11-01T12:00:00Z'; timestamp = 1793534400 }
        league = @{ id = $fake.league; season = 2026 }
        teams = @{ home = @{ id = 51 }; away = @{ id = 52 } }
    }
}

function New-Lineups($Id) {
    if ($fake.mode -eq 'partial' -and $Id -eq 1001) { return }
    foreach ($team in 51, 52) {
        $xi = @(foreach ($jersey in 1..11) {
            $grid = if ($jersey -eq 1) { '1:1' } else { "2:$($jersey - 1)" }
            if ($fake.mode -eq 'partial' -and $jersey -eq 2) { $grid = $null }
            @{ player = @{ id = $team * 100 + $jersey; number = $jersey; pos = 'D'; grid = $grid } }
        })
        $formation = if ($fake.mode -ne 'partial') { '4-4-2' }
        @{ team = @{ id = $team }; formation = $formation; startXI = $xi }
    }
}

function Invoke-SimulatedCatalogRequest {
    param($Uri, $Headers, [switch]$UseBasicParsing, $TimeoutSec, $MaximumRedirection)
    if ($Headers['x-apisports-key'] -cne $env:API_FOOTBALL_KEY) { throw 'Incorrect credentials in test.' }
    $request = ([Uri]$Uri).PathAndQuery
    $fake.requests.Add($request)
    $responseHeaders = @{}
    $rows = switch -Regex ($request) {
        '^/leagues\?id=39$' {
            @{ league = @{ id = 39 }; seasons = @(@{ year = 2026; coverage = @{ fixtures = @{ lineups = $true } } }) }
            if ($fake.mode -eq 'quota') { $responseHeaders['x-ratelimit-requests-remaining'] = '5' }
        }
        '^/leagues\?id=66$' {
            @{ league = @{ id = 66 }; seasons = @(@{ year = 2026; start = '2026-06-15'
                coverage = @{ fixtures = @{ lineups = $true } } }) }
        }
        '^/fixtures\?from=2026-06-15&league=66&season=2026&status=FT-AET-PEN&to=2026-12-02$' {
            New-Fixture 1001
        }
        '^/fixtures\?from=2026-07-01&league=39&season=2026&status=FT-AET-PEN&to=2026-12-02$' {
            for ($number = 1; $number -le $fake.count; $number++) { New-Fixture (1000 + $number) }
        }
        '^/fixtures\?ids=([0-9-]+)$' {
            foreach ($id in ($Matches[1] -split '-')) {
                if ($fake.mode -eq 'missing-match' -and $id -eq '1001') { continue }
                $row = New-Fixture $id
                $row.lineups = @(New-Lineups $id)
                $row.events = @('excluded from stored snapshot')
                if ($fake.mode -eq 'echo') { $row.events = @($env:API_FOOTBALL_KEY) }
                $row
            }
        }
        '^/fixtures/lineups\?fixture=(\d+)$' { New-Lineups $Matches[1] }
        default { throw 'Unexpected simulated request.' }
    }
    [pscustomobject]@{ Content = (@{ errors = @(); response = @($rows | Where-Object { $_ })
        paging = @{ total = 1 } } | ConvertTo-Json -Depth 20); Headers = $responseHeaders }
}

$simulated = { param($Options) Invoke-SimulatedCatalogRequest @Options }

try {
    $parameters = @{ Season = 2026; League = 39; Mode = 'MatchLineups'; Plan = 'Pro'; LineupThrough = '2026-12-02'
        CacheRoot = (Join-Path $testRoot 'grouped') }
    $preview = & $collector -WebRequest $simulated @parameters -Preview
    Assert ($preview.attempts -eq 0 -and $fake.requests.Count -eq 0 -and $preview.lineups.unresolvedLeagues -contains '39' -and
        !(Test-Path -LiteralPath $parameters.CacheRoot)) 'Cold preview is not passive.'
    $first = & $collector -WebRequest $simulated @parameters -MaxRequests 3
    Assert ($first.attempts -eq 3 -and !$first.complete -and $first.stopReason -eq 'run-budget' -and
        ($fake.requests[2] -split '-').Count -eq 20) 'Discovery, 20-match batch or request budget is wrong.'
    Assert (@($progressMessages | Where-Object { $_ -match '^1 .*\| 1 .*\| 0 ' }).Count -gt 0 -and
        @($progressMessages | Where-Object { $_ -match '^3 .*\| 3 .*\| 0 ' }).Count -gt 0) 'Progress was not reported during collection.'
    $resumePreview = & $collector -WebRequest $simulated @parameters -Preview
    Assert ($resumePreview.attempts -eq 0 -and $resumePreview.lineups.cachedFixtures -eq 20 -and
        $resumePreview.lineups.estimatedRequests -eq 1) 'Resume preview did not use fixture cache.'
    $resume = & $collector -WebRequest $simulated @parameters
    Assert ($resume.complete -and $resume.attempts -eq 1 -and $fake.requests[-1] -eq '/fixtures?ids=1001') 'Resume fetched completed fixtures again.'
    $done = & $collector -WebRequest $simulated @parameters
    Assert ($done.complete -and $done.attempts -eq 0) 'Completed fixtures were not reused.'
    $snapshot = Get-Content -LiteralPath (Join-Path $parameters.CacheRoot 'v1-fixture-lineups-fixture=1001.json') -Raw
    $match = $snapshot | ConvertFrom-Json
    Assert ($match.teams[0].formation -eq '4-4-2' -and $match.teams[0].startXI[1].grid -eq '2:1' -and
        $match.teams[0].startXI[1].id -eq 5102 -and $snapshot -notmatch 'excluded from stored snapshot') 'Formation data or cache projection is wrong.'

    $fake.count = 2
    $parameters.CacheRoot = Join-Path $testRoot 'partial'
    $fake.mode = 'partial'
    $partial = & $collector -WebRequest $simulated @parameters
    Assert (!$partial.complete -and $partial.entries.status -contains 'lineups-unavailable' -and
        $partial.entries.status -contains 'lineups-incomplete' -and
        @($partial.entries.details | Where-Object { $_ -like '*formation:*' }).Count -gt 0 -and
        @($partial.entries.details | Where-Object { $_ -like '*grid:*' }).Count -gt 0) 'Missing lineup, formation or grid was not reported.'
    $unchanged = & $collector -WebRequest $simulated @parameters
    Assert ($unchanged.attempts -eq 0) 'An observed gap was downloaded again without an explicit retry.'
    $fake.mode = 'normal'
    $retry = & $collector -WebRequest $simulated @parameters -RetryIncompleteLineups -SingleFixtureLineups -LineupTeam 51
    Assert ($retry.complete -and $retry.attempts -eq 2 -and $fake.requests[-1] -eq '/fixtures/lineups?fixture=1001') 'Single fixture retry did not resolve the gaps.'
    $excluded = & $collector -WebRequest $simulated @parameters -Preview -LineupTeam 99
    Assert ($excluded.lineups.selectedFixtures -eq 0) 'Historical team filter selected unrelated matches.'

    $parameters.CacheRoot = Join-Path $testRoot 'omitted'
    $fake.mode = 'missing-match'
    $missing = & $collector -WebRequest $simulated @parameters
    Assert ($missing.entries.status -contains 'fixture-missing-or-mismatched' -and
        !(Test-Path (Join-Path $parameters.CacheRoot 'v1-fixture-lineups-fixture=1001.json'))) 'An omitted match was cached as an empty lineup.'
    $parameters.CacheRoot = Join-Path $testRoot 'quota'
    $fake.mode = 'quota'
    $quota = & $collector -WebRequest $simulated @parameters
    Assert ($quota.attempts -eq 1 -and $quota.stopReason -eq 'daily-quota-reserve') 'Lineup collection ignored quota headers.'
    $parameters.CacheRoot = Join-Path $testRoot 'secret'
    $fake.mode = 'echo'
    $echo = & $collector -WebRequest $simulated @parameters
    Assert ($echo.entries.status -contains 'unsafe-response') 'Reflected credential was not rejected.'
    foreach ($file in Get-ChildItem -LiteralPath $parameters.CacheRoot -Filter '*.json') {
        Assert (!((Get-Content -LiteralPath $file.FullName -Raw).Contains($env:API_FOOTBALL_KEY))) 'Secret persisted.'
    }
    $parameters.CacheRoot = Join-Path $testRoot 'cup'
    $parameters.League = 66
    $fake.league = 66
    $fake.mode = 'normal'
    $cup = & $collector -WebRequest $simulated @parameters -LineupTeam 51
    $cupResume = & $collector -WebRequest $simulated @parameters -LineupTeam 51,52
    Assert ($cup.complete -and $cup.attempts -eq 3 -and $cup.lineups.leagueCoverage['66'] -and
        $cupResume.complete -and $cupResume.attempts -eq 0) 'Une coupe ciblée ou son cache ne fonctionne pas.'
    $invalidScope = $false
    try { $null = & $collector -WebRequest $simulated -Season 2026 -League 66 -Mode Squads -CacheRoot $parameters.CacheRoot -Preview }
    catch { $invalidScope = $_.Exception.Message -like '*MatchLineups*' }
    Assert $invalidScope 'La sélection des coupes affecte le périmètre des effectifs.'
    'OK : fixture discovery, grouped and single lineups, missing data, cache, resume, quotas and secrets.'
} finally {
    $env:API_FOOTBALL_KEY = $previousKey
    if ((Test-Path -LiteralPath $testRoot) -and (Resolve-Path -LiteralPath $testRoot).ProviderPath -ceq $testRoot) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force
    }
}
