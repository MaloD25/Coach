"""CAT-05C. Read local exports and write a comparison outside the repository."""

import argparse
from bisect import bisect_right
from collections import Counter
import csv
import json
import math
import os
from pathlib import Path
from statistics import mean, median
from tempfile import gettempdir


SEASONS = (2025, 2026)
SCRIPT_DIR = Path(__file__).resolve().parent
REPO = SCRIPT_DIR.parents[1]
PUBLISHED_DIR = REPO / "backend/src/main/resources/catalog"
VARIANTS = "ABC"
ANCHORS = [(5, 45), (5.5, 55), (6, 64), (6.4, 69), (6.6, 73), (6.8, 77),
           (7, 81), (7.2, 85), (7.4, 88), (7.6, 91), (7.8, 94), (8, 96), (8.5, 99), (10, 100)]
TIERS = [(69, "Tkt"), (78, "Rookie"), (85, "Titulaire"), (91, "Star"), (100, "Goat")]
FAMILIES = {"Goalkeeper": "Gardiens", "Defender": "Défenseurs", "Midfielder": "Milieux", "Attacker": "Attaquants"}
AUDIT_IDS = ("9", "184", "212", "217", "226", "278", "280", "290", "502", "629", "730", "762",
             "1100", "1460", "1622", "2930", "10009", "19617", "22090", "22221", "30558", "31010",
             "41157", "47380", "128384", "129718", "133609", "386828", "925", "2598")
DEFAULTS = {
    "weights": {"2025": 0.6, "2026": 0.4},
    "reliable_minutes": 900,
    "shrink_small_samples": True,
    "minimum_rating_2026": 5,
    "club_bonus_minutes": 900,
    "club_bands": [[0.10, 4], [0.25, 3], [0.50, 2], [0.75, 1], [1, 0]],
    "family_fraction": 0.5,
    "family_cap": 2,
    "family_minimum_players": 20,
}


def workspace_roots():
    configured = os.environ.get("COACH_CATALOG_ROOTS", "").split(os.pathsep)
    onedrive = [os.environ.get(name) for name in ("OneDrive", "OneDriveConsumer", "OneDriveCommercial")]
    return [Path(gettempdir()), *(Path(value) for value in [*onedrive, *configured] if value)]


def scoped_path(path, roots, *, must_exist=True):
    absolute = Path(os.path.abspath(path))
    for root in roots:
        if not root.is_absolute() or not root.is_dir():
            continue
        trusted = root.resolve()
        if trusted == trusted.parent:
            continue
        if absolute.is_relative_to(root) or absolute.is_relative_to(trusted):
            resolved = absolute.resolve(strict=must_exist)
            if resolved.is_relative_to(trusted):
                return resolved
    raise ValueError("Chemin hors des répertoires autorisés pour le catalogue.")


def catalog_cache(path):
    roots = workspace_roots()
    if local_data := os.environ.get("LOCALAPPDATA"):
        roots.append(Path(local_data) / "Coach/catalog-cache")
    directory = scoped_path(path, roots)
    if not directory.is_dir():
        raise ValueError("Un répertoire de cache est requis.")
    return directory


def catalog_output(path, cache):
    directory = scoped_path(path, workspace_roots(), must_exist=False)
    if any(directory.is_relative_to(root) for root in (REPO, cache)):
        raise ValueError("L’export doit être hors du dépôt et du cache.")
    return directory


def catalog_file(path, suffix, *, root=None):
    source = Path(path)
    if source.suffix.lower() != suffix:
        raise ValueError(f"Un fichier {suffix} est requis.")
    roots = [root] if root is not None else [*workspace_roots(), SCRIPT_DIR, PUBLISHED_DIR]
    resolved = scoped_path(source, roots)
    if source.is_symlink() or resolved.suffix.lower() != suffix or not resolved.is_file():
        raise ValueError(f"Un fichier {suffix} ordinaire est requis.")
    return resolved


def read_json(path, *, root=None):
    return json.loads(catalog_file(path, ".json", root=root).read_text(encoding="utf-8-sig"))


def number(value):
    if isinstance(value, bool):
        return None
    try:
        parsed = float(value)
    except (ValueError, TypeError):
        return None
    return parsed if math.isfinite(parsed) else None


def round_coach(score):
    return math.floor(max(0, min(100, score)) + 0.5)


def coach_scale(score):
    index = bisect_right([point for point, _ in ANCHORS], score)
    if index == 0:
        return ANCHORS[0][1]
    if index == len(ANCHORS):
        return ANCHORS[-1][1]
    low, high = ANCHORS[index - 1:index + 1]
    return low[1] + (score - low[0]) / (high[0] - low[0]) * (high[1] - low[1])


def tier(score):
    return next(label for ceiling, label in TIERS if score <= ceiling) if score is not None else "Sans note"


def configuration(path):
    custom = read_json(path) if path else {}
    unknown = custom.keys() - DEFAULTS.keys()
    if unknown:
        raise ValueError(f"Paramètres inconnus : {', '.join(sorted(unknown))}")
    cfg = {**DEFAULTS, **custom}
    weights = cfg["weights"]
    bands = cfg["club_bands"]
    limits = [limit for limit, _ in bands]
    values = [*weights.values(), *(cfg[key] for key in DEFAULTS
                                   if key not in {"weights", "club_bands", "shrink_small_samples"}),
              *(value for band in bands for value in band)]
    if (any(number(value) is None or not isinstance(value, (int, float)) for value in values)
            or weights.keys() != {"2025", "2026"} or min(weights.values()) <= 0
            or not isinstance(cfg["shrink_small_samples"], bool)
            or cfg["reliable_minutes"] <= 0 or cfg["club_bonus_minutes"] <= 0
            or not 0 <= cfg["minimum_rating_2026"] <= 10
            or not 0 <= cfg["family_fraction"] <= 1 or cfg["family_cap"] < 0
            or cfg["family_minimum_players"] < 1
            or not limits or limits != sorted(set(limits)) or limits[0] <= 0 or limits[-1] != 1
            or any(bonus < 0 for _, bonus in bands)):
        raise ValueError("Paramètres de notation invalides.")
    return cfg


def standings(cache):
    results = {}
    for path in sorted(cache.glob("v1-standings-league=*-season=2026.json")):
        for item in read_json(path, root=cache)["payload"]["response"]:
            league = item["league"]
            if league["season"] != 2026:
                raise ValueError(f"Saison de classement inattendue dans {path.name}.")
            for group in league["standings"]:
                for club in group:
                    rank = club["rank"]
                    key = (league["id"], club["team"]["id"])
                    if not 1 <= rank <= len(group) or key in results:
                        raise ValueError(f"Classement ambigu ou invalide dans {path.name}.")
                    results[key] = (rank, len(group))
    return results


def ratings_for(player, club_ranks, cfg):
    club = player["currentClub"]
    league = player["currentLeague"]
    row = {
        "id": player["apiPlayerId"], "name": player["displayName"], "coach_key": player.get("coachKey"),
        "club": club["name"], "club_id": club["apiClubId"], "league": league["name"], "league_id": league["apiLeagueId"],
        "family": player.get("genericPosition"), "age": (player.get("profile") or {}).get("age"),
        "low_2026": 0, "low_minutes_2026": 0, "low_values_2026": "", "zero_rating_blocks": 0,
        "unusable_rating_blocks": 0, "current_club_minutes": 0,
    }
    weighted_scores = []
    seen = set()
    low_values = []
    for year in SEASONS:
        rated = []
        for block in player["statistics"]:
            if block["season"] != year:
                continue
            key = (year, block["apiCompetitionId"], block["apiClubId"])
            if key in seen:
                raise ValueError(f"Bloc statistique dupliqué pour {row['id']} : {key}.")
            seen.add(key)
            games = block["data"]["games"]
            api = number(games.get("rating"))
            minutes = number(games.get("minutes"))
            played = minutes if minutes is not None and minutes > 0 else 0
            if key == (2026, row["league_id"], row["club_id"]):
                row["current_club_minutes"] = played
            if api == 0:
                row["zero_rating_blocks"] += 1
            if year == 2026 and api is not None and 0 < api < cfg["minimum_rating_2026"]:
                row["low_2026"] += 1
                row["low_minutes_2026"] += played
                low_values.append(str(api))
            elif api is not None and 0 < api <= 10 and played:
                rated.append((api, played))
            else:
                row["unusable_rating_blocks"] += 1
        minutes = sum(duration for _, duration in rated)
        api = sum(score * duration for score, duration in rated) / minutes if minutes else None
        reliability = min(minutes / cfg["reliable_minutes"], 1)
        weight = cfg["weights"][str(year)] * reliability
        row.update({f"api_{year}": api, f"rated_minutes_{year}": minutes, f"reliability_{year}": reliability,
                    f"weight_{year}": weight})
        if weight:
            weighted_scores.append((api, weight))
    row["low_values_2026"] = " | ".join(low_values)
    total_weight = sum(weight for _, weight in weighted_scores)
    performance = sum(api * weight for api, weight in weighted_scores) / total_weight if total_weight else None
    for year in SEASONS:
        row[f"weight_{year}"] = row[f"weight_{year}"] / total_weight if total_weight else None
    rank = club_ranks.get((row["league_id"], row["club_id"]))
    row["club_rank"], row["league_clubs"] = rank if rank else (None, None)
    bonus = next(value for limit, value in cfg["club_bands"] if rank[0] / rank[1] <= limit) if rank else 0
    row["club_bonus_full"] = bonus
    row["club_bonus"] = bonus * min(row["current_club_minutes"] / cfg["club_bonus_minutes"], 1)
    row["api_weighted"] = performance
    row["combined_reliability"] = min(sum(row[f"rated_minutes_{year}"] for year in SEASONS) / cfg["reliable_minutes"], 1)
    return row


def compare(players, club_ranks, history, positions, cfg):
    rows = [ratings_for(player, club_ranks, cfg) for player in players]
    if len({row["id"] for row in rows}) != len(rows):
        raise ValueError("Identifiants joueurs dupliqués.")
    reference = [row for row in rows if row["family"] in FAMILIES and row["api_weighted"] is not None
                 and max(row[f"reliability_{year}"] for year in SEASONS) == 1]
    reference_api = median(row["api_weighted"] for row in reference) if reference else None
    for row in rows:
        api = row["api_weighted"]
        row["reference_api"] = reference_api
        if api is not None and reference_api is not None and cfg["shrink_small_samples"]:
            reliability = row["combined_reliability"]
            api = reliability * api + (1 - reliability) * reference_api
        row["api_combined"] = api
        row["raw_a"] = coach_scale(api) if api is not None else None
    center = mean(row["raw_a"] for row in reference) if reference else 0
    corrections = {}
    for family in FAMILIES:
        scores = [row["raw_a"] for row in reference if row["family"] == family]
        shift = (center - mean(scores)) * cfg["family_fraction"] if len(scores) >= cfg["family_minimum_players"] else 0
        cap = cfg["family_cap"]
        corrections[family] = (len(scores), max(-cap, min(cap, shift)))
    for row in rows:
        row["position"] = positions.get(row["id"])
        row["published_rating"] = history.get(row["coach_key"])
        row["family_adjustment"] = corrections.get(row["family"], (0, 0))[1]
        raw = row["raw_a"]
        scores = (raw, None if raw is None else raw + row["club_bonus"],
                  None if raw is None else raw + row["club_bonus"] + row["family_adjustment"])
        for variant, score in zip(VARIANTS, scores):
            final = None if score is None else round_coach(score)
            row[variant] = final
            row[f"rarity_{variant}"] = tier(final)
            row[f"delta_{variant}"] = final - row["published_rating"] if final is not None and row["published_rating"] is not None else None
        row["flags"] = " | ".join(label for condition, label in (
            (row["low_2026"], "note 2026 écartée sous le seuil"),
            (row["A"] is None, "sans note exploitable"),
            (row["A"] is not None and max(row[f"rated_minutes_{year}"] for year in SEASONS) < 90, "moins de 90 minutes notées par saison"),
            (row["club_rank"] is None, "classement indisponible"),
            (row["family"] not in FAMILIES, "famille inconnue"),
            (row["api_2025"] is not None and row["api_2026"] is not None
             and abs(row["api_2025"] - row["api_2026"]) >= 1, "écart intersaison ≥ 1 point API"),
            (row["delta_A"] is not None and abs(row["delta_A"]) >= 8, "écart A ≥ 8 points avec la note publiée"),
            (100 in (row["B"], row["C"]), "note plafonnée ou arrondie à 100"),
        ) if condition)
    return rows, corrections


def display(value, digits=None):
    if value is None:
        return "—"
    return f"{value:.{digits}f}".replace(".", ",") if digits is not None else str(value)


def markdown(rows, corrections, cfg, audit_ids):
    lines = ["# CAT-05C — Comparaison provisoire", "",
             "Le CSV compagnon contient les valeurs par saison, les pondérations normalisées, les bonus, les écarts et les alertes.", "",
             "Chaque moyenne de saison est pondérée par les minutes notées. Le poids de référence de la saison est "
             "multiplié par sa fiabilité, puis les poids disponibles sont normalisés. L’atténuation des petits échantillons, "
             "si activée, combine cette moyenne avec la médiane de référence au prorata des minutes notées.",
             "",
             "- **A** interpole cette performance entre les points d’ancrage validés.",
             "- **B** ajoute à A avant arrondi le bonus de rang, réduit selon les minutes 2026 au club actuel en championnat.",
             "- **C** ajoute à B avant arrondi une fraction bornée de l’écart entre les moyennes globale et par famille fiable.",
             "",
             "## Paramètres", "", "```json", json.dumps(cfg, indent=2), "```", "",
             "## Couverture et contrôles", ""]

    def table(headers, values):
        lines.extend(["| " + " | ".join(headers) + " |", "| " + " | ".join("---" for _ in headers) + " |"])
        lines.extend("| " + " | ".join(str(value).replace("|", " / ").replace("\n", " ") for value in values_row) + " |"
                     for values_row in values)
        lines.append("")

    with_rating = [row for row in rows if row["A"] is not None]
    missing = [row for row in rows if row["A"] is None]
    filtered = [row for row in rows if row["low_2026"]]
    lines.extend([f"- {len(rows)} joueurs, {len(with_rating)} avec note et {len(missing)} sans note après filtrage.",
                  f"- {sum(row['api_2025'] is not None for row in rows)} notes valides en 2025 et "
                  f"{sum(row['api_2026'] is not None for row in rows)} en 2026.",
                  f"- {sum(row['low_2026'] for row in rows)} blocs 2026 sous le seuil chez {len(filtered)} joueurs. "
                  f"{sum(row['A'] is None for row in filtered)} de ces joueurs restent sans note.",
                  f"- {sum(row['zero_rating_blocks'] for row in rows)} blocs à zéro exclus. Les autres blocs invalides "
                  "ou sans temps de jeu sont comptés dans le CSV.",
                  f"- Médiane de référence pour les petits échantillons : {display(rows[0]['reference_api'], 3)} sur 10.",
                  ""])
    table(["Famille", "Référence fiable", "Correction C"], (
        (FAMILIES[family], count, display(adjustment, 2)) for family, (count, adjustment) in corrections.items()))
    lines.extend(["## Raretés", ""])
    rarity = {key: Counter(row[f"rarity_{key}"] for row in rows) for key in VARIANTS}
    table(["Rareté", *VARIANTS], ((label, *(counts[label] for counts in rarity.values()))
                                 for label in [*(label for _, label in TIERS), "Sans note"]))
    by_id = {row["id"]: row for row in rows}
    lines.extend(["## Échantillon de l’audit", ""])
    table(["Joueur", "Club", "Poste", "API 2025", "API 2026", *VARIANTS], (
        (row["name"], row["club"], display(row["position"]), display(row["api_2025"], 2), display(row["api_2026"], 2),
         *(display(row[key]) for key in VARIANTS)) for ident in audit_ids if (row := by_id.get(ident))))

    def top(players, count):
        ranks = [sorted(players, key=lambda row: (-row[key], -row["api_combined"], int(row["id"])))[:count]
                 for key in VARIANTS]
        table(["Rang", *VARIANTS], ((index, *(f"{row['name']} ({row['club']}) · {row[key]}"
                                              for key, row in zip(VARIANTS, group)))
                                     for index, group in enumerate(zip(*ranks), 1)))

    lines.extend(["## 30 meilleurs joueurs", ""])
    top(with_rating, 30)
    for family, label in FAMILIES.items():
        lines.extend([f"## 10 meilleurs : {label.lower()}", ""])
        top([row for row in with_rating if row["family"] == family], 10)

    for label, key in (("championnat", "league_id"), ("club", "club_id")):
        lines.extend([f"## Moyennes par {label}", ""])
        groups = {}
        for row in rows:
            groups.setdefault(row[key], []).append(row)
        sorted_groups = sorted(groups.values(), key=lambda group: (group[0]["league"], group[0]["club"]))
        table(["Groupe", "Notés / joueurs", *VARIANTS], (
            (group[0]["league"] if key == "league_id" else f"{group[0]['club']} ({group[0]['league']})",
             f"{len(scored)} / {len(group)}", *(display(mean(row[variant] for row in scored), 2) if scored else "—"
                                              for variant in VARIANTS))
            for group in sorted_groups for scored in [[row for row in group if row["A"] is not None]]))
    lines.extend(["## Comparaison aux notes publiées", ""])
    table(["Joueur", "Clé Coach", "Publiée", *VARIANTS], (
        (row["name"], row["coach_key"], row["published_rating"],
         *(f"{row[key]} ({row[f'delta_{key}']:+})" if row[key] is not None else "—" for key in VARIANTS))
        for row in sorted(rows, key=lambda row: row["name"]) if row["published_rating"] is not None))
    lines.extend(["## Joueurs sans note", ""])
    table(["ID", "Joueur", "Club", "Blocs 2026 écartés"], (
        (row["id"], row["name"], row["club"], row["low_2026"]) for row in missing))
    lines.extend(["## Résultats à contrôler", ""])
    table(["ID", "Joueur", *VARIANTS, "Alertes"], (
        (row["id"], row["name"], *(display(row[key]) for key in VARIANTS), row["flags"])
        for row in rows if row["flags"] and row["A"] is not None))
    return "\n".join(lines)


def load_inputs(catalog_path, positions_path, published_path):
    catalog = read_json(catalog_path)
    if catalog["season"] != 2026:
        raise ValueError("Un export CAT-04 de la saison 2026 est requis.")
    with catalog_file(positions_path, ".csv").open(encoding="utf-8-sig", newline="") as stream:
        position_rows = list(csv.DictReader(stream))
    positions = {row["apiPlayerId"]: row["position"] or None for row in position_rows}
    with catalog_file(published_path, ".tsv").open(encoding="utf-8-sig", newline="") as stream:
        history = {f"{row['source']}:{row['source_player_id']}": int(row["overall_rating"])
                   for row in csv.DictReader(stream, delimiter="\t")}
    players = sorted(catalog["players"], key=lambda player: int(player["apiPlayerId"]))
    if not players or len(positions) != len(position_rows) or positions.keys() != {
            player["apiPlayerId"] for player in players}:
        raise ValueError("Les deux exports doivent contenir les mêmes joueurs sans doublon.")
    if not history.keys() <= {player.get("coachKey") for player in players}:
        raise ValueError("Les identités publiées ne sont pas toutes représentées dans l’export CAT-04.")
    return players, history, positions


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--positions", type=Path, required=True)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--config", type=Path)
    parser.add_argument("--published", type=Path, default=PUBLISHED_DIR / "players-pilot.tsv")
    args = parser.parse_args()
    try:
        cache = catalog_cache(args.cache)
        output = catalog_output(args.output, cache)
        cfg = configuration(args.config)
        players, history, positions = load_inputs(args.catalog, args.positions, args.published)
        rows, corrections = compare(players, standings(cache), history, positions, cfg)
    except (OSError, ValueError, RuntimeError) as error:
        parser.error(str(error))
    if {row["coach_key"] for row in rows if row["published_rating"] is not None} != history.keys():
        parser.error("Les identités publiées ne sont pas toutes représentées dans l’export CAT-04.")
    report = markdown(rows, corrections, cfg, AUDIT_IDS)
    output.mkdir()
    with (output / "comparatif.csv").open("x", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=rows[0].keys())
        writer.writeheader()
        writer.writerows(rows)
    (output / "rapport.md").write_text(report, encoding="utf-8")
    print(output)


if __name__ == "__main__":
    main()
