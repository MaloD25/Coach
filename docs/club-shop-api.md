# API de la boutique du stade

Toutes les routes exigent une session authentifiée. Les routes de consultation ou d’achat propres au club utilisent le compte de la session pour retrouver le club. La requête d’achat exige aussi le jeton CSRF employé par les autres opérations privées.

| Méthode et route | Réponse en cas de succès |
| --- | --- |
| `GET /api/clubs/me` | Ajoute `stadiumLevel` à la réponse existante du club. |
| `GET /api/clubs/me/stadium/catalog` | `200` et tableau des cinq niveaux dans l’ordre croissant. Le catalogue est consultable par tout compte authentifié. |
| `GET /api/clubs/me/stadium` | `200` et état actuel du stade. |
| `POST /api/clubs/me/stadium/upgrades` | `200` et état du stade après validation ou répétition. Corps attendu `{"targetLevel":2}`. |

Chaque entrée du catalogue contient `level` (entier de 1 à 5), `name` (nom générique), `capacity` (nombre de places) et `price` (prix en Moskitos pour atteindre ce niveau).

L’état du stade contient `stadiumName` (nom personnalisé), `current` (entrée du niveau actuel), `nextUpgrade` (entrée du niveau suivant, ou `null` au niveau 5) et `balance` (solde en Moskitos). Le serveur détermine le prix et le club. Le client fournit uniquement le niveau cible.

| Statut | Situation |
| --- | --- |
| `400` | Corps invalide ou niveau cible absent, non entier ou hors de l’intervalle 2 à 5. |
| `403` | Session absente ou, pour l’achat, jeton CSRF invalide ou absent. |
| `404` | Le compte authentifié n’a pas de club et demande son stade ou un achat. |
| `409` | Solde insuffisant, saut de niveau ou demande d’un niveau d’achat inférieur au niveau actuel. |

Les refus métier renvoient un objet `ProblemDetail` dont le champ `detail` explique le refus. Répéter un achat du niveau actuellement détenu retourne son état et son solde courants sans nouveau débit. Après une autre amélioration, une demande pour un ancien niveau acheté retourne `409`. Le journal identifie un débit par le club, la source `STADIUM_UPGRADE` et le niveau cible.
