# INT-08 — Calendrier et compétitions

Branche `feature/int-08-calendar`, base locale `7442959`. Une seule PR vers main. Validation du responsable en attente.

[Design system](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790) · [MASTER 07](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10998)

## A — Calendrier

Sur `/club/calendar`, ClubCalendar conserve les états de saison, le mois UTC, les cases hors mois et la sélection par popover natif. Le décor SVG existant, les polices MASTER, la navigation privée et ClubLogo sont réutilisés. Deux colonnes 60/40 sur ordinateur. Le mois précède le ticket sur téléphone. Les abréviations, le libellé accessible et le détail de chaque rencontre complètent les couleurs.

## B — Ticket

Un seul gabarit pour le prochain match de la saison. Le bouton affiche les deux blasons, la compétition, le tour, la date et le lieu. Le clic ouvre `/club/match/:matchId`. Consulter un autre mois ou une fiche de résultat ne rend aucune rencontre jouable. Sans prochain match, les commandes existantes de progression, de démarrage et de bilan dépendent toujours de l’état reçu.

## C — Championnat

Aperçu de neuf clubs centré si possible sur le joueur, rang et points sur téléphone. La fenêtre détaillée conserve l’ordre serveur, les dix colonnes, les repères de qualification, les journées et les buteurs. Aucun recalcul des égalités.

## D — Compétitions

La compétition principale suit le prochain match. L’aperçu de coupe utilise le tour correspondant dans le tableau existant. Les autres tours, les inconnues, les scores et les tirs au but restent consultables dans CompetitionBracket. ChampionsLeaguePanel conserve les variantes de phase de ligue et d’élimination directe, les cumuls et les affiches européennes. CompetitionDialog garde sa fermeture native et le retour du focus.

Le thème reprend les codes existants. Ivoire #faecd8 et vert #043c2d, ocre #fbc45e, bleu #112e56 et anthracite #24292d avec orange #fc7c15. Les références et les exports de coupe et de C1 ont été récupérés hors dépôt. Les trophées WebP existants sont réutilisés. Le calendrier et la vitrine partagent la correspondance pays / trophée. Aucun nouveau binaire.

## E — Recette Edge

Serveur Angular local sur 4200, profil temporaire, cache désactivé, interception CDP de toutes les requêtes /api/ avec données fictives. Vérification du DOM, de Barlow Condensed, des images et de la hauteur du document. Captures avant à 390, 768 et 1440 px, galerie locale hors Git.

Redimensionnement sans rechargement à 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080. Aucun débordement horizontal global observé. Défilement naturel sur les formats courts et à 320 px. Les tableaux défilent localement. Réduction des mouvements vérifiée sur le trophée.

Scénarios simulés vérifiés en plusieurs passages, dont le changement décembre / janvier, mai 2027 sur six semaines, mois mixte, match joué ou futur, quatre tickets, égalité, classement complet et vide, fin de saison, absence d’Europe, C1, C3, qualification, élimination, tableau partiel, finale, buteurs, chargement, erreur HTTP et restitution du focus. Parcours du bandeau de l’accueil au calendrier puis à la route du match sans écriture API.

Écarts assumés au MASTER pour conserver les informations du jeu. Les libellés de rencontre restent disponibles dans les cases, les statistiques supplémentaires défilent et les tableaux connectés sont conservés sur mobile. Les données de démonstration peuvent combiner des états indépendants. La recette ne couvre pas un compte réel, un appareil physique, un lecteur d’écran ni tous les niveaux de zoom.

## F — Non-régression

CareerCalendarApi conserve les lectures de saison, progression, mois, classement, journées, coupe, fonctionnalités européennes, C1, C3 et buteurs. Les chargements différés restent déclenchés à l’ouverture. Aucun changement de contrat, de simulation, de sécurité, de backend ou de base. Aucune modification du match en direct.

Depuis `frontend/`, 95 tests réussis dans huit fichiers. Les assertions portent notamment sur le passage à janvier 2028, les quatre thèmes, le libellé des boutons, les quarts et les tirs au but.

```powershell
npm.cmd test -- --watch=false --include="**/club-calendar/*.spec.ts" --include="**/player-card-dialog.spec.ts" --include="**/career-calendar-api.spec.ts" --include="**/trophy-cabinet.spec.ts" --include="**/europa-league.spec.ts" --include="**/competition-theme.spec.ts"
```

Suite Angular complète, build de production et budgets, validation graphique, GitHub Actions et Quality Gate SonarCloud à confirmer par le responsable.

## G — Corrections après validation

- G1. Le popover natif conserve une structure commune aux quatre compétitions. La souche latérale passe sous les blasons sur téléphone. Elle affiche le tour et le lieu fournis par les fonctions de présentation existantes. VS remplace le tiret tant que les deux scores ne sont pas connus. Les tirs au but et l’issue de coupe sont conservés. Le détail reste consultatif. Le bouton Jouer appartient uniquement au ticket du prochain match.
- G2. Les ombres de 1 px suivent le canal alpha du blason personnalisé dans le calendrier uniquement. Contrôle Edge du SVG recoloré et du filtre calculé sur le ticket avec des blasons blancs, ivoire, noirs, multicolores et ajourés. L’image officielle adverse reste sans filtre.
- G3 et G4. Arrondi extérieur de 9 px. Les écussons suivent les dimensions de leur case. À 1440 × 810 sur cinq semaines, la largeur mesurée passe de 32,4 px théoriques à 45 px environ. Le libellé de coupe se raccourcit en C dans les cases étroites. Le nom complet reste accessible dans le libellé et le détail.
- G5. Le style Fermer de la fiche joueur est partagé dans controls.css. La fiche conserve ses marges. La fermeture native et le retour du focus ont été contrôlés dans Edge.
- G6. Recette sur localhost:4200 avec les quatorze dimensions ci-dessus, mois de cinq et six semaines, redimensionnement continu de la même page, ouverture et fermeture. Aucun débordement horizontal global observé. Les formats courts autorisent le défilement. Les variantes des quatre tickets et des fenêtres de compétition ont été contrôlées avec les données simulées, sans écriture API.

Les nouvelles références du responsable priment pour le détail des matchs. Le motif utilise le filigrane de ballon existant. Les textes longs peuvent occuper plusieurs lignes. L’analyse SonarCloud et les budgets restent à valider sur la version finale.
