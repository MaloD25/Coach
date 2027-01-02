# API-01 — Autonomie du catalogue au 1er janvier 2027

**Aucune collecte indispensable avant le 2 janvier.** Le catalogue en base et les classements locaux permettent de jouer une saison complète sans réseau externe. Besoin estimé de zéro requête. Aucun appel de données, consultation du compte, changement d’abonnement ni frais. Le dernier manifeste local date du 5 décembre et ne prouve aucun quota actuel. Avant une éventuelle actualisation, vérifier les droits et le solde dans le tableau de bord, chiffrer les seules lacunes et obtenir un accord explicite.

Selon les [conditions API-Football, Plans & Payments](https://www.api-football.com/terms), le prépaiement direct revient à l’offre gratuite à échéance. RapidAPI renouvelle mensuellement. Vérifier aujourd’hui le canal de souscription et la résiliation si nécessaire. Le canal effectif reste inconnu.

Branche locale `feature/api-01-autonomie` issue de `main` à `e46d7bb`, dans le worktree voisin `coach-api-01`. QUAL-03 reste en pause dans son répertoire initial. INT-13 hors périmètre.

## Inventaire vérifié

PostgreSQL 17 de développement, lectures seules par agrégats, Flyway V41. Comptages exacts des tables, indépendants des estimations du planificateur.

| Division | Clubs | Joueurs | Taille des effectifs | Minimum de gardiens |
|---|---:|---:|---:|---:|
| Ligue 1 | 18 | 520 | 25–33 | 2 |
| Premier League | 20 | 624 | 26–40 | 2 |
| Bundesliga | 18 | 522 | 25–33 | 2 |
| Serie A | 20 | 644 | 28–41 | 3 |
| La Liga | 20 | 667 | 26–39 | 3 |
| Total | 96 | 2 977 | 25–41 | 2 |

- 2 980 fiches, dont 2 977 rattachées avec clés source distinctes. Les trois autres (identifiants internes 1 à 3) sont sans club ni clé fournisseur. Elles restent intactes. Douze associations de postes secondaires. 340 nationalités marquées « Inconnue ». Les douze postes naturels sont représentés, les notes vont de 64 à 94.
- Les six colonnes individuelles de vitesse, tir, passe, dribble, défense et physique sont vides, comme la table des attributs de gardien. [RealClubRosterRepository](../backend/src/main/java/com/malo/coach/catalog/organization/RealClubRosterRepository.java) lit identité, poste et note. L’équipe doit pouvoir aligner un gardien et dix joueurs de champ. Les résultats et performances sont produits en jeu. Aucun historique à inventer ou à télécharger.
- 630 effectifs adverses figés et 19 546 lignes de joueurs dans les carrières existantes. Minimum observé de 25 joueurs et 2 gardiens par effectif. Ces instantanés appartiennent aux sauvegardes des carrières, hors catalogue réutilisable.
- [Classements initiaux](../backend/src/main/resources/catalog/european-rankings-2025.tsv) de 2025-2026 collectés le 5 décembre 2026, 96 rangs dans cinq divisions. 82 clubs communs avec la saison courante. Les 14 sorties et 14 entrées sont compatibles avec les changements de division. Ne pas attribuer de rang aux promus. Régénération depuis le cache par `export_european_rankings.py` identique après normalisation des fins de ligne. Cas Nantes–Toulouse documenté dans les [règles](business-rules.md).
- Les trois TSV pilotes embarquent seulement 3 ligues, 3 clubs et 51 joueurs. Les CSV d’identités, d’arbitrages et de corrections de `scripts/catalog`, le TSV de base et le CSV du Bayern sont des entrées de préparation. Les [exports CAT-06](catalog-final.md) complets n’ont pas été trouvés dans le dépôt ni sous le dossier local Coach examiné. Les deux CSV locaux concernent Madrid et le Bayern. Ne pas compter sur le seul clone pour initialiser le jeu.
- Sous `%LOCALAPPDATA%\Coach\catalog-cache`, 4 484 JSON syntaxiquement lisibles. Les 4 443 fichiers v1 comprennent 2 608 compositions, 741 profils, 463 requêtes joueur, 329 pages par ligue, 144 statistiques d’équipe, 96 effectifs, 28 listes de matchs, 14 réponses ligue, 10 classements et 10 listes d’équipes. S’y ajoutent 35 manifestes et six autres JSON. Les 96 identifiants d’effectifs correspondent aux clubs actuels. Pas de certification de l’exhaustivité des statistiques brutes.
- 96 PNG locaux dans `.coach-club-logos` du répertoire initial, signatures PNG et correspondance des identifiants contrôlées. Ni photos distantes nécessaires ni logos officiels intégrés à l’archive. Aucun transfert des originaux vers le worktree. L’ancien dump du 5 décembre reste privé, contenu et restaurabilité non vérifiés.

## Dépendances et corrections

Recherche dans les sources, ressources, scripts et workflows du dépôt. Aucun client API-Football ni tâche planifiée de collecte trouvé dans le jeu ou la CI. Les identifiants `api-football` utilisés pour les classements, les participants et les logos sont des clés locales. Le lanceur [Start-CoachBackend](../scripts/Start-CoachBackend.ps1) retire `API_FOOTBALL_KEY` de l’environnement enfant. La clé existe dans le fichier local ignoré du répertoire initial. Ne pas copier ce fichier. Retirer ou révoquer la clé inutilisée après décision du titulaire.

| Usage | Accès |
|---|---|
| Jeu quotidien | Angular appelle Coach. Spring utilise PostgreSQL et les ressources du JAR. Les fichiers graphiques et polices du jeu sont locaux. Les URL de métadonnées et espaces de noms SVG ne déclenchent pas de collecte. |
| Logos | `/api/club-logos/{id}.png` lit le répertoire local facultatif `COACH_CLUB_LOGOS_DIRECTORY`. Sans original, le composant Angular utilise `/images/club-generic.svg`. |
| Collecte facultative | `Get-CatalogSquadCache.ps1` et `Invoke-CatalogCollection.ps1` contactent `v3.football.api-sports.io` avec `API_FOOTBALL_KEY` (session, ou fichier local pour le collecteur principal). Ce dernier gère notamment ligues, équipes, joueurs, statistiques, classements, matchs et compositions. |
| Accès indirects | `Invoke-CatalogEnrichment.ps1` délègue au collecteur. Le mode MatchLineups charge `Invoke-CatalogLineupCollection.ps1`. Les scripts de comparaison, rapprochement, postes, notes et export consomment les fichiers locaux. Les références EA de calibration ne sont pas nécessaires au jeu. |
| Images facultatives | `collect_club_logos.py` peut télécharger depuis `media.api-sports.io/football/teams`. Le redimensionnement est local. Voir [logos](club-logos.md). |
| Import | Les deux runners Spring exigent une activation explicite de `coach.catalog.organizations-import.enabled` puis `coach.catalog.import.enabled`. Les laisser inactifs pour restaurer. Le parcours historique de génération et d’import reste distinct. |

Ajouts limités à la sauvegarde, à la vérification hors ligne, aux tests, à l’exclusion Git des dumps et à la documentation. Correction du README sur l’activation par défaut de la Ligue Europa. Aucun changement de règle, d’API HTTP, de schéma, de migration ou de dépendance applicative.

## Sauvegarde privée et reprise

Archive contrôlée sous `%LOCALAPPDATA%\Coach\backups\api01-a52a9e822578599a`. SHA-256 du dump de 62 124 octets, à conserver séparément pour comparaison.

```text
6a9261d019cd1d08b6ce55412ca5a36a91a9c0668200c261e5f9e0d38c481291
```

[offline_catalog.py](../scripts/catalog/offline_catalog.py) utilise `pg_dump -Fc -a` en lecture seule sur le conteneur local `coach-database-1`. Liste contrôlée par `pg_restore -l` limitée à `leagues`, `real_clubs`, `players`, `player_secondary_positions`, `goalkeeper_attributes` et aux trois séquences d’identité. Le dossier contient également les classements et un manifeste avec empreintes des fichiers, des lignes, états des séquences et version Flyway. Les comptes, sessions, clubs utilisateurs et carrières sont exclus. Les joueurs réels restent identifiables. Sauvegarde locale non chiffrée par le script. Restreindre les accès et prévoir une seconde copie chiffrée sur un support autorisé distinct si les droits le permettent. Ne jamais publier ces fichiers ni les caches.

Depuis la racine API-01 avec Python 3, Java 25, Docker Desktop Linux, dépendances Maven déjà en cache et images locales `postgres:17`, `maven:3.9-eclipse-temurin-25`, `python:3.13-slim`. Aucune clé requise. Pour une nouvelle sauvegarde seulement, vérifier la source locale et exécuter `python -B scripts/catalog/offline_catalog.py --backup`. Chaque sauvegarde crée un nouveau dossier. Pour reprendre celle déjà réalisée, aucune base source n’est requise.

```powershell
Push-Location backend
.\mvnw.cmd -o -DskipTests package
Pop-Location
python -B scripts/catalog/offline_catalog.py --verify api01-a52a9e822578599a
```

Le contrôle exige un seul JAR Coach construit à partir de la révision compatible, les mêmes octets du TSV et une archive locale de confiance. Une somme de contrôle ne garantit pas la provenance. Il démarre PostgreSQL sans réseau extérieur ni port publié. Spring crée le schéma par Flyway puis s’arrête. La restauration transactionnelle préserve les identifiants. Le contrôle compare les cinq tables, les trois séquences et la version, vérifie zéro utilisateur, redémarre le backend et lance [le scénario HTTP](../scripts/catalog/offline_smoke.py). Les conteneurs temporaires sont arrêtés et supprimés à la fin. Le script ne propose aucune cible de restauration existante.

Pour conserver une base reconstruite, préparer séparément une **nouvelle instance vide** PostgreSQL 17, avec rôle dédié et accès restreint. Reprendre le même JAR et les classements vérifiés. Démarrer Spring une fois en pointant exclusivement vers cette nouvelle base, sans surcharge Flyway ni import, vérifier V41 et l’absence de données métier, puis arrêter Spring. Exemple avec les outils PostgreSQL 17 et un service libpq local `coach_reprise_vierge` préconfiguré et contrôlé, distinct de la base de développement. Ne jamais utiliser un dump non fiable.

```powershell
$archive = Join-Path $env:LOCALAPPDATA 'Coach/backups/api01-a52a9e822578599a/catalog.dump'
Get-FileHash -Algorithm SHA256 $archive
pg_restore --list $archive
psql -X -d 'service=coach_reprise_vierge' -c 'SELECT current_database(), inet_server_addr(), inet_server_port(), current_user'
```

Après comparaison de l’empreinte, de la liste des objets et de la destination, effectuer la restauration sur cette seule instance.

```powershell
pg_restore --single-transaction --exit-on-error --no-owner --no-acl --dbname='service=coach_reprise_vierge' $archive
if ($LASTEXITCODE -ne 0) { throw 'Échec de la restauration' }
psql -X -d 'service=coach_reprise_vierge' -c 'SELECT (SELECT count(*) FROM leagues), (SELECT count(*) FROM real_clubs), (SELECT count(*) FROM players), (SELECT count(*) FROM users)'
```

Attendu `5 | 96 | 2980 | 0`. Contrôler aussi les clés et rattachements avec [le SQL de vérification](../scripts/catalog/postgres_catalog_rows.sql) en conservant les résultats privés. Redémarrer Spring sur la nouvelle cible. La variante persistante est documentée, seule la variante jetable a été exécutée.

## Résultats et limites

- JAR de recette construit par Maven hors ligne, Java 25 et Spring Boot 4.1.3. Deux parcours complets réussis avec PostgreSQL, backend et client HTTP dans le même espace réseau Docker sans sortie (`--network=none`), sans clé, ni cache ni répertoire de logos monté. Démarrage avant et après restauration, inscription 201, connexion 200, club français 201, carrière avec C1 201, ouverture 200. Respectivement 44 et 42 matchs du club, tours neutres inclus dans la progression, championnat, coupe nationale, compétitions européennes, championnats étrangers, Ballon d’Or disponible (200), saison suivante 201. Résultat final dans les deux cas, un compte synthétique, 22 joueurs, 95 effectifs adverses, cinq cartes. Les scores et le nombre de matchs dépendent des éliminations.
- Premier essai interrompu après le pack par une hypothèse incorrecte du contrôle, qui attendait 96 instantanés au démarrage. Il y en avait 50. Les championnats étrangers sont différés et le club utilisateur remplace un club réel. Le contrôle final exige les 95 adversaires après la saison. Aucun changement métier.
- Test ciblé Maven `-o -Dtest=AuthSecurityTest,ClubControllerTest,PackAvailabilityIntegrationTest,PackRecruitmentTest,RealOpponentSimulationIntegrationTest,ChampionsLeagueCareerIntegrationTest,EuropaLeagueCareerIntegrationTest,FullSeasonEuropeanIntegrationTest,InternationalBallonOrTest,BallonOrCompetitionPathsTest,NationalCupMatchResolverTest,ClubLogoControllerTest,InitialEuropeanRankingsTest,StarterSquadDrawTest test`. 93 réussites, zéro échec, un test de liens symboliques ignoré faute de permission Windows. Bases Testcontainers, clé retirée, résolution Java limitée à localhost et proxy HTTP(S) local fermé. Les scénarios ciblés couvrent aussi la participation du club en C2.
- `python -B -m unittest discover -s scripts/catalog -p test_offline_catalog.py` valide quatre tests, dont sélection des objets, intégrité, concurrence, chemins et nettoyage. `npm.cmd test -- --watch=false --include=src/app/shared/components/club-logo/club-logo.spec.ts` depuis le frontend initial avec les dépendances installées, composant et tests inchangés entre les branches. Quatre réussites après relance hors du bac à sable qui empêchait Angular de lire ses dépendances. Tests DOM avec erreur simulée, aucune recette visuelle en navigateur ni validation juridique des originaux.
- Suites exhaustives, builds finaux, GitHub Actions et SonarQube non exécutés. Aucun changement applicatif. La procédure de sauvegarde ne couvre pas une perte des carrières. Aucun compte réel restauré.

- Contrôle avant publication avec `python -B -m unittest discover -s scripts/catalog -p "test_offline*.py"`. 16 tests réussis, dont 12 nouveaux contrôles avec réponses Docker et HTTP simulées. Vérifications de lecture seule, transaction de restauration, arrêt des conteneurs, divergences de schéma, de données et de comptes, renouvellement du jeton transmis, progression bornée, trophée et nouvelle saison. Coverage.py mesure 87 % sur offline_catalog.py et 98 % sur offline_smoke.py (lignes et branches). Ces simulations ne réexécutent pas la restauration réelle. Résultats SonarCloud à confirmer.

## PR 74 — Contrôle des routes HTTP du scénario isolé

Sur a60f710, le [workflow 269](https://github.com/MaloD25/Coach/actions/runs/53295960266) a validé les trois jobs de tests. Le [job SonarCloud](https://github.com/MaloD25/Coach/actions/runs/53295960266/job/165055503327) signale un Quality Gate en échec. La note C et les deux alertes Medium proviennent du relevé privé de la PR.

- Ancienne ligne 41 de offline_smoke.py, le GET de progression interpolait seasonId lu dans une réponse JSON. Un texte pouvait modifier le chemin ou sa requête.
- Ancienne ligne 18, le POST acceptait un chemin libre. Les réponses du calendrier fournissaient seasonId, matchId, competitionId et round. L’origine initiale restait fixe, mais le chemin et les paramètres pouvaient changer. Le client suivait aussi les redirections HTTP. Le réseau isolé réduit l’exposition et ne dispense pas de contrôler les destinations.

Les GET gardent des chemins fixes avec un seul identifiant validé pour la progression. Les POST utilisent une énumération fermée et vérifient le nombre d’arguments avant toute lecture CSRF. Les identifiants sont des entiers JSON strictement positifs bornés par Long.MAX_VALUE et les tours par Integer.MAX_VALUE, conformément à SportingSeasonProgressService.Boundary et aux contraintes round_no des migrations V16 et V33. Les booléens, chaînes et flottants sont refusés. Le client conserve la boucle locale sur le port 8080, le préfixe /api/, les cookies, les délais et la désactivation des proxys. Le [gestionnaire de redirections urllib](https://docs.python.org/3.13/library/urllib.request.html#urllib.request.HTTPRedirectHandler.redirect_request) refuse tout suivi, même local.

Depuis la racine API-01, exécuter `python -B -m unittest discover -s scripts/catalog -p "test_offline*.py"`. Après correction, 21 tests réussis sous Windows avec Python 3.15. Couverture locale de offline_smoke.py par coverage.py de 74/74 lignes et 24/24 branches, offline_catalog.py à 87 %. Les tests utilisent des transports simulés. Pour GET et POST, les codes 301, 302, 303, 307 et 308 sont testés vers un autre chemin, un autre port et une origine HTTPS distincte. Aucune seconde requête dans ces 30 cas. Les 65 matchs du test de limite utilisent désormais les identifiants 1 à 65. Aucun Docker, backend réel ou fournisseur externe appelé pour cette correction. Reste à vérifier le scanner sur le nouveau commit et la CI Linux Python 3.13.

Les 168 messages UTF-8 du capteur Azure Resource Manager concernent 120 PNG, 23 WebP, 23 WOFF2, un JPG et un ICO. Aucun fichier Python concerné. Le capteur PL/SQL signale l’absence du [dictionnaire Oracle](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/languages/pl-sql) pour S3641, S3921, S3651 et S3618. Coach utilise PostgreSQL. Ces deux avertissements restent documentés sans exclusion ni changement de règle.

## Droits et conditions avant diffusion

Les [conditions officielles API-Football](https://www.api-football.com/terms) consultées le 1er janvier 2027 évoquent les applications et jeux fantasy, interdisent la revente directe sans autorisation et excluent toute licence générale de publication. Les clauses consultées ne tranchent pas explicitement la durée de conservation des extractions après le forfait payant. Le passage au gratuit ne résout pas ce point. Demander une confirmation écrite pour les caches bruts, la sauvegarde, les données dérivées et leur exploitation après échéance. Conserver les preuves, définir une durée de conservation et limiter l’accès en attendant. Aucun envoi effectué.

| Ressource | Décision avant déploiement |
|---|---|
| Données sportives et classements | Vérifier les droits du fournisseur, des ligues, fédérations et organisateurs pour les territoires, la diffusion et la monétisation envisagés. Documenter aussi les sources de calibration et les données dérivées. |
| Identités et images de joueurs | Les noms sont des [données personnelles selon la CNIL](https://www.cnil.fr/fr/definition/donnee-personnelle). Examiner la base de traitement, l’information, la durée de conservation et les droits des personnes. Pour les portraits, vérifier les droits du photographe et les autorisations relatives à l’image. Garder les cartes sans portrait à défaut. |
| Logos et marques | Le fournisseur les décrit comme des références d’identification et ne détient pas les droits. Vérifier séparément les dessins, noms, marques, compétitions et usages promotionnels auprès des titulaires. Ne pas monter les originaux en diffusion sans accord. Tester le blason générique local. |
| Alternative fictive | Si les autorisations manquent, préparer un catalogue indépendant de 5 divisions et 96 clubs fictifs, avec effectifs jouables, postes et notes propres, classements fictifs cohérents et graphismes originaux. Adapter les correspondances fixes de FullSeasonParticipants et InitialEuropeanRankings dans un lot distinct. Ne pas réécrire les anciennes carrières. Cette alternative reste à produire et valider. |

Avant diffusion, examiner aussi les TSV et CSV déjà suivis dans Git, restreindre les sauvegardes, vérifier les ressources sur les pages réelles et valider les contrôles de qualité distants. L’autonomie technique est établie sur la version testée. Les droits de diffusion restent ouverts.
