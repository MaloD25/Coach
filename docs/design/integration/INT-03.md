# INT-03 — Accueil public et authentification

Branche `feature/int-03-public-auth` depuis `d4e4d54`. Une seule PR prévue. Les modifications privées restées hors de la PR nº 63 sont isolées dans le stash local nommé `INT-02`.

## Parcours et références

[Accueil B](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-2110), [connexion](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-2584) et [inscription](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-2633). Les trois routes activent localement le thème MASTER et réutilisent les polices, couleurs, champs et boutons publics. Les formulaires réactifs, les services, les gardes et les redirections sont inchangés. Aucun changement métier, HTTP, SQL ou de dépendance.

## Fichiers sous frontend/public/images/public-auth

| Ressources | Origine et usage |
|---|---|
| mint-320.png, phone.png, mint-430.png, mint-768.png, mint-1024.png, mint.png | Fonds 310:4, 310:424, 310:844, 310:1264, 310:1688 et 310:2112 sélectionnés en CSS |
| auth.svg, auth-mobile.svg | Fonds géométriques de connexion 310:2584 et 310:2562 |
| pack.png, kane.png, olise.png | Sachet 61:997 et cartes transparentes 61:960 et 61:978 |
| boey.png, torres.png, mbappe.png, dembele.png, jacquet.png | Cartes de présentation 58:107, 58:145, 58:185, 58:165 et 58:126, chargées à l’approche du défilement |
| fan.svg, pitch.svg, lines.svg, club.svg | Motifs et tracé issus des sections 310:2136, 310:2239 et 310:2527 |

Les 20 fichiers représentent 3 598 332 octets au total. Un seul fond d’accueil est nécessaire au chargement initial. Le sachet transparent remplace le préchargement de cinq images. Les données des cartes sont des exemples fixes du MASTER. Le maillot personnalisable conserve KitPreview, le blason lion et les sélecteurs natifs de couleurs. Le terrain et les stades utilisent les ressources locales du jeu.

## Animation et recette

### Hauteur des formulaires

Les styles partagés dans `auth-responsive.css` adaptent le logo, les caractères, les espacements et les commandes aux deux axes. Les champs gardent au moins 44 px et les boutons de validation 48 px. En paysage compact, l’inscription peut présenter deux rangées de deux champs. Le défilement du document reste disponible pour les erreurs et le clavier. La directive `auth-form-focus.ts` vérifie après rendu que la cible active reste visible quand un message décale le contenu.

Recette Edge avec redimensionnement continu de la même page, du bureau au téléphone puis retour au bureau. À 1280×600, le dépassement initial de 91 px sur la connexion et de 207 px sur l’inscription est résorbé. À 390×400, le défilement naturel est conservé. Vérification des erreurs locales, des liens et du parcours Tab à faible hauteur. Les 24 tests ciblés Login, Register, Auth et AuthGuard passent, dont la régression sur le focus. Le protocole permanent figure dans [04-validation.md](04-validation.md#critères-responsive-par-interface).

### Accueil public

Sur l’accueil à partir de 1024 px de large, la hauteur dynamique disponible borne la taille du sachet, des cartes, du terrain, du maillot et des stades. Les quatre sections ont une hauteur minimale de 100dvh avec un plancher de 560 px. Le contenu peut les agrandir au zoom. Les formats étroits conservent le défilement libre. Les deux stades restent dans la section Club.

Contrôle complémentaire dans Edge à 1920×1080, 1920×880, 1536×864, 1536×700, 1440×810, 1366×768, 1280×720, 1280×600 et 1272×588. Les quatre sections tiennent chacune dans la fenêtre. Le prototype CSS Scroll Snap en mode proximity ramenait la page à 0 après un mouvement de molette de 120 px à 1272×588. Le défilement libre retenu conserve les 120 px et les ancres animées.

Survol ou focus du sachet en 160 ms, défilement vers les cartes en 450 ms avec décélération quadratique et interruption sur action utilisateur. Les interactions des cartes et modèles utilisent 230 ms. Le déploiement, les joueurs et les apparitions suivent la progression du défilement dans les navigateurs compatibles avec les animations CSS liées à la vue. Sans prise en charge ou en mouvement réduit, le contenu reste accessible directement.

Dans Edge, contrôler sur localhost:4200 les routes /, /login et /register après rechargement sans cache. Vérifier les fichiers locaux, Barlow et Barlow Condensed. Rejouer le survol, l’ancre, le focus, les cinq cartes, la sélection Rayures, les liens entre les trois pages et les erreurs avec champs conservés. Comparer à 320×680, 390×844, 430×932, 768×1024, 1024×768 et 1440×810. Compléter à 360×500, 701×700 et 1920×1080.

Résultats locaux sur le port 4200 avec cache désactivé : 27 vues des trois routes et six captures de sections. Aucun débordement horizontal du document observé aux neuf formats. Barlow et Barlow Condensed chargées. Le survol déplace le pack de 16 px à 1440 px, le clic transfère le focus à la section à 810 px et la sélection Rayures actualise l’aperçu. En mouvement réduit, déplacement immédiat vers la section. Les cinq fichiers de tests Home, Login, Register, Auth et AuthGuard totalisent 35 tests réussis. Aucune inscription réelle effectuée.

La hauteur de fenêtre réduite à 390×400 simule la place disponible au-dessus du clavier. La recette sur téléphone physique reste à faire. Les contrôles natifs de couleur et la disposition fluide des sections secondaires peuvent différer des maquettes.

## Validation du lot

Le responsable a validé les trois interfaces et leurs ajustements responsive. Il confirme la réussite de la suite Angular complète et du build de production. Les résultats ciblés ci-dessus correspondent à des passages successifs et ne se cumulent pas. Aucun changement backend ou contractuel ne justifie de relancer localement la suite Spring Boot. Vérifier les contrôles GitHub Actions et le Quality Gate SonarQube sur la PR unique avant fusion.
