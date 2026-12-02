param(
    [string]$CachePath,

    [Parameter(Mandatory = $true)]
    [int]$ApiTeamId,

    [Parameter(Mandatory = $true)]
    [string]$ClubSourceId
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($CachePath)) {
    . (Join-Path $PSScriptRoot 'Read-CatalogSquadPayload.ps1')
    $cacheRoot = Join-Path $env:LOCALAPPDATA 'Coach\catalog-cache'
    $CachePath = Join-Path $cacheRoot "squads/$ApiTeamId.json"
    $cache = Read-CatalogSquadPayload $cacheRoot $ApiTeamId
} elseif (Test-Path -LiteralPath $CachePath -PathType Leaf) {
    $cache = Get-Content -LiteralPath $CachePath -Raw -Encoding UTF8 | ConvertFrom-Json
}

if (!$cache) {
    throw "Cache d'effectif introuvable : $CachePath. Aucun appel API n'a ete effectue."
}

if ($null -eq $cache.errors -or
    @($cache.errors.PSObject.Properties.Name | Where-Object { $_ }).Count -gt 0 -and
    $cache.errors -isnot [array] -or
    $cache.errors -is [array] -and $cache.errors.Count -gt 0) {
    throw 'Le cache ne contient pas une reponse API sans erreur.'
}

$squads = @($cache.response | Where-Object { $null -ne $_ })
if ($squads.Count -ne 1 -or $squads[0].team.id -ne $ApiTeamId) {
    throw "Le cache doit contenir un seul effectif pour le club API $ApiTeamId."
}

$squad = $squads[0]
$rawIds = @($squad.players | ForEach-Object { [string]$_.id })

$aliases = @{}
Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'player-identities.csv') |
    ForEach-Object {
        $aliases["$($_.source)/$($_.source_player_id)"] = $_.api_football_id
    }

$players = @(Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'players-base.tsv') `
    -Delimiter "`t" -Encoding UTF8 |
    Where-Object {
        $_.club_source -eq 'wikidata' -and $_.club_source_id -eq $ClubSourceId
    })

$coachIds = @(foreach ($player in $players) {
    if ($player.source -eq 'api-football') {
        [string]$player.source_player_id
    } else {
        $key = "$($player.source)/$($player.source_player_id)"
        if (-not $aliases.ContainsKey($key)) {
            throw "Correspondance API-Football manquante pour $key."
        }
        [string]$aliases[$key]
    }
})

function Assert-PlayerIds {
    param([string[]]$Ids, [string]$Label)

    if ($Ids.Count -eq 0 -or @($Ids | Where-Object { $_ -notmatch '^[1-9][0-9]*$' }).Count -gt 0) {
        throw "Effectif vide ou ID invalide dans $Label."
    }
    if (@($Ids | Sort-Object -Unique).Count -ne $Ids.Count) {
        throw "ID joueur en double dans $Label."
    }
}

Assert-PlayerIds -Ids $rawIds -Label 'le cache API'
Assert-PlayerIds -Ids $coachIds -Label 'la base Coach'

[pscustomobject]@{
    Club              = $squad.team.name
    ApiTeamId         = $ApiTeamId
    CacheCount        = $rawIds.Count
    CoachCount        = $coachIds.Count
    CommonCount       = @($coachIds | Where-Object { $_ -in $rawIds }).Count
    CacheOnlyIds      = @($rawIds | Where-Object { $_ -notin $coachIds })
    CoachOnlyIds      = @($coachIds | Where-Object { $_ -notin $rawIds })
}
