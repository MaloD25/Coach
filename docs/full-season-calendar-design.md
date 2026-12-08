# SEASON-01 — Spécification des saisons complètes

**Statut.** Conception. Les règles indiquées comme validées viennent du ticket. Les recommandations détaillent leur mise en œuvre. Les décisions à confirmer sont regroupées en fin de document.

**Référence.** Branche `feature/full-season-calendar`, répertoire propre au début, audit SEASON-00 commité dans `383be1f`, fusion de la PR #52 dans `3e933b6`. La conception s’appuie sur Java 25/Spring Boot, Angular 21, PostgreSQL 17 et les migrations jusqu’à V37. [Audit](full-season-calendar-audit.md) · [Règles actuelles](business-rules.md) · [Validation du Ballon d’Or](ballon-or-validation.md)

## 1. Participants et portée du remplacement

**Validé.** Le club utilisateur prend la place d’un club réel prédéfini dans sa division. Le même ensemble d’inscrits participe au championnat et à la coupe nationale. Exclure ce club des qualifications et des nouvelles éditions européennes de cette carrière. Les quatre divisions étrangères conservent leurs listes complètes, y compris les quatre autres clubs désignés. Les anciennes éditions, les résultats, les snapshots, le catalogue et les joueurs accessibles dans les packs restent conservés.

| Division et clé catalogue vérifiée | Club validé | Nom exact à l’import | Clé stable du club |
| --- | --- | --- | --- |
| Ligue 1 · `api-football/61` | Le Mans FC | Le Mans | `api-football/1298` |
| Premier League · `wikidata/Q9448` | Coventry City | Coventry | `api-football/1346` |
| Bundesliga · `wikidata/Q82595` | SC Paderborn 07 | SC Paderborn 07 | `api-football/185` |
| Serie A · `api-football/135` | Frosinone Calcio | Frosinone | `api-football/512` |
| La Liga · `wikidata/Q324867` | Málaga CF | Malaga | `api-football/535` |

Les lignes ont été vérifiées dans les TSV CAT-09C locaux `clubs-pilot.tsv` et `leagues-pilot.tsv`. Les variantes visibles ci-dessus servent à la lecture humaine. Les cinq clés de club sont absentes du classement historique 2025–2026 embarqué. Aucun accès à PostgreSQL ni appel API-Football pendant cette conception. [Provenance du catalogue](catalog-final.md) · [Référence embarquée](../backend/src/main/resources/catalog/european-rankings-2025.tsv)

**Recommandation.** Centraliser division, taille et clé du club remplacé dans une politique de sélection nationale du paquet `calendar`. Résoudre une fois les couples source/ID en IDs internes et vérifier que le club désigné appartient bien à la division. Partager la sélection obtenue avec la coupe et l’allocation européenne. Conserver cette décision avec les inscrits de la nouvelle saison. Une absence, une clé ambiguë, une taille incorrecte ou un effectif indispensable inutilisable invalident la création complète avec un diagnostic exploitable et sans écriture partielle. L’opération actuelle reste rejouable après correction. Pour une saison complète, ni tirage de remplacement ni retour implicite au format réduit. [Sélection actuelle](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L169) · [Éligibilité](../backend/src/main/java/com/malo/coach/catalog/organization/RealClubRosterRepository.java#L20)

## 2. Championnat et coupe nationale

| Ligues | Équipes réelles + utilisateur | Journées | Matchs par journée | Matchs par club | Domicile / extérieur | Total |
| --- | --- | ---: | ---: | ---: | --- | ---: |
| Ligue 1, Bundesliga | 17 + 1 | 34 | 9 | 34 | 17 / 17 | 306 |
| Premier League, La Liga, Serie A | 19 + 1 | 38 | 10 | 38 | 19 / 19 | 380 |

**Validé.** Aller-retour complet sans exemption en championnat. Réutiliser la roue de `LeagueScheduleGenerator`. Le nombre attendu de matchs lors d’une journée est la moitié des inscrits à sa ligue, avec contrôle d’une apparition par équipe et d’une paire orientée par tour. La ligue historique à huit attend toujours quatre matchs. Le règlement rapide et le direct officialisent la journée avec les résultats adverses via le service existant et ses relevés. Le classement lit les inscrits et scores enregistrés, avec le départage actuel. La roue garantit les totaux domicile/extérieur. Mesurer les séries consécutives et valider tout changement d’orientation ou d’ordre, en préservant l’aller-retour. [Générateur](../backend/src/main/java/com/malo/coach/calendar/LeagueScheduleGenerator.java) · [Règlement de ligue](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java#L220) · [Classement](../backend/src/main/java/com/malo/coach/calendar/CareerCalendarRepository.java#L550)

| Participants | Exemptés préliminaire | Équipes du préliminaire | Préliminaire | Huitièmes | Quarts | Demies | Finale | Total |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 18 | 14 | 4 | 2 | 8 | 4 | 2 | 1 | 17 |
| 20 | 12 | 8 | 4 | 8 | 4 | 2 | 1 | 19 |

**Validé.** Un match par confrontation. En cas d’égalité, prolongations puis tirs au but si nécessaire. Les buts des prolongations font partie du score et des relevés. La séance reste distincte et désigne le qualifié. **Écart actuel.** La coupe nationale passe directement aux tirs au but, sans prolongation. Conserver ce fonctionnement pour les saisons historiques. Pour la coupe complète, réutiliser le déroulement du direct et la mécanique européenne de prolongation sur match unique, ainsi que le départage existant. Prévoir le même enchaînement en rapide, y compris pour un tour neutre. La contrainte SQL V34 sur les prolongations et le règlement en direct doivent évoluer de façon additive. Le lieu de la finale nationale et le choix de l’équipe qui reçoit restent à confirmer. [Coupe actuelle](../backend/src/main/java/com/malo/coach/calendar/NationalCupRoundService.java) · [Tirs au but](../backend/src/main/java/com/malo/coach/calendar/NationalCupMatchResolver.java) · [Prolongations européennes](../backend/src/main/java/com/malo/coach/calendar/EuropeanMatchRules.java) · [V34](../backend/src/main/resources/db/migration/V34__play_career_european_competitions.sql#L16)

**Validé.** Les 12 ou 14 premiers du classement officiel précédent sont exempts, selon la taille de l’édition. Le club utilisateur occupe sa place officielle comme toute équipe. **Recommandation à confirmer.** À inscription identique, filtrer le classement officiel sur les équipes présentes puis retenir les premiers. Préparer un tableau de 16 positions avec les exemptés et les vainqueurs du préliminaire. Mélanger séparément les équipes du préliminaire et les positions du tableau principal avec une graine contrôlable. Conserver le tirage et le lien entre les branches. Chaque futur tour prend les vainqueurs de branches adjacentes, sans nouveau tirage. Les exemptions ne produisent ni match, ni score, ni relevé. [Tirage actuel](../backend/src/main/java/com/malo/coach/calendar/NationalCupDraw.java) · [Contrainte historique 4/2/1](../backend/src/main/resources/db/migration/V18__store_national_cup_results.sql#L6)

### Premier tableau complet et données manquantes

| Situation | Politique d’exemptions proposée, à confirmer |
| --- | --- |
| Nouvelle carrière | Trier les inscrits réels présents dans la référence 2025–2026 par leur rang embarqué. Placer ensuite les inscrits réels absents de cette référence, dans un ordre technique stable par clé catalogue. Placer l’utilisateur en dernier pour ce tirage uniquement. |
| Dernière saison réduite réelle | Trier d’abord les inscrits ayant un rang officiel dans cette saison, y compris l’utilisateur, en conservant leur ordre. Compléter avec les entrants classés dans la référence embarquée, puis avec les autres entrants par clé stable. Écarter le remplacé avant de compter les exemptions. |
| Carrière pilote fictive ou absence de tout classement exploitable | Appliquer la politique du premier tableau. Aucun adversaire fictif n’est rapproché d’un club réel. |
| Saison complète avec changement d’inscrits autorisé | Donner la priorité aux inscrits ayant un rang officiel, puis appliquer le complément ci-dessus. Refuser toute incohérence d’unicité ou de concurrence lors du calcul. |

L’ordre de seeding est une donnée de tirage, avec provenance, distincte du classement sportif. Le recoupement entre le catalogue CAT-09C et la référence embarquée trouve 16 clubs classés en Ligue 1, 15 en Bundesliga et 17 dans chacun des trois championnats à 20. Sur cet export, les 12 ou 14 exemptions d’une première saison sont donc couvertes par les seuls rangs embarqués. Le dernier niveau de départage sert de repli explicite pour des données futures ou partielles. Les délais et la politique d’échec en cas de référence indisponible sont à confirmer. Un classement déclaré officiel mais incohérent doit déclencher un diagnostic. [Classement filtré actuel](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueRankings.java#L58)

## 3. Europe et transition historique

**Validé.** C1 à 24 clubs, six journées, seize qualifiés. C3 à 16 clubs, élimination directe dès les huitièmes. Pour les deux, huitièmes, quarts et demies en aller-retour et finale sur un match. Le club utilisateur est qualifié selon son rang officiel en saison précédente (1–4 C1, 5–7 C3). La division nationale fournit quatre places C1 et trois C3. Chaque division étrangère fournit cinq places C1 et trois C3, et une division étrangère tirée au sort reçoit une quatrième place C3. Préserver le choix européen existant en première saison d’une nouvelle carrière. Le club utilisateur réserve au plus une place et utilise son identité propre. Les éditions peuvent être entièrement neutres, indépendamment du choix ou de la qualification de l’utilisateur. [EuropeanQualification](../backend/src/main/java/com/malo/coach/calendar/EuropeanQualification.java) · [Tirage C1](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueDrawService.java) · [Tableaux](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueKnockout.java)

**Recommandation.** Avant l’allocation, filtrer la liste nationale sur les inscrits réels du format complet et retirer le remplacé. Vérifier son absence à l’écriture des nouvelles équipes européennes et garantir qu’aucun club n’appartient simultanément à la C1 et la C3. En première saison, utiliser la référence historique filtrée pour les clubs réels. En régime courant, utiliser exclusivement les classements officiels de la saison terminée. Les quatre références étrangères viennent des éditions étrangères intégrales, simulées à partir de leurs inscrits et snapshots de carrière. Les activations séparées gardent leur fonctionnement actuel.

**Transition Europe proposée, à confirmer.** Figer d’abord le droit utilisateur à partir de son rang officiel réel de la saison réduite. Garder l’ordre des adversaires réels classés encore admissibles, puis compléter si un quota reste impossible avec les inscrits réels éligibles de la référence embarquée, dans leur ordre et sans doublons. L’allocation C1 précède la C3 et la place utilisateur reste réservée. Si une équipe exclue figurait parmi les qualifiables, la suivante éligible prend la place dans le flux. Exemple, un utilisateur huitième et un remplacé parmi les sept adversaires classés laissent six clubs réels pour sept places. Les six gardent leur ordre et la première référence historique admissible restante complète la C3. Source du repêchage persistée sur l’édition future. Aucun classement ancien n’est réécrit. Si la référence demeure insuffisante, la transaction échoue avec le quota et la division concernés. Une équipe déjà inscrite dans une ancienne édition conserve celle-ci. [Références antérieures et allocation](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeagueCalendarService.java#L186)

**Transition de carrière validée.** Toute saison créée garde sa version, ses équipes, ses dates, ses résultats, son format de coupe, ses droits sportifs, ses statistiques et ses récompenses. À la prochaine ouverture, créer automatiquement une saison complète, réutiliser les snapshots valides des adversaires réels connus et créer les manquants sous verrou. Le club, ses joueurs, ses packs, son solde, ses supporters, son stade, ses maillots, ses trophées et ses archives conservent leur identité. Le podium préparé et sa publication gardent leur mécanisme de relecture, sans nouveau calcul. Pour une saison V16 sans coupe, proposer la clôture selon les compétitions effectivement inscrites. Une coupe existante sans finale officielle reste bloquante.

**Pilotes fictifs, recommandation à confirmer.** Sur un environnement disposant du catalogue complet, créer aussi automatiquement la saison complète suivante. Employer les références embarquées pour les places réelles lors de cette première édition et proposer aucune qualification utilisateur héritée d’un classement fictif. Préserver le titre pilote et les récompenses déjà calculées. Si le catalogue complet manque, signaler le prérequis sans réinitialiser la carrière ni écrire une saison partielle. [Transition actuelle](../backend/src/main/java/com/malo/coach/calendar/CareerSeasonService.java#L94) · [V32 snapshots](../backend/src/main/resources/db/migration/V32__create_career_opponent_rosters.sql) · [V37 podium](../backend/src/main/resources/db/migration/V37__snapshot_ballon_or_podium.sql)

## 4. Grille sportive et faisabilité

**Validé.** Semaine du lundi au dimanche, début officiel à mi-août, fin au plus tard le 31 mai. Trois jours calendaires signifie une différence d’au moins trois entre deux dates locales, quelle que soit l’heure. Les dates comprennent tous les clubs des compétitions concernées. Les semaines de coupe nationale sont exemptes de C1 et de C3. Les tours et manches restent chronologiques et leurs dates sont réservées avant l’ouverture. Les dates publiées restent officielles. Trois finales sur des dates distinctes en mai, si possible après la ligue.

**Recommandation vérifiée.** Fixer l’ouverture au 15 août et utiliser comme S1 la semaine civile du premier samedi à partir du 15 août. Selon l’année, le premier match tombe du 15 au 21 août. Réserver les mêmes dates de ligue pour chaque division de même taille, y compris les quatre championnats étrangers. Les lignes ci-dessous s’appliquent aux compétitions activées, indépendamment de la présence du club utilisateur.

| Bloc | Règle de placement |
| --- | --- |
| Ligue, base commune | Samedis S1 à S38. Repos complet S20–S21. Passer au dimanche en S23, 25, 28, 30, 34, 36 pour respecter le repos après le jeudi C3. |
| Ligue, 18 équipes | Supprimer également les dates S12 et S17. 34 journées de week-end. |
| Ligue, 20 équipes | Ajouter les mercredis S4 et S26. 36 journées de week-end et 2 en semaine. |
| Coupe nationale | Mercredis S5, 11, 22, 32, puis finale. |
| C1 phase de ligue | Mercredis S6, 8, 10, 13, 16, 19. |
| C1 élimination | Mercredis S23/S25, S28/S30 et S34/S36, puis finale. |
| C3 élimination | Jeudis des mêmes semaines, puis finale. |
| Finales | Finale C1 le dernier mercredi de mai, C3 six jours avant le jeudi précédent, coupe quatorze jours avant la C1, un mercredi. |
| Réserve | Semaines libres ou créneaux en semaine exploitables lors de la construction, sous réserve de revalidation intégrale. Une politique de report après publication relève d’une décision distincte. |

La base conserve deux semaines de trêve et laisse la dernière journée de ligue début mai. La finale nationale précède les deux finales européennes et tombe sur une autre semaine. Ce choix ménage le repos et une marge de dates, avec un intervalle sans ligue avant les finales. À 20 équipes, deux journées en semaine permettent de garantir cet ordre des finales sur toutes les configurations annuelles vérifiées.

### Exemples complets 2026–2027

Les dates de chaque colonne constituent les journées successives, communes à la division utilisateur et aux divisions étrangères de même taille. Les dates d’août à décembre sont en 2026, celles de janvier à mai en 2027.

| Mois | Ligue à 18 | Ligue à 20 | Coupe nationale | C1 | C3 |
| --- | --- | --- | --- | --- | --- |
| Août | 15, 22, 29 | 15, 22, 29 | — | — | — |
| Septembre | 5, 12, 19, 26 | 2, 5, 12, 19, 26 | 9 préliminaire | 16 J1, 30 J2 | — |
| Octobre | 3, 10, 17, 24 | 3, 10, 17, 24, 31 | 21 huitièmes | 14 J3 | — |
| Novembre | 7, 14, 21, 28 | 7, 14, 21, 28 | — | 4 J4, 25 J5 | — |
| Décembre | 12, 19 | 5, 12, 19 | — | 16 J6 | — |
| Janvier | 9, 17, 23, 31 | 9, 17, 23, 31 | 6 quarts | 13 et 27 huitièmes | 14 et 28 huitièmes |
| Février | 6, 13, 21, 27 | 3, 6, 13, 21, 27 | — | 17 quart aller | 18 quart aller |
| Mars | 7, 13, 20, 27 | 7, 13, 20, 27 | 17 demies | 3 quart retour, 31 demie aller | 4 quart retour |
| Avril | 4, 10, 18, 24 | 4, 10, 18, 24 | — | 14 demie retour | 1 et 15 demies |
| Mai | 1 | 1 | 12 finale | 26 finale | 20 finale |

### Démonstration et limites

Un club peut apparaître une fois au plus dans chaque journée de ligue ou de coupe et une fois par créneau européen. L’exclusivité C1/C3 est validée à l’inscription. Un club national peut cumuler toutes les dates de ligue, les cinq dates nationales et toutes celles de l’une des deux éditions européennes. Un club étranger cumule sa propre ligue et l’une des éditions européennes. Ces ensembles majorent toute affectation réelle de confrontations. Tout sous-ensemble conserve les écarts et l’unicité. Ce raisonnement inclut les équipes adverses, les parcours sans l’utilisateur et les finalistes encore inconnus.

Un calcul indépendant en mémoire a vérifié ces ensembles sur les départs 2026–2425, cycle grégorien de 400 ans, soit **800 grilles de ligue et 3 200 parcours majorants** (18 ou 20, national ou étranger, C1 ou C3). Le contrôle porte sur les nombres de journées, les bornes, le minimum de trois jours sur chaque paire de dates successives, les semaines coupe/Europe, les finales distinctes en mai après la ligue et l’ordre des listes de phases. Les créneaux restent valides avec les variations de jours de semaine et les années bissextiles, y compris la règle des siècles. Une première tentative finissant en S39 échouait certaines années, avec une finale nationale trop proche ou antérieure à la fin de la ligue. La grille retenue termine en S38.

| Saison | Première journée | Dernière journée | Finales coupe / C3 / C1 |
| --- | --- | --- | --- |
| 2026–2027 | 15 août | 1er mai | 12 / 20 / 26 mai |
| 2027–2028 | 21 août | 6 mai | 17 / 25 / 31 mai |
| 2031–2032 | 16 août | 1er mai | 12 / 20 / 26 mai |
| 2039–2040 | 20 août | 5 mai | 16 / 24 / 30 mai |

Le parcours maximal réel est de 52 matchs à 18 ou 56 à 20 en jouant le préliminaire, la finale nationale et toute la C1. En C3, 46 ou 50 matchs. Une exemption en coupe retire un match. Exemple contraignant pour un finaliste C3 à 20 en 2026–2027, jeudi 28 janvier, dimanche 31 janvier, mercredi 3 février et samedi 6 février. Chaque intervalle vaut trois jours. Le contrôle porte sur les dates et les formats connus. Les séries domicile/extérieur et l’exécution des chaînes de règlement doivent être vérifiées sur l’application. [Point de départ SEASON-00](full-season-calendar-audit.md#6-calendrier-global-et-faisabilité-préliminaire)

## 5. Architecture et avancement

| Responsabilité | Proposition et réutilisation |
| --- | --- |
| Sélection et formats | Politique nationale centralisée. Description par version des compétitions, tailles, phases et manches. `CareerSeasonService` orchestre la création et la transition sous verrou. |
| Confrontations | `LeagueScheduleGenerator` pour la roue, `NationalCupDraw` et `NationalCupRoundService` pour les branches de coupe, tirages et tableaux C1/C3 existants. |
| Planification et validation | Java pur, dates locales, ordre stable, entrée composée des formats et de l’année. Résultat indexé par division ou compétition, phase, manche et tour. Valider séparément bornes, dates, ordre, exclusivité et repos pour tous les ensembles possibles. Une tentative invalide produit un diagnostic avant commit. |
| Qualifications | `EuropeanQualification`, `ChampionsLeagueRankings` et `ChampionsLeagueCalendarService` gardent l’allocation et utilisent les inscrits, la provenance des rangs et le filtre national partagé. |
| Persistance | Réutiliser les équipes, résultats et snapshots existants. Étendre le principe des créneaux européens aux besoins de la coupe et des ligues. Les repositories exécutent les écritures et les lectures groupées. |
| Avancement | Un service de progression ordonne les événements par date et délègue aux services de règlement existants. Les commandes authentifiées qui font avancer le jeu portent la transaction. Les lectures restent sans effet. |
| Historique | La version portée par chaque saison décide des règles de progression, libellés, prolongations et critères de clôture. Les vues historiques lisent les valeurs persistées. |

**Avancement proposé.** Au démarrage, après chaque règlement et lors d’une commande explicite de fin de parcours, examiner la plus ancienne obligation sportive. Cette obligation peut être une journée neutre, un match utilisateur ou un créneau réservé encore susceptible de produire un match utilisateur. Traiter les prérequis, matérialiser les tours connus, enregistrer les résultats neutres dus dans l’ordre des dates, puis s’arrêter au premier match utilisateur. Pour une même date, traiter les groupes disjoints dans un ordre stable, sous transaction. Un match utilisateur est jouable si ses prédécesseurs sont officiels et qu’il correspond à la première obligation utilisateur. Après sa validation, avancer jusqu’au prochain arrêt. Une absence de match matérialisé ne permet de conclure à l’élimination que si le tableau officiel le prouve. Si le joueur est éliminé, continuer la coupe et les deux éditions européennes. Après le dernier match utilisateur, la commande de progression peut terminer les tours neutres jusqu’aux finales. Une édition déjà clôturée reste en lecture seule.

Pour les divisions étrangères, réutiliser les équipes et compositions préparées par division et régler leurs journées par date à mesure que le curseur avance. Le moteur étranger actuel simule une édition complète en bloc à la transition. Extraire ou adapter son travail par journée avant de publier des classements étrangers à la date sportive, et vérifier la couverture complète à la clôture. Éviter un nouveau calcul de onze pour chaque rencontre. Les préparations de podium et transitions historiques conservent les mécanismes de relecture existants. Le calendrier sportif avance par commande de jeu. Le temps réel reste la référence de la recharge des packs. [Avancement actuel](../backend/src/main/java/com/malo/coach/calendar/ChampionsLeaguePlayService.java#L63) · [Simulateur étranger](../backend/src/main/java/com/malo/coach/calendar/CareerForeignLeagueSimulator.java)

**Clôture.** Vérifier les résultats officiels de toutes les journées attendues, tous les slots matérialisables et les finales des compétitions actives. Distinguer une compétition absente d’un tour futur encore sans équipes. Enregistrer résultat, départage, relevés, trophée, primes et article conformément aux transactions actuelles. Éviter les simulations multiples en relisant les résultats existants sous le verrou du club. Un rejeu sur des résultats identiques rapporte l’état officiel. Un conflit de score échoue et préserve l’historique. Une commande de transition devrait vérifier l’identifiant de la saison attendue pour éviter qu’un nouvel envoi tardif ne fasse avancer une deuxième saison.

### Persistance à prévoir

- Version de format sportif explicite sur la saison, avec interprétation historique des anciennes lignes et date de fin pour les saisons complètes. Persister le choix d’inscription nationale et les références de qualification utilisées pour une édition. La saison précédente garde ses classements officiels.
- Réservations immuables par saison, compétition ou division, phase, tour et manche. Réutiliser `career_european_matchdays` pour l’Europe. Pour la coupe, enregistrer aussi les positions et sources des places du tableau (équipe exempte ou vainqueur d’un slot). Les rencontres matérialisées pointent vers des équipes de la même saison et la date réservée. Les ligues étrangères peuvent réutiliser les mêmes dates réservées par taille tout en gardant leurs propres inscriptions et résultats.
- Préserver V16/V18/V32–V37. De futures migrations additives doivent préserver les protections par version, notamment la coupe historique 4/2/1 et les conditions sur les prolongations, et garantir une clé unique par slot et un contrôle des limites du format. Interdire en amont toute double affectation club/date. Une table supplémentaire de progression n’est utile que si la progression ne peut être déduite efficacement des créneaux et résultats. Mesurer avant d’ajouter des index.
- Initialisation et transition en transaction sous verrou du club. Les filtres serveur lient toujours club, saison et compétition, y compris pour les vues historiques. Limiter les tailles avant génération et garder les requêtes paramétrées. L’autorisation ne dépend jamais du frontend. [V16](../backend/src/main/resources/db/migration/V16__create_career_calendar.sql) · [V33](../backend/src/main/resources/db/migration/V33__plan_career_european_competitions.sql) · [Règlement et verrou](../backend/src/main/java/com/malo/coach/calendar/CareerMatchSimulationService.java#L83)

## 6. Impacts et mesures SEASON-09

Conserver initialement la formule A2, les minima d’éligibilité, les primes actuelles et les barèmes de supporters. Le championnat passe de 14 à 34 ou 38 matchs par club. Les buteurs peuvent accumuler davantage de buts, avec plus de joueurs admissibles au Ballon d’Or et davantage de saturation de ses seuils. Préserver la provenance des relevés incomplets, les parcours du podium selon la version sportive et les anciennes récompenses. Adapter les vues du bilan, trophées et journal aux phases préliminaire et huitièmes. Les déclencheurs des récompenses de championnat restent la clôture du mois ou de la ligue concernée. Le bilan global attend toutes les compétitions actives. Les prolongations alimentent les minutes et buts ordinaires. Les tirs de la séance restent séparés.

À 18 et 20 équipes, un joueur compte 20 ou 24 matchs de ligue supplémentaires. À 25 Moskitos et 150 supporters de base par victoire de ligue, un maximum théorique de victoires supplémentaire représente 500 ou 600 Moskitos et 3 000 ou 3 600 supporters de base, hors primes et bonus adversaire. Une saison intégrale avec les deux éditions européennes comporte environ 1 899 ou 1 901 rencontres et 42 000 relevés sur l’hypothèse de 22 par match. La charge étrangère, aujourd’hui largement concentrée à la transition, serait répartie sur les commandes de progression. [Volumes et barèmes](full-season-calendar-audit.md#8-ballon-dor-économie-et-volumes) · [Recette PERF et mesures historiques](player-performance-awards-validation.md#mesures)

| Domaine | Mesures à recueillir |
| --- | --- |
| Ballon d’Or et buteurs | Couverture, admissibilité par poste et compétition, plafonnement de la composante offensive, distribution des buts et des minutes, diversité des podiums, impact des prolongations et de la participation à l’Europe. Comparer à l’A2 inchangée. |
| Récompenses et journal | Distinctions par mois, par édition et par équipe, cas de clôture de mois à plusieurs journées, volume d’articles et lisibilité des parcours de coupe. |
| Économie et progression | Revenus et supporters par match, saison et heure de jeu, part des primes, délai d’accès à chaque niveau de stade et aux articles payants. Examiner les carrières faibles et fortes. |
| Technique | Latence et percentiles des commandes de progression et de transition, contention du verrou, répétition des calculs de composition, plans et nombres de requêtes, débit d’insertions, volume DB/API, mémoire, charge concurrente et rendu du calendrier. Comparer sur une copie de validation. |

## 7. Plan de tests et qualité

| Niveau | Scénarios et résultats attendus |
| --- | --- |
| Catalogue et sélection | Cinq divisions et cinq clés exactes, 17/19 réels et un club utilisateur distinct, quatre divisions étrangères intactes, aucun changement des données du catalogue ou des packs. Clé absente, mal rattachée, dupliquée ou effectif incomplet échouent atomiquement. Tester deux carrières simultanées aux remplacements distincts. |
| Générateurs | Site domicile/extérieur inversé, paire unique par manche, taille et total exacts, une apparition par journée. Vérifier 8, 18 et 20 équipes et les séries domicile/extérieur selon différents ordres d’IDs. Coupe 2/4 préliminaires puis 8/4/2/1, exemptions exactes par rang, provenance et stabilité des replis. Tester plusieurs graines fixes documentées. |
| Planificateur | Plusieurs années et bornes, bissextiles et siècles, début d’août avec différents jours, calendriers de 34/38 dates, finalistes nationaux et européens, adversaires étrangers, trois jours calendaires, limites inclusives, semaines lundi–dimanche, tours et manches ordonnés. Tester les rejets et la conservation des réservations après relecture. |
| Rapide, direct et progression | Journée à 4/9/10, prolongations seulement à égalité dans la coupe complète, puis tirs au but si nécessaire, en rapide/direct/neutre. Buts, minutes et couverture justes. Exemption et élimination précoce ou tardive, édition sans utilisateur, tours inconnus qui se matérialisent, dernier match utilisateur avant les finales, ordre chrono des résultats et périodes de récompense. |
| Qualification | Choix initial, rangs limites 4/5 et 7/8, C1 seule et C3 seule selon la configuration existante, répartition de la place supplémentaire, références étrangères intégrales, absence du remplacé jusque dans les écritures, droits utilisateur maintenus, repêchage de transition et référence insuffisante. |
| Transition et historique | Saison réduite en cours, ancienne saison sans coupe, pilote fictif et catalogue incomplet, exclusion d’un adversaire ancien, préservation des snapshots et des résultats, saison suivante complète. Les podiums préparés relus et les primes publiées une seule fois. Simuler l’échec après insertion de participants ou scores, rollback intégral, répétition des commandes, conflit de score et transition concurrente. |
| Contrats et interface | Tests HTTP d’un autre propriétaire pour calendrier, bilan, match et transition. Compatibilité des anciens DTO et des résultats de coupe. Angular, tableaux et focus au clavier, défilement, états vides et partiels, tours non matérialisés, libellés historiques, noms longs et tailles d’écran. |

Les tests de plan et tirage utilisent des dates et graines injectées. Dans les tests d’intégration, vérifier la concurrence et les transactions sur PostgreSQL, et comparer Windows et Linux sans masquer les échecs intermittents. Les validations de sécurité, de maintenabilité et d’analyse statique commencent dans chaque ticket qui change les sources. Contrôler notamment les N+1, la complexité du service d’avancement, les logs de diagnostics et l’isolation serveur. L’activation globale exige les suites Maven et Angular, un build, la recette navigateur et des contrôles GitHub Actions et SonarQube vérifiés sur la future PR.

## 8. Ordre et acceptation des tickets

Préparer les contrats indépendants de sélection, de formats et de dates en premier. Garder les entrées publiques historiques tant que le nouveau chemin complet ne dispose pas des générateurs, de la progression, de la persistance, des règles de transition et des interfaces associées. Les composants peuvent être exercés par tests via leurs appels normaux avant l’activation.

| Ticket | Objectif, périmètre et classes | Dépendances | Tests et critères d’acceptation | Risque principal |
| --- | --- | --- | --- | --- |
| SEASON-02 | Résoudre la politique nationale dans `calendar`. Réutiliser `RealClubRosterRepository` et les snapshots. Préparer l’inscription nationale et les quatre divisions étrangères. | SEASON-01, clés stables. | Cinq listes exactes, filtre propre à la carrière, catalogue intact, diagnostic des données manquantes. | Divergence entre exports et base déployée. |
| SEASON-05 | Construire la grille Java pure et son validateur. Définir les contrats de réservation compatibles avec `CareerCalendarRepository` et le repository européen. | Formats de SEASON-01. En parallèle de 02. | Deux tailles, cycle grégorien, parcours majorants, refus des entrées invalides, dates immuables après persistance. | Collision introduite par une date hors grille ou un club inscrit dans deux éditions. |
| SEASON-03 | Générer et régler les journées de ligue, y compris les dates des quatre divisions étrangères. `LeagueScheduleGenerator`, `CareerMatchSimulationService`, `CareerForeignLeagueSimulator`, `CareerCalendarRepository`. | 02 et contrat de dates de 05. | 306/380 fixtures, 9/10 par tour, règlement atomique avec relevés, voie historique à quatre. | Charge supplémentaire par commande et recalcul des onze. |
| SEASON-04 | Couvrir tableau, phases et prolongations. `NationalCupDraw`, `NationalCupRoundService`, `NationalCupMatchResolver`, `LiveMatchSessionService` et repositories. | Règles d’exemption confirmées, 02 et 05. | Exemptions et tirage exacts, 17/19 matchs, départage complet, compatibilité du format ancien. | Contraintes historiques V18/V34, divergence rapide/direct. |
| SEASON-06 | Adapter les références et l’allocation aux inscrits. `EuropeanQualification`, `ChampionsLeagueRankings`, `ChampionsLeagueCalendarService`, `ChampionsLeaguePlayService`. | 02, 03 et 05, repêchage confirmé. | Quotas inchangés, exclusion vérifiée même en transition, éditions neutres et tours sur réservations. | Classement de reprise insuffisant, doublon d’inscrit. |
| SEASON-07 | Versionner, raccorder la progression et effectuer la transition atomique. `CareerSeasonService`, repositories et services d’avancement, `CareerAwardService`. Poser le contrat de version dès 03–05. | 02–06 pour raccorder, règles pilote et V16 validées. | Clôture de l’ancien format, démarrage automatique du nouveau, aucun score ou podium réécrit, isolation, reprise et rollback testés. | Clôture prématurée, blocage ou duplication sous concurrence. |
| SEASON-08 | Rendre phases, tableau et historique lisibles dans le calendrier Angular, le bilan et le journal. Adapter les DTO des services de bilan et du podium. | Contrats 04–07 stabilisés. | Toutes les phases et états, navigation clavier et compatibilité historique validées. | Payload trop volumineux et perte de focus des tableaux. |
| SEASON-09 | Mesurer application, économie et A2 sur saisons complètes. Examiner les agrégations et index des repositories. | Mesures initiales dès 03, comparaison bout en bout après 07–08. | Résultats mesurés et reproductibles, propositions de réglage séparées et justifiées. | Conclusions fondées sur un échantillon ou une couverture insuffisants. |
| SEASON-10 | Recette, validation globale et PR après autorisation. Activer le parcours complet uniquement au terme de l’intégration. | 02–09, décisions prises et déploiement du catalogue vérifié. | Parcours end-to-end, historique, suites, build, recette Windows/Linux et vérifications distantes. | Activation d’une saison impossible à jouer ou à clôturer. |

## 9. Derniers arbitrages et vérifications

**À confirmer avant les tickets concernés.**

1. Exemptions de première saison et de transition. Confirmer l’utilisation de la référence embarquée, la priorité aux rangs officiels disponibles en transition, l’utilisateur dernier dans le seul ordre de première coupe, et le départage stable des nouveaux inscrits sans rang.
2. Repêchage européen. Confirmer la priorité aux droits issus du dernier classement réduit, puis la référence embarquée pour compléter les places sans le club remplacé. Confirmer l’absence de droit européen hérité d’une ligue fictive.
3. Coupe nationale. Valider le tirage proposé, la désignation du recevant et le lieu de la finale. Le passage par les prolongations pour les nouvelles coupes est déjà validé.
4. Clôture V16 sans coupe, comportement lorsqu’un environnement est dépourvu de catalogue complet et stratégie de report après publication. Accepter le compromis de fin de ligue début mai pour que les trois finales suivent.
5. Validation opérationnelle. Confirmer la disponibilité du catalogue complet dans les environnements cibles et les règles de diffusion avant activation.

**Premier ticket recommandé.** SEASON-02, pour vérifier la résolution des cinq clés sur un catalogue de validation et produire la sélection réutilisable par la ligue, la coupe et l’Europe. Il peut avancer sans ouvrir les nouvelles saisons. Développer SEASON-05 en parallèle ou immédiatement ensuite, avant de rattacher les compétitions au calendrier.

**Vérifications effectuées.** État Git et historique, lecture de l’audit et des sources concernées, vérification locale des cinq clés et de la couverture de la référence historique, calcul indépendant des dates en mémoire. Aucun script pérenne, migration, changement de code ni modification de données. Les tests applicatifs, le build et l’analyse SonarQube relèvent des tickets de mise en œuvre.

## 10. SEASON-02 — Sélection disponible pour l’intégration future

Le service interne [FullSeasonParticipants](../backend/src/main/java/com/malo/coach/calendar/FullSeasonParticipants.java) centralise les clés dans sa définition des cinq divisions. À partir du pays de la carrière, il résout les cinq divisions catalogue, vérifie leurs tailles, la présence et le rattachement de chaque club désigné, puis retire uniquement celui de la division nationale. Le résultat immuable contient les adversaires nationaux, le participant utilisateur sans identifiant de club réel et les listes de clubs réels par division. Les futures ligue et coupe partagent les participants nationaux, les éditions étrangères utilisent les quatre autres listes et les qualifications européennes utilisent la liste d’éligibilité par division avant d’appliquer leurs quotas.

Trois lectures groupées réutilisent les repositories existants pour les divisions, les clubs et leurs effectifs. La transaction de lecture utilise une vue cohérente du catalogue. Le critère d’effectif jouable reste un gardien naturel et dix joueurs de champ. Pour chaque carrière, le contrôle porte sur les 95 adversaires et laisse intact l’effectif du club exclu. Ce même club doit satisfaire au critère lorsqu’il est présent dans une autre carrière. Une clé manquante ou ambiguë, un effectif invalide ou un volume incorrect déclenche une erreur métier explicite sans substitut fictif. La sélection est implémentée et couverte par les tests du composant. Elle n’est pas raccordée aux saisons jouables et n’écrit ni équipe de saison ni snapshot.

## 11. SEASON-03 — Génération et règlement des journées de ligue

Le générateur circulaire existant couvre les ligues de 8, 18 et 20 équipes. Pour N équipes paires, il produit 2(N−1) journées de N/2 rencontres. Les confrontations retour inversent les terrains et les mêmes entrées produisent le même calendrier. Le point d’entrée avec exemptions reste disponible pour la simulation étrangère.

Le règlement national tire désormais le nombre attendu de rencontres des participants enregistrés dans le calendrier de la compétition. Le schéma actuel identifie ces participants par l’union des équipes domicile et extérieur de toutes les rencontres de ligue de la saison. Une équipe inscrite uniquement dans une autre compétition reste hors du calcul. Avant de simuler, le service vérifie que la journée contient chaque participant une fois, que le match utilisateur correspond à la demande et qu’aucun des matchs du tour n’est déjà officiel. Le prochain match et l’appartenance de la saison au club restent vérifiés sous le verrou existant.

La simulation réutilise le chargement groupé des snapshots et les compositions adverses. Les scores restent soumis à une mise à jour conditionnelle par rencontre, et les relevés utilisent une lecture groupée des matchs et l’insertion groupée des lignes par match. Le direct conserve son score et ses propres relevés, pendant que les autres rencontres suivent le règlement rapide. Scores, couverture, relevés et effets associés partagent la transaction. Un rejeu retourne le score officiel. Les effets économiques et de supporters restent attachés au match utilisateur ou à son titre.

La validation ajoute une lecture bornée par saison et compétition, sur au plus 380 rencontres de validation. Les colonnes de compétition et tour figurent en tête de la contrainte d’unicité existante sur les confrontations. Le nombre d’écritures de score par journée passe de 4 à 9 ou 10 dans les scénarios complets et les relevés rapides représentent 22 titulaires par rencontre entièrement couverte. Aucun changement de schéma ni seuil de latence en CI. Les vérifications PostgreSQL exercent les deux tailles par le règlement rapide et le direct, ainsi que l’isolation, les demandes simultanées, le rollback et la clôture du championnat indépendamment de la saison.

Les saisons à 18 et 20 sont construites uniquement dans les fixtures à partir de la sélection du catalogue, des snapshots existants et du générateur de ligue. Les dates hebdomadaires de ces tests servent au règlement en ordre chronologique. Les carrières jouables continuent d’être créées au format historique. Le futur planificateur fournira les dates officielles et la transition décidera du format à créer. La coupe et les compétitions européennes conservent leurs mécanismes actuels.

## 12. SEASON-04 — Coupe complète hors activation publique

Le modèle `NationalCupFormat` associe la phase au numéro du tour dans chaque format. La coupe historique conserve ses quarts, ses demi-finales, sa finale et son passage direct aux tirs au but. Les coupes complètes à 18 et 20 ajoutent un préliminaire et les huitièmes, pour 17 et 19 rencontres. La finale y correspond au cinquième tour. Le bilan, le journal, le palmarès et les parcours du Ballon d’Or lisent cette distinction. Les barèmes et la formule du Ballon d’Or restent ceux en vigueur.

L’initialisation interne reprend les inscrits persistés du championnat de la même saison. Le classement de référence est fourni par l’appelant et doit être une permutation complète de ces inscrits. Les 14 ou 12 premiers reçoivent une exemption selon le format. Le tirage mélange les non-exemptés, puis les places des huitièmes (exempté ou vainqueur d’un préliminaire). Les dates et les places sont enregistrées avant la première simulation. Les vainqueurs des branches adjacentes se rencontrent aux tours suivants. L’affectation des exemptions de première saison et de transition reste à confirmer selon les règles de la section 2. Pour les entrants sans rang, le départage technique par clé catalogue envisagé reste une règle de tirage distincte des classements historiques.

La migration V38 ajoute le marqueur de format, les réservations et les places du tableau. Les nouvelles rencontres doivent respecter la réservation du tour et les limites de ses emplacements. L’ancien format conserve ses contraintes de slots et de score. La migration permet de stocker séparément les buts des prolongations pour les nouvelles coupes, tout en les intégrant au score de la rencontre. En rapide, la coupe complète partage la règle européenne de simulation en deux périodes de quinze minutes. En direct, le moteur prolonge une égalité réglementaire et reprend la partie à la minute sauvegardée. La séance est distincte des buts et des relevés individuels. La finale nationale complète conserve l’avantage domicile dans ce ticket. Le terrain neutre peut réutiliser le paramètre de simulation et le traitement du direct existants pour l’Europe après validation.

Sous le verrou du club, un tour neutre peut être réglé par une commande interne après sa matérialisation. Un tour avec l’utilisateur exige son propre match. Scores, relevés et matérialisation du tour suivant partagent la transaction. Un rejeu lit le résultat officiel ou constate le tour déjà réglé. Aucun trophée n’est attribué tant que la finale n’est pas officiellement jouée. Les rencontres neutres ne déclenchent pas de versement pour le club utilisateur.

SEASON-05 devra fournir les cinq créneaux réservés. L’avancement global devra appeler le règlement neutre selon sa date sportive, y compris si le joueur est exempté ou éliminé. Les états du tableau, les libellés des tours et les parcours supplémentaires dans le bilan restent à présenter côté Angular lors de l’intégration. La création publique continue d’initialiser les saisons historiques à huit équipes.

## 13. SEASON-05 — Planificateur global et validation

`SeasonCalendarFormat` décrit les créneaux par compétition. Il réutilise les phases de `NationalCupFormat` et garde la numérotation européenne persistée, C1 de 1 à 13 et C3 de 7 à 13. Chaque créneau du `SeasonCalendarPlan` porte une compétition, une phase, un numéro de journée ou de tour, une manche et une date. Les listes sont immuables. L’année de départ est explicite et bornée de 1 à 9998 pour que les deux années de la saison tiennent sur quatre chiffres. Les dates sont des `LocalDate`. Le calcul est indépendant de l’horloge et du fuseau de la machine.

`SeasonCalendarPlanner` applique la grille de la section 4. Le championnat se joue surtout le week-end, la C1 le mercredi et la C3 le jeudi. Deux semaines sans match sont prévues et les ligues à 20 ont deux journées en semaine. Les trois finales suivent la dernière journée de ligue. `SeasonCalendarValidator` vérifie les identités, les phases, les manches, les effectifs de créneaux, la chronologie, les bornes, la séparation des semaines du lundi au dimanche, les finales distinctes en mai et le repos de trois jours. Il n’utilise aucun des numéros de semaine de la grille. Il accepte donc d’autres dates qui satisfont le même contrat.

La campagne Java parcourt 2026 à 2425 dans les deux formats. Elle vérifie 800 grilles et 3 200 parcours majorants, avec et sans coupe nationale pour les clubs engagés en C1 ou en C3. Elle contrôle aussi des sous-parcours sans Europe et avec exemption du préliminaire. Les sept jours de début et les 97 années bissextiles de fin sont couverts. Deux clubs sur des parcours disjoints peuvent jouer le même jour. Le raisonnement suppose une seule rencontre par équipe dans un créneau et l’exclusivité C1/C3, que l’inscription aux éditions devra continuer à garantir. Les dates de ligue étrangères peuvent provenir du plan de la taille correspondante pour la même année, avec les mêmes dates européennes.

La grille de la section 4 donne les deux calendriers détaillés 2026–2027 produits pour 18 et 20 équipes. Dans les deux cas, la ligue va du 15 août 2026 au 1er mai 2027. Les finales se jouent les 12 mai (coupe nationale), 20 mai (C3) et 26 mai (C1). Les tests affichent les listes de dates qui permettent de vérifier chaque journée et chaque tour.

Les rencontres de ligue peuvent être écrites avec les dates ordonnées du plan via `CareerCalendarRepository.insertFixtures`. Les cinq dates de coupe passent à `NationalCupRoundService.initializeFullCup`, qui les conserve grâce aux réservations V38. Les tests PostgreSQL relisent ces dates et matérialisent les huitièmes sur le créneau enregistré. SEASON-06 pourra convertir les créneaux européens en `Matchday` pour `ChampionsLeagueCalendarRepository.insertMatchdays`, en gardant la matérialisation actuelle des tours futurs. Le simulateur des ligues étrangères utilise toujours ses dates techniques. Le raccordement de ces ligues et de l’avancement global relève des tickets suivants.

Aucune migration supplémentaire. Le plan proposé reste hors de la création publique. Les saisons déjà enregistrées sont relues depuis leurs rencontres et réservations persistées. Les créations jouables continuent d’utiliser leurs calendriers historiques.

## 14. SEASON-06 — Compétitions européennes sur le calendrier complet

`ChampionsLeagueCalendarService.prepareFullSeason` constitue le point d'entrée interne pour une saison nationale complète. Sous le verrou du club propriétaire, il vérifie la date de départ, les inscrits et les journées de championnat ainsi que les cinq réservations de coupe V38. Il convertit les 13 créneaux C1 et les 7 créneaux C3 du plan en lignes `career_competition_matchdays`. Le tirage historique, les snapshots, les formats sportifs, les quotas et la matérialisation des tours sont réutilisés. Les matchs éliminatoires reprennent les dates enregistrées lorsque les qualifications des équipes sont officielles. Aucune migration supplémentaire.

La première saison utilise la référence embarquée et le choix européen enregistré du joueur. Les éditions activées peuvent se dérouler sans sa participation. Pour une saison complète ultérieure, il faut une saison complète précédente terminée et les classements officiels des cinq divisions, dont les quatre éditions étrangères persistées. Une référence absente ou insuffisante bloque l'allocation. La place utilisateur dépend du rang officiel, indépendamment du club remplacé. Les droits hérités d'une dernière saison réduite restent à traiter dans SEASON-07.

`FullSeasonParticipants` fournit les identités admissibles. L'allocation filtre la référence dans son ordre d'origine et complète chaque quota avec le prochain club éligible. Le club national remplacé est exclu des deux éditions. Une référence qui rattache un club connu à la mauvaise division est rejetée. Le contrôle d'exclusivité vérifie les identifiants réels et l'identité utilisateur avant la persistance. Les deux éditions, leurs références et leurs dates sont écrites dans une même transaction. Un rejeu compatible relit les éditions enregistrées. Une édition incompatible n'est pas reconstruite. Depuis SEASON-07A, cette voie interne vérifie le format sportif explicite de la saison et la présence de la coupe complète.

SEASON-06 a établi les règles de règlement des tours européens neutres et de matérialisation aux dates réservées. Depuis SEASON-07A, la commande globale décrite en section 15 applique ces règles à l'échéance courante. Les lectures continuent de servir les états persistés sans déclencher de simulation.

Les tests isolés exercent une C1 à 101 matchs et une C3 à 29 matchs pour les formats nationaux à 18 et 20. Ils contrôlent les dates réellement écrites, le match utilisateur en rapide et en direct, la progression après élimination et les finales entre adversaires. La création publique continue d'utiliser les mécanismes historiques.

## 15. SEASON-07A — Format sportif, progression et clôture

La migration V39 ajoute le champ `sporting_format` sur chaque saison. `LEGACY` est la valeur des lignes antérieures et du parcours de création jouable actuel. `FULL_18` et `FULL_20` s'écrivent explicitement lors d'une création interne. L'année sportive et l'état du catalogue ne déterminent pas le format. La migration ne reconstruit aucun calendrier et ne réécrit aucun score, trophée ou relevé. La préparation européenne complète exige désormais le format inscrit sur la saison et des réservations nationales compatibles. Une carrière peut conserver plusieurs versions dans son historique.

`SportingSeasonProgressService.advance` vérifie le propriétaire puis verrouille son club et limite l'action à la saison complète courante. `SportingRoundRepository` lit la première échéance à régler parmi les compétitions jouables. Une réservation arrivée sans affiches ou un tour incohérent bloque l'avancement. À date égale, une réservation incohérente est signalée en premier, puis le match utilisateur a priorité sur les tours neutres. Les tours neutres de même date sont traités dans l'ordre des identifiants de compétition puis des numéros de tour. La commande règle au plus un tour neutre par transaction. Le prochain appel relit la frontière sous verrou. Les règlements rapide et direct vérifient cette frontière, ce qui empêche de sauter le tour neutre susceptible de qualifier l'utilisateur pour le suivant. L'utilisateur d'une ligue paire est attendu à chaque journée. Les commandes historiques restent en place pour les saisons historiques.

Quand le joueur est exempté ou éliminé, les mêmes commandes règlent les tours restants et matérialisent les suivants aux dates réservées. Les consultations servent uniquement les données persistées. La clôture complète exige les deux compétitions nationales, le nombre officiel de rencontres des éditions actives, les scores officiels et leurs finales. La fin du parcours joueur seule ne rend pas le bilan accessible. La préparation du Ballon d'Or reste une commande distincte. La vérification de couverture internationale utilise désormais les bons nombres de rencontres selon le format. La formule A2, les seuils, le journal et l'immuabilité du podium suivent les règles actuelles.

Les ligues étrangères restent simulées à la préparation internationale. Pour chaque taille de ligue étrangère, le planificateur fournit les dates sportives et les créneaux européens générés sont comparés aux réservations effectivement enregistrées pour la carrière. La comparaison garantit que les parcours majorants validés s'appliquent aux dates persistées, même quand les tailles des ligues diffèrent. Les quatre divisions conservent leurs listes complètes. La préparation groupe la sélection du catalogue, réutilise un plan par taille et relit les éditions déjà simulées. Les ligues historiques conservent leurs dates techniques et leurs anciennes éditions.

### Validation ciblée

Les 33 tests ciblés passent. Ils couvrent les parcours nationaux et européens aux deux tailles, le rejeu, la concurrence et le rollback, les dates étrangères persistées et la migration d'une base V38 peuplée. La préparation internationale a pris 8,73 à 8,96 s sur deux scénarios ciblés, dans une transaction de test ouverte. Ces mesures locales incluent le travail sur les quatre ligues étrangères et le calcul des récompenses. La suite backend complète a recensé 589 tests, dont 588 réussis et un ignoré (création de lien symbolique indisponible). Les deux mesures correspondantes dans la suite complète étaient de 13,02 et 13,12 s.

### Fermeture des tests Maven

Les traces Surefire de SEASON-06 montrent le thread principal dans les hooks d'arrêt et le hook Spring dans la fermeture Hikari, en attente d'un exécuteur. Plusieurs contextes conservaient leurs pools après l'arrêt de leurs conteneurs PostgreSQL. Le thread Ryuk de Testcontainers était également présent. Les exécuteurs des scénarios concurrents sont fermés par des blocs `try` avec ressources. Le test d'intégration étendu ferme maintenant son contexte Spring en fin de classe avec `@DirtiesContext`. Le délai de fermeture Surefire reste inchangé. Le rejeu complet a produit le JAR et s'est terminé sans rapport de vidage Surefire. Les journaux montrent encore des tentatives de connexion de pools de fixtures précédentes après l'arrêt de leurs conteneurs. Un ticket distinct peut aligner la durée de vie de ces conteneurs et des contextes Spring qui les utilisent.

### Raccordement suivant

SEASON-07A a livré la commande de progression et la persistance des dates pour les fixtures isolées. SEASON-07B raccorde ces composants aux commandes publiques.

## 16. SEASON-07B — Adoption et saisons successives

Depuis SEASON-10, la propriété serveur `coach.calendar.full-season-adoption` vaut `true` par défaut. Elle autorise l’adoption au moment de la première création ou à la fin d’une saison historique. La variable `COACH_CALENDAR_FULL_SEASON_ADOPTION=false` permet de désactiver l’adoption. Une carrière complète continue dans son format enregistré même après désactivation.

Sous le verrou du club, la création sélectionne les participants via `FullSeasonParticipants`, réutilise les snapshots de la carrière, valide le plan d’août à mai puis écrit le championnat, la coupe et les éditions européennes dans une même transaction. Une erreur de sélection ou de génération renvoie un conflit. La transition conserve la saison précédente, prépare ou relit le Ballon d’Or et publie le journal selon le règlement de la saison terminée. Les saisons historiques qui précèdent la coupe peuvent se terminer après leurs 56 matchs de ligue officiels si leurs éventuelles éditions européennes sont terminées.

Pour les exemptions, la première saison reprend l’ordre historique des clubs éligibles, ajoute les clubs absents par identifiant catalogue croissant et place l’utilisateur en dernier. Après une saison historique, les participants conservés, utilisateur compris, passent en premier dans l’ordre officiel, puis la même référence complète la liste. Une saison complète reprend l’ordre officiel intégral. La coupe exempte les 14 premiers à 18 clubs et les 12 premiers à 20 clubs. Ces références servent à attribuer les exemptions.

Les droits européens de l’utilisateur proviennent de son choix initial ou du rang officiel précédent avant filtrage. Le classement européen des clubs réels privilégie les résultats officiels disponibles. Après une saison réduite, la référence historique fournit les clubs complémentaires. Le club remplacé est filtré avant de répartir les places. Après une saison complète, les résultats officiels des quatre ligues étrangères et de la ligue nationale fournissent la référence. Une ancienne ligue fictive emploie la référence historique pour les inscrits réels tout en conservant le rang officiel de l’utilisateur. En cas de pays non reconnu, de catalogue incompatible ou de référence indispensable insuffisante, elle poursuit le parcours historique.

Les finales nationales complètes utilisent le même terrain neutre que les finales européennes pour le calcul des scores en rapide, en direct et entre adversaires. La désignation des équipes et les barèmes existants demeurent applicables. Une égalité après 90 minutes déclenche les prolongations, puis une séance de tirs au but si nécessaire.

### Contrats backend pour SEASON-08

Toutes les routes ci-dessous sont relatives à `/api/clubs/me/calendar`. Elles utilisent l’identité authentifiée et les POST exigent la protection CSRF existante.

| Route | Contrat |
|---|---|
| `POST /season` | `201` avec `seasonId` et `created=true`. Une carrière déjà initialisée reçoit `200` et le même identifiant courant. |
| `GET /season` | Le bilan d’état expose également `seasonId` et `sportingFormat`. |
| `GET /next-match` | Pour une saison complète, renvoie le match jouable ou `204` pendant un tour neutre ou après la clôture. |
| `GET /seasons/{seasonId}/progress` | Retourne `state`, `date`, `matchId`, `competitionId` et `round`. Les états sont `NEUTRAL_ROUND_READY`, `PLAYER_MATCH_READY` et `FINISHED`. |
| `POST /seasons/{seasonId}/progress?competitionId=…&round=…` | Règle au plus le tour neutre indiqué par le GET. Retourne `NEUTRAL_ROUND_PLAYED`, `PLAYER_MATCH_READY` ou `FINISHED`. Un tour dépassé pendant une saison en cours reçoit `409`. Le rejeu ne règle jamais un autre tour. |
| `POST /season/next` | `201` si la saison est terminée et le calendrier suivant est créé. `409` si la saison courante reste inachevée ou si le calendrier complet est indisponible. |

Depuis SEASON-10, `POST /matches/{matchId}/play` et `POST /matches/{matchId}/live/finish` enregistrent le score officiel, puis règlent jusqu’à 25 tours adverses dans des transactions distinctes. La progression automatique s’arrête au premier match du club jouable ou dès qu’aucune rencontre du club n’est encore programmée. Une interruption laisse le score disponible et les tours restants peuvent être repris depuis le calendrier. Les réponses de jeu conservent leur format.

La progression cible uniquement la saison complète courante. Une saison hors périmètre du club renvoie `404`. Une compétition ou un tour non positif renvoie `400`. Le frontend pourra relire la progression après chaque commande, lancer le rapide ou le direct à l’état `PLAYER_MATCH_READY`, puis ouvrir le bilan à l’état `FINISHED`. Le rapport et sa commande de préparation du Ballon d’Or gardent leurs routes.

## 17. SEASON-08 — Calendrier Angular et recette isolée

Angular utilise le `sportingFormat` de `GET /season` pour dimensionner le tableau national. Les matchs exposent aussi le marqueur `fullNationalCup` déjà enregistré côté serveur pour que le calendrier, le dashboard et le direct emploient les mêmes libellés, notamment lorsque le tour 3 représente les quarts en format complet. La finale complète affiche le terrain neutre. Le tableau n’établit aucun lien visuel entre les préliminaires et les huitièmes tant que le serveur ne fournit pas la correspondance des emplacements. Les équipes exemptées apparaissent quand leurs affiches sont matérialisées. Les onglets de buteurs et leurs protections de défilement restent disponibles. Le bilan d’une ancienne saison dépourvue de coupe expose `cup: null`.

Le calendrier démarre l’avancement à la demande. Il initialise le jeton CSRF une fois, relit la frontière, règle le tour identifié par son couple compétition et numéro puis relit la frontière. Il s’arrête au premier match utilisateur, à la clôture ou sur erreur. Il s’arrête aussi si le même couple réapparaît ou si 25 tours neutres ont déjà été commandés dans cette action. Cette borne couvre les cinq tours nationaux, les treize échéances de C1 et les sept de C3. Un conflit entraîne une actualisation des vues et laisse l’utilisateur reprendre explicitement. Les composants n’envoient aucun POST lors de leur chargement. Le dashboard distingue l’échéance jouable, les tours neutres et la clôture. Le champ `playerMatchScheduled` de `GET /season` signale la présence d’une affiche utilisateur déjà matérialisée, même si un tour adverse précède son règlement.

### Tester en développement

1. Démarrer un PostgreSQL 17 dédié, lié à la boucle locale sur un port libre, avec une base neuve et des identifiants de test. Utiliser uniquement un catalogue local complet et valide couvrant les cinq divisions. Consulter `docs/catalog-final.md` pour préparer et importer les fichiers locaux. Les trois petits fichiers pilotes embarqués ne suffisent pas. L’import des fichiers locaux ne nécessite aucun accès à API-Football.
2. Dans le terminal backend, définir `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD` pour la base de recette. Après l’import, conserver les imports désactivés et démarrer le backend sur le port 8080 avec les réglages ci-dessous.

   ```powershell
   Remove-Item Env:COACH_CALENDAR_FULL_SEASON_ADOPTION -ErrorAction SilentlyContinue
   $env:COACH_CATALOG_IMPORT_ENABLED = 'false'
   $env:COACH_CATALOG_ORGANIZATIONS_IMPORT_ENABLED = 'false'
   .\mvnw.cmd spring-boot:run
   ```

3. Depuis `frontend/`, lancer `npm start` puis ouvrir `http://localhost:4200`. Créer des comptes de recette distincts pour la France et l’Angleterre. Dans le calendrier, initialiser les saisons et ouvrir les fenêtres du championnat, de la coupe et de l’Europe.
4. Pour tester une transition depuis le format historique, initialiser une carrière de test avec l’adoption désactivée. Terminer sa saison historique, relancer le backend avec l’adoption activée, puis passer à la saison suivante depuis le bilan. L’activation globale reste soumise à SEASON-10.

### Résultats de recette

Sur Edge avec le build Angular, le backend et PostgreSQL 17 dédiés, le classement détaillé est accessible jusqu’à la dernière ligne pour 8, 18 et 20 clubs. Les formats complets ont été vérifiés à 1440 × 900, 1024 × 768 et 390 × 844. La recette a franchi un tour neutre via le bouton Angular, puis a terminé une saison avec les commandes API réelles. Elle a ouvert le bilan et sélectionné un joueur parmi les trois cartes révélées en mouvement réduit. Un deuxième backend local, avec l’adoption désactivée, a créé la carrière historique. Sa transition via le backend activé a préservé son classement final et son parcours de coupe.

Les tests Angular utilisent des réponses API simulées pour exercer les états d’erreur, les reprises et les courses de progression de façon déterministe. Dans Edge, le catalogue était synthétique et les résultats des matchs provenaient du simulateur réel. La recette sur plusieurs saisons successives reste prévue pour SEASON-10.

Les fenêtres C1 et C3 ont restitué le focus à leur déclencheur après Échap. Le parcours C3 a réglé une finale entre adversaires après l’élimination du club. Sur le JAR final, Edge a ouvert et terminé un préliminaire national en direct, puis réglé une rencontre de C1 via l’API. Les 414 tests Angular et les 112 tests backend ciblés passent. Le build de production Angular atteint 834,44 kB pour le chargement initial, avec les avertissements de budget affichés par Angular.
