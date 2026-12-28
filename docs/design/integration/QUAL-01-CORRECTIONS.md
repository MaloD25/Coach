# QUAL-01 — Journal des corrections

26 décembre 2026 · [Audit initial](QUAL-01-AUDIT.md) · Branche `feature/qual-01-quality-audit`

Le [complément SonarCloud](QUAL-01-SONARCLOUD.md) décrit les corrections suivantes, les preuves locales, la décision sur V4 et la mise en service de la couverture CI.

## Lots 1A et 1B — Dépendances

Bilan historique du passage de `f22694c` à `11b6ff6`. Les lots 2 à 4 ne changent aucune dépendance.

| Graphe résolu | Résultat consigné au lot 1 |
|---|---|
| Maven | 143 coordonnées comparées, hors plugins. OSV passe de trois avis à zéro sur ce périmètre. Spring Boot 4.1.2 → 4.1.3 (GHSA-qrf8-rpgm-gx6r), Spring Security Web 7.1.2 → 7.1.3 (GHSA-jvvm-h938-83p5), Tomcat embarqué 11.0.27 → 11.0.29 (GHSA-hjgg-fgrg-v37h). |
| npm | 21 → 11 paquets signalés avec développement, zéro hors développement. Vite 7.3.7 → 7.3.8 (GHSA-p4f5-76q4-ffq7), beasties 0.4.1 → 0.5.7 et semver 7.7.4 → 7.8.6. |

Le parent Spring Boot pilote les versions, avec la propriété temporaire `tomcat.version`. Les overrides npm ciblent Vite et beasties sous `@angular/build` et semver 7.7.4. Réexaminer chaque surcharge au prochain correctif du parent. Vérifier le graphe résolu sans surcharge, les audits, le CSS critique avec et sans nonce et la compilation avant retrait.

Les onze remontées npm concernent l’outillage. Une élevée sur `tar` 7.5.24 et dix modérées sur `@angular/cli`, `@sigstore/tuf`, `@tufjs/models`, `glob`, `ignore-walk`, `minimatch` 10.2.6, `npm-packlist`, `pacote`, `sigstore` et `tuf-js`. Certaines sont transitives. Forcer tar 8 ou minimatch 11 hors des plages des consommateurs présente un risque de compatibilité, notamment pour les flux Node de tar. Suivre les versions compatibles des consommateurs. Les avis directs initiaux figurent au registre P0.

26 tests Maven et 43 tests Angular ciblés réussis au lot 1. Le responsable a ensuite validé les suites complètes et le build de production de cette révision. Ces résultats ne couvrent pas les changements suivants.

## Lot 2 — Création et compte

Chemins relatifs à `frontend/src/app`. Chaque page citée comprend son fichier TypeScript et sa spécification.

- **Q03** — `pages/club-creation` et son HTML. Les indicateurs initialisés à faux masquaient une panne. Les états chargement, erreur réseau, indisponibilité et réponse valide sont distincts. Les deux booléens du contrôleur sont requis. Une réponse partielle, un statut 503 ou une coupure ne permettent plus de continuer. La nouvelle tentative relit uniquement les options et conserve la saisie. Tests des choix C1/C3, de la désactivation, de l’attente et de la reprise.
- **Q04** — `pages/login`, `pages/register` et création. Les chaînes de requêtes survivaient à la page. Destruction pendant la lecture du club ou l’inscription, puis contrôle de l’annulation et de l’absence de redirection ou de connexion automatique. Les abonnements utilisent `takeUntilDestroyed` et les redirections respectent la navigation déjà engagée. Un compte ou une session peut avoir été créé côté serveur malgré l’annulation. Le prochain passage par le garde relit l’identité via `/api/auth/me`. Aucun logout compensatoire.

## Lot 3 — Écritures incertaines

`core/uncertain-write.ts` distingue les erreurs réseau, 408, 5xx et erreurs de décodage 2xx des refus explicites. La reprise automatique ne déclenche que des lectures. Les trois pages modifient aussi leur HTML.

- **Q05** — `pages/club-squad`. Après perte du PUT, le terrain conservait les anciennes valeurs. Le DELETE pouvait être présenté comme refusé. Relire les joueurs puis le onze et la configuration, bloquer les écritures concurrentes et proposer une relecture si le GET échoue. Tests du glisser-déposer avec réponse perdue, échec de reprise, formation, retrait et erreurs 500 avec onze inchangé.
- **Q06** — `pages/club-season-report`. Le succès du POST suivi d’une navigation refusée ou rejetée laissait la préparation active. Le bouton ouvre désormais le calendrier seul dans ces deux cas. Après perte de réponse, vérifier l’identifiant actif et invalider le cache du club si la saison a changé. En cas d’échec de lecture, le bouton vérifie seulement la saison. Si l’ancienne saison est toujours active, une nouvelle demande exige une action explicite. Tests des deux échecs du routeur, du 409 et de la seconde lecture après 503.
- **Q18** — `pages/club-packs`. L’invitation à confirmer de nouveau ne tenait pas compte d’une transaction déjà validée. Relire le pack numéroté puis l’effectif. Si la relecture échoue, interdire une nouvelle confirmation dans cette vue et proposer de vérifier. Si le pack est confirmé, ne pas déduire les recrues de la sélection locale. Le contrat de lecture ne fournit pas le reçu détaillé. Le retour aux packs actualise la disponibilité. Test avec perte du POST, échec du premier GET, double vérification et confirmation retrouvée.

Une lecture indique l’état au moment de la réponse. Elle ne constitue pas un verrou entre onglets et ne prouve pas qu’une écriture encore en transit a échoué.

## Lot 4 — Match en direct

- **Q07** — `app.routes.ts`, nouveau `pages/club-match/club-match-route.ts` et `club-match.spec.ts`. En passant du match 42 au 43, le snapshot initial restait celui du 42. La vue est désormais recréée par identifiant. La destruction arrête l’intervalle, les abonnements HTTP et les temporisations liées au composant. Le test RouterTestingHarness change de route avec une avance en vol, vérifie le désabonnement et une seule avance pour le nouveau match.
- **Q17** — `shared/components/profile-menu/profile-menu.ts`, `shared/components/private-navbar/private-navbar.ts` et son HTML, `pages/club-match/club-match.ts`, HTML et spécification. Le profil n’agissait pas sur l’horloge. Son ouverture émet un événement qui active la pause existante. La fermeture ne change ni la pause ni la vitesse. Tests à vitesse ×2, pause répétée, retour de requête avec but, minute 91, panneau de remplacement, tirs et publication.

La pause bloque les prochaines avances périodiques. Une commande déjà envoyée, une simulation rapide déjà demandée, une animation en cours, la révélation d’un tir et la publication du résultat peuvent se terminer. En séance, le prochain tir dépend du choix explicite. Aucun score ou événement de compensation n’est ajouté.

## Preuves et limites de validation

| Lot | Avant correction | Dernière exécution ciblée |
|---|---|---|
| 2 | 3 échecs et 38 réussites | 42 tests sur création, login, register, auth et garde |
| 3 | 5 échecs et 57 réussites | 64 tests sur effectif, packs et bilan |
| 4 | 2 échecs et 49 réussites sur le direct | 71 tests sur direct, navigation privée et profil |

Les lots 2 et 3 ont été rejoués ensemble après enrichissement des scénarios, soit 106 réussites sur huit fichiers. Le lot 4 totalise trois fichiers. Compilation Angular de test réussie. Aucun timeout modifié.

Edge local, réponses API interceptées, données fictives, aucune transaction sur une carrière réelle. Serveur initial sur 4200 puis serveur de recette sur 127.0.0.1:4217 après interruption. Contrôles fonctionnels et visuels ponctuels à 1440 × 810 et 390 × 844, également 768 × 1024 pour le direct. Vérification du code servi par les nouveaux états et les requêtes observées.

- Création après coupure et après 503, puis reprise C3. Connexion retardée de 1,4 s pendant le passage à l’inscription, sans retour intempestif.
- Effectif avec sauvegarde déclenchée via l’instance Angular, titulaire retrouvé après perte du PUT puis rechargement. Glisser-déposer couvert en test. Double clic de fin de saison, un POST et calendrier de la saison 2. Confirmation de pack perdue, un POST puis GET du pack et de l’effectif.
- Route 42 → 43 pendant une réponse retardée de trois secondes, profil ouvert puis fermé, aucune nouvelle avance avant reprise volontaire. Retour par historique au 42. Pas de débordement horizontal constaté sur les vues mesurées.

Pas de comparaison pixel par pixel, de validation des cookies réels ni de mesure des écritures serveur. Les phases particulières du direct ont été contrôlées par tests simulés, sans mesure image par image des animations. Suite Angular complète et build de production à exécuter par le responsable depuis `frontend` avec `npm test -- --watch=false` puis `npm run build`. Contrôles GitHub Actions et SonarQube en attente. Aucun changement backend, migration, dépendance, budget ou règle métier dans les lots 2 à 4.
