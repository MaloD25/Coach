# Rapprochement hors ligne du catalogue

CAT-03 compare les effectifs API-Football au catalogue publié de Coach. Le script produit un rapport de prévisualisation. Les données traitées restent locales.

## Lancer le rapprochement

Depuis la racine du dépôt sous Windows PowerShell, créer un rapport unique hors du dépôt et du cache.

```powershell
$reportPath = Join-Path ([IO.Path]::GetTempPath()) "coach-cat03-$([guid]::NewGuid().ToString('N')).json"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\catalog\Invoke-CatalogReconciliation.ps1 -ReportPath $reportPath | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Échec du rapprochement.' }
$report = Get-Content -LiteralPath $reportPath -Raw -Encoding UTF8 | ConvertFrom-Json
$report.summary | Format-List
$report.players | Where-Object status -in 'ambiguous','multiple-current-clubs' |
    Select-Object apiPlayerId, status, method, assignments, candidates | Format-List
$report.publishedPlayers | Where-Object status -ne 'recognized' | Format-Table
$reportPath
```

Sans `-ReportPath`, le script renvoie le rapport en mémoire sans écrire de fichier. Il lit le cache de la collecte par défaut. `-CacheRoot`, `-PublishedRoot` et `-ReferenceRoot` permettent de pointer vers des entrées contrôlées. Le rapport est déterministe pour des entrées identiques. [Guide de collecte](catalog-collection.md)

## Identités et périmètre

- Les ressources publiées `players-pilot.tsv`, `clubs-pilot.tsv` et `leagues-pilot.tsv` déterminent les identités Coach déjà publiées. `players-base.tsv` sert de référence de travail supplémentaire. Le rapport indique les clés absentes de l’un ou l’autre fichier. Une clé présente uniquement dans le TSV de travail reste à vérifier. Les CSV d’attributs, de corrections et de préparation ne déterminent pas l’identité et leurs valeurs ne sont pas appliquées.
- Le rapprochement utilise un identifiant API-Football direct ou une correspondance explicite du CSV d’identités. Plusieurs clés Coach pour un même identifiant externe, ou plusieurs identifiants externes pour une même clé, imposent une validation. Une clé Wikidata reste inchangée quand un alias API-Football la reconnaît. Les six correspondances d’organisations couvrent les trois clubs publiés et leurs ligues, à partir des ressources publiées et des organisations du cache local.
- Les noms normalisés, y compris les accents et les abréviations prénom/nom, servent à repérer des candidats à examiner. La nationalité, les dates de naissance disponibles et le club aident à examiner les candidats. Une ressemblance ne déclenche jamais de fusion.
- Les listes de clubs et les effectifs étiquetés pour la saison choisie déterminent les joueurs actuels, avec les exceptions saisonnières validées ci-dessous. La saison doit être marquée courante dans les métadonnées conservées. Les profils de la même saison servent uniquement à enrichir le rapport. Une pagination statistique partielle peut manquer des indices, sans changer l’appartenance au catalogue. Les fichiers d’effectifs hérités sans saison et les statistiques historiques ne fournissent aucune appartenance.
- `status` signale une double affiliation en priorité. `identityStatus` distingue séparément identité reconnue, nouvelle ou ambiguë. Un joueur absent d’un effectif figure toujours dans le volet des joueurs publiés. Le rapport signale les divergences de championnat pour les clubs rapprochés.

## Décisions validées

L'identité Haaland (`1100`) utilise le fichier historique [des correspondances joueur](../scripts/catalog/player-identities.csv), avec la clé publiée `wikidata:Q28967995` et la provenance de la validation. Le [registre des autres décisions](../scripts/catalog/player-reconciliation-decisions.csv) indique le motif et la provenance de chaque ligne.

- `reject` écarte uniquement le couple joueur API-Football et candidat Coach validé comme distinct. Les autres candidats restent examinés. Le rapprochement refuse un rejet qui contredit une correspondance par identifiant.
- `assign` écarte une affiliation précise pour une saison. Pour André Almeida, le rapport retient le Racing Santander en 2026 et conserve les deux affiliations observées dans `rawAssignments`.
- `include` ajoute une fiche publiée absente des effectifs bruts pour une saison et un club de référence. Le rapprochement exige une identité publiée unique et refuse une contradiction si le joueur réapparaît uniquement dans un autre club. Rodrygo est inclus au Real Madrid avec sa clé publiée. Les décisions saisonnières et les affiliations brutes sont visibles dans le rapport.

## Préserver les données de carrière

Les importeurs Spring mettent à jour les lignes existantes en recherchant le couple source et identifiant externe. PostgreSQL impose son unicité dans chaque table concernée. Les rapports conservent ces couples sous la forme `coachKey`. Les identifiants numériques de PostgreSQL, attribués à chaque base, ne figurent pas dans les TSV. Une future intégration devra donc réutiliser les couples existants et résoudre les cas manuels avant publication. Les relations d’effectifs, de compositions, de packs et de statistiques de match dépendent des identifiants internes. Un joueur publié absent du nouvel effectif ne doit pas être supprimé. [Import des joueurs](../backend/src/main/java/com/malo/coach/catalog/importer/PlayerCatalogImportService.java) · [Import des organisations](../backend/src/main/java/com/malo/coach/catalog/importer/FootballOrganizationImportService.java) · [Identités joueur](../backend/src/main/resources/db/migration/V8__add_player_source_identifiers.sql) · [Identités des organisations](../backend/src/main/resources/db/migration/V9__add_club_and_league_source_identifiers.sql)
