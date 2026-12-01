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

La date la plus récente apparaît en premier. À date égale, les trophées précèdent les records, puis les distinctions, les autres actualités et enfin les chroniques fictives. Chaque groupe est trié par identifiant décroissant.

- `limit` vaut 20 par défaut et accepte les valeurs de 1 à 100. `offset` vaut 0 par défaut et doit être positif ou nul.
- Pour charger une page supplémentaire, ajouter le nombre d’articles lus à l’offset. Une page plus courte que la limite indique la fin. Une publication entre deux lectures peut déplacer les éléments d’une page à l’autre. En lecture progressive, l’identifiant permet de dédupliquer ces éléments.
- `200 []` signifie que le club ou la page n’a aucun article. `400` signale une pagination invalide. `403` correspond à une requête sans session authentifiée et `404` à un compte sans club.

## Consultation dans Vie du club

Le journal utilise les trois premières actualités de la page initiale de 20 articles. Les archives réutilisent cette page et demandent les suivantes à la demande. L’offset avance du nombre de lignes reçues, y compris les doublons, tandis que seuls les nouveaux identifiants sont ajoutés à l’affichage. La première version reçue d’un article est conservée.

La pagination ne garantit pas un instantané. Une publication entre deux lectures peut déplacer les résultats. Un retour sur Vie du club recharge la première page et permet de retrouver les nouvelles actualités.

L’aperçu réserve des lignes de grille à la date, au score éventuel et aux deux actualités secondaires. Le titre reste sur deux ou trois lignes selon la place disponible. Le bloc de description arrondit sa hauteur à un nombre de lignes entières et utilise des points de suspension lorsque le texte déborde. Les navigateurs sans division CSS de longueurs utilisent des paliers conservateurs. Les archives affichent le texte complet.


## Règles de publication

- Chaque match officiellement validé reçoit un article de résultat. Le direct utilise la chronologie enregistrée pour les remontées, les buts tardifs et les expulsions. Un écart de note d’au moins cinq points peut être signalé avec les notes du coup d’envoi ou les forces réellement employées par le simulateur du championnat.
- Les victoires et défaites historiques utilisent le score du match, comme le palmarès statistique du club. Une séance de tirs au but détermine le vainqueur de la coupe et laisse le score du match à égalité pour les statistiques.
- Les seuils de buts, de victoires et de matchs sont comparés à l’historique avant le résultat. Les marges exigent un dépassement strict du précédent record comparable. Un nouveau record de buts cumulés dans un match est publié à partir de six buts. Les séries se comptent depuis le résultat courant jusqu’à la première rupture.
- Les premiers buts et les records individuels portent sur les buts enregistrés. Les anciens joueurs restent dans le classement. Une égalité au sommet ne déclenche aucun article de nouveau meilleur buteur historique.
- Le titre de coupe suit la finale officielle. Le titre de championnat et le bilan suivent la clôture reconnue par le calendrier et le classement officiel. Les succès antérieurs servent à déterminer si un trophée est le premier et si le club renoue avec les titres après au moins deux saisons sans trophée.
- Le joueur du mois est une distinction interne fondée sur les buts inscrits par le club pendant le mois de carrière. Elle requiert au moins deux buts pour le premier du classement. Le meilleur buteur interne de la saison est déterminé à la clôture selon les buts de la saison. Dans les deux cas, le plus petit identifiant de joueur départage les égalités. Le joueur du club de la saison est le buteur ayant marqué lors du plus grand nombre de victoires, avec un minimum de trois. Le nombre total de buts, puis le plus petit identifiant, départagent les égalités. Les deux distinctions de saison sont réunies dans un article si elles reviennent au même joueur.
- Les recrutements sont publiés à la confirmation. Le journal prend la date du dernier match officialisé dans le calendrier de la saison la plus récente, puis la date d’ouverture de la saison si aucun match n’a eu lieu. Avant toute saison, la date retenue est celle du premier calendrier pilote, le 15 août 2026. Un retour s’appuie sur des buts conservés dans l’historique. Un départ reçoit un article lorsque le joueur a marqué au moins dix buts recensés pour le club.
- Une chronique fictive paraît tous les huit matchs de carrière. Les 80 scénarios génériques forment un ordre déterministe. Six scénarios contextuels peuvent prendre leur place après au moins six défaites de suite, au moins cinq victoires de suite ou une victoire d’au moins trois buts d’écart avec quatre buts inscrits. Les titres des 80 dernières chroniques sont écartés tant qu’il reste un scénario disponible. Chaque titre identifie le club ou l’adversaire concerné. Dans trois anecdotes légères, le nom vient d’un joueur adverse présent dans le relevé V25 du match. Si le relevé manque, le personnage reste anonyme. Les récits compromettants utilisent des personnages anonymes. Le journal et les archives affichent la rubrique « Les dessous du vestiaire » avec la mention « Satire » via la catégorie FUN. Le catalogue comprend 129 modèles sportifs et 86 scénarios satiriques. Le choix du texte est déterministe à partir du match, du pack ou de la distinction. La consultation lit les textes stockés.

## Transactions et données manquantes

La publication intervient dans la transaction de validation du match ou de confirmation du pack. La contrainte unique `(club_id, event_key)` rend les écritures idempotentes. Une erreur SQL de publication peut empêcher la validation du match ou la confirmation du pack. L’ensemble de la transaction est alors annulé et la requête peut être retentée.

Les statistiques des adversaires et le Ballon d’Or de Coach portent sur le championnat pilote et la coupe nationale suivis par la carrière. Les classements individuels utilisent les données produites après la migration V25. Les annonces liées à la jeunesse exigent une date de naissance fiable.


## Statistiques de la carrière et récompenses

V25 ajoute `career_match_coverage`, `career_match_performances` et `career_player_awards`. Un relevé de match est identifié par la rencontre. Chaque ligne de performance est identifiée par la rencontre, l’équipe de la saison et le numéro du joueur. Elle conserve son nom, son poste, ses minutes, ses buts et, en direct, ses arrêts. Le numéro du joueur du club vient du catalogue. Pour un adversaire pilote, le numéro correspond à sa place dans l’effectif déterministe de l’équipe. Le club de la carrière, l’équipe pilote et ce numéro forment son identité logique d’une saison à l’autre. En direct, on traduit les identifiants du coup d’envoi à l’aide de l’ordre de l’effectif du snapshot. La stabilité des identifiants adverses dépend de cet ordre et des règles de génération. Toute évolution de ces règles doit préserver la correspondance avec les numéros déjà enregistrés.

- **Simulation rapide.** Les scores conservent leurs règles actuelles, y compris en coupe. Les buts sont répartis parmi les titulaires via l’allocateur existant, pondéré par le poste et la note. Les titulaires se voient attribuer 90 minutes car le modèle rapide joue sans remplacements. Les arrêts rapides sont inconnus.
- **Direct.** Le relevé utilise les événements de chaque équipe. Les minutes résultent des titulaires, des entrées, des sorties et des expulsions. La séance de tirs au but départage les équipes en coupe et ne contribue pas au relevé des buts.
- **Intégrité.** La finalisation du direct prend le coup d’envoi et l’état terminé du moteur. Elle écrit le score, le relevé et le journal dans la transaction de la session sous le verrou du club. L’unicité du match protège son relevé et la somme des buts de chaque côté couvert doit égaler le score officiel. V26 vérifie les relevés existants puis refuse toute nouvelle ligne ou réaffectation à une équipe étrangère à la rencontre. Les écritures dans l’ancienne table V22 concernent toujours les seuls buteurs du club. Les tableaux historiques existants utilisent cette table.
- **Compatibilité.** Les anciens scores demeurent consultables. Une rencontre antérieure à V25 sans relevé compte comme non couverte pour les récompenses. Quand les règles permettent de valider un match malgré un effectif incomplet, les performances de l’équipe connue sont conservées et la couverture reste partielle. Cela inclut la reprise d’une coupe rapide sans onze exploitable si le club ne marque pas. Aucun article ancien ni aucune récompense passée ne sont inventés.

### Indice de performance

Le classement agrège les lignes par équipe de la saison et numéro de joueur. Il calcule les points avec le poste enregistré lors de chaque match. Le nom et le poste affichés proviennent de la ligne la plus récente de la période, départagée par l’identifiant de rencontre si plusieurs rencontres partagent la même date. Les récompenses déjà enregistrées conservent leurs données d’origine.

Chaque match rapporte les points suivants. Le nombre de buts pris en compte par l’indice est plafonné à trois par match. Le classement du meilleur buteur retient tous les buts.

| Poste de la carte | Points par but | Match sans but encaissé avec au moins 60 minutes |
| --- | ---: | ---: |
| Gardien | 8 | 5 |
| Défenseur | 6 | 4 |
| Milieu | 5 | 2 |
| Attaquant | 4 | 0 |

Au bout de 60 minutes jouées, le joueur reçoit aussi deux points si son équipe gagne au score ou un point si le match se termine à égalité au score. Les tirs au but ne modifient pas ces points. Cette composante et le bonus défensif récompensent des contributions observables dans les deux modes. Les arrêts observés du direct sont conservés sans entrer dans la formule commune. Les passes décisives, les duels et la défense individuelle hors score ne sont pas simulés. Le classement vise une comparaison entre postes à partir de ces données, avec une limite pour les performances défensives lors d’un match où l’équipe encaisse.

- **Joueur du mois du championnat.** Tous les matchs de championnat du mois doivent être officiels et entièrement couverts. Le candidat doit avoir au moins une apparition et 60 minutes cumulées. Le prix est daté du dernier match de championnat du mois.
- **Joueur de la saison du championnat.** Tous les matchs de championnat doivent être officiels et entièrement couverts. Deux apparitions et 120 minutes cumulées sont nécessaires. Le meilleur buteur est une autre distinction, classée sur les buts sans plafond. La dernière journée fournit la date des deux distinctions et du bilan du championnat, même si la coupe reste à disputer.
- **Ballon d’Or de Coach.** Attribué lors de la création de la saison suivante, sur l’ensemble des matchs officiels et entièrement couverts de la précédente. Deux apparitions et 120 minutes cumulées sont nécessaires. La finale de la coupe compte double dans l’indice. Un joueur ayant participé à la compétition de son équipe championne reçoit quatre points pour le titre de ligue ou cinq pour la coupe. Le journal annonce le gagnant et le podium de la carrière à la date d’ouverture de la nouvelle saison.
- **Égalités.** À indice égal, on départage par les minutes puis les apparitions, en ordre décroissant. Les identifiants d’équipe et de joueur croissants terminent le départage. Le meilleur buteur applique les mêmes critères à égalité de buts. L’unicité de la saison, du périmètre, de la distinction et de la période fige le lauréat.

Les articles de récompense mettent en avant les buts des attaquants, les matchs sans encaisser et les éventuels buts des défenseurs, ainsi que les arrêts observés en direct des gardiens quand ils sont disponibles. La notation et le classement restent dans le moteur d’attribution. L’article indique les raisons sportives de la distinction et le podium du Ballon d’Or.

Le récit des matchs en direct choisit les faits les plus marquants. Les noms viennent de l’effectif du bon côté du coup d’envoi. Une remontée et un but décisif à la même minute ne produisent qu’une seule mention de cette minute dans le texte. Les autres résultats reposent sur le score, le lieu et l’issue du départage ou de la compétition lorsqu’elle est établie.

Les articles adverses sélectionnent au plus une performance par rencontre. Ils privilégient les triplés et plus, les doublés de finale, certains premiers buts recensés, les caps de dix buts en championnat, les séries de cinq ou dix matchs avec un but et certaines séries de la défense ou du collectif. Les séries se mesurent sur les rencontres de l’équipe. Un match sans preuve d’un but ajouté à la série l’interrompt. L’ordre de lecture place les trophées et records en tête, puis les distinctions avant les publications ordinaires de la même date.

### Exemples générés

Échantillon produit par les générateurs avec des faits de test déterministes. Les exemples de récompenses représentent des carrières distinctes.

**Match · Une victoire qui fait du bien**

Coach FC a le dernier mot face au FC Valmont et l’emporte 2-1 devant son public.

**Match · Un zéro partout**

Aucun but entre Coach FC et FC Valmont, à égalité 0-0.

**Match · Les filets ont tremblé**

6 buts inscrits dans ce duel entre Coach FC et FC Valmont (3-3). La rencontre se termine sur un match nul.

**Match · Une lourde défaite pour le club**

FC Valmont emporte le duel avec une large marge. Pour Coach FC, le tableau affiche 0-4.

**Match · À dix, Coach FC renverse FC Valmont à la 90e minute**

Réduit à dix après l’expulsion de Malo Garnier à la 62e minute et mené au score, Coach FC s’impose 3–2 devant son public face au FC Valmont grâce au but de la victoire signé par Louis Leroy à la 90e minute.

**Match · Coach FC égalise sur le fil**

Mené de 2 buts, Coach FC revient à hauteur du FC Valmont (2–2) grâce à un but égalisateur signé par Jules Perrin à la 89e minute.

**Performance · Louis Leroy frappe à deux reprises**

Dans son duel contre le FC Valmont, Louis Leroy trouve deux fois les filets et s’offre un doublé.

**Performance · Louis Leroy en inscrit quatre !**

Louis Leroy inscrit quatre buts face au FC Valmont.

**Recrutement · Une STAR rejoint l’effectif**

Le club a confirmé l’arrivée de Léo Moreau, défenseur central et recrue de rang STAR.

**Recrutement · Jules Perrin retrouve le club**

Jules Perrin fait son retour. Le club récupère le gardien avec qui il a déjà fait un bout de chemin.

**Record · La barre des 100 buts franchie !**

La barre des 100 buts est franchie par Coach FC. Le club totalise 101 réalisations depuis sa création.

**Record · 25 victoires au compteur**

Coach FC a atteint les 25 victoires depuis sa création. Le compteur affiche désormais 25 succès.

**Record · Mais qui arrêtera Coach FC ?**

De match en match, Coach FC a porté sa série à 5 victoires consécutives.

**Trophée · Coach FC soulève la coupe nationale**

La campagne de Coach FC s’achève avec le trophée de la coupe nationale. C’est le premier trophée de l’histoire du club.

**Distinction · Louis Leroy, le patron d’octobre**

Louis Leroy est élu joueur du mois du championnat en octobre. Sous les couleurs du FC Valmont, l’avant-centre a signé 6 buts en 5 apparitions.

**Distinction · Léo Moreau prend la lumière en septembre**

En septembre, le titre de joueur du mois revient à Léo Moreau. Avec 3 matchs sans encaisser et 2 buts en 4 apparitions, le défenseur central de l’AC Rivière a laissé son empreinte sur le championnat.

**Distinction · Jules Perrin, le patron d’août**

Le championnat distingue Jules Perrin en août. Avec 2 matchs sans encaisser et 9 arrêts en direct, le gardien de l’Union Nord s’adjuge le prix.

**Distinction · Louis Leroy élu joueur de la saison**

Le titre de joueur de la saison revient à Louis Leroy. Sous les couleurs du FC Valmont, l’avant-centre a bouclé le championnat avec 17 buts en 14 apparitions.

**Distinction · Le championnat a choisi Léo Moreau**

Avec 8 matchs sans encaisser et 3 buts en 13 apparitions, Léo Moreau est élu joueur de la saison du championnat. Le prix distingue le défenseur central de l’AC Rivière.

**Distinction · Louis Leroy termine meilleur buteur du championnat**

Louis Leroy boucle le championnat avec 17 buts en 14 apparitions sous les couleurs du FC Valmont.

**Distinction · Ballon d’Or de Coach, le sacre de Louis Leroy**

Le Ballon d’Or de Coach de la saison 2030/2031 revient à Louis Leroy. Le prix distingue l’avant-centre du FC Valmont pour 25 buts en 20 apparitions toutes compétitions confondues. Son parcours en coupe nationale lui a notamment valu 8 buts en 6 apparitions. Podium — 1. Louis Leroy (FC Valmont) · 2. Hugo Perrin (AS Lormont) · 3. Léo Garnier (Stade Belval).

**Distinction · Ballon d’Or de Coach, le sacre de Jules Perrin**

Avec 11 matchs sans encaisser et 12 arrêts en direct, Jules Perrin décroche le Ballon d’Or de Coach pour la saison 2030/2031. La remise du trophée à le gardien de l’Union Nord ouvre le nouvel exercice. Podium — 1. Jules Perrin (Union Nord) · 2. Hugo Perrin (AS Lormont) · 3. Léo Garnier (Stade Belval).

**Satire · Coach FC — Le groupe famille a voté le huis clos**

Après 6 défaites de suite, un abonné de Coach FC a demandé à sa famille de ne plus lui envoyer le score. Sa sœur a changé le nom du groupe en « Résultat à ne pas ouvrir ». Il a été le premier à réclamer le lien du résumé.

**Satire · Coach FC — Le porte-bonheur humain demande une rallonge**

Après 5 victoires de Coach FC, un abonné a fait valoir que l’équipe gagnait depuis qu’il portait le même blouson au Stade des Lions. Il a réclamé une prime. La personne assise à côté de lui a demandé une indemnité.

**Satire · Coach FC — Le groupe adverse a désactivé les notifications**

Après le 5–1 de Coach FC contre FC Valmont, un supporter a annoncé qu’il allait rester humble. Il a tenu jusqu’au parking, où il a lancé un vocal de sept minutes à son collègue. Le rendez-vous du lundi matin a depuis été déplacé.

**Satire · FC Valmont — Invaincu à FIFA, selon son avocat**

Louis Leroy assure être meilleur sur FIFA que sur le terrain. Le groupe de FC Valmont a publié ses défaites en capture d’écran. Le joueur a demandé qu’on juge seulement les matchs disputés avec sa manette.

## Dette technique à évaluer

- Pagination par offset. Mesurer les doublons visibles pendant la lecture progressive avant d’évaluer un curseur. L’ordre et les paramètres actuels restent le contrat de lecture.
- Coût des lectures historiques sous verrou. Mesurer la durée de validation des matchs et les plans SQL sur des carrières de 1, 25 et 100 saisons avant de choisir une optimisation.
- Les équipes d’une rencontre sont fixées à sa création par le calendrier. Une intervention directe en base qui change une affiche existante doit également préserver la cohérence de ses relevés.
