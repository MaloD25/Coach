# Règles métier de Coach

Première version à valider par le responsable du projet. Elle décrit les comportements observés dans le code, les migrations et les tests. Les passages **À valider** signalent des écarts ou des choix dont l’intention métier reste à confirmer. Les passages **Provisoire** décrivent les éléments de démonstration et les fonctionnalités incomplètes.

## Compte et authentification

- L’inscription exige un pseudo de 3 à 50 caractères, une adresse e-mail valide et un mot de passe d’au moins 8 caractères. Le pseudo est nettoyé de ses espaces extérieurs. L’e-mail est également converti en minuscules. Le pseudo et l’e-mail normalisés doivent chacun être uniques. Le mot de passe est stocké sous forme hachée.
- Après l’inscription, la connexion est une étape distincte. Elle utilise l’e-mail et le mot de passe. Un e-mail inconnu et un mot de passe incorrect donnent la même erreur d’identification. La connexion ouvre une session et la déconnexion y met fin. Les opérations du club utilisent le compte authentifié pour retrouver ses ressources.
- **À valider.** La longueur du pseudo est vérifiée avant le retrait des espaces extérieurs. Le minimum annoncé peut donc différer de la longueur effectivement enregistrée. Le code compare les pseudos sans les convertir en minuscules.
- Depuis le profil, le joueur consulte son pseudo, son e-mail et sa date d’inscription. Il peut changer son pseudo, dont la longueur après nettoyage doit aussi atteindre trois caractères. L’e-mail reste fixe.
- Le changement de mot de passe et la suppression définitive exigent le mot de passe actuel et révoquent toutes les sessions du compte. La suppression exige aussi une confirmation explicite. Elle efface la carrière et les préférences dans la même transaction, tout en préservant le catalogue partagé.
- Les préférences initiales conservent la vitesse 1 et l’animation du Ballon d’Or. Les paramètres du profil règlent la vitesse initiale du direct, la révélation du podium et les animations. La préférence système de réduction des animations reste prioritaire. La confirmation avant « Passer au résultat » et le rappel de disponibilité des packs sur le tableau de bord sont désactivés par défaut. Le calendrier de recharge et l’accès aux packs restent visibles.

Le [contrat API du profil](profile-api.md) documente les requêtes et la gestion des sessions.

Références — [Validation de l’inscription](../backend/src/main/java/com/malo/coach/auth/RegisterRequest.java), [test d’authentification](../backend/src/test/java/com/malo/coach/auth/AuthServiceTest.java), [test de sécurité](../backend/src/test/java/com/malo/coach/auth/AuthSecurityTest.java), [migration des comptes](../backend/src/main/resources/db/migration/V5__create_users.sql).

## Création du club

- Un compte authentifié peut créer un seul club. Le nom, le stade, la ville et le pays sont obligatoires, avec un maximum de 100 caractères chacun. Le nom des supporters est facultatif. Une valeur composée d’espaces est traitée comme absente.
- Le club choisit gratuitement un seul maillot de départ parmi Classique, Rayures et Diagonale. Il choisit aussi gratuitement son blason parmi les douze modèles. Le maillot et les neuf blasons vectoriels ont chacun leur palette indépendante de trois couleurs hexadécimales. Les trois PNG historiques (lion, montagne et tour) gardent leurs couleurs d’origine. Le club et ses joueurs de départ sont enregistrés ensemble. Un catalogue insuffisant pour le tirage empêche la création.

Références — [Champs de création](../backend/src/main/java/com/malo/coach/club/CreateClubRequest.java), [tests de création](../backend/src/test/java/com/malo/coach/club/ClubServiceTest.java), [migration des clubs](../backend/src/main/resources/db/migration/V6__create_clubs.sql).

## Catalogue, raretés et effectif initial

- Les joueurs du catalogue ont une identité propre, un poste principal et une note générale. L’import rapproche les joueurs par la source et son identifiant externe. Deux joueurs qui portent le même nom peuvent donc rester distincts. L’effectif d’un club est une liste d’associations à ces joueurs. Plusieurs clubs peuvent posséder le même joueur du catalogue.
- La fenêtre « Voir la carte » affiche la nationalité, le club réel et le championnat depuis l’effectif et les packs. Une donnée absente est indiquée comme non renseignée, y compris pour les fiches historiques sans club réel.
- La rareté découle de la note générale.

| Note générale | Rareté |
| --- | --- |
| 0 à 69 | TKT |
| 70 à 78 | ROOKIE |
| 79 à 85 | TITULAIRE |
| 86 à 91 | STAR |
| 92 à 100 | GOAT |

- À la création, 22 joueurs distincts sont tirés au hasard parmi les joueurs rattachés à des clubs réels de division 1. Le tirage prend quatre défenseurs centraux et deux joueurs à chacun des autres postes principaux pris en charge (G, DG, DD, MDC, MC, MOC, AG, BU, AD). Chaque quota doit pouvoir être rempli. Aucun quota de rareté ne s’applique à ce tirage.

Références — [Import du catalogue](../backend/src/main/java/com/malo/coach/catalog/importer/PlayerCatalogImportService.java), [raretés](../backend/src/main/java/com/malo/coach/catalog/player/CardTier.java), [test du tirage initial](../backend/src/test/java/com/malo/coach/club/StarterSquadDrawTest.java), [migration de l’effectif](../backend/src/main/resources/db/migration/V10__create_club_players.sql).

## Packs, doublons et recrutements

- Le club dispose d’un pack à sa création. Le stock se recharge d’un pack toutes les 20 minutes de temps réel, jusqu’à trois. À trois, la recharge s’arrête. Ouvrir un pack depuis un stock plein lance un nouveau délai de 20 minutes. En dessous du plafond, une ouverture conserve l’échéance en cours. Le stock courant est calculé à partir de la création du club ou de l’état enregistré à sa dernière ouverture.
- Une nouvelle ouverture consomme un pack et enregistre cinq joueurs distincts tirés au hasard parmi les joueurs rattachés à des clubs réels de division 1, en excluant l’effectif actuel. La rareté, puis la note et l’identifiant, servent à ordonner la présentation des cartes. Le tirage ne prévoit aucune garantie de rareté. Avec moins de cinq joueurs admissibles, l’ouverture est refusée et le stock est conservé.
- Chaque club ouvre les packs dans l’ordre de leur numéro, à partir de 1. Redemander un numéro déjà ouvert restitue les mêmes cartes sans consommer un autre pack. Les ouvertures enregistrées restent consultables et leurs cartes peuvent être recrutées selon les règles de confirmation, même si elles ont perdu leur admissibilité aux nouveaux tirages. Le serveur conserve aussi les ouvertures non confirmées et permet d’ouvrir un pack suivant si le stock le permet. Des packs en attente peuvent donc proposer le même joueur.
- Les joueurs rejoignent l’effectif à la confirmation. Le joueur peut sélectionner de zéro à cinq cartes, chacune une seule fois. La confirmation est refusée si une recrue appartient déjà à l’effectif entre-temps. Les départs sélectionnés doivent toujours appartenir au club. Leur nombre doit correspondre exactement au dépassement de 30 après les arrivées prévues. Avec 29 joueurs et trois recrues, il faut ainsi deux départs.
- Une confirmation répétée avec les mêmes choix redonne le résultat enregistré, quel que soit leur ordre. Des choix différents sont refusés. Les mouvements, la réparation éventuelle du onze et les publications de recrutement sont validés ensemble.
- L’effectif après recrutement doit compter au moins un joueur dont le poste principal est gardien (G), même si aucun onze n’est enregistré. Le départ du dernier gardien est autorisé si un gardien rejoint le club dans la même confirmation. Le contrôle intervient avant l’enregistrement des mouvements.

Références — [Stock](../backend/src/main/java/com/malo/coach/pack/PackStock.java), [ouverture](../backend/src/main/java/com/malo/coach/pack/PackOpeningService.java), [confirmation](../backend/src/main/java/com/malo/coach/pack/PackConfirmationService.java), [tests des packs](../backend/src/test/java/com/malo/coach/pack), [migration des confirmations](../backend/src/main/resources/db/migration/V15__store_pack_confirmations.sql).

## Effectif, compositions et tactiques

- Le retrait individuel concerne un joueur du club. Il faut conserver au moins 11 joueurs et un gardien. Le départ retire le joueur de l’effectif et préserve sa carte dans le catalogue ainsi que ses buts historiques. Si un titulaire part, le club conserve les emplacements encore valides et complète les places vacantes avec son effectif. Un échec de réparation annule l’opération. Le retrait individuel ne crédite aucune somme.
- À la première consultation du onze, une composition absente est constituée automatiquement avec les joueurs disponibles. Un onze sauvegardé exige 11 emplacements, des joueurs distincts du club et un gardien réservé à la cage. Les joueurs de champ peuvent être décalés. La note effective applique un malus selon l’écart entre le poste principal et le poste assigné. Le calcul utilise ces deux postes et la note générale.
- Huit formations peuvent être enregistrées (4-3-3, 4-2-3-1, 4-4-2, 4-5-1, 3-4-3, 3-5-2, 5-3-2 et 4-1-4-1). La formation par défaut est le 4-3-3. La disposition choisie associe les emplacements du onze à des postes et intervient dans le calcul de la force du club en championnat rapide et des notes effectives en direct.
- **Provisoire.** Le club peut enregistrer une tactique (équilibrée par défaut, pressing haut, défense compacte, jeu sur les ailes, possession patiente ou contre-attaque rapide). Le direct conserve ce choix au coup d’envoi. Aucun effet de ce choix sur le moteur n’a été relevé.
- **À valider.** La règle de retrait individuel autorise de descendre à 11 joueurs avec plusieurs gardiens. Selon la composition restante, cela peut laisser moins de dix joueurs de champ. Une composition à réparer ou un match à préparer peut alors échouer.

Les douze postes officiels sont **G, DG, DC, DD, MG, MDC, MC, MOC, MD, AG, BU et AD**. Un joueur garde un seul poste naturel. Les postes secondaires hérités ne participent ni à la sélection ni au malus. MG et AG ont les mêmes coefficients dans les deux sens, comme MD et AD. La migration V31 convertit les anciens codes DGL en DG et DDL en DD dans le catalogue et les positions secondaires héritées. L’effectif de départ reste à 22 joueurs. MG peut satisfaire le quota d’AG et MD celui d’AD.

La note effective est la note générale diminuée du malus, avec un minimum de zéro. Un gardien joue uniquement en G et garde sa note générale. Le championnat rapide et le direct utilisent la même matrice. Chaque ligne représente le poste naturel et chaque colonne le poste occupé.

La note effective et le malus servent uniquement au moteur. L’interface conserve la note générale, le poste naturel et la rareté du joueur, y compris en direct après un remplacement. Aucun avertissement de placement hors poste n’est affiché. Par exemple, un AG noté 88 placé en BU reste affiché à 88 et joue avec une note effective de 85.

| Naturel / Occupé | DG | DC | DD | MDC | MC | MOC | AG/MG | BU | AD/MD |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| DG | 0 | 3 | 2 | 7 | 10 | 13 | 10 | 15 | 13 |
| DC | 3 | 0 | 3 | 3 | 10 | 15 | 20 | 20 | 20 |
| DD | 2 | 3 | 0 | 7 | 10 | 13 | 13 | 15 | 10 |
| MDC | 7 | 5 | 7 | 0 | 1 | 7 | 10 | 13 | 10 |
| MC | 10 | 10 | 10 | 1 | 0 | 1 | 7 | 10 | 7 |
| MOC | 13 | 15 | 13 | 4 | 1 | 0 | 5 | 5 | 5 |
| AG/MG | 10 | 20 | 13 | 10 | 7 | 4 | 0 | 3 | 2 |
| BU | 15 | 20 | 15 | 13 | 10 | 5 | 3 | 0 | 3 |
| AD/MD | 13 | 20 | 10 | 10 | 7 | 5 | 2 | 3 | 0 |

Références — [Retrait](../backend/src/main/java/com/malo/coach/club/ClubPlayerRemovalService.java), [réparation](../backend/src/main/java/com/malo/coach/club/ClubLineupRepairService.java), [notes aux postes](../backend/src/main/java/com/malo/coach/club/PositionRatingCalculator.java), [tests du onze](../backend/src/test/java/com/malo/coach/club/ClubLineupServiceTest.java), [migration V31](../backend/src/main/resources/db/migration/V31__normalize_player_positions.sql).

## Saisons et calendrier

- La page Calendrier initialise la première saison au 15 août 2026. Le format par défaut prévoit 18 ou 20 équipes selon le pays. Le format historique à huit équipes peut être conservé via `COACH_CALENDAR_FULL_SEASON_ADOPTION=false`. Une saison historique en cours conserve ses rencontres et bascule à la saison suivante si l’adoption est activée. Une carrière complète garde son format. Une nouvelle demande retrouve la saison la plus récente.
- Les saisons suivantes conservent les adversaires et leurs effectifs figés, y compris les postes naturels et les notes générales d’origine. Les anciennes carrières pilotes restent fictives. Un recrutement du club utilisateur ou une mise à jour du catalogue ne modifie pas la copie adverse. L’identité d’un joueur dans cette copie est distincte de son identité catalogue.
- **Composition adverse préparée côté serveur.** Pour un adversaire réel, les simulations rapide et en direct utilisent un 4-3-3 qui maximise la somme des notes effectives du onze. À somme égale, le sélecteur privilégie le plus grand nombre de postes naturels ou équivalents sans malus, puis les identifiants de snapshot les plus petits dans l’ordre des postes de la formation. Le banc compte au plus onze joueurs. Il réserve le meilleur gardien disponible et le meilleur remplaçant de chaque famille de champ présente, puis privilégie les joueurs de champ restants par note générale et identifiant. Des gardiens supplémentaires peuvent compléter les places restantes. Un effectif jouable de moins de 22 joueurs utilise tous ses remplaçants disponibles.
- Seul le prochain match non joué du club est jouable, dans l’ordre des dates puis des identifiants de rencontre. Les actions de jeu font avancer le calendrier sportif. La date réelle sert à la recharge des packs.
- En saison complète, après validation d’un match rapide ou en direct, le serveur règle les tours entre adversaires jusqu’à la prochaine rencontre du club déjà programmée. Le bouton « Poursuivre la saison » permet de clôturer les compétitions après le dernier match du club et de reprendre une progression interrompue.
- La saison suivante commence un an après la date de départ de la précédente. Elle ne peut être créée qu’une fois toutes les rencontres existantes jouées et la finale de coupe enregistrée. Le jeu conserve les saisons précédentes, leurs rapports et l’effectif du club.
- **À valider.** Le test de compatibilité confirme que la réinitialisation d’une ancienne saison ne lui ajoute aucune coupe. La condition actuelle de clôture exige pourtant une finale jouée. Une ancienne saison dépourvue de coupe ne remplit donc pas cette condition, même si tous ses matchs sont joués.

Références — [Initialisation et passage de saison](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java), [conditions du calendrier](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java), [tests des saisons et anciennes carrières](../backend/src/test/java/com/malo/coach/calendar/CareerCalendarSchemaTest.java).

## Championnat

- Dans le format historique, les huit équipes se rencontrent à domicile et à l’extérieur sur 14 journées de quatre matchs. Le calendrier place la première journée au premier samedi à partir du début de saison, puis prévoit une journée par semaine.
- Le format complet, disponible sur activation serveur pour les environnements de validation, enregistre 18 ou 20 équipes et 34 ou 38 journées. Le règlement d’une saison dépend du format enregistré à sa création. Une saison complète se termine après la dernière finale des compétitions inscrites, y compris les finales entre adversaires.
- La coupe complète attribue les exemptions selon une référence de sélection et joue sa finale sur terrain neutre. En cas d’égalité, la finale se poursuit en prolongations puis, si nécessaire, aux tirs au but. Les détails d’adoption, de référence et de qualification figurent dans `docs/full-season-calendar-design.md`.
- Tous les clubs figurent au classement dès le départ. Une victoire vaut trois points, un nul un point, une défaite zéro. Le départage utilise successivement la différence de buts, les buts marqués, le nom de l’équipe, puis son identifiant. Seuls les résultats enregistrés alimentent le classement.
- La validation rapide ou en direct du match du club enregistre le résultat des quatre rencontres de la journée. En direct, seuls les trois autres scores sont simulés rapidement.

Références — [Générateur du championnat](../backend/src/main/java/com/malo/coach/calendar/LeagueScheduleGenerator.java), [classement](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java), [tests de calendrier](../backend/src/test/java/com/malo/coach/calendar/LeagueScheduleGeneratorTest.java).

## Coupe nationale

- Les huit clubs disputent quatre quarts, deux demi-finales et une finale, chacun sur un match à élimination directe. Les quarts sont tirés lors de la création de la saison. Ils sont placés un mercredi libre entre les quatrième et cinquième journées. Les tours suivants sont créés après enregistrement du tour précédent. Les vainqueurs sont appariés dans l’ordre du tableau et jouent quatre semaines plus tard, au premier mercredi libre si la date est occupée.
- Un score nul entraîne directement des tirs au but. La séance peut s’arrêter dès que l’adversaire ne peut plus revenir, puis se prolonge en mort subite si nécessaire. Son résultat est enregistré séparément et détermine le qualifié ou le vainqueur.
- Jouer le match du club règle son tour entier. Après son élimination, les tours sans lui sont simulés lorsque le calendrier atteint leur date, ou lors de la validation de son dernier match si son calendrier est terminé.

Références — [Tours de coupe](../backend/src/main/java/com/malo/coach/calendar/NationalCupRoundService.java), [tests du tirage](../backend/src/test/java/com/malo/coach/calendar/NationalCupDrawTest.java), [tests du départage](../backend/src/test/java/com/malo/coach/calendar/NationalCupMatchResolverTest.java).

## Ligue des champions

- Le tirage backend prépare 24 participants issus de cinq championnats de première division. Le championnat du club utilisateur dispose de quatre places et chacun des quatre autres de cinq places. Si la participation du club utilisateur est confirmée, celui-ci occupe une des quatre places nationales. Le tirage prend les clubs réels dans l’ordre des classements fournis.
- La phase de ligue compte six journées de douze rencontres. Chaque équipe affronte six adversaires distincts et joue trois fois à domicile et trois fois à l’extérieur. Pour tout nouveau tirage, aucun adversaire ne peut appartenir au même championnat national et chaque autre championnat peut fournir au maximum deux adversaires. Ces restrictions s’appliquent aux 24 équipes de la phase de ligue. Les calendriers déjà enregistrés sont conservés.
- Les rencontres entre adversaires utilisent le simulateur de scores du championnat et la force effective des onze sélectionnés à partir des snapshots. Les rencontres du club utilisateur suivent un parcours de jeu distinct. Les scores simulés entrent au classement une fois officialisés par la carrière.
- Le classement inclut les 24 équipes dès le début. Une victoire vaut trois points, un nul un point et une défaite zéro point. Les équipes sont classées par points, différence de buts et buts marqués décroissants, puis par nom et identifiant d’équipe croissants, suivant la convention du championnat. Après les 72 scores officiels distincts, les seize premières sont qualifiées et les huit autres éliminées.
- Les huitièmes sont établis après la clôture officielle de la phase de ligue, dans l’ordre suivant des rangs : 1–16, 8–9, 4–13, 5–12, 2–15, 7–10, 3–14 et 6–11. À chaque tour suivant, les vainqueurs des confrontations adjacentes se rencontrent, sans nouveau tirage.
- Les huitièmes, quarts et demi-finales se jouent en aller-retour, avec le retour chez l’équipe la mieux classée en phase de ligue. Les buts à l’extérieur ne donnent aucun avantage de qualification. Une égalité cumulée à la fin du temps réglementaire du retour entraîne des prolongations, puis des tirs au but si l’égalité persiste. Le cumul inclut les buts des prolongations et exclut ceux de la séance.
- La finale se joue en une rencontre, sur terrain neutre, avec prolongations puis tirs au but si nécessaire. Le tableau est reconstruit à partir des résultats officiels. Relire le même résultat ne change pas la progression. Un résultat contradictoire ou prématuré est refusé.
- La planification réutilise les équipes de saison et les snapshots d’adversaires. Elle conserve treize créneaux le mardi, dont sept pour des tours éliminatoires matérialisés après les qualifications. Une fois la C1 activée, le prochain match du club est choisi par date parmi les compétitions. Les journées adverses avancent jusqu’au prochain match utilisateur ou jusqu’à la finale lorsque le calendrier utilisateur est terminé. La clôture d’une saison active exige le résultat officiel de la finale.
- En première saison, le champ facultatif `europeanChoice` de la création du club permet les valeurs `NONE`, `CHAMPIONS_LEAGUE` et `EUROPA_LEAGUE`. Seul le choix Ligue des champions inscrit le club en C1 cette saison. Coach embarque les cinq classements définitifs 2025-2026, collectés via API-Football le 5 décembre 2026 et normalisés avec les identifiants du catalogue. Il suit leur ordre parmi les clubs de la division actuelle disposant d’un effectif jouable. Un club absent ou sans effectif jouable cède sa place au suivant. Un promu sans rang historique reste hors de la référence. Coach signale explicitement un classement manquant ou un quota impossible à remplir.
- À partir de la deuxième saison, le club utilisateur se qualifie s’il termine dans les quatre premiers de son championnat officiel. Selon sa qualification, les trois ou quatre meilleures équipes réelles de ce même classement complètent le quota national. Les quatre championnats étrangers sont simulés en aller-retour avec les forces effectives. Les classements des clubs réels sont enregistrés par saison et championnat pour servir de référence commune aux compétitions européennes. Les adversaires conservent leurs snapshots. Si une ancienne carrière ne comporte que des adversaires nationaux fictifs sans lien au catalogue, elle poursuit ses saisons nationales sans créer de nouvelle édition européenne.
- À la fin du temps réglementaire, le direct prolonge la session de deux périodes de quinze minutes uniquement si le cumul est encore à égalité pour un retour ou une finale. La progression persistée conserve les événements et la nouvelle minute de fin. Les buts de prolongation font partie du score officiel, et la séance est enregistrée à part. La finale neutralise l’avantage domicile en direct et en simulation. Les statistiques et le palmarès sont mis à jour lors de l’officialisation. Les barèmes de supporters et de finances existants s’appliquent, avec la séance décisive comme résultat en cas de tirs au but.
- Quand le règlement exige des tirs au but en direct, le serveur arrête l’avancement à l’entrée de la séance. Le joueur choisit une des cinq directions pour son tir ou pour le plongeon de son gardien. Le serveur choisit uniformément la direction adverse et publie les deux directions avec l’issue du tir validé. La simulation rapide et les rencontres entre adversaires gardent leur séance automatique.
- La séance fige les joueurs présents à la fin du jeu. L’équipe en surnombre retire ses joueurs de champ les moins bien notés jusqu’à égalité. Chaque équipe alterne ses tireurs par note effective décroissante, départagée par identifiant croissant, puis fait tirer son gardien désigné en dernier. Aucun joueur ne retire avant la fin de cette rotation. Après la série initiale de cinq tirs par équipe et sa règle d’arrêt anticipé, la mort subite se décide après un tir de chaque côté.
- À notes effectives égales, un tir a 55 % de chances d’être marqué si le gardien trouve sa direction et 80 % sinon. Chaque point d’écart de note ajoute ou retire 0,25 point de pourcentage dans la limite de 10 points. Les tirs hors cadre représentent 8 % des tentatives. Les autres échecs sont des arrêts. Le [contrat des tirs au but en direct](live-shootout-api.md) décrit la reprise et la validation.
- **Activation.** La propriété `coach.champions-league.enabled` vaut `true` par défaut. La valeur Spring `false` ou la variable `COACH_CHAMPIONS_LEAGUE_ENABLED=false` désactive la création de nouvelles éditions. Angular lit la disponibilité avant de proposer la Ligue des champions à la création du club. La Ligue Europa reste indisponible. Une saison déjà créée n’est pas préparée rétroactivement. Le calendrier affiche le classement et le tableau officiels, et le direct suit la minute de fin communiquée par le serveur.

La [référence historique embarquée](../backend/src/main/resources/catalog/european-rankings-2025.tsv) se régénère hors ligne avec `python -B scripts/catalog/export_european_rankings.py --cache <cache> --output <fichier>`. L’export vérifie les cinq saisons closes, les rangs, les identifiants et les journées jouées. Le cache API-Football compte 33 matchs pour Nantes et Toulouse. La Ligue a [homologué le 0-0 de la dernière journée](https://ligue1.com/fr/articles/l1_article_5189-discipline-toutes-les-decisions-l1-270526). L’export conserve les rangs et exclut les clubs de deuxième division ajoutés aux listes API de participants pour les barrages.

### Persistance des championnats étrangers

- Une édition étrangère est rattachée à la saison sportive dont elle conserve les résultats, au club propriétaire de cette saison et à la division du catalogue. Les rencontres aller et retour ont des équipes domicile et extérieur inversées.
- Les performances réutilisent les identifiants des joueurs des snapshots adverses. Les relevés conservent le club représenté et le nom enregistré au moment du match. Les arrêts peuvent être absents.
- Ces rencontres sont hors du calendrier jouable et du périmètre des récompenses nationales. Elles alimentent le Ballon d’Or international. La consultation du calendrier, du tableau de bord ou des statistiques ne déclenche aucune simulation.
- Le moteur de simulation peut traiter séparément chacune des quatre premières divisions étrangères. Il réutilise les snapshots adverses et les règles d’éligibilité des qualifications. Un snapshot éligible inutilisable interrompt la simulation de la division. Les équipes jouent en aller-retour, avec une exemption par journée si leur nombre est impair. Les dates techniques commencent au premier jour de la saison et avancent d’un jour par journée de championnat.
- Une composition est calculée par équipe. Le simulateur rapide applique les forces et l’avantage domicile habituels, puis répartit les buts entre les onze titulaires. Chaque titulaire compte 90 minutes et les arrêts restent indisponibles. Le classement est reconstruit à partir des scores officiels avec 3 points pour une victoire et 1 pour un nul. En cas d’égalité, l’ordre est fixé par la différence de buts, les buts marqués, le nom du club puis son identifiant catalogue.
- Quand le joueur ouvre la saison suivante, Coach vérifie que les compétitions jouables sont terminées, puis simule ou relit les quatre divisions étrangères dans la transaction de transition, sous verrou du club. Les résultats et les relevés restent rattachés à la saison terminée. Ils sont disponibles avant le calcul des récompenses. Les classements tirés des scores officiels alimentent les références communes C1/C3, conservées sur la saison qui utilise ces qualifications.
- Une édition complète enregistrée est réutilisée. Une édition incohérente ou un échec ultérieur annule les nouvelles écritures de la transition. Les anciennes saisons clôturées et leurs références sont conservées. Les carrières de la Ligue pilote sans adversaires liés au catalogue poursuivent leurs saisons nationales.

## Ligue Europa

- La répartition européenne utilise les mêmes classements éligibles pour la Ligue des champions et la Ligue Europa. La C1 attribue ses places en premier. La Ligue Europa prend ensuite trois clubs par championnat et un quatrième dans un championnat étranger tiré au sort. Le tirage rend l’identité de ce championnat disponible pour la persistance de la saison.
- En première saison, les classements historiques 2025-2026 s’appliquent après filtrage selon la division et l’effectif jouable. Le choix du joueur réserve une place dans la compétition choisie. Ensuite, le classement officiel du championnat utilisateur attribue les places de C1 aux quatre premiers et celles de Ligue Europa aux rangs 5 à 7. Les classements étrangers simulés restent communs aux deux compétitions.
- Les seize clubs commencent en huitièmes. Le tirage est libre, y compris entre clubs du même championnat. Il fixe le tableau et l’équipe qui reçoit à l’aller. Aux tours suivants, le vainqueur de la première branche reçoit à l’aller. Le cumul départage les clubs sans avantage aux buts à l’extérieur. Les prolongations puis les tirs au but départagent les égalités. La finale se joue en une rencontre sur terrain neutre, pour un total de 29 matchs.
- Le backend crée et conserve le tirage, le championnat qui reçoit la place supplémentaire et les sept créneaux, placés le jeudi ou le jeudi libre suivant. Les tours matérialisent leurs rencontres lorsque les équipes sont connues. La simulation des adversaires se poursuit jusqu’à la finale après l’élimination du joueur. Les résultats, le trophée, les statistiques et les barèmes existants suivent les mêmes mécanismes que les autres rencontres officielles.
- La Ligue Europa est activée par défaut. La propriété `coach.europa-league.enabled=false` ou la variable `COACH_EUROPA_LEAGUE_ENABLED=false` permet de désactiver la génération de nouvelles éditions indépendamment de la Ligue des champions. Une saison déjà créée conserve ses compétitions et ses références. La Ligue Europa est intégrée à la création du club, au calendrier, aux matchs en direct, au palmarès et au bilan de saison.

## Simulation rapide et matchs en direct

- **Simulation rapide.** En championnat, le score dépend de la force du onze du club et de l’adversaire, avec un effet du domicile dans le simulateur. Une équipe réelle utilise la force effective de son onze issu du snapshot, y compris dans les rencontres entre adversaires. Une équipe pilote conserve sa note fixe. En coupe, une rencontre avec au moins une équipe réelle utilise le même simulateur de scores. Dans une rencontre sans équipe réelle, chaque équipe reçoit toujours de zéro à trois buts avant un éventuel départage. Une nouvelle demande concernant un match déjà validé restitue son résultat officiel.
- **Direct.** Le prochain match démarre à 0–0. Une équipe réelle utilise ses titulaires et remplaçants sauvegardés. Les participants adverses ont des identifiants de match distincts de ceux du club utilisateur, reliés au snapshot et au catalogue dans le coup d’envoi. Une équipe pilote conserve son effectif généré. La composition, la progression, les événements et les changements sont sauvegardés pour permettre la reprise. Le moteur avance par minutes, jusqu’à une fin comprise entre la 93e et la 99e pour les nouveaux coups d’envoi. Une ancienne session dépourvue de minute de fin utilise la 90e.
- La fin du temps de jeu permet de valider le match. La validation reprend le score de la session, complète la journée ou le tour, et déclenche les écritures sportives et éditoriales. Un score officiel déjà enregistré reste la référence. Si le score du direct diffère, sa validation est refusée.
- **À valider.** La force du onze influe sur le score en championnat rapide et sur le jeu en direct. Le tirage uniforme du score de coupe rapide constitue un comportement distinct dont le maintien reste à confirmer.

Références — [Simulation rapide](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java), [sessions en direct](../backend/src/main/java/com/malo/coach/calendar/LiveMatchSessionService.java), [tests de reprise](../backend/src/test/java/com/malo/coach/calendar/LiveMatchSessionSnapshotTest.java), [migrations de progression](../backend/src/main/resources/db/migration/V20__store_live_match_progress.sql).

## Remplacements et cartons

- En direct, chaque équipe a droit à cinq remplacements dans le moteur. Le joueur peut remplacer un membre actif de son club par un joueur disponible sur son banc, à la minute affichée. Une demande devenue obsolète est refusée. La note effective de l’entrant est calculée au poste laissé vacant. Les changements modifient la suite du match. À la fin du temps de jeu, les changements sont fermés.
- Le panneau de remplacement affiche les joueurs encore actifs et le banc disponible. Avant confirmation, l’aperçu compare les notes générales et affiche les postes naturels dans les listes. En cas de conflit, le direct relit la composition enregistrée et laisse le joueur confirmer à nouveau son choix.
- L’adversaire effectue ses changements surtout entre la 55e et la 85e minute, avec des possibilités à la mi-temps et en prolongation. Le serveur tient compte des notes effectives au poste, des avertissements et du score, cumulé pour un aller-retour. Il favorise les postes offensifs quand l’adversaire est mené et les postes défensifs quand il mène. Si le gardien est expulsé, un gardien disponible peut remplacer un autre joueur de champ dans la limite des cinq changements. Les décisions sont persistées et suivent les mêmes règles à toutes les vitesses du direct, y compris « Passer au résultat ». La simulation rapide et les séances de tirs au but ne déclenchent pas ces changements.
- Un premier jaune laisse le joueur sur le terrain. Un second jaune ou un rouge direct l’exclut. Un expulsé ne peut être remplacé ni revenir sur le banc. Si le gardien sort sur expulsion, un joueur encore actif prend la cage. L’infériorité numérique modifie les occasions. Le moteur continue jusqu’à sept joueurs actifs et écarte les expulsions qui feraient descendre sous ce seuil.
- **Limite.** Les cartons ont des effets dans la rencontre en direct. Aucun report de suspension d’une rencontre à l’autre ni aucune discipline issue de la simulation rapide n’a été relevé.

Références — [Moteur du direct](../backend/src/main/java/com/malo/coach/calendar/LiveMatchEngine.java), [tests de remplacements et de discipline](../backend/src/test/java/com/malo/coach/calendar/LiveMatchEngineTest.java).

## Statistiques historiques et palmarès

- L’historique agrège les scores officiels du club à domicile et à l’extérieur, sur toutes ses saisons. Une égalité au score compte comme un nul dans le bilan, même quand les tirs au but donnent un vainqueur en coupe. Un nouveau club commence avec un bilan vide.
- Le classement des buteurs repose sur les buts effectivement enregistrés pour le club, y compris ceux des anciens joueurs. L’historique cumule les saisons et départage les égalités sur le nom puis sur l’identifiant. Le classement d’une saison se limite à cette saison. En l’absence de but recensé, le classement est vide. Certains anciens scores existent sans détail des buteurs.
- La coupe est inscrite au palmarès dès que le club remporte officiellement la finale, éventuellement aux tirs au but. Un titre de ligue y figure si le club est premier et que la saison entière est reconnue terminée. Les rapports restent consultables après le passage à la saison suivante et les résultats des autres carrières sont exclus.
- **À valider.** Le bilan de ligue et les distinctions de championnat peuvent paraître dans le journal à la dernière journée, alors que le palmarès attend encore la clôture globale si la coupe reste à jouer. La date du bilan éditorial, la publication des articles de trophée et le décompte du palmarès répondent à des déclencheurs distincts.
- **Provisoire.** Les catégories Ligue des champions et Ligue Europa existent dans le palmarès sous forme de listes vides. Aucune compétition européenne jouable n’a été relevée.

Références — [Historique et palmarès](../backend/src/main/java/com/malo/coach/calendar/ClubHistoryService.java), [classement des buteurs historiques](../backend/src/main/java/com/malo/coach/calendar/ClubHistoryRepository.java), [bilan éditorial](../backend/src/main/java/com/malo/coach/calendar/CareerCompetitionJournal.java), [tests d’intégration de carrière](../backend/src/test/java/com/malo/coach/calendar/CareerCalendarSchemaTest.java).

## Journal dynamique

- La validation du match du club crée un article de résultat. En direct, le texte peut citer les faits de la chronologie, dont les expulsions, les remontées et les buts tardifs. Selon les faits disponibles, les seuils historiques, les séries, les performances et les titres peuvent déclencher d’autres articles. Les articles adverses retiennent au plus une performance par rencontre.
- Une confirmation de pack peut déclencher des articles sur les recrues, notamment les retours avec des buts déjà recensés, et sur les départs de joueurs ayant inscrit au moins dix buts recensés pour le club. La date retenue est celle du dernier match officialisé de la saison courante, celle de son ouverture si aucun match n’a été joué, ou le 15 août 2026 avant la première saison.
- La création d’un club publie une annonce d’arrivée du manager dans la même transaction, datée du début de la première saison (15 août 2026). Les carrières existantes conservent leur journal.
- Une chronique fictive identifiée comme satire paraît tous les huit matchs de carrière. Le journal conserve les textes publiés, affiche les plus récents et propose des archives. Une publication répétée pour le même événement ne crée pas de doublon. Une erreur de publication peut annuler la validation du match ou de la confirmation du pack dans la même transaction.
- **Limites.** La pagination des archives peut se décaler si un article paraît entre deux lectures. Les récits historiques dépendent des faits enregistrés. Une date de naissance fiable est requise pour les annonces liées à la jeunesse.

Références — [Règles de publication et consultation du journal](club-news-api.md), [génération des articles](../backend/src/main/java/com/malo/coach/news/ClubNewsService.java), [tests éditoriaux](../backend/src/test/java/com/malo/coach/news/ClubNewsEditorialTest.java), [migration du journal](../backend/src/main/resources/db/migration/V24__create_club_news.sql).

## Performances individuelles

- Les relevés récents couvrent les joueurs des deux équipes, y compris les adversaires pilotes. En rapide, les titulaires jouent 90 minutes et les buts sont répartis parmi eux avec une pondération de poste et de note. Les arrêts rapides sont inconnus. En direct, les buts, arrêts et minutes proviennent de la chronologie, y compris les entrées, sorties et expulsions. Les tirs de la séance de départage ne comptent pas comme buts.
- Le relevé conserve le nom et le poste naturel enregistrés pour chaque match. En direct, un événement désigne un participant du côté concerné. Le relevé le rattache ensuite à son équipe de carrière et à son numéro stable dans cette équipe. Chez les adversaires pilotes, ce numéro provient de l’effectif généré. Chez les adversaires réels, il s’agit de l’identifiant du joueur dans son snapshot. Un même joueur du catalogue peut marquer pour les deux équipes sans que ses performances soient fusionnées. Les classements individuels de compétition sont propres à la saison. L’historique des buteurs du club cumule uniquement les buts inscrits pour le club utilisateur.
- L’homme du match en direct comptabilise séparément les buts et les arrêts de chaque participant par côté. Les chroniques humoristiques réservent les anecdotes nominatives aux joueurs adverses fictifs. Les articles de résultat, de performance et de récompense peuvent citer les véritables joueurs et leurs équipes.
- La somme des buts du relevé d’un côté couvert doit correspondre au score officiel. Les anciens résultats restent consultables et leurs performances manquantes ne sont pas reconstituées. Certaines reprises de coupe rapide peuvent conserver une couverture partielle, notamment si l’effectif du club ne permet pas de produire un onze exploitable et que le club ne marque pas.
- Le classement des buteurs d’une compétition agrège les relevés des matchs officiels de la saison par équipe représentée et numéro de joueur. Il présente les vingt premiers et tous les ex æquo à la dernière place retenue. Le rang dépend du total de buts et saute les places occupées par les ex æquo. Une apparition correspond à un relevé de temps de jeu strictement positif. Les buts des prolongations font partie du relevé et les tirs au but sont comptés séparément. Le moteur ne distingue actuellement aucun but contre son camp.
- L’API du classement indique le nombre de matchs joués et le nombre de matchs intégralement couverts. Les relevés partiels restent consultables. Un match à venir est exclu de ces compteurs. Deux compteurs à zéro indiquent qu’aucun match n’a encore été joué.
- L’indice de performance tient compte des buts (trois au plus par match pour cet indice), du poste, et après 60 minutes jouées, du résultat et des matchs sans encaisser pour les postes défensifs et les milieux. Les arrêts restent disponibles en direct et sont exclus de la formule commune. Les passes décisives et les duels ne sont pas simulés. Le détail du barème figure dans la documentation du journal.

Références — [Relevé de match](../backend/src/main/java/com/malo/coach/calendar/CareerMatchPerformanceService.java), [barème et compatibilité](club-news-api.md#indice-de-performance), [migration des performances](../backend/src/main/resources/db/migration/V25__career_match_performances_and_awards.sql), [test de reprise des anciennes données](../backend/src/test/java/com/malo/coach/calendar/CareerUpgradeMigrationTest.java).

## Récompenses mensuelles et annuelles

| Distinction | Déclenchement et règle |
| --- | --- |
| Joueur du mois du club | Au dernier match du club dans le mois de carrière. Le meilleur buteur du club doit avoir marqué au moins deux buts recensés sur le mois. |
| Meilleur buteur du club de la saison | À la clôture de la saison, selon les buts recensés pour le club pendant cette saison. |
| Joueur du club de la saison | À la clôture de la saison. Il faut avoir marqué lors d’au moins trois victoires. Le nombre de victoires avec but, puis le total de buts, départagent les joueurs. |
| Joueur du mois du championnat | Tous les matchs de ligue du mois doivent être officiels et entièrement couverts. Le meilleur indice parmi les joueurs ayant au moins une apparition et 60 minutes cumulées l’emporte. Le prix porte la date du dernier match de ligue du mois. |
| Joueur de la saison du championnat | Tous les matchs de ligue doivent être officiels et entièrement couverts. Il faut deux apparitions et 120 minutes cumulées pour concourir à l’indice. |
| Meilleur buteur du championnat | Même exigence de clôture et de couverture que pour le joueur de la saison. Au moins une apparition et un but sont requis. Tous les buts comptent. |

Les distinctions internes départagent les égalités restantes par le plus petit identifiant de joueur. Le journal peut réunir les deux distinctions internes de saison dans le même article. En championnat, les égalités d’indice ou de buts se départagent aux minutes, puis aux apparitions, en ordre décroissant, puis par les identifiants d’équipe et de joueur croissants. Les distinctions de saison du championnat portent la date de la dernière journée. Une période incomplètement couverte ou sans candidat admissible ne produit pas de lauréat de championnat. Les gagnants de championnat enregistrés sont conservés.

Références — [Distinctions internes](../backend/src/main/java/com/malo/coach/news/ClubNewsService.java), [attribution des récompenses de championnat](../backend/src/main/java/com/malo/coach/calendar/CareerAwardService.java), [classement et départages](../backend/src/main/java/com/malo/coach/calendar/CareerAwardRepository.java), [règles détaillées](club-news-api.md#statistiques-de-la-carrière-et-récompenses).

## Ballon d’Or de Coach

- **Formule internationale A2, échelle gardien 0,627.** Après la simulation des quatre championnats étrangers et avant la création de la saison suivante, Coach utilise les scores officiels et les relevés de la saison terminée. Le périmètre couvre les cinq championnats, la coupe nationale et les éditions de C1 et C3 effectivement disputées. Il exige quatre éditions étrangères distinctes, des calendriers terminés et des relevés complets. Un candidat doit cumuler au moins 1 800 minutes et 20 apparitions de durée positive.
- **Individuel, sur 55.** Pour A/M/D/G, budgets offensifs 55/35/20/0, seuils de buts pondérés 26/14/6/—, échelles défensives —/0,50/0,58/0,627. Avec `clip(x)=min(1,max(0,x))`, le score vaut `O × clip(B/T) + (55−O) × clip(0,30 + U/S)`. `B` est la somme des buts pondérés. `U` vaut `Σ[w × (0,60 × (clean−0,30) + 0,40 × (1,35−encaissés)/2)] / max(18,n)`, avec `n` matchs d’au moins 60 minutes et `clean=1` si l’équipe n’a encaissé aucun but. Le coefficient `w` vaut 1,00 en championnat, 0,80 en coupe, 1,30 en C3 et 1,75 en C1.
- **Collectif, sur 15.** Pour les matchs d’au moins 60 minutes, `15 × clip(Σ(w × résultat) / max(1,3,75 × n))`, avec 3/1/0 pour victoire/nul/défaite. Le score officiel inclut les prolongations. La séance de tirs au but départage le tableau, tandis que le match reste nul pour le collectif. Les tirs de la séance ne sont pas des buts ordinaires.
- **Régularité et trophées.** La régularité vaut `10 × clip(minutes jouées / (0,80 × minutes disponibles de l’équipe))`. Le temps de jeu officiel inclut le temps additionnel enregistré et les prolongations. Les trophées valent `min(20, bonus admissibles × 20/14)` avec 4/2/4/8 pour championnat, coupe, C3 et C1. Un joueur doit avoir joué au moins 30 % des minutes disponibles de son équipe dans la compétition remportée.
- **Identité et départage.** Une candidature agrège les relevés d’un numéro de joueur dans la même équipe de saison. Le poste principal est la famille qui totalise le plus de minutes selon les postes inscrits dans les relevés, avec priorité A/M/D/G en cas d’égalité. Certains relevés rapides existants utilisent le poste naturel. Un recrutement ou un départ en cours de saison conserve les relevés déjà inscrits. Faute de dates sportives d’appartenance fiables, la régularité retient toute la saison de l’équipe. Le classement compare le score avant arrondi, puis les minutes, les apparitions, l’équipe et le numéro stable. Le lauréat conserve un score arrondi dans le champ entier historique des récompenses. Les arrêts, passes décisives et notes de match n’entrent pas dans le calcul.
- **Clôture et historique.** Une couverture historique insuffisante ou l’absence de candidat éligible permet de poursuivre la carrière sans Ballon d’Or international. Les récompenses déjà persistées sont conservées. Les carrières pilotes sans catalogue international conservent leur indice historique, avec deux apparitions et 120 minutes au minimum. Le journal publie l’article à la date d’ouverture de la nouvelle saison. Son détail lit le podium officiel de la saison concernée et distingue les carrières pilotes ainsi que les récompenses historiques dont seul le lauréat est enregistré.
- **Intégrité.** Une couverture absente ou signalée partielle empêche l’attribution. Une couverture déclarée complète alors que des relevés manquent ou contredisent le score officiel est une erreur. Il en va de même d’une édition étrangère persistée dont les rencontres ne correspondent pas aux inscrits attendus, ou d’une finale européenne officielle à égalité sans départage enregistré.
- **Préparation et révélation.** Une commande explicite du bilan peut préparer le Ballon d’Or international dès la fin des compétitions jouables. Elle utilise le verrou du club et enregistre le résultat sans publier d’article. La cérémonie révèle les cartes du podium enregistré de la troisième à la première place. Le joueur peut passer l’animation et revoir le résultat. En passant à la saison suivante, Coach réutilise la préparation ou l’exécute si nécessaire, puis publie l’article dans la transaction de transition. Le visionnage est facultatif. Le bouton de transition est désactivé pendant une demande de préparation effectuée depuis le bilan.
- **Podium historique.** Le classement officiel conserve jusqu’à trois entrées dans un instantané immuable du lauréat, avec version de schéma, formule, identités, statistiques par compétition et composantes du score avant arrondi. Les notes figées disponibles proviennent des snapshots adverses. Une note historique indisponible reste absente. Les anciennes récompenses restent consultables avec leurs seules données enregistrées. Une préparation sans lauréat distingue une couverture insuffisante d’une absence de joueur éligible.
- **Parcours du podium.** Après la révélation complète, le bilan permet de sélectionner chaque carte et affiche son score final ainsi que les résultats officiels de son club pour la saison du podium. Le rang de championnat et les tours atteints proviennent des compétitions de cette saison. Le parcours du club est indépendant du bonus de trophée individuel. Une compétition non disputée ou non simulée n’ajoute aucune ligne. Les composantes du score restent conservées dans l’instantané et consultables dans le journal.

Références — [Calcul du Ballon d’Or](../backend/src/main/java/com/malo/coach/calendar/CareerAwardService.java), [publication et podium](../backend/src/main/java/com/malo/coach/calendar/CareerCompetitionJournal.java), [tests de couverture et d’attribution](../backend/src/test/java/com/malo/coach/calendar/CareerCalendarSchemaTest.java).

## Supporters

Chaque club commence à zéro, y compris les clubs déjà créés lors de la mise à jour. Les anciens matchs et trophées ne sont pas recalculés. Le compteur ne descend jamais sous zéro et ne possède pas de plafond métier.

| Compétition | Victoire | Nul | Défaite | Titre |
| --- | ---: | ---: | ---: | ---: |
| Championnat | +150 | 0 | −50 | +3 000 |
| Coupe nationale | +200 | 0 | −50 | +2 000 |
| Ligue Europa | +250 | 0 | −50 | +5 000 |
| Ligue des champions | +500 | 0 | −50 | +10 000 |

- En rapide et en direct, le résultat compte à sa validation officielle. En cas de tirs au but, la séance détermine la victoire ou la défaite pour les supporters. Les statistiques historiques et les buts individuels suivent leurs règles habituelles.
- Une victoire ajoute 300 supporters si la note générale de l’adversaire est strictement supérieure à 83. Pour un adversaire réel, les deux modes utilisent la moyenne non arrondie des notes générales originales des onze titulaires au coup d’envoi. Pour un adversaire pilote, le bonus utilise toujours la note fixe du catalogue pilote. Le FC Valmont vaut 86 et donne le bonus. Le Stade Belval vaut 83. Les remplacements et événements du direct ne changent pas la référence. Si la note est inconnue, seul le barème normal s’applique. Le journal qualifie de la même façon en rapide et en direct une victoire au score contre un adversaire réel dont la moyenne originale dépasse celle du club d’au moins cinq points.
- Le titre de ligue rapporte son bonus quand tous les matchs du championnat sont officiels et que le club est premier au classement définitif. Le titre de coupe le rapporte dès la victoire en finale. Le bonus s’ajoute à la variation du match et ne peut être attribué qu’une fois par compétition et par saison. Le palmarès conserve ses propres conditions d’affichage.
- Les séries, les recrutements, les joueurs prestigieux, les récompenses individuelles, le stade et les finances ne génèrent aucune variation. Le nombre de supporters n’a aucun effet sur le jeu, l’affluence ou les finances.
- Le serveur conserve le compteur et un historique technique des variations demandées et appliquées. Chaque événement est identifié par le match ou par la compétition remportée. Le résultat, l’événement et le compteur partagent la même transaction. La réponse du club connecté expose `supportersCount` et sa lecture ne déclenche aucun recalcul.
- **Limite.** Les barèmes européens sont définis côté serveur en vue de leur intégration. Les compétitions correspondantes restent indisponibles.

Références — [Calcul et enregistrement des supporters](../backend/src/main/java/com/malo/coach/calendar/CareerSupporterService.java), [barèmes](../backend/src/main/java/com/malo/coach/calendar/SupporterCompetition.java), [migration](../backend/src/main/resources/db/migration/V27__track_club_supporters.sql).

## Économie du club

Le Moskito est la monnaie de Coach. Un nouveau club commence à zéro. Le solde est un nombre entier positif ou nul, conservé d’une saison à l’autre et exposé par `GET /api/clubs/me` dans le champ `balance`. La lecture du club ne déclenche aucun calcul.

| Compétition | Victoire | Titre |
| --- | ---: | ---: |
| Championnat | 25 | 1 000 |
| Coupe nationale | 15 | 500 |
| Ligue Europa | 50 | 2 500 |
| Ligue des champions | 100 | 10 000 |

- En rapide et en direct, le crédit intervient à la validation officielle. Un nul ou une défaite ne change pas le solde. En coupe, les tirs au but départagent le résultat économique. La note adverse ne donne aucun bonus.
- Les revenus utilisent les mêmes résultats sportifs que les supporters. Le titre de ligue est acquis au classement définitif après le dernier match de championnat. Le titre de coupe est acquis à la victoire en finale. La prime se cumule avec le gain du match et n’est créditée qu’une fois par compétition et par saison.
- Les variations économiques ont leur propre historique, identifié par le match gagné ou la compétition remportée. Le crédit et son historique partagent la transaction du résultat. Un dépassement de capacité du solde fait échouer la transaction sans crédit partiel.
- V28 conserve le solde d’ouverture des clubs existants et crée un historique vide. Le solde courant correspond au solde d’ouverture augmenté de la somme des transactions signées enregistrées depuis V28. Les matchs et titres déjà officiels ne sont pas crédités rétroactivement.
- Les améliorations du stade et les modèles payants de maillots sont achetés en Moskitos. Les packs restent gratuits. Les supporters et distinctions individuelles ne génèrent aucun revenu. Les salaires, les frais d’entretien, la billetterie et le sponsoring ne sont pas implémentés. Les barèmes européens sont définis pour une intégration future.

Références — [Attribution des revenus](../backend/src/main/java/com/malo/coach/calendar/CareerEconomyService.java), [barèmes](../backend/src/main/java/com/malo/coach/calendar/EconomyCompetition.java), [migration](../backend/src/main/resources/db/migration/V28__track_club_economy.sql).

## Stade

| Niveau | Capacité | Prix en Moskitos |
| --- | ---: | ---: |
| 1 — Stade municipal | 1 000 | 0 |
| 2 — Stade local | 5 000 | 1 000 |
| 3 — Stade régional | 15 000 | 5 000 |
| 4 — Stade professionnel | 35 000 | 20 000 |
| 5 — Stade international | 70 000 | 100 000 |

- Tout club commence au niveau 1, y compris les clubs présents lors de V29. Le nom personnalisé et le niveau sont conservés entre les saisons.
- Le club peut acheter uniquement le niveau immédiatement supérieur, au prix officiel du serveur. L’achat exige un solde suffisant et devient définitif dès sa validation. Le niveau 5 est le maximum. Répéter une demande visant le niveau déjà atteint renvoie l’état actuel sans débit. Demander un niveau inférieur est refusé.
- Le paiement, le niveau et la transaction économique sont enregistrés ensemble sous le verrou du club. Le stade n’a pas d’effet sur les résultats, les supporters ou les revenus. Aucun seuil de supporters ni aucune gestion d’affluence ne s’appliquent.
- **Provisoire.** Vie du club et Boutique affichent encore leur catalogue de démonstration. La progression persistante et l’achat sont disponibles via l’API du backend.

Références — [Catalogue officiel](../backend/src/main/java/com/malo/coach/club/StadiumCatalog.java), [contrat HTTP de la boutique](club-shop-api.md).

## Maillots du club

| Modèle | Identifiant | Prix en Moskitos |
| --- | --- | ---: |
| Classique | `classique` | 2 500 |
| Rayures | `rayures` | 2 500 |
| Diagonale | `diagonale` | 2 500 |
| Bande latérale | `bande-laterale` | 3 000 |
| Bicolore | `bicolore` | 3 000 |
| Bandes horizontales | `bandes-horizontales` | 3 500 |
| Bande centrale | `bande-centrale` | 4 000 |
| Chevron | `chevron` | 5 000 |
| Épaules contrastées | `epaules-contrastees` | 6 000 |
| Damier | `damier` | 7 500 |

- Le maillot choisi à la création devient l’unique possession initiale et le maillot actif. Tout autre modèle s’acquiert au prix du catalogue. V30 reprend chaque maillot historique actif et sa palette, sans débit. V41 ajoute la palette du blason en conservant les identifiants, possessions, palettes de maillots, soldes et maillots actifs existants.
- Chaque club peut posséder un seul exemplaire de chaque modèle. Le joueur choisit les trois couleurs hexadécimales lors de l’achat et le logo reste celui du club. L’achat conserve le maillot actif. Le prix officiel, le débit et la possession sont validés ensemble sous le verrou du club. Répéter un achat renvoie la collection sans débit ou changement de palette.
- Le joueur peut activer gratuitement tout maillot possédé. L’équipe porte un seul maillot à la fois, avec la palette de cette possession. Les modèles et le choix actif sont conservés entre les saisons, après actualisation et après reconnexion. Le choix n’a aucun effet sur la simulation.
- La revente, la modification ultérieure des palettes, les maillots extérieurs et les modèles collectors restent indisponibles. L’activation et l’achat sont disponibles via l’API du backend.

Références — [Catalogue](../backend/src/main/java/com/malo/coach/club/KitCatalog.java), [migration des possessions](../backend/src/main/resources/db/migration/V30__track_club_kits.sql), [contrat HTTP de la boutique](club-shop-api.md#maillots).
