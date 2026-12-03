param(
    [string]$CacheRoot = (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache'),
    [ValidateRange(1900, 9999)][int]$Season = 2026,
    [string]$ReportPath,
    [string]$PublishedRoot = (Join-Path $PSScriptRoot '../../backend/src/main/resources/catalog'),
    [string]$ReferenceRoot = $PSScriptRoot
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Read-CatalogSquadPayload.ps1')
$leagueIds = 39, 61, 78, 135, 140

function Read-JsonFile($Path) {
    Get-Content -LiteralPath $Path -Raw -Encoding UTF8 | ConvertFrom-Json
}

function Test-ApiId($Id) { [string]$Id -match '^[1-9][0-9]{0,18}$' }

function Assert-Payload($Payload, $Label) {
    $clean = ($Payload.errors -is [array] -and $Payload.errors.Count -eq 0) -or
        ($Payload.errors -is [pscustomobject] -and @($Payload.errors.PSObject.Properties).Count -eq 0)
    if (!$clean -or $Payload.response -isnot [array] -or !$Payload.response.Count) {
        throw "Réponse de cache invalide ou vide : $Label."
    }
}

function Read-Payload($File, $Request) {
    $record = Read-JsonFile (Join-Path $CacheRoot $File)
    if ($record.request -cne $Request) { throw "Requête inattendue dans $File." }
    Assert-Payload $record.payload $Request
    $record.payload
}

function Add-IndexValue($Index, $Key, $Value) {
    if (!$Index.ContainsKey($Key)) { $Index[$Key] = [Collections.Generic.List[object]]::new() }
    $Index[$Key].Add($Value)
}

function Get-NameKeys($Name) {
    if ([string]::IsNullOrWhiteSpace($Name)) { return }
    $plain = $Name.ToLowerInvariant().Normalize([Text.NormalizationForm]::FormD) -replace '\p{M}', ''
    $plain = ($plain -replace '[^\p{L}\p{Nd}]+', ' ').Trim()
    if (!$plain) { return }
    "name:$plain"
    $parts = $plain -split ' '
    if ($parts.Count -gt 1) { "initial:$($parts[0][0]):$($parts[-1])" }
}

function New-IdentityIndex($Published, $Reference, $Aliases, $IdColumn) {
    $records = @{}
    $byApi = @{}
    $byName = @{}
    $byKey = @{}
    foreach ($set in @(@{ rows = $Published; origin = 'published' }, @{ rows = $Reference; origin = 'reference' })) {
        foreach ($row in $set.rows) {
            $key = "$($row.source):$($row.$IdColumn)"
            if (!$row.source -or !$row.$IdColumn -or !$row.name) { throw 'Identité ou nom Coach manquant.' }
            if (!$records.ContainsKey($key)) { $records[$key] = @{} }
            if ($records[$key].ContainsKey($set.origin)) { throw "Identité Coach répétée : $key ($($set.origin))." }
            $records[$key][$set.origin] = $row
            foreach ($nameKey in (Get-NameKeys $row.name)) { Add-IndexValue $byName $nameKey $key }
            if ($row.source -eq 'api-football' -and !$byKey.ContainsKey($key)) {
                if (!(Test-ApiId $row.$IdColumn)) { throw "Identifiant API-Football invalide : $key." }
                Add-IndexValue $byApi $row.$IdColumn $key
                Add-IndexValue $byKey $key $row.$IdColumn
            }
        }
    }
    foreach ($alias in $Aliases) {
        $sourceId = if ($IdColumn -eq 'source_player_id') { $alias.source_player_id } else { $alias.source_id }
        $key = "$($alias.source):$sourceId"
        if (!(Test-ApiId $alias.api_football_id) -or !$alias.source -or !$sourceId) {
            throw 'Correspondance externe invalide.'
        }
        Add-IndexValue $byApi $alias.api_football_id $key
        Add-IndexValue $byKey $key $alias.api_football_id
    }
    @{ records = $records; byApi = $byApi; byName = $byName; byKey = $byKey }
}

function Find-Identity($Index, $ApiId, $Names, [switch]$Organization, [string[]]$RejectedKeys) {
    $idText = [string]$ApiId
    $targets = @($Index.byApi[$idText] | Sort-Object -Unique)
    $nameKeys = @(foreach ($name in $Names) { Get-NameKeys $name }) | Sort-Object -Unique
    $candidates = @(
        foreach ($nameKey in $nameKeys) {
            if (!$Organization -or $nameKey.StartsWith('name:')) { $Index.byName[$nameKey] }
        }
    ) | Where-Object { $_ -notin $RejectedKeys } | Sort-Object -Unique
    if ($targets.Count -gt 0) {
        $key = $targets[0]
        if ($targets.Count -gt 1 -or @($Index.byKey[$key] | Sort-Object -Unique).Count -gt 1) {
            return @{ status = 'ambiguous'; method = 'external-id-conflict'; candidates = $targets }
        }
        if (!$Index.records[$key].published) {
            return @{ status = 'ambiguous'; method = 'external-id-outside-published-catalog'; candidates = $targets }
        }
        $method = if ($key -ceq "api-football:${idText}") { 'exact-api-football-id' } else { 'validated-external-alias' }
        return @{ status = 'recognized'; method = $method; candidates = $targets; coachKey = $key }
    }
    if (@($candidates).Count) { return @{ status = 'ambiguous'; method = 'name-candidate'; candidates = @($candidates) } }
    @{ status = 'new'; method = 'no-local-candidate'; candidates = @() }
}

function Import-Tsv($Root, $File) {
    Import-Csv -LiteralPath (Join-Path $Root $File) -Delimiter "`t" -Encoding UTF8
}

$published = @(Import-Tsv $PublishedRoot 'players-pilot.tsv')
$reference = @(Import-Tsv $ReferenceRoot 'players-base.tsv')
$playerAliases = @(Import-Csv -LiteralPath (Join-Path $ReferenceRoot 'player-identities.csv') -Encoding UTF8)
$players = New-IdentityIndex $published $reference $playerAliases 'source_player_id'
$decisionPath = Join-Path $ReferenceRoot 'player-reconciliation-decisions.csv'
$rejections = @{}
$seasonDecisions = @{}
if (Test-Path -LiteralPath $decisionPath -PathType Leaf) {
    foreach ($decision in (Import-Csv -LiteralPath $decisionPath -Encoding UTF8)) {
        $apiId = $decision.api_football_id
        $key = $decision.coach_key
        if (!(Test-ApiId $apiId) -or !$decision.reason -or !$decision.provenance) { throw 'Décision joueur incomplète.' }
        if ($decision.action -eq 'reject') {
            if ($decision.season -or !$players.records[$key].published -or $key -in $players.byApi[$apiId]) {
                throw "Rejet incompatible avec les identités publiées pour $apiId."
            }
            Add-IndexValue $rejections $apiId $decision
            continue
        }
        if ($decision.action -notin 'assign', 'include' -or $decision.season -notmatch '^[1-9][0-9]{3}$' -or
            !(Test-ApiId $decision.club_id)) { throw "Décision saisonnière invalide pour $apiId." }
        if ($decision.season -ne [string]$Season) { continue }
        if ($seasonDecisions.ContainsKey($apiId)) { throw "Plusieurs décisions saisonnières pour $apiId." }
        $seasonDecisions[$apiId] = $decision
    }
}
$organizationAliases = @(Import-Csv -LiteralPath (Join-Path $ReferenceRoot 'organization-identities.csv') -Encoding UTF8)
$clubs = New-IdentityIndex @(Import-Tsv $PublishedRoot 'clubs-pilot.tsv') @() @($organizationAliases |
    Where-Object kind -eq 'club') 'source_club_id'
$leagues = New-IdentityIndex @(Import-Tsv $PublishedRoot 'leagues-pilot.tsv') @() @($organizationAliases |
    Where-Object kind -eq 'league') 'source_league_id'

$memberships = @{}
$teamIndex = @{}
$leagueResults = @(foreach ($leagueId in $leagueIds) {
    $info = Read-Payload "v1-leagues-id=$leagueId.json" "leagues?id=$leagueId"
    if ($info.response.Count -ne 1 -or $info.response[0].league.id -ne $leagueId -or
        @($info.response[0].seasons | Where-Object { $_.year -eq $Season -and $_.current -eq $true }).Count -ne 1) {
        throw "La saison courante $Season n'est pas établie pour la ligue $leagueId."
    }
    $league = $info.response[0].league
    $link = Find-Identity $leagues $leagueId @($league.name) -Organization
    $teams = Read-Payload "v1-teams-league=$leagueId-season=$Season.json" "teams?league=$leagueId&season=$Season"
    foreach ($teamRow in $teams.response) {
        $team = $teamRow.team
        if (!(Test-ApiId $team.id)) { throw "Identifiant de club invalide dans la ligue $leagueId." }
        $teamId = [int]$team.id
        if (!$teamIndex.ContainsKey($teamId)) {
            $teamIndex[$teamId] = @{ name = $team.name; leagueIds = [Collections.Generic.List[int]]::new() }
            $squad = Read-CatalogSquadPayload $CacheRoot $teamId $Season
            Assert-Payload $squad "effectif $teamId"
            $rows = $squad.response[0].players
            if ($squad.response.Count -ne 1 -or $squad.response[0].team.id -ne $teamId -or !$rows.Count) {
                throw "Effectif invalide pour le club $teamId."
            }
            $squadIds = [Collections.Generic.HashSet[string]]::new()
            foreach ($row in $rows) {
                if (!(Test-ApiId $row.id) -or !$row.name -or !$squadIds.Add([string]$row.id)) {
                    throw "Joueur sans identité ou répété dans le club $teamId."
                }
                Add-IndexValue $memberships ([string]$row.id) ([pscustomobject][ordered]@{
                    apiClubId = $teamId; club = $team.name; name = $row.name; position = $row.position
                    age = $row.age; number = $row.number; photo = $row.photo
                })
            }
        }
        $teamIndex[$teamId].leagueIds.Add($leagueId)
    }
    [pscustomobject][ordered]@{ apiLeagueId = $leagueId; name = $league.name; status = $link.status
        method = $link.method; coachKey = $link.coachKey; candidates = $link.candidates }
})

$leagueById = @{}
foreach ($league in $leagueResults) { $leagueById[$league.apiLeagueId] = $league }
$clubResults = @(foreach ($teamId in ($teamIndex.Keys | Sort-Object)) {
    $team = $teamIndex[$teamId]
    $link = Find-Identity $clubs $teamId @($team.name) -Organization
    $leagueConflict = $team.leagueIds.Count -ne 1
    $coachLeague = $null
    if ($link.coachKey) {
        $row = $clubs.records[$link.coachKey].published
        if ($row.league_source -and $row.league_source_id) { $coachLeague = "$($row.league_source):$($row.league_source_id)" }
        if ($coachLeague -and $leagueById[$team.leagueIds[0]].coachKey -ne $coachLeague) { $leagueConflict = $true }
    }
    [pscustomobject][ordered]@{ apiClubId = $teamId; name = $team.name; status = $link.status
        method = $link.method; coachKey = $link.coachKey; candidates = $link.candidates
        apiLeagueIds = $team.leagueIds.ToArray(); coachLeagueKey = $coachLeague; leagueConflict = $leagueConflict }
})

$rawAssignments = @{}
foreach ($apiId in ($seasonDecisions.Keys | Sort-Object)) {
    $decision = $seasonDecisions[$apiId]
    $clubId = [int]$decision.club_id
    if (!$teamIndex.ContainsKey($clubId)) { throw "Club de correction absent de la saison $Season : $clubId." }
    $rawAssignments[$apiId] = @($memberships[$apiId] | Sort-Object apiClubId)
    if ($decision.action -eq 'assign') {
        if (!(Test-ApiId $decision.excluded_club_id) -or $decision.excluded_club_id -eq $decision.club_id -or
            $clubId -notin $rawAssignments[$apiId].apiClubId) {
            throw "Affectation incompatible avec le cache pour $apiId."
        }
        $memberships[$apiId] = @($rawAssignments[$apiId] | Where-Object apiClubId -ne ([int]$decision.excluded_club_id))
    } else {
        $identity = Find-Identity $players $apiId @()
        if ($identity.status -ne 'recognized' -or $identity.coachKey -cne $decision.coach_key) {
            throw "L'inclusion de $apiId ne correspond pas à une identité publiée unique."
        }
        if (!$rawAssignments[$apiId].Count) {
            $player = $players.records[$identity.coachKey].published
            Add-IndexValue $memberships $apiId ([pscustomobject][ordered]@{
                apiClubId = $clubId; club = $teamIndex[$clubId].name; name = $player.name; position = $player.position
            })
        } elseif ($clubId -notin $rawAssignments[$apiId].apiClubId) {
            throw "L'inclusion de $apiId contredit son club dans le cache."
        }
    }
}

# Les profils enrichissent les candidatures sans créer d'appartenance.
$profiles = @{}
foreach ($leagueId in $leagueIds) {
    $activePages = @{}
    $pointer = Join-Path $CacheRoot "players-$leagueId-$Season-active.json"
    if (Test-Path -LiteralPath $pointer -PathType Leaf) {
        $generation = (Read-JsonFile $pointer).generation
        if ($generation -cnotmatch '^[a-f0-9]{32}$') { throw 'Pointeur de statistiques invalide.' }
        foreach ($page in (Read-JsonFile (Join-Path $CacheRoot "players-$leagueId-$Season-$generation.json")).pages) {
            $activePages[[int]$page.page] = $page.envelope
        }
    }
    foreach ($file in (Get-ChildItem -LiteralPath $CacheRoot -File -Filter "v1-players-league=$leagueId-page=*-season=$Season.json")) {
        if ($file.Name -match '-page=([0-9]+)-' -and !$activePages.ContainsKey([int]$Matches[1])) {
            $activePages[[int]$Matches[1]] = Read-JsonFile $file.FullName
        }
    }
    foreach ($pageNumber in ($activePages.Keys | Sort-Object)) {
        $envelope = $activePages[$pageNumber]
        if ($envelope.request -cne "players?league=$leagueId&page=$pageNumber&season=$Season") { continue }
        foreach ($row in $envelope.payload.response) {
            $playerId = [string]$row.player.id
            if ($memberships.ContainsKey($playerId)) { Add-IndexValue $profiles $playerId $row.player }
        }
    }
}

$seen = @{}
$review = @{}
$playerResults = @(foreach ($playerId in ($memberships.Keys | Sort-Object { [decimal]$_ })) {
    $assignments = @($memberships[$playerId] | Sort-Object apiClubId)
    $playerProfiles = @($profiles[$playerId] | Where-Object { $_ })
    $names = @($assignments.name; $playerProfiles.name; foreach ($p in $playerProfiles) {
        if ($p.firstname -and $p.lastname) { "$($p.firstname) $($p.lastname)" }
    })
    $rejected = @($rejections[$playerId] | Sort-Object coach_key)
    $link = Find-Identity $players $playerId $names -RejectedKeys $rejected.coach_key
    if ($link.coachKey) { $seen[$link.coachKey] = $true }
    if ($link.status -eq 'ambiguous') {
        foreach ($candidate in $link.candidates) { $review[$candidate] = $true }
    }
    $status = if ($assignments.Count -gt 1) { 'multiple-current-clubs' } else { $link.status }
    $candidateRows = @(foreach ($candidate in $link.candidates) {
        $item = $players.records[$candidate]
        $row = if ($item.published) { $item.published } else { $item.reference }
        $clubKey = if ($row.club_source -and $row.club_source_id) { "$($row.club_source):$($row.club_source_id)" }
        [pscustomobject][ordered]@{ coachKey = $candidate; published = [bool]$item.published; name = $row.name
            nationality = $row.nationality; clubKey = $clubKey
            knownApiIds = @($players.byKey[$candidate] | Sort-Object -Unique) }
    })
    [pscustomobject][ordered]@{ apiPlayerId = $playerId; status = $status; identityStatus = $link.status
        method = $link.method; coachKey = $link.coachKey; assignments = $assignments; candidates = $candidateRows
        rejectedMatches = $rejected; squadDecision = $seasonDecisions[$playerId]; rawAssignments = $rawAssignments[$playerId]
        confirmedAlias = @($playerAliases | Where-Object { $_.api_football_id -eq $playerId -and $_.provenance })
        birthDates = @($playerProfiles.birth.date | Where-Object { $_ } | Sort-Object -Unique)
        nationalities = @($playerProfiles.nationality | Where-Object { $_ } | Sort-Object -Unique) }
})

$existing = @(foreach ($key in ($players.records.Keys | Sort-Object)) {
    $entry = $players.records[$key]
    if (!$entry.published) { continue }
    $status = if ($seen[$key]) { 'recognized' } elseif ($review[$key]) { 'ambiguous' } else { 'absent' }
    [pscustomobject][ordered]@{ coachKey = $key; name = $entry.published.name; status = $status
        knownApiIds = @($players.byKey[$key] | Sort-Object -Unique) }
})

$report = [pscustomobject][ordered]@{
    season = $Season
    summary = [pscustomobject][ordered]@{
        leagues = $leagueResults.Count; clubs = $clubResults.Count; players = $playerResults.Count
        recognizedPlayers = @($playerResults | Where-Object identityStatus -eq 'recognized').Count
        newPlayers = @($playerResults | Where-Object status -eq 'new').Count
        ambiguousPlayers = @($playerResults | Where-Object identityStatus -eq 'ambiguous').Count
        multipleClubPlayers = @($playerResults | Where-Object status -eq 'multiple-current-clubs').Count
        absentPublishedPlayers = @($existing | Where-Object status -eq 'absent').Count
        publishedPlayersUnderReview = @($existing | Where-Object status -eq 'ambiguous').Count
        recognizedClubs = @($clubResults | Where-Object status -eq 'recognized').Count
        newClubs = @($clubResults | Where-Object status -eq 'new').Count
        ambiguousClubs = @($clubResults | Where-Object status -eq 'ambiguous').Count
        leagueConflicts = @($clubResults | Where-Object leagueConflict).Count
    }
    reference = [pscustomobject][ordered]@{
        publishedCount = $published.Count; workingCount = $reference.Count
        publishedOnly = @($players.records.Keys | Where-Object {
            $players.records[$_].published -and !$players.records[$_].reference
        } | Sort-Object)
        workingOnly = @($players.records.Keys | Where-Object {
            $players.records[$_].reference -and !$players.records[$_].published
        } | Sort-Object)
        orphanAliases = @($players.byKey.Keys | Where-Object { !$players.records.ContainsKey($_) } | Sort-Object)
    }
    leagues = $leagueResults; clubs = $clubResults; players = $playerResults; publishedPlayers = $existing
}

if ($ReportPath) {
    $output = [IO.Path]::GetFullPath($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($ReportPath))
    foreach ($directory in @((Join-Path $PSScriptRoot '../..'), $CacheRoot, $PublishedRoot, $ReferenceRoot)) {
        $prefix = [IO.Path]::GetFullPath($directory).TrimEnd('/', '\') + [IO.Path]::DirectorySeparatorChar
        if ($output.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Le rapport doit être écrit en dehors du dépôt, des sources et du cache.'
        }
    }
    $stream = [IO.File]::Open($output, [IO.FileMode]::CreateNew)
    try {
        $bytes = [Text.UTF8Encoding]::new($false).GetBytes(($report | ConvertTo-Json -Depth 20))
        $stream.Write($bytes, 0, $bytes.Length)
    } finally { $stream.Dispose() }
}
$report
