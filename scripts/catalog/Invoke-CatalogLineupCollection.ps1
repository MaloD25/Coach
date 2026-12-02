# Utilise le transport, le verrou et le budget du collecteur principal.

function Test-FixturePayload($Payload, $Endpoint, $Parameters) {
    if ($Payload.response -isnot [array] -or [int]$Payload.paging.total -gt 1 -or
        ($null -ne $Payload.results -and [int]$Payload.results -ne $Payload.response.Count)) { return $false }
    if ($Endpoint -eq 'fixtures/lineups') { return $true }
    $returned = [Collections.Generic.HashSet[string]]::new()
    foreach ($row in $Payload.response) {
        $fixtureId = [string]$row.fixture.id
        $homeId = [string]$row.teams.home.id
        $awayId = [string]$row.teams.away.id
        if ($fixtureId -notmatch '^[1-9][0-9]*$' -or !$returned.Add($fixtureId) -or
            $homeId -notmatch '^[1-9][0-9]*$' -or $awayId -notmatch '^[1-9][0-9]*$' -or $homeId -eq $awayId -or
            $row.fixture.status.short -notin 'FT', 'AET', 'PEN') { return $false }
        if ($Parameters.ContainsKey('ids')) {
            if ($fixtureId -notin ($Parameters.ids -split '-')) { return $false }
        } elseif ($row.league.id -ne $Parameters.league -or $row.league.season -ne $Parameters.season) { return $false }
    }
    return $true
}

function Show-LineupProgress {
    if (!$Preview) {
        Write-Progress -Activity 'Collecte des compositions' -Status (
            '{0} requêtes traitées | {1} réussies | {2} échouées' -f
                $state.attempts, $state.successes, ($state.attempts - $state.successes))
    }
}

function ConvertTo-LineupSnapshot($Fixture, $Lineups, $Request) {
    $teamIds = @([string]$Fixture.teams.home.id, [string]$Fixture.teams.away.id)
    $seenTeams = [Collections.Generic.HashSet[string]]::new()
    $issues = [Collections.Generic.List[string]]::new()
    $teams = @(foreach ($lineup in $Lineups) {
        $teamId = [string]$lineup.team.id
        if ($teamId -notin $teamIds -or !$seenTeams.Add($teamId)) {
            $issues.Add('invalid-or-repeated-team')
            continue
        }
        if ([string]$lineup.formation -notmatch '^[1-9](?:-[1-9])+$') { $issues.Add("missing-or-invalid-formation:$teamId") }
        $players = [Collections.Generic.HashSet[string]]::new()
        $grids = [Collections.Generic.HashSet[string]]::new()
        $starters = @(foreach ($starter in $lineup.startXI) {
            $player = $starter.player
            $playerId = [string]$player.id
            if ($playerId -notmatch '^[1-9][0-9]*$' -or !$players.Add($playerId)) {
                $issues.Add("invalid-or-repeated-player:$teamId")
                continue
            }
            if ($player.pos -notin 'G', 'D', 'M', 'F') { $issues.Add("missing-or-invalid-position:$playerId") }
            if ([string]$player.grid -notmatch '^[1-9][0-9]*:[1-9][0-9]*$' -or !$grids.Add([string]$player.grid)) {
                $issues.Add("missing-invalid-or-repeated-grid:$playerId")
            }
            [ordered]@{ id = $player.id; name = $player.name; number = $player.number; pos = $player.pos; grid = $player.grid }
        })
        if ($starters.Count -ne 11) { $issues.Add("unexpected-starter-count:$teamId") }
        [ordered]@{ apiTeamId = $lineup.team.id; formation = $lineup.formation; startXI = $starters }
    })
    if ($teams.Count -ne 2) { $issues.Add('missing-team-lineups') }
    [ordered]@{
        apiFixtureId = $Fixture.fixture.id
        apiLeagueId = $Fixture.league.id
        season = $Fixture.league.season
        date = $Fixture.fixture.date
        homeTeamId = $Fixture.teams.home.id
        awayTeamId = $Fixture.teams.away.id
        request = $Request
        acquiredAt = [DateTimeOffset]::UtcNow.ToString('o')
        complete = $issues.Count -eq 0
        issues = $issues.ToArray()
        teams = $teams
    }
}

function Add-LineupResult($LeagueId, $Snapshot, $Cached) {
    $status = if ($Snapshot.teams.Count -eq 0) { 'lineups-unavailable' }
        elseif (!$Snapshot.complete) { 'lineups-incomplete' }
        elseif ($Cached) { 'cached' } else { 'downloaded' }
    Add-Entry $LeagueId "fixture-$($Snapshot.apiFixtureId)" $status $Snapshot.acquiredAt $Snapshot.issues
}

function Invoke-LineupCollection {
    $batchSize = if ($SingleFixtureLineups) { 1 } else { 20 }
    $summary = [ordered]@{ through = $LineupThrough; batchSize = $batchSize; selectedFixtures = 0
        cachedFixtures = 0; plannedLineupRequests = 0; estimatedRequests = 0; unresolvedLeagues = @()
        leagueCoverage = @{} }
    foreach ($leagueId in $ids) {
        $info = Get-Response $leagueId 'leagues' @{ id = $leagueId }
        Show-LineupProgress
        $reference = if ($info) { $info.response[0].seasons | Where-Object year -eq $Season | Select-Object -First 1 }
        $coverage = $reference.coverage.fixtures.lineups
        $summary.leagueCoverage[$leagueId] = $coverage
        if ($coverage -eq $false) {
            Add-Entry $leagueId 'lineup-coverage' 'coverage-unavailable'
            continue
        }
        $from = if ($leagueId -in $mainLeagues) { "$Season-07-01" }
            elseif ([string]$reference.start -match '^\d{4}-\d{2}-\d{2}$') { [string]$reference.start }
            else { "$Season-01-01" }
        if ($LineupThrough -clt $from) {
            Add-Entry $leagueId 'lineup-season' 'season-not-started'
            continue
        }
        $fixtures = Get-Response $leagueId 'fixtures' @{
            from = $from; league = $leagueId; season = $Season; status = 'FT-AET-PEN'; to = $LineupThrough
        }
        Show-LineupProgress
        if (!$fixtures) {
            $summary.unresolvedLeagues += $leagueId
            continue
        }
        $selected = @($fixtures.response | Where-Object {
            !$LineupTeam -or $_.teams.home.id -in $LineupTeam -or $_.teams.away.id -in $LineupTeam
        } | Sort-Object @{Expression={$_.fixture.timestamp};Descending=$true}, @{Expression={$_.fixture.id};Descending=$true})
        if ($LineupFixtureLimit) { $selected = @($selected | Select-Object -First $LineupFixtureLimit) }
        $summary.selectedFixtures += $selected.Count
        $pending = @(foreach ($fixture in $selected) {
            $fixtureId = $fixture.fixture.id
            $snapshot = Read-Json (Join-Path $root "v1-fixture-lineups-fixture=$fixtureId.json")
            if ($snapshot.apiFixtureId -eq $fixtureId -and $snapshot.apiLeagueId -eq $leagueId -and
                $snapshot.season -eq $Season -and $snapshot.homeTeamId -eq $fixture.teams.home.id -and
                $snapshot.awayTeamId -eq $fixture.teams.away.id -and $snapshot.teams -is [array] -and
                (!$RetryIncompleteLineups -or $snapshot.complete)) {
                $summary.cachedFixtures++
                Add-LineupResult $leagueId $snapshot $true
            } else { $fixture }
        })
        for ($offset = 0; $offset -lt $pending.Count; $offset += $batchSize) {
            $batch = @($pending[$offset..([Math]::Min($offset + $batchSize, $pending.Count) - 1)])
            $batchIds = $batch | ForEach-Object { $_.fixture.id }
            $summary.plannedLineupRequests++
            if ($SingleFixtureLineups) {
                $request = "fixtures/lineups?fixture=$batchIds"
                $response = Get-Response $leagueId 'fixtures/lineups' @{ fixture = [string]$batchIds } -NoCache
            } else {
                $group = $batchIds -join '-'
                $request = "fixtures?ids=$group"
                $response = Get-Response $leagueId 'fixtures' @{ ids = $group } -NoCache
            }
            Show-LineupProgress
            if (!$response) { continue }
            foreach ($fixture in $batch) {
                $fixtureId = $fixture.fixture.id
                if ($SingleFixtureLineups) { $lineups = $response.response }
                else {
                    $match = $response.response | Where-Object { $_.fixture.id -eq $fixtureId } | Select-Object -First 1
                    if (!$match -or $match.league.id -ne $leagueId -or $match.league.season -ne $Season -or
                        $match.teams.home.id -ne $fixture.teams.home.id -or $match.teams.away.id -ne $fixture.teams.away.id) {
                        Add-Entry $leagueId "fixture-$fixtureId" 'fixture-missing-or-mismatched'
                        continue
                    }
                    $lineups = $match.lineups
                }
                $snapshot = ConvertTo-LineupSnapshot $fixture $lineups $request
                if ($snapshot.issues -contains 'invalid-or-repeated-team') {
                    Add-Entry $leagueId "fixture-$fixtureId" 'lineup-team-mismatch'
                    continue
                }
                Write-CacheJson (Join-Path $root "v1-fixture-lineups-fixture=$fixtureId.json") $snapshot
                Add-LineupResult $leagueId $snapshot $false
            }
        }
    }
    $summary.estimatedRequests = if ($Preview) { @($entries | Where-Object status -eq 'missing').Count }
        else { $state.attempts + @($entries | Where-Object status -eq 'deferred').Count }
    [pscustomobject]$summary
}
