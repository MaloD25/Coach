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
} finally {
    Remove-Item -LiteralPath $testDir -Recurse
}