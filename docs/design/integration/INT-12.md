# INT-12 — Profil et paramètres

Branche `feature/int-11-season`. INT-11 validée localement (769ee11 et e74755c), INT-12 en attente de validation. Une seule PR vers main.

## Références et périmètre

[Design System](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790) · [MASTER](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983) · [Guide 13](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11010).

Panneau A 310:38658, 38714, 38771 et 38828. Paramètres 310:38884, 38982, 39081 et 39180. Variantes sans club 39335, confidentialité 86393, aide 86441, pseudo 86508, mot de passe 86554, suppression 86606, modifications 86806 et échec 87056.

ProfileMenu reste un dialogue natif partagé par PrivateNavbar et la création du club. Aucun nouveau routage. Le panneau ivoire à droite mesure au plus 490 px. L’en-tête utilise CurrentClub et ClubLogo avec palette, ou mark.svg sans club. Le profil ouvert libère la gouttière de défilement pour atteindre le bord droit. Le contenu central peut défiler et les commandes restent accessibles. Focus initial sur Fermer, tabulation, flèches, Début, Fin, Échap et retour au déclencheur.

Le panneau reprend les durées de 220 ms à l’entrée et de 130 à 140 ms pour les contrôles et les onglets. La fermeture native reste immédiate pour rendre le focus. Les traits de l’en-tête sont réalisés en CSS. Les contenus d’aide et de confidentialité restent ceux de l’application, y compris le contact non configuré. Le fond reste la page réellement ouverte. La composition varie selon la longueur des données, la hauteur et le focus visible.

## Compte, sécurité et préférences

ProfileApi lit /api/profile (pseudo, adresse et date d’inscription) et /api/profile/preferences. Les formulaires de pseudo, mot de passe et suppression sont affichés séparément. L’annulation efface les données sensibles et restitue le focus. Les validations, la confirmation explicite de suppression, les commandes PUT et DELETE précédées du CSRF, la déconnexion et les redirections restent gérées par les services existants.

ProfileSettings conserve les valeurs de la session et combine la réduction demandée par le joueur et celle du système. Le brouillon reste local jusqu’à l’enregistrement. Revenir aux valeurs enregistrées désactive le bouton. Le PUT renvoie les valeurs persistées par ProfileService. Aucun nouveau stockage client.

- Match en direct, vitesse initiale ×1, ×2 ou ×4 et confirmation de simulation rapide. La classe motion-off contrôle les effets de but et la scène des tirs reçoit reducedMotion.
- Packs, révélation et déplacement des recrues selon reducedMotion. Rappel de disponibilité sur le tableau de bord.
- Ballon d’Or, accès direct au résultat si les mouvements sont réduits ou si la cérémonie est désactivée. Les transitions globales utilisent la classe profile-reduced-motion.

Aucun changement du backend, du schéma, des contrats, des règles du jeu, des dépendances ou des budgets.

## Recette

Edge sur localhost:4200, cache désactivé et interception de /api/* avant navigation. Compte et carrière simulés. Contrôle du DOM, du fond calculé #f8f0dc, du blason chargé, de la police et de la fermeture. Captures avant à 390, 768 et 1440 px, puis redimensionnement sans rechargement sur /club.

320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080. Aucun débordement horizontal du dialogue et des rubriques Compte et Paramètres. Défilement interne nécessaire à 844×390. Les textes plus longs peuvent également nécessiter un défilement.

Vérifications du clavier, des états de chargement, erreur et reprise, de l’enregistrement et de la relecture simulée après rechargement, de la déconnexion vers / et du logo de secours sur /create-club. Sur /club/packs, ouverture et confirmation simulées en mouvement réduit, aucune animation active après confirmation. Galerie de recette locale temporaire dans %TEMP%/INT12-WXwelz/index.html.

Depuis frontend, 122 tests réussis dans 8 fichiers

```powershell
npm.cmd test -- --watch=false --include="**/profile-menu.spec.ts" --include="**/profile-settings.spec.ts" --include="**/club-match.spec.ts" --include="**/club-packs.spec.ts" --include="**/ballon-or-ceremony.spec.ts" --include="**/private-navbar.spec.ts" --include="**/club-dashboard.spec.ts" --include="**/club-creation.spec.ts"
```

Le premier passage a échoué sur la confirmation de suppression. Les tests attendent maintenant l’initialisation Angular des champs créés à l’ouverture du formulaire avant saisie, sans modifier les délais. Tests ajoutés sur le blason, le repli sans club, l’annulation de suppression, le focus et le retour aux préférences initiales.

Limites de la recette : la persistance en base, le clavier virtuel, le zoom réel, les appareils physiques et le lecteur d’écran ne sont pas validés. Match, buts, tirs et cérémonie examinés par code et tests ciblés, sans rejeu complet de chaque scénario dans Edge depuis le profil. Pas de recette exhaustive de tous les lots antérieurs.

## PR commune proposée

**INT-11 / INT-12 — Intégrer le bilan de saison, le Ballon d’Or et le profil au MASTER**

- Rétrospective, consultations des compétitions de la saison, palmarès et cérémonie. Le terrain du onze attend une sélection officielle.
- Panneau partagé avec ou sans club, formulaires sécurisés, préférences, confidentialité et aide.
- Tests ciblés Angular et recette Edge sur données simulées. Voir [INT-11](INT-11.md) et la présente recette.

Avant publication, compléter les résultats de la suite Angular et du build de production. Vérifier ensuite GitHub Actions et le Quality Gate SonarQube avant toute décision de fusion.
