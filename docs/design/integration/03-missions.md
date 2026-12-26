# 03 — Missions et matrice des dépendances

Les dépendances sont des prérequis de livraison proposés. Chaque ligne inclut le protocole de validation du plan. Les chemins Angular sont relatifs à src/app sous pages, core ou shared. Les liens ouvrent les fiches MASTER.

| Mission | Dépend de | Cibles | Références |
|---|---|---|---|
| INT-01 Ressources et socle | base responsive validée | voir le cahier INT-01 | [Ensemble](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10984) |
| INT-02 Composants et navigation | 01 | shared/components, app.html, styles.css, competition-themes.css | [4](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10992) [5](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10994) [8](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11000) [13](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11010) |
| INT-03 Accueil et authentification | 01,02 | home, login, register, privacy, service-unavailable, core/auth | [1](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10986) [2](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10988) [14](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11012) |
| INT-04 Création | 02,03 | club-creation, club-api, club-kits | [3](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10990) |
| INT-05 Accueil privé | 02,04 | club-dashboard, current-club, pack-api | [4](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10992) |
| INT-06 Gestion du onze | 02,05 | club-squad, club-kits, club-api | [5](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10994) |
| INT-07 Packs | 02,06 | club-packs, pack-api | [6](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10996) |
| INT-08 Compétitions | 02,05 | club-calendar, career-calendar-api, champions-league, competition-theme | [7](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10998) |
| INT-09 Direct | 02,08 | club-match, match-compact.css, live-shootout-scene, live-match-api | [8](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11000) [9](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11002) [14](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11012) |
| INT-10 Vie du club | 02,06 | club-life, club-shop, stadium-catalog, club-kits | [10](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11004) [11](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11006) |
| INT-11 Bilan et récompenses | 08,09,10 | club-season-report, ballon-or-ceremony, ballon-or-presentation | [12](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11008) |
| INT-12 Profil et paramètres | 02,03 | profile-menu, profile-api, profile-settings, privacy-notice | [13](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11010) [14](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11012) |
| INT-13 Audit final | 01–12 et lots fonctionnels retenus | toutes routes et .github/workflows/ci.yml | [Ensemble](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10984) |

## INT-01 — Ressources et socle



Contrôler le registre et comparer les poids avant/après.

## INT-02 — Composants et navigation

**/club   ·   ClubDashboard** — Socle privé et blason géant selon logoPalette. Icônes Lucide. Duel en tête sur téléphone. Barre basse jusqu’à 760 px. Composition D sur tablette. Marqueur B en 360 ms, dernière destination prioritaire. Survol du pack et accès aux cinq rubriques. Pack indisponible, reprise, noms sur deux lignes et changement de club.

**/club/squad   ·   ClubSquad** — Motifs tactiques du club, terrain et onze fixes. 390 vers 320 et 430 en quatre colonnes. Liste seule défilante. Sept colonnes sur tablette, six sur bureau. Compteur près de Titulaires. Sélection, permutation, formations, tactiques et choix de tenue. Poste vacant, retrait, gardien incompatible. Mes maillots dès deux modèles possédés.

**/club/match/:matchId   ·   ClubMatch** — Retransmission sportive. Championnat, coupe, C1 avec trophée en filigrane, Europa. B compact sur téléphone. Score surélevé, chrono centré. Fil central dès 360 px utiles en paysage. BUUUT !, blason et carte du buteur. Vitesses ×1, ×2, ×4, pause et accès par le bandeau adverse. But extérieur, tir, carton, arrêt. Utiliser les événements reçus sans inventer de passeur.

**ProfileMenu   ·   composant partagé hors routage** — Panneau A à droite sur fond de page inerte. Adapter 390 à 430 et 768 à 1024. En 320 utiliser la hauteur corrigée de 680, y compris pour les paramètres. Focus sur Fermer. Flèches, Début, Fin et Échap. Rendre le focus au déclencheur. Avec ou sans club, conflit, attente, suppression et déconnexion. Mentions de publication à fournir.

Vérifier navigation rapide, focus et compte avec ou sans club. Tester cartes dans packs, terrain et dialogues.

## INT-03 — Accueil et authentification

**/   ·   Home** — Fond crème et vert profond, motif géométrique et cartes d’origine. B sur bureau. Titre puis 3 + 2 cartes sur téléphone, éventail sur tablette. Défilement vertical libre. Survol du sachet, découverte par ancre. Cartes au toucher et au clavier. Inscription ou connexion. Durée finale du sachet à préciser.

**/login   ·   Login      /register   ·   Register** — Papier public, contrastes et typographies de la page 28. 390 vers 320 et 430 avec clavier ouvert. Adapter 1440 sur tablette, conserver le formulaire centré. Retour à l’accueil et bascule connexion / inscription. Garder les saisies après erreur. Focus, invalide, attente. Distinguer création de compte et échec de connexion automatique.

**/confidentialite   ·   Privacy      /service-unavailable   ·   ServiceUnavailable** — Fond public, états des champs et commandes de la page 28. 430 depuis 390, paysage depuis 768. Contenu long défilant, actions accessibles au clavier. Confirmer ou annuler, restaurer le focus, annoncer les erreurs et la reprise. Indisponibilité, aide, confirmation de simulation et échec. La préférence utilisateur reste déterminante.

Tester compte créé mais connexion échouée, bascule, champs conservés, navigation clavier et ancre.

## INT-04 — Création

**/create-club   ·   ClubCreation** — Fond C sans supporters. Lion, montagne et tour selon logoId. Trois étapes aux six formats. Laisser défiler la personnalisation en hauteur réduite. Identité → blason → maillot. Palettes indépendantes. Effacement après succès serveur. Noms longs, couleurs et confirmation. Préserver les données existantes. Aucun délai artificiel.

Vérifier payload nul pour supportersName, création unique, reprise après rejet et lecture des anciens clubs.

## INT-05 — Accueil privé

[Suivi INT-05 et mesures de navigation](INT-05.md) · PR nº 66 fusionnée.

**/club   ·   ClubDashboard** — Socle privé et blason géant selon logoPalette. Icônes Lucide. Duel en tête sur téléphone. Barre basse jusqu’à 760 px. Composition D sur tablette. Marqueur B en 360 ms, dernière destination prioritaire. Survol du pack et accès aux cinq rubriques. Pack indisponible, reprise, noms sur deux lignes et changement de club.

Tester compte à rebours, rappel désactivé, reprise du prochain match et nom long.

## INT-06 — Gestion du onze

[Suivi INT-06 et vérifications](INT-06.md) · Intégré avec INT-07.

**/club/squad   ·   ClubSquad** — Motifs tactiques du club, terrain et onze fixes. 390 vers 320 et 430 en quatre colonnes. Liste seule défilante. Sept colonnes sur tablette, six sur bureau. Compteur près de Titulaires. Sélection, permutation, formations, tactiques et choix de tenue. Poste vacant, retrait, gardien incompatible. Mes maillots dès deux modèles possédés.

Tester 30 cartes, permutation, poste incompatible, remplacement annulé, changement de tactique et tenue déjà équipée.

## INT-07 — Packs

[Suivi INT-07 et vérifications](INT-07.md) · Intégré avec INT-06.

**/club/packs   ·   ClubPacks** — Sachet latéral, fond du club et couleurs de rareté conservées. Adapter 390 aux deux autres téléphones et 768 au paysage. Cinq cartes, bilan défilant. Lever, déchirure et révélation. 220 / 300 / 420 ms selon rareté. Vol après confirmation uniquement. Réserve vide ou pleine, départs, erreur et dernier pack. Tester verrou et mouvement réduit.

Couvrir cinq révélations, réserve pleine, départs multiples, double appui, relecture sans nouveau tirage.

## INT-08 — Compétitions

[Suivi INT-08 et vérifications](INT-08.md) · Intégré dans main.

**/club/calendar   ·   ClubCalendar** — Socle seul, ticket, trophées et quatre identités de compétition. A sur téléphone, mois puis ticket. Marges de 10 px à 320. Fenêtre de 690 px maximum en portrait tablette. Mois voisins, classement, buteurs, phase de ligue et tableau. Retour au même mois. Résultat, tour absent, archives. Le serveur décide de la rencontre jouable.

Tester mois précédent/suivant, tours neutres, phases absentes, quatre codes buteurs, retour au mois initial. Archives étendues après F3.

## INT-09 — Direct

[Suivi des trois volets et recette](INT-09.md) · INT-09 et INT-10 sont intégrés dans main (PR nº 70).

**/club/match/:matchId   ·   ClubMatch** — Retransmission sportive. Championnat, coupe, C1 avec trophée en filigrane, Europa. B compact sur téléphone. Score surélevé, chrono centré. Fil central dès 360 px utiles en paysage. BUUUT !, blason et carte du buteur. Vitesses ×1, ×2, ×4, pause et accès par le bandeau adverse. But extérieur, tir, carton, arrêt. Utiliser les événements reçus sans inventer de passeur.

**/club/match/:matchId   ·   ClubMatch et LiveShootoutScene** — Décor de la compétition active et scène de tir à cinq zones. Empiler les listes sous 521 px. En paysage court placer le tireur à côté de la cage. Sortant, entrant, validation, reprise. Mi-temps, prolongations, tir et plongeon. Quota, conflit, mort subite, reprise réseau. Résultat officiel avant retour calendrier.

**/confidentialite   ·   Privacy      /service-unavailable   ·   ServiceUnavailable** — Fond public, états des champs et commandes de la page 28. 430 depuis 390, paysage depuis 768. Contenu long défilant, actions accessibles au clavier. Confirmer ou annuler, restaurer le focus, annoncer les erreurs et la reprise. Indisponibilité, aide, confirmation de simulation et échec. La préférence utilisateur reste déterminante.

Scinder en 09a score/fil, 09b événements et banc, 09c séance et résultat. Tester pause ×1/2/4, quota, 5 zones, interruption, reprise, publication unique.

## INT-10 — Vie du club

[Suivi des sept volets et recette](INT-10.md) · PR nº 70 fusionnée avec INT-09.

**/club/life   ·   ClubLife et TrophyCabinet** — Socle du club, vitrine et trophées avec quantité distincte. Adapter le 390 aux téléphones voisins. Volets à côté de l’armoire dès que l’espace le permet. Quatre volets en deux parties, 180 puis 220 ms. Titre en 320 + 420 + 260 ms. Doublon, palmarès et mouvement réduit. Lecture des titres à définir et persister.

**/club/life   ·   ClubLife      /club/shop   ·   ClubShop** — Stades, maillots, journal papier en Libre Baskerville. 390 vers 320 et 430, articles et archives défilants. Préserver les quatre accès en paysage. Ouvrir les rubriques, changer d’édition, prévisualiser une tenue et consulter les saisons. Solde, achat, activation, stade maximum. Confirmer miniature municipale et contrat du stade.

Séparer vitrine/journal puis stade/boutique. Tester éditions longues, doublons, possession, solde insuffisant et achat concurrent. Notification durable après F4.

## INT-11 — Bilan et récompenses

[Recette INT-11](INT-11.md) · Validation locale acquise. La sélection officielle du onze reste à valider.

**/club/season-report   ·   ClubSeasonReport** — A immersive, terrain noir et or en 4-3-3. Ballon d’Or en Georgia Bold. Sommaire fixe, chapitres défilants. Toucher la carte ou son nom. Les tailles de cérémonie sont celles des fenêtres. Révélation 3e, 2e, 1er puis podium 2–1–3. Passer annule la séquence. Préparation de la saison suivante. Données manquantes en tirets. Les vainqueurs européens sont affichés si disponibles. Le terrain attend la sélection officielle. Les archives supplémentaires restent hors périmètre.

Livrer le bilan existant puis enrichir après F1–F3. Tester podium stable, passer, saison suivante unique, fiche des 11 joueurs et archives immuables.

## INT-12 — Profil et paramètres

[Recette INT-12](INT-12.md) · Panneau A intégré, validation en attente. PR commune avec INT-11.

**ProfileMenu   ·   composant partagé hors routage** — Panneau A à droite sur fond de page inerte. Adapter 390 à 430 et 768 à 1024. En 320 utiliser la hauteur corrigée de 680, y compris pour les paramètres. Focus sur Fermer. Flèches, Début, Fin et Échap. Rendre le focus au déclencheur. Avec ou sans club, conflit, attente, suppression et déconnexion. Mentions de publication à fournir.

**/confidentialite   ·   Privacy      /service-unavailable   ·   ServiceUnavailable** — Fond public, états des champs et commandes de la page 28. 430 depuis 390, paysage depuis 768. Contenu long défilant, actions accessibles au clavier. Confirmer ou annuler, restaurer le focus, annoncer les erreurs et la reprise. Indisponibilité, aide, confirmation de simulation et échec. La préférence utilisateur reste déterminante.

Tester flèches, Échap, restitution du focus, préférences après reconnexion, conflit et annulation de suppression.

## INT-13 — Audit final



Rejouer les parcours complets sur ancienne et nouvelle carrière. Rechercher styles orphelins et contrats divergents. Documenter les écarts et vérifier les contrôles distants.
