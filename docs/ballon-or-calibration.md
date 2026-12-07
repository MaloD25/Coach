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
python -B scripts/awards/calibrate.py --campaign coach-perf05a
~~~

Le nom de campagne contient de 1 à 64 caractères ASCII. Il commence par une lettre ou un chiffre et peut ensuite contenir des lettres, des chiffres, des tirets et des underscores. Chaque exécution crée un nouveau répertoire privé dans le dossier temporaire du système et affiche le chemin des résultats.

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

## PERF-05A-FINAL — Seuils par poste

### Campagne et choix expérimental

La nouvelle campagne couvre **100 saisons synthétiques, 159 460 matchs et 3 508 120 relevés**. Les données sportives et les limites sont celles du protocole précédent. Les 12 saisons historiques (50301–50312) ont été reproduites une fois par exécution de la campagne principale. Les 60 graines 50401–50460 constituent le premier lot indépendant. Le réglage choisi uniquement sur les 12 premières saisons, **A2-22-14-0,57**, a échoué à généraliser. Après lecture des 60 résultats, **A2-26-14-0,57** a été retenu pour confirmation en raison de sa proximité à la cible et de sa simplicité. Les paramètres ont été figés avant les 28 graines inédites 50501–50528. La confirmation est donc le seul lot indépendant du choix final de ce réglage. Les 88 saisons présentées ensemble restent descriptives.

~~~powershell
python -B scripts/awards/calibrate_final.py --campaign coach-perf05a-final
python -B scripts/awards/calibrate_final.py --confirmation --campaign coach-perf05a-confirmation
~~~

Chaque exécution produit des top 5 détaillés en CSV et des indicateurs par lot et variante en JSON. La campagne principale compare 35 réglages sur les mêmes relevés. Le choix initial minimise la somme des écarts quadratiques à 60/25/10/5 parmi les réglages qui passent les cas métier. Les courbes linéaires sont prioritaires à égalité. La confirmation compare les réglages préannoncés et des contre-factuels. Les expériences restent hors CI.

### Origine du déséquilibre

La référence A0 donne aux gardiens **55 points issus du seul signal défensif**, contre 35 aux défenseurs et 20 aux milieux. Avec l’échelle 0,47, le plafond est atteint dès que le signal défensif agrégé `U` défini plus haut atteint **0,329**. Ensuite, les victoires et les trophées valorisent souvent à nouveau le même contexte favorable. Le taux de clean sheets et les points collectifs pondérés avaient une corrélation de 0,725 en PERF-05A. Les titulaires fixes du championnat étranger maximisent par ailleurs la régularité. Côté attaque, les 34 buts pondérés nécessaires au plafond sont exigeants sur ce calendrier.

Sur les 60 nouvelles saisons, A0 donne **31 gardiens au plafond individuel sur 4 899 éligibles** (0,63 %) et **6 attaquants sur 14 690** (0,04 %). Les meilleurs gardiens cumulent donc beaucoup plus souvent plafond individuel et avantages collectifs. A2-26-14-0,57 ramène ces nombres à **3 gardiens et 42 attaquants**, soit 0,06 % et 0,29 %. Les seuils seuls modifient l’accès aux points. Le maximum individuel reste 55 pour chaque poste.

### Modèles testés et résultats

- **A0** : équations de A et paramètres historiques.
- **A1** : multiplication de l’échelle défensive des G et D par 1,10 / 1,20 / 1,30 / 1,40. Augmenter l’échelle rend plus difficile la progression défensive au-dessus du point neutre.
- **A2** : seuils offensifs A = 22/26/30, M = 11/14, D = 6. Échelles défensives G = 0,57/0,70/0,83, D = 0,58 et M = 0,50. Progression linéaire et plafonnée.
- **A3** : mêmes seuils offensifs testés, avec 85 % de volume et 15 % d’efficacité. Le terme d’efficacité vaut `clip(2880 × buts pondérés / (T × minutes))`. Échelles défensives G/D/M = 0,54/0,54/0,50. Le terme défensif borné est élevé à la puissance 1,30 ou 1,65 pour G, 1,20 pour D et 1 pour M.

Toutes les valeurs suivantes sont données dans l’ordre **A / M / D / G**.

| Variante | Calibration · 12 | Premier lot · 60 | Confirmation · 28 |
|---|---:|---:|---:|
| A0 | 2 / 3 / 1 / 6 | 10 / 10 / 7 / 33 | 3 / 3 / 4 / 18 |
| A1 +10 % | 2 / 5 / 1 / 4 | 12 / 16 / 9 / 23 | — |
| A1 +20 % | 3 / 5 / 1 / 3 | 16 / 20 / 9 / 15 | — |
| A1 +30 % | 3 / 6 / 1 / 2 | 16 / 25 / 8 / 11 | — |
| A1 +40 % | 3 / 6 / 1 / 2 | 17 / 26 / 8 / 9 | — |
| A2-22-14-0,57 | 8 / 3 / 0 / 1 | 49 / 8 / 1 / 2 | 21 / 3 / 1 / 3 |
| **A2-26-14-0,57** | **7 / 4 / 0 / 1** | **37 / 15 / 3 / 5** | **18 / 5 / 1 / 4** |
| A3-26-14-1,65 | 7 / 4 / 0 / 1 | 33 / 17 / 5 / 5 | 15 / 7 / 2 / 4 |

Pour A2-26-14-0,57, les 88 saisons totalisent **62,5 % / 22,7 % / 4,5 % / 10,2 %**, face à la cible **60 / 25 / 10 / 5**. Les attaquants sont majoritaires et les milieux deuxièmes dans les deux lots. La hiérarchie défenseurs devant gardiens reste non atteinte. Sur la confirmation indépendante, les fréquences sont **64,3 / 17,9 / 3,6 / 14,3 %**, avec des intervalles Wilson à 95 % de **45,8–79,3 / 7,9–35,6 / 0,6–17,7 / 5,7–31,5 %**. Ce sont des intervalles descriptifs pour les graines de ce modèle. Ils ne mesurent pas la représentativité du football réel.

La confirmation compte **25 097 éligibles**, dont 6 845 A (27,27 %), 6 845 M (27,27 %), 9 128 D (36,37 %) et 2 279 G (9,08 %). Le rapport part des victoires / part des éligibles vaut **2,36 / 0,65 / 0,10 / 1,57**. Le podium cumulé est **40 / 20 / 17 / 7**, le top 10 cumulé **127 / 61 / 58 / 34**. Les moyennes individuelles sont **20,78 / 18,81 / 17,27 / 17,56** sur 55. Les quatre postes atteignent 55, pour **18 / 2 / 2 / 6** candidatures. Les médianes du meilleur score de chaque poste par saison sont **77,48 / 73,01 / 70,66 / 71,50**. L’écart moyen entre les deux premiers est **3,88**. Dix-huit vainqueurs ont la C1, trois n’ont aucun trophée et un seul représente le club utilisateur.

Sur le lot de confirmation, avec A2 recommandé, retirer le prestige change **14 vainqueurs sur 28**, utiliser les trophées bruts en change **3**, retirer les trophées en change **13**, et passer la régularité en linéaire n’en change **aucun**. La C1 passe de 18 à 9 vainqueurs si on neutralise les coefficients, à trophées constants. Les cas maîtrisés montrent que les quatre postes peuvent gagner, qu’un attaquant exceptionnel sans titre dépasse un gardien ordinaire champion, que la C1 valorise une production comparable, et que les seuils, la couverture et les bornes restent respectés.

### Top 5 moyen sur les 100 saisons

Chaque ligne agrège un rang plutôt qu’un joueur fictif commun aux carrières. La moyenne inclut le lot de calibration pour répondre à la demande sur l’ensemble des saisons.

| Rang | Score moyen | A | M | D | G |
|---:|---:|---:|---:|---:|---:|
| 1 | 79,95 | 62 | 24 | 4 | 10 |
| 2 | 76,25 | 47 | 28 | 16 | 9 |
| 3 | 73,83 | 39 | 26 | 24 | 11 |
| 4 | 72,08 | 38 | 27 | 21 | 14 |
| 5 | 70,74 | 42 | 23 | 23 | 12 |

Exemple de la graine indépendante **50501**, avec A2-26-14-0,57.

| Rang | Joueur synthétique / poste | Matchs / min | Buts / CS | Titre | Individuel / collectif / régularité / trophées | Total |
|---|---|---:|---:|---|---|---:|
| 1 | D4-C5-J6 / MC | 47 / 4 230 | 15 / 21 | C1 | 49,99 / 10,00 / 10 / 11,43 | 81,41 |
| 2 | D4-C5-J10 / BU | 47 / 4 230 | 18 / 21 | C1 | 49,18 / 10,00 / 10 / 11,43 | 80,61 |
| 3 | D5-C5-J10 / BU | 51 / 4 590 | 25 / 26 | L | 55,00 / 9,69 / 10 / 5,71 | 80,40 |
| 4 | D3-C1-J8 / MC | 46 / 4 140 | 16 / 24 | L | 53,59 / 10,24 / 10 / 5,71 | 79,54 |
| 5 | D4-C1-J8 / MC | 42 / 3 780 | 12 / 25 | L | 53,75 / 9,48 / 10 / 5,71 | 78,94 |

### Paramètres proposés pour validation métier

Retenir **A2-26-14-0,57** comme proposition d’intégration simple, avec une réserve sur la rareté relative des gardiens et défenseurs. A3 reste un témoin utile si l’efficacité offensive et une courbe défensive plus progressive deviennent prioritaires. Le réglage recommandé conserve le volume pondéré, le plafond et les quatre budgets. Les notes générales n’interviennent que dans la génération des performances.

- Pour A/M/D/G, budgets offensifs **55/35/20/0**, seuils de buts pondérés **26/14/6/sans objet** et échelles défensives **sans objet/0,50/0,58/0,57**. L’individuel vaut `O × clip(buts pondérés / T) + (55−O) × clip(0,30 + U / échelle)`. Ici `U` est le signal défensif exact défini dans la section précédente. Les seuils `U` du plafond défensif sont 0,350 pour M, 0,406 pour D et 0,399 pour G. Le taux de clean sheets seul ne suffit pas à définir le seuil, puisque les buts encaissés et la compétition y contribuent.
- Conserver le collectif, la régularité plafonnée à 80 %, la normalisation des trophées, le seuil de 30 %, les 1 800 minutes et les 20 apparitions tels que spécifiés plus haut. Une séance départage le tableau, et sa rencontre reste nulle pour le collectif. Les minutes de prolongation effectivement disponibles comptent dans les dénominateurs. Comparer les totaux sans arrondi, puis les minutes, les apparitions, l’équipe et l’identifiant stable.
- Pour un polyvalent, proposer la famille majoritaire en minutes de poste assigné, avec ordre fixe **A, M, D, G** à égalité. Calculer l’ensemble des relevés avec cette famille principale. Le choix ne dépend ni du dernier match ni de la famille qui maximise le total. Un changement ponctuel a peu d’effet hors égalité, mais un changement soutenu peut franchir le seuil de majorité et doit être testé en PERF-05B.
- Les confirmations de packs enregistrent un horodatage réel et des identifiants de recrues et partants (`V15`). Le roster courant n’historise pas toutes les périodes d’appartenance. L’horodatage réel n’est pas une date sportive de recrutement fiable à comparer aux rencontres de carrière. Retenir par défaut les minutes disponibles de l’équipe sur toute la saison, y compris les non-sélections. Le seuil des trophées garde le dénominateur de toute la compétition.
- Une carrière internationale à couverture incomplète peut continuer sa transition sans nouveau lauréat international. Préserver les récompenses déjà persistées. Pour le pilote, conserver le calcul historique et faire distinguer ce périmètre lors de la présentation PERF-06. Les limites de la campagne subsistent pour les remplacements, les arrêts, la couverture réelle, la rotation et les profils de clubs. Valider ces conventions et la tolérance métier à la fréquence G/D avant de mettre en service la formule.

## Dernier ajustement défenseurs/gardiens

### Choix et protocole

**Proposition finale : G+10_D6-0,58.** Augmenter uniquement l’échelle défensive des gardiens de **0,57 à 0,627**. Sur les 100 saisons de calibration, c’est le réglage qui préserve les paramètres des défenseurs tout en respectant les quatre fourchettes indicatives et la hiérarchie. Les 48 nouvelles saisons confirment la majorité des attaquants et la deuxième place des milieux. Elles donnent quatre victoires à chacun des deux postes défensifs. La hiérarchie défenseurs devant gardiens reste donc incertaine en confirmation. Les variantes plus sévères pour les gardiens sont présentées comme comparaisons, puisque la formule proposée a été figée avant ce lot.

Les exports précédents conservaient les meilleurs candidats, insuffisants pour reclasser tous les joueurs. Le script régénère une seule fois les 100 saisons de calibration par exécution, avec les graines et l’index dans chaque lot d’origine (50301–50312, 50401–50460, 50501–50528). La référence reproduit exactement **62 / 24 / 4 / 10**. La confirmation utilise **50601–50648**. La campagne produit **235 986 matchs et 5 191 692 relevés sur 148 saisons**, dont 76 526 matchs sur le lot inédit. Toutes les variantes partagent les mêmes matchs. Les effectifs restent synthétiques et la simulation est inchangée.

~~~powershell
python -B scripts/awards/calibrate_final.py --defense-adjustment --campaign coach-awards-defense
~~~

La grille compare 45 réglages. L’échelle des gardiens prend les valeurs **0,57 / 0,5985 / 0,627 / 0,6555 / 0,684**. Le seuil offensif des défenseurs prend **6 / 5,5 / 5**, et leur échelle défensive **0,58 / 0,56 / 0,54**. On privilégie un changement réservé aux gardiens si les tests métier, la hiérarchie et les fourchettes sont satisfaits sur le lot de calibration. Le classement entre réglages admissibles utilise l’écart quadratique à la cible. La grille conjointe mesure l’effet de modifications des défenseurs si le levier gardien seul devient insuffisant. Les CSV et JSON donnent les paramètres et indicateurs de toutes les variantes.

### Résultats

| Variante | Échelle G | Seuil D | Échelle D | Calibration · A/M/D/G sur 100 | Confirmation · A/M/D/G sur 48 |
|---|---:|---:|---:|---:|---:|
| Référence | 0,57 | 6 | 0,58 | 62 / 24 / 4 / 10 | 33 / 7 / 4 / 4 |
| G +5 % | 0,5985 | 6 | 0,58 | 63 / 24 / 7 / 6 | 33 / 7 / 4 / 4 |
| **G +10 %** | **0,627** | **6** | **0,58** | **63 / 26 / 7 / 4** | **33 / 7 / 4 / 4** |
| G +15 % | 0,6555 | 6 | 0,58 | 65 / 27 / 7 / 1 | 34 / 7 / 4 / 3 |
| G +20 % | 0,684 | 6 | 0,58 | 65 / 27 / 7 / 1 | 34 / 7 / 5 / 2 |
| G +10 %, D modéré | 0,627 | 5,5 | 0,56 | 62 / 25 / 9 / 4 | 32 / 7 / 5 / 4 |
| G +10 %, D renforcé | 0,627 | 5 | 0,54 | 60 / 23 / 13 / 4 | 30 / 7 / 9 / 2 |

Sur les 48 saisons indépendantes, le réglage proposé produit **68,75 / 14,58 / 8,33 / 8,33 %**. Les intervalles de Wilson à 95 % par poste sont **54,7–80,1 / 7,2–27,2 / 3,3–19,6 / 3,3–19,6 %**. Le cumul descriptif des lots, **96 / 33 / 11 / 8** (64,9 / 22,3 / 7,4 / 5,4 %), respecte la hiérarchie. Le cumul inclut la calibration et ne constitue pas une confirmation indépendante.

| Poste, confirmation | Podiums | Top 5 cumulés | Individuel moyen / max | Au plafond |
|---|---:|---:|---:|---:|
| A | 70 | 103 | 20,78 / 55,00 | 40 |
| M | 44 | 75 | 18,84 / 55,00 | 2 |
| D | 24 | 51 | 17,41 / 53,42 | 0 |
| G | 6 | 11 | 17,63 / 55,00 | 3 |

Le vainqueur a remporté la C1 dans **34 cas sur 48**. Deux vainqueurs n’ont aucun trophée. Neutraliser le prestige change 21 lauréats, prendre les bonus bruts en change 7, supprimer les trophées en change 27 et employer la régularité linéaire en change 2. Ces contre-factuels gardent les mêmes performances.

| Variante, confirmation | Podiums A/M/D/G | Top 5 A/M/D/G | Moyennes individuelles A/M/D/G | Maxima A/M/D/G | Plafonds A/M/D/G | C1 / sans titre |
|---|---|---|---|---|---|---|
| Référence | 70/43/24/7 | 102/70/47/21 | 20,78/18,84/17,41/17,82 | 55/55/53,42/55 | 40/2/0/4 | 34/2 |
| G +5 % | 70/44/24/6 | 102/72/48/18 | 20,78/18,84/17,41/17,72 | 55/55/53,42/55 | 40/2/0/3 | 34/2 |
| **G +10 %** | **70/44/24/6** | **103/75/51/11** | **20,78/18,84/17,41/17,63** | **55/55/53,42/55** | **40/2/0/3** | **34/2** |
| G +15 % | 70/44/25/5 | 104/75/52/9 | 20,78/18,84/17,41/17,56 | 55/55/53,42/55 | 40/2/0/2 | 34/2 |
| G +20 % | 70/44/25/5 | 104/75/52/9 | 20,78/18,84/17,41/17,49 | 55/55/53,42/55 | 40/2/0/2 | 34/2 |
| G +10 %, D modéré | 68/41/30/5 | 99/69/62/10 | 20,78/18,84/17,97/17,63 | 55/55/54,23/55 | 40/2/0/3 | 34/2 |
| G +10 %, D renforcé | 66/38/35/5 | 93/61/78/8 | 20,78/18,84/18,63/17,63 | 55/55/55/55 | 40/2/2/3 | 35/1 |

### Top 5 moyen sur les 148 saisons

| Rang | Score moyen | A | M | D | G |
|---:|---:|---:|---:|---:|---:|
| 1 | 80,24 | 96 | 33 | 11 | 8 |
| 2 | 76,40 | 64 | 51 | 24 | 9 |
| 3 | 74,06 | 64 | 40 | 37 | 7 |
| 4 | 72,13 | 62 | 42 | 37 | 7 |
| 5 | 70,84 | 51 | 47 | 39 | 11 |

### Contrat de calcul proposé

Filtrer d’abord les saisons à couverture internationale complète et les candidats à **1 800 minutes et 20 apparitions** au minimum. Les paramètres sont donnés dans l’ordre **A/M/D/G**.

- **Individuel 55.** Soit `clip(x)=min(1,max(0,x))`, `B=Σ(w × buts)`, et `U=Σ[w × (0,60 × (clean−0,30) + 0,40 × (1,35−encaissés)/2)] / max(18,n)`, où `n` compte les matchs d’au moins 60 minutes. Le clean sheet vaut 1 si l’équipe n’encaisse aucun but, 0 sinon. L’individuel vaut `O × clip(B/T) + (55−O) × clip(0,30 + U/S)`. Budgets offensifs `O=55/35/20/0`, seuils `T=26/14/6/—`, échelles `S=—/0,50/0,58/0,627`. Omettre le terme de budget nul. Pour un signal défensif positif, agrandir `S` réduit la progression et fait passer le seuil gardien du plafond de **0,399 à 0,4389**. Pour un signal négatif, la même variation rapproche le score du point neutre. Diminuer le seuil offensif D ou l’échelle défensive D rendrait au contraire les bonnes performances plus rémunératrices.
- **Collectif 15.** `15 × clip(Σ(w × résultat) / max(1,3,75 × n))`, avec 3/1/0 et le même seuil de 60 minutes. Les coefficients `w` sont 1,00 / 0,80 / 1,30 / 1,75 pour championnat, coupe, C3 et C1. Les prolongations comptent au score officiel et une séance ne transforme pas un nul de la rencontre en victoire collective.
- **Régularité 10.** `10 × clip(minutes jouées / (0,80 × minutes disponibles de l’équipe))`. Conserver l’équipe-saison entière au dénominateur tant que l’appartenance sportive des recrues n’est pas traçable.
- **Trophées 20.** `min(20, Σ(bonus admissibles) × 20/14)`. Bonus 4/2/4/8 pour championnat, coupe, C3 et C1, avec au moins 30 % des minutes disponibles de l’équipe dans chaque compétition titrée.
- **Classement.** Total non arrondi, puis minutes, apparitions, équipe et identité stable. La famille est celle du plus grand nombre de minutes au poste assigné, avec ordre A/M/D/G à égalité. Une saison internationale incomplète peut se terminer sans attribution et préserve ses récompenses historiques.

Les tests contrôlés valident la victoire possible des quatre postes, la comparaison entre attaquant exceptionnel et gardien champion ordinaire, le prestige C1, l’éligibilité, les trophées et la couverture. Les limites identifiées dans PERF-05A-FINAL restent valables, notamment les onze fixes, l’absence d’arrêts mesurables uniformément et le signal défensif partagé au sein d’une équipe.
