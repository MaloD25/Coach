# API de personnalisation du club

`POST /api/clubs` enregistre le choix initial du compte authentifié. `homeKitId` accepte `classique`, `rayures` ou `diagonale`. Le serveur initialise une seule possession avec `primaryColor`, `secondaryColor` et `detailColor`, puis l’active, sans débit. Les autres modèles s’achètent aux prix du [catalogue](business-rules.md#maillots-du-club).

- Pour `lion`, `montagne` et `tour`, omettre `logoPalette` ou envoyer `null`.
- Pour `lion-royal`, `burger`, `dragon`, `eagle`, `flip-flop`, `hk`, `kingfisher`, `v` et `wolf`, fournir les trois champs dans `logoPalette`.

```json
{
  "logoId": "wolf",
  "logoPalette": {
    "primaryColor": "#123456",
    "secondaryColor": "#ABCDEF",
    "detailColor": "#F1F2F3"
  }
}
```

Les identifiants sont sensibles à la casse. Les couleurs doivent respecter `#RRGGBB` et sont normalisées en majuscules. Un modèle de départ interdit, un logo inconnu ou une palette absente, inattendue ou invalide renvoie `400`. Le choix de blason est définitif après création.

La réponse `201` et `GET /api/clubs/me` renvoient `logoId` et `logoPalette` (objet ou `null`). Les couleurs de maillot au premier niveau décrivent toujours le maillot actif. Le frontend peut mapper les trois champs de `logoPalette` vers `primary`, `secondary` et `details` pour le moteur de rendu.

## Autres réponses concernées par l’affichage

La navigation privée, les tableaux de compétition et les vues du club réutilisent l’identité issue de `GET /api/clubs/me` pour l’équipe du joueur.

- Les classements des buteurs par compétition, `GET /api/clubs/me/calendar/season/competitions/{code}/scorers` et `GET /api/clubs/me/calendar/seasons/{seasonId}/competitions/{code}/scorers`, renvoient `customClubLogoId` et `customClubLogoPalette` pour le club du joueur. Les clubs professionnels continuent de fournir leur `clubLogoId`.
- Les nouvelles cartes du podium du Ballon d’Or enregistrent `customClubLogoPalette` avec `customClubLogoId`. Ces cartes sont lues par les bilans, la préparation du Ballon d’Or et le journal. Champ absent dans les instantanés antérieurs, il peut être complété à l’affichage par la palette du club courant si l’identifiant correspond. Les instantanés stockés restent intacts.
