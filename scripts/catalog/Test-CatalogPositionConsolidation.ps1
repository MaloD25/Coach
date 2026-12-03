$ErrorActionPreference = 'Stop'
$script = Join-Path $PSScriptRoot 'Invoke-CatalogPositionConsolidation.ps1'
$root = Join-Path ([IO.Path]::GetTempPath()) "coach-consolidation-test-$([guid]::NewGuid().ToString('N'))"

function Assert($Condition, $Message) { if (!$Condition) { throw $Message } }
function Invoke-WebRequest { throw 'Les tests doivent rester hors ligne.' }
function Starts($Year, $Role, $Count, $Team = 50) {
    foreach ($number in 1..$Count) { @{ season = $Year; position = $Role; apiTeamId = $Team; fixtureId = $number } }
}
function Stats($Year, $Position, $Competition = 39, $Team = 50, $Country = 'England', $TeamName = 'Home Club', $Saves = 0) {
    @{ season = $Year; apiClubId = $Team; apiCompetitionId = $Competition; data = @{
        team = @{ name = $TeamName }; league = @{ country = $Country; name = "Competition $Competition" }
        games = @{ position = $Position; lineups = 1; minutes = 90 }; goals = @{ saves = $Saves } } }
}

try {
    $null = New-Item -ItemType Directory -Path $root
    $catalog = Join-Path $root 'cat04.json'
    $analysis = Join-Path $root 'analysis.json'
    $profiles = @(foreach ($id in 1..8) {
        @{ apiPlayerId = [string]$id; displayName = "Player $id"; coachKey = $(if ($id -in 1,5) { "api-football:$id" } else { $null })
            profile = @{ age = 19 }; currentClub = @{ apiClubId = 50; name = 'Home Club' }; currentLeague = @{ name = 'League' }
            genericPosition = $(switch ($id) { 4 { 'Goalkeeper' } 5 { 'Midfielder' } default { 'Attacker' } })
            statistics = @((Stats 2026 'Attacker')) }
    })
    $profiles[3].genericPositionSource = 'CAT-03/affectation'
    $profiles[3].referencePosition = 'Goalkeeper'
    $profiles[3].statistics = @((Stats 2025 'Goalkeeper' 40 77 -Saves 3), (Stats 2025 'Goalkeeper' 505 90 'World' 'Sample U20' 4),
        (Stats 2025 'Attacker' 506 90 'World' 'Sample U20'))
    $profiles[4].statistics = @((Stats 2025 'Attacker'), (Stats 2026 'Midfielder'))
    $profiles[6].genericPosition = 'Goalkeeper'
    $profiles[6].referencePosition = 'Goalkeeper'
    $profiles[6].genericPositionSource = 'CAT-03/affectation'
    $profiles[6].statistics = @($profiles[3].statistics + (Stats 2026 'Attacker'))
    $profiles[7].genericPosition = $null
    $profiles[7].statistics = @()
    $assessments = @(foreach ($playerProfile in $profiles) {
        @{ apiPlayerId = $playerProfile.apiPlayerId; coachKey = $playerProfile.coachKey; position = $null
            method = 'insufficient-observations'; confidence = 'none'; evidence = @(); historicalPosition = @{} }
    })
    $assessments[0].position = 'DD'
    $assessments[0].confidence = 'high'
    $assessments[0].method = 'current-season'
    $assessments[0].historicalPosition = 'DC'
    $assessments[1].method = 'tie'
    $assessments[1].evidence = @( (Starts 2026 AG 2); (Starts 2026 AD 2); (Starts 2025 AG 6) )
    $assessments[1].currentStarts = 4
    $assessments[1].priorStarts = 6
    $assessments[4].method = 'tie'
    $assessments[4].historicalPosition = 'MC'
    $assessments[4].evidence = @( (Starts 2025 MC 1); (Starts 2025 MDC 1) )
    $assessments[4].priorStarts = 2
    $assessments[5].method = 'tie'
    $assessments[5].evidence = @( (Starts 2026 AG 2); (Starts 2026 AD 2); (Starts 2025 AD 9 99) )
    $assessments[5].currentStarts = 4
    $assessments[5].priorStarts = 9
    @{ season = 2026; players = $profiles } | ConvertTo-Json -Depth 15 | Set-Content -LiteralPath $catalog -Encoding UTF8
    @{ season = 2026; players = $assessments } | ConvertTo-Json -Depth 15 | Set-Content -LiteralPath $analysis -Encoding UTF8
    $settings = @{ CatalogPath = $catalog; AnalysisPath = $analysis }
    $firstPath = Join-Path $root 'first'
    $summary = & $script @settings -OutputDirectory $firstPath
    $rows = @(Import-Csv -LiteralPath (Join-Path $firstPath 'positions.csv') -Encoding UTF8)
    Assert ($summary.withPosition -eq 6 -and $summary.newlyAssigned -eq 5 -and $summary.manual -eq 0 -and
        $summary.generatedForGameplay -eq 2 -and $summary.unknownFamily -eq 1 -and $summary.conflictingFamily -eq 1) 'Décompte de couverture incorrect.'
    Assert ($rows[0].position -ceq 'DD' -and $rows[0].classification -eq 'observe') 'La proposition existante a changé.'
    Assert ($rows[1].position -ceq 'AG' -and $rows[1].classification -eq 'estime' -and $rows[1].confidence -eq 'low') 'Le départage au même club a échoué.'
    Assert ($rows[2].position -in 'AG','BU','AD' -and $rows[2].classification -eq 'genere-gameplay' -and
        !$rows[2].confidence -and $rows[2].age -eq 19 -and $rows[2].statistics) 'Le tirage ne respecte pas la famille ou la provenance.'
    Assert ($rows[3].position -eq 'G' -and $rows[3].method -eq 'goalkeeper-records' -and !$rows[6].position) 'Le poste de gardien a écrasé une contradiction en club.'
    Assert ($rows[4].position -eq 'MC' -and $rows[4].method -eq 'published-central-tie') 'Le poste publié compatible a été perdu.'
    Assert ($rows[5].classification -eq 'genere-gameplay' -and $rows[5].analysisMethod -eq 'tie') 'Un autre club a arbitré la latéralité.'
    Assert ($rows[6].familyIssue -eq 'famille-contradictoire' -and $rows[7].familyIssue -eq 'famille-inconnue' -and
        @(Import-Csv -LiteralPath (Join-Path $firstPath 'sans-poste.csv')).Count -eq 2) 'Liste des joueurs sans poste incorrecte.'

    $corrections = Join-Path $root 'corrections.csv'
    $template = @(Import-Csv -LiteralPath (Join-Path $firstPath 'revue-historique.csv') -Encoding UTF8)
    Assert ($template.Count -eq 2) 'Une référence historique vide a été exportée comme un écart.'
    $template[0].position = 'DC'
    $template[0].reason = 'Test de validation'
    $template[0].source = 'Fixture'
    $template | Export-Csv -LiteralPath $corrections -Encoding UTF8 -NoTypeInformation
    $manualPath = Join-Path $root 'manual'
    $manual = & $script @settings -OutputDirectory $manualPath -CorrectionsPath $corrections
    $manualRows = @(Import-Csv -LiteralPath (Join-Path $manualPath 'positions.csv') -Encoding UTF8)
    $corrected = $manualRows[0]
    Assert ($manualRows[2].position -ceq $rows[2].position -and $manualRows[5].position -ceq $rows[5].position) 'Le tirage varie entre les exécutions.'
    Assert ($manual.manual -eq 1 -and $corrected.position -eq 'DC' -and $corrected.analysisPosition -eq 'DD' -and
        $corrected.classification -eq 'confirme-manuellement' -and !$corrected.confidence -and $corrected.manualSource -eq 'Fixture') 'La correction ne conserve pas sa preuve ou son analyse initiale.'
    $template[0].expectedPosition = 'BU'
    $template | Export-Csv -LiteralPath $corrections -Encoding UTF8 -NoTypeInformation
    $staleOutput = Join-Path $root 'stale'
    $staleRejected = $false
    try { $null = & $script @settings -OutputDirectory $staleOutput -CorrectionsPath $corrections }
    catch { $staleRejected = $_.Exception.Message -like 'Poste de départ modifié*' }
    Assert ($staleRejected -and !(Test-Path -LiteralPath $staleOutput)) 'Une décision périmée a été appliquée.'
    'OK : estimations sourcées, propositions conservées, export des cas incertains et corrections manuelles.'
} finally {
    if ((Test-Path -LiteralPath $root) -and (Resolve-Path -LiteralPath $root).ProviderPath -ceq $root) {
        Remove-Item -LiteralPath $root -Recurse -Force
    }
}
