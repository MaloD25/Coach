# Journal dynamique du club

## Lecture

`GET /api/clubs/me/news?limit=20&offset=0` renvoie un tableau JSON. La session authentifiée détermine le club. Aucun identifiant de club n’est requis.

| Champ | Type | Détail |
| --- | --- | --- |
| `id` | chaîne | Identifiant stable de l’article |
| `date` | chaîne | Date de carrière au format ISO `AAAA-MM-JJ` |
| `category` | chaîne | `MATCH`, `PERFORMANCE`, `RECORD`, `TROPHY`, `AWARD`, `RECRUITMENT` ou `FUN` |
| `title` | chaîne | Titre publié |
| `description` | chaîne | Texte publié en français |
| `score` | objet facultatif | `homeTeam` et `awayTeam` sont des chaînes. `homeGoals` et `awayGoals` sont des entiers. Les tirs au but sont mentionnés dans le texte de l’article. |

La date la plus récente apparaît en premier. À date égale, les trophées précèdent les records, puis les autres actualités et enfin les chroniques fictives. Chaque groupe est trié par identifiant décroissant.

- `limit` vaut 20 par défaut et accepte les valeurs de 1 à 100. `offset` vaut 0 par défaut et doit être positif ou nul.
- Pour charger une page supplémentaire, ajouter le nombre d’articles lus à l’offset. Une page plus courte que la limite indique la fin. Une publication entre deux lectures peut déplacer les éléments d’une page à l’autre. En lecture progressive, l’identifiant permet de dédupliquer ces éléments.
- `200 []` signifie que le club ou la page n’a aucun article. `400` signale une pagination invalide. `403` correspond à une requête sans session authentifiée et `404` à un compte sans club.

## Règles de publication

- Chaque match officiellement validé reçoit un article de résultat. Le direct utilise la chronologie enregistrée pour les remontées, les buts tardifs et les expulsions. Un écart de note d’au moins cinq points peut être signalé avec les notes du coup d’envoi ou les forces réellement employées par le simulateur du championnat.
- Les victoires et défaites historiques utilisent le score du match, comme le palmarès statistique du club. Une séance de tirs au but détermine le vainqueur de la coupe et laisse le score du match à égalité pour les statistiques.
- Les seuils de buts, de victoires et de matchs sont comparés à l’historique avant le résultat. Les marges exigent un dépassement strict du précédent record comparable. Un nouveau record de buts cumulés dans un match est publié à partir de six buts. Les séries se comptent depuis le résultat courant jusqu’à la première rupture.
- Les premiers buts et les records individuels portent sur les buts enregistrés. Les anciens joueurs restent dans le classement. Une égalité au sommet ne déclenche aucun article de nouveau meilleur buteur historique.
- Le titre de coupe suit la finale officielle. Le titre de championnat et le bilan suivent la clôture reconnue par le calendrier et le classement officiel. Les succès antérieurs servent à déterminer si un trophée est le premier et si le club renoue avec les titres après au moins deux saisons sans trophée.
- Le joueur du mois est une distinction interne fondée sur les buts inscrits par le club pendant le mois de carrière. Elle requiert au moins deux buts pour le premier du classement. Le meilleur buteur interne de la saison est déterminé à la clôture selon les buts de la saison. Dans les deux cas, le plus petit identifiant de joueur départage les égalités. Le joueur du club de la saison est le buteur ayant marqué lors du plus grand nombre de victoires, avec un minimum de trois. Le nombre total de buts, puis le plus petit identifiant, départagent les égalités. Les deux distinctions de saison sont réunies dans un article si elles reviennent au même joueur.
- Les recrutements sont publiés à la confirmation. Le journal prend la date du dernier match officialisé dans le calendrier de la saison la plus récente, puis la date d’ouverture de la saison si aucun match n’a eu lieu. Avant toute saison, la date retenue est celle du premier calendrier pilote, le 15 août 2026. Un retour s’appuie sur des buts conservés dans l’historique. Un départ reçoit un article lorsque le joueur a marqué au moins dix buts recensés pour le club.
- Une chronique fictive paraît tous les huit matchs de carrière. Les 36 scénarios forment un ordre déterministe sans répétition avant la fin du cycle. Le catalogue sportif propose 114 descriptions complètes. Le choix du texte est déterministe à partir du match, du pack ou de la distinction. La consultation lit les textes stockés.

## Transactions et données manquantes

La publication intervient dans la transaction de validation du match ou de confirmation du pack. La contrainte unique `(club_id, event_key)` rend les écritures idempotentes. Une erreur SQL de publication peut empêcher la validation du match ou la confirmation du pack. L’ensemble de la transaction est alors annulé et la requête peut être retentée.

Un prix global comme le Ballon d’Or exige un historique comparable à l’échelle mondiale. Une révélation de la saison et une évaluation qui reconnaisse les contributions à tous les postes exigent des données supplémentaires, telles que le temps de jeu, les performances défensives et les passes décisives. Les annonces liées à la jeunesse exigent une date de naissance fiable.


## Dette technique à évaluer

- Pagination par offset. Mesurer les doublons visibles pendant la lecture progressive avant d’évaluer un curseur. L’ordre et les paramètres actuels restent le contrat de lecture.
- Coût des lectures historiques sous verrou. Mesurer la durée de validation des matchs et les plans SQL sur des carrières de 1, 25 et 100 saisons avant de choisir une optimisation.
