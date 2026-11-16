param(
    [string]$OverridesPath = (Join-Path $PSScriptRoot 'player-overrides.csv'),
    [string]$FactsPath,
    [string]$PreviewPath = (Join-Path ([System.IO.Path]::GetTempPath()) 'coach-catalog-preview.tsv'),
    [string]$PreparedPath,
    [string]$PreparedClubSourceId
)

$ErrorActionPreference = 'Stop'
$basePath = Join-Path $PSScriptRoot 'players-base.tsv'
$identityPath = Join-Path $PSScriptRoot 'player-identities.csv'
$validPositions = 'G','DC','DG','DD','DGL','DDL','MDC','MC','MOC','MG','MD','AG','AD','BU'

$aliases = @{}
$legacyIds = @{}
foreach ($alias in (Import-Csv -LiteralPath $identityPath)) {
    $key = "$($alias.source)/$($alias.source_player_id)"
    $id = $alias.api_football_id
    if ($aliases.ContainsKey($key) -or $legacyIds.ContainsKey($id)) {
        throw "Correspondance en double : $key / $id"
    }
    $aliases[$key] = $id
    $legacyIds[$id] = $key
}

$overrides = @{}
foreach ($override in (Import-Csv -LiteralPath $OverridesPath)) {
    $id = $override.api_football_id.Trim()
    if ($id -notmatch '^[1-9][0-9]*$' -or $overrides.ContainsKey($id)) {
        throw "ID de correction invalide ou en double : $id"
    }
    $overrides[$id] = $override
}

$facts = @{}
if (-not [string]::IsNullOrWhiteSpace($FactsPath)) {
    foreach ($fact in (Import-Csv -LiteralPath $FactsPath -Encoding UTF8)) {
        $id = ([string]$fact.api_football_id).Trim()
        $nationality = ([string]$fact.nationality).Trim()

        if ($id -notmatch '^[1-9][0-9]*$' -or $facts.ContainsKey($id)) {
            throw "ID factuel invalide ou en double : $id"
        }
        if ($nationality -match '[\t\r\n]') {
            throw "Nationalite incompatible avec le TSV pour le joueur $id."
        }

        $facts[$id] = $nationality
    }
}

$lines = [System.IO.File]::ReadAllLines($basePath)
$expectedHeader = "source`tsource_player_id`tname`tposition`toverall_rating`tnationality`tsecondary_positions`tclub_source`tclub_source_id"
if ($lines.Count -lt 2 -or $lines[0] -cne $expectedHeader) {
    throw 'En-tete TSV inattendu ou base vide.'
}

if ([bool]$PreparedPath -ne [bool]$PreparedClubSourceId) {
    throw 'Indique -PreparedPath et -PreparedClubSourceId ensemble.'
}

if ($PreparedPath) {
    if ($PreparedClubSourceId -notmatch '^Q[1-9][0-9]*$') {
        throw "ID Wikidata du club invalide : $PreparedClubSourceId"
    }

    $prepared = @(Import-Csv -LiteralPath $PreparedPath -Encoding UTF8)
    if ($prepared.Count -eq 0) {
        throw 'Le CSV de preparation ne contient aucun joueur.'
    }

    $expectedColumns = 'api_football_id,name,position,overall_rating,nationality,secondary_positions'
    if (($prepared[0].PSObject.Properties.Name -join ',') -cne $expectedColumns) {
        throw 'Colonnes du CSV de preparation inattendues.'
    }

    $newLines = foreach ($player in $prepared) {
        $id = ([string]$player.api_football_id).Trim()
        $name = ([string]$player.name).Trim()
        $position = ([string]$player.position).Trim()
        $rating = ([string]$player.overall_rating).Trim()
        $nationality = ([string]$player.nationality).Trim()
        $secondary = ([string]$player.secondary_positions).Trim()

        if ($id -notmatch '^[1-9][0-9]*$' -or
            -not $name -or $name.Length -gt 100 -or
            -not $nationality -or $nationality.Length -gt 100 -or
            $position -cnotin $validPositions -or
            $rating -notmatch '^[0-9]{1,3}$' -or [int]$rating -gt 100 -or
            "$name$nationality$secondary" -match '[\t\r\n]') {
            throw "Fiche de preparation invalide pour l'ID API $id."
        }

        if ($secondary) {
            $seenSecondary = @{}
            foreach ($code in ($secondary -split ';')) {
                if ($code -cnotin $validPositions -or $code -ceq $position -or
                    $seenSecondary.ContainsKey($code)) {
                    throw "Poste secondaire invalide ou en double pour l'ID API $id."
                }
                $seenSecondary[$code] = $true
            }
        }

        @('api-football', $id, $name, $position, $rating, $nationality,
          $secondary, 'wikidata', $PreparedClubSourceId) -join "`t"
    }

    $lines = $lines + @($newLines)
}

$seenKeys = @{}
$applied = 0
$realCount = 0

for ($i = 1; $i -lt $lines.Count; $i++) {
    $fields = $lines[$i].Split([char]9)
    if ($fields.Count -ne 9) { throw "TSV invalide, ligne $($i + 1)." }

    $key = "$($fields[0])/$($fields[1])"
    if ($seenKeys.ContainsKey($key)) { throw "Cle import en double : $key" }
    $seenKeys[$key] = $true
    if ($fields[7] -eq 'wikidata' -and $fields[8] -eq 'Q8682') { $realCount++ }

    $id = $aliases[$key]
    if ($fields[0] -eq 'api-football') {
        $id = $fields[1]
        if ($legacyIds.ContainsKey($id)) {
            throw "Cle historique attendue pour $id : $($legacyIds[$id])"
        }
    }
        if (-not $id) { continue }

    if ($facts.ContainsKey($id)) {
        if ($facts[$id] -ne '') {
            $fields[5] = $facts[$id]
            $lines[$i] = $fields -join "`t"
        }
        $facts.Remove($id)
    }

    if (-not $overrides.ContainsKey($id)) { continue }

    $override = $overrides[$id]
    $rating = $override.overall_rating.Trim()
    $position = $override.position.Trim()

    if ($rating -ne '') {
        if ($rating -notmatch '^[0-9]{1,3}$' -or [int]$rating -gt 100) {
            throw "Note invalide pour $id : $rating"
        }
        $fields[4] = [string][int]$rating
    }
    if ($position -ne '') {
        if ($position -cnotin $validPositions -or $position -cin ($fields[6] -split ';')) {
            throw "Poste invalide ou deja secondaire pour $id : $position"
        }
        $fields[3] = $position
    }

    $lines[$i] = $fields -join "`t"
    $overrides.Remove($id)
    $applied++
}

if ($overrides.Count -gt 0) {
    throw "Corrections sans joueur dans la base : $($overrides.Keys -join ', ')"
}

if ($facts.Count -gt 0) {
    throw "Donnees factuelles sans joueur dans la base : $($facts.Keys -join ', ')"
}

[System.IO.File]::WriteAllLines($previewPath, $lines, [System.Text.UTF8Encoding]::new($false))
"Fiches : $($lines.Count - 1) | Real Madrid : $realCount | Corrections appliquees : $applied"
"TSV de controle : $previewPath"