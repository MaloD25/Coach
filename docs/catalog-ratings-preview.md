# Prévisualisation des notes générales

CAT-05C compare trois variantes hors ligne. Le script lit l’export CAT-04, le CSV consolidé des postes, les classements actuels en cache et le TSV publié pour les comparaisons historiques. Il produit un nouveau dossier hors Git contenant le CSV des joueurs et le rapport Markdown. Aucun import n’est effectué.

## Calcul

- **Performance par saison.** Moyenne des notes des blocs saison–club–compétition, pondérée par les minutes de ces blocs. Une note doit être numérique, strictement positive, au plus égale à 10 et associée à des minutes positives. Les notes positives de 2026 inférieures à 5 sont écartées et signalées. C’est une convention provisoire de cette simulation. Les notes zéro et les valeurs manquantes ne participent pas à la moyenne.
- **Poids des saisons.** Pour chaque saison, multiplier son poids de référence (0,60 ou 0,40) par `min(minutes notées / 900, 1)`. Normaliser les poids restants pour combiner les deux saisons. Une saison sans note ne reçoit aucun poids.
- **Petits échantillons.** Pour une performance disponible, rapprocher la moyenne combinée de la médiane des joueurs ayant atteint 900 minutes notées dans au moins une saison. La part individuelle vaut `min(total de minutes notées sur les deux saisons / 900, 1)`. Le CSV conserve les valeurs avant et après cette atténuation. Les joueurs sans note exploitable restent sans note.
- **A.** Interpolation linéaire de la performance sur les 14 points d’ancrage validés. En dehors de leur plage, utiliser le point d’extrémité. Arrondir à l’entier le plus proche, avec les demi-points arrondis vers le haut, et borner entre 0 et 100.
- **B.** Ajouter à la valeur non arrondie de A le bonus de classement. Le ratio est `rang / nombre de clubs`. Les plafonds inclusifs de 10 %, 25 %, 50 % et 75 % donnent 4, 3, 2 et 1 points. Au-delà, le bonus vaut zéro. Multiplier le bonus par `min(minutes 2026 en championnat au club actuel / 900, 1)`. Un classement manquant donne un bonus nul et une alerte.
- **C.** Ajouter à la valeur non arrondie de B la moitié de l’écart entre la moyenne globale et la moyenne de la famille API-Football, calculées sur les valeurs A non arrondies des joueurs ayant une saison fiable. Limiter la correction à ±2 points. Une famille avec moins de 20 joueurs fiables ne reçoit aucune correction.

L’âge n’intervient pas. La rareté découle de la note arrondie, avec les seuils du jeu et sans quota.

## Exécution depuis la racine

```powershell
# $catalog et $positions désignent les exports locaux CAT-04 et CAT-05A.2.
$out = Join-Path ([IO.Path]::GetTempPath()) "coach-cat05c-$([guid]::NewGuid().ToString('N'))"
python -B .\scripts\catalog\preview_overall_ratings.py --catalog $catalog --positions $positions --cache (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache') --output $out
```

`--config` accepte un fichier JSON qui remplace les paramètres indiqués dans la section « Paramètres » de l’export. Par exemple, `{"shrink_small_samples": false}` désactive l’atténuation absolue pour comparer avec la seule pondération des saisons. Les seuils de rareté et les points d’ancrage validés restent définis dans le script.

## Prévisualisation complète et validation manuelle

CAT-05D reprend la variante B avec ses paramètres de référence. Une note publiée est conservée lorsque le joueur n’atteint 900 minutes **notées** dans aucune des deux saisons. Pour les autres joueurs disposant d’une performance exploitable, la note automatique est exactement celle de la variante B.

Pour un joueur sans note API exploitable ni note publiée à conserver, l’estimation part du plus grand total de minutes documentées sur une des deux saisons, toutes compétitions consolidées. Les minutes d’un bloc dont la note a été écartée peuvent servir à mesurer la participation. Le classeur affiche les minutes par saison et laisse la cellule vide si aucune durée n’est disponible.

| Minutes de la saison la mieux documentée | Base de l’estimation |
| --- | ---: |
| Aucune minute positive observée, âge connu de 21 ans ou moins | 58 |
| Aucune minute positive observée, autres profils | 61 |
| 1 à 269 | 64 |
| 270 à 899 | 68 |
| 900 ou plus | 72 |

En présence de minutes positives, la médiane des notes B des joueurs du même championnat actuel et de la même famille API-Football peut ajuster la base. Il faut au moins dix comparables ayant 90 minutes notées dans une saison. L’ajustement vaut `(médiane - 72) / 4`, borné entre −2 et +2. Le quart du bonus de club de B, déjà réduit selon les minutes jouées au club actuel, ajoute au plus un point. La note estimée est arrondie et plafonnée à 78. Les deux provenances estimées permettent de distinguer la présence et l’absence de minutes observées. Les minutes du cache peuvent être partielles.

### Générer la revue

Depuis la racine, avec les exports locaux CAT-04 et CAT-05A.2 dans `$catalog` et `$positions`. Le rendu Excel utilise Node.js avec `@oai/artifact-tool`. L’exemple utilise la distribution locale de Codex.

```powershell
$out = Join-Path ([IO.Path]::GetTempPath()) "outputs/coach-cat05d-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
python -B .\scripts\catalog\finalize_overall_ratings.py preview --catalog $catalog --positions $positions --cache (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache') --output $out --with-review-drafts

$runtime = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/node'
New-Item -ItemType Junction -Path (Join-Path $out 'node_modules') -Target (Join-Path $runtime 'node_modules') | Out-Null
Copy-Item .\scripts\catalog\build_rating_review.mjs $out
& "$runtime/bin/node.exe" "$out/build_rating_review.mjs" $out
```

`--with-review-drafts` préremplit les huit propositions de la première revue. Omettre cette option pour reprendre uniquement les corrections déjà validées. Le registre l’emporte si une proposition et une correction validée portent sur le même joueur.

Les outils acceptent les fichiers de travail depuis le dossier temporaire du système, les dossiers OneDrive indiqués par l’environnement et les répertoires de travail autorisés dans `COACH_CATALOG_ROOTS`. Cette variable contient des chemins absolus séparés par `;` sous Windows ou `:` sous Linux. Pour un emplacement supplémentaire, renseigner un dossier dédié au catalogue, par exemple `$env:COACH_CATALOG_ROOTS = 'D:\Données Coach\Catalogue'`.

Python reconnaît aussi le cache standard `Coach/catalog-cache` dans `LOCALAPPDATA` et les références fournies dans le dépôt. Les lectures du cache restent confinées au cache sélectionné. Les aperçus Python créent un nouveau dossier hors du dépôt et du cache. Le générateur Excel lit `revue.json` dans un sous-dossier de travail autorisé et refuse la génération si l’un des fichiers de sortie existe déjà. Créer un nouveau dossier pour régénérer une revue tout en conservant la copie modifiée.

### Réintégrer les corrections validées

Dans l’onglet **Joueurs**, renseigner la colonne **Correction manuelle** pour les propositions à conserver, effacer les propositions écartées et enregistrer le classeur. La note finale et la rareté se recalculent dans Excel. Conserver les identifiants, les en-têtes et toutes les lignes. Le tri ou le filtrage du tableau est possible.

```powershell
$python = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe'
$workbook = Join-Path $out 'notes-generales-coach.xlsx'
& $python -B .\scripts\catalog\finalize_overall_ratings.py import-overrides --catalog $catalog --workbook $workbook
# Après validation du responsable du projet, et après avoir vérifié les changements affichés
& $python -B .\scripts\catalog\finalize_overall_ratings.py import-overrides --catalog $catalog --workbook $workbook --apply
```

Tout Python équipé d’`openpyxl` convient pour l’import. Le script contrôle la couverture du classeur, les identifiants inconnus ou dupliqués et les notes entières de 0 à 100. Il lit les cellules de correction, ignore les résultats calculés dans Excel et affiche les changements avant leur application explicite. Une cellule vide maintient la correction déjà validée, s’il en existe une. Pour retirer une correction validée, supprimer explicitement sa ligne de [`player-rating-overrides.csv`](../scripts/catalog/player-rating-overrides.csv) puis régénérer. Ce registre est indexé par l’identifiant stable API-Football rapproché dans CAT-03. Les clés et identifiants Coach publiés restent gérés par le rapprochement. Les corrections s’appliquent en priorité lors des régénérations, avec recalcul de la rareté selon les seuils du jeu.

## CAT-05C.2 — Comparaison avec un niveau de référence

EA décrit sa base publique comme les cartes Or, Argent et Bronze de lancement de FC 27. Elle exclut les cartes de campagne, les icônes et les mises à jour de forme en direct. Les conditions EA réservent l’extraction et les autres usages des données de ses services aux autorisations expresses ou aux usages permis par la loi. Aucune licence exploitable pour intégrer la base complète à Coach n’a été identifiée. Le miroir consulté indique que ses données viennent de l’API EA et qu’il s’agit d’un projet non commercial. Il ne démontre aucun droit de concéder la base à Coach. Un accès public ou une mention de licence par un tiers ne suffit pas à établir ce droit. [Base officielle](https://www.ea.com/games/ea-sports-fc/ratings) · [Conditions EA](https://www.ea.com/legal/user-agreement) · [Provenance du miroir](https://github.com/LakshmiKanth11/EA_FC_ANALYSIS#source--legal)

Le relevé ponctuel contient 18 joueurs de calibration et 21 joueurs différents de validation. Les profils ont été choisis pour couvrir des situations différentes, dont l’élite, la rotation et l’absence de note API. Les correspondances ont été sélectionnées manuellement par identité, avec contrôle du club lorsqu’il est cohérent entre les instantanés. Les notes témoins et leurs pages sources sont stockées hors Git. L’échantillon sert à comparer les résultats et à régler des coefficients globaux. Une note FC 27 manquante reste inconnue. Les accords avec cet échantillon de convenance ne mesurent pas la précision sur l’ensemble des joueurs.

### Formule expérimentale

Le niveau de référence autorisé se convertit par interpolation linéaire entre les points donnés de 50 à 100, avec application des valeurs d’extrémité hors de cet intervalle. À pleine fiabilité et hors plafonnement, le résultat est égal à 80 % du niveau converti et 20 % de B. L’ajustement brut vaut `0,20 × (B − référence)`, borné à ±2 points avant atténuation. Sa part appliquée est nulle jusqu’à 90 minutes notées cumulées, croît linéairement de 90 à 900 minutes et vaut 100 % au-delà. Sans B, l’ajustement vaut zéro. L’arrondi à l’entier et les seuils de rareté sont ceux de la prévisualisation précédente.

Sans source individuelle autorisée, la référence contextuelle est une somme pondérée de caractéristiques observables. Le modèle utilise les facteurs suivants.

| Facteur | Calcul |
| --- | --- |
| Expérience | 60 % pour l’âge ramené à une progression entre 17 et 27 ans, 40 % pour les minutes observées sur les deux saisons ramenées à 2 800. |
| Minutes et titularisations | Totaux par saison dans les cinq grands championnats, plafonnés à 2 600 minutes et 28 titularisations en 2025, puis à 1 260 minutes et 14 titularisations en 2026. Pondération 65 % / 35 %. |
| Force des clubs | Points par match reconstitués à partir des résultats domestiques 2025 à partir de 17 matchs, ramenés à l’intervalle 0,75–2,40 points. Combinaison à 70 % / 30 % avec le rang relatif de 2026 lorsque les deux sont disponibles. La force des clubs fréquentés contribue pour 65 % au prorata des minutes, en donnant 1,5 fois plus de poids à celles de 2026. Le club actuel contribue pour 35 %. L’influence tombe à 15 % de la valeur du facteur en l’absence de minutes. |
| Niveau européen | Stade le plus avancé observé dans les listes de matchs disputés mises en cache, de la phase de ligue à la finale. Le stade compte davantage en Ligue des champions qu’en Ligue Europa ou en Ligue Conférence. Les clubs fréquentés contribuent pour 80 % et le club actuel pour 20 %. L’influence augmente avec les titularisations domestiques. |
| Performance par rôle | Écart à la médiane de la variante A des joueurs fiables de la même famille. Contribution atténuée jusqu’à 1 800 minutes notées cumulées et bornée à trois points. Le bonus de rang de B est utilisé uniquement dans l’ajustement final de performance. |

Les coefficients sont ajustés par moindres carrés avec une pénalité qui les rapproche de valeurs initiales et des bornes qui maintiennent des contributions modérées. Un groupe de validation distinct mesure l’écart moyen absolu et la concordance du classement. Le rapport compare également la simulation où le témoin EA sert directement de référence. Cette dernière mesure l’effet de la formule 80/20 autour d’une référence connue.

Les notes historiques continuent de servir de référence sans ajustement en l’absence d’une saison à 900 minutes notées. Le registre de corrections validées est chargé en dernier. Les huit propositions du premier classeur restent dans celui-ci. Le modèle sous-estime certains jeunes montants et certains joueurs dont les performances ou le temps de jeu sont peu renseignés, notamment lorsqu’ils viennent d’un championnat extérieur à l’échantillon. Le cache décrit des périodes et des compétitions précises. Une minute manquante signifie que le signal n’est pas observé dans ce calcul.

### Régénérer la revue distincte

```powershell
# $catalog et $positions désignent les exports locaux CAT-04 et CAT-05A.2.
$out = Join-Path ([IO.Path]::GetTempPath()) "outputs/coach-cat05c2-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
python -B .\scripts\catalog\calibrate_overall_ratings.py --catalog $catalog --positions $positions --cache (Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache') --benchmark $benchmark --output $out
```

`$benchmark` désigne le relevé de comparaison hors Git aux colonnes `id,base_overall,source,split,profile`. Les valeurs de `split` sont `calibration` et `validation`. On peut régénérer les notes à partir du fichier `modele.json` avec `--model`, y compris sans transmettre de notes témoins. Sans modèle ni échantillon, le script utilise les coefficients initiaux. L’option `--licensed-reference` accepte les colonnes `id,base_overall,source` pour des données dont l’usage a été vérifié et autorisé. Les identifiants de ce fichier doivent être distincts des témoins utilisés dans la même exécution.

Le dossier contient un CSV comparatif, un rapport Markdown, les coefficients et les données de revue. Les mêmes commandes de rendu Node.js que pour CAT-05D génèrent le nouveau classeur dans ce dossier. Le lecteur de corrections accepte les deux classeurs.

Dans `comparatif.csv`, `club` contient le nom du club et `club_strength` contient la valeur numérique de la variable de niveau du club utilisée par le modèle.
