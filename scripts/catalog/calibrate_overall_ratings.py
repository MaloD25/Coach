"""Compare variant B with a contextual level and a bounded performance adjustment."""

import argparse
from collections import Counter, defaultdict
import csv
from itertools import combinations
import json
import math
from pathlib import Path
from statistics import mean, median
from urllib.parse import urlsplit

from finalize_overall_ratings import (
    HEADERS, PUBLISHED, REGISTRY, catalog_ids, finalize, read_registry, review_values, validated_overrides,
)
from preview_overall_ratings import (
    SEASONS, TIERS, catalog_cache, catalog_file, catalog_output, compare, configuration, load_inputs,
    number, read_json, round_coach, standings, tier,
)

ANCHORS = [(50, 50), (60, 60), (70, 70), (75, 75), (80, 80), (85, 86), (88, 89),
           (90, 92), (91, 94), (95, 98), (100, 100)]
LEAGUES = {39, 61, 78, 135, 140}
EUROPE = {2: 1, 3: 0.55, 848: 0.35}
FEATURES = {
    # Descriptive name: prior coefficient, lower bound, upper bound.
    "intercept": (58, 54, 64),
    "experience": (7, 3, 10),
    "minutes": (6, 3, 10),
    "starts": (5, 2, 8),
    "club": (11, 6, 15),
    "elite": (8, 3, 12),
    "role": (2, 0, 3),
}
REGULARIZATION = 0.25
EA_DATABASE = "https://www.ea.com/games/ea-sports-fc/ratings"
EA_TERMS = "https://www.ea.com/legal/user-agreement"
EA_MIRROR = "https://github.com/LakshmiKanth11/EA_FC_ANALYSIS#source--legal"


def clamp(value, lower=0, upper=1):
    return max(lower, min(upper, value))


def coach_reference(rating):
    if rating <= ANCHORS[0][0]:
        return ANCHORS[0][1]
    for (low, start), (high, end) in zip(ANCHORS, ANCHORS[1:]):
        if rating <= high:
            return start + (rating - low) / (high - low) * (end - start)
    return ANCHORS[-1][1]


def hybrid(reference, performance, rated_minutes, threshold=900):
    if performance is None or rated_minutes <= 90:
        return reference, 0.0
    reliability = clamp((rated_minutes - 90) / (threshold - 90))
    adjustment = clamp(0.20 * (performance - reference), -2, 2) * reliability
    return clamp(reference + adjustment, 0, 100), adjustment


def club_context(cache, ranks):
    games = defaultdict(list)
    continental = defaultdict(float)
    seen = set()
    for path in sorted(cache.glob("v1-fixtures-from=*-league=*-season=*-status=FT-AET-PEN-to=*.json")):
        for item in read_json(path, root=cache)["payload"]["response"]:
            league, fixture = item["league"], item["fixture"]
            season, competition = league["season"], league["id"]
            if season not in SEASONS or competition not in LEAGUES | EUROPE.keys() or fixture["id"] in seen:
                continue
            seen.add(fixture["id"])
            home, away = (item["teams"][side]["id"] for side in ("home", "away"))
            if competition in EUROPE:
                stage = league["round"] or ""
                progress = 0.60 if stage.startswith("League Stage") else {
                    "Round of 32": 0.65, "Round of 16": 0.75, "Quarter-finals": 0.85,
                    "Semi-finals": 0.95, "Final": 1.0,
                }.get(stage, 0)
                for club in (home, away):
                    key = (season, club)
                    continental[key] = max(continental[key], progress * EUROPE[competition])
            elif season == 2025 and fixture["status"]["short"] == "FT":
                home_goals, away_goals = (item["goals"][side] for side in ("home", "away"))
                if home_goals is not None and away_goals is not None:
                    games[competition, home].append(3 if home_goals > away_goals else int(home_goals == away_goals))
                    games[competition, away].append(3 if away_goals > home_goals else int(home_goals == away_goals))
    domestic_2025 = {key: clamp((mean(points) - 0.75) / 1.65)
                     for key, points in games.items() if len(points) >= 17}
    domestic_2026 = {key: 1 - (rank - 1) / (size - 1) for key, (rank, size) in ranks.items() if size > 1}
    contexts = {}
    for key in domestic_2025.keys() | domestic_2026.keys():
        old, current = domestic_2025.get(key), domestic_2026.get(key)
        strength = 0.70 * old + 0.30 * current if old is not None and current is not None else (
            old if current is None else current)
        club = key[1]
        european = max(continental[2025, club], continental[2026, club])
        contexts[key] = (strength, european)
    return contexts


def contextual_features(player, row, contexts, centers):
    season_minutes = dict.fromkeys(SEASONS, 0)
    season_starts = dict.fromkeys(SEASONS, 0)
    weighted_club = weighted_elite = weighted_time = 0
    for block in player["statistics"]:
        year, league = block["season"], block["apiCompetitionId"]
        if year not in SEASONS or league not in LEAGUES:
            continue
        games = block["data"]["games"]
        minutes = max(0, number(games.get("minutes")) or 0)
        starts = max(0, number(games.get("lineups")) or 0)
        season_minutes[year] += minutes
        season_starts[year] += starts
        strength, elite = contexts.get((league, block["apiClubId"]), (0.50, 0))
        weight = minutes * (1 if year == 2025 else 1.5)
        weighted_time += weight
        weighted_club += weight * strength
        weighted_elite += weight * elite
    current_strength, current_elite = contexts.get((row["league_id"], row["club_id"]), (0.50, 0))
    strength = 0.65 * weighted_club / weighted_time + 0.35 * current_strength if weighted_time else current_strength
    elite = 0.80 * weighted_elite / weighted_time + 0.20 * current_elite if weighted_time else current_elite
    minutes = (0.65 * clamp(season_minutes[2025] / 2600) + 0.35 * clamp(season_minutes[2026] / 1260))
    starts = (0.65 * clamp(season_starts[2025] / 28) + 0.35 * clamp(season_starts[2026] / 14))
    age = number(row["age"])
    maturity = clamp((age - 17) / 10) if age is not None else 0.35
    measured_experience = clamp(sum(season_minutes.values()) / 2800)
    center = centers.get(row["family"])
    relative = (clamp((row["raw_a"] - center) / 12, -1, 1)
                * clamp(sum(row[f"rated_minutes_{year}"] for year in SEASONS) / 1800)
                if row["B"] is not None and center is not None else 0)
    return {
        "intercept": 1,
        "experience": 0.60 * maturity + 0.40 * measured_experience,
        "minutes": minutes,
        "starts": starts,
        "club": strength * (0.15 + 0.85 * minutes),
        "elite": elite * starts,
        "role": relative,
    }


def role_centers(rows):
    roles = defaultdict(list)
    for row in rows:
        if row["family"] and row["B"] is not None and max(row[f"rated_minutes_{year}"] for year in SEASONS) >= 900:
            roles[row["family"]].append(row["raw_a"])
    return {family: median(ratings) for family, ratings in roles.items() if len(ratings) >= 20}


def train(rows, benchmark):
    samples = [(row["features"], coach_reference(benchmark[row["id"]]["rating"]))
               for row in rows if row["id"] in benchmark and benchmark[row["id"]]["split"] == "calibration"]
    weights = {key: prior for key, (prior, _, _) in FEATURES.items()}
    if not samples:
        return weights
    # Coordinate descent on a bounded ridge regression. Validation rows never enter the fit.
    for _ in range(600):
        largest_step = 0
        for key, (prior, low, high) in FEATURES.items():
            residuals = [target - sum(weights[k] * value for k, value in features.items() if k != key)
                         for features, target in samples]
            numerator = sum(features[key] * error for (features, _), error in zip(samples, residuals))
            divisor = sum(features[key] ** 2 for features, _ in samples)
            new = clamp((numerator + REGULARIZATION * prior) / (divisor + REGULARIZATION), low, high)
            largest_step = max(largest_step, abs(new - weights[key]))
            weights[key] = new
        if largest_step < 1e-8:
            break
    return weights


def load_reference(path, ids, *, benchmark=False):
    if path is None:
        return {}
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        rows = list(reader)
    required = {"id", "base_overall", "source"} | ({"split", "profile"} if benchmark else set())
    if not required <= set(reader.fieldnames or ()):
        raise ValueError(f"Colonnes requises dans {path.name} : {', '.join(sorted(required))}.")
    values = validated_overrides(((row["id"], row["base_overall"]) for row in rows), ids)
    if any(not row["source"] or not 1 <= values[row["id"]] <= 100 for row in rows):
        raise ValueError("Chaque référence doit avoir une provenance et une note de base de 1 à 100.")
    if benchmark:
        if {row["split"] for row in rows} != {"calibration", "validation"}:
            raise ValueError("Prévoir des joueurs distincts en calibration et en validation.")
        if any(urlsplit(row["source"]).hostname != "www.ea.com" or not row["profile"] for row in rows):
            raise ValueError("Chaque valeur témoin doit indiquer sa page officielle EA et son profil.")
    return {row["id"]: {"rating": values[row["id"]], **{key: row[key] for key in required - {"id", "base_overall"}}}
            for row in rows}


def evaluate(row, weights, licensed, threshold):
    performance = row["B"]
    rated = sum(row[f"rated_minutes_{year}"] for year in SEASONS)
    contextual = clamp(sum(weights[key] * value for key, value in row["features"].items()), 0, 100)
    independent, delta = hybrid(contextual, performance, rated, threshold)
    row.update(contextual=contextual, independent=round_coach(independent), independent_delta=delta)
    if licensed is not None:
        reference = coach_reference(licensed["rating"])
        source = "Référence individuelle autorisée"
    elif row["published_rating"] is not None and max(row[f"rated_minutes_{year}"] for year in SEASONS) < threshold:
        reference = row["published_rating"]
        source = "Historique conservé"
        performance = None
    else:
        reference = contextual
        source = "Estimation contextuelle"
    score, adjustment = hybrid(reference, performance, rated, threshold)
    row.update(reference=reference, adjustment=adjustment, proposed=round_coach(score), proposed_source=source)


def metrics(records, field):
    pairs = [(target, row[field]) for row, target in records if row[field] is not None]
    if not pairs:
        return "—"
    errors = [abs(reference - score) for reference, score in pairs]
    comparable = [(a - b, u - v) for (a, u), (b, v) in combinations(pairs, 2) if a != b]
    concordance = (mean(1 if expected * actual > 0 else 0.5 if actual == 0 else 0
                        for expected, actual in comparable) if comparable else None)
    order = f"{concordance:.0%}" if concordance is not None else "—"
    return f"{len(errors)} / {mean(errors):.2f} / {sum(error >= 5 for error in errors)} / {order}"


def comparison_report(rows, benchmark, weights):
    lines = [
        "# CAT-05C.2 — Comparaison des notes générales", "",
        f"{len(rows)} joueurs. [Notes de base officielles FC 27]({EA_DATABASE}) · "
        f"[Conditions EA]({EA_TERMS}) · [Provenance du miroir examiné]({EA_MIRROR}).", "",
        "Les notes publiques servent d’échantillon de comparaison. Le modèle indépendant estime un niveau Coach "
        "avec les seules données locales au moment de noter un joueur. Les coefficients sont calibrés sur le "
        "groupe prévu à cet effet. Le groupe de validation reste hors du calcul des coefficients. "
        "Cet échantillon de profils choisis ne permet pas d’estimer une précision moyenne sur les 2 977 joueurs.", "",
        "## Raretés sur l’ensemble du catalogue", "",
        "| Rareté | B brute | CAT-05D automatique | Nouveau automatique | Nouveau avec registre |",
        "| --- | ---: | ---: | ---: | ---: |",
    ]
    for label in [*(label for _, label in TIERS), "Sans note"]:
        lines.append("| " + " | ".join([label, *(str(sum(tier(row[field]) == label for row in rows))
                                                for field in ("B", "automatic", "proposed", "new_final"))]) + " |")
    counts = Counter(row["proposed_source"] for row in rows)
    lines.extend(["", *(f"- {count} — {source}" for source, count in sorted(counts.items())),
                  f"- {sum(row['manual'] is not None for row in rows)} corrections validées appliquées.", "",
                  "## Validation sur les notes EA converties dans l’échelle Coach", "",
                  "Chaque cellule présente le nombre de joueurs comparés, l’écart moyen absolu, le nombre d’écarts "
                  "d’au moins cinq points et la concordance sur les paires dont le niveau témoin diffère. "
                  "Une égalité prédite vaut une demi-concordance. Les colonnes principales utilisent les mêmes "
                  "joueurs que B. La simulation hybride avec le témoin EA comme entrée est mécanique.", "",
                  "| Échantillon | B | CAT-05D | Modèle indépendant | Proposition | Hybride avec témoin EA |",
                  "| --- | --- | --- | --- | --- | --- |"])
    for split in ("calibration", "validation"):
        cohort = [row for row in rows if row["id"] in benchmark and benchmark[row["id"]]["split"] == split]
        groups = [("Joueurs avec B", [row for row in cohort if row["B"] is not None]),
                  ("Sans B", [row for row in cohort if row["B"] is None])]
        if split == "validation":
            groups += [
                (label, [row for row in cohort if row["B"] is not None and select(row)])
                for label, select in (
                    ("Élite mondiale", lambda row: benchmark[row["id"]]["profile"] == "Élite mondiale"),
                    ("Grands clubs", lambda row: "grand club" in benchmark[row["id"]]["profile"].lower()),
                    ("Clubs intermédiaires", lambda row: "intermédiaire" in benchmark[row["id"]]["profile"]),
                    ("Jeunes (≤ 21 ans)", lambda row: (number(row["age"]) or 100) <= 21),
                    ("Rotations et peu de minutes", lambda row: any(
                        tag in benchmark[row["id"]]["profile"].lower() for tag in ("rotation", "peu de minutes"))),
                    ("Gardiens", lambda row: row["family"] == "Goalkeeper"),
                    ("Défenseurs", lambda row: row["family"] == "Defender"),
                )
            ]
        for group, records in groups:
            if not records:
                continue
            pairs = [(row, row["target"]) for row in records]
            lines.append(f"| {split} / {group} | " + " | ".join(
                metrics(pairs, field) for field in ("B", "automatic", "independent", "proposed", "ea_hybrid")) + " |")
    lines.extend(["", "## Détail des joueurs témoins", "",
                  "| Groupe | Profil | Joueur | Cible Coach | B | Modèle indépendant | Proposition | Écart | Hybride EA |",
                  "| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |"])
    for row in rows:
        sample = benchmark.get(row["id"])
        if sample:
            target = row["target"]
            lines.append(f"| {sample['split']} | {sample['profile']} | [{row['name']}]({sample['source']}) | "
                         f"{target:.1f} | {row['B'] if row['B'] is not None else '—'} | "
                         f"{row['independent']} | {row['proposed']} | {row['proposed'] - target:+.1f} | {row['ea_hybrid']} |")
    lines.extend(["", "## Les 30 premières notes proposées", "",
                  "| Rang | Joueur | Club | B | Nouveau |", "| ---: | --- | --- | ---: | ---: |"])
    ranked = sorted(rows, key=lambda row: (-row["new_final"], -row["reference"], int(row["id"])))
    for index, row in enumerate(ranked[:30], 1):
        lines.append(f"| {index} | {row['name']} | {row['club']} | {row['B']} | {row['new_final']} |")
    lines.extend(["", "## Coefficients", "", "```json", json.dumps(weights, indent=2), "```", ""])
    return "\n".join(lines)


def write_comparison_csv(path, rows):
    feature_columns = {key: "club_strength" if key == "club" else key for key in FEATURES}
    fields = ["id", "coach_key", "name", "age", "nationality", "league", "club", "position", "family",
              "api_2025", "api_2026", "rated_minutes_2025", "rated_minutes_2026", "B", "published_rating",
              "automatic", "contextual", "independent", "reference", "adjustment", "proposed", "proposed_source",
              "manual", "new_final", "new_rarity", *feature_columns.values()]
    with path.open("x", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields, extrasaction="ignore", delimiter=";")
        writer.writeheader()
        for row in rows:
            exported_features = {column: row["features"][key] for key, column in feature_columns.items()}
            writer.writerow(row | exported_features)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ("catalog", "positions", "cache", "output"):
        parser.add_argument(f"--{option}", type=Path, required=True)
    parser.add_argument("--benchmark", type=Path)
    parser.add_argument("--licensed-reference", type=Path, help="Fichier local dont l’utilisation a été autorisée.")
    parser.add_argument("--model", type=Path, help="Coefficients exportés lors d’une calibration précédente.")
    args = parser.parse_args()
    try:
        cache = catalog_cache(args.cache)
        output = catalog_output(args.output, cache)
        players, history, positions = load_inputs(args.catalog, args.positions, PUBLISHED)
        ids = catalog_ids(players)
        overrides = read_registry(REGISTRY, ids)
        benchmark = load_reference(catalog_file(args.benchmark, ".csv") if args.benchmark else None, ids, benchmark=True)
        licensed = load_reference(catalog_file(args.licensed_reference, ".csv") if args.licensed_reference else None, ids)
        if benchmark.keys() & licensed.keys():
            raise ValueError("Les joueurs témoins doivent rester distincts des références individuelles injectées.")
        cfg = configuration(None)
        threshold = cfg["reliable_minutes"]
        ranks = standings(cache)
        rows, _ = compare(players, ranks, history, positions, cfg)
        finalize(rows, players, overrides, threshold)
        contexts = club_context(cache, ranks)
        centers = role_centers(rows)
        for player, row in zip(players, rows, strict=True):
            row["features"] = contextual_features(player, row, contexts, centers)
        weights = read_json(args.model) if args.model else train(rows, benchmark)
        if weights.keys() != FEATURES.keys() or any(
                type(weights[key]) not in (int, float) or not math.isfinite(weights[key])
                or not low <= weights[key] <= high
                for key, (_, low, high) in FEATURES.items()):
            raise ValueError("Coefficients de notation invalides.")
        for row in rows:
            ident = row["id"]
            evaluate(row, weights, licensed.get(ident), threshold)
            row["manual"] = overrides.get(ident)
            row["new_final"] = overrides.get(ident, row["proposed"])
            row["new_rarity"] = tier(row["new_final"])
            if ident in benchmark:
                row["target"] = coach_reference(benchmark[ident]["rating"])
                total_rated = sum(row[f"rated_minutes_{year}"] for year in SEASONS)
                row["ea_hybrid"] = round_coach(hybrid(row["target"], row["B"], total_rated, threshold)[0])
        output.mkdir()
        write_comparison_csv(output / "comparatif.csv", rows)
        (output / "rapport.md").write_text(comparison_report(rows, benchmark, weights), encoding="utf-8")
        (output / "modele.json").write_text(json.dumps(weights, indent=2) + "\n", encoding="utf-8")
        workbook = {
            "title": "Notes générales 2026-2027 — CAT-05C.2",
            "headers": HEADERS,
            "tiers": TIERS,
            "rows": [review_values(row | {"automatic": row["proposed"], "source": row["proposed_source"]}, row["manual"])
                     for row in rows],
        }
        (output / "revue.json").write_text(json.dumps(workbook, ensure_ascii=False), encoding="utf-8")
        print(output)
    except (ValueError, KeyError, OSError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
