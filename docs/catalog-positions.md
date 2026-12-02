# Analyse des postes naturels

CAT-05A.2 produit une proposition hors ligne à partir d’un export CAT-04, du catalogue publié et des compositions mises en cache par CAT-05A.1. Le rapport est indépendant des ressources importées par Coach.

## Vérification de la latéralité

Pour les défenses à quatre, les exemples suivants placent le latéral gauche en `2:1` et le latéral droit en `2:4`, à domicile comme à l’extérieur. Les identifiants sont ceux des fichiers de match dans le cache.

| Joueur | Côté habituel | Domicile | Extérieur |
|---|---|---|---|
| Andy Robertson (`289`) | Gauche | `1557386`, `2:1` | `1557372`, `2:1` |
| Marc Cucurella (`47380`) | Gauche | `1570360`, `2:1` | `1570365`, `2:1` |
| Achraf Hakimi (`9`) | Droite | `1552753`, `2:4` | `1552735`, `2:4` |
| Denzel Dumfries (`226`) | Droite | `1570340`, `2:4` | `1570347`, `2:4` |

Cette vérification concorde avec l’ordre des colonnes indiqué par API-Football. Le script applique la même lecture aux deux équipes. Le résultat établit un repère pour les données observées. Des inversions ou erreurs ponctuelles restent possibles. [Convention API-Football](https://www.api-football.com/news/post/players-positions-on-the-grid) · [Profil d’Achraf Hakimi](https://www.psg.fr/en/players/achraf-hakimi) · [Profil d’Andy Robertson](https://www.liverpoolfc.com/info/andy-robertson)

## Interprétation et confiance

Les dix-huit formations présentes et renseignées ont une grille explicite. Une rangée n’attribue un rôle plus précis que si sa place dans la formation donne un indice. Par exemple, les trois milieux alignés d’un 4‑3‑3 sont lus comme MC, le rang inférieur du double pivot d’un 4‑2‑3‑1 comme MDC et les couloirs du 4‑4‑2 comme MG et MD. Dans les formations à trois centraux, les postes extérieurs de la rangée de pistons sont ramenés à DG et DD. Ces lectures décrivent le onze de départ. Le rôle d’un joueur en cours de jeu peut différer.

Les familles génériques G, D, M et F de la composition servent de contrôle. Les pistons et les rangées offensives admettent les variations génériques cohérentes avec leur place. Les incohérences, identifiants répétés et coordonnées invalides sont consignés. Une équipe valide reste exploitable lorsque le onze adverse est incomplet. Les titulaires absents du catalogue CAT-04 ne peuvent pas y entrer par l’analyse des compositions.

| Confiance | Seuil par défaut |
|---|---|
| Élevée | Au moins 8 titularisations actuelles et 70 % de votes pour le poste |
| Moyenne | Au moins 5 titularisations et 60 % des votes |
| Faible | Au moins 3 titularisations et 50 % des votes, ou repli publié compatible |

Le meilleur poste doit être unique. En dessous de trois titularisations exploitables en 2026, les compositions 2025 peuvent compléter l’échantillon. Dans ce cas, chaque observation de 2026 vaut deux votes et le résultat est plafonné à une confiance moyenne. Une fiche publiée peut fournir un repli à confiance faible si l’échantillon est insuffisant et qu’aucune observation retenue ne la contredit. Pour ce contrôle, MG/AG et MD/AD sont compatibles. Le rapport conserve les autres postes observés, le nombre de titularisations par saison et la preuve de chaque observation. Les seuils de volume et de part dominante sont configurables par les six paramètres `*Starts` et `*Share`.

Les seuils restent inchangés. Un gardien peut être identifié par sa fiche publiée, son effectif actuel ou un poste concordant dans les statistiques. Toute contradiction avec ces sources ou une titularisation de champ empêche ce repli. Une ou deux titularisations exploitables au même poste peuvent produire une proposition à faible confiance si elle reste compatible avec la famille générique et l’éventuel poste publié. Les égalités et les contradictions restent à examiner.

Le champ `positionStatus` distingue les postes confirmés (gardien identifié ou accord avec la référence publiée), les propositions et les cas incertains. Le niveau de confiance décrit séparément la quantité et la cohérence des observations. Une identification fiable de gardien peut donc être confirmée malgré une faible confiance statistique.

## Reproduire le rapport

Depuis la racine du dépôt sous Windows PowerShell, générer un export CAT-04 hors Git puis lancer l’analyse.

```powershell
$catalog = Join-Path ([IO.Path]::GetTempPath()) "coach-cat04-$([guid]::NewGuid().ToString('N')).json"
$positions = Join-Path ([IO.Path]::GetTempPath()) "coach-cat05a2-$([guid]::NewGuid().ToString('N')).json"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\catalog\Invoke-CatalogEnrichment.ps1 -OutputPath $catalog | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Échec de la consolidation CAT-04.' }
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\catalog\Invoke-CatalogPositionAnalysis.ps1 -CatalogPath $catalog -ReportPath $positions | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Échec de l’analyse des postes.' }
$report = Get-Content -LiteralPath $positions -Raw -Encoding UTF8 | ConvertFrom-Json
$report.summary | Format-List
$report.distribution | Format-List
$report.players | Where-Object significantDifference |
    Format-Table name, historicalPosition, position, confidence, currentStarts
$report.historicalBudget | Format-Table
$positions
```

Le volet `historicalCollection` associe des joueurs insuffisamment observés à leurs clubs 2025 dans les cinq ligues, à partir de leur temps de jeu ou de leurs titularisations CAT-04. Le budget estime les journées régulières sans compter les éventuels barrages ni le cache déjà disponible. Le volet `complementaryCupTargets` regroupe par saison, coupe et club les joueurs sans poste proposé ou encore à faible confiance. La participation des clubs est vérifiée par les listes de matchs. Pour les joueurs sans proposition, `formerClubTargets` liste les anciens clubs effectivement représentés dans les statistiques CAT-04 des divisions seniors identifiées. Ce périmètre conservateur exclut les sélections, les coupes, les compétitions de jeunes et les parcours absents du cache. [Collecte complémentaire](catalog-lineups.md)

## Consolidation finale et validation manuelle

La consolidation lit l’export CAT-04 et le rapport de compositions déjà calculé. Elle préserve les propositions existantes et examine les dossiers sans poste. Les profils et positions statistiques génériques ne suffisent pas à établir un poste précis de joueur de champ. Trois cas peuvent produire une estimation à faible confiance.

- Un poste à égalité en 2026 avec au moins deux titularisations à ce poste peut être départagé lorsque les observations actuelles proviennent toutes du même club et que ce poste représente au moins cinq titularisations et 75 % des observations 2025 de ce club. La famille statistique et le poste générique doivent concorder.
- Le poste publié peut départager des observations 2025 à égalité au milieu axial dans le même club en l’absence de titularisation exploitable en 2026 et si les statistiques 2026 y corroborent la famille milieu.
- Un gardien identifié par l’effectif actuel et par des titularisations avec arrêts dans deux compétitions, dont une de club, peut être estimé G malgré un seul bloc contradictoire en sélection de jeunes avec au plus une titularisation. Une contradiction en club bloque cette estimation.

`positions.csv` conserve le résultat initial et sa confiance à côté du résultat consolidé. La colonne `classification` distingue `observe`, `estime`, `confirme-manuellement`, `genere-gameplay` et `indetermine`. `sans-poste.csv` reprend les dossiers ouverts avec leurs profils, observations, rejets et blocs statistiques. `revue-historique.csv` prépare la décision pour les écarts avec les références publiées et les fiches historiques sans proposition initiale.

Après application des décisions manuelles, un dossier sans poste peut recevoir un poste généré pour le jeu. La famille provient de l’effectif actuel et des statistiques 2026 avec temps de jeu ou titularisation au club actuel. Si ces sources ne donnent aucune famille reconnue, le script utilise le poste générique disponible et les statistiques des deux saisons. Dans le périmètre retenu, des familles contradictoires ou absentes laissent le poste indéterminé. Les colonnes `providerFamilies`, `familySource` et `familyIssue` expliquent le résultat.

Un gardien reçoit G. Le tirage des autres familles utilise l’identifiant API-Football stable dans un hachage SHA-256 versionné, puis choisit parmi DG/DC/DD, MDC/MC/MOC ou AG/BU/AD selon la famille. Le tirage est indépendant de l’ordre des joueurs et n’a pas de niveau de confiance. Il ne modifie aucun poste déjà observé, estimé ou confirmé manuellement. Pour une future correction manuelle d’un poste généré, laisser `expectedPosition` vide, car la validation manuelle intervient avant le tirage.

```powershell
# Réutiliser $catalog et $positions, les deux exports hors Git définis plus haut.
$out = Join-Path ([IO.Path]::GetTempPath()) "coach-cat05a2-final-$([guid]::NewGuid().ToString('N'))"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\catalog\Invoke-CatalogPositionConsolidation.ps1 -CatalogPath $catalog -AnalysisPath $positions -OutputDirectory $out
if ($LASTEXITCODE -ne 0) { throw 'Échec de la consolidation.' }
```

Copier `revue-historique.csv` dans un fichier de décisions local. Remplir `position`, `reason` et `source` pour chaque décision prise. Une ligne avec `position` vide reste en attente. Le même format peut accueillir tout autre joueur. Utiliser les colonnes `season,apiPlayerId,coachKey,expectedPosition,position,reason,source`, avec `coachKey` vide pour une nouvelle identité et `expectedPosition` vide si le joueur n’avait aucune proposition consolidée. Une décision peut confirmer le poste actuel ou le corriger. Le validateur refuse les doublons, les identités incohérentes, les codes hors des douze postes et les décisions devenues périmées après un changement de la proposition automatique.

```powershell
$corrections = Join-Path $out 'decisions.csv'
# Après avoir copié et renseigné le fichier de décisions.
$validated = Join-Path ([IO.Path]::GetTempPath()) "coach-cat05a2-manuel-$([guid]::NewGuid().ToString('N'))"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\catalog\Invoke-CatalogPositionConsolidation.ps1 -CatalogPath $catalog -AnalysisPath $positions -OutputDirectory $validated -CorrectionsPath $corrections
```

Pour une revue ciblée, commencer par les écarts historiques et les joueurs dont les observations se contredisent. Consulter une fiche officielle donnant un poste précis, ou des feuilles de match concordantes qui identifient le rôle ou le côté. Les effectifs de jeunes et d’équipes réserves constituent une piste pour les joueurs sans titularisation senior documentée. Garder les cas sans preuve précise dans le CSV des indéterminés. Pour la future transformation du catalogue, réutiliser le CSV consolidé par identifiant API-Football et par clé Coach, avec son fichier de décisions. Cette étape reste hors ligne et ne publie aucune fiche.
