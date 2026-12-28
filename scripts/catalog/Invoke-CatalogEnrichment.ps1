param(
    [string]$CacheRoot = (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache'),
    [string]$ReconciliationPath,
    [string]$OutputPath,
    [switch]$Collect,
    [scriptblock]$WebRequest,
    [ValidateSet('Free', 'Pro')][string]$Plan = 'Pro',
    [ValidateRange(1, 2147483647)][int]$MaxRequests
)

$ErrorActionPreference = 'Stop'
$season = 2026
$seasons = 2025, 2026
if ($Collect -and $OutputPath) { throw 'Exporter le catalogue après la collecte, avec une commande distincte.' }

function Read-JsonFile($Path) {
    Get-Content -LiteralPath $Path -Raw -Encoding UTF8 | ConvertFrom-Json
}

$reconciliation = if ($ReconciliationPath) { Read-JsonFile $ReconciliationPath }
else { & (Join-Path $PSScriptRoot 'Invoke-CatalogReconciliation.ps1') -CacheRoot $CacheRoot -Season $season }
if ($reconciliation.season -ne $season -or !$reconciliation.players.Count) {
    throw 'Un rapprochement CAT-03 de la saison 2026 est requis.'
}
$clubs = @{}
$leagues = @{}
$current = @{}
foreach ($club in $reconciliation.clubs) { $clubs[[int]$club.apiClubId] = $club }
foreach ($league in $reconciliation.leagues) { $leagues[[int]$league.apiLeagueId] = $league }
foreach ($row in $reconciliation.players) {
    $id = [string]$row.apiPlayerId
    if ($id -cnotmatch '^[1-9][0-9]{0,18}$' -or $current.ContainsKey($id) -or $row.assignments.Count -ne 1 -or
        $row.status -notin 'new', 'recognized' -or ($row.status -eq 'recognized' -and !$row.coachKey)) {
        throw 'Le rapprochement doit fournir une fiche par joueur et une affectation résolue.'
    }
    $current[$id] = @{ row = $row; profiles = [Collections.Generic.List[object]]::new()
        blocks = @{}; bulkSeasons = @{} }
}
$completedRequests = @{}

function Add-Observation($Envelope, $Request, $File, $Year, $Rank, $TargetId, [switch]$ProfileOnly) {
    if ($Envelope.request -cne $Request -or $Envelope.payload.response -isnot [array]) { return }
    $errors = $Envelope.payload.errors
    if (!(($errors -is [array] -and !$errors.Count) -or
        ($errors -is [pscustomobject] -and !@($errors.PSObject.Properties).Count))) { return }
    $rows = $Envelope.payload.response
    if ($TargetId) {
        if ([int]$Envelope.payload.paging.total -gt 1 -or $rows.Count -gt 1 -or
            ($null -ne $Envelope.payload.results -and $Envelope.payload.results -ne $rows.Count) -or
            ($rows.Count -eq 1 -and [string]$rows[0].player.id -cne $TargetId)) { return }
        if (!$ProfileOnly -and $rows.Count -eq 1 -and ($rows[0].statistics -isnot [array] -or
            @($rows[0].statistics | Where-Object { $_.league.season -ne $Year -or
                [string]$_.league.id -notmatch '^[1-9][0-9]*$' -or [string]$_.team.id -notmatch '^[1-9][0-9]*$' }).Count)) { return }
        $completedRequests[$Request] = $true
    }
    $source = [pscustomobject][ordered]@{ request = $Request; cacheFile = $File; acquiredAt = $Envelope.acquiredAt }
    foreach ($row in $rows) {
        $id = [string]$row.player.id
        if (!$current.ContainsKey($id)) { continue }
        $item = $current[$id]
        $item.profiles.Add(@{ player = $row.player; source = $source; rank = $Rank })
        if ($ProfileOnly) { continue }
        foreach ($block in $row.statistics) {
            if ($block.league.season -ne $Year -or [string]$block.league.id -notmatch '^[1-9][0-9]*$' -or
                [string]$block.team.id -notmatch '^[1-9][0-9]*$') { continue }
            if (!$TargetId) { $item.bulkSeasons[$Year] = $true }
            $key = "$Year/$($block.league.id)/$($block.team.id)"
            if (!$item.blocks.ContainsKey($key)) { $item.blocks[$key] = [Collections.Generic.List[object]]::new() }
            $item.blocks[$key].Add(@{ data = $block; source = $source; rank = $Rank })
        }
    }
}

foreach ($year in $seasons) {
    foreach ($leagueId in ($leagues.Keys | Sort-Object)) {
        $baseRank = if ($year -eq $season) { 2 } else { 4 }
        $active = @{}
        $pointer = Join-Path $CacheRoot "players-$leagueId-$year-active.json"
        if (Test-Path -LiteralPath $pointer -PathType Leaf) {
            $generation = (Read-JsonFile $pointer).generation
            if ($generation -cnotmatch '^[a-f0-9]{32}$') { throw 'Pointeur de statistiques invalide.' }
            $file = "players-$leagueId-$year-$generation.json"
            foreach ($page in (Read-JsonFile (Join-Path $CacheRoot $file)).pages) {
                $active[[int]$page.page] = $true
                Add-Observation $page.envelope "players?league=$leagueId&page=$($page.page)&season=$year" $file $year $baseRank
            }
        }
        foreach ($file in (Get-ChildItem -LiteralPath $CacheRoot -File -Filter "v1-players-league=$leagueId-page=*-season=$year.json" |
            Sort-Object Name)) {
            if ($file.Name -match '-page=([0-9]+)-' -and !$active.ContainsKey([int]$Matches[1])) {
                $page = $Matches[1]
                Add-Observation (Read-JsonFile $file.FullName) "players?league=$leagueId&page=$page&season=$year" $file.Name $year $baseRank
            }
        }
    }
}
foreach ($file in (Get-ChildItem -LiteralPath $CacheRoot -File -Filter 'v1-players-*.json' | Sort-Object Name)) {
    $name = $file.Name
    if ($name -cmatch '^v1-players-profiles-player=([1-9][0-9]*)\.json$' -and $current.ContainsKey($Matches[1])) {
        $id = $Matches[1]
        Add-Observation (Read-JsonFile $file.FullName) "players/profiles?player=$id" $name $null 0 $id -ProfileOnly
    } elseif ($name -cmatch '^v1-players-id=([1-9][0-9]*)-season=(2025|2026)\.json$' -and $current.ContainsKey($Matches[1])) {
        $id = $Matches[1]
        $year = [int]$Matches[2]
        $rank = if ($year -eq $season) { 1 } else { 3 }
        Add-Observation (Read-JsonFile $file.FullName) "players?id=$id&season=$year" $name $year $rank $id
    }
}

$profileFields = [ordered]@{ firstName = 'firstname'; lastName = 'lastname'; nationality = 'nationality'
    birthDate = 'birth.date'; birthPlace = 'birth.place'; birthCountry = 'birth.country'; age = 'age'
    height = 'height'; weight = 'weight'; photo = 'photo'; injured = 'injured' }
$requiredFields = 'firstName', 'lastName', 'nationality', 'birthDate', 'age', 'height', 'weight'
$jobs = [Collections.Generic.List[object]]::new()
$records = @(foreach ($id in ($current.Keys | Sort-Object { [decimal]$_ })) {
    $item = $current[$id]
    $row = $item.row
    $assignment = $row.assignments[0]
    $club = $clubs[[int]$assignment.apiClubId]
    if (!$club -or $club.apiLeagueIds.Count -ne 1 -or !$leagues[[int]$club.apiLeagueIds[0]]) {
        throw "Club ou championnat de référence invalide pour $id."
    }
    $observations = @($item.profiles | Sort-Object @{Expression={$_.rank}}, @{Expression={$_.source.request}})
    $playerProfile = [ordered]@{}
    $provenance = [ordered]@{}
    foreach ($field in $profileFields.Keys) {
        $playerProfile[$field] = $null
        foreach ($observation in $observations) {
            $value = $observation.player
            foreach ($part in ($profileFields[$field] -split '\.')) { $value = $value.$part }
            if ($null -ne $value -and ![string]::IsNullOrWhiteSpace([string]$value)) {
                $playerProfile[$field] = $value
                $provenance[$field] = $observation.source
                break
            }
        }
        if ($null -eq $playerProfile[$field] -and $field -in 'age', 'photo' -and $null -ne $assignment.$field) {
            $playerProfile[$field] = $assignment.$field
            $provenance[$field] = 'CAT-03/affectation'
        }
    }
    $blocks = @(foreach ($key in ($item.blocks.Keys | Sort-Object)) {
        $variants = @($item.blocks[$key] | Sort-Object @{Expression={$_.rank}}, @{Expression={$_.source.request}})
        $selected = $variants[0]
        [pscustomobject][ordered]@{ season = $selected.data.league.season; apiClubId = $selected.data.team.id
            apiCompetitionId = $selected.data.league.id; data = $selected.data; source = $selected.source
            observations = @($variants | ForEach-Object { $_.source }) }
    })
    $available = @($blocks.season | Where-Object { $_ } | Sort-Object -Unique)
    $missing = @($requiredFields | Where-Object { $null -eq $playerProfile[$_] })
    $noStats = !$available.Count
    $priority = if ($noStats -and !$playerProfile.nationality) { 1 } elseif ($noStats) { 2 }
        elseif (!$playerProfile.nationality) { 3 } else { 4 }
    $profileRequest = "players/profiles?player=$id"
    if ($missing.Count -and !$completedRequests.ContainsKey($profileRequest)) {
        $jobs.Add([pscustomobject][ordered]@{ apiPlayerId = $id; priority = $priority; request = $profileRequest })
    }
    if (!$item.bulkSeasons.Count) {
        foreach ($year in ($seasons | Sort-Object -Descending)) {
            $request = "players?id=$id&season=$year"
            if (!$completedRequests.ContainsKey($request)) {
                $jobs.Add([pscustomobject][ordered]@{ apiPlayerId = $id; priority = $priority; request = $request })
            }
        }
    }
    $fullName = if ($playerProfile.firstName -and $playerProfile.lastName) { "$($playerProfile.firstName) $($playerProfile.lastName)" }
    $genericPositions = 'Goalkeeper', 'Defender', 'Midfielder', 'Attacker'
    $genericPosition = $null
    $positionSource = $null
    if ($assignment.position -in $genericPositions) {
        $genericPosition = $assignment.position
        $positionSource = 'CAT-03/affectation'
    } else {
        $positionBlock = $blocks | Where-Object { $_.data.games.position -in $genericPositions } |
            Sort-Object @{Expression={$_.season};Descending=$true},
                @{Expression={$_.apiClubId -eq $assignment.apiClubId};Descending=$true}, apiCompetitionId, apiClubId |
            Select-Object -First 1
        if ($positionBlock) {
            $genericPosition = $positionBlock.data.games.position
            $positionSource = $positionBlock.source
        }
    }
    [pscustomobject][ordered]@{
        apiPlayerId = $id; coachKey = $row.coachKey; identityStatus = $row.status
        displayName = $assignment.name; fullName = $fullName; genericPosition = $genericPosition
        genericPositionSource = $positionSource; referencePosition = $assignment.position
        currentClub = $club; currentLeague = $leagues[[int]$club.apiLeagueIds[0]]
        identityProvenance = [pscustomobject][ordered]@{ method = $row.method; confirmedAlias = $row.confirmedAlias
            rejectedMatches = $row.rejectedMatches; squadDecision = $row.squadDecision; rawAssignments = $row.rawAssignments }
        profile = $playerProfile; profileProvenance = $provenance; statistics = $blocks
        coverage = [pscustomobject][ordered]@{ seasons = $available; missingProfileFields = $missing }
    }
})
$requests = @($jobs | Sort-Object priority, @{Expression={[decimal]$_.apiPlayerId}}, @{Expression={
    if ($_.request.StartsWith('players/profiles')) { 0 } elseif ($_.request.EndsWith('2026')) { 1 } else { 2 }
}})

if ($Collect) {
    $collectorArgs = @{ CacheRoot = $CacheRoot; Season = $season; Mode = 'PlayerEnrichment'; Plan = $Plan
        EnrichmentRequests = $requests.request }
    if ($WebRequest) { $collectorArgs.WebRequest = $WebRequest }
    if ($MaxRequests) { $collectorArgs.MaxRequests = $MaxRequests }
    & (Join-Path $PSScriptRoot 'Invoke-CatalogCollection.ps1') @collectorArgs
    return
}

$report = [pscustomobject][ordered]@{
    season = $season; dataKind = 'provider-observations'
    summary = [pscustomobject][ordered]@{
        players = $records.Count
        recognized = @($records | Where-Object identityStatus -eq 'recognized').Count
        bothSeasons = @($records | Where-Object { $_.coverage.seasons.Count -eq 2 }).Count
        only2025 = @($records | Where-Object { $_.coverage.seasons.Count -eq 1 -and 2025 -in $_.coverage.seasons }).Count
        only2026 = @($records | Where-Object { $_.coverage.seasons.Count -eq 1 -and 2026 -in $_.coverage.seasons }).Count
        noStatistics = @($records | Where-Object { !$_.coverage.seasons.Count }).Count
        noNationality = @($records | Where-Object { $null -eq $_.profile.nationality }).Count
        incompleteProfiles = @($records | Where-Object { $_.coverage.missingProfileFields.Count }).Count
        pendingProfiles = @($requests | Where-Object request -like 'players/profiles*').Count
        estimatedRequests = $requests.Count
    }
    plan = $requests; players = $records
}
if ($OutputPath) {
    $path = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
    foreach ($directory in @((Join-Path $PSScriptRoot '../..'), $CacheRoot)) {
        $prefix = [IO.Path]::GetFullPath($directory).TrimEnd('/', '\') + [IO.Path]::DirectorySeparatorChar
        if ($path.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) { throw 'Exporter hors du dépôt et du cache.' }
    }
    $json = $report | ConvertTo-Json -Depth 40
    $stream = [IO.File]::Open($path, [IO.FileMode]::CreateNew)
    try {
        $writer = [IO.StreamWriter]::new($stream, [Text.UTF8Encoding]::new($false))
        try { $writer.Write($json) } finally { $writer.Dispose() }
    } finally { $stream.Dispose() }
}
$report
