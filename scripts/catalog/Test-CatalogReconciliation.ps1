$ErrorActionPreference = 'Stop'
$reconcile = Join-Path $PSScriptRoot 'Invoke-CatalogReconciliation.ps1'
$temp = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$testRoot = Join-Path $temp "coach-reconcile-test-$([guid]::NewGuid().ToString('N'))"
$cache = Join-Path $testRoot 'cache'
$published = Join-Path $testRoot 'published'
$working = Join-Path $testRoot 'working'

function Assert($Condition, $Message) { if (!$Condition) { throw $Message } }
& (Join-Path $PSScriptRoot 'Assert-OfflineCatalogScript.ps1') -Path $reconcile
& (Join-Path $PSScriptRoot 'Assert-OfflineCatalogScript.ps1') -Path (Join-Path $PSScriptRoot 'Read-CatalogSquadPayload.ps1')
function Write-Fixture($File, $Request, $Rows) {
    $value = @{ request = $Request; payload = @{ errors = @(); response = $Rows } }
    $value | ConvertTo-Json -Depth 20 | Set-Content -LiteralPath (Join-Path $cache $File) -Encoding UTF8
}

try {
    New-Item -ItemType Directory -Path $cache, $published, $working | Out-Null
    @'
source	source_player_id	name	position	overall_rating	nationality	secondary_positions	club_source	club_source_id
api-football	101	Direct Player	G	70	Testland		wikidata	QClub
wikidata	QAlias	Known Alias	DC	70	Testland		wikidata	QOldClub
wikidata	QName	Élias Núñez	DC	70	Testland		wikidata	QClub
wikidata	QOther	Elias Nunez	DC	70	Otherland		wikidata	QClub
api-football	105	Conflict Player	DC	70	Testland		wikidata	QClub
wikidata	QConflict	Conflicted Key	DC	70	Testland		wikidata	QClub
api-football	109	Absent Player	DC	70	Testland		wikidata	QClub
'@ | Set-Content -LiteralPath (Join-Path $published 'players-pilot.tsv') -Encoding UTF8
    @'
source	source_player_id	name	position	overall_rating	nationality	secondary_positions	club_source	club_source_id
api-football	108	Working Player	DC	70	Testland		wikidata	QClub
'@ | Set-Content -LiteralPath (Join-Path $working 'players-base.tsv') -Encoding UTF8
    @'
api_football_id,source,source_player_id,provenance,reason
102,wikidata,QAlias,Fixture CAT-03,Identité confirmée
105,wikidata,QConflict,,
106,wikidata,QConflict,,
'@ | Set-Content -LiteralPath (Join-Path $working 'player-identities.csv') -Encoding UTF8
    @'
kind,api_football_id,source,source_id
club,39,wikidata,QClub
league,61,wikidata,QLeague
'@ | Set-Content -LiteralPath (Join-Path $working 'organization-identities.csv') -Encoding UTF8
    "source`tsource_club_id`tname`tleague_source`tleague_source_id`nwikidata`tQClub`tTest Club 39`twikidata`tQLeague" |
        Set-Content -LiteralPath (Join-Path $published 'clubs-pilot.tsv') -Encoding UTF8
    "source`tsource_league_id`tname`tcountry`tdivision_level`nwikidata`tQLeague`tTest League 61`tTestland`t1" |
        Set-Content -LiteralPath (Join-Path $published 'leagues-pilot.tsv') -Encoding UTF8
    foreach ($id in 39, 61, 78, 135, 140) {
        Write-Fixture "v1-leagues-id=$id.json" "leagues?id=$id" @(@{
            league = @{ id = $id; name = "Test League $id" }; seasons = @(@{ year = 2026; current = $true })
        })
        Write-Fixture "v1-teams-league=$id-season=2026.json" "teams?league=$id&season=2026" @(@{
            team = @{ id = $id; name = "Test Club $id" }
        })
        $rows = switch ($id) {
            39 {
                @{ id = 101; name = 'Different name' }
                @{ id = 102; name = 'Known Alias' }
                @{ id = 103; name = 'E. Nuñez' }
                @{ id = 104; name = 'Double Club' }
                @{ id = 105; name = 'Conflict Player' }
                @{ id = 106; name = 'Conflicted Key' }
                @{ id = 108; name = 'Working Player' }
            }
            61 { @{ id = 104; name = 'Double Club' } }
            default { @{ id = $id + 400; name = "Unrelated $id" } }
        }
        Write-Fixture "v1-players-squads-team=$id-reference=2026.json" "players/squads?team=$id" @(@{
            team = @{ id = $id }; players = @($rows)
        })
    }
    Write-Fixture 'v1-players-league=39-page=1-season=2025.json' 'players?league=39&page=1&season=2025' @(@{
        player = @{ id = 109; name = 'Absent Player' }
    })
    $arguments = @{ CacheRoot = $cache; PublishedRoot = $published; ReferenceRoot = $working }
    $sourceHash = @(Get-ChildItem -LiteralPath $cache -File | Sort-Object Name | Get-FileHash).Hash -join ','
    $first = & $reconcile @arguments
    $output = Join-Path $testRoot 'report.json'
    $second = & $reconcile @arguments -ReportPath $output
    $onDisk = Get-Content -LiteralPath $output -Raw -Encoding UTF8
    Assert (($first | ConvertTo-Json -Depth 20) -ceq $onDisk -and ($second | ConvertTo-Json -Depth 20) -ceq $onDisk) 'Résultat non reproductible.'
    $byId = @{}
    foreach ($player in $first.players) { $byId[$player.apiPlayerId] = $player }
    Assert ($byId['101'].coachKey -ceq 'api-football:101' -and $byId['101'].method -eq 'exact-api-football-id') 'Identité directe perdue.'
    Assert ($byId['102'].coachKey -ceq 'wikidata:QAlias' -and $byId['102'].method -eq 'validated-external-alias' -and
        $byId['102'].assignments[0].apiClubId -eq 39 -and $byId['102'].candidates[0].clubKey -eq 'wikidata:QOldClub') 'Un transfert ne doit pas changer la clé Coach.'
    Assert ($byId['103'].status -eq 'ambiguous' -and $byId['103'].candidates.Count -eq 2) 'Homonymes, accents ou abréviation mal traités.'
    Assert ($byId['104'].status -eq 'multiple-current-clubs' -and $byId['104'].assignments.Count -eq 2) 'Double affiliation perdue.'
    Assert ($byId['105'].method -eq 'external-id-conflict' -and $byId['106'].method -eq 'external-id-conflict') 'Conflits externes non signalés.'
    Assert ($byId['108'].status -eq 'ambiguous' -and $byId['108'].method -eq 'external-id-outside-published-catalog') 'Une fiche de travail a été assimilée au catalogue publié.'
    Assert (!$byId.ContainsKey('109') -and ($first.publishedPlayers | Where-Object coachKey -eq 'api-football:109').status -eq 'absent') 'Un joueur historique a été réintroduit.'
    Assert ($first.summary.recognizedClubs -eq 1 -and $first.summary.newClubs -eq 4 -and $first.summary.leagueConflicts -eq 1) 'Rapprochement ou conflit de ligue perdu.'
    Assert ((@(Get-ChildItem -LiteralPath $cache -File | Sort-Object Name | Get-FileHash).Hash -join ',') -ceq $sourceHash) 'Le cache a été modifié.'
    $blocked = $false
    try { $null = & $reconcile @arguments -ReportPath (Join-Path $cache 'report.json') }
    catch { $blocked = $_.Exception.Message -like 'Le rapport doit*' }
    Assert $blocked 'Le rapport peut écraser les données du cache.'
    $decisionFile = Join-Path $working 'player-reconciliation-decisions.csv'
    @'
action,api_football_id,coach_key,season,club_id,excluded_club_id,provenance,reason
reject,103,wikidata:QName,,,,Fixture CAT-03,Homonyme distinct
assign,104,,2026,61,39,Fixture CAT-03,Prêt confirmé
include,109,api-football:109,2026,39,,Fixture CAT-03,Effectif officiel
include,105,api-football:105,2025,999,,Fixture CAT-03,Autre saison
'@ | Set-Content -LiteralPath $decisionFile -Encoding UTF8
    $corrected = & $reconcile @arguments
    foreach ($player in $corrected.players) { $byId[$player.apiPlayerId] = $player }
    Assert ($byId['102'].coachKey -ceq 'wikidata:QAlias' -and $byId['102'].confirmedAlias[0].provenance) 'Provenance ou identité confirmée perdue.'
    Assert ($byId['103'].status -eq 'ambiguous' -and $byId['103'].candidates.Count -eq 1 -and
        $byId['103'].candidates[0].coachKey -eq 'wikidata:QOther') 'Un rejet a masqué un autre candidat.'
    Assert ($byId['104'].assignments.Count -eq 1 -and $byId['104'].assignments[0].apiClubId -eq 61 -and
        $byId['104'].rawAssignments.Count -eq 2) 'Le prêt ne conserve pas les preuves du cache.'
    Assert ($byId['109'].coachKey -ceq 'api-football:109' -and $byId['109'].status -eq 'recognized' -and
        $byId['109'].assignments[0].apiClubId -eq 39 -and $byId['109'].rawAssignments.Count -eq 0) 'Inclusion de la fiche existante incorrecte.'
    Add-Content -LiteralPath $decisionFile -Encoding UTF8 -Value 'reject,103,wikidata:QOther,,,,Fixture CAT-03,Autre homonyme distinct'
    $reviewed = & $reconcile @arguments
    $new = $reviewed.players | Where-Object apiPlayerId -eq '103'
    Assert ($new.status -eq 'new' -and $new.rejectedMatches.Count -eq 2) 'Les candidats rejetés sont toujours proposés.'
    Add-Content -LiteralPath $decisionFile -Encoding UTF8 -Value 'reject,102,wikidata:QAlias,,,,Fixture CAT-03,Rejet incompatible'
    $contradiction = $false
    try { $null = & $reconcile @arguments }
    catch { $contradiction = $_.Exception.Message -like 'Rejet incompatible*' }
    Assert $contradiction 'Une décision peut contredire une correspondance confirmée.'
    Assert ((@(Get-ChildItem -LiteralPath $cache -File | Sort-Object Name | Get-FileHash).Hash -join ',') -ceq $sourceHash) 'Une décision a modifié le cache.'
    'OK : rapprochement hors ligne, identités, collisions, effectifs, organisations et rapport reproductible.'
} finally {
    if ((Test-Path -LiteralPath $testRoot) -and (Resolve-Path -LiteralPath $testRoot).ProviderPath -ceq $testRoot) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force
    }
}
