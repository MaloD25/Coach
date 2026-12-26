# QUAL-01 — Audit de Coach et plan de correction

26 décembre 2026 · Branche `feature/qual-01-quality-audit` · [Référence initiale f22694c](https://github.com/MaloD25/Coach/commit/f22694c0f844ac9219794ae85e6ab8ea88d90392).

## Suivi des corrections

Les sections A et suivantes conservent les observations et numéros de ligne initiaux. Le [journal des corrections](QUAL-01-CORRECTIONS.md) détaille les preuves, les dépendances et les limites.

| Lot | État actuel |
|---|---|
| 1A et 1B | Q01 et Q02 traités dans `11b6ff6`, suites et build validés par le responsable. Onze signalements npm de développement restent ouverts. |
| 2 | Q03 et Q04 reproduits et corrigés localement. Les options inconnues bloquent la poursuite et les abonnements sont liés à la page. |
| 3 | Q05, Q06 et Q18 reproduits et corrigés localement. Relecture après réponse incertaine, navigation indépendante du POST et aucun rejeu automatique. |
| 4 | Q07 et Q17 confirmés dans Edge puis corrigés localement. Session par identifiant et pause à l’ouverture du profil, reprise manuelle validée comme règle par le responsable. |

Les lots 2 à 4 sont conservés dans `fd375cf`, `6c4b471`, `2a9e602` et `96048b6`. Le [complément SonarCloud](QUAL-01-SONARCLOUD.md) couvre les alertes communiquées et la préparation de Q09. La bascule distante reste à effectuer. Le lot 6 reste hors périmètre.

## A. État général

**Décision proposée** — vérifier d’abord les dépendances serveur et l’outillage de développement, puis traiter les états ambigus après erreur réseau. Conserver les protections transactionnelles, le MASTER, les animations et les budgets. Aucun incident de données ou accès non autorisé démontré. L’audit statique ne certifie pas l’absence de défauts.

Périmètre lu — AGENTS.md, [plan](01-plan.md), [fonctionnel](02-fonctionnel.md), [missions](03-missions.md), [validation](04-validation.md), inventaire documentaire des lots INT-01 à INT-12, [profil](../../profile-api.md), sources, tests, CI et artefacts existants. Inventaire automatisé puis revue manuelle ciblée des parcours sensibles. Aucun appel aux API de jeu, aucune connexion à PostgreSQL, aucune migration, simulation réelle, suite complète ou compilation. Les rapports locaux ne sont pas signés par le SHA audité.

### A1. SonarCloud et antériorité

Les deux avertissements identifiés depuis le relevé initial portent sur `sonar.python.version` et `sonar.tests`. La [configuration et les contrôles de périmètre](QUAL-01-SONARCLOUD.md#versions-python-et-périmètre-du-scanner) sont prêts pour la CI. La disparition des avertissements reste à vérifier sur SonarCloud.

**Complément du responsable sur main, f22694c0.** Security A (0), Reliability E (23), Maintainability A (21), duplication 0,2 %, 24 nouveaux problèmes, deux avertissements d’analyse et Quality Gate Sonar way réussi. Analyse automatique active, couverture indisponible. Ces chiffres complètent les limites de lecture de l’audit initial ci-dessous. Ils ne constituent ni un inventaire exhaustif des règles ni une mesure de la branche corrigée.

Les deux contrôles GitHub ci-dessous sont les sorties publiées par SonarCloud sur des commits de main. Ce ne sont pas les seuls contrôles des PR.

| Indicateur publié | [Avant INT-01, d0efbfb](https://api.github.com/repos/MaloD25/Coach/commits/d0efbfb/check-runs) | [Après INT-12, f22694c](https://api.github.com/repos/MaloD25/Coach/check-runs/160586562008) |
|---|---:|---:|
| Quality Gate de l’analyse | Réussi | Réussi |
| Nouveaux problèmes | 21 | 25 |
| Acceptés indiqués | 0 | 0 |
| Hotspots sur le nouveau code | 0 | 0 |
| Couverture du nouveau code affichée | 0,0 % | 0,0 % |
| Duplication sur le nouveau code | 0,1 % | 0,2 % |

[Tableau SonarCloud](https://sonarcloud.io/dashboard?id=MaloD25_Coach&branch=main). Les endpoints publics components/show, measures/component et qualitygates/project_status ont renvoyé 404. Le contrôle GitHub ne livre aucune annotation détaillée. Le verdict agrégé est connu, les conditions individuelles du gate sur l’ensemble et le nouveau code ne le sont pas. **Non vérifiables** — notes Reliability, Security et Maintainability, volumes globaux, hotspots examinés, couverture et duplication globales, seuils et exclusions. Le E historique, les 20 problèmes, le blocker et les 19 medium ne sont donc pas reconduits comme résultats actuels. Aucune règle Sonar attribuée par supposition.

Pour terminer cette partie, joindre les vues Overall Code, New Code, Quality Gate et Hotspots ainsi que l’export Issues de main avec SHA, période, identifiant stable, règle, impact, gravité, statut, date, fichier et ligne. Comparer les clés sur une période identique avant d’attribuer des introductions. Les 25 problèmes ne signifient ni 25 régressions INT, ni un solde certain de quatre. Le gate vert ne prouve pas une couverture suffisante.

**Attribution Git** — entre d0efbfb et f22694c, 214 fichiers frontend changés, aucun diff dans backend, .github ou frontend/package-lock.json. Les versions concernées préexistent à la refonte, les avis peuvent être plus récents. Les lignes clés de création, match, effectif, transition de saison, connexion et inscription sont antérieures selon git blame et contrôle d’ascendance. Les nouveaux fonds partagés, le dialogue de consultation du bilan et les cas de test associés relèvent des lots graphiques. Cette classification locale est indépendante de Sonar.

### A2. Défenses et règles à préserver

Chemins abrégés dans tout le rapport — **F** = frontend/src/app, **J** = backend/src/main/java/com/malo/coach, **M** = backend/src/main/resources/db/migration. Les noms de page Angular désignent F/pages/nom/nom.ts sauf indication contraire. Les références de ligne concernent la révision auditée.

- **Session** — J/auth/SecurityConfig.java:31–55 impose l’authentification hors routes publiques explicites, le CSRF et la destruction de session à la déconnexion. J/auth/AuthController.java:54–68 renouvelle la protection CSRF. SessionVersionFilter.java:34–37 vérifie la version. Le cookie CSRF lisible par Angular est distinct du cookie de session. ProfileService.java:16,32–46,57–73,93–109 utilise l’identité et la version de session, paramètres liés, validation du pseudo et du mot de passe, verrou et transaction de suppression. Contrôler en environnement de recette les attributs effectifs Secure, HttpOnly de session, SameSite, expiration, TLS et politique CORS du proxy. Aucun réglage CORS permissif explicite trouvé dans les sources serveur examinées. Pas d’attestation sur le déploiement.
- **Entrées et confidentialité** — pas d’usage trouvé de innerHTML ou bypassSecurity dans F hors tests. Contrôle local des champs, contraintes serveur et requêtes paramétrées dans les flux examinés. L’adresse de session est prévue au contrat. Ne jamais collecter corps de requêtes sensibles, cookies ou identifiants dans les mesures. Inventaire des noms suivis sensibles usuels limité à .env.example sur le filtre appliqué. Ni historique exhaustif des secrets ni environnement de production examinés.
- **Packs** — J/pack/PackOpeningService.java:35–67 verrouille le club propriétaire, reconnaît un numéro rejoué, vérifie numéro et stock. M/V13:18 garantit l’unicité club/numéro. PackConfirmationService.java:44–109 compare les choix rejoués, contrôle les cartes et l’effectif et répare le onze. Préserver la distinction entre rejeu identique et conflit.
- **Direct** — J/calendar/LiveMatchSessionService.java:152–210,252–275 lie le match au club verrouillé, gère les tirs, détecte un changement déjà appliqué et vérifie la minute. F/club-match:738–769,803–849 relit après certains échecs et nettoie l’animation. La finalisation et les récompenses ne doivent jamais dépendre de l’animation.
- **Économie** — J/club/ClubRepository.java:27–29, ClubKitService.java:30–47, ClubStadiumService.java:25–47, ClubEconomyService.java:9,25–53 et M/V28:1–7. Verrou du propriétaire, niveau suivant, fonds disponibles, transaction obligatoire et unicité club/source/identifiant avec traitement du conflit. CareerEconomyService.java:21–24 utilise les identifiants de rencontre et de compétition. Pas de preuve d’un double débit sur les chemins lus.
- **Saison** — J/calendar/CareerSeasonService.java:110–137 verrouille le club et exige une saison terminée. CareerSeasonReportService.java:47–65 borne la lecture au club. BallonOrSnapshotRepository.java:110–141 consulte les distinctions et l’indisponibilité enregistrées. Conserver les instantanés, les pondérations et les absences de données. Le onze officiel et les archives restent hors périmètre.
- **Cycle de vie** — nettoyage explicite des intervalles dans club-dashboard:188–190, club-packs:175–177 et club-match:921–925, des écouteurs dans club-squad:154–155, club-calendar:424–425 et F/core/profile/profile-settings.ts:29–41. Les délais de ballon-or-ceremony.ts:42,67,185–201 sont annulés. Pas de fuite durable démontrée. Un abonnement HTTP fini peut néanmoins produire une navigation tardive.

## B. Registre priorisé

C = fait confirmé dans les sources, artefacts ou sorties d’outils. R = scénario à reproduire, sans incident déclaré. M = mesure nécessaire. Les priorités portent sur Coach, les gravités des avis sont celles des éditeurs. Effort indicatif hors validation externe, S jusqu’à un jour, M deux à trois jours, L à chiffrer après diagnostic. Le risque indiqué est celui du changement proposé. Les règles ci-dessous sont des invariants locaux ou des avis publics, pas des tickets Sonar inventés.

### P0 — Sécurité, qualification immédiate avant diffusion

**Q01 · Serveur · C versions, R exposition · M · risque élevé.** backend/pom.xml:7–8,35–43,84, J/auth/SecurityConfig.java:31–46. OSV Scanner 2.7.1 a filtré les 14 entrées du POM, son code de sortie zéro ne vaut pas validation. Le JAR Spring Boot déjà présent contient 79 bibliothèques. Rapprochement par nom et version avec le cache Maven local, 78 coordonnées publiques interrogées via OSV querybatch, trois avis. Cette méthode ne garantit pas la provenance du JAR, la couverture de la dernière bibliothèque ou celle des plugins de build.

| ID | Bibliothèque observée | Gravité et condition à examiner | Première version corrigée de la série |
|---|---|---|---|
| Q01a | spring-boot-security 4.1.2 | [Critique, GHSA-qrf8-rpgm-gx6r](https://github.com/advisories/GHSA-qrf8-rpgm-gx6r), cohérence des règles d’autorisation selon la normalisation des chemins | 4.1.3 |
| Q01b | tomcat-embed-core 11.0.27 | [Critique, GHSA-hjgg-fgrg-v37h](https://github.com/advisories/GHSA-hjgg-fgrg-v37h), règles RewriteValve | 11.0.29 |
| Q01c | spring-security-web 7.1.2 | [Modérée, GHSA-jvvm-h938-83p5](https://github.com/advisories/GHSA-jvvm-h938-83p5), utilisation de ELRequestMatcher | 7.1.3 |

Aucun usage explicite trouvé de RewriteValve, ELRequestMatcher, EndpointRequest ou PathRequest dans backend/src/main. Vérifier également l’environnement d’exécution. Conséquence possible selon configuration, décision d’accès incorrecte ou évaluation non prévue. **Pas de faille exploitable établie dans Coach.** Après accord, privilégier un parent Spring Boot compatible qui résout ensemble les trois avis. Vérifier chaque version effective, sans forcer une dépendance isolée par défaut. Recette avec résolution Maven propre, contrôle du JAR final, tests de routes protégées, CSRF, révocation, isolation de deux comptes, transactions et nouvelle analyse. Pas de changement SQL prévu.

**Q02 · Outillage · C avis critique, R exposition · M · risque moyen.** frontend/package-lock.json:326,473,8190, frontend/package.json script start. Vite 7.3.7 figure dans la plage de [GHSA-p4f5-76q4-ffq7](https://github.com/advisories/GHSA-p4f5-76q4-ffq7). Risque sur serveur de développement exposé au réseau. Port 4200 observé uniquement sur la boucle locale IPv6 ::1. Maintenir cette restriction, ne pas publier le serveur de développement. Après accord, résoudre au minimum Vite 7.3.8 dans une combinaison Angular compatible, vérifier toutes les occurrences du verrou, le proxy local, HMR, les tests et les bundles. Les deux entrées critiques npm incluent @angular/build par propagation. Aucune conclusion de compromission du site de production.

### P1 — Fiabilité et maîtrise du risque

| ID, domaine, preuve | Cause et conséquence | Intervention proposée | Effort, risque et test discriminant |
|---|---|---|---|
| Q03 · Création · C · club-creation:74–95,189–211,239–249 et HTML:52–59, J/club/ClubService.java:79 | Les indicateurs commencent à faux et reviennent à faux en erreur. Une réponse lente ou absente est confondue avec des compétitions désactivées. Le champ disparaît et la commande peut omettre le choix européen. | Distinguer attente, indisponibilité et désactivation, permettre la reprise et ne pas valider silencieusement le choix en état inconnu. Valider le comportement de poursuite avec le responsable. | M, moyen. GET retardé, erreur puis reprise, deux options désactivées, C1 seule, C3 seule, contrôle du POST unique. |
| Q04 · Compte · R · login:66–115, register:96–132, club-creation:247–258, login.html:59 et register.html:107 | Les abonnements de commande peuvent survivre à la page. Une réussite tardive peut rediriger depuis un autre écran, notamment après la création du compte suivie de la connexion automatique. | Séparer la fin de session légitime des effets d’interface, lier les effets au cycle de vie. Ne pas interpréter une annulation HTTP comme un rollback. | M, élevé. Démarrer, quitter avant réponse, vérifier navigation, session et absence de seconde création. |
| Q05 · Effectif · R · club-squad:232–247,269–282,340–386,605–633 | Un échec de transport après validation d’un PUT laisse la représentation locale précédente. Après DELETE sans réponse, le message suggère uniquement une contrainte d’effectif. Une commande suivante peut repartir d’un état périmé. | En cas de réponse ambiguë, relire la configuration ou le couple effectif/onze avant nouvelle écriture. Distinguer refus métier, déconnexion et résultat inconnu. | M, moyen. Simuler réponse perdue après réussite, refus 409 et échec du GET de reprise. Aucune réécriture automatique. |
| Q06 · Saison · C rendu, R transport · club-season-report:412–460, HTML:253–270, F/core/calendar/career-calendar-api.ts:363–372 | Après POST réussi et navigation refusée, le message dit « créée » alors que le bouton reste « Préparation… ». Après rupture réseau la commande est reproposée sans vérifier la saison active. Le verrou serveur protège déjà la transition. | Séparer attente, création confirmée et état inconnu. En réussite sans navigation, proposer le calendrier et garder le POST interdit. Relire l’identifiant en cas d’ambiguïté. | M, moyen. Navigation false et rejetée, 409, perte de réponse, double clic. Une seule nouvelle saison et historique inchangé. |
| Q07 · Direct · R · club-match:649–654,689–705,921–934 et F/app.routes.ts:68–70 | L’identifiant n’est lu qu’à l’initialisation. Si le routeur réutilise la même instance entre deux identifiants, horloge et commandes peuvent viser l’ancien match. Pas de lien direct A → B observé dans ce gabarit. | Reproduire d’abord par navigation Angular et historique. Seulement si confirmé, réinitialiser l’état et arrêter le flux précédent à chaque changement d’identifiant. | M, élevé. Deux identifiants successifs, réponse tardive de A, une horloge pour B, aucune commande résiduelle. |
| Q08 · Dépendances de build · C · frontend/package-lock.json:4259,4758,4942,5594,6953,7924 | Six paquets de gravité élevée selon npm, dont des effets transitifs. Risque sur les chaînes de traitement d’archives et HTML. | Avec Q02, préférer les mises à jour des dépendances parentes, comparer les graphes et le HTML livré. Aucun audit fix forcé. | M, moyen. Installation propre en CI, audit complet et production, styles critiques et build. |

**Détail Q02/Q08.** Deux lectures npm audit --package-lock-only --ignore-scripts sur le registre npm public. Avec --omit=dev, zéro paquet signalé. Avec --include=dev, 21 paquets, dont 2 critiques, 6 élevés, 12 modérés et 1 faible. Les paquets ne sont pas des vulnérabilités indépendantes. Les avis évoluent. Niveaux et identifiants directs renvoyés le jour de la lecture, les lignes sans avis direct correspondent aux remontées transitives.

<details><summary>Inventaire npm</summary>

| Paquet | Gravité npm | Références |
|---|---|---|
| @angular/build | critical | Transitif |
| @angular/cli | moderate | Transitif |
| @sigstore/tuf | moderate | Transitif |
| @tufjs/models | moderate | Transitif |
| beasties | high | Transitif |
| css-select | high | Transitif |
| css-what | moderate | GHSA-4x64-245j-54h4, GHSA-2xp8-p559-r942, GHSA-9j36-46c5-8qff |
| domutils | high | GHSA-42h4-gpjh-8xhf, GHSA-qx47-vpjg-465w, GHSA-f3vc-4w2g-4762, GHSA-5pwf-qwq7-cwxj, GHSA-pvqx-4ghw-x6gp, GHSA-67qx-9g9r-35qr |
| glob | moderate | GHSA-qxr8-q827-836c |
| hono | low | GHSA-fchq-xxfc-3c5m |
| htmlparser2 | high | Transitif |
| ignore-walk | moderate | Transitif |
| minimatch | moderate | GHSA-g3hv-75wg-m249, GHSA-c859-jr93-m5j4 |
| npm-packlist | moderate | Transitif |
| pacote | moderate | Transitif |
| parse5 | high | GHSA-wp8c-jm64-5g84 |
| semver | moderate | GHSA-rfgr-cjwv-66j6, GHSA-rfgr-cjwv-66j6 |
| sigstore | moderate | Transitif |
| tar | high | GHSA-25mm-r35j-6hgm, GHSA-mhqm-9wj8-w7r4, GHSA-jmj2-9c5q-vw73, GHSA-hqgx-p3r3-2cfg, GHSA-gvrf-jx37-rjv5, GHSA-6wwr-g865-f46r, GHSA-4pf9-5fpx-xmr6, GHSA-3wwj-8j6r-q339, GHSA-98v3-7xjr-fg83, GHSA-wpwg-r92p-fjjh, GHSA-rgjp-p5j7-w36x, GHSA-qv2w-fc3h-pm27, GHSA-p96f-8xj2-g85p, GHSA-mpg7-vg3p-wc3m, GHSA-ffhw-4r4q-5cwv, GHSA-7c32-79xj-j3jp, GHSA-72fp-85cc-g945, GHSA-xm6h-2993-3ch9, GHSA-9hmx-4f52-v64x, GHSA-5qxq-cgm8-6j7r, GHSA-343g-5v7x-x325, GHSA-9239-v992-p74f |
| tuf-js | moderate | Transitif |
| vite | critical | GHSA-p4f5-76q4-ffq7 |

</details>

### P2 — Mesures et maintenance à bénéfice identifiable

| ID, localisation et statut | Preuve et impact | Proposition, effort, risque et validation |
|---|---|---|
| Q09 · Observabilité qualité · C · .github/workflows/ci.yml:34–40,83–86, frontend/angular.json, backend/pom.xml | Tests et builds prévus, mais pas de génération et transmission explicites LCOV/JaCoCo repérées dans ces entrées. Sonar affiche zéro sur le nouveau code. La cause exacte peut aussi relever du mode d’analyse distant. | M, moyen. Vérifier mode automatique, rapports et chemins avant toute évolution CI. Éviter la double analyse. Tester sur une PR témoin, vérifier lignes couvertes, SHA et conditions du gate, sans exclusion opportuniste. |
| Q10 · Chargement initial · C volume, M gain · F/app.routes.ts:27–89, frontend/angular.json:41–48 | 13 composants de route directs, confidentialité seule en loadComponent. L’index du dist existant référence 981 364 octets de JS et CSS initiaux, proche du seuil d’avertissement. Ce volume ne mesure pas le transfert réel. | M, moyen. Mesurer puis essayer un seul découpage, p. ex. direct, en conservant guards et singleton de session. Comparer démarrage froid, navigation différée, retour, erreurs de chunk et budgets sans les relever. |
| Q11 · CSS historique · C candidats · F/app.html:1, app.ts:9, app.css:5–61,92–231 | Le shell ne rend qu’un router-outlet, mais porte 13 592 octets de CSS source incluant masthead, navigation et boutons anciens. Les styles encapsulés ne traversent normalement pas les vues routées. Les règles hôte et universelles demandent un examen distinct. | S, moyen. Couverture CSS par route, dialogue, état et format. Ne retirer que les sélecteurs sans effet démontré. Comparer les captures et la taille compilée. |
| Q12 · Assets · C poids, M utilisation · frontend/angular.json:21–29, F/app.css:61 et frontend/public/images | Six PNG sans nom littéral retrouvé dans les sources applicatives pèsent environ 13,5 Mo. Coût potentiel de copie et de livraison de l’artefact, pas une preuve de téléchargement par page. | M, moyen. Croiser inventaire, modèles dynamiques, manifestes, usages externes et traces réseau. Tester les variantes et la casse Linux. Aucun fichier proposé à la suppression sur simple absence de texte. |
| Q13 · SQL / packs · C appel, M coût · J/pack/PackOpeningService.java:35–67 et J/catalog/player/PlayerRepository.java:13–14 | Sous verrou du club, chargement de la division 1 et des identifiants de l’effectif avant tirage. EntityGraph sur realClub, pas de N+1 démontré. La taille du catalogue peut accroître le temps de verrou. | M diagnostic, élevé si changement. Mesurer SQL, lignes, allocations et attente du verrou sur base jetable. N’envisager une projection que si nécessaire. Vérifier stock, distribution, exclusions, rejeu et concurrence. |
| Q14 · Simulation et saison · C boucles, M coût · J/calendar/CareerMatchSimulationService.java:243–300, CareerSeasonService.java:110–137,214, LiveMatchSessionService.java:129 | Plusieurs rencontres traitées par journée, itération par division et simulation minute par minute. Le traitement groupé recordQuickRound existe. Aucun budget de latence mesuré. | M diagnostic, élevé si modification. Compter requêtes et durées par journée, prolongation et passage de saison. N’optimiser que les allers-retours prouvés, vérifier les résultats déterministes et l’atomicité. |
| Q15 · Agrégations · M · J/calendar/InternationalBallonOrRepository.java:27–57, M/V16:60–61 et V25:7–20 | Jointures multiples pour les compétitions et les performances d’une saison. Index existants sur saison/date, fixture/équipe/joueur et équipe/joueur/fixture. Ni scan excessif ni index manquant établis. | M diagnostic, élevé si SQL. Comparer les plans sur petits et grands historiques synthétiques, cardinalités et mémoire. Migration nouvelle uniquement sur gain prouvé. Vérifier podium, égalités, anciennes carrières et relevés incomplets. |
| Q16 · Requêtes de consultation · C appels, M gain · F/pages/club-season-report/season-competition.ts:89–100, club-calendar:450–461, club-match:656–672 | En national, deux lectures de saison encadrent la lecture des résultats. Elles protègent une cohérence réelle. Le calendrier demande les deux coupes et les fonctionnalités en parallèle. Le direct convertit l’échec européen en valeur absente. | M, moyen. Compter les appels à froid et à la réouverture. Distinguer échec et absence. Garder les gardes de saison. Un endpoint national par saison exige un accord API distinct. Tester changement de saison en cours de lecture et 404/500. |
| Q17 · Direct et dialogue · C comportement, R métier · club-match.html:3, club-match:458–473,921–934, F/shared/components/private-navbar/private-navbar.html:52 | Le dialogue adverse met en pause et la confirmation rapide bloque l’horloge. Le profil n’est pas dans ces conditions. Un match en cours peut avancer derrière le panneau inerte. | S, moyen. Décider si le profil doit suspendre le direct avant de changer ce comportement. Vérifier les vitesses, la pause manuelle, la fermeture et la fin de match. |
| Q18 · Récupération du recrutement · R · club-packs:418–439,502–518 | Après échec de confirmation hors 409, le message invite à réessayer sans confirmer le résultat officiel. Le serveur compare les choix rejoués. Des choix modifiés après perte de réponse peuvent créer une incompréhension. | M, moyen. Relire le pack numéroté après état incertain, sans rejouer silencieusement. Tester refus, confirmation déjà validée, choix modifiés et reprise hors ligne. |
| Q19 · Parcours utilisateurs · C inventaire · .github/workflows/ci.yml:34–40, frontend/package.json | Pas de scénario navigateur versionné identifié par les noms Playwright, Cypress ou e2e. Les recettes manuelles ne constituent pas une barrière CI reproductible. | M, moyen. Commencer par un protocole réutilisable avec données fictives. Outillage et CI sur accord. Mesurer stabilité, clavier, focus, aucun appel de production. |

### P3 — Améliorations facultatives

- **Q20 · CSS commun, C** — F/pages/club-calendar/club-calendar.css:35 et club-dashboard/club-dashboard.css:40 répètent les couches de courbes SVG. Risque de divergence. Extraire uniquement la liste commune si les variantes le permettent. S, risque moyen, comparaison des positions et opacités sur les 14 formats.
- **Q21 · Lisibilité, C** — club-match:930–934 joint le calcul de minute et l’appel à runProgress sur la même ligne. Séparer les instructions lors d’un prochain changement local. S, risque faible, test horloge à vitesse ×4 et minute de fin. Ne pas réécrire le composant.

## C. Mesures et niveau de preuve

### Architecture et ressources

- Angular verrouillé à 21.2.25 pour le cœur, TypeScript strict et strictTemplates (frontend/tsconfig.json:6,23). Java 25 et Spring Boot 4.1.2. Aucun cast « as any » ou annotation « : any » repéré par la recherche ciblée de F hors specs. Cela ne valide pas les données JSON à l’exécution.
- Inventaire de production par extension, 74 TS hors specs, 42 CSS, 32 HTML et 171 Java sous src/main. club-match.ts ≈ 994 lignes, club-squad.ts ≈ 776, club-calendar.ts ≈ 729, club-calendar.html ≈ 638, LiveMatchSessionService ≈ 824, CareerCalendarRepository ≈ 795. Ne pas scinder à partir de ces tailles. Un test d’horloge indépendant ou un test d’état de reprise serait un motif concret d’isoler une responsabilité. Ne pas déplacer de frontière transactionnelle.
- Détection locale par fenêtres glissantes de huit lignes après trim, retrait de lignes courtes et de certains imports/commentaires. Correspondances inter-fichiers, 158 fenêtres CSS, 4 TS, 0 HTML et 1 Java. Elles se chevauchent et ne mesurent pas la duplication Sonar. Exemples TS club-life:195 et club-shop:145, Java J/club/ClubPlayerRemovalService.java:81 et J/pack/PackConfirmationService.java:104. La réparation du onze est déjà déléguée, le gain d’une généralisation est faible. Les seuils de stock et séquences d’animation repris par les textes ou styles doivent rester synchronisés avec les règles, sans déplacer l’autorité du serveur.
- Dans frontend/dist/coach-frontend/browser déjà présent, main 668 535 octets, trois chunks référencés de 125 533, 166 707 et 7 835, CSS 12 754. Somme brute des références de l’index, sans compression ni validation de provenance. Budgets initial 1 MB / 1,5 MB et par style de composant 20 / 30 kB. Aucun résultat de build nouveau déduit.
- Fichiers suivis sous frontend/public, PNG 113 / 37 664 395 octets, WebP 23 / 5 352 732, SVG 44 / 237 081, WOFF2 23 / 641 460. Principaux candidats à contrôler, background-packs.png, calendar-background.png, background-locker-room.png, background-dashboard-v2.png, pack-coach.png et match-live-bg.png. Les modèles de chemins des stades et des couches de maillots ont été examinés. La détection textuelle ne résout pas toutes les concaténations. Préserver background-coach.png encore référencé par app.css, ainsi que tout asset tant que son inventaire d’utilisation n’est pas clos.
- Aucun profil CPU/GPU, réseau ou mémoire effectué. Protocole proposé après accord, trois répétitions froides puis chaudes sur mobile et portable peu puissant, mêmes données fictives et version. Capturer octets réellement transférés, temps avant interaction, longues tâches, images perdues pendant révélation/recrutement/buts/tirs, retour mémoire après dix navigations, mode réduit et zoom utilisateur. Vérifier le DOM et les polices après actualisation sans cache. Comparer aux mesures initiales, pas à une estimation.
- 41 migrations SQL repérées, 11 déclarations explicites d’index au motif recherché, hors index implicites des clés et contraintes. Ce comptage ne prouve ni l’état Flyway d’une base ni le besoin d’un index. Aucune requête SQL exécutée.

### Tests et non-régression

| Famille | Preuves disponibles | Vérification à compléter |
|---|---|---|
| Frontend | 48 fichiers .spec.ts. Recettes précédentes INT-11 et INT-12, respectivement 109 et 122 tests ciblés, périmètres non cumulables. | Scénarios Q03 à Q07 et Q17–Q18, latence, clavier et navigation. |
| Unitaires Java et sport | PackDrawTest, PackRecruitmentTest, LiveMatchEngineTest, InternationalBallonOrTest. | Match rejoué, égalités, minutes limites, couverture étrangère partielle. |
| Intégration | 81 fichiers Java sous src/test, 15 contenant @SpringBootTest. CareerCalendarSchemaTest, FullSeasonEuropeanIntegrationTest. | Isoler les scénarios de transition dans des tests nommés, sans dupliquer les 6 453 lignes du premier fichier. |
| Sécurité | AuthSecurityTest, ProfileIntegrationTest, neuf fichiers contenant csrf. | Révocation intersessions, propriétaire distinct, commandes rejetées sans changement d’état après mise à jour des bibliothèques. |
| Économie et concurrence | EconomyCompetitionTest, PackAvailabilityIntegrationTest. Six fichiers contenant des marqueurs de concurrence ou d’exécuteurs. | Deux demandes simultanées, résultat identique et différent, solde et unicité du registre, rollback si réparation impossible. |
| Parcours | Recettes réelles documentées par lot. | Profil pendant un direct, changement de route, pack avec retour réseau incertain et transition de saison. |

Les comptages textuels sont des indices, pas des taux de couverture. Les 80 XML Surefire locaux totalisent 624 cas, 0 erreur, 0 échec et 1 ignoré dans ClubLogoControllerTest (voir l’hypothèse de création des liens ligne 87). Leur rattachement exact au commit n’est pas garanti. Aucun test ignoré ou délai modifié pendant cet audit. Vérifier le cas sur Linux. Le dernier [relevé GitHub](https://api.github.com/repos/MaloD25/Coach/commits/f22694c/check-runs) confirme les quatre contrôles publiés sur ce SHA, Angular, Spring Boot, catalogue et SonarCloud, terminés avec succès. Ces contrôles ne couvrent pas de futures corrections.

## D. Plan d’intervention soumis à validation

Chaque lot est indépendant sauf indication. Ne commencer aucun lot sur la seule base de ce rapport. Les tickets Sonar complémentaires pourront modifier cet ordre. Une gravité critique d’éditeur justifie une qualification immédiate, sans affirmer un incident de production.

| Ordre | Contenu et décision requise | Condition de sortie |
|---|---|---|
| 0 | Compléter A1 avec les exports Sonar, les versions du déploiement et le dernier graphe résolu. Lecture seule. | Chaque problème distant relié à sa règle, sa ligne et son historique. Vérifier les conditions du gate. |
| 1A | Q01. Accord spécifique backend et dépendances Maven. Aucun changement de règle ni de contrat autorisé implicitement. | Bibliothèques corrigées ou avis explicitement qualifiés, isolation, sécurité et transactions revalidées. |
| 1B | Q02 et Q08. Accord spécifique dépendances Angular et verrou. Indépendant de 1A. | Arbre reproductible, réaudit, proxy et rendu identiques, budgets inchangés. |
| 2 | Q03 et Q04. Deux correctifs frontend séparables. Valider le comportement en cas d’options inconnues. | Pas de choix silencieux ni redirection tardive. |
| 3 | Q05, Q06 et Q18. Un scénario de reprise par parcours, commencer par Q06. Pas de nouvelle couche commune avant preuve du besoin. | Tests déterministes réponse perdue, erreur explicite, reprise, double soumission et navigation. |
| 4 | Q07 et Q17. D’abord tests de reproduction. Politique de pause à trancher par le responsable. | Horloge et commandes liées au bon match, pause cohérente, remplacements et tirs inchangés. |
| 5 | Q09 et Q19. Validation distincte CI, outils de couverture et dépendances de test. | Rapports importés sur la bonne révision, aucune règle neutralisée, scénarios stables. |
| 6A | Q10–Q12, Q16 et éventuellement Q20–Q21. Diagnostics avant refactorisation. Autorisations distinctes pour découpage de routes, suppression d’assets et contrat API. | Gain mesuré, aucun écart MASTER ou fonctionnel inexpliqué. Aucun retrait d’asset sur simple recherche de nom. |
| 6B | Q13–Q15. Mesurer sur données synthétiques isolées avant toute proposition backend ou SQL. | Plan et coût avant/après, aucune modification rétroactive des migrations. Approche sans index nouveau par défaut. |

**Critères transversaux** — tests rouges avant correction lorsque reproductible, tests ciblés après chaque lot, contrôles des routes Angular réelles et des 14 formats du protocole pour tout changement visuel, redimensionnement dynamique, mouvements réduits et focus. Aucune transaction de test sur la carrière. Maintenir les contrats, les calculs, les archives et les protections du serveur.

**Répartition** — aucune opération lourde demandée pour cette phase. Après validation des lots, Codex réalise les diagnostics et tests ciblés. Le responsable lance depuis frontend, avec Node/npm compatibles et dépendances installées, `npm.cmd test -- --watch=false` puis `npm.cmd run build`. En cas de changement Java, depuis backend avec Java 25 et PostgreSQL exclusivement de test préconfiguré et vérifié, `.\mvnw.cmd verify`. Arrêter si la cible de base est ambiguë. Attendus, suites vertes et budgets tenus. Transmettre totaux, avertissements, cas ignorés et diagnostics anonymisés. Contrôler GitHub Actions et Sonar sur la nouvelle révision avant toute décision de fusion.

## E. Traçabilité

Contrôles en lecture seule — état et historique Git, comparaison d0efbfb..f22694c, recherche de références statiques et dynamiques, inventaire de tailles et de répétitions, lecture des XML et de l’index compilé, API publiques GitHub/SonarCloud, npm audit et comparaison OSV des coordonnées Maven publiques. Aucun fichier de configuration, source applicative, migration ou dépendance modifié. Aucune opération Git d’écriture, aucun démarrage d’INT-13.
