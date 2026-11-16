$ErrorActionPreference = 'Stop'

$generator = Join-Path $PSScriptRoot 'New-PlayerCatalogPreview.ps1'
$basePath = Join-Path $PSScriptRoot 'players-base.tsv'
$testDir = Join-Path ([System.IO.Path]::GetTempPath()) `
    "coach-preview-test-$([guid]::NewGuid().ToString('N'))"

New-Item -ItemType Directory -Path $testDir | Out-Null

try {
    $factsPath = Join-Path $testDir 'facts.csv'
    $overridesPath = Join-Path $testDir 'overrides.csv'
    $previewPath = Join-Path $testDir 'preview.tsv'
    $base = Get-Content -LiteralPath $basePath -Encoding UTF8

    'api_football_id,overall_rating,position' |
        Set-Content -LiteralPath $overridesPath -Encoding ascii

    & $generator -OverridesPath $overridesPath -PreviewPath $previewPath | Out-Null
    $actual = Get-Content -LiteralPath $previewPath -Encoding UTF8

    if (($actual -join "`n") -cne ($base -join "`n")) {
        throw 'Sans donnees factuelles ni corrections, le TSV doit reproduire la base.'
    }
    'OK : le TSV sans modification reproduit la base.'

    @'
api_football_id,nationality
129718,TEST-NATIONALITE
'@ | Set-Content -LiteralPath $factsPath -Encoding ascii

    @'
api_football_id,overall_rating,position
278,95,
653,,DD
'@ | Set-Content -LiteralPath $overridesPath -Encoding ascii

    & $generator -FactsPath $factsPath -OverridesPath $overridesPath `
        -PreviewPath $previewPath | Out-Null

    $matched = 0
    $expected = foreach ($line in $base) {
        $fields = $line.Split([char]9)
        switch ("$($fields[0])/$($fields[1])") {
            'wikidata/Q66241169' { $fields[5] = 'TEST-NATIONALITE'; $matched++ }
            'wikidata/Q21621995' { $fields[4] = '95'; $matched++ }
            'api-football/653'   { $fields[3] = 'DD'; $matched++ }
        }
        $fields -join "`t"
    }

    $actual = Get-Content -LiteralPath $previewPath -Encoding UTF8
    if ($matched -ne 3 -or ($actual -join "`n") -cne ($expected -join "`n")) {
        throw 'Le TSV ne contient pas exactement les trois modifications attendues.'
    }
    'OK : nationalite, note et poste modifies separement. Cles et autres champs intacts.'

    # Vider les corrections fictives du cas precedent.
    'api_football_id,overall_rating,position' |
        Set-Content -LiteralPath $overridesPath -Encoding ascii

    $preparedPath = Join-Path $PSScriptRoot 'bayern-157-prepared.csv'

    & $generator -OverridesPath $overridesPath -PreviewPath $previewPath `
        -PreparedPath $preparedPath -PreparedClubSourceId Q15789 | Out-Null

    $mergedLines = @(Get-Content -LiteralPath $previewPath -Encoding UTF8)
    $rows = @(Import-Csv -LiteralPath $previewPath -Delimiter "`t" -Encoding UTF8)
    $bayern = @($rows | Where-Object {
        $_.club_source -eq 'wikidata' -and $_.club_source_id -eq 'Q15789'
    })

    if ($rows.Count -ne 51 -or $bayern.Count -ne 24 -or
        ($mergedLines[0..($base.Count - 1)] -join "`n") -cne ($base -join "`n")) {
        throw 'Le lot Bayern doit produire 51 fiches, dont 24 au Bayern, sans modifier la base.'
    }
    'OK : lot Bayern fusionne, fiches existantes intactes.'

    $duplicatePath = Join-Path $testDir 'duplicate.csv'
    $rejectedPreviewPath = Join-Path $testDir 'rejected-preview.tsv'

    @'
api_football_id,name,position,overall_rating,nationality,secondary_positions
1149,Dayot Upamecano,DC,82,France,
'@ | Set-Content -LiteralPath $duplicatePath -Encoding ascii

    $duplicateError = $null
    try {
        & $generator -OverridesPath $overridesPath -PreviewPath $rejectedPreviewPath `
            -PreparedPath $duplicatePath -PreparedClubSourceId Q15789 | Out-Null
    } catch {
        $duplicateError = $_.Exception.Message
    }

    if ($duplicateError -notlike 'Cle historique attendue pour 1149*' -or
        (Test-Path -LiteralPath $rejectedPreviewPath)) {
        throw "Le doublon Upamecano devait etre refuse sans ecrire de TSV. Erreur recue : $duplicateError"
    }
    'OK : doublon Upamecano refuse, cle Wikidata preservee.'

} finally {
    Remove-Item -LiteralPath $testDir -Recurse
}