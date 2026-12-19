# INT-01 — Ressources et socle graphique

Base d0efbfb sur feature/int-01-design-foundation. [Design system](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790) et [MASTER](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983). Aucune page migrée.

## Adoption

Les deux imports de frontend/src/styles.css conservent competition-themes.css. [tokens.css](../../../frontend/src/styles/coach/tokens.css) ne définit que des propriétés personnalisées sous :where([data-coach-theme="master"]). Appliquer cet attribut sur la racine d’une vue lors de sa migration. Les panneaux placés hors de cette racine devront aussi recevoir le thème.

| Préfixe après --coach- | Usage |
|---|---|
| public, game, account, journal, eleven | Papier, encre, sélection et accents propres à chaque contexte |
| league, cup, champions, europa | Équipes et scores. Utiliser champions-team-desktop sur le direct C1 bureau. score-ink et team-ink sont communs. |
| tkt, rookie, titulaire, star, goat | Fond base et texte ink des cartes, indépendants du club |
| font-body, font-display, font-journal, font-award | Corps, titres sportifs, éditorial et Ballon d’Or |
| space, touch-min, header, nav | Espacements suffixés par leur valeur, cible tactile, hauteurs et zone sûre mobile |
| pitch, pack-shadow | Contour du terrain et double ombre du sachet relevés à 390 px |
| ease-out, nav-duration, panel, card, trophy | Décélération, navigation, volets, révélation et titre. Conserver un chemin sans animation. |

Les propriétés personnalisées CSS ne peuvent pas servir de conditions de media queries. Conserver les seuils en pixels dans les composants. Navigation basse jusqu’à 760 inclus, haute dès 761, palier compact 1100–1250 et bureau au-delà. Direct en flux sous 1200, priorité aux commandes jusqu’à 860 et banc empilé sous 521.

## Polices locales

[fonts.css](../../../frontend/src/styles/coach/fonts.css) déclare les WOFF2 latins à la demande avec font-display swap, sans préchargement. Fontsource 5.3.1 sauf Inter 5.3.2, archives comparées aux empreintes SHA-512 du registre npm. Licences OFL-1.1 dans chaque dossier de frontend/public/fonts.

- Barlow 400, 500, 600, 700 et 800 italique. Barlow Condensed 600 à 900 et 700 à 900 italiques, dont les titres Black Italic.
- Libre Baskerville 700 réservée au futur Journal. Georgia Bold reste une fonte système pour le Ballon d’Or avec repli serif. Ne pas redistribuer le tracé du titre sans confirmation.
- Inter 400 à 900 et Caveat 400 à 700 conservent les usages antérieurs. Appels Google Fonts retirés de index.html et home.css. Vérifier les noms internationaux hors sous-ensemble latin sur les appareils cibles.

## Inventaire et arbitrages

Le [manifeste](INT-01-manifest.csv) donne chemins, tailles, SHA-256 et références des 159 fichiers publics. Les URL Figma indiquent un usage de comparaison et ne prouvent ni origine ni droits. Voir [ressources.csv](ressources.csv) pour les anciennes extensions et les 14 familles. Keep conserve les octets, Renamed corrige le nom, Recompressed conserve le contenu PNG décompressé et les blocs annexes.

| Dossier public | Octets |
|---|---:|
| Avant | 41 797 781 |
| Images et favicon après | 39 424 109 |
| 23 polices | 641 460 |
| 5 licences | 25 583 |
| Total après | 40 091 152 |
| Gain net sur disque | 1 706 629 |

Ces tailles ne mesurent pas le transfert initial. Les 28 PNG recompressés incluent décors, sachet, logo, masques et ombrages. Les cinq images coach-pack-01 à 05 passent de .webp à .png et background-match de .png à .jpg. Déployer ensemble les nouveaux fichiers et leurs consommateurs. Maintenir les anciennes URL côté hébergement jusqu’à expiration des clients en cache si nécessaire.

Conserver les blasons, maillots, illustrations et trophées locaux. Aucun export Figma inclus. Vérifier l’équivalence du logo avec 46:2, du sachet avec 61:1037 et des fonds avec 110:19645. Confirmer les droits des écussons, des illustrations et la miniature municipale. Si les fichiers locaux ne conviennent pas, isoler les tracés du symbole, des motifs de cartes 39:44, des icônes 112:23408, des décors et du trophée C1 200:5720. Contrôler licence, viewBox, alpha, absence de scripts et références externes avant ajout.

## Recette

Le responsable a validé les résultats d’INT-01. Les sorties de la suite Angular complète et du build manuel n’ont pas été communiquées. Leurs totaux, poids et avertissements restent donc non documentés. Les contrôles distants de la PR restent à vérifier.

47 tests ciblés réussis (Home, PlayerCard, KitPreview et ClubLogoRenderer). Edge sans interface sur serveur Angular local a décodé les 130 images, chargé explicitement les 23 faces pour le contrôle et affiché l’accueil aux six formats de référence sans débordement horizontal constaté. Relecture des captures du premier écran uniquement. Pas de comparaison automatisée avant/après ni de validation des vues privées ou des appareils physiques.

Depuis frontend avec Node 24 et dépendances présentes, exécuter npm.cmd test -- --watch=false puis npm.cmd run build. Transmettre totaux, erreurs, tailles et avertissements. Vérifier le Journal actuel, les noms longs, le sachet animé et les quatre vues utilisant le fond de match. Aucun changement de budget, contrat HTTP, backend ou migration. Contrôles CI et SonarQube à maintenir.
