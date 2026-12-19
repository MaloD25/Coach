# INT-02 — Composants communs et navigation

Base 01c92a9. [Identité](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=306-123328), [commandes](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=306-124100) et [navigation](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-7626).

## A — Ressources

Sous frontend/public/images/coach, quatre SVG issus du fichier Coach, 7 577 octets au total.

| Fichier | Nœud | Usage |
|---|---|---|
| mark.svg | 46:3 | Symbole vert sur papier |
| mark-light.svg | instance Symbole Coach de 310:7632 | Symbole crème sur fond sombre |
| ball.svg | 39:51 | Masque du ballon, opacité déplacée dans le CSS |
| corner.svg | 39:56 | Masque du quart de terrain |

Le PNG existant inclut le mot Coach et reste disponible. Conserver les tracés Lucide déjà fournis par lucide-angular et la pièce SVG de la barre. Les onglets du MASTER ont des libellés seuls.

## B — Navigation

PrivateNavbar conserve les routes et RouterLinkActive. La réservation du bas utilise la même variable que la barre fixe et tient compte de la zone sûre. Jusqu’à 760 px, en-tête 60 et barre basse 72. De 761 à 1250 px, barre haute 72, puis 80. Exception à 64 px sur les deux scènes en position absolue de l’accueil et du club dès 1200 px de large et sous 760 px de haut. Vérifier ces deux scènes en recette.

La surface verte opaque protège le contraste sur les anciens décors. Le thème est porté par l’hôte Angular. Au départ de la navigation, la barre mémorise la position visible et la largeur du biseau. Le nouvel onglet actif reprend cette géométrie pour une translation avec changement de largeur en 360 ms et décélération. La préférence système de réduction du mouvement désactive cette animation. Les routes de détail sans onglet actif conservent leur comportement. Le bouton de profil existant adopte le libellé bureau. Le dialogue de profil reste inchangé.

## C — Styles de présentation

Utiliser data-coach-theme="master" sur le conteneur. Dans styles/coach/controls.css, appliquer coach-button aux boutons natifs, avec public, danger ou icon selon le contexte. Fournir un nom accessible aux icônes seules. Pour les bascules utiliser aria-pressed. En attente, associer disabled et aria-busy, sans compter sur le CSS pour bloquer une action.

Utiliser coach-field sur input ou select avec label, aria-invalid et aria-describedby selon le cas. Réserver coach-dialog au dialog natif avec showModal(), titre associé, restitution du focus et gestion d’Échap. La classe panel place la fenêtre à droite. coach-message accepte success, role="alert" pour les erreurs ou role="status" pour les retours non urgents. aria-busy active l’indicateur avec texte explicite. Ces styles sont disponibles pour les prochaines pages. Les dialogues métier existants gardent leur fonctionnement.

## D — Cartes

PlayerCard conserve le rendu existant par défaut. Activer [master]="true" sur une carte sans classe de taille historique. Le conteneur pilote la largeur, le ratio vaut 4/7. Les cinq raretés reprennent les variables du socle. Le nom complet reste dans le DOM même en cas d’ellipse. Vérifier les noms en taille miniature et l’accès à la fiche avant adoption. La note utilise Barlow Condensed 900 à la place du tracé Impact de la maquette. Les écussons continuent de dépendre des données.

## E — Validation

31 tests ciblés réussis sur PrivateNavbar, ProfileMenu, PlayerCard et ClubLogoRenderer. Banc Angular temporaire sous Edge avec solde et joueurs fictifs. Aux six formats du plan, aucun débordement horizontal constaté, onglets de 44 px ou plus et aucune image cassée. À 320, 768 et 1440, navigation sur les cinq liens et vérification de la place d’un solde à douze chiffres. Premier focus au logo et transition nulle avec réduction système.

Après correction, 32 tests ciblés réussis, dont la reprise de position du marqueur. Recette Edge connectée au backend local sur Accueil, Effectif, Packs, Calendrier et Vie du club aux six formats, soit 30 captures hors dépôt. Les cinq pages affichent Barlow Condensed, le symbole clair, le solde et le fond #08251E. Aucun débordement horizontal constaté. Le marqueur était en mouvement à chaque changement de route contrôlé.

Le serveur de développement sur le port 4200 avait conservé un ancien gabarit avec le PNG et les icônes malgré les nouveaux styles. Après redémarrage, la recette a porté sur les pages connectées aux largeurs de 320, 390, 430, 768, 1024 et 1440 px. Pour reproduire le démarrage depuis `frontend/`, utiliser `npm.cmd start -- --poll 1500`. Vérifier dans le navigateur que la barre charge `mark-light.svg` et que son hôte porte `data-coach-theme="master"`.

Le responsable a validé le rendu après correction et confirmé la réussite de la suite Angular complète. Le build de production local reste à confirmer avec `npm.cmd run build` depuis `frontend/`. Les essais sur appareils physiques, le match en direct, les dialogues et le zoom restent à compléter. Vérifier les contrôles GitHub Actions et le Quality Gate SonarQube sur la PR avant fusion.
