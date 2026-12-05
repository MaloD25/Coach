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

## CAT-07A — Contrôles de l’import PostgreSQL

La copie de validation utilise un autre conteneur PostgreSQL 17, un autre nom de base et un port local attribué par Docker. Le conteneur Compose habituel reste la source de la sauvegarde. Le format personnalisé de `pg_dump` s’est prêté à une restauration transactionnelle avec `pg_restore --exit-on-error --single-transaction --no-owner --no-acl`. Les fichiers de sauvegarde et de contrôle restent locaux.

[postgres_snapshot.sql](../scripts/catalog/postgres_snapshot.sql) relève les volumes, les empreintes des lignes et l’historique Flyway dans une transaction de lecture seule. [postgres_catalog_rows.sql](../scripts/catalog/postgres_catalog_rows.sql) exporte les clés et valeurs du catalogue et cherche les références orphelines déclarées par les clés étrangères. Pour chaque export, utiliser `psql -X -qAt -F` avec une tabulation comme séparateur, ainsi que `-v ON_ERROR_STOP=1`. Écrire les fichiers en UTF-8.

Conserver `developpement-avant.tsv`, `restauration.tsv`, `premier-import.tsv`, `second-import.tsv` et `developpement-apres.tsv` pour les empreintes. Collecter aussi `catalogue-restauration.tsv`, `catalogue-premier-import.tsv` et `catalogue-second-import.tsv` avec le second script SQL. La vérification compare les notes par clé source, les identifiants internes, les dossiers utilisateurs et les deux passages. Elle compte séparément les joueurs hors périmètre qui étaient déjà présents.

```powershell
python -B .\scripts\catalog\verify_postgres_catalog.py --evidence $evidence --exports $exports
```

### Commandes proposées pour un futur import en développement

À exécuter lors d’une étape autorisée distincte, après sauvegarde et répétition sur la copie. Préparer `$exports` avec les TSV locaux validés et `$jar` avec le chemin du JAR Spring Boot construit à partir de la révision voulue. L’entrée par classpath permet de réutiliser les deux importateurs.

Dans une session PowerShell dédiée, injecter les trois paramètres Spring décrits dans le [README](../README.md#ci-et-déploiement). Vérifier que l’URL, la base et le rôle correspondent à la cible autorisée pour cet import. Garder la session exempte de surcharges de connexion Flyway, de configuration Spring supplémentaire et de `SPRING_APPLICATION_JSON`. Pour une saisie interactive, le bloc ci-dessous conserve le mot de passe dans l’environnement de la session et des processus Java lancés, sans l’afficher ni l’ajouter aux arguments. Fermer la session après l’import.

```powershell
$env:SPRING_DATASOURCE_URL = Read-Host 'URL JDBC de la base autorisee pour cet import'
$env:SPRING_DATASOURCE_USERNAME = Read-Host 'Role PostgreSQL autorise'
$password = Read-Host 'Mot de passe PostgreSQL' -AsSecureString
try {
    $env:SPRING_DATASOURCE_PASSWORD = [PSCredential]::new(
        $env:SPRING_DATASOURCE_USERNAME, $password).GetNetworkCredential().Password
} finally {
    $password.Dispose()
    Remove-Variable password
}
```

```powershell
$importHome = Join-Path ([IO.Path]::GetTempPath()) "coach-catalog-import-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force "$importHome/overlay/catalog" | Out-Null
foreach ($file in 'leagues-pilot.tsv', 'clubs-pilot.tsv', 'players-pilot.tsv') {
    Copy-Item -LiteralPath (Join-Path $exports $file) -Destination "$importHome/overlay/catalog"
}
Push-Location $importHome
try {
    & jar xf $jar BOOT-INF/classes BOOT-INF/lib
    if ($LASTEXITCODE) { throw 'Extraction du JAR impossible' }
    @'
import com.malo.coach.CoachBackendApplication;
import org.springframework.boot.SpringApplication;

class RunCatalog {
    public static void main(String[] args) {
        try (var context = SpringApplication.run(CoachBackendApplication.class, args)) {
            System.out.println("CATALOG_RUN_COMPLETE");
        }
    }
}
'@ | Set-Content -LiteralPath './RunCatalog.java' -Encoding ASCII
    $cp = "overlay;BOOT-INF/classes;BOOT-INF/lib/*"
    & javac -encoding UTF-8 -cp $cp RunCatalog.java
    if ($LASTEXITCODE) { throw 'Compilation du lanceur impossible' }
    $common = @('--server.address=127.0.0.1', '--server.port=0',
      '--spring.flyway.clean-disabled=true',
      '--spring.flyway.validate-on-migrate=true', '--spring.jpa.hibernate.ddl-auto=validate')
    & java -cp ".;$cp" RunCatalog @common '--coach.catalog.organizations-import.enabled=true' '--coach.catalog.import.enabled=false'
    if ($LASTEXITCODE) { throw 'Import des organisations interrompu' }
    & java -cp ".;$cp" RunCatalog @common '--coach.catalog.organizations-import.enabled=false' '--coach.catalog.import.enabled=true'
    if ($LASTEXITCODE) { throw 'Import des joueurs interrompu' }
} finally {
    Pop-Location
}
```
