# Catalogue intermédiaire des joueurs

CAT-04 consolide les profils hors ligne à partir des identités et affectations validées dans CAT-03. Par défaut, le script recalcule ce rapprochement. L’option `-ReconciliationPath` permet d’utiliser un rapport CAT-03 enregistré. Une identité ou une affectation non résolue empêche la consolidation.

## Prévisualiser, exporter et collecter

Depuis la racine du dépôt sous Windows PowerShell, créer un rapport unique hors du dépôt et du cache.

```powershell
$script = '.\scripts\catalog\Invoke-CatalogEnrichment.ps1'
$output = Join-Path ([IO.Path]::GetTempPath()) "coach-cat04-$([guid]::NewGuid().ToString('N')).json"
powershell -NoProfile -ExecutionPolicy Bypass -File $script -OutputPath $output | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Échec de la consolidation.' }
$preview = Get-Content -LiteralPath $output -Raw -Encoding UTF8 | ConvertFrom-Json
$preview.summary | Format-List
$preview.plan | Select-Object -First 20
```

Sans `-Collect`, le script ne consulte ni l’API ni la clé. Sans `-OutputPath`, il retourne le même résultat en mémoire. Le JSON contient une fiche par joueur, un résumé de couverture et les requêtes restant à effectuer. Le script refuse d’écraser un export existant.

La commande suivante effectue des appels réels. Elle utilise le collecteur CAT-02 avec son verrou, son journal de quota, son cache et la priorité de la variable d’environnement sur le fichier `.env`.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File $script -Collect -Plan Pro -MaxRequests 20
```

Après vérification du premier lot, relancer sans `-MaxRequests` ou choisir un autre plafond. Rejouer la prévisualisation avec un nouveau chemin pour actualiser l’export. Une réponse vide valide est conservée dans le cache et retire la requête du plan. Ce résultat décrit l’état observé lors de la collecte. Une erreur HTTP, de quota ou de validation reste à reprendre.

## Données et provenance

- CAT-03 fixe l’identité, le club et le championnat de référence. Une ancienne affiliation ou une autre compétition dans les statistiques ne change pas l’effectif actuel.
- Les données de profil disponibles sont accompagnées de leur provenance. Le profil ciblé est prioritaire, suivi des observations de 2026 puis de 2025, avec les données d’effectif en dernier recours. `fullName` réunit le prénom et le nom lorsqu’ils sont disponibles. L’âge reste celui indiqué par le fournisseur. Les valeurs de taille et de poids conservent leur représentation d’origine.
- Les statistiques sont séparées par saison, compétition et club. Plusieurs observations du même bloc sont rapprochées sans addition ni fusion champ par champ. La réponse ciblée est prioritaire et les autres références sont conservées. Les valeurs nulles et les zéros restent distincts. Aucune note Coach n’est calculée.
- Un profil est considéré incomplet si le prénom, le nom, la nationalité, la date de naissance, l’âge, la taille ou le poids manque. La couverture d’une saison signifie qu’au moins un bloc statistique est disponible. Un jeune sans bloc demeure dans le catalogue.
- Les joueurs sans statistiques et sans nationalité passent en premier. `players/profiles?player=<id>` cible les profils incomplets. `players?id=<id>&season=<année>` est planifié pour les deux saisons des joueurs absents des deux lots de statistiques par ligue, sans filtre de championnat. Cette requête peut donc enrichir un joueur qui évoluait ailleurs. L’absence d’une seule saison ne justifie pas automatiquement une requête supplémentaire. [Documentation API-Football](https://www.api-football.com/documentation-v3)
