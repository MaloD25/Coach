# INT-06 — Effectif

Branche `feature/int-06-squad` issue de `33e7545`. Une PR vers main après validation. [Design system](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/?node-id=307-4790) · [MASTER, section 05](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10994).

## Périmètre et décisions

- **A — Audit et structure.** Captures avant modification sur trois formats. ClubSquad conserve le chargement du club, des joueurs, du onze, de la configuration et des tenues. Aucune commande de filtre ou de tri ne préexistait. La navigation privée est inchangée.
- **B — Terrain.** Les lignes suivent la formation configurée. Le dernier emplacement reste celui du gardien. Le terrain utilise les marquages et le motif tactique exportés de Figma dans `public/images/squad/markings.svg` et `tactics.svg`. Les maillots suivent le club et la tenue équipée.
- **C — Joueurs.** PlayerCard en mode MASTER pour Ticket, Rookie, Titulaire, Star et Goat. PlayerCardDialog reçoit un mode facultatif pour la fiche Effectif. Les Packs conservent le mode par défaut. Les noms longs peuvent être abrégés sur le terrain et sur les cartes. La fiche donne le nom complet.
- **D — Gestion.** Titulaires et remplaçants défilent dans la liste. Une sélection explicite ouvre les actions, y compris depuis le terrain dans les autres onglets. Info donne accès au retrait avec confirmation. Les huit formations, les six tactiques et le sélecteur de maillots dès deux modèles restent disponibles.
- **E — Déplacements.** Glissement natif ou sélection puis choix de la cible. Un poste vacant accepte aussi le dépôt si la règle existante de complétion le permet. Avec plusieurs places vides, le client ne construit pas de onze partiel. La compatibilité reste celle du jeu. Le retour serveur valide la modification.
- **F — Isolation.** Aucun changement de dépendance, budget, service, contrat HTTP, garde, CSRF, backend ou base. L’ajustement du style global pour la barre mobile cible la présence de ClubSquad. Aucune intervention sur les données du responsable.

## Recette du 21 décembre 2026

Edge sur `localhost:4200/club/squad`, application Angular réelle et API interceptée avant navigation. La simulation en mémoire permet de recharger le onze sans persistance en base. Vérification du DOM, du fond calculé, des 23 cartes MASTER, des deux SVG et des polices Barlow et Barlow Condensed (HTTP 200). Galerie temporaire hors dépôt, avec exports Figma redimensionnés et données fictives. Le premier jeu de données avant refonte omettait le solde. Les joueurs, les tenues et le blason dépendent des réponses API.

| Contrôle | Résultat observé |
| --- | --- |
| Redimensionnement sans rechargement | 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810, 1920×1080. Aucun débordement horizontal. En vue initiale, seul 844×390 nécessite un défilement global de 100 px. |
| Formations | Rangées contrôlées de l’attaque à la défense, puis un gardien pour chacune des formations 4-3-3, 4-2-3-1, 4-4-2, 4-5-1, 3-4-3, 3-5-2, 5-3-2 et 4-1-4-1. Sélection du pressing haut vérifiée. |
| Glissement à la souris | Réserve vers terrain, retour sur un remplaçant, permutation de titulaires puis poste vacant. Un PUT par succès, onze identifiants distincts. Rechargement après permutation conforme. Gardien incompatible et annulation native sans écriture. Échec HTTP simulé avec message et onze conservé. |
| États | 30 joueurs avec défilement interne, terrain vide, effectif vide, composition indisponible, sélection, fiche, annulation du retrait et choix de tenue. |
| Accessibilité | Émulation tactile à 390×844, remplacement en deux appuis et annulation. Sous réduction des mouvements, Entrée active le bouton, le focus rejoint le terrain, Tab atteint un joueur et Échap annule sans écriture. Grossissement visuel moteur à 150 %. |

Limites de la recette initiale et actuelle : le glissement HTML natif dépend du navigateur et du périphérique. Utiliser les boutons pour le clavier et le tactile. L’annulation native a été testée par le protocole du navigateur, sans validation de la touche physique pendant un glissement. Le grossissement émulé ne couvre pas le zoom de bureau. Téléphone physique, lecteur d’écran, backend réel et comparaison pixel par pixel restent hors de cette recette.

## Non-régression

La correction INT-05 de main réserve un espace stable pour la barre de défilement. Les cinq routes privées présentent les mêmes hauteurs et alignements du menu et du profil par format. Un seul marqueur actif et ouverture puis fermeture du profil contrôlés.

| Hauteur de navigation | Fenêtres |
| --- | --- |
| 60 px | 320×680, 390×844 |
| 72 px | 768×1024, 1024×768, 1150×540 |
| 64 px | 1200×759, 1280×600, 1440×700 |
| 80 px | 1251×760, 1440×810 |

Le stash INT-02 `2af2293` reste intact. Le correctif CSS de main couvre le besoin du calcul JavaScript historique et de son test spécifique. Les mesures ci-dessus actualisent les anciennes observations. Aucun changement utile à réappliquer.

## Ajustements après la première recette

Le responsable a validé le retrait du volet de l’accueil et de la mise en avant automatique du meilleur joueur. La page ne demande plus le journal, l’effectif ni la configuration tactique. Les accès à Vie du club, Effectif et Calendrier restent disponibles.

Le bandeau entier est un lien Angular avec focus visible. Les sept clics testés (détails, nom, blason, centre, libellé et deux bords) et Entrée ouvrent le calendrier. Aucun lien imbriqué, lancement ou simulation de match. Sans prochain match en fin de saison, le lien conserve sa destination vers le bilan. Accueil sans débordement à 1440×810, 1150×540, 768×1024, 390×844 et 320×680. Hauteurs de navigation respectives de 80, 72, 72, 60 et 60 px.

La fiche MASTER place les actions sous les informations et limite la largeur de carte selon les deux axes. À 1366×650, 1150×540, 1440×810, 768×1024, 390×844, 320×680 et 844×390, la fiche testée tient sans défilement. Le changement de poste active le choix de cible. Le bouton rouge ouvre toujours la confirmation, annulée pendant la recette avec API simulée.

Le [filigrane original de la carte GOAT](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=306-123477) fournit les deux tracés de `images/coach/ball.svg`. Un masque de luminance conserve les découpes et reprend l’encre de chaque carte MASTER. Opacités mesurées dans Edge : Ticket 6,5 %, Rookie et Titulaire 8,5 %, Star 7 %, Goat 7,3 %. Les usages hors MASTER gardent leur apparence.

**Tests ciblés** — 87 réussites dans 9 fichiers Angular (Effectif, cartes et dialogue, navigation, profil, API club, blason, Packs et accueil). Les huit tests spécifiques au volet supprimé ont été retirés. Les tests de navigation couvrent le lien unique, le calendrier et la fin de saison. Aucune suite complète ni build de production exécutés. Le responsable valide la galerie, la suite Angular, le build et ses budgets, puis les contrôles GitHub Actions et SonarQube avant fusion.
