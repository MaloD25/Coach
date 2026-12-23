# INT-11 — Bilan de saison et récompenses

Branche `feature/int-11-season`, base locale 8280d08 (PR commune INT-09/10 fusionnée). Validation graphique et technique en attente.

[Design system 28](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=307-4790) · [MASTER 29](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-10983) · [Guide 12](https://www.figma.com/design/kuVBBWkbi8Ptbcv2DB5DnB/Coach?node-id=309-11008). Rétrospectives 310:33451 et 310:32346, cérémonie 310:34052 et 310:33972, podium 310:83238, préparation 310:83362. Mouvements de la page source 24.

## INT-11A — Existant

La route privée `/club/season-report` utilise ClubSeasonReport, ClubApi et CareerCalendarApi. Les lectures du bilan courant, des buteurs par identifiant de saison et des compétitions européennes restent séparées. Un bilan en cours (409), une erreur de chargement, une absence de participation et un échec européen gardent leurs traitements distincts. Aucune commande économique dédiée ni confirmation modale supplémentaire dans le parcours initial. Captures avant modification sur ordinateur et téléphone.

## INT-11B — Rétrospective

Sommaire fixe du MASTER à la place de la barre privée sur cette seule route. Le blason mène à l’accueil et le calendrier reste accessible. Les accès directs des autres pages de la barre privée passent désormais par l’accueil. Les chapitres ciblent le contenu disponible et déplacent le focus. Fond et courbes de Coach, blason du club, résultats nationaux, Europa puis Champions, équipe de l’année, Ballon d’Or, palmarès et buteurs. Images du catalogue existant, texte conservé pour tout titre inconnu. Les titres proviennent du bilan, sans attribution locale. La mention des relevés incomplets est conservée.

## INT-11C — Ballon d’Or

BallonOrCeremony et ballonOrCard gardent le résultat officiel, les données historiques, les distinctions indisponibles, les parcours et les statistiques par poste. Aucune modification du calcul, de la préparation ni des seuils. Dialogue natif, Georgia, cartes PlayerCard MASTER, dévoilement aux échéances existantes de 1,7, 3,9 et 6,7 s avec fondus de 450 ms puis 700 ms pour le lauréat. Ordre 3, 2, 1 et podium 2–1–3. Passer termine immédiatement. Échap ferme et annule les délais, puis restitue le focus. Un résultat achevé se rouvre sans nouvelle préparation sur la même page.

## INT-11D — Saison suivante

L’écran de préparation affiche le blason et le statut pendant la requête. Le contenu en arrière-plan devient inerte. Le verrou existant empêche la double soumission et le chevauchement avec la préparation du Ballon d’Or. La navigation vers le calendrier suit la confirmation du serveur. Aucun rejeu automatique de la commande de saison. En cas d’échec de préparation du trophée, la relecture du bilan est conservée. Aucun changement de contrat, de persistance, de versement, de sécurité ou de dépendance.

## INT-11E — Responsive

Redimensionnement sans rechargement dans Edge sur 320×680, 390×844, 430×932, 650×880, 761×660, 768×1024, 844×390, 944×690, 1024×768, 1150×540, 1251×680, 1280×600, 1440×810 et 1920×1080. Sommaire, défilement interne de la rétrospective, liste des buteurs et cérémonie contrôlés. Aucun débordement horizontal du document, des chapitres ou du dialogue ni défilement vertical du document sur les scénarios courants. La commande finale tient dans le chapitre Palmarès aux 14 formats. Le podium passe en deux colonnes en paysage bas. Les contenus longs gardent un défilement accessible.

## INT-11F — Recette

Edge sur localhost:4200, profil temporaire, cache désactivé et interception de toutes les requêtes API avant navigation. Vérification du DOM, du sommaire non comprimé, des polices Barlow et Barlow Condensed, des images et du retour du focus. Les réponses et noms de recette sont synthétiques. Aucun accès à une carrière réelle.

- Sans titre, un titre et plusieurs titres simulés, coupe absente, C1, C3, liste vide et 26 buteurs, noms très longs. Contrôle du statut de saison en cours et de l’erreur de lecture.
- Cartes visibles successivement au nombre de 0, 1, 2 et 3. Sélection du deuxième, fermeture, reprise, rechargement et réduction système des mouvements (trois cartes immédiatement, aucune animée).
- Double clic pendant la préparation avec une seule commande. Conflit de préparation suivi d’un GET. Double clic de saison avec 409 puis nouvelle tentative explicite avec réponse retardée de 3,4 s. Un POST par tentative, maintien sur le bilan pendant l’attente puis arrivée sur la route calendrier. Les données de la nouvelle saison et les transactions serveur ne sont pas validées par cette simulation.

Avant corrections, depuis frontend, 61 tests réussis dans 5 fichiers

```powershell
npm.cmd test -- --watch=false --include="**/club-season-report/*.spec.ts" --include="**/club-journal-ballon-or.spec.ts" --include="**/player-card.spec.ts" --include="**/career-calendar-api.spec.ts"
```

Nouveaux tests sur le sommaire et la fermeture du dialogue. Le premier essai comptait un événement DOM différé après restitution du focus. Le test traite les événements immédiats avant de contrôler l’absence de temporisations. Aucun timeout modifié.

## G1 à G3 — Consultation depuis le bilan

La préparation termine le chapitre Palmarès. Les deux compétitions européennes restent visibles, chacune avec ses couleurs et son propre état. getEuropaLeague et getChampionsLeague prennent le seasonId du bilan. La finale associe le tour FINAL, les résultats et les équipes, tirs au but compris si renseignés. Les blasons utilisent les identifiants disponibles. Une compétition absente ne permet pas de déduire une non-participation.

Les fenêtres INT-08 donnent accès aux classements, tableaux et buteurs. La coupe partage la construction des tours avec le calendrier. Les buteurs sont contrôlés par saison et compétition. Classement et coupe nationale concernent uniquement la saison active. Le composant vérifie son identifiant avant et après lecture et refuse un résultat incohérent. Des archives nationales exigeraient des lectures par saison côté serveur.

## G4 — Audit et proposition à valider

Terrain noir et or avec onze emplacements en 4-3-3. Aucune sélection officielle trouvée dans les règles, services, migrations ou contrats. InternationalBallonOrRepository agrège matchs, minutes, buts, arrêts et matchs sans encaisser par joueur avec poste, y compris les ligues étrangères couvertes selon la saison. BallonOrSnapshotRepository conserve le podium dans career_player_awards. Il ne permet pas de reconstituer un onze historique.

- À la clôture, retenir les compétitions officielles de la carrière et les championnats étrangers à couverture comparable. Dédupliquer par identifiants stables de saison et de joueur. Proposer 900 minutes minimum pour limiter les petits échantillons.
- Sélectionner un gardien, deux centraux, deux latéraux, trois milieux, deux ailiers et un avant-centre. Comparer par rôle les performances par 90 minutes et la régularité. Privilégier les arrêts et matchs sans encaisser pour les gardiens, les matchs sans encaisser pour la défense et les buts pour l’attaque. Valider les indicateurs des milieux et les pondérations après examen de la couverture. Départager par minutes puis identifiant stable. Aucun remplacement par la note générale.
- Prévoir une migration PostgreSQL et un instantané immuable et versionné côté serveur, unique par carrière et saison, avec poste, identité, club, note et rareté de clôture. Un contrat de lecture alimenterait les PlayerCard MASTER et le marquage du club. Si la couverture est insuffisante, laisser la sélection indisponible. Aucun recalcul rétroactif ni changement du Ballon d’Or.

## G5 à G8 — Recette après corrections

Podium centré argent, or et bronze. Identité, quatre indicateurs puis lignes par compétition avec parcours et buts disponibles. Entrées selon le storyboard, lauréat à 6,7 s puis lumière et statistiques progressives. Aucun nouveau calcul lié aux animations.

Edge sur localhost:4200, route Angular avec API interceptées. Redimensionnement aux 14 formats ci-dessus, contrôle des chapitres, du podium, des débordements et de la commande finale. Participation C1, C3 et aucune, indisponibilité, erreur et changement de saison simulés. À 1440×810 et 390×844, contrôle des quatre compétitions et de leurs buteurs avec restitution du focus et de la position de lecture. Séquence de 0, 1, 2 puis 3 cartes, passage immédiat, mouvements réduits et Échap pendant la révélation. Galerie temporaire Coach-INT11-8280d08/Corrections.html. Les tableaux dépendent des tours renseignés dans les réponses simulées.

109 tests ciblés réussis dans 9 fichiers dont les 61 initiaux avec attentes de présentation adaptées. Aucun délai augmenté. Reprendre la commande précédente en ajoutant les trois options suivantes

    --include="**/club-calendar/*.spec.ts" --include="**/competition-bracket.spec.ts" --include="**/competition-dialog.spec.ts"

## Limites

Certaines captures Figma hors fenêtre sont tronquées. Comparaisons sur références exploitables et dispositions sources. Séquence échantillonnée, sans mesure image par image. Appareils physiques, lecteur d’écran, zoom navigateur et serveur réel non contrôlés. Suite Angular complète, build et budgets, GitHub Actions et Quality Gate à valider. Suite backend non relancée.
