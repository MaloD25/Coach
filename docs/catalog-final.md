# Catalogue européen 2026-2027

CAT-06 assemble les effectifs CAT-04, les postes CAT-05A.2 et les notes figées lors de CAT-05E. La prévisualisation est créée hors du dépôt et du cache. Les notes sont copiées champ par champ depuis le comparatif approuvé. Le générateur vérifie les 143 corrections du registre et la distribution des raretés.

## Génération locale

Depuis la racine, renseigner `$catalog` avec l’export CAT-04, `$positions` avec le CSV consolidé des postes et `$ratings` avec le fichier `comparatif.csv` du rejeu validé CAT-05E.

```powershell
$cache = Join-Path $env:LOCALAPPDATA 'Coach/catalog-cache'
$out = Join-Path ([IO.Path]::GetTempPath()) "outputs/coach-cat06-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
python -B .\scripts\catalog\build_final_catalog.py --catalog $catalog --positions $positions --ratings $ratings --cache $cache --output $out
```

Le dossier contient cinq fichiers.

| Fichier | Contenu |
| --- | --- |
| `leagues-pilot.tsv` | Championnats et clés externes au format de l’importateur d’organisations |
| `clubs-pilot.tsv` | Clubs et clés de leurs championnats au format de l’importateur d’organisations |
| `players-pilot.tsv` | Joueurs, clubs, postes et notes au format de l’importateur de joueurs |
| `profils-catalogue.tsv` | Identifiant API-Football et clé Coach, nationalité, date de naissance, note, rareté et provenance des postes |
| `rapport.md` | Répartition des joueurs, postes complétés et couverture des effectifs |

Les joueurs déjà publiés gardent leur paire `source / source_player_id`. L’importateur recherche la fiche par cette paire avant de la mettre à jour. La clé Wikidata d’Erling Haaland et la clé API-Football de Rodrygo sont ainsi conservées. Les clubs et championnats du pilote gardent aussi leurs clés. Les nouveaux objets utilisent leurs identifiants API-Football. Les noms publiés sont conservés. Quand un nom d’affichage de la source est mal encodé, le nom complet déjà consolidé en CAT-04 le remplace dans l’export.

Pour les 45 postes manquants, la famille de l’effectif 2026 du club retenu est prioritaire. Viennent ensuite le poste générique de l’affectation CAT-03, celui du profil consolidé et la famille du poste historique. Dans la famille retenue, une saison peut établir un poste avec au moins trois observations, et au moins deux fois le nombre d’observations du deuxième poste lorsque celui-ci existe. Deux saisons probantes qui se contredisent laissent le poste précis incertain. Dans ce cas et en l’absence de poste suffisamment observé, le hachage stable de CAT-05A.2 choisit une position compatible. Le fichier de profils indique la méthode utilisée pour chaque joueur. Les 2 932 postes déjà établis sont repris à l’identique.

## Compatibilité et provenance

- L’importateur de joueurs exige une nationalité non vide. Le TSV d’import écrit `Inconnue` lorsque les sources locales ne fournissent aucune nationalité. Le fichier de profils conserve alors une cellule vide. `Inconnue` représente une absence de donnée.
- Le TSV d’import actuel ne prévoit aucune colonne de date de naissance ni de rareté. La date est conservée dans le fichier de profils lorsqu’elle est disponible. Coach déduit la rareté à partir de la note enregistrée.
- Les trois TSV d’import sont en UTF-8 et utilisent les en-têtes et l’ordre de colonnes des lecteurs Java. Le catalogue ne contient ni statistiques brutes, ni photos, ni logos, ni notes de cartes EA. Les sources exactes des profils restent dans l’export CAT-04 local. Les notes Coach proviennent de CAT-05E, après calibration sur l’échantillon public et revue manuelle. [Méthode de notation](catalog-ratings-preview.md)
- API-Football indique que son service ne concède pas de licence d’utilisation et de publication des données dans les produits des abonnés. Le droit de redistribuer ce catalogue complet n’a pas été établi. La licence CC0 de Wikidata couvre ses données structurées et ne s’étend pas aux données obtenues auprès d’API-Football. Garder les exports et les réponses brutes hors Git et faire confirmer les droits applicables avant toute mise à disposition du catalogue. [Conditions API-Football](https://www.api-football.com/terms) · [Licence des données Wikidata](https://www.wikidata.org/wiki/Wikidata:Copyright)

## Procédure proposée pour CAT-07

1. Confirmer les droits de diffusion du catalogue et valider le traitement de la nationalité manquante. Valider séparément la persistance éventuelle de la date de naissance si elle devient nécessaire.
2. Sauvegarder la base et travailler sur une copie de validation. Relever les identifiants internes des clés historiques des joueurs, clubs et championnats, ainsi que l’état des références d’effectifs, packs, compositions et historiques. Repérer toute fiche existante sans clé ou portant un alias différent avant import.
3. Préparer un artefact local de validation contenant les trois TSV sous les chemins classpath `catalog/*-pilot.tsv`, ou prévoir une entrée explicite hors classpath lors de CAT-07. Avec les runners actuels, importer d’abord les organisations avec `coach.catalog.organizations-import.enabled=true` et l’import des joueurs désactivé. Dans un second lancement, activer `coach.catalog.import.enabled=true` et désactiver l’import des organisations. Les deux opérations ont des transactions distinctes.
4. Sur une copie qui ne contient que le pilote pour ces populations, vérifier 2 ligues et 93 clubs créés, puis 2 926 joueurs créés et 51 mises à jour. Comparer les 2 977 notes et leurs raretés ainsi que les rattachements. Comparer également les identifiants internes mesurés avant l’import et vérifier les références de carrière.
5. Rejouer l’import sur la copie pour vérifier qu’il ne crée aucun doublon. Examiner les compositions, l’ouverture des packs et la création d’un effectif avant toute publication. Utiliser la sauvegarde pour le retour arrière.
