param(
    [Parameter(Mandatory)][string]$CatalogPath,
    [Parameter(Mandatory)][string]$AnalysisPath,
    [Parameter(Mandatory)][string]$OutputDirectory,
    [string]$CorrectionsPath
)

$ErrorActionPreference = 'Stop'
$positionFamilies = @{ G = 'Goalkeeper'; DG = 'Defender'; DC = 'Defender'; DD = 'Defender'
    MG = 'Midfielder'; MDC = 'Midfielder'; MC = 'Midfielder'; MOC = 'Midfielder'; MD = 'Midfielder'
    AG = 'Attacker'; BU = 'Attacker'; AD = 'Attacker' }
$positions = 'G','DG','DC','DD','MG','MDC','MC','MOC','MD','AG','BU','AD'
$centralMidfield = 'MC','MDC','MOC'
$gameplayPositions = @{ Goalkeeper = @('G'); Defender = @('DG','DC','DD')
    Midfielder = @('MDC','MC','MOC'); Attacker = @('AG','BU','AD') }

function Read-JsonFile($Path) { Get-Content -LiteralPath $Path -Raw -Encoding UTF8 | ConvertFrom-Json }

function Get-GameplayFamily($Player, $Played) {
    $currentClubId = $Player.currentClub.apiClubId
    $currentBlocks = @($Played | Where-Object { $_.season -eq 2026 -and $currentClubId -and $_.apiClubId -eq $currentClubId })
    $currentFamilies = @(
        if ($Player.genericPositionSource -ceq 'CAT-03/affectation') { $Player.genericPosition }
        $currentBlocks.data.games.position
    ) | ForEach-Object { if ($_ -eq 'Forward') { 'Attacker' } else { $_ } } |
        Where-Object { $_ -in $gameplayPositions.Keys } | Sort-Object -Unique
    $families = @($currentFamilies | Where-Object { $_ })
    $scope = 'current-club'
    if (!$families.Count) {
        $scope = 'provider-history'
        $families = @(@($Player.genericPosition; $Played.data.games.position) |
            ForEach-Object { if ($_ -eq 'Forward') { 'Attacker' } else { $_ } } |
            Where-Object { $_ -in $gameplayPositions.Keys } | Sort-Object -Unique)
    }
    @{ families = $families; scope = $scope }
}

function Get-GameplayPosition($PlayerId, $Family) {
    $choices = $gameplayPositions[$Family]
    if ($choices.Count -eq 1) { return $choices[0] }
    $hash = [Security.Cryptography.SHA256]::Create()
    try { $bytes = $hash.ComputeHash([Text.Encoding]::UTF8.GetBytes("coach-natural-position-v1:$PlayerId")) }
    finally { $hash.Dispose() }
    # Lire les premiers octets dans un ordre explicite, indépendant de la plate-forme.
    $sample = [uint64]$bytes[0] * 16777216 + [uint64]$bytes[1] * 65536 + [uint64]$bytes[2] * 256 + [uint64]$bytes[3]
    $choices[[int]($sample % $choices.Count)]
}

function Get-PositionEstimate($Assessment, $Player, $Played) {
    $currentClubId = $Player.currentClub.apiClubId
    $current = @($Assessment.evidence | Where-Object season -eq 2026)
    $prior = @($Assessment.evidence | Where-Object season -eq 2025)
    $generic = $Player.genericPosition
    $reference = if ($Assessment.coachKey) { $Assessment.historicalPosition }

    # Un poste de champ isolé en sélection de jeunes ne suffit pas à invalider des arrêts
    # enregistrés en compétition dans plusieurs contextes et le poste indiqué par l'effectif.
    if (!$current.Count -and !$prior.Count -and $generic -eq 'Goalkeeper' -and
        $Player.referencePosition -eq 'Goalkeeper' -and $Player.genericPositionSource -ceq 'CAT-03/affectation') {
        $keeperBlocks = @($Played | Where-Object {
            $_.data.games.position -eq 'Goalkeeper' -and $_.data.games.lineups -gt 0 -and $_.data.goals.saves -gt 0
        })
        $keeperCompetitions = @($keeperBlocks.apiCompetitionId | Sort-Object -Unique)
        $outfield = @($Played | Where-Object { $_.data.games.position -and $_.data.games.position -ne 'Goalkeeper' })
        if ($keeperCompetitions.Count -ge 2 -and @($keeperBlocks | Where-Object { $_.data.league.country -ne 'World' }).Count -and
            $outfield.Count -le 1 -and !@($outfield | Where-Object {
                $_.data.league.country -ne 'World' -or $_.data.team.name -notmatch ' U(1[6-9]|2[0-3])$' -or $_.data.games.lineups -gt 1
            }).Count) {
            return @{ position = 'G'; method = 'goalkeeper-records'
                proof = "Effectif actuel et arrêts dans $($keeperCompetitions.Count) compétitions distinctes. Blocs de champ en sélection de jeunes : $($outfield.Count)." }
        }
    }

    if ($Assessment.method -ne 'tie') { return }
    $currentClubGames = @($Played | Where-Object { $_.season -eq 2026 -and $_.apiClubId -eq $currentClubId -and $_.data.games.position })
    if ($reference -in $centralMidfield -and !$current.Count -and $prior.Count -gt 1 -and
        $generic -eq 'Midfielder' -and $currentClubGames.Count -and
        !@($currentClubGames | Where-Object { $_.data.games.position -ne 'Midfielder' }).Count -and
        !@($prior | Where-Object { $_.apiTeamId -ne $currentClubId -or $_.position -notin $centralMidfield }).Count) {
        $counts = @($prior | Group-Object position | Sort-Object Count -Descending)
        $referenceCount = ($counts | Where-Object Name -eq $reference).Count
        # La valeur de Count sur un groupe est son nombre de titularisations.
        if ($referenceCount -eq $counts[0].Count) {
            return @{ position = $reference; method = 'published-central-tie'
                proof = 'Poste central publié parmi les premiers à égalité dans le même club. Famille milieu corroborée en 2026.' }
        }
    }

    if (!$currentClubId -or $current.Count -lt 4 -or @($current | Where-Object apiTeamId -ne $currentClubId).Count) { return }
    $leaders = @($current | Group-Object position | Sort-Object Count -Descending)
    if ($leaders.Count -lt 2 -or $leaders[0].Count -lt 2 -or $leaders[0].Count -ne $leaders[1].Count) { return }
    $clubPrior = @($prior | Where-Object apiTeamId -eq $currentClubId)
    $priorLeaders = @($clubPrior | Group-Object position | Sort-Object Count -Descending)
    if (!$priorLeaders.Count) { return }
    $lead = $priorLeaders[0]
    if ($lead.Count -lt 5 -or $lead.Count / $clubPrior.Count -lt 0.75 -or
        @($leaders | Where-Object { $_.Name -eq $lead.Name -and $_.Count -eq $leaders[0].Count }).Count -ne 1 -or
        $positionFamilies[$lead.Name] -ne $generic -or ($reference -and $reference -ne $lead.Name)) { return }
    $clubFamilies = @($Played | Where-Object { $_.apiClubId -eq $currentClubId -and $_.data.games.position } |
        ForEach-Object { $_.data.games.position } | Sort-Object -Unique)
    if ($clubFamilies.Count -ne 1 -or $clubFamilies[0] -ne $generic) { return }
    @{ position = $lead.Name; method = 'same-club-tie'
        proof = "Égalité actuelle au même club. Poste observé $($lead.Count)/$($clubPrior.Count) fois dans ce club en 2025. Famille statistique concordante." }
}

$catalog = Read-JsonFile $CatalogPath
$analysis = Read-JsonFile $AnalysisPath
if ($catalog.season -ne 2026 -or $analysis.season -ne $catalog.season -or !$catalog.players.Count) {
    throw 'Les entrées doivent correspondre à la saison de référence 2026.'
}
$players = @{}
foreach ($player in $catalog.players) {
    $id = [string]$player.apiPlayerId
    if ($id -cnotmatch '^[1-9][0-9]{0,18}$' -or $players.ContainsKey($id)) { throw "Identifiant CAT-04 invalide ou répété : $id." }
    $players[$id] = $player
}
$assessments = @{}
foreach ($assessment in $analysis.players) {
    $id = [string]$assessment.apiPlayerId
    if (!$players.ContainsKey($id) -or $assessments.ContainsKey($id) -or
        [string]$players[$id].coachKey -cne [string]$assessment.coachKey -or
        ($assessment.position -and $assessment.position -cnotin $positions) -or
        ($assessment.coachKey -and $assessment.historicalPosition -cnotin $positions)) { throw "Analyse de poste incompatible pour $id." }
    $assessments[$id] = $assessment
}
if ($assessments.Count -ne $players.Count) { throw 'Les deux rapports doivent contenir les mêmes joueurs.' }

$decisions = @{}
if ($CorrectionsPath) {
    foreach ($decision in (Import-Csv -LiteralPath $CorrectionsPath -Encoding UTF8)) {
        foreach ($column in 'season','apiPlayerId','coachKey','expectedPosition','position','reason','source') {
            if ($column -cnotin $decision.PSObject.Properties.Name) { throw "Colonne de décision manquante : $column." }
        }
        if (!$decision.position) { continue }
        $id = $decision.apiPlayerId
        if (!$players.ContainsKey($id) -or $decisions.ContainsKey($id) -or
            $decision.season -cne [string]$catalog.season -or
            [string]$players[$id].coachKey -cne [string]$decision.coachKey -or
            $decision.position -cnotin $positions -or
            [string]::IsNullOrWhiteSpace($decision.reason) -or [string]::IsNullOrWhiteSpace($decision.source)) {
            throw "Décision manuelle invalide ou répétée pour $id."
        }
        $decisions[$id] = $decision
    }
}

$rejected = @{}
foreach ($event in $analysis.rejections) {
    $id = [string]$event.playerId
    if (!$players.ContainsKey($id)) { continue }
    if (!$rejected.ContainsKey($id)) { $rejected[$id] = [Collections.Generic.List[string]]::new() }
    $rejected[$id].Add("$($event.fixtureId):$($event.reason)")
}

$rows = @(foreach ($id in ($players.Keys | Sort-Object {[decimal]$_})) {
    $player = $players[$id]
    $assessment = $assessments[$id]
    $position = $assessment.position
    $method = $assessment.method
    $confidence = $assessment.confidence
    $classification = if (!$position) { 'indetermine' }
        elseif ($method -in 'goalkeeper-role','published-fallback') { 'estime' } else { 'observe' }
    $proof = $null
    $family = $null
    $familyIssue = $null
    if (!$position) {
        $played = @($player.statistics | Where-Object { $_.data.games.lineups -gt 0 -or $_.data.games.minutes -gt 0 })
        $estimate = Get-PositionEstimate $assessment $player $played
        if ($estimate) {
            $position = $estimate.position
            $method = $estimate.method
            $confidence = 'low'
            $classification = 'estime'
            $proof = $estimate.proof
        }
    }
    $automaticPosition = $position
    $decision = $decisions[$id]
    if ($decision) {
        if ([string]$automaticPosition -cne $decision.expectedPosition) { throw "Poste de départ modifié pour $id. Réexaminer la décision." }
        $position = $decision.position
        $method = 'manual'
        $classification = 'confirme-manuellement'
        $confidence = $null
    } elseif (!$position) {
        $family = Get-GameplayFamily $player $played
        if ($family.families.Count -eq 1) {
            $position = Get-GameplayPosition $id $family.families[0]
            $classification = 'genere-gameplay'
            $method = 'stable-id-draw-v1'
            $confidence = $null
        } else {
            $familyIssue = if ($family.families.Count) { 'famille-contradictoire' } else { 'famille-inconnue' }
        }
    }
    [pscustomobject][ordered]@{
        apiPlayerId = $id; coachKey = $player.coachKey; name = $player.displayName; age = $player.profile.age
        club = $player.currentClub.name; league = $player.currentLeague.name; genericPosition = $player.genericPosition
        genericSource = $(if ($player.genericPositionSource -is [string]) { $player.genericPositionSource }
            else { $player.genericPositionSource.request })
        sourcePosition = $player.referencePosition
        historicalPosition = $(if ($assessment.coachKey) { $assessment.historicalPosition } else { $null })
        position = $position; classification = $classification; confidence = $confidence; method = $method
        providerFamilies = $family.families -join ' | '; familySource = $family.scope; familyIssue = $familyIssue
        analysisPosition = $assessment.position; analysisConfidence = $assessment.confidence
        analysisMethod = $assessment.method; automaticPosition = $automaticPosition
        starts2026 = $assessment.currentStarts; starts2025 = $assessment.priorStarts
        observations2026 = ($assessment.currentCounts | ForEach-Object { "$($_.position):$($_.starts)" }) -join ' | '
        observations2025 = ($assessment.priorCounts | ForEach-Object { "$($_.position):$($_.starts)" }) -join ' | '
        fixtureIds = ($assessment.evidence.fixtureId | Sort-Object -Unique) -join ' '
        rejectedObservations = ($rejected[$id] | Sort-Object -Unique) -join ' | '
        nationality = $player.profile.nationality; birthDate = $player.profile.birthDate
        ageSource = $(if ($player.profileProvenance.age -is [string]) { $player.profileProvenance.age }
            else { $player.profileProvenance.age.request })
        statistics = ($player.statistics | ForEach-Object {
            "$($_.season) / $($_.data.league.name) / $($_.data.team.name) / $($_.data.games.position) / tit.=$($_.data.games.lineups) / min.=$($_.data.games.minutes)"
        }) -join ' | '
        formerClubs = ($assessment.formerClubTargets | ForEach-Object { "$($_.season) / $($_.competition) / $($_.club)" }) -join ' | '
        estimateEvidence = $proof; manualSource = $decision.source; manualReason = $decision.reason
    }
})

$missing = @($rows | Where-Object { !$_.position })
$reviewed = @($rows | Where-Object { !$_.analysisPosition })
$historicalReview = @(foreach ($row in ($rows | Where-Object { $_.historicalPosition -and
    ($_.historicalPosition -ne $_.analysisPosition -or $_.historicalPosition -ne $_.position) })) {
    [pscustomobject][ordered]@{
        season = $catalog.season; apiPlayerId = $row.apiPlayerId; coachKey = $row.coachKey
        expectedPosition = $row.automaticPosition; position = $decisions[$row.apiPlayerId].position
        reason = $row.manualReason; source = $row.manualSource; name = $row.name
        historicalPosition = $row.historicalPosition; analysisPosition = $row.analysisPosition
        analysisConfidence = $row.analysisConfidence; significantInAnalysis = $assessments[$row.apiPlayerId].significantDifference
        positionAfterReview = $row.position; observations2026 = $row.observations2026; observations2025 = $row.observations2025
    }
})
$summary = [pscustomobject][ordered]@{
    players = $rows.Count; previousAssignments = $rows.Count - $reviewed.Count
    newlyAssigned = @($reviewed | Where-Object position).Count; withPosition = $rows.Count - $missing.Count
    observed = @($rows | Where-Object classification -eq 'observe').Count
    estimated = @($rows | Where-Object classification -eq 'estime').Count; manual = $decisions.Count
    generatedForGameplay = @($rows | Where-Object classification -eq 'genere-gameplay').Count
    unknownFamily = @($missing | Where-Object familyIssue -eq 'famille-inconnue').Count
    conflictingFamily = @($missing | Where-Object familyIssue -eq 'famille-contradictoire').Count
    distribution = [ordered]@{}
    unresolved = $missing.Count
    unresolvedWithObservations = @($missing | Where-Object { $_.starts2025 -or $_.starts2026 }).Count
    unresolvedWithoutObservations = @($missing | Where-Object { !$_.starts2025 -and !$_.starts2026 }).Count
    newByMethod = @($reviewed | Where-Object position | Group-Object method | Sort-Object Name | Select-Object Name,Count)
}
foreach ($code in $positions) { $summary.distribution[$code] = @($rows | Where-Object position -ceq $code).Count }

$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
$protectedPaths = @([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..')))
if ($env:LOCALAPPDATA) { $protectedPaths += [IO.Path]::GetFullPath((Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache')) }
foreach ($directory in $protectedPaths) {
    $protected = $directory.TrimEnd([char]47,[char]92)
    if ($output -eq $protected -or $output.StartsWith(($protected + [IO.Path]::DirectorySeparatorChar), [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Enregistrer la consolidation hors du dépôt et du cache.'
    }
}
if (Test-Path -LiteralPath $output) { throw 'Choisir un nouveau répertoire de sortie.' }
$null = New-Item -ItemType Directory -Path $output
$rows | Export-Csv -LiteralPath (Join-Path $output 'positions.csv') -NoTypeInformation -Encoding UTF8
$missing | Export-Csv -LiteralPath (Join-Path $output 'sans-poste.csv') -NoTypeInformation -Encoding UTF8
$historicalReview | Export-Csv -LiteralPath (Join-Path $output 'revue-historique.csv') -NoTypeInformation -Encoding UTF8
$summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $output 'synthese.json') -Encoding UTF8
$summary
