param(
    [Parameter(Mandatory)][ValidateRange(1900, 9999)][int]$Season,
    [ValidatePattern('^(All|[1-9][0-9]{0,8})$')][string]$League = 'All',
    [ValidateSet('Free', 'Pro')][string]$Plan = 'Free',
    [ValidateSet('Squads', 'PlayerStatistics', 'ClubStatistics', 'Standings', 'PlayerEnrichment', 'MatchLineups')][string]$Mode = 'Squads',
    [ValidatePattern('^\d{4}-\d{2}-\d{2}$')][string]$LineupThrough,
    [ValidateRange(1, 2000)][int]$LineupFixtureLimit,
    [ValidateRange(1, 2147483647)][int[]]$LineupTeam,
    [switch]$RetryIncompleteLineups,
    [switch]$SingleFixtureLineups,
    [string[]]$EnrichmentRequests,
    [ValidateRange(1, 2147483647)][int]$MaxRequests,
    [ValidateRange(1, 2147483647)][int]$DailyLimit,
    [ValidateRange(1, 2147483647)][int]$RequestsPerMinute,
    [ValidateRange(0, 2147483647)][int]$QuotaReserve = 5,
    [ValidateRange(0, 2147483647)][int]$MaxStatisticsPages,
    [switch]$IncludeStatistics,
    [switch]$Preview,
    [ValidateRange(1, 999999)][int]$RefreshPage,
    [switch]$RefreshLeague,
    [ValidateRange(1, 2147483647)][int]$Team,
    [string]$CacheRoot = (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache'),
    [ValidateRange(0, 30)][int]$LegacyMaxAgeDays = 0,
    [scriptblock]$WebRequest = { param($Options) Microsoft.PowerShell.Utility\Invoke-WebRequest @Options },
    [scriptblock]$WaitForRateLimit = { param([int]$Milliseconds) Start-Sleep -Milliseconds $Milliseconds },
    [scriptblock]$UtcNow = { [DateTimeOffset]::UtcNow },
    [scriptblock]$ReportLineupProgress = {
        param($Status)
        Write-Progress -Activity 'Collecte des compositions' -Status $Status
    })

$ErrorActionPreference = 'Stop'
$mainLeagues = '61', '39', '140', '78', '135'
if ($Mode -ne 'MatchLineups' -and $League -ne 'All' -and $League -notin $mainLeagues) {
    throw 'Les autres identifiants de compétition sont réservés au mode MatchLineups.'
}
if (!$PSBoundParameters.ContainsKey('DailyLimit')) { $DailyLimit = if ($Plan -eq 'Pro') { 7500 } else { 100 } }
if (!$PSBoundParameters.ContainsKey('RequestsPerMinute')) { $RequestsPerMinute = if ($Plan -eq 'Pro') { 300 } else { 10 } }
if (!$PSBoundParameters.ContainsKey('MaxStatisticsPages')) { $MaxStatisticsPages = if ($Plan -eq 'Pro') { 0 } else { 3 } }
if ($QuotaReserve -ge $DailyLimit) { throw 'La réserve doit être inférieure au quota quotidien.' }
if (!$PSBoundParameters.ContainsKey('MaxRequests')) { $MaxRequests = $DailyLimit - $QuotaReserve }
if ($IncludeStatistics -and $Mode -ne 'Squads') { throw 'IncludeStatistics est réservé au mode Squads.' }
$refresh = $RefreshPage -gt 0 -or $RefreshLeague
if ($refresh -and ($Mode -ne 'PlayerStatistics' -or $League -eq 'All' -or $Preview -or ($RefreshPage -and $RefreshLeague))) {
    throw 'Choisir un seul rafraîchissement en mode PlayerStatistics, avec une ligue précise et sans Preview.'
}
if ($Team -and ($Mode -ne 'ClubStatistics' -or $League -eq 'All')) {
    throw 'Team exige le mode ClubStatistics et une ligue précise.'
}
if ($EnrichmentRequests -and $Mode -ne 'PlayerEnrichment') { throw 'Les requêtes ciblées exigent PlayerEnrichment.' }
if ($Mode -eq 'MatchLineups') {
    if (!$LineupThrough) { $LineupThrough = (Get-Date).AddDays(-1).ToString('yyyy-MM-dd') }
    $null = [datetime]::ParseExact($LineupThrough, 'yyyy-MM-dd', [Globalization.CultureInfo]::InvariantCulture)
    if ($LineupThrough -clt "$Season-01-01") { throw 'La borne de collecte précède la saison demandée.' }
    . (Join-Path $PSScriptRoot 'Invoke-CatalogLineupCollection.ps1')
} elseif ($LineupThrough -or $LineupFixtureLimit -or $LineupTeam -or $RetryIncompleteLineups -or $SingleFixtureLineups) {
    throw 'Les options de composition exigent MatchLineups.'
}
$enrichmentJobs = @(foreach ($request in ($EnrichmentRequests | Select-Object -Unique)) {
    if ($request -cmatch '^players/profiles\?player=([1-9][0-9]{0,18})$') {
        @{ endpoint = 'players/profiles'; parameters = @{ player = $Matches[1] } }
    } elseif ($request -cmatch '^players\?id=([1-9][0-9]{0,18})&season=([1-9][0-9]{3})$') {
        @{ endpoint = 'players'; parameters = @{ id = $Matches[1]; season = $Matches[2] } }
    } else { throw "Requête d’enrichissement invalide." }
})
$root = [IO.Path]::GetFullPath($CacheRoot).TrimEnd('/', '\')
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..')).TrimEnd('/', '\')
if ($root.Equals($repo, [StringComparison]::OrdinalIgnoreCase) -or
    $root.StartsWith($repo + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Le cache doit être situé hors du dépôt.'
}
$ids = if ($League -eq 'All') { $mainLeagues } else { @($League) }
$scope = if ($IncludeStatistics) { 'squads-and-statistics' } else { $Mode.ToLowerInvariant() }
if ($RefreshPage) { $scope += "-refresh-page-$RefreshPage" }
if ($RefreshLeague) { $scope += '-refresh-league' }
if ($Team) { $scope += "-team-$Team" }
$manifestPath = Join-Path $root "manifest-$Season-$League-$scope.json"
$state = @{ attempts = 0; successes = 0; stop = $null; quota = @{} }
$entries = [Collections.Generic.List[object]]::new()
$activePages = @{}
$stagedPages = @{}

function Get-ApiKey {
    if (![string]::IsNullOrWhiteSpace($env:API_FOOTBALL_KEY)) { return $env:API_FOOTBALL_KEY }
    $file = Join-Path $repo '.env'
    if ([IO.File]::Exists($file)) {
        $reader = $null
        try {
            $reader = [IO.File]::OpenText($file)
            while ($null -ne ($line = $reader.ReadLine())) {
                if ($line -match '^\s*API_FOOTBALL_KEY\s*=\s*(.*?)\s*$') {
                    $value = $Matches[1]
                    if ($value -match '^([''"])(.*)\1$') { $value = $Matches[2] }
                    return $value
                }
            }
        } catch { throw 'Impossible de lire le fichier .env à la racine du dépôt.' }
        finally { if ($reader) { $reader.Dispose() } }
    }
}

function Write-CacheJson($Path, $Value) {
    $temp = "$Path.$([Guid]::NewGuid().ToString('N')).tmp"
    try {
        [IO.File]::WriteAllText($temp, ($Value | ConvertTo-Json -Depth 100), [Text.UTF8Encoding]::new($false))
        if ([IO.File]::Exists($Path)) { [IO.File]::Replace($temp, $Path, "$temp.bak") }
        else { [IO.File]::Move($temp, $Path) }
    } finally {
        [IO.File]::Delete($temp)
        [IO.File]::Delete("$temp.bak")
    }
}

function Read-Json($Path) {
    if ([IO.File]::Exists($Path)) {
        try { return Get-Content -LiteralPath $Path -Raw -Encoding UTF8 | ConvertFrom-Json }
        catch { return $null }
    }
}

function Test-NoErrors($Errors) {
    return ($Errors -is [array] -and $Errors.Count -eq 0) -or
        ($Errors -is [pscustomobject] -and @($Errors.PSObject.Properties).Count -eq 0)
}

function Test-Ids($Ids) {
    return $Ids.Count -gt 0 -and
        @($Ids | Where-Object { [string]$_ -notmatch '^[1-9][0-9]*$' }).Count -eq 0 -and
        @($Ids | Sort-Object -Unique).Count -eq $Ids.Count
}

function Test-Payload($Payload, $Endpoint, $Parameters) {
    if (!$Payload -or !(Test-NoErrors $Payload.errors)) { return $false }
    if ($Endpoint -eq 'teams/statistics') {
        return $Payload.response -is [pscustomobject] -and
            $Payload.response.team.id -eq $Parameters.team -and
            $Payload.response.league.id -eq $Parameters.league -and
            $Payload.response.league.season -eq $Parameters.season -and $null -ne $Payload.response.fixtures
    }
    if ($Endpoint -in 'fixtures', 'fixtures/lineups') { return Test-FixturePayload $Payload $Endpoint $Parameters }
    if ($Payload.response -isnot [array]) { return $false }
    if ($Endpoint -ne 'players' -and [int]$Payload.paging.total -gt 1) { return $false }
    $rows = @($Payload.response)
    if ($null -ne $Payload.results -and [int]$Payload.results -ne $rows.Count) { return $false }
    if ($Endpoint -eq 'players/profiles' -or ($Endpoint -eq 'players' -and $Parameters.ContainsKey('id'))) {
        $playerId = if ($Endpoint -eq 'players/profiles') { $Parameters.player } else { $Parameters.id }
        if ([int]$Payload.paging.total -gt 1 -or $rows.Count -gt 1 -or
            ($rows.Count -eq 1 -and [string]$rows[0].player.id -cne $playerId)) { return $false }
        if ($Endpoint -eq 'players' -and $rows.Count -eq 1) {
            if ($rows[0].statistics -isnot [array]) { return $false }
            foreach ($block in $rows[0].statistics) {
                if ($block.league.season -ne $Parameters.season -or
                    !(Test-Ids @([string]$block.league.id)) -or !(Test-Ids @([string]$block.team.id))) { return $false }
            }
        }
        return $true
    }
    switch ($Endpoint) {
        'leagues' { return $rows.Count -eq 1 -and $rows[0].league.id -eq $Parameters.id }
        'teams' { return Test-Ids @($rows | ForEach-Object { [string]$_.team.id }) }
        'standings' {
            return $rows.Count -eq 1 -and $rows[0].league.id -eq $Parameters.league -and
                $rows[0].league.season -eq $Parameters.season -and @($rows[0].league.standings).Count -gt 0 -and
                @($rows[0].league.standings | ForEach-Object { $_ } | Where-Object { $_.team.id -gt 0 }).Count -gt 0
        }
        'players/squads' {
            return $rows.Count -eq 1 -and $rows[0].team.id -eq $Parameters.team -and
                (Test-Ids @($rows[0].players | ForEach-Object { [string]$_.id }))
        }
        'players' {
            return [string]$Payload.paging.current -eq [string]$Parameters.page -and
                [string]$Payload.paging.total -match '^[1-9][0-9]{0,5}$' -and
                [int]$Payload.paging.total -ge [int]$Parameters.page -and
                (Test-Ids @($rows | ForEach-Object { [string]$_.player.id }))
        }
    }
}

function Add-Entry($LeagueId, $Query, $Status, $AcquiredAt = $null, $Details = $null) {
    $entries.Add([pscustomobject]@{
        league = $LeagueId; query = $Query; status = $Status; acquiredAt = $AcquiredAt; details = $Details
    })
}

function Read-Quota($Headers) {
    if (!$Headers) { return }
    $names = @{
        'x-ratelimit-requests-limit' = 'dailyLimit'; 'x-ratelimit-requests-remaining' = 'dailyRemaining'
        'x-ratelimit-limit' = 'minuteLimit'; 'x-ratelimit-remaining' = 'minuteRemaining'
    }
    foreach ($name in $names.Keys) {
        $number = 0
        $values = $null
        $value = if ($Headers.PSObject.Methods['TryGetValues']) {
            if ($Headers.TryGetValues($name, [ref]$values)) { @($values)[0] }
        } else { @($Headers[$name])[0] }
        if ([int]::TryParse([string]$value, [ref]$number) -and $number -ge 0) {
            $state.quota[$names[$name]] = $number
        }
    }
    if ($state.quota.ContainsKey('dailyRemaining') -and $state.quota.dailyRemaining -le $QuotaReserve) {
        $state.stop = 'daily-quota-reserve'
    }
}

function Get-ResponseHeader($Headers, $Name) {
    if (!$Headers) { return }
    if ($Headers.PSObject.Methods['TryGetValues']) {
        $values = $null
        if ($Headers.TryGetValues($Name, [ref]$values)) { return @($values)[0] }
    } else { return @($Headers[$Name])[0] }
}

function Get-ResponseDetails($Response, $Exception) {
    $mime = ([string](Get-ResponseHeader $Response.Headers 'Content-Type') -split ';', 2)[0].Trim().ToLowerInvariant()
    if ($mime -and $mime -notin 'application/json', 'application/problem+json', 'text/json', 'text/html',
        'text/plain', 'application/octet-stream', 'application/xml', 'text/xml') { $mime = 'other' }
    $bytes = if ($Response.RawContentStream -is [IO.Stream] -and $Response.RawContentStream.CanSeek) {
        $Response.RawContentStream.Length
    }
    $declared = 0L
    $truncated = $null -ne $bytes -and !(Get-ResponseHeader $Response.Headers 'Content-Encoding') -and
        [long]::TryParse([string](Get-ResponseHeader $Response.Headers 'Content-Length'), [ref]$declared) -and $bytes -lt $declared
    return @{
        httpStatus = $(if ($Response.StatusCode) { [int]$Response.StatusCode })
        contentType = $mime
        bodyBytes = $bytes
        bodyCharacters = $(if ($Response.Content -is [string]) { $Response.Content.Length })
        exception = $(if ($Exception) { $Exception.GetType().Name })
        truncated = $truncated
    }
}

function Wait-RequestSlot {
    $path = Join-Path $root 'last-request.json'
    $clock = Read-Json $path

    $effectiveRate = if ($state.quota.minuteLimit -gt 0) {
        [Math]::Min($RequestsPerMinute, $state.quota.minuteLimit)
    } else { $RequestsPerMinute }

    $spacing = [Math]::Ceiling(61000 / $effectiveRate)

    if ($state.quota.minuteRemaining -eq 0) {
        $spacing = [Math]::Max($spacing, 60000)
    }

    if ($clock.at) {
        $elapsed = ((& $UtcNow) - [DateTimeOffset]$clock.at).TotalMilliseconds
        $delay = [int][Math]::Ceiling($spacing - [Math]::Max(0, $elapsed))

        if ($delay -gt 0) {
            & $WaitForRateLimit $delay
        }
    }

    $now = & $UtcNow
    $day = $now.ToString('yyyy-MM-dd')

    if ($state.utcDay -ne $day) {
        $state.utcDay = $day
        $state.dayAttempts = 0
    }

    Write-CacheJson $path @{
        at = $now.ToString('o')
        day = $day
        attempts = $state.dayAttempts + 1
    }

    $state.dayAttempts++
}

function Get-Response($LeagueId, $Endpoint, $Parameters, [switch]$Stage, [switch]$CacheOnly, [switch]$NoCache) {
    $query = ($Parameters.GetEnumerator() | Sort-Object Key | ForEach-Object { "$($_.Key)=$($_.Value)" }) -join '&'
    $request = "$Endpoint" + '?' + $query
    $cacheKey = $Endpoint.Replace('/', '-') + '-' + $query.Replace('&', '-')
    if ($Endpoint -eq 'players/squads') { $cacheKey += "-reference=$Season" }
    $file = Join-Path $root "v1-$cacheKey.json"
    $cached = if ($Endpoint -eq 'players' -and $activePages.ContainsKey([int]$Parameters.page)) {
        $activePages[[int]$Parameters.page]
    } elseif (!$Stage -and !$NoCache) { Read-Json $file }
    $captured = [DateTimeOffset]::MinValue
    if ($cached.acquiredAt -is [datetime]) {
        $captured = [DateTimeOffset]$cached.acquiredAt
        $dated = $true
    } else {
        $dated = [DateTimeOffset]::TryParse([string]$cached.acquiredAt,
            [cultureinfo]::InvariantCulture, [Globalization.DateTimeStyles]::None, [ref]$captured)
    }
    if (!$Stage -and $cached -and $cached.request -ceq $request -and $dated -and
        ($Endpoint -ne 'leagues' -or ([DateTimeOffset]::UtcNow - $captured).TotalDays -le 7) -and
        (Test-Payload $cached.payload $Endpoint $Parameters)) {
        Add-Entry $LeagueId $request 'cached' $cached.acquiredAt
        return $cached.payload
    }
    if ($Endpoint -eq 'players/squads' -and $LegacyMaxAgeDays -gt 0) {
        $legacy = Join-Path $root "squads/$($Parameters.team).json"
        $raw = Read-Json $legacy
        if ((Test-Payload $raw $Endpoint $Parameters) -and
            ([string]::IsNullOrWhiteSpace($env:API_FOOTBALL_KEY) -or
                !(($raw | ConvertTo-Json -Depth 100 -Compress).Contains($env:API_FOOTBALL_KEY))) -and
            (([DateTime]::UtcNow - [IO.File]::GetLastWriteTimeUtc($legacy)).TotalDays -le $LegacyMaxAgeDays)) {
            $date = [IO.File]::GetLastWriteTimeUtc($legacy).ToString('o')
            if (!$Preview) {
                Write-CacheJson $file @{ request = $request; acquiredAt = $date; origin = 'legacy-file-mtime'; payload = $raw }
            }
            Add-Entry $LeagueId $request 'legacy-cache' $date
            return $raw
        }
    }
    if ($Preview -or $CacheOnly) { Add-Entry $LeagueId $request 'missing'; return }
    if (!$state.stop -and $state.attempts -ge $MaxRequests) { $state.stop = 'run-budget' }
    $effectiveDaily = if ($state.quota.dailyLimit -gt 0) { [Math]::Min($DailyLimit, $state.quota.dailyLimit) } else { $DailyLimit }
    if (!$state.stop -and $state.dayAttempts -ge ($effectiveDaily - $QuotaReserve)) { $state.stop = 'local-daily-reserve' }
    if ($state.stop) { Add-Entry $LeagueId $request 'deferred'; return }
    if (!$state.key) { $state.key = Get-ApiKey }
    if ([string]::IsNullOrWhiteSpace($state.key)) {
        throw 'Clé API-Football absente. Définir API_FOOTBALL_KEY dans la session ou dans le fichier .env à la racine.'
    }
    Wait-RequestSlot
    $state.attempts++
    try {
        $options = @{
            Uri = 'https://v3.football.api-sports.io/' + $request; UseBasicParsing = $true
            Headers = @{ 'x-apisports-key' = $state.key }; TimeoutSec = 30; MaximumRedirection = 0
        }
        $response = & $WebRequest $options
    } catch {
        $httpResponse = $_.Exception.Response
        Read-Quota $httpResponse.Headers
        $status = [int]$httpResponse.StatusCode
        if ($status -in 401, 403, 429) { $state.stop = "http-$status" }
        $failure = if ($status -eq 0) { 'network-error' } else { "http-$status" }
        Add-Entry $LeagueId $request $failure $null (Get-ResponseDetails $httpResponse $_.Exception)
        return
    }
    Read-Quota $response.Headers
    $body = ([string]$response.Content).TrimStart([char]0xFEFF)
    $details = Get-ResponseDetails $response $null
    if ($details.truncated) { Add-Entry $LeagueId $request 'truncated-response' $null $details; return }
    if ([string]::IsNullOrWhiteSpace($body)) { Add-Entry $LeagueId $request 'empty-response' $null $details; return }
    if ($body -notmatch '^\s*[\[{]') { Add-Entry $LeagueId $request 'non-json-response' $null $details; return }
    try { $payload = ConvertFrom-Json -InputObject $body }
    catch {
        $details.exception = $_.Exception.GetType().Name
        Add-Entry $LeagueId $request 'invalid-json' $null $details
        return
    }
    if (!(Test-NoErrors $payload.errors)) {
        $errors = $payload.errors | ConvertTo-Json -Depth 10 -Compress
        $status = if ($errors -match '(?i)quota|rate.?limit|request limit') { 'api-quota' }
        elseif ($errors -match '(?i)plan|subscription|access to|upgrade') { 'subscription-restricted' }
        else { 'api-error' }
        if ($status -eq 'api-quota') { $state.stop = $status }
        Add-Entry $LeagueId $request $status $null $details
        return
    }
    if (!(Test-Payload $payload $Endpoint $Parameters)) {
        Add-Entry $LeagueId $request 'invalid-or-empty-response' $null $details
        return
    }
    if ($Stage -and ([string]$payload.parameters.league -cne [string]$Parameters.league -or
        [string]$payload.parameters.season -cne [string]$Parameters.season -or
        [string]$payload.parameters.page -cne [string]$Parameters.page)) {
        Add-Entry $LeagueId $request 'response-parameters-mismatch' $null $details
        return
    }
    if ($body.Contains($state.key) -or
        ($payload | ConvertTo-Json -Depth 100 -Compress).Contains($state.key)) {
        Add-Entry $LeagueId $request 'unsafe-response'
        return
    }
    $acquiredAt = [DateTimeOffset]::UtcNow.ToString('o')
    $envelope = @{ request = $request; acquiredAt = $acquiredAt; origin = 'api-football'; payload = $payload }
    if ($Stage) { $stagedPages[[int]$Parameters.page] = $envelope }
    elseif (!$NoCache) { Write-CacheJson $file $envelope }
    $state.successes++
    $status = if ($Stage) { 'staged' } else { 'downloaded' }
    if ($Mode -eq 'PlayerEnrichment' -and !$payload.response.Count) { $status = 'no-data' }
    Add-Entry $LeagueId $request $status $acquiredAt
    return $payload
}

$lock = $null
$lineupSummary = $null
try {
    if (!$Preview) {
        New-Item -ItemType Directory -Path $root -Force | Out-Null
        $lock = [IO.File]::Open((Join-Path $root 'collection.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
        $state.utcDay = (& $UtcNow).ToString('yyyy-MM-dd')
        $clock = Read-Json (Join-Path $root 'last-request.json')
        $state.dayAttempts = if ($clock.day -eq $state.utcDay) { [int]$clock.attempts } else { 0 }
    }
    if ($Mode -eq 'MatchLineups') { $lineupSummary = Invoke-LineupCollection }
    $teamsByLeague = @{}
    foreach ($id in $ids) {
        if ($Mode -in 'PlayerStatistics', 'PlayerEnrichment', 'MatchLineups') { continue }
        $info = if (!$Team) { Get-Response $id 'leagues' @{ id = $id } }
        $teams = Get-Response $id 'teams' @{ league = $id; season = $Season }
        if ($Mode -eq 'ClubStatistics' -or $Mode -eq 'Standings') {
            if ($teams) { $teamsByLeague[$id] = $teams.response }
            else { Add-Entry $id 'season-participants' 'unverified' }
            continue
        }
        $reference = if ($info) { @($info.response[0].seasons | Where-Object { $_.year -eq $Season }) }
        if (!$info -or !$teams -or @($reference).Count -ne 1 -or @($reference)[0].current -ne $true) {
            Add-Entry $id 'current-squads' 'current-participants-unverified'
        } else {
            $teamsByLeague[$id] = $teams.response
        }
    }
    foreach ($job in $enrichmentJobs) {
        $null = Get-Response $null $job.endpoint $job.parameters
    }
    foreach ($id in $ids) {
        switch ($Mode) {
            'Squads' {
                foreach ($participant in $teamsByLeague[$id]) {
                    $null = Get-Response $id 'players/squads' @{ team = $participant.team.id }
                }
            }
            'ClubStatistics' {
                $participants = @($teamsByLeague[$id] | Where-Object { !$Team -or $_.team.id -eq $Team })
                if ($Team -and $participants.Count -eq 0) { Add-Entry $id "team-$Team" 'participant-unverified' }
                foreach ($participant in $participants) {
                    $null = Get-Response $id 'teams/statistics' @{ league = $id; season = $Season; team = $participant.team.id }
                }
            }
            'Standings' {
                $table = Get-Response $id 'standings' @{ league = $id; season = $Season }
                if ($table -and $teamsByLeague[$id]) {
                    $ranked = @($table.response[0].league.standings | ForEach-Object { $_ } |
                        ForEach-Object { [string]$_.team.id })
                    if (Compare-Object @($teamsByLeague[$id] | ForEach-Object { [string]$_.team.id }) $ranked) {
                        Add-Entry $id 'standings-participants' 'participants-mismatch'
                    }
                }
            }
        }
    }
    if ($IncludeStatistics -or $Mode -eq 'PlayerStatistics') {
        foreach ($id in $ids) {
            $pointerPath = Join-Path $root "players-$id-$Season-active.json"
            $pointer = Read-Json $pointerPath
            $activePages.Clear()
            if ($pointer.generation -match '^[a-f0-9]{32}$') {
                $generation = Read-Json (Join-Path $root "players-$id-$Season-$($pointer.generation).json")
                foreach ($entry in $generation.pages) { $activePages[[int]$entry.page] = $entry.envelope }
            }
            $total = 1
            $playerPages = @{}
            $baseline = if ($RefreshPage -eq 1) {
                if ($activePages.ContainsKey(1)) { $activePages[1] }
                else { Read-Json (Join-Path $root "v1-players-league=$id-page=1-season=$Season.json") }
            }
            for ($page = 1; $page -le $total -and ($RefreshPage -or $MaxStatisticsPages -eq 0 -or $page -le $MaxStatisticsPages); $page++) {
                $stagePage = $RefreshLeague -or $page -eq $RefreshPage
                $data = Get-Response $id 'players' @{ league = $id; season = $Season; page = $page } -Stage:$stagePage -CacheOnly:($refresh -and !$stagePage)
                if (!$data) {
                    if ($page -eq 1) { Add-Entry $id 'statistics-pagination' 'unknown' }
                    continue
                }
                if ($page -eq 1) {
                    $total = [int]$data.paging.total
                    if ($baseline -and $baseline.payload.paging.total -ne $total) {
                        Add-Entry $id 'statistics-page-1' 'pagination-changed' $null @{
                            expected = [int]$baseline.payload.paging.total; actual = $total
                        }
                    }
                }
                elseif ($total -ne [int]$data.paging.total) {
                    Add-Entry $id "statistics-page-$page" 'pagination-changed' $null @{ expected = $total; actual = [int]$data.paging.total }
                }
                foreach ($row in $data.response) {
                    $playerId = [string]$row.player.id
                    if (!$playerPages.ContainsKey($playerId)) { $playerPages[$playerId] = [Collections.Generic.List[int]]::new() }
                    $playerPages[$playerId].Add($page)
                }
            }
            foreach ($playerId in ($playerPages.Keys | Sort-Object {[long]$_})) {
                if ($playerPages[$playerId].Count -gt 1) {
                    Add-Entry $id "player-$playerId" 'duplicate-player-across-pages' $null @{
                        playerId = $playerId; pages = $playerPages[$playerId].ToArray()
                    }
                }
            }
            if (!$RefreshPage -and $MaxStatisticsPages -gt 0 -and $total -gt $MaxStatisticsPages) {
                Add-Entry $id "statistics-pages-$($MaxStatisticsPages + 1)-to-$total" 'configured-page-limit'
            }
            if ($refresh) {
                $valid = $stagedPages.Count -gt 0 -and @($entries | Where-Object status -notin 'cached', 'staged').Count -eq 0
                $generationId = [Guid]::NewGuid().ToString('N')
                if ($stagedPages.Count) {
                    if ($valid -and $RefreshPage) {
                        foreach ($page in $activePages.Keys) {
                            if ($page -ne $RefreshPage) { $stagedPages[$page] = $activePages[$page] }
                        }
                    }
                    $pages = @($stagedPages.Keys | Sort-Object | ForEach-Object {
                        @{ page = $_; envelope = $stagedPages[$_] }
                    })
                    Write-CacheJson (Join-Path $root "players-$id-$Season-$generationId.json") @{ pages = $pages }
                }
                if ($valid) {
                    Write-CacheJson $pointerPath @{ generation = $generationId }
                    Add-Entry $id 'statistics-refresh' 'activated' $null @{ generation = $generationId }
                } else {
                    Add-Entry $id 'statistics-refresh' 'refresh-rejected'
                }
            }
        }
    }
    $report = [ordered]@{
        season = $Season; league = $League; scope = $scope; preview = [bool]$Preview
        checkedAt = [DateTimeOffset]::UtcNow.ToString('o')
        complete = @($entries | Where-Object { $_.status -notin 'downloaded', 'cached', 'legacy-cache', 'staged', 'activated', 'no-data' }).Count -eq 0
        attempts = $state.attempts; successes = $state.successes; stopReason = $state.stop
        limits = @{ plan = $Plan; daily = $DailyLimit; perMinute = $RequestsPerMinute
            perRun = $MaxRequests; reserve = $QuotaReserve; statisticsPages = $MaxStatisticsPages }
        quota = $state.quota; entries = $entries.ToArray(); lineups = $lineupSummary
    }
    if (!$Preview) { Write-CacheJson $manifestPath $report }
    [pscustomobject]$report
} finally {
    if ($Mode -eq 'MatchLineups' -and !$Preview) { Write-Progress -Activity 'Collecte des compositions' -Completed }
    if ($lock) { $lock.Dispose() }
}
