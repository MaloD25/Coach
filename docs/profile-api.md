# API du profil

Toutes les routes utilisent la session du compte connecté. Les écritures exigent le jeton CSRF existant. `GET /api/auth/me` continue de renvoyer l’adresse e-mail en texte.

| Méthode et route | Corps JSON | Réponse |
|---|---|---|
| `GET /api/profile` | | `200` avec `username`, `email` et `createdAt` au format ISO 8601 |
| `PUT /api/profile/username` | `username` | `200` avec le profil à jour ou `409` si le pseudo est pris |
| `PUT /api/profile/password` | `currentPassword`, `newPassword` | `204` et révocation des sessions |
| `DELETE /api/profile` | `currentPassword`, `confirmed` valant `true` | `204` et révocation des sessions après suppression |
| `GET /api/profile/preferences` | | `200` avec les préférences |
| `PUT /api/profile/preferences` | Les cinq champs de préférences | `200` avec les préférences enregistrées |

Une saisie invalide reçoit `400`. Un mot de passe actuel incorrect reçoit `401`. Une session absente ou révoquée et un défaut de jeton CSRF reçoivent `403`. Le nouveau mot de passe doit comporter au moins huit caractères et tenir dans la limite de 72 octets UTF-8 de BCrypt.

| Préférence | Valeurs | Défaut |
|---|---|---|
| `matchSpeed` | `1`, `2`, `4` | `1` |
| `ballonOrAnimation` | Booléen | `true` |
| `reducedMotion` | Booléen | `false` |
| `confirmQuickSimulation` | Booléen | `false` |
| `packNotifications` | Booléen | `false` |

La suppression prend le verrou du club utilisé par les écritures sportives. Les clés étrangères limitent la cascade aux données du compte. Les références entre branches de la carrière sont vérifiées après la cascade dans la même transaction. Le changement de mot de passe incrémente une version de session persistée. Après chaque opération, la session courante est détruite et les autres sont rejetées lors de leur prochaine requête. Les sessions ouvertes avant ce déploiement demandent une nouvelle connexion.

L’interface charge les paramètres avec la session et les applique au direct, au podium, aux animations et au rappel des packs du tableau de bord. Après un changement de mot de passe, elle vide l’état de session et renvoie vers la connexion. Après suppression ou déconnexion, elle renvoie à l’accueil.

La page publique `/confidentialite` reprend la politique provisoire du profil. Les informations de publication sont listées dans le texte. Le contact facultatif du profil se règle dans `frontend/src/app/shared/components/profile-menu/profile-contact.ts`.
