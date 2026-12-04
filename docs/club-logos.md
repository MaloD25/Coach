# Logos des clubs réels

## Identité et stockage

Le TSV CAT-06 des clubs contient la clé catalogue `source / source_club_id`. Pour une clé `api-football`, cette valeur est directement l’identifiant d’équipe. Pour une clé historique Wikidata, le script utilise [le registre des correspondances](../scripts/catalog/organization-identities.csv), qui couvre Manchester City (50), le Bayern (157) et le Real Madrid (541). La clé catalogue permet de retrouver `real_clubs.id` dans chaque base. Cet identifiant interne peut varier selon l’ordre des imports. Les équipes de carrière réelles le référencent déjà via `career_teams.real_club_id`. Les équipes fictives et le club utilisateur utilisent leurs mécanismes actuels.

Les PNG autorisés sont installés dans `.coach-club-logos/` à la racine du dépôt. Ce répertoire est ignoré par Git. Les fichiers s’appellent `<api_football_id>.png` et leurs octets d’origine sont conservés, transparence comprise. En exploitation, préparer un répertoire statique dédié avec les seules images autorisées pour cette diffusion. PostgreSQL conserve uniquement les identités existantes. [Blason générique Coach](../frontend/public/images/club-generic.svg)

## Prévisualisation et installation

Depuis la racine du dépôt, avec Python et l’export CAT-06 local. Le script accepte un TSV ordinaire dans les répertoires déjà autorisés par les outils du catalogue, dont les dossiers temporaires. Pour un autre dossier local approuvé, configurer `COACH_CATALOG_ROOTS` selon les conventions du catalogue.

```powershell
python -m pip install -r scripts/catalog/requirements-logos.txt
$clubs = Join-Path $env:TEMP 'outputs/coach-cat06-final-20261203/clubs-pilot.tsv'
$manifest = Join-Path $env:TEMP 'outputs/coach-logo01-manifest.json'
python -B scripts/catalog/collect_club_logos.py --clubs $clubs | Set-Content -Encoding UTF8 $manifest
```

Le manifeste détaille la clé catalogue, le club, le championnat, l’identifiant API-Football, l’URL, le nom du fichier et son état. Sans autorisation explicite par identifiant, la commande lit uniquement les fichiers locaux. Les statuts incluent `available`, `missing`, `unmapped` et `invalid-local`.

Après vérification des droits, passer un argument `--authorized-id` par club autorisé. Les identifiants ci-dessous illustrent la syntaxe.

```powershell
python -B scripts/catalog/collect_club_logos.py --clubs $clubs --authorized-id 50 --authorized-id 157 --interval 2
```

Le script réutilise les PNG valides, préserve les fichiers existants, refuse les redirections et attend deux secondes par défaut entre les requêtes. Après une réponse HTTP 429, les requêtes restantes sont reportées. Relancer la commande après le délai applicable. Un fichier local invalide doit être déplacé par l’opérateur avant de retenter son installation. Un échec pour un club autorisé produit un code de sortie non nul. L’installation atomique requiert un système de fichiers compatible avec les liens physiques, comme NTFS ou ext4. Utiliser un répertoire de travail dont les accès en écriture sont maîtrisés.

Le CDN média ne nécessite pas de clé et ses requêtes sont soumises à des limites de fréquence distinctes du quota quotidien. L’accès aux fichiers ne confère pas les droits de réutilisation ou de redistribution. Vérifier les autorisations applicables à chaque usage, y compris au moment d’une publication. [Documentation API-Football](https://www.api-football.com/documentation-v3) · [Conditions API-Football](https://www.api-football.com/terms)

## Intégration prévue pour LOGO-02

- Résoudre la clé catalogue en identifiant de logo à partir du registre et de la source directe. Une migration Flyway est évitable tant que ces correspondances restent disponibles. Préparer une résolution groupée à partir des relations existantes.
- Enrichir les DTO des cartes joueurs via `Player.realClub` et les DTO sportifs via les équipes de carrière. Couvrir prochain match, calendrier, classement, coupe, coup d’envoi du direct et résultats. Le journal et les historiques devront utiliser les références structurées lorsqu’elles existent. Pour une entrée historique qui ne contient qu’un nom, utiliser le blason générique. Les futures compétitions pourront réutiliser la même résolution.
- Servir les images installées depuis une configuration locale dédiée ou un stockage statique contrôlé. Prévoir un résolveur Angular partagé qui utilise le blason générique pour les équipes fictives, les références absentes et les échecs de chargement. Le `logoId` personnalisé du club utilisateur conserve son parcours actuel.
