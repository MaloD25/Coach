# PERF-05A — Calibration du Ballon d’Or international

## Décision proposée

Garder **A, la normalisation par seuils**, comme référence de discussion pour PERF-05B. Ses paramètres sont auditables, indépendants du meilleur candidat et moins liés au champion de C1 que ceux de B. Suspendre le choix définitif des seuils jusqu’à une validation avec des compositions, des minutes et des résultats plus proches de carrières jouées. Les trois formules donnent une chance de gagner à chaque poste dans les scénarios contrôlés. Sur les 12 saisons simulées, toutes favorisent les joueurs titrés. A et C avantagent aussi les gardiens, tandis que B concentre davantage le podium sur les attaquants et les champions de C1.

Conserver pour la prochaine comparaison le barème cible **55 / 15 / 10 / 20**, la régularité plafonnée à 80 % et les trophées normalisés. Le bonus brut constitue un témoin utile. Il réduit le poids effectif de la catégorie sous les 20 points validés. Les résultats actuels ne permettent pas de fixer un seuil de défense définitif.

## Référence réellement utilisée par Coach

- Lors du passage à la saison suivante, `CareerAwardService.nextSeason` et le journal utilisent les résultats de la saison terminée. Le filtre `NOT f.foreign_fixture` conserve le championnat et la coupe utilisateur ainsi que les compétitions européennes effectivement jouées. Le périmètre doit être officiel et couvert. Il faut au moins deux apparitions et 120 minutes.
- Par relevé, la formule ajoute `min(buts, 3) × (8, 6, 5, 4)` selon G/D/M/A. À partir de 60 minutes, elle ajoute un clean sheet valorisé `(5, 4, 2, 0)` ainsi que 2 points pour une victoire ou 1 pour un nul. La finale de la coupe nationale double ces points. Le champion national et le vainqueur de coupe donnent respectivement 4 et 5 points aux joueurs ayant participé à cette compétition. Le classement compare les points, les minutes, les apparitions, l’équipe et l’identifiant du joueur.
- Le témoin local reproduit ce calcul sur les rencontres synthétiques non étrangères. Le témoin international élargit la sélection des rencontres et garde les bonus du championnat et de la coupe de l’utilisateur, pour isoler l’effet du périmètre. Ce sont des répliques hors ligne du calcul SQL.

## Données et identité

Les scores et les séances sont stockés sur la rencontre. Les relevés fournissent identité, équipe, poste assigné, minutes, buts et arrêts si disponibles. La couverture et la provenance sont persistées séparément. Les apparitions sont déduites des minutes positives. Un clean sheet suit la convention existante **60 minutes et aucun but encaissé par l’équipe sur le match entier**. Les données sont insuffisantes pour une mesure équivalente des arrêts, des passes décisives, des tacles ou des notes de match. Le modèle expérimental laisse ces variables hors calcul.

Pour PERF-05B, agréger par **saison, équipe de saison et numéro de joueur**. Au sein d’une équipe, championnat et Europe partagent cette identité. Les adversaires utilisent l’identifiant du snapshot. Le joueur du club utilisateur utilise l’identifiant catalogue de son membre. Un joueur catalogue présent dans les deux représentations peut donc avoir deux candidatures distinctes. Les relevés déjà inscrits restent exploitables après un départ. Le poste principal d’un joueur polyvalent doit être validé avant intégration : on propose le poste dominant en minutes, avec un départage stable. Le jeu actuel privilégie le poste du dernier relevé, ce qui ferait dépendre le résultat des dates techniques étrangères.

Le dénominateur testé regroupe les minutes officielles de **tous les matchs de l’équipe**, y compris les non-sélections. Le roster courant `club_players` ne fournit aucun historique d’appartenance. Pour une recrue, cette convention peut compter des matchs antérieurs à son arrivée. Réduire la fenêtre à partir de la première apparition confondrait arrivée et non-sélection. Pour PERF-05B, valider soit le dénominateur saison équipe entier avec cette limite, soit un historique d’appartenance fiable lorsque les données le permettent.

## Formules

On note `clip(x) = min(1,max(0,x))`. Les coefficients `w` sont 1 en championnat, 0,80 en coupe, 1,30 en C3 et 1,75 en C1. Le coefficient intervient une fois par contribution : buts dans l’offensive, indicateur défensif dans la défense, résultat dans le collectif. Les dénominateurs de minutes et de matchs conservent leurs valeurs brutes. Ni la note générale ni le nom ne donnent de points.

### Individuel sur 55

Par poste, le budget offensif `O` vaut 0 / 20 / 35 / 55 et le budget défensif `55−O`. Pour les défenseurs, milieux et attaquants, le seuil de volume `T` vaut 8 / 17 / 34 buts pondérés. Le gardien a un budget offensif nul.

- `V = clip(Σ(w × buts) / T)`
- `E = clip(90 × Σ(w × buts) / minutes / (T / 32))`
- Pour les `n` matchs d’au moins 60 minutes, `U = Σ[w × (0,60 × (clean−0,30) + 0,40 × (1,35−encaissés)/2)] / max(18,n)` et `D = clip(0,30 + U/0,47)`.
- **A** donne `O × V + (55−O) × D`.
- **B** remplace V et D par un mélange du score fixe et du rang relatif. Pour chaque famille de taille `n Poste`, `α = n Poste/(n Poste+30)`. Le percentile intermédiaire vaut `(nombre strictement derrière + moitié des égaux)/n Poste`. Scores offensif et défensif deviennent `(1−α) × V + α × percentile(Σ(w × buts))` et `(1−α) × D + α × percentile(U)`. Le poids du percentile diminue donc pour les petits groupes.
- **C** donne `O × (0,60 × V + 0,40 × E) + (55−O) × D`.

### Collectif, régularité et trophées

- **Collectif sur 15** : `15 × clip(Σ(w × résultat) / (3,75 × n))` pour les matchs d’au moins 60 minutes, avec 3/1/0 et zéro si le dénominateur est nul. Le témoin par minutes remplace la somme par `Σ(w × résultat × minutes)` et `n` par les minutes totales. Une entrée tardive peut alors contribuer au prorata. Une bonne performance dans une défaite conserve sa valeur individuelle. Chaque manche d’un aller-retour contribue. Le score officiel, prolongations comprises, détermine le résultat du match. Une séance de tirs au but départage le tableau, et le match reste nul pour le collectif. Les prolongations de la campagne synthétique sont absentes ; cette règle doit être testée sur des données de carrière.
- **Régularité sur 10** : `10 × clip(minutes / (0,80 × minutes disponibles))`. Témoin linéaire : `10 × clip(minutes / minutes disponibles)`. Une seule apparition compte par rencontre, même après prolongations.
- **Trophées sur 20** : `min(20, somme des bonus admissibles × 20/14)` avec 4/2/4/8. Témoin brut : somme sans facteur. Le seuil exact de 30 % compare les minutes du joueur à celles de son équipe dans la compétition. La normalisation donne 5,71 / 2,86 / 5,71 / 11,43 points. L’absence de coupes étrangères retire ainsi au maximum 2,86 points accessibles ; aucun trophée compensatoire n’est ajouté.
- Le tri compare la somme avant arrondi, puis les minutes, les apparitions, l’identifiant d’équipe et l’identité stable du joueur. Les seuils de 1 800 minutes et 20 apparitions sont cumulatifs. Le prototype vérifie en plus que toutes les éditions attendues ont des rencontres officielles couvertes.

## Reproduction et protocole

Avec JDK 25 et Python 3.10 ou plus récent, depuis la racine du dépôt :

~~~powershell
Push-Location backend
.\mvnw.cmd verify
Pop-Location
python -B scripts/awards/calibrate.py --self-test
python -B scripts/awards/calibrate.py --output "$env:TEMP/coach-perf05a"
~~~

Cette commande compile la passerelle dans un répertoire temporaire, charge les classes Java de Coach compilées et génère `metrics.json` et `podiums.csv`. Le CSV conserve les composantes et, par compétition, les apparitions, minutes, buts et clean sheets dans cet ordre. Chaque formule lit les mêmes relevés d’une saison. La campagne utilise un seul tirage Java par match.

La campagne couvre **12 saisons synthétiques, 19 150 matchs et 421 300 relevés**, avec les graines **50301–50312**. Les graines 50301–50306 forment le lot de calibration, les six suivantes le lot d’évaluation ; les seuils exploratoires ont été fixés avant les deux lots. Les cinq pays alternent, avec quatre saisons chacune pour un club engagé en C1, en C3 ou sans Europe. Les niveaux alternent entre dispersion forte avec favoris et niveaux plus resserrés. Le championnat utilisateur compte huit équipes, les divisions étrangères 18 ou 20. Les tableaux synthétiques comptent 101 matchs en C1, 29 en C3 et 7 en coupe nationale.

Le score et la répartition des buts viennent de `MatchScoreSimulator` et `SimulatedGoalAllocator`. Les effectifs, compositions, forces de groupe, qualifications et calendriers expérimentaux sont synthétiques. La force est la moyenne des onze notes. Les adversaires jouent avec un onze fixe et le club utilisateur alterne titulaires et réservistes. Le tirage européen expérimental n’applique pas les contraintes de répartition de la carrière. Les égalités en élimination sont tranchées aléatoirement sans but fictif, sans jouer des prolongations ou des tirs au but détaillés. Il n’y a ni accès PostgreSQL pour la campagne, ni catalogue réel, ni séries mensuelles, ni données API-Football. Les validations backend, distinctes de la campagne et de ses temps, utilisent les conteneurs de test existants.

## Résultats

Les 10 783 candidatures éligibles aux nouvelles formules se répartissent en 981 G (9,10 %), 3 919 D (36,34 %), 2 941 M (27,27 %) et 2 942 A (27,28 %). Sur 22 396 représentations potentielles, 11 066 n’ont jamais joué et 547 ont joué sans atteindre les deux seuils. Les deux seuils coïncident à 90 minutes par match dans cette campagne. Des tests contrôlés séparent leurs effets.

| Formule | Éligibles | Vainqueurs G/D/M/A | Podiums G/D/M/A | Club utilisateur | Clubs étrangers | Vainqueurs C1 | Sans titre | Écart moyen 1er–2e |
|---|---:|---|---|---:|---:|---:|---:|---:|
| Référence locale | 5 544 | 2/5/4/1 | 8/15/10/3 | 2 | 0 | 3 | 3 | 5,00 de l’ancien indice |
| Référence internationalisée | 11 330 | 3/6/2/1 | 5/26/3/2 | 0 | 12 | 3 | 6 | 4,25 de l’ancien indice |
| A | 10 783 | 6/1/3/2 | 11/7/9/9 | 1 | 9 | 8 | 0 | 2,93 |
| B | 10 783 | 3/1/3/5 | 4/7/9/16 | 0 | 10 | 11 | 0 | 1,44 |
| C | 10 783 | 7/2/2/1 | 15/8/8/5 | 1 | 9 | 7 | 0 | 4,08 |

Vainqueurs par division, ordre France / Angleterre / Espagne / Allemagne / Italie : **3/3/1/3/2 pour A et C**, **3/3/2/2/2 pour B**. Sur les six saisons d’évaluation, A et C donnent 3 G, 1 D et 2 M. B donne 1 G, 1 D, 2 M et 2 A. Le faible effectif ne justifie aucune cible de répartition.

Étendre seulement le périmètre de l’ancien indice donne tous les lauréats aux clubs étrangers, dont six défenseurs et six joueurs sans titre. L’ancien indice additionne des contributions et donne plus de poids au volume de matchs, plus élevé dans les divisions étrangères.

| Composante | Min / moyenne / max |
|---|---|
| Individuel A | 0,00 / 16,21 / 55,00 |
| Individuel B | 0,10 / 26,23 / 54,81 |
| Individuel C | 0,00 / 15,62 / 55,00 |
| Collectif | 1,42 / 5,77 / 12,45 |
| Régularité plafonnée | 9,26 / 10,00 / 10,00 |
| Trophées normalisés | 0,00 / 0,55 / 17,14 |

### Exemple de podiums, graine 50307, carrière anglaise et club utilisateur en C1

| Formule | Rang | Joueur synthétique / poste | Matchs / min | Buts / CS | Titres | Individuel / collectif / régularité / trophées | Total |
|---|---:|---|---|---|---|---|---:|
| A | 1 | D2-C1-J1 / G | 22 / 1 980 | 0 / 10 | L + N | 48,53 / 10,72 / 10 / 8,57 | 77,82 |
| A | 2 | D4-C12-J1 / G | 34 / 3 060 | 0 / 18 | L | 51,81 / 9,18 / 10 / 5,71 | 76,70 |
| A | 3 | D3-C4-J9 / AG | 51 / 4 590 | 23 / 17 | C1 | 42,06 / 9,25 / 10 / 11,43 | 72,74 |
| B | 1 | D3-C4-J9 / AG | 51 / 4 590 | 23 / 17 | C1 | 53,30 / 9,25 / 10 / 11,43 | 83,98 |
| B | 2 | D3-C4-J10 / BU | 51 / 4 590 | 18 / 17 | C1 | 51,66 / 9,25 / 10 / 11,43 | 82,35 |
| B | 3 | D3-C4-J11 / AD | 51 / 4 590 | 17 / 17 | C1 | 50,76 / 9,25 / 10 / 11,43 | 81,44 |
| C | 1 | D2-C1-J1 / G | 22 / 1 980 | 0 / 10 | L + N | 48,53 / 10,72 / 10 / 8,57 | 77,82 |
| C | 2 | D4-C12-J1 / G | 34 / 3 060 | 0 / 18 | L | 51,81 / 9,18 / 10 / 5,71 | 76,70 |
| C | 3 | D4-C3-J1 / G | 42 / 3 780 | 0 / 24 | — | 53,47 / 8,69 / 10 / 0 | 72,16 |

### Sensibilité et biais

- Les coefficients changent **5 lauréats sur 12** lorsque tous valent 1 dans C. Le nombre de lauréats champions de C1 passe de 7 à 4, avec les mêmes résultats sportifs et trophées. Cet écart mesure la contribution conjointe de la pondération individuelle et collective.
- Les trophées bruts changent **2 lauréats** de C. Un joueur sans titre gagne avec le témoin brut, aucun avec les trois barèmes complets. Le test contrôlé fait gagner un attaquant étranger exceptionnel sans titre et montre qu’à performances identiques un titre acquis au seuil admissible départage deux joueurs. La coupe manque à 10 142 candidatures étrangères éligibles par conception.
- Les joueurs éligibles du club utilisateur disputent en moyenne **84,4 %** des minutes de leur équipe, contre **100 %** pour les titulaires adverses éligibles. La régularité linéaire change un vainqueur de C et le club utilisateur perd sa seule victoire. Le plafond de 80 % neutralise presque entièrement la catégorie dans ce jeu de données. Le collectif calculé par minutes conserve tous les vainqueurs, ce qu’expliquent les matchs de 90 minutes sans remplacement du modèle.
- Chez les gardiens et défenseurs, la corrélation des taux de clean sheets et des points collectifs pondérés par match est de **0,725**. Cela indique une forte dépendance au collectif. À 18 ou 20 clubs, le volume de buts est mécaniquement plus accessible qu’en championnat utilisateur de 14 matchs. L’efficacité de C réduit cet effet pour certains joueurs et peut aussi favoriser les gardiens via la composante défensive dominante.
- Faire varier de ±5 % les seuils de buts et l’échelle défensive de C change respectivement **1 et 0 lauréat**. Le chevauchement moyen du top 10 est de 9,67 et 9,50 joueurs. Une observation extrême ajoutée par poste à la distribution de B change **1 lauréat** et laisse 9,75 noms en commun dans le top 10 en moyenne.
- Des joueurs du même club partagent beaucoup de signal défensif. La note intervient indirectement dans la force et l’allocation des buts. L’absence de passes décisives et de notes nuit à la comparaison des rôles créateurs et défensifs. La campagne ne permet pas de mesurer les écarts entre direct et simulation rapide, ni un effet causal du nombre de journées isolé du calendrier national. Les 12 saisons ne suffisent pas à quantifier la stabilité en conditions réelles.

## Proposition pour PERF-05B

1. Préserver toute récompense déjà enregistrée. Construire une lecture isolée des scores officiels, relevés, couvertures, titres et minutes par compétition pour la saison terminée.
2. Exiger les quatre divisions étrangères attendues, leurs calendriers complets et leurs relevés cohérents, ainsi que les compétitions nationales et européennes effectivement jouées. Une compétition absente par conception n’est pas obligatoire. Contrôler le calendrier et la couverture par compétition avant de classer. Les tests de la campagne refusent une édition absente ou un match non couvert.
3. Calculer et départager avec un composant pur, puis réutiliser les mécanismes transactionnels d’écriture et de publication existants. Maintenir le calcul historique pour la Ligue pilote si ce choix est validé. Pour une carrière internationale incomplète, conserver l’historique et signaler l’absence de récompense internationale ; tout éventuel trophée de repli doit être présenté comme tel.
4. Valider les seuils et l’échelle défensive, la part offensive de chaque poste, le traitement des recrues, la définition du poste dominant et le périmètre des minutes de prolongation. Tester en priorité davantage de carrières jouées, des remplacements et des compétitions à volume inégal. Choisir ensuite les paramètres, sans quota de vainqueurs par poste.
