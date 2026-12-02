# Collecte API-Football

Lancer les commandes depuis la racine du dépôt. Le collecteur écrit dans un cache local hors du dépôt.

Pour les appels réseau, le collecteur utilise `API_FOOTBALL_KEY` si la variable est renseignée. Sinon, il lit cette affectation dans le fichier `.env` à la racine du dépôt, situé à partir du script. Les guillemets simples ou doubles sont acceptés. Le fichier est lu comme du texte. `-Preview` fonctionne sans clé et sans lecture du fichier.

```powershell
$secret = Read-Host 'Clé API-Football' -AsSecureString
$env:API_FOOTBALL_KEY = [System.Net.NetworkCredential]::new('', $secret).Password
Remove-Variable secret
$collect = '.\scripts\catalog\Invoke-CatalogCollection.ps1'

# Prévisualisation locale, sans réseau ni écriture
& $collect -Plan Pro -Mode Squads -Season 2026 -Preview

# Vérifier l'accès à la Ligue 1. Sur cache vierge, trois tentatives couvrent
# la ligue, ses clubs et le premier effectif. Un rapport partiel est attendu.
$probe = & $collect -Plan Pro -Mode Squads -Season 2026 -League 61 -MaxRequests 3
$probe.entries | Format-Table query, status, acquiredAt

# Collecte des cinq ligues. Relancer la commande du lot interrompu pour le reprendre.
& $collect -Plan Pro -Mode Squads -Season 2026
& $collect -Plan Pro -Mode PlayerStatistics -Season 2026
& $collect -Plan Pro -Mode PlayerStatistics -Season 2025
& $collect -Plan Pro -Mode ClubStatistics -Season 2026
& $collect -Plan Pro -Mode ClubStatistics -Season 2025
& $collect -Plan Pro -Mode Standings -Season 2026

Remove-Item Env:API_FOOTBALL_KEY -ErrorAction SilentlyContinue
```

`-League` accepte `61`, `39`, `140`, `78`, `135` et `All` (par défaut). Les effectifs proviennent de l’endpoint des effectifs courants. Le collecteur vérifie que le fournisseur marque la saison demandée comme courante et utilise ses clubs participants. Les profils accompagnent les statistiques individuelles et les réponses 2025 et 2026 sont mises en cache séparément.

## Contrôle et reprise

Ajouter `-Preview` aux commandes de chaque lot pour vérifier le cache hors ligne. Attendre `complete = True` et examiner `entries` pour identifier les écarts et vérifier les dates `acquiredAt`. Le collecteur signale notamment les pages manquantes, les changements de pagination, les joueurs répétés entre pages et les écarts entre clubs participants et clubs classés. Ce contrôle porte sur les réponses disponibles auprès du fournisseur. Certaines statistiques peuvent être absentes chez le fournisseur. La prévisualisation a besoin des listes de clubs et des premières pages de joueurs pour énumérer les requêtes qui en dépendent.

Le cache par défaut se trouve sous `%LOCALAPPDATA%/Coach/catalog-cache`. Le manifeste `manifest-<saison>-<ligue>-<mode>.json` résume le dernier lancement. Reprendre avec la même racine et les mêmes paramètres. Pour un nouvel instantané, choisir un autre dossier hors du dépôt avec `-CacheRoot`. Les métadonnées des ligues sont revérifiées après sept jours. Les anciens fichiers `squads/<id>.json`, notamment ceux du Real Madrid et du Bayern, sont ignorés par défaut. `-LegacyMaxAgeDays` permet une reprise explicite fondée sur la date de modification du fichier, qui constitue une estimation de fraîcheur.

### Réparer des statistiques individuelles

```powershell
$collect = '.\scripts\catalog\Invoke-CatalogCollection.ps1'
& $collect -Plan Pro -Mode PlayerStatistics -Season 2026 -League 39 -RefreshPage 6
& $collect -Plan Pro -Mode PlayerStatistics -Season 2026 -League 39 -Preview
# Si le lot reste incohérent, recollecter ses pages dans un lot isolé
& $collect -Plan Pro -Mode PlayerStatistics -Season 2026 -League 39 -RefreshLeague
```

`-RefreshPage` demande une seule page dans le périmètre annoncé par la première page et vérifie les autres depuis le cache. `-RefreshLeague` récupère toutes les pages du périmètre dans le budget configuré. Le collecteur contrôle les paramètres renvoyés, la pagination et les identifiants avant activation. Chaque doublon interpage figure dans le rapport avec son identifiant et toutes ses pages. Une activation réussie apparaît sous le statut `activated`. Les réponses candidates validées individuellement sont conservées dans un fichier de génération distinct. Le pointeur `players-<ligue>-<saison>-active.json` est remplacé atomiquement après validation du lot. Les fichiers d’origine et les générations antérieures sont conservés.

### Reprendre les statistiques de clubs

```powershell
& $collect -Plan Pro -Mode ClubStatistics -Season 2026 -League 61 -Team 114
& $collect -Plan Pro -Mode ClubStatistics -Season 2025 -League 140 -Team 541
& $collect -Plan Pro -Mode ClubStatistics -Season 2026
& $collect -Plan Pro -Mode ClubStatistics -Season 2025
```

`-Team` vérifie l’appartenance du club à la ligue et à la saison. La reprise générale réutilise les statistiques valides du cache. Les échecs distinguent notamment `empty-response`, `non-json-response`, `truncated-response`, `invalid-json`, les statuts HTTP et les erreurs métier. Le champ `details` contient les métadonnées techniques disponibles. La taille en octets est fournie si un flux mesurable est disponible. La troncature est signalée si la longueur mesurée est inférieure à la longueur HTTP déclarée, pour une réponse sans encodage de contenu. Les corps de réponse et les messages d’exception restent hors des diagnostics.

Windows PowerShell 5.1 peut rejeter des objets JSON contenant une propriété vide ou des propriétés qui diffèrent seulement par la casse. Cette limite a été reproduite avec des exemples synthétiques. Les corps des anciens échecs ne sont pas disponibles pour confirmer leur cause.

## Quotas

| Préréglage | Requêtes par jour | Requêtes par minute | Pages de statistiques par ligue |
| --- | ---: | ---: | --- |
| `Free` (par défaut) | 100 | 10 | 3 |
| `Pro` | 7 500 | 300 | Toutes les pages annoncées |

`-DailyLimit`, `-RequestsPerMinute`, `-MaxStatisticsPages`, `-MaxRequests` et `-QuotaReserve` permettent de configurer les plafonds. `-MaxStatisticsPages 0` suit la pagination annoncée. Sans `-MaxRequests`, le budget du lancement correspond au plafond quotidien moins la réserve, de cinq requêtes par défaut. Le collecteur tient compte des limites inférieures signalées par le fournisseur, espace les appels et arrête le lancement sur HTTP 429. Les erreurs ne sont pas retentées automatiquement. Le verrou et le journal quotidien sont propres à la racine du cache. Éviter les collectes parallèles avec la même clé depuis d’autres racines, outils ou machines.

[Documentation API-Football](https://www.api-football.com/documentation-v3) · [Tarifs et quotas](https://www.api-football.com/pricing/) · [Limites de débit](https://www.api-football.com/news/post/how-ratelimit-works) · [Limites de l’offre gratuite](https://www.api-football.com/news/post/how-to-get-all-data-from-a-league-with-api-football)
