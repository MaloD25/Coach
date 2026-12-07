# PERF-05C — Validation du Ballon d’Or international

## Contrôles d’intégrité

- Une couverture absente ou signalée partielle rend l’attribution indisponible. Une couverture déclarée complète sans score officiel, avec des relevés manquants, une provenance incompatible ou des buts contradictoires est une incohérence. Le calcul signale alors une exception métier et la transaction de clôture est annulée.
- Une édition étrangère absente peut rendre le dossier incomplet. Pour chaque édition présente, les deux équipes de chaque rencontre doivent être inscrites et le nombre de rencontres doit correspondre à un aller-retour complet entre les inscrits. La reconstruction utilisée par la clôture vérifie également les résultats officiels et les performances avant de fournir le champion.
- Une finale européenne officielle à égalité exige un départage. Le calcul utilise les buts officiels, prolongations comprises. La séance peut désigner le champion sans transformer le nul en victoire dans le calcul collectif ou ajouter des buts aux relevés.
- Les contrôles d’identité agrègent par équipe de saison et numéro stable. Les tests existants vérifient la conservation des relevés après retrait du snapshot. La régularité utilise les minutes disponibles de l’équipe pour toute la saison, y compris les non-sélections. Le poste principal est calculé d’après les minutes des postes inscrits dans les relevés. Un changement ponctuel a peu d’effet hors égalité, tandis qu’un changement soutenu peut modifier la famille. Aucun historique de recrutement ni règle de poste supplémentaire n’a été introduit.

## Isolation et transactions

La transition utilise l’utilisateur authentifié et son club courant. Elle n’accepte aucun identifiant de carrière fourni par le client. Le journal est privé et résolu à partir du compte authentifié. Le test de lecture vérifie qu’un paramètre d’un autre club ne change pas la sélection. Les tests SQL contrôlent aussi les lectures avec un autre propriétaire ou une autre saison. Cette revue est limitée à ces parcours.

Le scénario PostgreSQL sans Europe reprend la vérification de la concurrence, du verrou et du rollback. Il provoque des échecs au milieu de la simulation étrangère, à l’écriture du lauréat, à l’écriture de l’article et au démarrage de la saison suivante. L’ancienne saison reste active après les échecs et le rejeu concurrent produit une seule transition et un seul lauréat. Les tests existants continuent de couvrir la récompense pilote, les anciennes migrations et les références européennes historiques.

## Données disponibles pour PERF-06

| Information | Persistance actuelle |
|---|---|
| Saison, portée de stockage, distinction et date | Colonnes de `career_player_awards`. La portée `ALL` ne distingue pas le calcul pilote de l’international. |
| Lauréat | Équipe de saison, numéro de joueur, nom, club, poste, apparitions, buts, clean sheets et score entier arrondi. Le rang 1 est implicite. |
| Deuxième et troisième places | Noms et clubs dans le texte de l’article, avec leur rang affiché. Aucune identité structurée ni score propre. |
| Minutes, titres admissibles et quatre composantes | Utilisés dans le calcul. Absents du snapshot de récompense persistant. |
| Version de formule et périmètre pilote ou international | Absents de la récompense persistée. |

Pour PERF-06, prévoir une migration additive et un snapshot inséré dans la même transaction que le lauréat et l’article. Un champ JSONB nullable sur la récompense permet de conserver un contrat versionné et immuable, avec le périmètre, la version de formule, et une liste ordonnée de candidats. Chaque entrée devrait conserver l’équipe de saison et le numéro stable, les libellés historiques, le poste, le rang, les statistiques, les trophées et les scores avec la précision retenue. Un top 3 suffit au podium. Un top 5 ajoute deux lignes au document, à valider selon la présentation prévue. Préserver la valeur absente pour l’existant afin d’afficher les seules données historiques disponibles. Une table enfant permettrait des filtres ou des agrégations SQL sur les candidats, au prix d’une contrainte et d’une structure supplémentaires. Aucune migration d’affichage n’a été créée dans PERF-05C.

## Transition avec une édition européenne

Le test ciblé a joué une saison de carrière avec des effectifs synthétiques de 11 joueurs par club, répartis dans les cinq championnats. Le club utilisateur commence en Ligue Europa. La saison comporte **452 rencontres officielles et 9 944 relevés**, dont 360 rencontres étrangères et 29 rencontres de C3. Elle a produit **154 candidats éligibles** et un lauréat persisté. Sur PostgreSQL 17 via Testcontainers, la transition a pris **3,68 s** dans la transaction du test, hors commit. La lecture et les agrégations ont pris **93,7 ms** et le classement **8,4 ms**. Le test utilise de vrais parcours de Coach avec des joueurs synthétiques. Le résultat varie avec les tirages de la carrière de test.

| Rang | Joueur synthétique / club | Poste | Matchs | Minutes | Buts | Clean sheets | Titres | Individuel | Collectif | Régularité | Trophées | Total |
|---:|---|---|---:|---:|---:|---:|---|---:|---:|---:|---:|---:|
| 1 | Spain G / Spain 546 | G | 22 | 1 980 | 0 | 13 | Championnat | 40,46 | 8,02 | 10 | 5,71 | **64,19** |
| 2 | Spain DC, n° 102 / Spain 546 | DC | 22 | 1 980 | 2 | 13 | Championnat | 34,65 | 8,02 | 10 | 5,71 | **58,38** |
| 3 | England G / England 35 | G | 22 | 2 014 | 0 | 9 | Championnat | 31,36 | 7,49 | 10 | 5,71 | **54,57** |
| 4 | Spain DG / Spain 546 | DG | 22 | 1 980 | 1 | 13 | Championnat | 30,31 | 8,02 | 10 | 5,71 | **54,05** |
| 5 | Spain DC, n° 103 / Spain 546 | DC | 22 | 1 980 | 1 | 13 | Championnat | 30,31 | 8,02 | 10 | 5,71 | **54,05** |

Le test vérifie séparément le bonus du vainqueur de C3. Il rejoue ensuite le calcul sur une finale de test avec un but de prolongation de chaque côté et une victoire extérieure 5–4 aux tirs au but. Les deux buts ordinaires sont couverts par les relevés. Le bonus C3 revient au vainqueur de la séance et le finaliste perdant ne l’obtient pas. Sans séance enregistrée, le score officiel à égalité est signalé comme incohérent.

La campagne ne consulte aucune carrière utilisateur et ne valide pas la distribution des lauréats sur le catalogue complet. La configuration ne contient pas une édition entière de C1 et de C3 dans la même saison source. Le score utilise les postes mémorisés dans les relevés, ce qui le rend indépendant du poste catalogue courant. La détection d’une modification soutenue de poste reste une question de règle sportive. L’affichage Angular des prolongations et la présentation historique du podium sont hors périmètre.
