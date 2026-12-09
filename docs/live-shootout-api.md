# Tirs au but interactifs en direct

Toutes les routes sont relatives à `/api/clubs/me/calendar/matches/{matchId}/live`. Elles utilisent la session du propriétaire du club. Les commandes POST exigent le jeton CSRF existant.

| Route | Contrat |
|---|---|
| `GET /progress` | Lit la progression et les tirs déjà validés. |
| `POST /advance` | Conserve le corps `targetMinute`. La réponse reste à la frontière de la séance une fois le temps de jeu écoulé. |
| `POST /shootout/kicks` | Reçoit `expectedKickIndex` entier à partir de zéro et `direction` valant `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` ou `CENTER`. Retourne la progression courante après validation du tir. |
| `POST /finish` | Retourne le résultat officiel. La commande attend le dernier tir lorsque le règlement exige une séance. Un rejeu renvoie le résultat déjà enregistré. |

La progression ajoute `phase` avec les états `PLAYING`, `SHOOTOUT`, `READY_TO_FINISH` et `OFFICIAL`. Pendant `SHOOTOUT`, `finished` vaut `false`. Le champ `shootout` contient `home`, `away`, `kicks` et `nextKick`. Chaque tir passé contient `index`, `side`, `takerId`, `goalkeeperId`, `shot`, `dive` et `outcome` parmi `GOAL`, `SAVED` et `MISS`. Les identifiants se rapportent aux effectifs exposés au coup d’envoi. `nextKick` expose uniquement l’identité du tireur et du gardien, le côté, l’index et le choix attendu `SHOT` ou `DIVE`. Il vaut `null` après la séance. Aucune direction adverse future n’est renvoyée.

Un corps invalide reçoit `400`. Une rencontre hors de la carrière du propriétaire reçoit `404`. Une commande prématurée, un index futur, un rejeu contradictoire et une tentative de simulation rapide pendant la séance reçoivent `409`. Le rejeu du même index avec le même choix utilisateur renvoie l’état courant, y compris si le match est déjà officialisé.

Les tirs et l’ordre des joueurs sont stockés dans le JSONB de la progression. Après une coupure, relire `GET /progress` puis reprendre au prochain index. Quand il n’y a plus de tir à jouer et que la phase vaut `READY_TO_FINISH`, appeler `POST /finish`. Le résultat officiel conserve les buts réglementaires et de prolongation séparés du score de la séance. Une ancienne session encore en attente d’officialisation peut reprendre à l’entrée de la séance à partir de son état final enregistré.

Dans le direct Angular, l’entrée en séance suspend l’horloge et remplace les commandes du match par les cinq zones du but. Le joueur choisit son tir ou le plongeon de son gardien selon le rôle fourni par le serveur. Seule la réponse à un nouveau tir lance son animation. Après une erreur, le client relit la progression avant d’autoriser une autre commande. L’actualisation restaure le score et le prochain tir. La préférence de réduction des animations du profil ou du système permet de passer directement à l’affichage du résultat.
