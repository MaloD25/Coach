# INT-05 — Accueil connecté

Branche `feature/int-05-dashboard` issue de `e256ab8` (PR nº 65). Une seule PR vers main. L’actualisation initiale et la création de branche ont fait l’objet d’une autorisation ponctuelle. Le responsable conserve les opérations de clôture selon [la répartition permanente](README.md).

## A — Navigation privée

Le correctif compact à partir de 1200 px de large et jusqu’à 759 px de haut était limité aux hôtes Accueil et Vie du club. La présence d’un ascenseur modifiait aussi la largeur disponible. La règle compacte s’applique désormais au composant partagé. Le document réserve la gouttière sur les routes privées. Le navigateur adapte la largeur sans écouteur de redimensionnement supplémentaire ni masquage du contenu. Sur mobile, la racine laisse le dashboard déduire la barre basse une seule fois.

Le stash `2af2293` (4 fichiers, +50/−13) est intact. La règle de hauteur a été reprise sélectivement. Les mesures ci-dessous remplacent les hypothèses du correctif de largeur de l’époque. Ne retirer le stash qu’après contrôle de la correction effectivement fusionnée dans main et décision du responsable.

Edge, pixels CSS à zoom constant, navigation par les liens Angular. Chaque cellule donne la hauteur de la barre supérieure avant et après. La dernière colonne donne l’abscisse arrondie du bouton Profil.

| Route | 1440 × 700 | 1440 × 810 | 1024 × 768 | 390 × 844 | 1280 × 600 | Profil à 390 × 844 |
|---|---|---|---|---|---|---|
| /club | 64 → 64 | 80 → 80 | 72 → 72 | 60 → 60 | 64 → 64 | 321 → 321 |
| /club/squad | 80 → 64 | 80 → 80 | 72 → 72 | 60 → 60 | 80 → 64 | 321 → 321 |
| /club/packs | 80 → 64 | 80 → 80 | 72 → 72 | 60 → 60 | 80 → 64 | 336 → 321 |
| /club/calendar | 80 → 64 | 80 → 80 | 72 → 72 | 60 → 60 | 80 → 64 | 321 → 321 |
| /club/life | 64 → 64 | 80 → 80 | 72 → 72 | 60 → 60 | 64 → 64 | 321 → 321 |

Après correction à 1440 × 700, le menu commence à 159 px et mesure 710 px sur les cinq pages. Le profil passe de 1289–1303 à 1289 px. Contrôles supplémentaires sur les cinq routes à 320 × 680, 768 × 1024 et 1150 × 540. Un seul marqueur actif par destination. Dialogue Profil ouvert et fermé avec Échap sur chaque route. Les données secondaires des autres pages sont partiellement simulées, leur contenu métier complet reste hors recette.

## B à E — Composition, club, accès et carrière

La référence confirmée est le [MASTER 04](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10992), avec filigrane dynamique, liens et pack entouré de deux cartes. Le socle est le fond privé. Les 15 fichiers de `frontend/public/images/dashboard/` proviennent de Figma (11 courbes, arc, ballon, deux cercles). Pack commun avec INT-03 vérifié par SHA-256, cartes décoratives Kane et Olise réutilisées. Le véritable effectif reste distinct de l’illustration promotionnelle.

Réemploi de PrivateNavbar, ProfileMenu, ClubLogo, PlayerCard, KitPreview, des thèmes de compétition et des fondations typographiques. La palette du blason colore le fond après validation hexadécimale. Le volet natif sous le ticket conserve le journal, le maillot, la formation, le meilleur joueur et le calendrier. Le bandeau ajoute la date, le lieu et l’action directe du match. Championnat vert selon le MASTER, coupe ocre, C1 bleue et C3 anthracite et orange.

Le résumé existant GET /api/clubs/me/calendar/season fournit la date de départ, le prochain match et l’état de progression en un seul appel. Dans CareerSeasonService, findPilotSeason et findNextMatch utilisent progression.nextPlayerMatch. Le libellé affiche les années comme le calendrier et non un numéro de carrière supposé. Les identifiants, les équipes, les dates et les destinations restent dynamiques. Aucun changement de service, contrat, garde, backend, migration, dépendance ou budget. Les flux sont liés à la destruction du composant. Le compteur conserve son délai de cinq secondes entre relances après expiration.

## F — Recette locale

Route Angular réelle sur localhost:4200 dans Edge temporaire, cache désactivé et API interceptées. Le DOM, les dimensions, le thème, les fichiers de fond, le pack et les polices Barlow ont été contrôlés. Les données et la session sont simulées. Aucune action sur la carrière de développement. Les captures restent hors Git.

Redimensionnement sans rechargement sur 320 × 680, 390 × 844, 430 × 932, 650 × 880, 761 × 660, 768 × 1024, 844 × 390, 944 × 690, 1024 × 768, 1150 × 540, 1251 × 680, 1280 × 600, 1440 × 810 et 1920 × 1080. Aucun débordement horizontal constaté. Le scénario de référence, volet fermé, demande un défilement vertical seulement à 844 × 390 (129 px). Le volet ouvert ou les contenus longs peuvent allonger la page.

Contrôles Edge avec blasons variés, palette modifiée, nom long, solde à douze chiffres, quatre compétitions, réserve de zéro à trois packs, fin de saison, absence de rencontre, chargement et erreurs HTTP. Accès tactile émulé à Packs sans ouverture, Tab vers le pack, survol et focus (déplacement mesuré de 11,7 px à 1440), réduction des mouvements (transition à 0 s), zoom visuel à 150 %. Le marqueur commun garde ses 360 ms, le pack utilise 180 ms.

Tests ciblés réussis, 63 tests dans six fichiers. Depuis `frontend` avec les dépendances installées, reproduire au besoin avec la commande suivante.

```powershell
npm.cmd test -- --watch=false --include="**/club-dashboard.spec.ts" --include="**/private-navbar.spec.ts" --include="**/profile-menu.spec.ts" --include="**/career-calendar-api.spec.ts" --include="**/competition-theme.spec.ts" --include="**/club-logo.spec.ts"
```

## Validation du responsable

- [ ] Vérifier la galerie et la route /club avec une session autorisée en lecture seule. Contrôler notamment le rendu du journal, le profil, le ticket et les transitions sur appareil physique.
- [ ] Depuis frontend, exécuter `npm.cmd test -- --watch=false` puis `npm.cmd run build`. Reporter totaux, erreurs et budgets.
- [ ] Contrôler le diff et les ressources, créer les trois commits puis la PR unique. Vérifier GitHub Actions et le Quality Gate SonarQube avant décision de fusion.
- [ ] Après fusion, vérifier les cinq barres sur main avant de décider du sort de l’ancien stash.

Les suites backend locales ne sont pas demandées pour ce diff frontend et documentaire. La recette simulée ne valide ni une session backend réelle ni une progression de carrière.
