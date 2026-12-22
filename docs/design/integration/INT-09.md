# INT-09 — Match en direct

Branche `feature/int-09-live-match`, base 661c94e. Une PR pour les trois volets. Recette graphique et technique à valider.

Références [Design System 28](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790), [MASTER 29](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983), sections [08](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11000), [09](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11002) et [14](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11012). Les captures de comparaison restent hors Git.

## INT-09A — Direct

Sur `/club/match/:matchId`, ClubMatch charge le coup d’envoi et la progression. Le direct reprend en pause à la minute sauvegardée. L’horloge ne doit pas avancer pendant une commande en cours. Les contrôles existants pilotent toujours le service LiveMatchApi. Aucune nouvelle source de données.

Score central, blasons, buteurs, compétition et commandes au-dessus du fil défilant. Thème MASTER limité au match. Palette championnat pétrole et or, coupe brune et ambre, C1 bleu nuit et azur, C3 anthracite et orange. Repli neutre pour un code inconnu. Réemploi de la navigation privée et des tracés existants. Ressources Figma C1 dans `frontend/public/images/match/` avec masque alpha du trophée et deux étoiles SVG. Réserve mobile de la navigation déduite une seule fois.

## INT-09B — Temps forts et compositions

Les cartes PlayerCard MASTER représentent les joueurs de la session. Le fil conserve les commentaires radio. Les priorités, durées en minutes de jeu et distinctions domicile/extérieur sont inchangées. Entrée par identifiant d’événement selon le storyboard G2. Animation du carton et entrée décalée du remplaçant. Les événements présents à la première lecture ne rejouent pas leur entrée. Le profil et la préférence système neutralisent les effets. Aucune attente supplémentaire dans la simulation.

Terrain pour le onze adverse, maillots des titulaires et liste des remplaçants. La composition adverse suspend puis restitue le direct. Le banc laisse l’horloge tourner. Le retour par Fermer ou Échap rend le focus après le rendu du bouton. Le serveur confirme chaque remplacement. Une erreur de concurrence provoque la relecture existante. Les listes positionnent leurs éléments accessibles dans leur propre zone de défilement.

## INT-09C — Prolongations, séance et bilan

Les périodes et la fin viennent du serveur. LiveShootoutScene conserve ses cinq directions, ses trajectoires et le verrouillage pendant la réponse et la révélation. Cartes du tireur et du gardien, tentatives et score de séance. Le résultat officiel conserve la distinction, le fil, le cumul et la décision européenne disponibles. L’échec de publication garde le bouton de reprise. Les états sans maquette spécifique réutilisent boutons, palette et messages du direct.

## Recette du 22 décembre 2026

Depuis frontend, après mise à l’écart du cache TypeScript illisible qui bloquait la compilation, deux exécutions réussies dont la dernière après ajustements. 96 tests dans 9 fichiers. Assertions renforcées pour la carte du tireur, le côté du carton et la reprise sans nouvelle animation.

```powershell
npm.cmd test -- --watch=false --include="**/club-match/*.spec.ts" --include="**/live-match-api.spec.ts" --include="**/player-card.spec.ts"
```

Edge sans cache sur localhost:4200, route Angular /club/match/42. Requêtes /api/ interceptées, données synthétiques, aucune carrière réelle sollicitée. Vérification du DOM, de la couleur calculée C1, du chargement des polices et des commandes.

- Démarrage, chargement, erreur, reprise à 34′, pause, vitesse profil ×2 puis ×1 et ×4. Une seule avance en attente avec une réponse de 2,4 s. Confirmation du saut, annulation, 45′, temps additionnel et prolongations.
- But dans chaque camp avec même identifiant joueur, arrêt, jaune, deuxième jaune, rouge, gardien de secours, joueur exclu absent des choix, composition adverse, annulation, retour du focus, remplacement DG par BU pendant la lecture. Conflit 409 suivi de la relecture de progression.
- Cinq doubles clics sur cinq directions donnent cinq envois aux indices 0 à 4. Rechargement, erreur de tir, mort subite, dernier arrêt, deux tentatives de publication sans renvoi du tir. Réduction système observée sur le ballon et classe de réduction profil contrôlée séparément.
- C3, qualification 3–2 et élimination 1–2 au cumul. Retour calendrier et prochain adversaire sans démarrage automatique.
- Redimensionnement dynamique du direct, de la composition adverse, du banc, de la séance et du bilan aux formats 1440×810, 390×844, 768×1024, 320×680, 1150×540, 1280×600, 1920×1080, 944×690, 650×880, 844×390, 430×932, 1024×768, 761×660, 1251×680. Aucun débordement horizontal du document observé. Défilement naturel en 844×390, sur le banc en 320×680 et 3 px en séance à 1150×540. Après ajustement des commandes, nouvelle passe direct et séance.

## Corrections après validation graphique

### G1 — Composition adverse

Le terrain élargi utilise trois rangées et un gardien décalé dans l’espace entre les défenseurs sur ordinateur. Le nom complet apparaît une seule fois sous chaque carte. La fenêtre conserve le dialogue natif, le bouton Fermer, la suspension du direct et la restitution du focus.

Largeurs des cartes mesurées après modification dans Edge, comparées au calcul initial de 8,6 dvh. À 1440 × 810, environ 70 → 105 px. À 1920 × 1080, environ 93 → 149 px. La note moyenne et les onze cartes sont visibles sans défilement dans les formats ordinateur testés.

### G2 — But

[Design System, mouvement](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=306-130296), [rythme du direct](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=197-4719), [storyboard C](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=200-6372) et [prototype MASTER C1](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-71690). Frames 310:71364, 71527, 71690, 71853 et 72016. Les transitions Smart Animate et les consignes écrites donnent les poses et le rythme. Pas de pistes natives exportées par get_motion_context pour le cadre But.

Le fondu unique de 1,05 s a été remplacé par deux pistes indépendantes, une par côté, avec interpolation CSS ease-out. Le blason suit les tailles relatives 60 → 172 → 278 → 318 sur une largeur de référence de 330. Cri latéral, maintien, fondu et montée de la carte de 62 unités sur 496. Vert et or pour le club, framboise et blanc pour l’adversaire. La couleur de la compétition reste sur le score et la révélation.

| Vitesse | Entrée | Cri | Maintien | Fondu | Carte | Total |
|---|---:|---:|---:|---:|---:|---:|
| ×1 | 200 | 300 | 800 | 300 | 350 | 1 950 ms |
| ×2 | 100 | 150 | 400 | 150 | 175 | 975 ms |
| ×4 | 70 | 90 | 130 | 80 | 120 | 490 ms |

La vitesse est lue à l’arrivée du temps fort. La pause fige les pistes. Un nouveau temps fort remplace le précédent du même côté. Réduction des mouvements du profil ou du système, carte et annonce fixes sans transition. La simulation, le score et le fil restent immédiats même si le prototype change le score au cri. Les distances à ×4 sont réduites par adaptation, les valeurs exactes ne sont pas chiffrées dans la consigne Figma. Sur mobile, le nom accompagne le blason et le bandeau de minute arrive avec la carte. La hauteur du panneau reste adaptée à la place disponible.

### G3 — Commandes

[MASTER 390, menu ouvert](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-67000) et [pause](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=310-67490). Lecture/pause et avance finale en SVG, sélecteur central incliné, options ×1, ×2, ×4. Les symboles numériques du MASTER restent visibles. Les noms des actions restent disponibles aux technologies d’assistance. Le menu se ferme au choix, à la sortie du focus ou par Échap.

### G4 — Remplacements

Le côté gauche utilise les tracés de terrain, FORMATION_LAYOUTS et KitPreview en 256 px avec modèle, palette et blason du club. Le côté droit reste une liste de cartes MASTER à défilement indépendant. Sélection par boutons radio natifs, confirmation explicite. Les événements de changement, les expulsions et le gardien de secours sont appliqués aux identifiants du coup d’envoi, puis confrontés aux titulaires de la progression. Pour une reprise incomplète, les entrants manquants remplissent les places sorties dans l’ordre reçu, hors expulsions. Plusieurs événements manquants rendent leur affectation exacte incertaine.

**Limite du contrat actuel.** LiveMatchSessionController expose squad et starterIds, sans les postes assignés ni la formation figée. L’adversaire utilise le 4-3-3 de CareerOpponentLineupService. Un adversaire à cinq défenseurs ne peut pas être validé avec ce contrat. Le club utilise une lecture supplémentaire du GET existant /api/clubs/me/match-configuration uniquement pour répartir les lignes. Aucun joueur n’est lu depuis la composition enregistrée. Repli visuel 4-3-3 si la configuration échoue. Une configuration modifiée depuis le coup d’envoi peut donc différer de la formation historique.

### G5 — Recette des corrections

API interceptée avant navigation, Edge sans cache. Vérification du DOM, des dimensions et des animations de la version servie après correction d’une erreur de compilation intermédiaire. Les captures chronologiques positionnent les animations CSS réellement rendues aux temps indiqués, sans prétendre mesurer les performances du navigateur.

- Direct, adversaire et banc redimensionnés sur les 14 formats ci-dessus. Aucun débordement horizontal du document. Dialogue adverse défilant uniquement à 320 × 680 et 844 × 390. Défilement global du banc à 320 × 680, 390 × 844, 430 × 932 et 844 × 390. Direct défilant à 844 × 390.
- Deux camps, pause, buts successifs, changement de vitesse, redimensionnement, reprise sans nouvelle animation et réduction système puis profil. Menu testé par Entrée, Tabulation et Entrée, vitesses ×1, ×2 et ×4, lecture/pause et confirmation du saut puis annulation.
- Club en 4-3-3, 5-3-2 et 4-2-3-1. Maillot personnalisé, dix choix après expulsion, sélection sans requête avant confirmation, conflit HTTP 409 et relecture, fermeture par Échap et retour du focus. Deux remplacements successifs au même emplacement, identifiants 2 → 12 → 14.
- Les trois tests ajoutés couvrent le clic sur le maillot, la reprise partielle avec une réserve disponible et la fermeture du sélecteur. Les assertions fonctionnelles existantes restent en place.

**Résultat final des tests ciblés** — 99/99 dans 9 fichiers avec la commande ci-dessus. La première version du test de reprise simulait un banc vide, état où le formulaire de sélection n’est pas affiché. Une réserve a été ajoutée aux données de test.

## Limites et sécurité

Les proportions, animations CSS et placements compacts sont adaptés aux données et ne sont pas certifiés au pixel près. Les séries de captures échantillonnent les transitions sans mesure exacte de leur cadence. Les données synthétiques peuvent présenter un historique partiel. Matrice de 66 cas non rejouée exhaustivement, appareils physiques, lecteur d’écran, zoom et reprise depuis un onglet en arrière-plan non validés. Pas de validation réseau réelle.

Aucun changement backend, de contrat HTTP, SQL, authentification, attribution des résultats ou dépendance. Aucune écriture de test sur la base de développement. Suite complète Angular, build, budgets de production, GitHub Actions et Quality Gate restent à contrôler par le responsable. Suite backend non exécutée, lot frontend et documentaire.
