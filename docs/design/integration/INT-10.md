# INT-10 — Vie du club et boutiques

Branche `feature/int-09-live-match`. PR commune vers `main` avec [INT-09](INT-09.md), validée localement et enregistrée dans f6be5f5 et 9976ab9. Les deux lots restent à fusionner. INT-10 attend la validation graphique et technique.

[Design System 28](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790) · [MASTER 29](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983) · [Club](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11004) · [Boutiques](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11006).

## INT-10A — Vie du club

Sur `/club/life`, la navigation privée et le palmarès accompagnent les quatre entrées Stade, Journal, Boutique et Historique. Les panneaux remplacent le menu. Fermer et Échap rendent le focus à la commande initiale. Les dialogues conservent leur propre fermeture. Les fonds réutilisent les tracés de l’accueil dans club-interior.css, limité aux deux pages. Transitions locales de 180 et 220 ms avec préférence de mouvement réduit. Références 310:28391 et 310:28133.

## INT-10B — Palmarès

TrophyCabinet conserve les associations des quatre compétitions, images et compteurs serveur. Étagère et plaque exportées de Figma dans frontend/public/images/club-life/shelf.svg et plaque.svg. Le blason du club reste en filigrane. Distinguer une réponse indisponible d’un palmarès vide. Les victoires multiples restent comptabilisées. Le détail des saisons reste accessible (310:78681). Aucune notification persistante ajoutée.

## INT-10C — Journal et historique

Références 310:31245, 310:30906 et 310:31976. ClubJournal présente les trois dernières entrées dans une composition éditoriale avec Libre Baskerville. ClubJournalArchives conserve la pagination. Les saisons et le meilleur buteur utilisent les données disponibles, avec le classement détaillé en dialogue. Le nombre de saisons remplace une année déduite. Aucun podium ni article inventé pour remplir une maquette.

## INT-10D — Stade

StadiumCard permet de visiter les niveaux du catalogue sans modifier le niveau acquis (310:30873). Le lien vers `/club/shop#stades` mène à StadiumShop. Seule la prochaine amélioration fournie par le serveur peut être confirmée. Capacité, prix, fonds insuffisants et niveau maximal dépendent de sa réponse.

## INT-10E — Maillots et boutiques

Références 310:31733 et 310:31412. ShopPreview mène aux catégories de `/club/shop`. ClubShop conserve KitPreview, les couleurs de brouillon et les états textuels d’achat, possession et équipement. Le catalogue mobile défile horizontalement dans sa zone. La confirmation reste intégrée au parcours. Les tarifs et la personnalisation après acquisition suivent les restrictions existantes.

## INT-10F — Accueil

Sur `/club`, le contour du calendrier suit la transparence du seul blason personnalisé du prochain match. Teinte sombre sur fond clair et claire sur fond sombre. Vérification des styles calculés sur championnat ivoire, coupe blanc, C1 sombre, C3 multicolore et championnat compact. Aucun filtre sur le grand blason ou l’adversaire. Clic vers `/club/calendar` et contrôle du filtre du ticket. Les sélecteurs du calendrier restent inchangés.

## INT-10G — Recette et sécurité

Edge sur localhost:4200, cache désactivé, routes Angular réelles et API interceptée avant navigation avec données synthétiques. Contrôle du DOM des panneaux, des nouvelles ressources et des styles du bandeau. Galerie comparative hors dépôt. Les valeurs de recette ne constituent pas un catalogue officiel.

- Redimensionnement sans rechargement sur 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080.
- Menu, stade, journal, archives, choix boutique, historique, maillots, amélioration et deux confirmations. Aucun débordement horizontal du document ni composant attendu de largeur nulle sur ces 140 mesures. Le menu tient en hauteur. Défilement naturel des contenus longs et confirmations sur petit écran. Ces mesures ne garantissent pas la visibilité simultanée de chaque commande.
- Palmarès vide, un titre et cinq titres sur quatre compétitions. Historique et journal en attente et en erreur. Journal vide, textes longs, vingt entrées en archives, fermeture et restitution du focus. Aperçu du stade, détail des trophées et buteurs.
- Retour boutique vers le club puis ouverture du journal à la souris. Polices Barlow, Barlow Condensed et Libre Baskerville chargées. Après ajout des préférences manquantes à la simulation, aucun échec HTTP ni image cassée sur les trois vues club, maillots et stades à 1366×680. Avec réduction des mouvements système, le nom calculé de l’animation du panneau passe à none.
- Annulation sans POST. Conflit 409 suivi des lectures club et collection ou stade sans rejeu automatique. Nouvelle confirmation explicite, double clic avec réponse retardée de 3,7 s et un seul POST par tentative. Solde affiché de 5 960 jusqu’à confirmation, puis 3 460 pour Rayures et équipement gratuit. Scénario stade indépendant de 5 960 à 4 960, niveau 2, amélioration suivante inaccessible. Niveau maximal simulé séparément.
- Aucun changement des services économiques, contrôles CSRF, contrats, règles, backend, dépendances ou base. Aucune opération sur une carrière réelle. La protection serveur contre des transactions concurrentes reste hors de cette recette frontend.

Tests depuis frontend avec Node et dépendances installées

```powershell
npm.cmd test -- --watch=false --include="**/club-life/**/*.spec.ts" --include="**/club-shop/**/*.spec.ts" --include="**/club-dashboard/*.spec.ts" --include="**/club-calendar/club-calendar.spec.ts" --include="**/kit-preview/*.spec.ts" --include="**/club-api.spec.ts"
```

176/176 dans 13 fichiers. Nouveaux contrôles sur le focus, les compteurs, la visite du stade, les couleurs sans écriture et la cible du contour. Un dépassement de délai initial du calendrier pendant la recette simultanée n’a pas été reproduit isolément (35/35) ni au dernier passage groupé. Cause non établie. Routeur de test fourni au nouveau scénario StadiumCard. Aucun délai modifié.

Les proportions et animations sont adaptées au contenu, sans certification au pixel ni chronométrage du prototype. Aucun changement de composant partagé de maillot, navigation ou blason. Pas de nouvelle recette exhaustive de la création, de l’effectif ni du direct. Appareils physiques, zoom navigateur, clavier virtuel, lecteur d’écran et intégration réseau réelle restent à vérifier. Suite Angular complète, build de production et budgets à valider localement, puis GitHub Actions et Quality Gate sur la PR. Suite backend non relancée pour ce périmètre frontend et documentaire.

## Corrections après validation utilisateur

### G1 et G2 — Journal et Stade

Le stade réserve la place des commandes avant de dimensionner la photo. Une grille compacte répartit le nom, le stade et les commandes en paysage bas. Le journal utilise la place restante après l’article principal pour proposer zéro, une ou deux actualités précédentes. Les archives restent complètes et défilantes. Le bouton ivoire conserve son libellé et son gestionnaire. La flèche est décorative. Un article exceptionnellement long ou un zoom important peut nécessiter un défilement dans le panneau ou dans la page sur téléphone.

### G3 — Aperçus

Références Figma de la page 20, [Stade](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=156-48132), [Journal](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=156-48269), [Boutique](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=156-48406) et [Historique](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=156-48543). Interaction 156:128889. Les captures utilisateur précisent le contenu des bandeaux.

Le menu redistribue la hauteur en 180 ms et ouvre le panneau en 220 ms. Les aperçus utilisent le stade acquis, la première actualité, KitPreview en résolution 256 avec la tenue du club et les quatre statistiques historiques. Aucun appel de catalogue supplémentaire. Le libellé du maillot est mis en forme à partir de son identifiant. La miniature est la photo du niveau réel, différente du dessin de terrain de la référence. Le titre du journal peut être abrégé sur deux lignes dans l’aperçu. Le détail reste accessible au clic. Les aperçus sont réservés au pointeur précis avec survol et au focus clavier dans cette configuration, dans un menu d’au moins 310 × 330 px. Accès direct sur les formats plus exigus et tactiles.

### G4 — Étagères

Le chant occupe 24 des 39 unités du SVG. La hauteur de la plaque utilise 54 % de la hauteur totale du bois. Les deux plaques ont le même retrait et occupent chacune environ 44 % de la largeur. Images, blason et compteurs inchangés. Contrôle avec armoire vide, partiellement garnie et quatre compteurs à 12, dont 320 × 680.

### G5 — Validation complémentaire

- Edge, Angular sur localhost:4200, cache désactivé et API interceptée. Matrice précédente augmentée de 1440 × 700. Menu, journal et stade testés par redimensionnement sans rechargement. Le premier essai révélait la hauteur intrinsèque de la photo puis un dépassement de 53 px à 844 × 390. Contrôle final avec cinq niveaux et article courant de longueur normale. Aucun dépassement des dimensions du document ou des panneaux sur les 45 mesures.
- Quatre aperçus, position de la vitrine, tabulation, Entrée, Échap, réduction des mouvements, restitution du focus aux archives, aperçu du niveau 2 et lien vers la boutique des stades. Appui tactile émulé à 390 × 844 vers Boutique. Aucune transaction. Les captures et la séquence WebM échantillonnée restent hors dépôt.
- 177 tests sur 177 dans les 13 fichiers de la commande précédente. Un test ajouté pour les données des quatre aperçus. Deux assertions du journal ont détecté la flèche dans le texte du bouton lors du premier passage. La décoration est désormais en CSS et les assertions sont inchangées.
- La comparaison porte sur les écrans concernés. Pas de nouvelle validation exhaustive de toutes les autres routes ni d’essai sur appareil physique. Les validations manuelles et distantes indiquées plus haut restent nécessaires.
