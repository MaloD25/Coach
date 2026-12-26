$ErrorActionPreference = 'Stop'
$enrich = Join-Path $PSScriptRoot 'Invoke-CatalogEnrichment.ps1'
$temp = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$testRoot = Join-Path $temp "coach-enrich-test-$([guid]::NewGuid().ToString('N'))"
$cache = Join-Path $testRoot 'cache'
$decisions = Join-Path $testRoot 'reconciliation.json'
$previousKey = $env:API_FOOTBALL_KEY
$env:API_FOOTBALL_KEY = 'test-secret-catalog-enrichment'
$calls = [Collections.Generic.List[string]]::new()
$fake = @{ echo = $false }

function Assert($Condition, $Message) { if (!$Condition) { throw $Message } }
$PSDefaultParameterValues = @{ 'Invoke-CatalogCollection.ps1:WaitForRateLimit' = { {} } }
function Invoke-SimulatedCatalogRequest {
    param($Uri, $Headers, [switch]$UseBasicParsing, $TimeoutSec, $MaximumRedirection)
    if ($Headers['x-apisports-key'] -cne $env:API_FOOTBALL_KEY) { throw 'Incorrect credentials in test.' }
    $query = ([uri]$Uri).PathAndQuery
    $calls.Add($query)
    $payload = @{ errors = @(); response = @(); paging = @{ current = 1; total = 1 } }
    if ($query -eq '/players?id=3&season=2026') {
        $payload.response = @(@{ player = @{ id = 3 }; statistics = @(
            (New-Block 2026 99 900 10 0)
        ) })
    }
    if ($fake.echo) { $payload.echo = $env:API_FOOTBALL_KEY }
    [pscustomobject]@{ Content = ($payload | ConvertTo-Json -Depth 20); Headers = @{} }
}

function New-Block($Year, $Competition, $Club, $Minutes, $Goals) {
    @{ league = @{ id = $Competition; season = $Year }; team = @{ id = $Club }
        games = @{ minutes = $Minutes }; goals = @{ total = $Goals; assists = $null } }
}

function Write-Fixture($Path, $Value) {
    $Value | ConvertTo-Json -Depth 20 | Set-Content -LiteralPath $Path -Encoding UTF8
}

$simulated = { param($Options) Invoke-SimulatedCatalogRequest @Options }

try {
    New-Item -ItemType Directory -Path $cache | Out-Null
    $players = @(foreach ($id in 1..3) {
        @{ apiPlayerId = [string]$id; status = if ($id -eq 1) { 'recognized' } else { 'new' }
            coachKey = if ($id -eq 1) { 'wikidata:QHistorical' } else { $null }
            assignments = @(@{ apiClubId = 50; name = "Player $id"; position = 'Attacker'; age = 19 })
            squadDecision = if ($id -eq 1) { @{ action = 'include'; season = 2026 } } else { $null } }
    })
    Write-Fixture $decisions @{ season = 2026; players = $players
        leagues = @(@{ apiLeagueId = 39; name = 'Test League' })
        clubs = @(@{ apiClubId = 50; apiLeagueIds = @(39); name = 'Current Club' }) }
    Write-Fixture (Join-Path $cache 'v1-players-league=39-page=1-season=2025.json') @{
        request = 'players?league=39&page=1&season=2025'; payload = @{ errors = @(); response = @(
            @{ player = @{ id = 1; firstname = 'Full'; lastname = 'Name'; nationality = 'Testland'
                birth = @{ date = '2000-02-01' }; height = '170'; weight = '65'; age = 26 }
                statistics = @((New-Block 2025 39 40 400 12)) },
            @{ player = @{ id = 999 }; statistics = @((New-Block 2025 39 40 4 1)) }
        ) }
    }
    Write-Fixture (Join-Path $cache 'v1-players-league=39-page=1-season=2026.json') @{
        request = 'players?league=39&page=1&season=2026'; payload = @{ errors = @(); response = @(
            @{ player = @{ id = 1; nationality = $null; injured = $false }; statistics = @(
                (New-Block 2026 39 50 0 0), (New-Block 2026 99 50 $null $null)
            ) },
            @{ player = @{ id = 2 }; statistics = @((New-Block 2026 39 50 25 0)) }
        ) }
    }
    $arguments = @{ CacheRoot = $cache; ReconciliationPath = $decisions }
    $before = @(Get-ChildItem -LiteralPath $cache -File | Sort-Object Name | Get-FileHash).Hash -join ','
    $first = & $enrich -WebRequest $simulated @arguments
    $export = Join-Path $testRoot 'catalog.json'
    $null = & $enrich -WebRequest $simulated @arguments -OutputPath $export
    Assert (($first | ConvertTo-Json -Depth 40) -ceq (Get-Content -LiteralPath $export -Raw -Encoding UTF8)) 'Export differs from preview.'
    Assert ($calls.Count -eq 0 -and (@(Get-ChildItem -LiteralPath $cache -File | Sort-Object Name | Get-FileHash).Hash -join ',') -ceq $before) 'Preview modified the cache or used the network.'
    Assert ($first.summary.players -eq 3 -and $first.summary.bothSeasons -eq 1 -and $first.summary.only2026 -eq 1 -and
        $first.summary.noStatistics -eq 1 -and $first.summary.estimatedRequests -eq 4) 'Coverage or request budget is wrong.'
    $one = $first.players[0]
    $zero = $one.statistics | Where-Object { $_.season -eq 2026 -and $_.apiCompetitionId -eq 39 }
    $unknown = $one.statistics | Where-Object apiCompetitionId -eq 99
    Assert ($one.coachKey -ceq 'wikidata:QHistorical' -and $one.identityProvenance.squadDecision.action -eq 'include' -and
        $one.currentClub.apiClubId -eq 50 -and $one.statistics.Count -eq 3 -and $one.statistics[0].apiClubId -eq 40) 'A transfer, competition or manual correction was lost.'
    Assert ($zero.data.games.minutes -eq 0 -and $null -eq $unknown.data.games.minutes -and
        $one.profile.injured -eq $false -and $one.profile.nationality -eq 'Testland') 'Zero, false or null was lost.'
    Assert ($first.plan[0].request -eq 'players/profiles?player=3') 'A player lacking nationality and statistics was not prioritized.'

    $firstBatch = & $enrich -WebRequest $simulated @arguments -Collect -MaxRequests 2
    Assert ($firstBatch.attempts -eq 2 -and $firstBatch.entries.status -contains 'no-data' -and
        $firstBatch.entries.status -contains 'downloaded') 'Targeted cache cannot store empty or successful responses.'
    $updated = & $enrich -WebRequest $simulated @arguments
    Assert ($updated.summary.noStatistics -eq 0 -and $updated.summary.estimatedRequests -eq 2 -and
        $updated.players[2].statistics[0].apiCompetitionId -eq 99 -and
        $updated.players[2].currentLeague.apiLeagueId -eq 39) 'An outside competition changed the reference league or a pending season disappeared.'
    $fake.echo = $true
    $unsafe = & $enrich -WebRequest $simulated @arguments -Collect -MaxRequests 1
    Assert ($unsafe.entries.status -contains 'unsafe-response') 'A reflected credential was not rejected.'
    foreach ($file in Get-ChildItem -LiteralPath $cache -File -Filter '*.json') {
        Assert (!((Get-Content -LiteralPath $file.FullName -Raw).Contains($env:API_FOOTBALL_KEY))) 'Secret persisted.'
    }
    $fake.echo = $false
    $last = & $enrich -WebRequest $simulated @arguments -Collect
    $allCached = & $enrich -WebRequest $simulated @arguments -Collect
    Assert ($last.attempts -eq 2 -and $allCached.attempts -eq 0 -and $allCached.complete) 'Completed responses were requested again.'
    'OK : catalogue factuel, provenance, saisons, transferts, reprise, secrets et reproductibilité.'
} finally {
    $env:API_FOOTBALL_KEY = $previousKey
    if ((Test-Path -LiteralPath $testRoot) -and (Resolve-Path -LiteralPath $testRoot).ProviderPath -ceq $testRoot) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force
    }
}
