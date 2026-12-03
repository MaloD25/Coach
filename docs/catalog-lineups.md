# Collecte des compositions réelles

CAT-05A.1 prépare les observations nécessaires à la future attribution des postes. Les compositions sont mémorisées hors Git par identifiant de match. Elles contiennent la date, la saison, la compétition, les clubs, les formations et les titulaires avec leurs identifiants, positions génériques et coordonnées brutes.

## Endpoints et couverture

| Endpoint | Usage |
| --- | --- |
| `leagues?id=<ligue>` | Lire la couverture des compositions pour la saison. |
| `fixtures?from=<début>&league=<ligue>&season=<année>&status=FT-AET-PEN&to=<fin>` | Lister les rencontres terminées, y compris celles terminées après prolongation ou tirs au but. |
| `fixtures?ids=<id-id-…>` | Charger jusqu’à 20 rencontres avec leurs compositions. La réponse groupée contient aussi des données que le cache de compositions écarte. |
| `fixtures/lineups?fixture=<id>` | Demander la composition d’une seule rencontre avec `-SingleFixtureLineups`. |

Le cache des métadonnées annonce `coverage.fixtures.lineups=true` pour les cinq ligues en 2025 et 2026. La présence effective des deux onze, des formations et du champ `grid` reste variable. Le manifeste signale les compositions absentes ou incomplètes, les rencontres omises et les données de position manquantes. Une réponse partielle observée est conservée. `-RetryIncompleteLineups` permet de la redemander. Une rencontre omise de la réponse groupée reste à collecter. [Documentation API-Football](https://www.api-football.com/documentation-v3) · [Détails sur les requêtes groupées](https://www.api-football.com/news/post/how-to-optimize-api-sports-calls-and-quota-usage)

Le fournisseur documente `grid=X:Y`. `X` compte les lignes depuis le gardien, à la ligne 1. `Y` augmente de gauche à droite dans une même ligne de la grille. La perspective sur le terrain et le comportement domicile/extérieur ne sont pas explicités. Le collecteur conserve les coordonnées brutes. Vérifier la latéralité sur des titulaires connus des deux équipes avant de déduire un poste. La formation de départ et la grille fournissent une observation, avec une précision variable et sans information sur les permutations en cours de jeu. [Convention API-Football](https://www.api-football.com/news/post/players-positions-on-the-grid)

## Stratégie et budget

Collecter d’abord les rencontres terminées des cinq ligues en 2026‑2027. Les classements locaux comptent 597 rencontres et donnent une estimation de 32 lots de compositions, plus 5 listes de matchs. Ajouter jusqu’à 5 appels de couverture si les métadonnées ont expiré. Sur les seules journées régulières d’une saison entière, 1 752 matchs représentent 89 lots, plus 5 listes et jusqu’à 5 appels de couverture.

Après comptage des observations 2026, limiter la collecte 2025‑2026 aux clubs pertinents pour les joueurs peu observés, à partir de leur historique de clubs dans CAT-04. `-LineupTeam` filtre les équipes et `-LineupFixtureLimit` limite le résultat aux rencontres terminées les plus récentes **par ligue**, après filtrage. Les compositions déjà en cache restent réutilisables si la sélection ou la date évolue.

## Commandes PowerShell

```powershell
$collector = '.\scripts\catalog\Invoke-CatalogCollection.ps1'
$through = '2026-12-01'

# Prévisualiser les appels connus et les ligues dont la liste manque
powershell -NoProfile -ExecutionPolicy Bypass -File $collector -Mode MatchLineups -Plan Pro -Season 2026 -LineupThrough $through -Preview

# Test réel sur trois matchs récents de Premier League, au plus trois appels à froid
powershell -NoProfile -ExecutionPolicy Bypass -File $collector -Mode MatchLineups -Plan Pro -Season 2026 -League 39 -LineupThrough $through -LineupFixtureLimit 3 -MaxRequests 3

# Collecter les cinq ligues. Répéter cette commande pour reprendre le lot.
powershell -NoProfile -ExecutionPolicy Bypass -File $collector -Mode MatchLineups -Plan Pro -Season 2026 -LineupThrough $through

# Exemple de complément historique borné au Real Madrid (ID 541)
powershell -NoProfile -ExecutionPolicy Bypass -File $collector -Mode MatchLineups -Plan Pro -Season 2025 -League 140 -LineupThrough 2026-06-30 -LineupTeam 541 -LineupFixtureLimit 10
```

`-LineupThrough` fixe la date de la liste de matchs en cache. Sa valeur par défaut est la veille. Utiliser une date fixe pour reprendre le même périmètre et déplacer la borne pour intégrer de nouvelles rencontres. Une prévisualisation sans liste de matchs peut chiffrer les appels de découverte et signale les ligues dont le nombre de lots reste inconnu. Pendant la collecte, la progression compte les requêtes envoyées, réussies et échouées. Le manifeste distingue ce résultat technique de la complétude effective des compositions.

## Performance hors poste dans Coach

Le backend soustrait à la note générale le malus de la matrice poste naturel × poste occupé, avec un plancher à zéro. Le gardien est réservé à la cage. Les postes secondaires ne participent pas au calcul. Le championnat rapide exploite la note effective via `TeamStrengthCalculator`. Le direct l’utilise lors de la préparation du onze et pour la note d’un joueur installé sur un emplacement. La matrice ne connaît aujourd’hui que dix postes et rejette MG, MD, DGL et DDL.

L’intégration future doit examiner la matrice et ses tests, les contraintes SQL et l’import des postes, les emplacements de formation côté serveur et leur miroir Angular, puis les familles de postes utilisées par la sélection automatique, la réparation, le direct, les buts simulés, les distinctions et les filtres d’affichage. Les règles validées de compatibilité des couloirs et d’assimilation des pistons seront traitées à cette étape. [Calcul du malus](../backend/src/main/java/com/malo/coach/club/PositionRatingCalculator.java) · [Règles métier](business-rules.md)

## Coupes et divisions complémentaires

`-Mode MatchLineups -League <id>` accepte un identifiant fournisseur explicite. `-League All` conserve le périmètre des cinq championnats. Pour une compétition hors de ce périmètre, la découverte utilise le début publié par le fournisseur ou le 1er janvier de l’année demandée si la date manque. Elle réutilise le cache par match, les lots de 20 rencontres et les protections du collecteur.

| Coupe | Identifiant API-Football |
|---|---:|
| Coupe de France | 66 |
| FA Cup | 45 |
| Coupe de la Ligue anglaise (League Cup) | 48 |
| Coupe du Roi | 143 |
| Coupe d’Allemagne | 81 |
| Coupe d’Italie | 137 |
| Ligue des champions | 2 |
| Ligue Europa | 3 |
| Ligue Conférence | 848 |

Les neuf identifiants sont recoupés avec les réponses statistiques API-Football de CAT-04 et les compétitions du catalogue public officiel. Le détail `coverage.fixtures.lineups` des coupes pour 2025 et 2026 est à confirmer par `leagues?id=<id>` lors de la collecte. Un indicateur vrai ne garantit pas la présence des compositions pour chaque match. Le collecteur évite les appels de matchs lorsque la couverture est explicitement absente pour la saison. [Catalogue officiel](https://www.api-football.com/coverage/) · [Documentation de la couverture](https://www.api-football.com/documentation-v3)

Dans une session PowerShell depuis la racine du dépôt, partir du rapport d’analyse local et prévisualiser un lot d’au plus 20 matchs par compétition et par saison. Le filtre retient d’abord les clubs qui regroupent le plus de joueurs sans poste. Les appels API commencent uniquement si l’on retire `-Preview`.

```powershell
$report = Get-Content -LiteralPath $positions -Raw -Encoding UTF8 | ConvertFrom-Json
$collector = '.\scripts\catalog\Invoke-CatalogCollection.ps1'
foreach ($group in ($report.complementaryCupTargets | Group-Object season, apiCompetitionId)) {
    $target = $group.Group[0]
    $teams = @($group.Group | Sort-Object -Property @{Expression='unresolved';Descending=$true},
        @{Expression={$_.players.Count};Descending=$true}, apiClubId | Select-Object -First 12 -ExpandProperty apiClubId)
    $through = if ($target.season -eq 2025) { '2026-06-30' } else { (Get-Date).AddDays(-1).ToString('yyyy-MM-dd') }
    & $collector -Mode MatchLineups -Plan Pro -Season $target.season -League $target.apiCompetitionId -LineupThrough $through -LineupTeam $teams -LineupFixtureLimit 20 -MaxRequests 3 -Preview
}
```

Le même filtre par équipe permet de visiter les anciennes divisions listées dans `formerClubTargets`. Cet exemple cible Stuttgart II et Hoffenheim II en 3. Liga en 2026.

```powershell
& $collector -Mode MatchLineups -Plan Pro -Season 2026 -League 80 -LineupThrough '2026-12-01' -LineupTeam 12867,9364 -LineupFixtureLimit 20 -MaxRequests 3 -Preview
```

Pour reprendre un lot, conserver sa borne de date et ses filtres. Recalculer le rapport après un premier passage avant d’élargir la sélection.
