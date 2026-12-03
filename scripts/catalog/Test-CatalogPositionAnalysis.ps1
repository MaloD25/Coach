$ErrorActionPreference = 'Stop'
$script = Join-Path $PSScriptRoot 'Invoke-CatalogPositionAnalysis.ps1'
$root = Join-Path ([IO.Path]::GetTempPath()) "coach-positions-$([guid]::NewGuid().ToString('N'))"
$cache = Join-Path $root 'cache'
$catalog = Join-Path $root 'catalog.json'
$published = Join-Path $root 'published.tsv'

function Assert($Condition, $Message) { if (!$Condition) { throw $Message } }
function Starter($Id, $Grid, $Position) { @{ id = $Id; grid = $Grid; pos = $Position } }
function Team($TeamId, $Formation, $Starters) { @{ apiTeamId = $TeamId; formation = $Formation; startXI = $Starters } }
function Match($Id, $Year, $Teams) {
    @{ apiFixtureId = $Id; season = $Year; apiLeagueId = 39; homeTeamId = 1; awayTeamId = 2; teams = $Teams } |
        ConvertTo-Json -Depth 10 | Set-Content -LiteralPath (Join-Path $cache "v1-fixture-lineups-fixture=$Id.json") -Encoding UTF8
}
function Invoke-WebRequest { throw 'Aucune requête réseau ne doit être effectuée.' }

try {
    New-Item -ItemType Directory -Path $cache | Out-Null
    @'
source	source_player_id	position
wikidata	QLegacy	DGL
'@ | Set-Content -LiteralPath $published -Encoding UTF8
    $formationCases = @(
        '4-3-3;4:1;F;AG', '4-2-3-1;4:2;M;MOC', '4-4-2;3:4;M;MD',
        '4-1-4-1;3:1;M;MDC', '4-3-1-2;4:1;M;MOC', '3-5-2;3:1;M;DG',
        '3-4-3;3:4;M;DD', '3-4-2-1;4:1;M;MOC', '5-3-2;2:5;D;DD',
        '5-4-1;3:1;M;MG', '3-1-4-2;4:4;M;DD', '4-3-2-1;4:2;M;MOC',
        '3-4-1-2;3:1;M;DG', '4-5-1;3:5;M;MD', '4-4-1-1;4:1;M;MOC',
        '3-5-1-1;3:5;M;DD', '4-1-3-2;4:2;M;MC', '4-2-2-2;4:1;M;MOC'
    )
    $players = @(foreach ($id in ((1..15) + (100..117))) {
        @{ apiPlayerId = [string]$id; displayName = "Player $id"; genericPosition = 'Defender'
            coachKey = $(if ($id -eq 7) { 'wikidata:QLegacy' } else { $null })
            statistics = @(@{ season = 2025; apiCompetitionId = 39; apiClubId = 2; data = @{ games = @{ minutes = 120 } } }) }
    })
    $players[10].genericPosition = 'Goalkeeper'
    $players[10].referencePosition = 'Goalkeeper'
    $players[12].genericPosition = 'Goalkeeper'
    $players[12].referencePosition = 'Goalkeeper'
    $players[13].currentClub = @{ apiClubId = 50 }
    $players[13].currentLeague = @{ apiLeagueId = 39 }
    $players[13].statistics = @(@{ season = 2025; apiCompetitionId = 40; apiClubId = 51
        data = @{ games = @{ minutes = 120 }; league = @{ name = 'Championship' }; team = @{ name = 'Former Club' } } })
    $players[14].genericPosition = 'Midfielder'
    @{ season = 2026; players = $players } | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $catalog -Encoding UTF8
    for ($i = 0; $i -lt $formationCases.Count; $i++) {
        $formation,$grid,$family,$expected = $formationCases[$i] -split ';'
        Match (100 + $i) 2026 @((Team 1 $formation @((Starter (100 + $i) $grid $family))))
    }
    Match 1 2026 @(
        (Team 1 '4-4-2' @((Starter 1 '2:1' 'D'), (Starter 2 '2:4' 'D'), (Starter 3 '3:1' 'M'), (Starter 4 '4:1' 'F'))),
        (Team 2 '4-4-2' @((Starter 5 '2:1' 'D'), (Starter 6 '2:4' 'D'), (Starter 8 '3:1' 'F')))
    )
    Match 2 2026 @((Team 2 '4-4-2' @((Starter 1 '2:1' 'D'), (Starter 2 '2:4' 'D'), (Starter 3 '3:1' 'M'), (Starter 4 '4:1' 'F'))))
    Match 3 2026 @((Team 1 '4-3-3' @((Starter 1 '2:1' 'D'), (Starter 2 '2:4' 'D'), (Starter 3 '4:1' 'F'))))
    Match 4 2026 @((Team 1 '4-3-3' @((Starter 4 '3:1' 'M'), (Starter 9 '4:9' 'F'), (Starter 9 '3:2' 'M'))))
    Match 5 2026 @((Team 1 '4-3-3' @((Starter 4 '3:1' 'M'), (Starter 10 '4:1' 'F'))))
    Match 6 2026 @((Team 1 '8-2' @((Starter 9 '2:5' 'D'))))
    Match 7 2026 @((Team 1 '4-3-3' @((Starter 9 '4:9' 'F'), (Starter 8 '4:2' 'M'))))
    Match 8 2026 @((Team 1 '4-4-2' @((Starter 12 '2:1' 'D'), (Starter 13 '2:4' 'D'), (Starter 15 '2:2' 'D'))))
    foreach ($matchId in 20..24) {
        Match $matchId 2025 @((Team 1 '4-3-3' @((Starter 1 '2:4' 'D'), (Starter 10 '4:1' 'F'))))
    }
    $argsForAnalysis = @{ CacheRoot = $cache; CatalogPath = $catalog; PublishedPath = $published }
    $first = & $script @argsForAnalysis
    $output = Join-Path $root 'report.json'
    $second = & $script @argsForAnalysis -ReportPath $output
    Assert (($first | ConvertTo-Json -Depth 20 -Compress) -ceq (Get-Content -LiteralPath $output -Raw -Encoding UTF8)) 'Résultat non reproductible.'
    $byId = @{}
    foreach ($player in $second.players) { $byId[$player.apiPlayerId] = $player }
    Assert ($byId['1'].position -eq 'DG' -and $byId['1'].currentStarts -eq 3 -and $byId['1'].priorStarts -eq 5 -and
        ($byId['1'].evidence.side -contains 'away') -and ($byId['1'].evidence.side -contains 'home')) 'Latéralité ou priorité de saison incorrecte.'
    Assert ($byId['2'].position -eq 'DD' -and $byId['3'].position -eq 'MG' -and $byId['3'].currentCounts.Count -eq 2) 'DD, MG ou polyvalence perdus.'
    Assert (!$byId['4'].position -and $byId['4'].method -eq 'tie') 'Une égalité ne doit pas produire de poste.'
    Assert (!$byId['8'].currentStarts -and !$byId['9'].position -and $second.rejections.reason -contains 'grid-outside-formation' -and
        $second.rejections.reason -contains 'invalid-or-repeated-player') 'Observation incohérente acceptée.'
    Assert ($byId['7'].position -eq 'DG' -and $byId['7'].method -eq 'published-fallback') 'Référence publiée perdue.'
    Assert ($byId['10'].position -eq 'AG' -and $byId['10'].method -eq 'current-and-prior' -and $byId['10'].confidence -eq 'medium') 'Complément historique ignoré.'
    Assert ($byId['11'].position -eq 'G' -and $byId['11'].positionStatus -eq 'confirmed' -and
        $byId['11'].goalkeeperSource -eq 'current-squad' -and !$byId['11'].currentStarts) 'Gardien sans titularisation ignoré.'
    Assert ($byId['12'].position -eq 'DG' -and $byId['12'].positionStatus -eq 'proposed' -and
        $byId['12'].method -eq 'consistent-small-sample' -and $byId['12'].confidence -eq 'low') 'Petit échantillon cohérent ignoré.'
    Assert (!$byId['13'].position -and !$byId['15'].position -and $byId['13'].method -eq 'conflicting-evidence' -and
        $byId['15'].method -eq 'conflicting-evidence') 'Des preuves contradictoires ont été ignorées.'
    Assert ($byId['14'].formerClubTargets[0].apiClubId -eq 51 -and
        @($second.complementaryCupTargets | Where-Object { $_.season -eq 2026 -and $_.apiCompetitionId -eq 48 -and $_.apiClubId -eq 50 }).Count -eq 1) 'Ciblage des anciens clubs ou des coupes incorrect.'
    $single = & $script @argsForAnalysis -MinStarts 1
    for ($i = 0; $i -lt $formationCases.Count; $i++) {
        $player = $single.players | Where-Object apiPlayerId -eq ([string](100 + $i))
        Assert ($player.position -eq ($formationCases[$i] -split ';')[-1]) "Formation mal interprétée : $($formationCases[$i])."
    }
    Assert (($single.players | Where-Object apiPlayerId -eq '5').position -eq 'DG' -and
        ($single.players | Where-Object apiPlayerId -eq '6').position -eq 'DD') 'Un onze partiel ou extérieur a été écarté.'
    $repo = Join-Path $PSScriptRoot '../..'
    $defaultPublished = Join-Path $repo 'backend/src/main/resources/catalog/players-pilot.tsv'
    $publishedPlayer = Import-Csv -LiteralPath $defaultPublished -Delimiter ([char]9) -Encoding UTF8 | Select-Object -First 1
    $coachKey = "$($publishedPlayer.source):$($publishedPlayer.source_player_id)"
    $directCatalog = Join-Path $root 'direct-catalog.json'
    $directReport = Join-Path $root 'direct-report.json'
    @{ season = 2026; players = @(@{ apiPlayerId = '202'; coachKey = $coachKey }) } |
        ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $directCatalog -Encoding UTF8
    $powerShellExecutable = if ($env:OS -eq 'Windows_NT') {
        Join-Path $env:SystemRoot 'System32/WindowsPowerShell/v1.0/powershell.exe'
    } else { Join-Path $PSHOME 'pwsh' }
    Push-Location -LiteralPath $repo
    try {
        $directArguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', './scripts/catalog/Invoke-CatalogPositionAnalysis.ps1',
            '-CatalogPath', $directCatalog, '-CacheRoot', $cache, '-ReportPath', $directReport)
        & $powerShellExecutable @directArguments | Out-Null
        Assert ($LASTEXITCODE -eq 0) 'Le lancement depuis la racine avec -File a échoué.'
    } finally { Pop-Location }
    $direct = Get-Content -LiteralPath $directReport -Raw -Encoding UTF8 | ConvertFrom-Json
    Assert ($direct.players[0].coachKey -ceq $coachKey -and $direct.players[0].positionStatus -eq 'confirmed' -and
        $direct.players[0].position -eq $direct.players[0].historicalPosition) 'Le lancement avec -File ne charge pas le catalogue publié par défaut.'
    'OK : formations, côté, polyvalence, incohérences, saisons, rapport reproductible et lancement avec -File.'
} finally {
    if ((Test-Path -LiteralPath $root) -and (Resolve-Path -LiteralPath $root).ProviderPath -ceq $root) {
        Remove-Item -LiteralPath $root -Recurse -Force
    }
}
