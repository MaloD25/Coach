# SEASON-10 — Validation du calendrier complet

## Comportement livré

Après l’enregistrement d’un résultat officiel, la simulation rapide et la fin du direct utilisent la progression existante pour jouer les tours adverses qui précèdent le prochain match déjà programmé du club. Chaque tour conserve son verrou et sa transaction. Le traitement s’arrête dès qu’un match du club est jouable ou qu’il n’y a plus de rencontre programmée. Une interruption laisse les résultats déjà validés disponibles. Le bouton « Poursuivre la saison » sert à reprendre un tour interrompu ou à terminer les compétitions après le dernier match du club. Le calendrier et les classements relisent les résultats officiels. Les lectures HTTP restent sans effet sportif.

L’adoption est activée par défaut. Les nouvelles carrières commencent en `FULL_18` ou `FULL_20` selon le pays, avec un catalogue complet. Une saison historique en cours conserve ses rencontres et bascule lors du passage à la saison suivante. Le mécanisme existant permet à une carrière pilote fictive de continuer en historique si ses références sont indisponibles. Définir `COACH_CALENDAR_FULL_SEASON_ADOPTION=false` avant le démarrage du serveur désactive l’adoption pour les carrières historiques ou nouvelles. Une carrière complète garde son format.

## Vérifications

- Backend ciblé avec `.\mvnw.cmd -o '-Dtest=SportingSeasonProgressServiceTest,FullSeasonEuropeanIntegrationTest' test` — 22 tests réussis, aucune erreur et aucun test ignoré.
- Backend complet avec `.\mvnw.cmd -o verify` — build réussi, 603 tests recensés, 602 réussis, aucune erreur, un test ignoré car la création de liens symboliques était indisponible sous Windows. Aucun avertissement de validation des connexions Hikari.
- Frontend avec `npm test -- --watch=false` — 414 tests réussis dans 44 fichiers. `npm run build` a réussi avec des avertissements de budget sur le bundle initial et cinq feuilles de style.
- Edge, catalogue CAT-09C et PostgreSQL isolé — classements à 18 et 20 équipes. Le direct et la simulation rapide ont chacun validé automatiquement une journée adverse de C1 de 12 rencontres. Le prochain match du club était disponible après actualisation du calendrier, sans action intermédiaire.
- Edge, clôture — après les 36 matchs du club, les lectures et le retour au calendrier ont laissé le tour adverse en attente. Le bouton « Poursuivre la saison » a réglé les derniers tours et affiché l’accès au bilan.
- Edge, carrière historique — classement à huit équipes avec adoption désactivée, puis passage de `LEGACY` à `FULL_18` après 15 matchs. Les données de ligue et de coupe du bilan archivé ont été comparées avant et après la transition.
- Gitleaks — aucune détection sur les 12 commits de la branche et les 16 fichiers locaux du ticket.
- Revue ciblée du diff de branche par rapport à la référence locale `origin/main`. La revue couvre le versionnement et les migrations V38/V39, les transactions de progression, les droits d’accès et l’isolation des carrières, les lectures et la reprise Angular, ainsi que l’accès aux logos et leurs variantes. L’analyse SonarQube distante et les contrôles GitHub Actions requis restent à vérifier.
- Les mesures et campagnes CAT-09C précédentes restent référencées dans le [rapport d’optimisation](full-season-calendar-optimization.md). Le maximum mesuré de 19,09 s pour une transition concurrente sans podium peut approcher un délai d’expiration de déploiement. La recette utilise une boucle locale. Le délai réel du proxy de production reste à vérifier.

## Démarrage local avec PowerShell

Pour le développement standard, préparer le fichier local `.env` et suivre le [README](../README.md). Depuis la racine, exécuter `docker compose up -d --wait database`, puis `.\scripts\Start-CoachBackend.ps1`. Le script transfère les paramètres PostgreSQL du fichier local vers l’environnement Spring Boot. Sa syntaxe PowerShell a été vérifiée. Le démarrage par `.\mvnw.cmd -o spring-boot:run` a été vérifié avec les trois variables ci-dessous et PostgreSQL isolé. Pour reproduire cette connexion, utiliser les paramètres du conteneur dans un terminal réservé à la recette.

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:55439/season09a'
$env:SPRING_DATASOURCE_USERNAME = 'season09a'
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new(
    '', (Read-Host 'Mot de passe PostgreSQL de recette' -AsSecureString)
).Password
try {
    Push-Location backend
    try {
        .\mvnw.cmd -o spring-boot:run
    } finally {
        Pop-Location
    }
} finally {
    Remove-Item Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
}
```

Le port et les noms ci-dessus correspondent à la base isolée de la recette. Le mot de passe est transmis à Spring Boot par l’environnement du processus et reste absent de la commande et du rapport. En recette, importer le catalogue local et garder ses imports désactivés pendant les parcours. Depuis `frontend/`, lancer `npm start` puis ouvrir `http://localhost:4200`.

## Fichiers du ticket

| Répertoire | Modifiés | Nouveaux |
|---|---|---|
| `backend/src/main/java/com/malo/coach/calendar/` | `CareerCalendarController.java`, `CareerSeasonService.java`, `LiveMatchSessionController.java`, `SportingSeasonProgressService.java` | `PostMatchSportingProgress.java` |
| `backend/src/test/java/com/malo/coach/calendar/` | `CareerCalendarSchemaTest.java`, `CareerOpponentRosterIntegrationTest.java`, `ChampionsLeagueCareerIntegrationTest.java`, `EuropaLeagueCareerIntegrationTest.java`, `FullSeasonEuropeanIntegrationTest.java`, `FullSeasonParticipantsIntegrationTest.java`, `SportingSeasonProgressServiceTest.java` | |
| `backend/src/test/java/com/malo/coach/club/` | `ClubLineupPersistenceIntegrationTest.java` | |
| `docs/` | `business-rules.md`, `full-season-calendar-design.md` | `full-season-calendar-validation.md` |

## Proposition Git

**Message de commit** `feat(calendar): fluidifier la progression et activer les saisons complètes`

**Titre de la future PR** — Saisons complètes, calendrier et transition des carrières

**Description de la future PR** — Introduit les championnats à 18 ou 20 équipes et un calendrier commun au championnat, à la coupe nationale et à l’Europe. Les carrières historiques adoptent le nouveau format à la saison suivante et conservent leurs archives. Après chaque match du club, les tours adverses qui précèdent sa prochaine rencontre avancent automatiquement. Le rapport SEASON-10 rassemble les résultats, la procédure de démarrage et le risque de délai de transition à vérifier en déploiement.
