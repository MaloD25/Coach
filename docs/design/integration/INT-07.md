# INT-07 — Packs et recrutement

Branche `feature/int-06-squad`. Départ propre après les commits INT-06 `9152355` et `0b3961a`. PR commune vers main et validations distinctes. [Effectif](INT-06.md) · [Design system](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/?node-id=307-4790) · [MASTER 06](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10996).

## A — Audit

La route privée `/club/packs` utilise ClubPacks, PrivateNavbar, ProfileSettings, ClubApi et PackApi. Captures avant modification sur ordinateur, tablette et téléphone. Le client lit le stock, le prochain numéro et la date de recharge. Il recalcule le temps restant chaque seconde et interroge à nouveau le serveur à échéance, avec au moins cinq secondes entre contrôles automatiques. Pendant une ouverture ou un bilan, la réserve est hors écran et ces contrôles sont suspendus. Le retour aux packs demande un état frais.

Les [règles du jeu](../../business-rules.md) restent applicables. Trois packs maximum, recharge en vingt minutes et cinq cartes par ouverture. Le serveur fixe les joueurs, les raretés, leur ordre, les doublons admissibles et le résultat des confirmations. Le client n’effectue aucun tirage.

## B — Présentation

Le PNG de `public/images/public-auth/pack.png` a la même empreinte SHA-256 que l’export Figma du sachet. Les deux parties animées utilisent cette image avec le même cadrage. Les courbes, hachures et le filigrane proviennent des ressources de l’accueil connecté. Après la première recette, les trois PNG décoratifs ont été supprimés. Le décor non interactif, masqué aux aides techniques, utilise PlayerCard MASTER pour Leny Yoro (75, DC, Rookie), Nico Williams (83, AG, Titulaire) et Jude Bellingham (91, MOC, Star). Les blasons 33, 531 et 541 correspondent à Manchester United, à l’Athletic Club et au Real Madrid. Ces valeurs d’illustration restent isolées du catalogue et du tirage.

## C — Ouverture

Le sachet et le bouton appellent la même méthode protégée contre les doubles envois. Le POST numéroté démarre en parallèle de l’impulsion (140 ms), de la déchirure (230 ms), de la pause (180 ms) et de la sortie (320 ms). L’interface attend la réponse avant de révéler le résultat. Le retournement dure 300 ms pour Ticket et Rookie, 350 ms pour Titulaire, 550 ms pour Star et 800 ms pour Goat. Le passage direct au bilan a été supprimé sur demande. Chaque étape attend la fin ou l’annulation de l’animation CSS de la carte courante, sans délai JavaScript supplémentaire. Les préférences du profil et du système suppriment les mouvements et l’attente correspondante.

## D — Cartes et recrutement

PlayerCard et PlayerCardDialog utilisent le mode MASTER d’INT-06 sans modification du composant partagé. Les cartes conservent leurs données, leurs logos ou leur blason de repli. Info permet de lire les noms tronqués. Le bilan en éventail conserve les actions de sélection, de retour et de confirmation sans recrue. Si des places manquent, la liste défilante permet de choisir les départs. Le récapitulatif nomme les arrivées et les départs définitifs. Annuler revient aux choix. Seule la confirmation explicite envoie les identifiants. Le vol des cartes recrutées est déclenché par les identifiants de la réponse de confirmation.

## E — Recette Edge sur localhost:4200

API interceptée avant navigation, cache désactivé. Inspection de la route, du DOM, des styles calculés et des réponses HTTP 200 pour le sachet, les trois décors et les polices Barlow. Galerie et séquence de captures conservées hors dépôt.

- Réserve, première carte et bilan sans sélection redimensionnés sans rechargement à 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080. Aucun débordement horizontal. Seul le bilan à 844×390 demande 86 px de défilement vertical. Redimensionnement également exercé pendant la déchirure.
- Stock de zéro à trois, recharge de zéro à un, état plein, erreur HTTP, réponse lente et clics rapides. Une seule ouverture pour les clics rapprochés. Départ vers Effectif pendant la requête, onze et 23 cartes MASTER présents. Retour et rechargement sans nouvelle ouverture, consultation par GET du dernier numéro simulé.
- En émulation tactile, cinq raretés successives, durées contrôlées, deux recrues pour un effectif plein, sélection de deux départs et vérification sans écriture de confirmation. Un seul POST de confirmation après accord. Liste de départs contrôlée à 320×680, 390×844, 768×1024, 1150×540 et 1440×810. Parcours sans départ également testé.
- Entrée et Tab avec réduction des mouvements, restitution du focus et absence d’animation sur les cinq cartes. Grossissement visuel émulé à 150 %. Le zoom natif du navigateur, les appareils physiques, un lecteur d’écran et la persistance réelle ne sont pas certifiés.

Les différences visibles avec Figma incluent les actions Info et Voir la carte conservées, les messages d’effectif, les données variables, la gouttière de navigation et le réagencement des fenêtres basses. La trajectoire est calculée dans le navigateur à partir des centres des cartes et du lien Effectif. Les images de la galerie illustrent les phases et ne mesurent pas la fluidité sur appareil physique.

### Ajustements après validation graphique

Après réponse positive, les véritables cartes recrutées se détachent du bilan, rétrécissent vers Effectif en 740 ms, puis reprennent leur place dans le bilan conservé. Départs espacés de 110 ms et impulsion de 220 ms sur le lien. Aucun clone, changement de route ou redimensionnement de la navigation. Les animations sont annulées au changement de taille de fenêtre, au retour aux packs, à la destruction ou à l’activation du mouvement réduit.

Contrôles Edge avec réponses simulées et blasons locaux du catalogue : deux arrivées à 1440×810, une à 768×1024, deux avec départs à 390×844 vers la barre inférieure. Les déplacements mesurés correspondent aux écarts entre les centres des éléments. Aucune animation restante après réception. Aucun vol ni impulsion en cas d’erreur de confirmation ou de réduction des mouvements. Durées des cinq raretés vérifiées dans les styles calculés. Séquences de captures conservées hors dépôt.

## F — Sécurité et non-régression

Le départ de la page détruit les abonnements Angular. Une annulation côté navigateur ne garantit pas l’annulation d’une transaction déjà reçue par le serveur. Après interruption, consulter le dernier pack avant d’ouvrir le suivant. L’interface existante ne propose que le dernier numéro, même si plusieurs packs sont non confirmés. Aucune reprise automatique par POST. Services, contrats, CSRF, routes, gardes, backend, base, dépendances et budgets inchangés.

Depuis `frontend/`, tests ciblés sur ClubPacks, PlayerCard et PlayerCardDialog avec `npm.cmd test -- --watch=false --include="**/club-packs.spec.ts" --include="**/player-card*.spec.ts"`. 21 tests réussis dans trois fichiers, dont réponse lente, destruction, erreur, verrouillage des cinq retournements et contrôle du récapitulatif. La suite Angular complète, le build et ses budgets, la validation graphique, les contrôles GitHub Actions et le Quality Gate SonarQube restent au responsable.
