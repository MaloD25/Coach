param(
    [Parameter(Mandatory)][string]$CatalogPath,
    [string]$CacheRoot = (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache'),
    [string]$PublishedPath,
    [string]$ReportPath,
    [ValidateRange(1, 1000)][int]$MinStarts = 3,
    [ValidateRange(1, 1000)][int]$MediumStarts = 5,
    [ValidateRange(1, 1000)][int]$HighStarts = 8,
    [ValidateRange(0.5, 1)][double]$MinShare = 0.50,
    [ValidateRange(0.5, 1)][double]$MediumShare = 0.60,
    [ValidateRange(0.5, 1)][double]$HighShare = 0.70
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
if (!$PSBoundParameters.ContainsKey('PublishedPath')) {
    $PublishedPath = Join-Path $repositoryRoot 'backend/src/main/resources/catalog/players-pilot.tsv'
}

if ($MinStarts -gt $MediumStarts -or $MediumStarts -gt $HighStarts -or
    $MinShare -gt $MediumShare -or $MediumShare -gt $HighShare) { throw 'Les seuils doivent être croissants.' }

# Une ligne correspond à une rangée API-Football, de la cage vers l'attaque.
$formations = [ordered]@{
    '4-3-3'   = 'G|DG DC DC DD|MC MC MC|AG BU AD'
    '4-2-3-1' = 'G|DG DC DC DD|MDC MDC|AG MOC AD|BU'
    '4-4-2'   = 'G|DG DC DC DD|MG MC MC MD|BU BU'
    '4-1-4-1' = 'G|DG DC DC DD|MDC|MG MC MC MD|BU'
    '4-3-1-2' = 'G|DG DC DC DD|MC MC MC|MOC|BU BU'
    '3-5-2'   = 'G|DC DC DC|DG MC MC MC DD|BU BU'
    '3-4-3'   = 'G|DC DC DC|DG MC MC DD|AG BU AD'
    '3-4-2-1' = 'G|DC DC DC|DG MC MC DD|MOC MOC|BU'
    '5-3-2'   = 'G|DG DC DC DC DD|MC MC MC|BU BU'
    '5-4-1'   = 'G|DG DC DC DC DD|MG MC MC MD|BU'
    '3-1-4-2' = 'G|DC DC DC|MDC|DG MC MC DD|BU BU'
    '4-3-2-1' = 'G|DG DC DC DD|MC MC MC|MOC MOC|BU'
    '3-4-1-2' = 'G|DC DC DC|DG MC MC DD|MOC|BU BU'
    '4-5-1'   = 'G|DG DC DC DD|MG MC MC MC MD|BU'
    '4-4-1-1' = 'G|DG DC DC DD|MG MC MC MD|MOC|BU'
    '3-5-1-1' = 'G|DC DC DC|DG MC MC MC DD|MOC|BU'
    '4-1-3-2' = 'G|DG DC DC DD|MDC|MC MC MC|BU BU'
    '4-2-2-2' = 'G|DG DC DC DD|MDC MDC|MOC MOC|BU BU'
}
$families = @{ G = 'G'; DG = 'D'; DC = 'D'; DD = 'D'; MG = 'M'; MDC = 'M'; MC = 'M'
    MOC = 'M'; MD = 'M'; AG = 'F'; BU = 'F'; AD = 'F' }
$catalogFamilies = @{ Goalkeeper = 'G'; Defender = 'D'; Midfielder = 'M'; Attacker = 'F' }
$domesticCups = @{ 61 = @(66); 39 = @(45,48); 140 = @(143); 78 = @(81); 135 = @(137) }
$europeanCups = 2,3,848
$cupIds = 2,3,45,48,66,81,137,143,848
# Divisions seniors identifiées dans CAT-04. Les coupes, sélections et ligues de jeunes sont exclues.
$otherDivisions = 40,41,42,62,71,72,79,80,88,89,95,98,128,136,141,145,169,179,203,242,475,606
$distribution = [ordered]@{}
foreach ($position in 'G','DG','DC','DD','MG','MDC','MC','MOC','MD','AG','BU','AD') { $distribution[$position] = 0 }

function Read-JsonFile($Path) { Get-Content -LiteralPath $Path -Raw -Encoding UTF8 | ConvertFrom-Json }

function Add-Item($Index, $Key, $Value) {
    if (!$Index.ContainsKey($Key)) { $Index[$Key] = [Collections.Generic.List[object]]::new() }
    $Index[$Key].Add($Value)
}

function Test-NearPosition($First, $Second) {
    $First -eq $Second -or ($First -in 'AG','MG' -and $Second -in 'AG','MG') -or
        ($First -in 'AD','MD' -and $Second -in 'AD','MD')
}

function Test-ProviderPosition($Expected, $Provider, $Wingback) {
    if ($Provider -eq $families[$Expected]) { return $true }
    if ($Wingback -and $Expected -in 'DG','DD') { return $Provider -eq 'M' }
    # Les bandes offensives peuvent être décrites comme milieux ou attaquants.
    return ($Expected -in 'AG','AD' -and $Provider -eq 'M') -or ($Expected -eq 'MOC' -and $Provider -eq 'F')
}

function Get-PositionCounts($Observations) {
    @(foreach ($group in ($Observations | Group-Object position | Sort-Object Count -Descending)) {
        [pscustomobject][ordered]@{ position = $group.Name; starts = $group.Count }
    }) | Sort-Object @{Expression={$_.starts};Descending=$true}, position
}

$catalog = Read-JsonFile $CatalogPath
if ($catalog.season -ne 2026 -or !$catalog.players.Count) { throw 'Catalogue intermédiaire CAT-04 de la saison 2026 requis.' }
$players = @{}
$historical = @{}
foreach ($row in (Import-Csv -LiteralPath $PublishedPath -Delimiter "`t" -Encoding UTF8)) {
    $key = "$($row.source):$($row.source_player_id)"
    if ($historical.ContainsKey($key)) { throw "Clé publiée en double : $key." }
    $historical[$key] = switch ($row.position) { DGL { 'DG' } DDL { 'DD' } default { $row.position } }
}
foreach ($player in $catalog.players) {
    $id = [string]$player.apiPlayerId
    if ($id -notmatch '^[1-9][0-9]*$' -or $players.ContainsKey($id)) { throw 'Identifiant joueur CAT-04 invalide ou répété.' }
    if ($player.coachKey -and !$historical.ContainsKey($player.coachKey)) { throw "Clé publiée inconnue : $($player.coachKey)." }
    $players[$id] = $player
}

$knownFormations = @{}
$unknownFormations = @{}
$evidence = @{}
$rejected = [Collections.Generic.List[object]]::new()
$fixtureCounts = @{ 2025 = 0; 2026 = 0 }

function Add-Rejection($Fixture, $Team, $Player, $Reason) {
    $rejected.Add([pscustomobject][ordered]@{ fixtureId = $Fixture.apiFixtureId; season = $Fixture.season
        teamId = $Team.apiTeamId; playerId = $Player.id; grid = $Player.grid; reason = $Reason })
}

foreach ($file in (Get-ChildItem -LiteralPath $CacheRoot -File -Filter 'v1-fixture-lineups-fixture=*.json' | Sort-Object Name)) {
    $fixture = Read-JsonFile $file.FullName
    if ($fixture.season -notin 2025,2026) { continue }
    $fixtureCounts[[int]$fixture.season]++
    $duplicateIds = @($fixture.teams.startXI | Where-Object id | Group-Object id | Where-Object Count -gt 1 | ForEach-Object Name)
    $duplicateTeams = @($fixture.teams | Group-Object apiTeamId | Where-Object Count -gt 1 | ForEach-Object Name)
    foreach ($team in $fixture.teams) {
        $formation = [string]$team.formation
        if (!$formations.Contains($formation)) {
            $label = if ($formation) { $formation } else { '(absente)' }
            $unknownFormations[$label]++
            foreach ($starter in $team.startXI) { Add-Rejection $fixture $team $starter 'formation-unavailable' }
            continue
        }
        $knownFormations[$formation]++
        $lines = $formations[$formation] -split '\|'
        if ($team.apiTeamId -notin $fixture.homeTeamId,$fixture.awayTeamId -or $team.apiTeamId -in $duplicateTeams -or
            $fixture.issues -contains "invalid-or-repeated-player:$($team.apiTeamId)") {
            foreach ($starter in $team.startXI) { Add-Rejection $fixture $team $starter 'invalid-team-or-starter-identities' }
            continue
        }
        $duplicateGrids = @($team.startXI | Where-Object grid | Group-Object grid | Where-Object Count -gt 1 | ForEach-Object Name)
        foreach ($starter in $team.startXI) {
            $id = [string]$starter.id
            if ($id -notmatch '^[1-9][0-9]*$' -or $id -in $duplicateIds) {
                Add-Rejection $fixture $team $starter 'invalid-or-repeated-player'
                continue
            }
            if ($starter.grid -notmatch '^([1-9][0-9]?):([1-9][0-9]?)$' -or $starter.grid -in $duplicateGrids) {
                Add-Rejection $fixture $team $starter 'invalid-or-repeated-grid'
                continue
            }
            $line = [int]$Matches[1] - 1
            $column = [int]$Matches[2] - 1
            if ($line -ge $lines.Count -or $column -ge ($lines[$line] -split ' ').Count) {
                Add-Rejection $fixture $team $starter 'grid-outside-formation'
                continue
            }
            $position = ($lines[$line] -split ' ')[$column]
            $wingback = ($line -eq 2 -and $formation.StartsWith('3-')) -or
                ($formation -eq '3-1-4-2' -and $line -eq 3)
            if (!(Test-ProviderPosition $position $starter.pos $wingback)) {
                Add-Rejection $fixture $team $starter 'provider-position-conflict'
                continue
            }
            if (!$players.ContainsKey($id)) { continue }
            Add-Item $evidence $id ([pscustomobject][ordered]@{
                fixtureId = $fixture.apiFixtureId; season = $fixture.season; date = $fixture.date; apiLeagueId = $fixture.apiLeagueId
                apiTeamId = $team.apiTeamId; side = $(if ($team.apiTeamId -eq $fixture.homeTeamId) { 'home' } else { 'away' })
                formation = $formation; grid = $starter.grid; providerPosition = $starter.pos; position = $position
                cacheFile = $file.Name; request = $fixture.request
            })
        }
    }
}

$historicalTargets = @{}
$cupTargets = @{}
$results = @(foreach ($id in ($players.Keys | Sort-Object {[decimal]$_})) {
    $player = $players[$id]
    $starts = @($evidence[$id] | Where-Object { $_ })
    $current = @($starts | Where-Object season -eq 2026)
    $prior = @($starts | Where-Object season -eq 2025)
    $votes = @{}
    $usePrior = $current.Count -lt $MinStarts -and $prior.Count -gt 0
    $selected = @(if ($usePrior) { $starts } else { $current })
    foreach ($observation in $selected) {
        $votes[$observation.position] += $(if ($usePrior -and $observation.season -eq 2026) { 2 } else { 1 })
    }
    $ranked = @($votes.Keys | Sort-Object @{Expression={$votes[$_]};Descending=$true}, @{Expression={$_}})
    $totalVotes = ($votes.Values | Measure-Object -Sum).Sum
    $share = if ($totalVotes) { $votes[$ranked[0]] / $totalVotes } else { 0 }
    $tie = $ranked.Count -gt 1 -and $votes[$ranked[0]] -eq $votes[$ranked[1]]
    $reference = if ($player.coachKey) { $historical[$player.coachKey] }
    $generic = if ($player.genericPosition) { $catalogFamilies[$player.genericPosition] }
    $position = $null
    $confidence = 'none'
    $method = 'insufficient-observations'
    if ($tie) { $method = 'tie' }
    if ($selected.Count -ge $MinStarts -and !$tie -and $share -ge $MinShare) {
        $position = $ranked[0]
        $method = if ($usePrior) { 'current-and-prior' } else { 'current-season' }
        $confidence = if (!$usePrior -and $selected.Count -ge $HighStarts -and $share -ge $HighShare) { 'high' }
            elseif ($selected.Count -ge $MediumStarts -and $share -ge $MediumShare) { 'medium' } else { 'low' }
    } elseif ($reference -and $selected.Count -lt $MinStarts -and
        !@($selected | Where-Object { !(Test-NearPosition $_.position $reference) }).Count) {
        $position = $reference
        $confidence = 'low'
        $method = 'published-fallback'
    }
    if (!$position -or $method -eq 'published-fallback') {
        $statFamilies = @($player.statistics.data.games.position | Where-Object { $_ -in $catalogFamilies.Keys } | Sort-Object -Unique)
        $keeperSource = if ($reference -eq 'G') { 'published-position' }
            elseif ($generic -eq 'G' -and $player.referencePosition -eq 'Goalkeeper') { 'current-squad' }
            elseif ($statFamilies.Count -eq 1 -and $statFamilies[0] -eq 'Goalkeeper') { 'player-statistics' }
        $keeperConflict = ($reference -and $reference -ne 'G') -or ($generic -and $generic -ne 'G') -or
            @($statFamilies | Where-Object { $_ -ne 'Goalkeeper' }).Count -gt 0 -or
            @($starts | Where-Object position -ne 'G').Count -gt 0
        if ($keeperSource -and !$keeperConflict) {
            $position = 'G'
            $confidence = 'low'
            $method = 'goalkeeper-role'
        } elseif ($keeperSource -or ($generic -eq 'G' -and $ranked.Count -and $ranked[0] -ne 'G')) {
            $position = $null
            $confidence = 'none'
            $method = 'conflicting-evidence'
        } elseif (!$position -and $selected.Count -in 1,2 -and $ranked.Count -eq 1) {
            $candidate = $ranked[0]
            $matchesFamily = !$generic -or $generic -eq $families[$candidate] -or
                ($candidate -in 'AG','AD','MG','MD' -and $generic -in 'M','F')
            if ($matchesFamily -and (!$reference -or (Test-NearPosition $candidate $reference))) {
                $position = $candidate
                $confidence = 'low'
                $method = 'consistent-small-sample'
            } else { $method = 'conflicting-evidence' }
        }
    }
    $positionStatus = if (!$position) { 'uncertain' }
        elseif ($method -eq 'goalkeeper-role' -or $position -eq $reference) { 'confirmed' } else { 'proposed' }
    if ($position) { $distribution[$position]++ }
    $genericConflict = [bool]($position -and $generic -and $families[$position] -ne $generic)
    $historicalDifference = [bool]($reference -and $position -and $reference -ne $position)
    $needsHistory = $positionStatus -ne 'confirmed' -and $current.Count -lt $MinStarts -and $confidence -notin 'high','medium'
    $targets = @(if ($needsHistory) {
        $player.statistics | Where-Object { $_.season -eq 2025 -and $_.apiCompetitionId -in 39,61,78,135,140 -and
            ($_.data.games.lineups -gt 0 -or $_.data.games.minutes -gt 0) } |
            Select-Object apiCompetitionId,apiClubId -Unique | Sort-Object apiCompetitionId,apiClubId
    })
    foreach ($target in $targets) { Add-Item $historicalTargets "$($target.apiCompetitionId)/$($target.apiClubId)" $id }
    $external = @(if (!$position) {
        $player.statistics | Where-Object { $_.season -in 2025,2026 -and $_.apiCompetitionId -in $otherDivisions -and
            $_.apiClubId -ne $player.currentClub.apiClubId -and ($_.data.games.lineups -gt 0 -or $_.data.games.minutes -gt 0) } |
            Sort-Object season,apiCompetitionId,apiClubId | ForEach-Object {
                [pscustomobject][ordered]@{ season = $_.season; apiCompetitionId = $_.apiCompetitionId
                    competition = $_.data.league.name; apiClubId = $_.apiClubId; club = $_.data.team.name }
            }
    })
    if (!$position -or ($confidence -eq 'low' -and $positionStatus -ne 'confirmed')) {
        $cupKeys = [Collections.Generic.HashSet[string]]::new()
        $currentLeague = [int]$player.currentLeague.apiLeagueId
        if ($player.currentClub.apiClubId -and $domesticCups.ContainsKey($currentLeague)) {
            foreach ($cup in ($domesticCups[$currentLeague] + $europeanCups)) {
                $null = $cupKeys.Add("2026/$cup/$($player.currentClub.apiClubId)")
            }
        }
        $played = $player.statistics | Where-Object { $_.season -in 2025,2026 -and $_.apiClubId -gt 0 -and
            ($_.data.games.lineups -gt 0 -or $_.data.games.minutes -gt 0) }
        foreach ($block in $played) {
            $leagueId = [int]$block.apiCompetitionId
            $cups = if ($leagueId -in $cupIds) { $leagueId }
                elseif ($domesticCups.ContainsKey($leagueId)) { $domesticCups[$leagueId] + $europeanCups }
            foreach ($cup in $cups) { $null = $cupKeys.Add("$($block.season)/$cup/$($block.apiClubId)") }
        }
        foreach ($key in $cupKeys) { Add-Item $cupTargets $key @{ player = $id; unresolved = !$position } }
    }
    [pscustomobject][ordered]@{
        apiPlayerId = $id; name = $player.displayName; coachKey = $player.coachKey; club = $player.currentClub.name
        position = $position; positionStatus = $positionStatus; confidence = $confidence; method = $method
        goalkeeperSource = $(if ($method -eq 'goalkeeper-role') { $keeperSource } else { $null })
        dominantShare = [math]::Round($share,4)
        currentStarts = $current.Count; priorStarts = $prior.Count
        currentCounts = @(Get-PositionCounts $current); priorCounts = @(Get-PositionCounts $prior)
        genericPosition = $player.genericPosition; genericConflict = $genericConflict; historicalPosition = $reference
        historicalDifference = $historicalDifference
        significantDifference = $historicalDifference -and $confidence -in 'medium','high' -and !(Test-NearPosition $position $reference)
        needsHistory = $needsHistory; historicalTargets = $targets; formerClubTargets = $external; evidence = $starts
    }
})
$cupPlan = @(foreach ($key in ($cupTargets.Keys | Sort-Object)) {
    $year, $competition, $clubId = $key -split '/'
    $rows = $cupTargets[$key]
    [pscustomobject][ordered]@{ season = [int]$year; apiCompetitionId = [int]$competition; apiClubId = [int]$clubId
        unresolved = @($rows | Where-Object { $_.unresolved }).Count
        players = @($rows | ForEach-Object { $_.player } | Sort-Object {[decimal]$_}) }
})

$plan = @(foreach ($key in ($historicalTargets.Keys | Sort-Object)) {
    $leagueId, $teamId = $key -split '/'
    [pscustomobject][ordered]@{ apiLeagueId = [int]$leagueId; apiTeamId = [int]$teamId
        players = @($historicalTargets[$key] | Sort-Object {[decimal]$_} -Unique) }
})
$historicalBudget = @(foreach ($league in ($plan | Group-Object apiLeagueId | Sort-Object Name)) {
    $leagueId = [int]$league.Name
    $clubsInLeague = if ($leagueId -in 61,78) { 18 } else { 20 }
    $clubsTargeted = [Math]::Min($clubsInLeague, $league.Count)
    $footballMatches = $clubsTargeted * (2 * $clubsInLeague - $clubsTargeted - 1)
    [pscustomobject][ordered]@{ apiLeagueId = $leagueId; targetedClubs = $league.Count
        regularMatches = $footballMatches; batchRequests = [int][Math]::Ceiling($footballMatches / 20) }
})
$report = [pscustomobject][ordered]@{
    season = 2026
    thresholds = [ordered]@{ minStarts = $MinStarts; mediumStarts = $MediumStarts; highStarts = $HighStarts
        minShare = $MinShare; mediumShare = $MediumShare; highShare = $HighShare }
    summary = [ordered]@{
        players = $results.Count; proposed = @($results | Where-Object position).Count
        high = @($results | Where-Object confidence -eq 'high').Count
        medium = @($results | Where-Object confidence -eq 'medium').Count
        low = @($results | Where-Object confidence -eq 'low').Count
        noEvidence = @($results | Where-Object { !$_.currentStarts -and !$_.priorStarts }).Count
        publishedFallback = @($results | Where-Object method -eq 'published-fallback').Count
        confirmed = @($results | Where-Object positionStatus -eq 'confirmed').Count
        provisional = @($results | Where-Object positionStatus -eq 'proposed').Count
        uncertain = @($results | Where-Object positionStatus -eq 'uncertain').Count
        goalkeeperIdentifications = @($results | Where-Object method -eq 'goalkeeper-role').Count
        smallSamples = @($results | Where-Object method -eq 'consistent-small-sample').Count
        formerClubPlayers = @($results | Where-Object { $_.formerClubTargets.Count }).Count
        genericConflicts = @($results | Where-Object genericConflict).Count
        historicalDifferences = @($results | Where-Object historicalDifference).Count
        significantDifferences = @($results | Where-Object significantDifference).Count
        needsHistory = @($results | Where-Object needsHistory).Count
        targetedPlayers = @($plan.players | Sort-Object -Unique).Count
        targetedClubs = $plan.Count; rejected = $rejected.Count
    }
    fixtures = @(foreach ($year in 2025,2026) { [ordered]@{ season = $year; count = $fixtureCounts[$year] } })
    distribution = $distribution
    recognizedFormations = @($knownFormations.GetEnumerator() | Sort-Object Key | Select-Object Key,Value)
    unrecognizedFormations = @($unknownFormations.GetEnumerator() | Sort-Object Key | Select-Object Key,Value)
    rejections = $rejected.ToArray()
    historicalCollection = $plan
    historicalBudget = $historicalBudget
    complementaryCupTargets = $cupPlan
    players = $results
}
if ($ReportPath) {
    $output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($ReportPath)
    foreach ($directory in @($repositoryRoot, $CacheRoot)) {
        $prefix = [IO.Path]::GetFullPath($directory).TrimEnd('/', '\') + [IO.Path]::DirectorySeparatorChar
        if ($output.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) { throw 'Exporter hors du dépôt et du cache.' }
    }
    $json = $report | ConvertTo-Json -Depth 20 -Compress
    $stream = [IO.File]::Open($output, [IO.FileMode]::CreateNew)
    try {
        $writer = [IO.StreamWriter]::new($stream, [Text.UTF8Encoding]::new($false))
        try { $writer.Write($json) } finally { $writer.Dispose() }
    } finally { $stream.Dispose() }
}
$report
