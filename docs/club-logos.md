# Logos des clubs réels

## Identité et stockage

Le TSV CAT-06 des clubs contient la clé catalogue `source / source_club_id`. Pour une clé `api-football`, cette valeur est directement l’identifiant d’équipe. Pour une clé historique Wikidata, le script utilise [le registre des correspondances](../scripts/catalog/organization-identities.csv), qui couvre Manchester City (50), le Bayern (157) et le Real Madrid (541). La clé catalogue permet de retrouver `real_clubs.id` dans chaque base. Cet identifiant interne peut varier selon l’ordre des imports. Les équipes de carrière réelles le référencent déjà via `career_teams.real_club_id`. Les équipes fictives et le club utilisateur utilisent leurs mécanismes actuels.

Les PNG autorisés sont installés dans `.coach-club-logos/` à la racine du dépôt. Ce répertoire est ignoré par Git. Les fichiers s’appellent `<api_football_id>.png` et leurs octets d’origine sont conservés, transparence comprise. En exploitation, préparer un répertoire statique dédié avec les seules images autorisées pour cette diffusion. PostgreSQL conserve uniquement les identités existantes. [Blason générique Coach](../frontend/public/images/club-generic.svg)

## Prévisualisation et installation

Depuis la racine du dépôt, avec Python et l’export CAT-06 local. Le script accepte un TSV ordinaire dans les répertoires déjà autorisés par les outils du catalogue, dont les dossiers temporaires. Pour un autre dossier local approuvé, configurer `COACH_CATALOG_ROOTS` selon les conventions du catalogue.

```powershell
python -m pip install --only-binary=:all: --require-hashes -r scripts/catalog/requirements-logos.txt
$clubs = Join-Path $env:TEMP 'outputs/coach-cat06-final-20261203/clubs-pilot.tsv'
$manifest = Join-Path $env:TEMP 'outputs/coach-logo01-manifest.json'
python -B scripts/catalog/collect_club_logos.py --clubs $clubs | Set-Content -Encoding UTF8 $manifest
```

Le manifeste détaille la clé catalogue, le club, le championnat, l’identifiant API-Football, l’URL, le nom du fichier et son état. Sans autorisation explicite par identifiant, la commande lit uniquement les fichiers locaux. Les statuts incluent `available`, `missing`, `unmapped` et `invalid-local`.

Après vérification des droits, passer un argument `--authorized-id` par club autorisé. Les identifiants ci-dessous illustrent la syntaxe.

```powershell
python -B scripts/catalog/collect_club_logos.py --clubs $clubs --authorized-id 50 --authorized-id 157 --interval 2
```

Pour une série plus longue, renseigner un fichier local `coach-logo-authorized-ids.txt` sous `$env:LOCALAPPDATA/Coach` avec un identifiant par ligne. Reprendre uniquement les identifiants du manifeste dont l’usage prévu est autorisé. Le collecteur refuse un identifiant absent du catalogue.

```powershell
$authorized = @(Get-Content (Join-Path $env:LOCALAPPDATA 'Coach/coach-logo-authorized-ids.txt') |
    ForEach-Object { $_.Trim() } | Where-Object { $_ } | Sort-Object -Unique)
if (!$authorized.Count -or ($authorized | Where-Object { $_ -notmatch '^[1-9][0-9]{0,9}$' })) {
    throw 'La liste locale des identifiants autorisés est vide ou invalide.'
}
$logoArguments = foreach ($id in $authorized) { '--authorized-id'; $id }
python -B scripts/catalog/collect_club_logos.py --clubs $clubs --interval 2 @logoArguments
```

Le script réutilise les PNG valides, préserve les fichiers existants, refuse les redirections et attend deux secondes par défaut entre les requêtes. Après une réponse HTTP 429, les requêtes restantes sont reportées. Relancer la commande après le délai applicable. Un fichier local invalide doit être déplacé par l’opérateur avant de retenter son installation. Un échec pour un club autorisé produit un code de sortie non nul. L’installation atomique requiert un système de fichiers compatible avec les liens physiques, comme NTFS ou ext4. Utiliser un répertoire de travail dont les accès en écriture sont maîtrisés.

Le CDN média ne nécessite pas de clé et ses requêtes sont soumises à des limites de fréquence distinctes du quota quotidien. L’accès aux fichiers ne confère pas les droits de réutilisation ou de redistribution. Vérifier les autorisations applicables à chaque usage, y compris au moment d’une publication. [Documentation API-Football](https://www.api-football.com/documentation-v3) · [Conditions API-Football](https://www.api-football.com/terms)

## Mettre à jour la dépendance Python

Le verrou de la validation des PNG couvre CPython x86-64 sous Linux glibc (3.12 et 3.13) et Windows (3.13 et 3.15). Pillow est installé sans extras. Toute nouvelle dépendance résolue doit elle aussi avoir une version exacte et les hachages de ses wheels pour les environnements pris en charge.

1. Consulter les notes de version et les avis de sécurité de Pillow. Vérifier la compatibilité Python et les dépendances effectives de la version cible sur PyPI. [Notes de version](https://pillow.readthedocs.io/en/stable/releasenotes/) · [Avis du projet](https://github.com/python-pillow/Pillow/security/advisories)
2. Identifier sur PyPI les wheels CPython x86-64 de chaque environnement. Pour chaque fichier, comparer le SHA-256 publié dans les métadonnées PyPI (`urls[].digests.sha256` dans le JSON de la version) au résultat de `python -m pip hash <wheel>` sur le fichier téléchargé. Conserver uniquement les hachages de wheels requises dans `scripts/catalog/requirements-logos.txt`. [Fichiers Pillow sur PyPI](https://pypi.org/project/pillow/#files)
3. Créer un environnement virtuel neuf sur chaque plateforme cible, installer avec `--only-binary=:all: --require-hashes` et exécuter `python -B -m unittest discover -s scripts/catalog -p 'test_*.py'`. Sur une copie temporaire du verrou, essayer une empreinte erronée avec un second environnement neuf et vérifier que pip rejette le fichier.

## Contrats backend

Les références sont des entiers API-Football, ou `null` lorsqu’aucun club réel identifiable n’est associé. Elles identifient le club même si son PNG est absent. Le backend les résout depuis `real_clubs.source / source_club_id` et conserve les trois correspondances Wikidata du registre. Le calendrier, le classement, le journal et les historiques joignent les clubs dans leurs requêtes existantes.

| Réponse | Champs |
| --- | --- |
| Catalogue joueur, y compris « Voir la carte » depuis l’effectif ou les packs | `clubLogoId` |
| Cartes de l’effectif, des packs ouverts et des joueurs du direct | `clubLogoId` dans chaque joueur ou carte |
| Saison et prochain match, calendrier mensuel, coup d’envoi du direct sous `fixture` | `homeClubLogoId`, `awayClubLogoId` |
| Résultat officiel rapide ou direct | `homeClubLogoId`, `awayClubLogoId` |
| Classement | `clubLogoId` |
| Tableau de coupe nationale | `GET /api/clubs/me/calendar/national-cup` retourne les matchs créés, classés par tour et emplacement, avec les deux références |
| Bilan de saison et bilans archivés | `leagueWinnerClubLogoId`, `cup.winnerClubLogoId` |
| Historique des buteurs | `player.clubLogoId` |
| Journal et archives | `homeClubLogoId`, `awayClubLogoId` et `playerAtHome` lorsque la clé d’événement désigne un match de la carrière du lecteur. Le côté du joueur utilise son `logoId` personnalisé. |

La reprise du direct résout la référence à la lecture, y compris pour un coup d’envoi sauvegardé avant LOGO-02. Les entrées historiques dépourvues d’une référence de match structurée gardent une référence de logo absente. La lecture ne modifie aucun résultat. La même résolution pourra être utilisée par les futures compétitions.

## Mise à disposition locale

Sous Windows, enregistrer le répertoire dans l’environnement de l’utilisateur. Exécuter ces commandes une fois depuis la racine du dépôt.

```powershell
$logoDirectory = Join-Path (Get-Location) '.coach-club-logos'
[Environment]::SetEnvironmentVariable('COACH_CLUB_LOGOS_DIRECTORY', $logoDirectory, 'User')
$env:COACH_CLUB_LOGOS_DIRECTORY = $logoDirectory
```

`GET /api/club-logos/{id}.png` requiert une session Coach authentifiée. La route renvoie un PNG installé ou un statut 404 pour une image absente, invalide ou un stockage désactivé. L’identifiant se limite à 1–10 chiffres, sans zéro initial. Le fichier doit être ordinaire, dans le répertoire configuré, sans lien ni redirection de chemin. Sa taille et sa signature PNG sont contrôlées avant l’envoi. Le collecteur valide également le décodage complet avant installation. Réserver l’écriture du répertoire au compte qui installe les images. Les fichiers restent hors des ressources empaquetées et de PostgreSQL.

## Affichage dans Coach

Le composant Angular partagé demande `/api/club-logos/{id}.png?size=64` via la même origine que l’API. En l’absence de référence ou en cas d’erreur de chargement, il affiche `/images/club-generic.svg`. Pour le club utilisateur, il conserve le blason personnalisé fourni par `/api/clubs/me` lorsque le contexte identifie le côté du joueur.

Après installation des originaux autorisés, exécuter `python -B scripts/catalog/prepare_club_logo_thumbnails.py` avec la dépendance Pillow verrouillée de ce projet. Le script fonctionne hors ligne, écrit uniquement des variantes de 64 pixels au plus dans `.coach-club-logos/64/` et conserve la transparence et les proportions. Il peut aussi préparer une copie locale dédiée à la recette avec `--directory`. Il conserve seulement les variantes plus légères. La clé interne inclut le SHA-256 du PNG original, ce qui empêche de servir une variante obsolète après remplacement. L’API vérifie toujours la présence de l’original, sert l’original si la variante manque et maintient l’URL originale pour ses autres consommateurs. Les deux réponses restent authentifiées et utilisent `Cache-Control: no-store`. Les variantes d’anciens originaux peuvent être retirées lors de la préparation suivante du répertoire de diffusion.

Les logos s’affichent dans les confrontations, les classements, le tableau de coupe, le direct, les cartes détaillées, les listes de buteurs et les bilans. Le journal conserve la présentation textuelle des anciennes entrées sans référence. Le tableau de coupe est chargé lorsqu’on l’ouvre. Les champs `playerAtHome` et `playerAtAway` identifient le club utilisateur sans dépendre du mois affiché. Si les deux valent `false`, la rencontre oppose deux autres clubs.

Sur une carte joueur, le logo apparaît à droite du poste naturel et représente le club réel du catalogue. Les listes fournissent la référence avec les autres données de carte. Le détail utilise aussi la réponse de catalogue déjà chargée à l’ouverture. Une référence absente ou une image indisponible affiche le blason générique.

Pour la recette locale, comparer un club avec PNG installé et un club dont le PNG est absent dans le tableau de coupe, le direct et les cartes détaillées. Refaire le parcours avec le stockage désactivé pour vérifier les blasons génériques. Les références sont déjà dans les réponses métier. Le backend envoie les PNG avec `Cache-Control: no-store`, ce qui désactive leur mise en cache HTTP persistante par le navigateur.

### Démarrage local pour la recette

Ouvrir un nouveau terminal PowerShell depuis la racine du dépôt après la configuration Windows. Les deux importateurs sont désactivés par défaut et ne s’activent que sur demande explicite.

Si un terminal intégré hérite encore de l’ancien environnement, relancer son application hôte ou recharger la variable depuis le profil Windows avec `$env:COACH_CLUB_LOGOS_DIRECTORY = [Environment]::GetEnvironmentVariable('COACH_CLUB_LOGOS_DIRECTORY', 'User')`.

```powershell
.\scripts\Start-CoachBackend.ps1
```

Dans un second terminal ouvert à la racine, lancer Angular avec le proxy habituel.

```powershell
Set-Location frontend
npm start
```

Ouvrir `http://localhost:4200`, puis consulter une carrière existante. Pour tester le stockage désactivé, arrêter le backend, exécuter `Remove-Item Env:COACH_CLUB_LOGOS_DIRECTORY -ErrorAction SilentlyContinue` dans son terminal et relancer la même commande Maven.
