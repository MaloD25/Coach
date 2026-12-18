# 02 — Contrats et décisions

Les changements ci-dessous sont des propositions. F1 à F4 peuvent être instruits séparément du socle. Leurs écrans enrichis attendent validation métier et tests de contrat. La lecture ne déclenche jamais une simulation. Le serveur vérifie le principal, le club et la saison sur chaque accès. Aucun identifiant client ne suffit. Ne pas journaliser de données de compte.

## F1 — Onze international, sélection et conservation (A02)

Le 4-3-3 noir et or et les onze fiches sont acquis graphiquement. Les données de démonstration ne sont pas un algorithme. Réutiliser les positions normalisées (V31), effectifs de carrière (V32), compétitions européennes (V33–35), ligues étrangères (V36) et les performances effectivement enregistrées. Examiner la couverture poste par poste avant décision. Le podium V37 est un précédent de conservation, pas un classement transposable aux gardiens.

**À arbitrer** — compétitions et populations éligibles, minimum de participation, mesures par poste et pondérations, postes précis des onze places, polyvalence et ordre d’affectation en cas de conflit, départage, joueur transféré et club représenté, absence de candidat ou données incomplètes, éligibilité des anciennes saisons. Aucun seuil proposé comme règle acquise.

1. Après accord, isoler une sélection Spring déterministe et versionnée. Entrée figée à la clôture officielle après progression des compétitions concernées. Aucun recalcul à l’ouverture du bilan.
2. Nouvelle migration Flyway additive si stockage dédié validé. En-tête unique par saison de carrière, version de règle, date de calcul, détails par emplacement avec identité stable, poste, club et valeurs affichées figées. Contraintes uniques saison/emplacement et saison/joueur, références adaptées aux anciens joueurs. Transaction atomique et reprise idempotente. Ni modification de V37 ni rattrapage fictif.
3. Étendre le DTO de rapport par un champ optionnel ou ajouter une lecture dédiée si les fiches sont lourdes. Distinguer indisponible, en attente et disponible. Angular rend les données reçues, fiche accessible au toucher et clavier, navigation précédente/suivante, retour au terrain.
4. Tester égalités, postes concurrents, permutations de l’ordre SQL, transferts, effectif incomplet, clôtures concurrentes, rollback, migration depuis V41 et stabilité après changement de saison et de catalogue.

## F2 — Vainqueurs européens (A04)

ClubSeasonReport.loadEuropeanReport appelle déjà en parallèle getChampionsLeague et getEuropaLeague avec seasonId, erreurs séparées. CareerCalendarController accepte ce paramètre sur les deux GET. Exploiter le champion officiel de chaque vue indépendamment du parcours du club. Vérifier les filtres serveur et gabarit pour un club absent ou éliminé. Ne pas conditionner le vainqueur à la qualification du joueur.

Si le contrat masque une édition existante, exposer un résumé optionnel du vainqueur dans le rapport après contrôle de propriété. Aucune migration attendue pour lire des finales persistées. Une génération d’éditions manquantes serait une mission de simulation distincte, jamais un effet du GET. **À arbitrer** — masquer ou signaler une édition non générée, et périmètre des anciennes carrières. Tester les deux coupes, finale non jouée, tirs au but, une API en erreur, saison d’un autre club, absence de changement de récompense.

## F3 — Archives et buteurs (A03)

- National. Les lectures standings et national-cup ne proposent pas le même sélecteur historique que l’Europe. Vérifier d’abord le détail déjà contenu dans le rapport. Compléter uniquement les lectures manquantes par seasonId optionnel ou sous /api/clubs/me/calendar/seasons/{seasonId}. Préserver les appels actuels. Reconstituer uniquement depuis données officielles complètes selon le format sportif de la saison (V38–39). Aucune migration si les données suffisent. Sinon prévoir un instantané futur via migration additive après accord.
- Europe. Réutiliser les deux GET historiques, CompetitionBracket et ChampionsLeaguePanel. Autoriser consultation seule, sans commande de progression. Angular conserve saison, phase et déclencheur, annule ou ignore une réponse obsolète.
- Buteurs. CareerPlayerStatisticsController et getCompetitionScorers(code, seasonId?) couvrent déjà season et seasons/{seasonId}/competitions/{code}/scorers sous le calendrier (suffixe competition pour les deux). Codes PILOT_LEAGUE, NATIONAL_CUP, CHAMPIONS_LEAGUE, EUROPA_LEAGUE. Réutiliser CompetitionScorersPanel. Distinguer ces listes de /api/clubs/me/history/scorers, cumul du club. Aucun nouveau calcul ni migration prévus. Ne jamais déduire un buteur du score.
- **À arbitrer** — profondeur des archives, phases et fiches ouvrables, accès aux compétitions sans participation, présentation des tableaux incomplets. Tester saison active puis ancienne, changement rapide, tableau exempt, classement vide, anciens joueurs, égalités, détails absents et isolation. Mesurer requêtes et volumes avant index ou pagination.

## F4 — Titres et acquittement (A05)

Source sportive inchangée. Identifier chaque gain officiel par identifiant stable distinct du compteur. Proposer une lecture des gains non lus et un PUT idempotent d’acquittement sous le club courant. Nouvelle migration additive pour l’état de lecture par propriétaire, carrière et gain, contrainte unique et date serveur. Si aucun gain stable n’existe, définir son identité avant migration. Refuser les gains étrangers. Aucun acquittement implicite par GET.

Angular présente la file et le compteur dans TrophyCabinet, conserve la préférence de mouvement réduit, synchronise après succès, réessaie sans dupliquer. **À arbitrer** — première visite des anciens clubs, moment de lecture, gains simultanés, interruption et lecture sur plusieurs appareils. Tester deux onglets, réponse perdue, titre répété, rechargement, mode réduit et absence de modification du palmarès.

## F5 — Suppression du champ à la création

Décision graphique acquise. ClubCreation envoie déjà une chaîne vide sous forme de null. Supprimer la saisie et son état, garder supportersName: null dans le DTO TypeScript. CreateClubRequest et ClubService tolèrent null et Club.supporters_name reste nullable. Aucun changement de contrat, de migration ou de supportersCount. Tester payload, ancien client avec nom, nouvelle création sans nom et ancien club encore lisible.

## Hors règles sportives

Confronter l’achat du stade à ClubStadiumController et docs/club-shop-api.md avant mise à jour des consignes. Suivre séparément la publication de la notice (responsable, contact, hébergeur, prestataires, durées de conservation). Ne pas inventer de mentions. Ces informations ne bloquent pas les travaux graphiques locaux.
