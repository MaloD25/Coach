param(
    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 2147483647)]
    [int]$ApiTeamId,

    [Parameter(Mandatory = $true)]
    [string]$ClubSourceId
)

$ErrorActionPreference = 'Stop'

$squadsDir = Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache/squads'
$cachePath = Join-Path $squadsDir "$ApiTeamId.json"
if (-not (Test-Path -LiteralPath $cachePath -PathType Leaf)) {
    throw "Cache introuvable : $cachePath. Aucun appel API effectue."
}

$cache = Get-Content -LiteralPath $cachePath -Raw -Encoding UTF8 | ConvertFrom-Json
$squads = @($cache.response)
if ($squads.Count -ne 1 -or $squads[0].team.id -ne $ApiTeamId) {
    throw "Le cache ne contient pas l'effectif attendu pour le club API $ApiTeamId."
}
$rawPlayers = @($squads[0].players)
if ($rawPlayers.Count -eq 0) {
    throw "Effectif vide dans le cache du club $ApiTeamId."
}

$aliases = @{}
foreach ($alias in (Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'player-identities.csv'))) {
    $key = "$($alias.source)/$($alias.source_player_id)"
    $aliases[$key] = [string]$alias.api_football_id
}

$targetClub = "wikidata/$ClubSourceId"
$coachByApiId = @{}

foreach ($player in (Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'players-base.tsv') `
    -Delimiter "`t" -Encoding UTF8)) {
    $key = "$($player.source)/$($player.source_player_id)"
    $club = "$($player.club_source)/$($player.club_source_id)"
    $id = $aliases[$key]

    if ($player.source -eq 'api-football') {
        $id = [string]$player.source_player_id
    }
    if (-not $id) {
        if ($club -eq $targetClub) {
            Write-Warning "Fiche a relier a un ID API : $($player.name) ($key)"
        }
        continue
    }
    if ($coachByApiId.ContainsKey($id)) {
        throw "Plusieurs fiches Coach correspondent a l'ID API $id."
    }

    $coachByApiId[$id] = @{ Key = $key; Club = $club }
}

$seen = @{}
foreach ($player in $rawPlayers) {
    $id = [string]$player.id
    if ($id -notmatch '^[1-9][0-9]*$' -or $seen.ContainsKey($id)) {
        throw "ID joueur invalide ou en double dans le cache : $id"
    }
    $seen[$id] = $true

    $existing = $coachByApiId[$id]
    $status = 'Nouveau_candidat'
    if ($null -ne $existing) {
        if ($existing.Club -eq $targetClub) {
            $status = 'Deja_dans_le_club'
        } else {
            $status = 'Autre_club_a_verifier'
        }
    }

    [pscustomobject]@{
        ApiPlayerId = $id
        Nom         = $player.name
        PosteAPI    = $player.position
        Statut      = $status
        CleCoach    = $existing.Key
        ClubCoach   = $existing.Club
    }
}