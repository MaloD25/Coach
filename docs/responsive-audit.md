# Coach — RESP-01 · Audit responsive

## Suivi RESP-07 · Match en direct et tirs au but

Le périmètre actuel de RESP-07 couvre le direct, les remplacements, le résultat et les tirs au but. Le tableau de découpage en fin d’audit reste historique.

- À partir de 1200 px, la composition de référence conserve la hauteur disponible sous la navigation. En dessous, la page défile naturellement. Jusqu’à 860 px, les commandes et l’accès aux remplacements précèdent les temps forts côte à côte et le fil de commentaires. Le fil conserve son propre défilement et ses identifiants d’événements. Jusqu’à 520 px, les listes de remplacement se superposent verticalement. Le retour au direct rend le focus au bouton d’ouverture.
- Le tableau de score, le terrain adverse et les résultats utilisent les données existantes. Le contrat `LiveMatchEvent` ne fournit pas de passeur décisif. Aucun indicateur de passe ou panneau statistique n’est déduit des commentaires.
- La séance réutilise les cinq directions de `LiveShootoutScene`. Sous 1200 px, les décalages verticaux du gardien utilisent la hauteur intérieure réelle de la cage en `cqh`, y compris quand sa hauteur minimale s’applique. Le ballon garde ses coordonnées en pourcentage. En paysage entre 500 et 1199 px avec au plus 480 px de hauteur, le tour et la carte du tireur passent à côté du but. Aucun nouvel asset graphique ni écouteur de redimensionnement.
- Sur une carrière isolée, tester un match en cours puis en pause, faire défiler d’anciens commentaires, ouvrir la composition et confirmer un remplacement. Tourner l’appareil en pleine séance, tester un double appui et une interruption réseau puis reprendre depuis la progression serveur. Contrôler le retour d’arrière-plan, les zones sûres et le défilement au toucher sous Safari iOS et Android. Les simulations Edge avec API fictive ne valident pas la persistance réelle.

## Suivi RESP-06 · Vie du club et personnalisation

Sous 780 px, le flux suit l’ordre titre et nom, armoire complète, journal et archives, stade et supporters, boutique. De 780 à 1199 px, le journal et le stade se placent à droite de l’armoire, la boutique en dessous. Dès 1200 px, `.club-showcase` utilise `display: contents` pour conserver les positions historiques dans la scène desktop.

Le recadrage CSS de `club-life/background-club-life.webp` (1672 × 941, 61 572 octets) utilise le rectangle de 698 × 826 px à partir de (30, 102). Le rapport est fixe. Les étagères et le compartiment inférieur restent solidaires, avec les statistiques et la véritable carte du buteur dans le meuble. Cette décision remplace l’option initiale de statistiques séparées. Aucun fichier graphique dérivé. Les autres cadres utilisent du CSS et le journal peut grandir avec le texte.

Le catalogue des maillots et la personnalisation se superposent verticalement jusqu’à 760 px. La création conserve le choix des blasons et les restrictions de palette des anciens modèles. Les deux boutiques existantes restent celles des maillots et des stades.

Pour la recette, utiliser une carrière de test, vérifier à 320 px les compteurs élevés et le palmarès vide, puis ouvrir et fermer les historiques et les archives au clavier. Vérifier les confirmations et annulations au-dessus de la barre basse. Tester aussi la rotation, les champs en bas du formulaire et les sélecteurs de couleurs avec le clavier natif sur iOS et Android. Les simulations Edge avec API fictive ne valident ni la persistance ni les comportements natifs.

## Suivi RESP-05 · Calendrier et compétitions

Le périmètre actuel de RESP-05 couvre le calendrier, les détails des compétitions, les fenêtres d’historique des titres et buteurs, le bilan et la cérémonie. Le découpage initial en fin de document est historique.

- **Mois et ticket.** Sous 960 px, la grille mensuelle occupe toute la largeur. Le même modèle Angular place le ticket juste après la légende dans le document et dans l’ordre de tabulation. À partir de 960 px, le ticket termine la colonne des compétitions. Chaque rencontre reste un bouton distinct avec date, compétition, adversaire et score ou état. Jusqu’à 640 px, le blason et le score sont superposés verticalement. Le détail du match restitue les noms complets.
- **Compétitions.** La compétition du prochain match détermine toujours le panneau principal. De 641 à 959 px, les deux panneaux secondaires partagent une ligne. De 960 à 1199 px, ils se suivent dans la colonne latérale. Sous 1200 px, le classement européen centre son défilement sur le club à l’ouverture de l’aperçu. Les tableaux larges défilent localement et les noms des équipes peuvent occuper plusieurs lignes.
- **Fenêtres.** Les marges de sécurité et la hauteur de la barre RESP-02 limitent l’espace disponible. Le bouton de fermeture reste hors de la zone de défilement. Les modifications de Vie du club concernent uniquement les fenêtres des titres par saison et des buteurs historiques. Les archives du journal et la page elle-même sont hors périmètre.
- **Recette.** Tester deux rencontres le même jour, les changements de mois, la rotation et les quatre compétitions. Parcourir les tableaux au clavier et au toucher, vérifier les cumuls et tirs au but, les buteurs et la restitution du focus. À la clôture, consulter le bilan, le podium avec mouvement réduit et le cas sans récompense. Comparer les références desktop avec les mêmes données et polices. Compléter sur Safari iOS et appareils physiques.

## Suivi RESP-04 · Effectif, formation, tactiques et packs

- **Effectif.** Jusqu’à 760 px, les onglets précèdent le terrain, les actions puis la liste. Angular place le même modèle de liste après le terrain pour conserver cet ordre au clavier. Trois colonnes à partir de 370 px laissent environ 100 px par carte, deux en dessous. Les cartes peuvent grandir avec le nom. Le terrain abrège les noms longs et le panneau de sélection les affiche en entier. De 761 à 1199 px, deux colonnes maintiennent au moins 340 px pour le terrain.
- **Composition.** Toucher une carte ou l’activer sur petit écran place le focus sur le terrain. Choisir un poste compatible échange les titulaires ou renvoie le titulaire remplacé sur le banc. Depuis le terrain, sélectionner le joueur puis utiliser « Changer de poste ». Échap, « Annuler » ou un nouvel appui sur le titulaire source annulent le déplacement. Le glisser-déposer conserve la même validation et la même sauvegarde. Le serveur reçoit les onze couples de poste et joueur et conserve le calcul des malus.
- **Poste vacant.** Le serveur initialise ou restaure normalement un onze complet. Le test d’un poste manquant injecte dix titulaires côté composant. Seul un remplaçant compatible peut alors compléter les onze postes. « Retirer le joueur » reste une sortie définitive de l’effectif avec confirmation.
- **Packs.** Sous 1200 px, la réserve et la révélation utilisent le stade existant `background-match.png`. La hauteur disponible limite la taille du sachet. Jusqu’à 760 px, le bilan utilise deux colonnes et les groupes de départs se suivent verticalement. Le focus rejoint le titre aux changements d’étape et le compteur quand une animation verrouille le bouton suivant.

**Recette.** Comparer les cinq vues à 1366 × 768 et 1920 × 1080 à focus égal. Tester à partir de 320 px un nom long, les lignes de cinq joueurs, un échange, un remplacement, l’annulation du retrait et la restauration après rechargement. Vérifier les stocks vide et plein, les révélations STAR et GOAT avec et sans réduction des animations, la relecture et les départs à 30 joueurs. Sur appareil, contrôler les gestes natifs, les zones sûres et la rotation pendant une sélection.

## Suivi RESP-03 · Accueil, authentification et dashboard

Le périmètre validé pour RESP-03 inclut le dashboard. La création du club et la page privée Packs restent hors de ce ticket. Le découpage initial en fin de document est historique.

- **Accueil.** Jusqu’à 900 px, un bouton déplie les liens publics et les deux actions de compte. Échap ferme le menu et replace le focus sur le bouton. Jusqu’à 760 px, le texte précède le pack et les cinq cartes passent sur plusieurs rangées. Entre 761 et 1199 px, le texte et le pack sont côte à côte. Le sachet est centré à 75 % de la largeur des images originales. Le déplacement de la scène entière conserve le même repère pour les cinq images, la flèche et le lien.
- **Dashboard.** Sous 1200 px, les panneaux quittent les positions du décor et grandissent avec le contenu. Deux colonnes au-dessus de 750 px laissent environ 350 px par panneau au minimum. En dessous, les cinq panneaux se suivent dans l’ordre du document. Le stade utilise `background-match.png`, la réserve utilise `pack-coach.png` et les données restent celles du composant. La navigation de RESP-02 est inchangée.
- **Authentification.** Les deux composants chargent `pages/auth-responsive.css` après leurs styles respectifs. Jusqu’à 760 px de large ou 600 px de haut, les marges intérieures et les bordures entrent dans la largeur des cartes. Les champs gardent une taille de texte de 16 px et les messages longs peuvent revenir à la ligne.

**Recette.** Comparer les quatre pages à 1366 × 768 et 1920 × 1080 avec les mêmes polices et données. Sur téléphone, tester le menu, le lien du pack au toucher et avec Entrée, le changement de maillot, les erreurs des formulaires et le dernier lien du dashboard. Vérifier les stocks de zéro, un et trois packs, le rappel activé et les noms longs. Edge avec API simulées et polices de repli ne couvre pas le clavier logiciel, le rendu des polices distantes ni les interactions Safari sur appareil.

## Suivi RESP-02 · Navigation privée

Les mesures et priorités de RESP-01 ci-dessous décrivent l’état initial. RESP-02 conserve les cinq liens de `PrivateNavbar` dans une seule balise `nav`. Les couleurs, routes et icônes restent communes. Les seuils correspondent à la place disponible pour les libellés, le logo et les actions, solde long compris.

| Largeur CSS | Disposition retenue |
|---|---|
| Au-delà de 1250 px | Présentation desktop d’origine. |
| De 1100 à 1250 px inclus | Réduction des marges et de la place du logo. Le menu reste sur une ligne, y compris à 1180 px. |
| De 761 à 1099 px | Icônes au-dessus des libellés sur la même rangée que les actions. À 761 px, il reste environ 418 px pour les cinq liens avec un solde à 13 chiffres sous Edge. |
| Jusqu’à 760 px | En-tête en flux et menu fixe en bas. Les liens se partagent la largeur selon leur libellé, avec au moins 44 px par cible. À 320 px la plus petite largeur mesurée est de 51 px. |

`styles.css` réserve l’espace de la barre fixe avec `--coach-nav-bottom`, partagé entre le menu, le padding du document et le scroll-padding. Les quatre marges de sécurité sont prises en compte sur les pages privées. Les scènes à en-tête absolu ont une hauteur minimale en mode large. Le menu du calendrier peut désormais avoir un fond opaque. Le message de stade indisponible ne doit plus élargir la fenêtre mobile. Sur une hauteur de 480 px ou moins, le profil défile en entier.

**Recette Edge 159.** Comparaison de captures avant/après sur les huit routes privées à 1366 × 768 et 1920 × 1080, sans différence dans les 16 paires. Contrôle du menu à 320 × 568, 390 × 844, 412 × 915, 820 × 1180, 1024 × 768, 1180 × 820 et en rotation. À 1180 px, la barre finit à 65 px et le premier panneau du dashboard commence à 87 px. API simulées, polices de repli, match en pause, boutique et bilan en erreur, stade indisponible. Les contenus internes restent à traiter dans les tickets suivants.

**À rejouer sur appareil.** Avec une carrière de test, parcourir les cinq destinations, vérifier l’indicateur actif, atteindre la dernière action de chaque page, tourner l’écran avec le profil ouvert puis fermer avec Échap. Vérifier le retour du focus, le clavier virtuel, le zoom et les encoches sur Safari iOS. Contrôler aussi les pages publiques avec le nouveau `viewport-fit=cover`.

## Diagnostic initial RESP-01

**Priorité à la navigation privée.** Le menu passe sur une deuxième ligne sans que l’en-tête réserve sa hauteur. Corriger chaque page par une marge différente laisserait le problème dépendre du solde, de la police et de l’orientation. Le deuxième obstacle est la lisibilité de Vie du club.

## Recette initiale du 13 décembre 2026

Edge 159 sans interface, Angular local sans proxy, profil vierge, mesures DOM en pixels CSS après redimensionnement. HTTPS bloqué, donc polices de repli. API bloquée ou interceptée avec utilisateur et club fictifs (« FC Test », 12 345 Moskitos), autres réponses privées en erreur 404. Aucun compte réel, aucune écriture métier. Les mesures privées portent sur la navigation et les états partiellement chargés. Elles ne valident ni une carrière complète ni Safari ou le toucher réel.

| Fenêtre | Observations reproduites |
|---|---|
| 320 × 568 | Dashboard et Vie du club réservent 65 px. Le menu occupe les ordonnées 120–184 et demande 595 px pour 292 disponibles. Vie du club atteint 337 px de large, nom du club à 4 px. |
| 390 × 844 et 412 × 915 | Menu à 74–138, premier panneau du dashboard dès 81. Nom du club à 4,875 et 5,15 px. Largeur de la scène de 390 px avec contenu jusqu’à 393 px dans le premier cas. |
| 820 × 1180 | Le menu tient en largeur mais reste à 74–138. Le nom du club commence à 124 px, en corps 10,25 px. |
| 1180 × 820 | Le menu à 74–138 recouvre les 51 premiers pixels du panneau du dashboard et croise le nom du club à 108–138. Packs garde une ligne à 0–64. |
| 1366 × 768 et 1920 × 1080 | Menu à 0–64 sur les trois pages privées, premier panneau du dashboard à 81 et 114 respectivement. Références géométriques à compléter par des captures. |

Sur les sept formats, aucun débordement horizontal du document observé sur `/` et `/register`. À 320 px, « Le jeu » mesure 35 × 34 px et les actions de compte utilisent 11 px. Sur `/login`, largeurs de **327, 397 et 419 px** pour les trois téléphones. La carte à 100 % ajoute 2 × 26 px et deux bordures de 1 px à la largeur intérieure, avec seulement 20 px de marge de chaque côté. À 390 × 844, les deux pages d’authentification atteignent 908 px de haut (100vh + 64 px de padding).

## Diagnostic par priorité

Chemins sous `frontend/src/app`. Les fichiers de page portent le nom du dossier sous `pages/`. Hors mesures ci-dessus, les constats sont issus du code et les risques restent à reproduire.

| Priorité | Cause et fichiers | Conséquence et réponse proposée |
|---|---|---|
| P0 · accès | `shared/components/private-navbar/private-navbar.css` combine retour Flex à 1250 px, menu à 100 %, défilement horizontal à 650 px puis hauteur de 64 px. Seuls les hôtes `.locker-navbar` reviennent sur une ligne entre 961 et 1250. | Le contenu suivant commence trop tôt. Les barres absolues de `club-dashboard` et `club-life` aggravent le conflit. Traiter les huit usages, y compris les styles `::ng-deep` de `club-calendar`. |
| P0 · lecture | `club-life.css` impose 100dvh, débordement masqué et fond étiré. À 960 px et moins, la scène prend le ratio 1646/928 mais les cinq zones restent absolues. | À 390 px, tout tient dans 220 px de haut. Les unités cqw/cqh réduisent aussi les compteurs. Séparer décor et contenu avant de changer les tailles. |
| P1 · public | `home`, `login`, `register`, `club-creation`. Navigation serrée, boîtes en content-box, hauteurs 100vh. Création avec barre propre et grille repliée à 780 puis 560 px. | Corriger localement le calcul des boîtes, laisser revenir les actions à la ligne. Tester erreurs, choix du blason et maillot, clavier ouvert et dernier bouton. Le pack d’accueil accepte déjà le clic en plus du survol. |
| P1 · cartes | `club-dashboard.css` revient en grille à 1100 px puis une colonne à 750. `club-packs.css` utilise auto-fit mais verrouille plusieurs états à 100dvh dès 961 × 480. `shared/components/player-card` utilise 4/7 et cqw. | En paysage court ou au zoom, vérifier les cinq cartes, doublons, retraits et confirmation. Garantir une largeur de carte lisible et le défilement jusqu’aux actions. Conserver la fiche qui passe en colonne à 560 px. |
| P1 · composition | `club-squad.{html,ts,css}` passe en colonne à 960 px et à deux cartes à 520. Terrain de ratio 1,26 avec joueurs positionnés. Le clic permet déjà de titulariser un remplaçant. Deux titulaires compatibles peuvent être échangés par glisser-déposer. | Compléter ce dernier cas par sélection de la source puis de la cible, annulation et retour de focus, via les mêmes validations et sauvegarde. Tester les onze cibles, noms longs, formation et tactiques, déjà pilotées par boutons. |
| P1 · calendrier | `club-calendar.css` garde sept colonnes même sous 540 px. `champions-league-panel`, `competition-scorers-panel` et `shared/components/competition-bracket` présentent des données denses. Le tableau à élimination dispose déjà d’un défilement local et d’ellipses. | À 320 px, moins de 44 px par jour après marges. Prévoir détail du jour accessible au toucher et au clavier, noms complets et scores consultables. Conserver le défilement local au clavier des tableaux. |
| P1 · direct | `club-match.css` réserve déjà la hauteur réelle de la barre en direct dès 900 × 540. `match-replacements.css` combine deux listes et défilement interne. `live-shootout-scene.css` impose un ratio 2,5 et des boutons d’au moins 2,75rem. | Vérifier les listes avec peu de hauteur, la validation des changements, les cibles du but et le libellé central à 320 px. Garder les boutons natifs, chaque direction visible sans survol, le verrouillage pendant un envoi et le mode mouvement réduit. |
| P2 · densité | `club-season-report` replie les grilles à 760 px et `ballon-or-ceremony` adapte le podium à 540. `club-shop` passe de cinq à trois puis deux maillots, mais limite le débordement dès 1001 px. `stadium-shop` dimensionne du texte en cqh et vw. | Vérifier podium, statistiques, accès à la saison suivante, prix et confirmation d’achat en paysage court. Autoriser la croissance verticale avant de réduire le texte. |

## Inventaire graphique ciblé

Chemins relatifs à `frontend/public/images/`. Dimensions natives en pixels. Les groupes partagent le même diagnostic. Aucun changement de fichier requis pour RESP-02.

| Ressource | Usage et risque | Adaptation proposée |
|---|---|---|
| `club-life/background-club-life.webp` · WebP 1672 × 941 | L’image contient l’armoire, les étagères, le compartiment inférieur et trois cadres à droite. Un recadrage global supprime des zones utiles. | Conserver l’original desktop. Essayer une découpe du meuble entier, détails ci-dessous. |
| `background-dashboard-v2.png` · PNG 1910 × 884 | Les cinq zones du dashboard sont calées sur le décor étiré. Le mode cover peut décaler les étagères. | Garder la grille existante en petit format, isoler les panneaux sur fond uni ou texture prélevée si le décor parasite le texte. |
| `background-match.png` · **JPEG** 2048 × 921 malgré l’extension | Création et encart du prochain match en disposition étroite. Bords perdus en portrait. | Réutiliser en cover centré dans le panneau, vérifier le contraste. |
| `background-locker-room.png`, `background-packs.png`, `calendar-background.png` · PNG 1672 × 941 chacun | Effectif, packs et calendrier. Les pages hautes coupent les côtés du décor en cover. | Recadrer sur le haut de page et prolonger par une couleur CSS. Conserver le terrain et les actions indépendants. |
| `match-live-bg.png` · PNG 1942 × 809 et `match-replacements-bg.png` · PNG 1672 × 941 | Direct et remplacements. Forte coupe latérale en portrait. | Réutiliser comme ambiance de panneau avec voile si nécessaire. Le but et ses boutons restent en HTML/CSS. |
| `home/home-packs-bg.webp`, `home/home-squad-bg.webp`, `home/home-club-bg.webp` · WebP 1672 × 941 chacun | Sections publiques hautes, risque de perte du sujet. | Régler le point de cadrage par section. Conserver les cinq images `home/pack-animation/coach-pack-01.webp` à `05.webp` (1295 × 1214) au même ratio pour éviter les sauts. |
| `pack-coach.png` · PNG 1024 × 1536, `club-life/stadium-shop-preview.webp` et `club-life/stadiums/stadium-level-1.webp` à `5.webp` · WebP 1536 × 1024 | Pack vertical et aperçus de stade horizontaux dans des panneaux étroits. | Conserver les silhouettes entières avec contain, limiter la hauteur du visuel en paysage. Aucun nouvel export prévu. |

**Vie du club.** À l’inspection du WebP, le meuble occupe approximativement x = 30–728 et y = 102–928. Essayer d’abord cette découpe opaque d’environ 698 × 826 px, sans agrandissement. Garder les trophées existants sur les étagères et les statistiques dans le compartiment inférieur si elles restent lisibles. Sinon placer les statistiques en flux sous la vitrine. Refaire les trois filets simples en CSS, réutiliser le papier déjà dessiné par `.club-life-journal::before` et `::after`.

Si la découpe manque de netteté ou laisse un halo, demander **une armoire vide de 1200 × 1420 px** (environ 0,845:1), WebP ou PNG avec transparence extérieure, étagères conservées, sans texte ni trophées. Une texture papier opaque raccordable de 1024 × 1024 px (1:1, WebP sans alpha) reste facultative si le fond CSS est jugé insuffisant. Valider le détourage et la lisibilité sur maquette avant toute commande.

## Architecture recommandée

1. **Une navigation Angular unique.** Réutiliser `PrivateNavbar`, les liens et `ProfileMenu`. Préserver le desktop sur une ligne. En téléphone, logo, Moskitos, blason et profil en haut, puis le même `nav` fixé en bas avec Accueil, Effectif, Packs, Calendrier et Club. À 320 px, cinq pistes de 64 px avant marges. Tester « Calendrier », ajuster les pistes au texte et accepter deux lignes. Vérifier ordre de tabulation, page active et focus visible.
2. **Réserver l’espace réel.** Barre supérieure dans le flux en mode compact. Pour la barre basse, partager sa hauteur avec le padding et le scroll-padding du contenu. Dans `src/index.html`, étudier `viewport-fit=cover` conjointement avec `env(safe-area-inset-*, 0px)` sur les quatre bords, sans double compensation. Garder le zoom. Préférer min-height 100dvh avec repli 100vh, tester barres Safari dynamiques, rotation et clavier virtuel. Pour les dialogues, borner la hauteur, rendre le corps défilable et restituer le focus au déclencheur.
3. **Seuils à mesurer.** Le menu seul demande déjà 595 px sans les marges. Tester une barre basse sous environ 650 px, deux rangées en flux à 820 et une ligne compacte à 1180 si logo, solde long, profil et liens tiennent. Sinon garder deux rangées. Mesurer avec les polices réelles avant de figer ces seuils. Tester également une faible hauteur indépendamment de la largeur.
4. **Réorganiser les composants existants.** Grid avec `minmax(0, 1fr)`, Flex avec retour à la ligne, largeurs minimales fondées sur le contenu. Dans `club-life.html`, garder `trophy-cabinet`, `club-history`, `club-journal`, `stadium-card` et `shop-preview` en ordre de lecture. Une colonne puis deux quand les largeurs utiles et la gouttière tiennent. Limiter les coordonnées absolues aux scènes internes. Réserver cqw/cqh aux proportions graphiques, utiliser des bornes en rem pour le texte. Viser des cibles de 44 × 44 px, réserver le survol aux effets facultatifs.

## Validation et prochains tickets

Angular installé 21.2.25, Vitest 4.1.12 et jsdom 27.4.0 via `@angular/build:unit-test`. Conserver les tests de focus de `profile-menu.spec.ts` et `club-calendar.spec.ts`, compléter les échanges de `club-squad.spec.ts` au clavier et au toucher. jsdom ne mesure pas la mise en page. Aucun outil E2E équivalent identifié dans le frontend. Playwright serait utile pour Chromium, Firefox, WebKit, interception réseau et comparaison de captures. Installation à décider séparément.

- Avant toute retouche, capturer 1366 × 768 et 1920 × 1080 avec données fictives stables, horloge, polices chargées et animations maîtrisées. Références par moteur et environnement, revue humaine de tout écart, sans masquer les zones importantes.
- Rejouer les sept tailles, les seuils à ±1 px, le paysage court et le zoom à 200 %. Contrôler largeur du document, intersections des barres avec les actions, dernier élément atteignable, noms longs, solde élevé, chargement, erreur et absence de données. Tester Tab, Entrée, Échap, retour du focus et défilement des fenêtres.
- Simuler toutes les API avant navigation, y compris l’initialisation du calendrier. Tester recrutement, échanges, saison, achats, remplacements et tirs sans écriture réelle. Compléter WebKit sur iPhone et iPad physiques avec Safari, clavier, VoiceOver et gestes.

| Ticket | Périmètre et critère de sortie |
|---|---|
| RESP-02 | Figer les références desktop, adapter la navigation privée et les marges de sécurité. Cinq destinations accessibles sans défilement horizontal, aucun recouvrement sur les huit pages. |
| RESP-03 | Accueil, authentification, création. Aucun débordement à 320 px, formulaires utilisables clavier ouvert. |
| RESP-04 | Dashboard et packs. Panneaux réorganisés et recrutement complet accessible en portrait et paysage. |
| RESP-05 | Effectif, formation et tactiques. Toutes les permutations autorisées réalisables sans glisser. |
| RESP-06 | Calendrier, compétitions, bilan et cérémonie. Scores, tableaux et transition de saison accessibles. |
| RESP-07 | Vie du club et boutique. Valider la découpe, les cinq panneaux, archives, stades, maillots et achats. |
| RESP-08 | Direct, remplacements, tirs au but et recette transversale. Valider chaque direction, les appareils Apple réels et les comparaisons desktop. |

Décisions humaines à prendre dès RESP-02 — valider les références desktop et la variante tablette, choisir les appareils de recette et décider de l’ajout de Playwright. Avant RESP-07, valider le rendu du meuble et la position des statistiques. Les règles de `business-rules.md`, les API et les budgets Angular restent inchangés.
