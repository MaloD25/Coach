# QUAL-01 — Fiabilité et couverture SonarCloud

État de départ local propre sur `feature/qual-01-quality-audit`, révision `96048b6`. Les lots antérieurs restent dans l’historique. Les mesures communiquées pour [main](https://sonarcloud.io/dashboard?id=MaloD25_Coach&branch=main) concernent `f22694c0`. La liste des 23 problèmes de fiabilité est incomplète. Les deux avertissements signalés concernent Python et le périmètre des tests. Ne conclure à une note A qu’après vérification sur la nouvelle révision de main.

## Versions Python et périmètre du scanner

La CI du catalogue installe Python 3.13. La machine de développement utilise Python 3.15.0. Pour les logos, `scripts/catalog/requirements-logos.txt` verrouille les empreintes des roues Pillow pour Linux x86-64 3.12 et 3.13 et Windows x86-64 3.13 et 3.15. Pillow est absent de l’interpréteur local vérifié. La [calibration du Ballon d’Or](../../ballon-or-calibration.md) documente Python 3.10 ou plus récent.

`sonar.python.version` déclare explicitement 3.10, 3.11, 3.12, 3.13, 3.14 et 3.15 pour l’ensemble des scripts. Cette plage coïncide avec le défaut signalé mais découle du minimum documenté et de la version locale. Elle ne modifie pas les interpréteurs. Les 23 fichiers Python passent la lecture syntaxique par `ast.parse(feature_version=...)` sous 3.15 pour chaque grammaire. Ce contrôle ne valide ni les bibliothèques ni l’exécution sur six interpréteurs. Revoir la liste si le minimum documenté ou les environnements changent.

`sonar.sources=.` garde le dépôt comme périmètre initial. `sonar.tests` vise `frontend/src`, `backend/src/test` et `scripts`. Les motifs `sonar.test.inclusions` sont relatifs à la racine. [Le scanner retire automatiquement les inclusions de tests du périmètre source](https://docs.sonarsource.com/sonarqube-cloud/managing-your-projects/project-analysis/setting-analysis-scope/excluding-files-based-on-patterns). Aucune exclusion de couverture ajoutée.

| Fichiers | Sources | Tests | Critère de test |
|---|---:|---:|---|
| TypeScript | 77 | 49 | Angular `*.spec.ts` |
| Java | 173 | 81 | Toute l’arborescence `backend/src/test`, y compris les utilitaires |
| Python | 13 | 10 | `test_*.py` du catalogue, des récompenses et des benchmarks |
| PowerShell | 13 | 11 | `Test-*.ps1` et garde dédié `Assert-OfflineCatalogScript.ps1` |
| JavaScript MJS | 4 | 2 | `test_*.mjs` et `*.test.mjs` |

Simulation locale des motifs sur les fichiers Git et les nouveaux fichiers non ignorés, avant filtrage par les analyseurs de langage. Aucun chevauchement ni chemin perdu. Les 101 références LCOV ciblées (70 TypeScript, 30 HTML, un JSON) et les 171 fichiers source JaCoCo sont du côté applicatif. L’import LCOV par l’analyseur JavaScript/TypeScript ne garantit pas la prise en charge des gabarits HTML ou du JSON. Conserver le rapport original et examiner les diagnostics d’import. Aucun rapport de couverture Python ou PowerShell n’est produit ici.

Après bascule, vérifier les paramètres effectifs du scanner, la reconnaissance des tests, les imports et la disparition des deux avertissements dans la nouvelle analyse. Le classement local ne tient pas compte des éventuelles exclusions distantes.

## Migration V4, ligne 21

Le fichier `backend/src/main/resources/db/migration/V4__extend_player_catalog.sql` reste intact. La migration harmonise le catalogue entier avant la création de `chk_players_position`. Le CASE traduit quatorze codes, dont GK en G, CB en DC et ST en BU. La branche ELSE conserve les autres valeurs. Un code inconnu non admis par le CHECK provoque un échec de validation. Les identifiants, notes et autres colonnes ne sont pas affectés par le SET.

L’absence de WHERE est réelle et intentionnelle. PostgreSQL traite aussi les lignes dont la valeur reste identique, avec le coût d’écriture, de journalisation et de verrouillage associé. Une modification rétroactive changerait la somme de contrôle Flyway. Aucun changement de données, nouvelle migration ou repair n’est justifié par cette alerte.

Dans **Coach → Issues**, sélectionner **main**, le fichier V4 et le problème **Blocker**. Relire le libellé et la règle. Si le diagnostic conclut à tort à une mise à jour accidentelle, utiliser **Open → False positive**, ajouter le commentaire ci-dessous et valider avec **Change status**. Le droit **Administer Issues** est requis. Si la règle décrit seulement l’absence de prédicat et que l’équipe reconnaît un risque réel, conserver le constat documenté ou utiliser **Accept** après décision explicite de prise en charge. Ces statuts ont des sens différents. Ne pas décider selon la note. [Gestion officielle des problèmes](https://docs.sonarsource.com/sonarqube-cloud/managing-your-projects/issues/editing).

> Passage global intentionnel du catalogue aux codes français avant validation de chk_players_position. Le CASE conserve les postes non mappés. Le périmètre voulu couvre tous les joueurs historiques. V4 est déjà appliquée et sa somme de contrôle Flyway doit rester stable. Aucune modification rétroactive du SQL.

## Corrections locales

| Zone | Décision et preuve |
|---|---|
| Calendrier, compétitions, direct | La directive Angular `OverflowFocus` observe la taille et le contenu. Elle ajoute un arrêt de tabulation lorsqu’un axe déborde et pour les noms tronqués du tableau. Elle se déconnecte à la destruction. Les régions nommées, listes, styles de focus et commandes clavier natives subsistent. Les cibles programmatiques du résultat, des remplacements et des tirs gardent `tabindex="-1"`. Aucun rôle de bouton artificiel. |
| Commentaires radio | `live-match-radio-narrator.ts` parcourt chaque modèle vers l’avant au lieu de recommencer une recherche à chaque accolade. Tests des noms littéraux, variables répétées, absentes et de 100 000 accolades ouvertes. |
| Catalogue Python | `build_final_catalog.py` ne démarre la recherche d’un poste qu’au début d’une suite de majuscules. Aucun essai sur tous les suffixes d’une longue suite sans séparateur. Les tests couvrent les suffixes trompeurs, les doublons et le choix final. |
| Catalogue PowerShell | Les deux collecteurs reçoivent un bloc de requête injectable, transmis aussi par l’enrichissement. Les quatre tests de collecte injectent leurs simulations à chaque appel. Trois tests hors ligne vérifient les commandes HTTP par analyse syntaxique avant exécution. Cette vérification statique ne constitue pas un pare-feu. Aucune fonction ne porte le nom de la commande native. |
| Cache PowerShell | La reprise demandait six lectures simulées au lieu de trois. PowerShell 7 convertissait la date JSON en DateTime, puis la conversion en chaîne au format américain échouait en culture française. Le lecteur garde la date typée ou analyse la chaîne ISO en culture invariante. Test de reprise sous fr-FR. |

### Vérifications locales

- 110 tests Angular, six fichiers avec couverture V8. 101 chemins LCOV vérifiés. Edge, API simulées sur 127.0.0.1, 1440 × 810 puis 390 × 844. Avec Page suivante, les commentaires passent de 0 à 35 px, le classement de 0 à 368 px puis 371 px sur téléphone après remise en haut. Le focus reste dans la région. Sans débordement, ni le fil court ni le classement réduit n’ajoutent d’arrêt. Les redimensionnements et la destruction sont également couverts en test.
- 8 tests unitaires Java `AuthServiceTest` avec Mockito, sans base. JaCoCo 0.8.14 produit le XML pour 382 classes. Export de 143 JAR pour l’analyse. Ces rapports ciblés ne donnent pas la couverture générale.
- 7 tests Python dans `test_build_final_catalog.py`, 7 scripts PowerShell ciblés réussis. Vérification négative du garde statique sur le collecteur sans exécuter celui-ci. Aucune requête au fournisseur de football.
- `actionlint` 1.7.12 réussi. Le verrou npm ajoute le fournisseur de couverture V8 4.1.12 aligné sur Vitest et ses dépendances. L’audit de développement renvoie les onze mêmes paquets, une alerte élevée et dix modérées.

## Mise en service de la CI

Le workflow `.github/workflows/ci.yml` conserve les tests Angular, le build, le verify Spring Boot avec PostgreSQL de CI et le catalogue. Le profil Maven `coverage` active JaCoCo. La CI génère les deux rapports sans répéter les suites. Les artefacts de la même exécution sont conservés un jour. LCOV est rapporté à la racine du dépôt. Le job isolé Sonar vérifie les entrées, utilise l’historique complet, le JDK 25 et les classes compilées et attend le verdict du Quality Gate. Le secret n’est transmis qu’au scanner.

La variable `SONAR_CI_ENABLED` est une protection de bascule. Tant qu’elle est absente ou différente de `true`, le scanner CI ne démarre pas. Après activation, une PR interne vers main et chaque push sur main sont analysés. Un push de branche feature seul produit les rapports sans lancer une deuxième analyse. Les PR de forks et Dependabot ne reçoivent pas le secret. Ne pas utiliser `pull_request_target` pour contourner cette protection.

1. Dans SonarQube Cloud, vérifier le projet **Coach**, sa clé `MaloD25_Coach`, sa liaison GitHub et la clé exacte de l’organisation dans **Information** ou **Administration → Analysis Method → GitHub Actions**. Utiliser la clé technique, pas le nom d’affichage. Vérifier le droit **Execute Analysis**. Conserver **Sonar way** et les contrôles requis actuels.
2. Créer un jeton limité au projet si le plan le permet. Sinon, avec le compte GitHub autorisé, ouvrir **avatar → My account → Access Tokens → Personal Tokens**. Dans **Generate Tokens**, donner un nom dédié, choisir une expiration et cliquer sur **Generate Token**. Copier sa valeur une fois directement vers GitHub. Prévoir son renouvellement. [Documentation des jetons](https://docs.sonarsource.com/sonarqube-cloud/managing-your-account/managing-tokens).
3. Dans **GitHub → Coach → Settings → Secrets and variables → Actions → Secrets → New repository secret**, saisir le nom `SONAR_TOKEN`, coller la valeur et cliquer sur **Add secret**. Ne jamais la placer dans une variable ordinaire, une commande, un fichier ou une capture. [Documentation GitHub](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets).
4. Dans **Variables → New repository variable**, définir `SONAR_ORGANIZATION` avec la clé exacte. Laisser `SONAR_CI_ENABLED` absente ou à `false`. Vérifier les variables héritées de l’organisation. Sur le premier push de la branche avec ce workflow, vérifier les trois jobs historiques et les artefacts **angular-lcov** et **java-analysis**. Attendre la fin des analyses automatiques en cours.
5. Juste avant d’ouvrir la PR, dans le **projet** SonarCloud, sélectionner **Administration → Analysis Method → Automatic Analysis → OFF**. Puis passer `SONAR_CI_ENABLED` à `true` dans les variables du dépôt. Ouvrir la PR interne vers main. Si elle existe déjà, relancer **Actions → Coach CI → exécution pull_request → Re-run all jobs** avec le nouveau workflow. Vérifier que le job Sonar est exécuté. Un job ignoré ne valide pas la bascule. [Bascule et LCOV](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/test-coverage/javascript-typescript-test-coverage).
6. Vérifier l’import LCOV et **JaCoCo XML Report Importer**, les chemins non résolus, les avertissements Java, les annotations de PR et le SHA. Dans **Measures → Coverage**, contrôler séparément les sources Angular et Java. Une PR sans lignes nouvelles exécutables peut ne pas afficher de taux sur le nouveau code. Vérifier le verdict Sonar way et les contrôles GitHub avant fusion. Contrôler ensuite le premier push sur main, les deux avertissements initiaux et le détail des problèmes restants par règle, fichier et gravité.
7. En cas d’échec technique, ne pas fusionner. Remettre `SONAR_CI_ENABLED` à `false`, attendre la fin de tout scanner CI, puis réactiver l’analyse automatique du projet. Vérifier une nouvelle analyse sur la révision concernée. Ne jamais faire fonctionner les deux modes simultanément ni changer de mode pour neutraliser un Quality Gate en échec.

### Validation complète par le responsable

Depuis la racine, avec Node 24, npm, JDK 25 et l’environnement de tests PostgreSQL isolé habituel. Ne jamais cibler la base de développement. `npm ci` réinstalle les modules à partir du verrou.

```powershell
Push-Location frontend
npm ci --ignore-scripts
npm test -- --watch=false --coverage --coverage-reporters=lcov
npm run build
Get-Item coverage/coach-frontend/lcov.info
Pop-Location

Push-Location backend
.\mvnw.cmd --batch-mode -Pcoverage clean verify
Get-Item target/site/jacoco/jacoco.xml
Pop-Location
```

Arrêter en cas d’erreur. Transmettre uniquement les totaux de tests, le résultat du build, la présence et la taille des rapports, les avertissements anonymisés et le verdict distant. Les suites complètes, le build final et l’analyse distante restent à confirmer.
