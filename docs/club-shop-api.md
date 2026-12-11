# API de la boutique

Toutes les routes exigent une session authentifiée. Les routes propres au club utilisent le compte de la session pour retrouver le club. Les écritures exigent aussi le jeton CSRF employé par les autres opérations privées.

## Stade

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

## Maillots

| Méthode et route | Réponse en cas de succès |
| --- | --- |
| `GET /api/clubs/me/kits/catalog` | `200` et tableau d’entrées contenant `id`, `name` et `price` en Moskitos. |
| `GET /api/clubs/me/kits` | `200` et état de la collection du club. |
| `POST /api/clubs/me/kits/purchases` | `200` et collection courante après achat ou répétition. |
| `PUT /api/clubs/me/kits/active` | `200` et collection avec le modèle actif demandé. Corps attendu `{"modelId":"rayures"}`. |

Exemple de corps d’achat

```json
{
  "modelId": "rayures",
  "palette": {
    "primaryColor": "#006341",
    "secondaryColor": "#F6F0DC",
    "detailColor": "#F4BB36"
  }
}
```

Les trois couleurs sont obligatoires et utilisent le format `#RRGGBB`. Les couleurs des nouveaux achats sont enregistrées en majuscules. Le serveur fixe le prix et identifie le club. La réponse contient `owned` (liste d’objets `modelId` et `palette`), `activeModelId` et `balance`. Les champs `homeKitId`, `primaryColor`, `secondaryColor` et `detailColor` de `GET /api/clubs/me` représentent la possession active. Le blason reste accessible via `logoId` et, pour les SVG, `logoPalette`. Voir le [contrat de personnalisation du club](club-customization-api.md).

| Statut | Situation |
| --- | --- |
| `400` | Corps invalide, identifiant absent ou palette incomplète ou invalide. |
| `403` | Session absente ou, lors d’une écriture, jeton CSRF invalide ou absent. |
| `404` | Club introuvable pour la collection ou une écriture, ou modèle inconnu. |
| `409` | Solde insuffisant ou activation d’un modèle connu qui n’appartient pas au club. |

Les refus métier exposent l’explication dans `detail`. Les erreurs de validation utilisent la réponse de validation existante. Avec un corps valide, répéter l’achat d’un modèle possédé renvoie la collection et la palette d’origine, sans nouveau débit. Un achat ne sélectionne aucun maillot. L’activation est gratuite et peut être répétée.
