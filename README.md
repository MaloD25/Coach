# Football Manager

Projet personnel de jeu de gestion de football, développé progressivement de A à Z.

## Objectif pédagogique

Développer mes compétences en conception logicielle, Java, Spring Boot,
Angular, PostgreSQL, tests, Git et déploiement.

Chaque étape doit être comprise et documentée.

## Concept du jeu

Le joueur crée son club et commence avec un effectif de 22 joueurs
tirés au hasard parmi un catalogue de joueurs de première division.

Il compose son équipe, choisit sa tactique, ouvre des packs de joueurs
et participe à des compétitions contre des équipes contrôlées par le jeu.

## Fonctionnalités prévues

- Création et personnalisation du club.
- Effectif initial de 22 joueurs.
- Collection et ouverture de packs.
- Composition d'équipe et choix tactiques.
- Simulation de matchs.
- Calendrier, classement et progression dans une saison.
- Sauvegarde et reprise d'une carrière locale.

Le multijoueur et le marché entre joueurs sont envisagés dans une phase ultérieure.

## Technologies retenues

- Frontend : Angular et TypeScript.
- Backend : Java et Spring Boot.
- Base de données : PostgreSQL.
- Environnement local : Docker Compose.
- Gestion du code : Git et GitHub.

Pour le développement local, installer Docker Desktop avec Docker Compose, Java 25 et Node.js avec npm.

## Organisation du dépôt

- `backend/` : application Java Spring Boot.
- `frontend/` : interface Angular.
- `docs/` : documentation fonctionnelle et technique.

## Démarrage local sous Windows

Depuis la racine d'un clone neuf, copier le modèle, puis renseigner les trois paramètres PostgreSQL dans le fichier local ignoré par Git. Choisir un mot de passe propre à cet environnement. Sur une installation existante, conserver le fichier local et les identifiants déjà utilisés par PostgreSQL.

```powershell
Copy-Item .env.example .env
# Renseigner .env dans un éditeur avant de poursuivre.
docker compose up -d --wait database
.\scripts\Start-CoachBackend.ps1
```

Le lanceur transmet au backend la connexion à `127.0.0.1:5433` pour la base définie dans `.env`. Dans un second terminal à la racine, démarrer Angular avec son proxy local.

```powershell
Set-Location frontend
npm ci
npm start
```

### Catalogue hors ligne

Le jeu fonctionne sans clé API-Football. Les trois TSV pilotes du dépôt ne suffisent pas à recréer les cinq divisions. Consulter [API-01](docs/API-01.md) pour sauvegarder le catalogue local, tester sa restauration sur une base vierge et vérifier les droits avant diffusion.

### Disponibilité de la Ligue des champions

La Ligue des champions est activée par défaut. Elle utilise le catalogue complet des cinq premières divisions. La Ligue Europa est également activée par défaut (`COACH_EUROPA_LEAGUE_ENABLED`).

Pour désactiver la Ligue des champions, définir la variable dans la session PowerShell qui lance le backend, puis démarrer le serveur depuis la racine.

```powershell
$env:COACH_CHAMPIONS_LEAGUE_ENABLED = 'false'
.\scripts\Start-CoachBackend.ps1
```

La propriété Spring `coach.champions-league.enabled` permet également de régler ce paramètre. Pour revenir à l’activation par défaut, arrêter le serveur, exécuter `Remove-Item Env:COACH_CHAMPIONS_LEAGUE_ENABLED` et le redémarrer. Le réglage s’applique à la création des nouvelles saisons. Les compétitions déjà enregistrées sont conservées.

### Format du fichier `.env`

Le lanceur accepte un sous-ensemble de la syntaxe Compose. Utiliser une affectation `NOM=valeur` par ligne et placer les commentaires sur leur propre ligne ou après un espace. Les valeurs simples acceptent les lettres ASCII, les chiffres et les caractères `._@%+=:/-`. Les guillemets doubles acceptent notamment les espaces et `#`, sans interpolation ni échappement. Les apostrophes permettent aussi de conserver `$` littéralement. Utiliser par exemple `POSTGRES_PASSWORD='exemple #$%&!'` pour illustrer le format uniquement. Les antislashs dans les valeurs, les échappements, les interpolations et les valeurs multilignes sont exclus de ce sous-ensemble. Les trois paramètres PostgreSQL doivent être définis une seule fois et contenir une valeur. Le nom de la base doit respecter le format `[A-Za-z0-9_][A-Za-z0-9_-]{0,62}`.

**Limite du démarrage local avec `.env`** — Les mots de passe contenant une séquence de type `${VARIABLE}` sont incompatibles avec ce parcours. Même entourée d'apostrophes dans `.env`, cette séquence est interprétée par Spring comme une référence à une propriété. Les autres caractères spéciaux restent soumis à la syntaxe décrite ci-dessus.

Les variables du shell priment sur `.env` pour l'interpolation Compose. Le lanceur signale un conflit si une variable PostgreSQL héritée diffère du fichier. Garder les surcharges de connexion Spring et Flyway hors de la session utilisée pour le lancement local.

Sur un volume PostgreSQL vide, l'image crée la base et le rôle à partir des variables d'initialisation. Une fois le volume initialisé, modifier `POSTGRES_PASSWORD` dans `.env` ne change pas le mot de passe du rôle enregistré. Conserver les identifiants d'une base existante tant qu'aucune procédure de rotation adaptée n'est prévue. Lors d'une rotation, appliquer le changement dans PostgreSQL, puis synchroniser les paramètres locaux.

### CI et déploiement

Injecter `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD` dans l'environnement du processus Spring Boot. Ces variables sont obligatoires pour le backend. GitHub Actions les fournit déjà pour sa base éphémère. Le déploiement fournit ses propres valeurs via sa configuration de secrets.
