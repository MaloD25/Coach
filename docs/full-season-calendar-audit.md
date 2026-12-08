# SEASON-00 — Audit des championnats complets et du calendrier de saison

Audit de la révision `3e933b6`, branche `feature/full-season-calendar`, propre au départ. La fusion de la PR #52 figure en tête. Environnement déclaré dans le dépôt, Java 25, Spring Boot 4.1.2, Angular ^21.1.0, PostgreSQL 17 et Flyway V37. Les mesures de la recette précédente sont des références historiques. [Backend](../backend/pom.xml) · [Frontend](../frontend/package.json) · [Compose](../compose.yaml) · [Recette PERF](player-performance-awards-validation.md) · [Calibration](ballon-or-calibration.md)

## 1. Catalogue et inscription nationale

**Confirmé sur fichiers locaux.** Jointure des TSV des championnats, clubs et joueurs par couples source/identifiant, sur l’overlay de recette PERF-07 et l’export CAT-09C final. Les deux inventaires concordent. L’éligibilité reproduit le filtre SQL. Aucun joueur de ces exports ne référence un club absent.

| Première division | Clubs | Joueurs | Effectifs jouables | Non éligibles |
| --- | ---: | ---: | ---: | ---: |
| Ligue 1 | 18 | 520 | 18 | 0 |
| Premier League | 20 | 624 | 20 | 0 |
| Bundesliga | 18 | 522 | 18 | 0 |
| La Liga | 20 | 667 | 20 | 0 |
| Serie A | 20 | 644 | 20 | 0 |
| **Total** | **96** | **2 977** | **96** | **0** |

Le classpath versionné contient 3 divisions, 3 clubs et 51 joueurs. Real Madrid (26 joueurs) et Bayern (24) passent le seuil. Manchester City (1 joueur, aucun gardien) échoue. Aucun championnat pilote ne fournit sept adversaires réels. L’état courant de PostgreSQL reste à vérifier si nécessaire, car le canal Docker a refusé l’accès. La diffusion des exports complets reste soumise à la question des droits documentée dans CAT-06. [TSV versionnés](../backend/src/main/resources/catalog/) · [Provenance et droits](catalog-final.md#compatibilité-et-provenance)

**Confirmé dans le code.** Le pays normalisé donne les alias de recherche. Le SQL retient les premières divisions, ordonne par ID de ligue puis de club et exige un gardien naturel et dix joueurs de champ. La première division renvoyée avec au moins sept éligibles fournit sept ID distincts tirés par mélange sans remise. Sinon, sept adversaires fictifs sont utilisés. L’éligibilité n’exige ni 22 joueurs, ni une répartition précise des postes de champ. [RealClubRosterRepository, ligne 20](../backend/src/main/java/com/malo/coach/catalog/organization/RealClubRosterRepository.java#L20) · [CareerSeasonService, ligne 169](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L169)

Les équipes appartiennent à leur saison. Le lien `real_club_id` permet de réutiliser les joueurs figés à l’échelle de la carrière. Le service crée sous verrou les snapshots manquants à partir d’une lecture groupée du catalogue. Ils conservent notamment ID du joueur catalogue, nom, poste et note. Les relevés référencent l’identité du joueur dans son snapshot. Le même club réel engagé dans plusieurs compétitions partage son équipe de saison. D’une saison à l’autre, les sept ID nationaux sont reconduits, avec de nouvelles équipes de saison et les mêmes snapshots. Les couples de clés d’import maintiennent l’identité derrière les IDs internes. Un nom ne permet pas de rapprocher deux clubs. [CareerOpponentRosterService, ligne 27](../backend/src/main/java/com/malo/coach/calendar/CareerOpponentRosterService.java#L27) · [V32](../backend/src/main/resources/db/migration/V32__create_career_opponent_rosters.sql) · [Transition](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L94)

## 2. Formats nationaux à départager

| Divisions | Option | Équipes | Journées | Matchs par club | Matchs totaux | Exemptions |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| Ligue 1, Bundesliga | A, remplacement | 18 | 34 | 34 | 306 | 0 |
| Ligue 1, Bundesliga | B, ajout | 19 | 38 | 36 | 342 | 1 par journée, 2 par équipe |
| Premier League, La Liga, Serie A | A, remplacement | 20 | 38 | 38 | 380 | 0 |
| Premier League, La Liga, Serie A | B, ajout | 21 | 42 | 40 | 420 | 1 par journée, 2 par équipe |

En aller-retour, N(N−1) rencontres et 2(N−1) par club. Avec N impair, la roue utilise une place virtuelle et exige 2N journées.

- **A.** Préserve la taille officielle et un match utilisateur par journée. Elle retire un club réel de la saison nationale et demande une règle stable d’exclusion. Il faut définir son éligibilité européenne de première saison. Une exclusion touchant un qualifié de la saison précédente pose un conflit avec la qualification acquise. Les snapshots et résultats du club éventuellement exclu doivent rester accessibles. Au premier passage du format réduit, retirer un ancien adversaire avant d’attribuer les places peut rendre le classement insuffisant.
- **B.** Conserve tous les clubs réels et leurs chances de qualification. Le club utilisateur garde sa propre identité. Ses deux exemptions imposent de simuler les journées sans son match et d’en publier classement et relevés. Avec 21 équipes, les deux matchs supplémentaires par club mobilisent quatre journées supplémentaires. Les adversaires ajoutés aux anciennes carrières n’ont pas de rang dans leur ancienne saison.
- **Les deux options** peuvent conserver les quotas en attribuant les places de transition sur le classement de la saison réellement disputée. Les clubs entrants deviennent candidats via leur classement après leur première saison complète. La politique de remplacement éventuel et le repli pour un classement insuffisant exigent une décision. [Sélection européenne](../backend/src/main/java/com/malo/coach/calendar/EuropeanQualification.java#L26)

## 3. Championnat, persistance et hypothèses de taille

**Confirmé.** La roue de `LeagueScheduleGenerator` accepte tout nombre pair ≥ 2 via `generate`. `generateWithByes`, utilisée à l’étranger, accepte aussi l’impair et omet les duels avec l’identifiant virtuel 0. Identifiants positifs et distincts, tours contigus à partir de 1, une confrontation par paire à l’aller, inversion des terrains au retour. Chaque club a exactement N−1 réceptions et N−1 déplacements. L’alternance par tour et l’équilibre total ne garantissent pas la longueur maximale des séries à toutes les tailles. Le test de séries porte sur huit clubs. L’exemption est l’absence d’une rencontre. [Générateur, ligne 9](../backend/src/main/java/com/malo/coach/calendar/LeagueScheduleGenerator.java#L9) · [Tests du générateur](../backend/src/test/java/com/malo/coach/calendar/LeagueScheduleGeneratorTest.java#L20)

| Emplacement | Hypothèse et conséquence |
| --- | --- |
| [CareerSeasonService, 169 et 202](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L169) | Minimum et sélection de sept adversaires, huit équipes, appel pair, premier samedi et calcul hebdomadaire, quarts initialisés séparément. |
| [CareerCalendarRepository, 675](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L675) | Insertion groupée, date reconstruite par `plusWeeks(round−1)`. Le nouveau format doit fournir la date du plan. |
| [CareerMatchSimulationService, 23 et 220](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java#L220) | Contrôle exact de quatre matchs par journée. Un tour à 9 ou 10 matchs est refusé. Une journée d’exemption ne déclenche aucune simulation de ligue. |
| [CareerCalendarRepository, 119 et 550](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L119) | Clôture sur résultats et finales. Classement par agrégation des scores, incluant les inscrits sans résultat, sans limite de huit. Départage points, différence de buts, buts, nom, ID. |
| [V16, ligne 28](../backend/src/main/resources/db/migration/V16__create_career_calendar.sql#L28) · [V17](../backend/src/main/resources/db/migration/V17__add_career_fixture_scores.sql) | Tour positif, FK composites par saison, pas d’auto-match, unicité de la paire orientée dans un tour et intégrité des scores. Aucun contrôle du total de quatre rencontres, du double aller-retour global ou de l’unicité club/date. |
| [CareerCalendarSchemaTest, 2069, 2295, 3413, 3465, 3579 et 3737](../backend/src/test/java/com/malo/coach/calendar/CareerCalendarSchemaTest.java#L2295) · [RoundMatches](../backend/src/test/java/com/malo/coach/calendar/CareerCalendarRoundMatchesTest.java) | Contrats historiques de journées, matchs joués et transition. Garder les attentes du format réduit et ajouter les cas 18–21. |
| [Calendrier Angular, 84, 193 et 525](../frontend/src/app/pages/club-calendar/club-calendar.ts#L84) · [Tests calendrier, 847](../frontend/src/app/pages/club-calendar/club-calendar.spec.ts#L847) · [API, test 118](../frontend/src/app/core/calendar/career-calendar-api.spec.ts#L118) · [Bilan, test 33](../frontend/src/app/pages/club-season-report/club-season-report.spec.ts#L33) | Tableau de coupe figé, liste de ligue complète, valeurs de 14 dans les réponses de test. Les compteurs du classement sont dynamiques. |

Le classement et les DTO de résultats acceptent les grands nombres d’équipes et de tours. L’API du calendrier individuel par mois limite la lecture en date. La liste de ligue de saison augmente de 56 à 306–420 lignes, soit 5,46 à 7,5 fois plus. Mesurer le chargement à l’ouverture du panneau, le filtrage par tour et le coût de rendu avant de choisir une évolution compatible de l’API. Une exemption doit rester distincte d’un résultat. [Lectures du service, ligne 307](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L307) · [Contrôleur](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarController.java)

## 4. Coupe nationale

**Confirmé.** `NationalCupDraw` exige huit équipes et les mélange pour quatre quarts. `NationalCupRoundService` regroupe le tour, crée celui des vainqueurs adjacents et s’arrête au tour 3. Une égalité mène directement aux tirs au but. Le score de séance est distinct. En rapide ou en direct, le tour du club est officialisé ensemble. Les tours neutres avancent à leur date ou sont rattrapés en fin de parcours. Le premier mercredi se cherche entre J4 et J5, les suivants après quatre semaines puis par pas d’une semaine sur collision de date. [Tirage, ligne 16](../backend/src/main/java/com/malo/coach/calendar/NationalCupDraw.java#L16) · [Tours, lignes 22, 67 et 155](../backend/src/main/java/com/malo/coach/calendar/NationalCupRoundService.java#L67) · [Départage](../backend/src/main/java/com/malo/coach/calendar/NationalCupMatchResolver.java) · [Tests tirage](../backend/src/test/java/com/malo/coach/calendar/NationalCupDrawTest.java) · [Tests départage](../backend/src/test/java/com/malo/coach/calendar/NationalCupMatchResolverTest.java)

**Proposition.** Un tour préliminaire de N−16 matchs, puis 8 huitièmes, 4 quarts, 2 demies et 1 finale. Les vainqueurs du préliminaire et les exemptés occupent exactement 16 positions. Les exemptés pourraient provenir d’un tirage reproductible, du classement précédent ou de têtes de série selon une règle validée. Un classement incomplet et une première saison exigent un critère secondaire validé. Préserver l’élimination directe et le départage actuel.

| Inscrits | Équipes au préliminaire | Matchs préliminaires | Exemptés | Matchs totaux |
| ---: | ---: | ---: | ---: | ---: |
| 18 | 4 | 2 | 14 | 17 |
| 19 | 6 | 3 | 13 | 18 |
| 20 | 8 | 4 | 12 | 19 |
| 21 | 10 | 5 | 11 | 20 |

Utiliser une phase explicite et un emplacement stable par confrontation. Dès l’ouverture, réserver les dates et enregistrer les places du tableau et les exemptions. Matérialiser les matches avec deux équipes déterminées. Vérifier le nombre de confrontations attendu et leur identité. La clôture attend la finale correcte et les résultats antérieurs.

| Dépendance | Adaptation attendue |
| --- | --- |
| [V18, ligne 6](../backend/src/main/resources/db/migration/V18__store_national_cup_results.sql#L6) et [V33, ligne 27](../backend/src/main/resources/db/migration/V33__plan_career_european_competitions.sql#L27) | V18 impose les slots 4/2/1. V33 sépare slots nationaux et européens. Prévoir une migration additive et préserver les anciennes valeurs. |
| [Clôture, ligne 130](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L130) · [Palmarès du bilan, ligne 35](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonReportRepository.java#L35) · [Bilan, ligne 100](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonReportService.java#L100) | Finale, trophée et libellés supposent les tours 1/2/3. Économie, supporters et journal doivent partager la détection officielle de titre. Une finale jouée déclenche un seul trophée et ses primes. |
| [AwardRepository, ligne 44](../backend/src/main/java/com/malo/coach/calendar/CareerAwardRepository.java#L44) · [Parcours du podium, ligne 50](../backend/src/main/java/com/malo/coach/calendar/BallonOrCompetitionPaths.java#L50) | La pondération historique de finale et les parcours du podium dépendent du tour. Les relevés et buteurs s’agrègent par compétition/saison. Valider leur couverture sur les nouveaux tours et l’absence de relevé pour une exemption. |
| [Calendrier Angular, lignes 84 et 193](../frontend/src/app/pages/club-calendar/club-calendar.ts#L84) · [Libellés du bilan, ligne 165](../frontend/src/app/pages/club-season-report/club-season-report.ts#L165) | Piloter tableau et libellés par la phase et les slots. Afficher exemptions et qualifiés inconnus. Préserver l’ordre de lecture, la navigation clavier, le défilement, la restitution du focus et les trois tours historiques. |

## 5. Europe et qualifications

**Confirmé.** C1 à 24 clubs, six journées de douze rencontres, six adversaires distincts hors championnat d’origine et au plus deux par autre championnat, trois réceptions et trois déplacements. Les 16 premiers accèdent aux huitièmes. C3 à 16 clubs, tirage libre dès les huitièmes. Dans les deux éditions, huitièmes, quarts et demies en aller-retour, finale neutre sur un match. Aux retours et en finale, prolongations puis tirs au but départagent les égalités, sans règle des buts à l’extérieur. Totaux de 101 et 29 rencontres. `career_european_matchdays` réserve l’ensemble des dates. Les rencontres éliminatoires se matérialisent après officialisation des qualifiés. [Tirage C1](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueDrawService.java) · [Phase C1](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeaguePhaseService.java) · [Tableaux C1/C3](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueKnockout.java) · [Repository européen](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueCalendarRepository.java) · [Tests d’intégration](../backend/src/test/java/com/malo/coach/calendar/ChampionsLeagueCareerIntegrationTest.java)

La C1 réserve quatre places à la division utilisateur et cinq par division étrangère. La C3 prend ensuite trois clubs par division plus une place pour une division étrangère tirée au sort. Le club utilisateur occupe une place de sa division dans une seule compétition lorsqu’il s’y qualifie. L’objet participant porte la division et un ID réel nul uniquement pour le club utilisateur. Le contrôle rejette les ID réels répétés entre divisions, les offsets de C3 suivent la tranche C1 et l’unicité saison/club réel protège la réutilisation des équipes. [EuropeanQualification, lignes 16, 42 et 79](../backend/src/main/java/com/malo/coach/calendar/EuropeanQualification.java#L16) · [Test des quotas](../backend/src/test/java/com/malo/coach/calendar/EuropeanQualificationTest.java)

En première saison, choix facultatif du joueur et référence 2025–2026 filtrée sur les effectifs jouables de la division du catalogue. Un promu sans rang reste hors référence, et un club classé devenu inéligible libère sa place au suivant. L’option A demande un filtre explicite si le club remplacé doit aussi céder sa place européenne. En saison suivante, rangs officiels 1–4 pour la C1, 5–7 pour la C3 et au-delà aucune participation utilisateur. Le classement national réel exclut le club utilisateur du flux d’identifiants. Les rangs étrangers proviennent des éditions persistées. Une référence insuffisante déclenche une erreur. Les éditions peuvent être entièrement neutres, y compris si le joueur ne se qualifie dans aucune. Couvrir les activations séparées et le mode C1 seule. [Calendrier européen, lignes 94, 131 et 186](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueCalendarService.java#L94) · [Filtrage des classements, ligne 58](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueRankings.java#L58)

`ChampionsLeaguePlayService.advanceNeutral` avance par compétition tant que la première journée en attente ne dépasse pas le prochain match utilisateur et ne le concerne pas. Sans prochain match utilisateur, l’horizon devient illimité. L’officialisation est suivie de la matérialisation éventuelle du tableau. Avec les exemptions de ligue et les tours non matérialisés, un horizon commun doit empêcher un saut au-delà d’un tour qui pourrait produire un match utilisateur. Il doit aussi faire avancer les journées neutres du championnat avant la publication du classement et des prix concernés. [Avancement et règles, ligne 63](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeaguePlayService.java#L63)

**Écarts de documentation.** Les sections C1, Supporters et Économie gardent des mentions d’indisponibilité ou d’intégration future de l’Europe. La section C3 et le parcours de règlement européen appliquent déjà les barèmes et les activations. La documentation signale aussi le cas historique V16 sans coupe que l’exigence actuelle de finale empêche de clôturer. [Règles métier](business-rules.md#ligue-des-champions) · [Règlement européen, ligne 105](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java#L105) · [Clôture SQL](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L119)

## 6. Calendrier global et faisabilité préliminaire

### Dates actuelles

| Source | Règle confirmée |
| --- | --- |
| [CareerSeasonService, lignes 30, 111 et 230](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L230) · [Insertion SQL](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L675) | Départ le 15 août 2026 puis anniversaire de la saison. Ligue au premier samedi suivi d’un samedi par tour. Choix du créneau du premier tour de coupe. |
| [NationalCupDraw, ligne 61](../backend/src/main/java/com/malo/coach/calendar/NationalCupDraw.java#L61) · [NationalCupRoundService, ligne 155](../backend/src/main/java/com/malo/coach/calendar/NationalCupRoundService.java#L155) | Mercredi entre les deux dates fournies pour les quarts, puis mercredi après quatre semaines, repoussé si la date est occupée. |
| [ChampionsLeagueCalendarService, lignes 118, 164 et 208](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueCalendarService.java#L208) | C1 le mardi dès le début, 13 créneaux. C3 le jeudi, sept créneaux rattachés aux tours européens 7–13. Décalage hebdomadaire lorsque la date exacte est occupée. |
| [CareerForeignLeagueSimulator, ligne 154](../backend/src/main/java/com/malo/coach/calendar/CareerForeignLeagueSimulator.java#L154) | Dates techniques à raison d’un jour par journée depuis le début de saison. Les calendriers étrangers servent aux résultats, aux qualifications et au Ballon d’Or. |

Les contrôles locaux permettent une coupe le mercredi et un rendez-vous européen la même semaine, sans borne de fin ni délai minimal. Si l’interdiction de deux matchs par jour couvre tous les clubs représentés, les dates étrangères techniques doivent aussi entrer dans le futur plan. Ajouter des dates sportives de ligue étrangère, tout en conservant la simulation à la clôture, permet de vérifier les collisions avec l’Europe. Une exception pour les dates techniques demanderait une règle explicite.

### Proposition à créneaux réservés

Saison du 1er août au 31 mai. S1 est la première semaine commençant un lundi en août, numérotation relative à la saison. L’interdiction de cumul s’évalue par semaine civile lundi–dimanche. Pour C1 choisir le mercredi. Pour C3 choisir le jeudi et basculer le championnat au dimanche pour toute la journée correspondante. Ligue le samedi ailleurs. C1 et C3 peuvent partager une semaine car un club ne dispute qu’une des deux éditions. Conserver cette exclusivité lors de la validation des inscrits.

| Bloc | Semaines relatives et jour |
| --- | --- |
| Coupe nationale | S6 préliminaire, S12 huitièmes, S23 quarts, S33 demies, S40 finale. Mercredi. |
| C1 phase de ligue | S7, S9, S11, S14, S16, S19. Mercredi. |
| C1 et C3, élimination directe | S24/S26 huitièmes, S29/S31 quarts, S35/S37 demies. Mercredi C1, jeudi C3. |
| Finales européennes | C3 jeudi S41, C1 mercredi S43. |
| Ligue à 21 | 40 week-ends S1 à S42, hors S21 et S22. Ajouter mercredi S4 et mercredi S28. |
| Ligue à 20 ou 19 | Même base de 40 week-ends, retirer S1 et S10. |
| Ligue à 18 | Même base, retirer S1, S6, S10, S17, S27 et S35 en championnat, avec maintien des créneaux de coupe et d’Europe. |
| Repos et réserves | Repos complet S21–S22. Mercredis libres dans plusieurs semaines sans Europe ni coupe, par exemple S18, S30, S38. Une réserve sert à construire le plan initial. Son usage après publication requiert une règle distincte. |

En 2026–2027, la version à 21 joue en semaine les 26 août et 10 février. La finale de coupe tombe avant la fin de la ligue, avec trois jours jusqu’au match suivant en S40. Une règle exigeant toutes les finales après la ligue demanderait un autre agencement.

| Saison | Première J à 20 | Première J à 21 | Dernière J | Finales coupe / C3 / C1 |
| --- | --- | --- | --- | --- |
| 2026–2027 | 15 août | 8 août | 22 mai | 5 / 13 / 26 mai |
| 2027–2028 | 14 août | 7 août | 20 mai | 3 / 11 / 24 mai |
| 2031–2032 | 16 août | 9 août | 22 mai | 5 / 13 / 26 mai |
| 2039–2040 | 13 août | 6 août | 19 mai | 2 / 10 / 23 mai |

**Vérification hors application réalisée.** Calcul en mémoire des dates pour les départs 2026 à 2050 et les quatre tailles, soit 100 plans et 200 parcours majorants. Le calcul a vérifié le nombre de journées, la disjonction des semaines coupe/Europe, les bornes d’août à mai et un écart d’au moins trois jours calendaires pour un club supposé jouer toutes les dates de ligue, les cinq dates de coupe et chaque date de sa compétition européenne. Ce parcours majore le nombre de dates pour l’impair, puisque chaque équipe est exemptée deux fois. L’ordre croissant des créneaux garantit la succession des tours et des manches. Le calcul ne vérifie ni les séries domicile/extérieur du générateur, ni les horaires et 72 heures glissantes, ni la progression du moteur de jeu.

Le parcours réel maximal vaut 52, 54, 56 ou 58 matchs en C1 (34/36/38/40 de ligue + 5 de coupe + 13 de C1). En C3, retirer six rencontres. Le dimanche après le jeudi évite une récupération de deux dates. Un mardi C1 suivant certains dimanches ramènerait l’écart à deux. Le programme à 21 commence une semaine plus tôt, utilise deux journées en semaine et offre moins de capacité pour les reports. Le choix du mercredi C1, les dimanches C3, la durée de la trêve, le démarrage anticipé et le placement de la finale nationale doivent être validés ensemble.

### Architecture proposée

Un calculateur Java indépendant de Spring reçoit des bornes, des formats connus et une grille relative. Il retourne des dates par compétition, phase, tour et manche, ainsi que les dates de ligue étrangères si elles relèvent des contraintes sportives. Les générateurs produisent les confrontations. Les services existants traduisent leurs résultats en écritures et réutilisent les dates réservées au moment où les équipes sont connues. Valider bornes, ordre, unicité, semaines dédiées et exclusivité européenne avant l’écriture. Écrire la saison et ses réservations dans la transaction sous verrou. Préserver la date officielle des rencontres historiques et la grille réservée des tours à venir. Une date sans participant reste un créneau.

Faire progresser les rondes neutres sous le même verrou, dans l’ordre des dates, avec un horizon qui tient compte des créneaux pouvant concerner le club et des rencontres matérialisées. Marquer une journée comme terminée après la persistance des scores et des relevés. Publier les récompenses sur des périodes effectivement clôturées. Réutiliser le modèle européen de créneaux pour la coupe et fournir des dates de ligue explicites. Le placement déterministe par grille suffit dans les scénarios mesurés. Un solveur général faciliterait les indisponibilités de stades ou reports complexes, avec un moteur supplémentaire et un diagnostic des échecs plus coûteux. Recommander la grille et un validateur indépendant. Les saisons publiées doivent conserver leur calendrier lors des lectures et des changements de configuration.

## 7. Transition et anciennes carrières

**Proposition.** Porter une version du format sportif par saison, associée à des métadonnées de phase et aux dates réservées. Interpréter le format historique avec ses propres conditions de clôture, ses tours et son vocabulaire. Employer la version du format suivant au moment de créer une nouvelle saison. Conserver dates, états, joueurs, packs, solde, supporters, stade, maillots, trophées, statistiques et récompenses des saisons enregistrées. Une future migration ajoutera les structures nécessaires en conservant les FK et les valeurs existantes. [Cycle actuel](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L94) · [Test de reprise](../backend/src/test/java/com/malo/coach/calendar/CareerUpgradeMigrationTest.java)

1. Clôturer tout calendrier déjà créé selon sa version. Pour le cas V16 sans coupe, faire valider une clôture selon les seules compétitions effectivement inscrites. Une coupe existante et inachevée reste bloquante.
2. Sous verrou, terminer la saison réduite et obtenir position et références officielles. Les sept références nationales réelles suffisent à la C1 + C3 lorsque le joueur n’occupe aucune place. Toute exclusion ou perte d’éligibilité peut alors empêcher l’allocation. Geler les places acquises ou définir un repli explicite avant d’activer le nouveau format. Aucun rang historique ne peut être attribué à un nouvel entrant.
3. Réinscrire le club utilisateur, rapprocher les adversaires avec leurs ID réels, réutiliser les snapshots existants (y compris les équipes déjà rencontrées en Europe ou simulées à l’étranger) et créer seulement les nouveaux snapshots manquants. Vérifier la division, les effectifs et les quotas avant commit. Préserver la distinction entre la nouvelle équipe de saison et l’identité réelle stable.
4. Si la carrière est purement pilote, conserver le mode réduit comme repli proposé. Un passage au catalogue nécessite une règle de première qualification et un traitement explicite des adversaires fictifs. L’absence de lien réel ne permet aucun rapprochement fiable. Les éditions internationales manquantes et l’ancien indice national se lisent selon leur version.
5. Le podium préparé, y compris un état d’indisponibilité ou une récompense historique à un seul lauréat, reste la source de vérité. La transition réutilise sa préparation et publie le journal sans refaire le classement ni inventer de relevés. Les éditions étrangères enregistrées restent rattachées à leur saison. Préserver les relectures historiques par club propriétaire. [Préparation et transition, ligne 115](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L115) · [V37](../backend/src/main/resources/db/migration/V37__snapshot_ballon_or_podium.sql)

## 8. Ballon d’Or, économie et volumes

La formule A2 internationale retient 20 apparitions et 1 800 minutes, avec budgets 55/15/10/20, seuils de buts pondérés 26/14/6 pour A/M/D et échelle gardien 0,627. Les buts cumulés atteindront plus souvent les plafonds après 34–40 matchs de ligue nationale contre 14. Davantage de joueurs nationaux peuvent franchir les minima, y compris sans Europe. Un plus grand nombre de matchs nationaux modifie la part des compétitions pondérées dans les moyennes, le dénominateur de régularité et les minutes nécessaires pour atteindre les 30 % de participation au bonus de trophée. Le passage de trois à cinq dates de coupe varie selon le parcours et l’exemption. Mesurer les taux d’éligibilité et de saturation, les podiums par poste et la couverture par compétition lors du futur équilibrage. Les récompenses déjà calculées restent conservées. [Règles du Ballon d’Or](business-rules.md#ballon-dor-de-coach) · [Sensibilité des formules](ballon-or-calibration.md#sensibilité-et-biais)

Les classements de buteurs restent comparables au sein d’une édition, avec top 20 et ex æquo au seuil. Les records cumulés du club seront exposés à davantage de matchs. Les prix nationaux à couverture complète dépendent de la progression des journées exemptées et des mois. Les seuils de deux buts mensuels, de trois victoires avec but, de 60 et 120 minutes pour les indices ou de deux apparitions deviennent plus faciles selon la densité des mois et le rôle du joueur. Conserver les conditionnels sur les relevés absents ou partiels. Le journal contient plus d’articles de résultat et couvre davantage de mois. Les dates sportives déterminent leur ordre et les périodes de récompense. [Performances et distinctions](business-rules.md#performances-individuelles) · [Journal](club-news-api.md)

| Équipes nationales | Matchs étrangers | Ligue + coupe nationales | Avec C1 + C3 + étranger | Relevés indicatifs à 22 par match |
| ---: | ---: | ---: | ---: | ---: |
| 18 | 1 446 | 323 | 1 899 | 41 778 |
| 19 | 1 446 | 360 | 1 936 | 42 592 |
| 20 | 1 372 | 399 | 1 901 | 41 822 |
| 21 | 1 372 | 440 | 1 942 | 42 724 |

Ordres de grandeur à quatre divisions étrangères complètes, avec les deux éditions européennes actives. Les étrangers restent à 30 184–31 812 relevés sur cette hypothèse, cohérente avec la recette. Le total de l’ancien format dans les mêmes conditions était de 1 565–1 639 matchs (56 ligue + 7 coupe + 130 Europe + étranger). Le direct peut ajouter les remplaçants et les données historiques sont parfois partielles. Les snapshots sont réutilisés entre saisons, les rencontres et relevés s’accumulent par carrière. [Mesures historiques](player-performance-awards-validation.md#mesures) · [Simulation étrangère](../backend/src/main/java/com/malo/coach/calendar/CareerForeignLeagueSimulator.java)

Avec les barèmes actuels, 20 à 26 journées supplémentaires de ligue toutes gagnées représentent 500 à 650 Moskitos et 3 000 à 3 900 supporters de plus au barème de base, avant les bonus adversaire > 83. Les résultats effectifs dépendent de l’effectif et du calendrier. Les titres gardent leur prime unique, un parcours de coupe peut ajouter jusqu’à deux victoires et les supporters n’alimentent pas le solde. Un revenu par saison accru réduit potentiellement le nombre de saisons nécessaires pour améliorer le stade ou acheter des articles payants. Le temps par saison croît lui aussi. Mesurer séparément la progression par saison, par match et par heure de jeu. Les packs gratuits et leur recharge en temps réel suivent leur règle existante. [Barèmes](business-rules.md#économie-du-club) · [Boutique](club-shop-api.md)

## 9. Intégrité, charge et qualité

- **Écritures et concurrence.** Préserver le verrou du club sur initialisation, règlement, préparation et transition. Les scores rejoués sans changement rendent le résultat déjà enregistré. Les scores contradictoires sont rejetés. Couvrir les rejouages concurrents des nouveaux tours, l’échec après création des snapshots, l’atomicité résultat/relevés/primes et l’absence de doublon après relance. Les contraintes d’unicité existantes sur saison, équipe réelle et emplacement complètent le verrou. Valider l’unicité club/date sur le calendrier planifié, y compris à la matérialisation d’un tour. [Règlement, ligne 83](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java#L83) · [V16](../backend/src/main/resources/db/migration/V16__create_career_calendar.sql) · [V33](../backend/src/main/resources/db/migration/V33__plan_career_european_competitions.sql)
- **Isolation et validation.** Résoudre l’identité du propriétaire côté serveur et filtrer saison, club et match dans les accès courants et historiques. Borner les tailles à des formats validés avant un calcul en O(N²). Vérifier que les participants appartiennent aux divisions et à la saison annoncées, que les équipes européennes sont exclusives et que les phases ne sont pas contrôlées par les paramètres HTTP. Tester les IDs valides d’un autre club, les requêtes simultanées et les saisons historiques en lecture. [Contrôle de saison, ligne 298](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L298) · [FK de saison et propriétaire](../backend/src/main/resources/db/migration/V32__create_career_opponent_rosters.sql)
- **SQL.** Les index V16 sur saison/date, V25 sur équipe/joueur et V32 sur la clé des snapshots, ainsi que l’unicité V36 des paires étrangères, structurent les lectures. Les agrégations de classements et de récompenses parcourent davantage de fixtures et de relevés. Les snapshots et compositions peuvent être chargés par ensemble d’équipes. Examiner les lectures et calculs répétés par rencontre et les relectures de toute une compétition européenne dans la boucle neutre. Tester les plans de requêtes avec les volumes futurs, puis justifier tout nouvel index par un plan mesuré. [Performances SQL](../backend/src/main/java/com/malo/coach/calendar/CareerMatchPerformanceRepository.java#L89) · [V25](../backend/src/main/resources/db/migration/V25__career_match_performances_and_awards.sql) · [V36](../backend/src/main/resources/db/migration/V36__persist_foreign_leagues.sql)
- **Temps de réponse.** La recette antérieure relevait environ 12–14 s pour préparer le Ballon d’Or et plus de 20 s avec deux préparations concurrentes. L’étranger demeure la plus grosse charge mais l’agrégation internationale grandit et chaque journée nationale règle 9 ou 10 matchs au lieu de quatre. Mesurer créations, validations rapide/direct, transitions avec et sans préparation, lectures de bilan, temps sous verrou, mémoire et taille des réponses. Réutiliser les insertions groupées existantes avant d’envisager du traitement asynchrone ou un autre modèle de transaction. [Recette PERF](player-performance-awards-validation.md#mesures)
- **Tests déterministes et CI.** Injecter des graines aux frontières déjà prévues pour les tirages, fixer les dates d’entrée, ordonner par ID et baser les assertions sur des invariants. Couvrir années bissextiles, début août tombant un dimanche, changement d’année ISO, 18–21 équipes, club exempté aux premières/dernières journées, finale neutre et retour après un nul cumulé. Conserver les fixtures de compatibilité et le contrôle de couverture. Vérifier Windows et Linux et diagnostiquer les échecs intermittents, y compris après un rejeu vert. Évaluer le Quality Gate SonarQube sur la future PR et traiter les alertes dans leur contexte. Aucun solveur externe n’est requis pour la proposition. [Recette CI historique](player-performance-awards-validation.md#suites-backend-frontend-et-ci)

## 10. Décisions et découpage

Décisions à valider dans SEASON-01.

1. Option A ou B. Pour A, identité du remplacé, référence de première saison et sort d’un qualifié acquis. Pour B, présentation et avancement des exemptions nationales.
2. Exemptions et têtes de série de coupe, règle de première saison et de transition, ordre fixe du tableau, lieu et fenêtre de la finale nationale.
3. Bornes et semaine civile, portée des dates étrangères, repos, jours de match, réserve après publication, placement des finales et définition du repos entre matchs.
4. Critère de clôture d’une saison historique sans coupe, traitement des carrières pilotes, politique en cas de qualification de transition impossible et seuil d’éligibilité des effectifs.
5. Métriques et cibles d’équilibrage. Préserver les paramètres actuels pendant l’intégration avant de les mesurer sur des saisons complètes.

| Ticket | Dépendances et critère d’acceptation |
| --- | --- |
| SEASON-01 Règles | Valider les cinq décisions et des exemples de transition, sans changer les contrats actifs. |
| SEASON-02 Catalogue | Après 01. Vérifier les 96 clés, les effectifs jouables et la stabilité des snapshots sur une copie. Décider du mode de distribution autorisé. Préparer la sélection complète en isolation. |
| SEASON-03 Ligue | Après 01. Tester la roue à 18–21, les bilans domicile/extérieur, les exemptions et l’officialisation des tours sans utilisateur dans les tests de nouveau format. Préserver l’entrée historique. |
| SEASON-05 Plan | Après 01 et contrat des générateurs. Avancer ce ticket avant le raccordement de la coupe et de l’Europe. Tester la grille, les collisions, les bornes et la matérialisation sur créneaux réservés. |
| SEASON-04 Coupe | Après 03 et 05. Vérifier 18–21 inscrits, réservations, slots, départage, clôture, primes et bilan, avec relecture de l’ancien format. |
| SEASON-06 Europe | Après 02, 03 et 05. Vérifier quotas, exclusivité, première saison, classement de transition, éditions neutres, retours et finales sur les créneaux du plan. |
| SEASON-07 Cycle et migration | Poser tôt le contrat de version validé en 01. Après 02–06 pour le branchement transactionnel. Tester démarrage, transition depuis ancienne saison, pilote, historique et podium préparé. |
| SEASON-08 Interfaces | Démarrer sur les DTO convenus en 04–07. Valider tableau, filtres, exemptions, historiques et accès clavier sur calendriers complets. |
| SEASON-09 Équilibrage et performances | Mesurer dès les premières intégrations. Après 07–08 pour la charge bout en bout et les choix économiques et sportifs distinctement validés. |
| SEASON-10 Validation globale et PR | Après les recettes précédentes. Activer le format complet quand calendrier, compétitions, cycle et interfaces sont cohérents. Vérifier les suites Windows/Linux, le build et les contrôles distants requis avant toute recommandation de fusion. |

Les tickets 02–06 peuvent être vérifiés via les tests dédiés et les interfaces internes. Garder l’entrée publique sur les formats déjà supportés jusqu’à l’intégration cohérente complète. La progression d’une journée sans rencontre utilisateur conditionne les classements, les créneaux neutres, la clôture et les prix. Elle doit être couverte avant l’activation du format impair.

## 11. Vérifications de l’audit

Consultation de l’historique Git, lecture du code, des migrations, des tests et de la documentation, comptage des deux exports CAT-09C et du pilote par un calcul Python en mémoire, vérification arithmétique des 100 plans. Les suites Maven et Angular, le build, les recettes navigateur, les mesures en base, le benchmark, SonarQube et les contrôles distants relèvent des tickets d’implémentation. Aucune campagne de calibration ni requête API-Football exécutée. Le rapport est l’unique fichier ajouté.
