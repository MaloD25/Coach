"""Prepare the overall rating review and import explicitly approved corrections."""

import argparse
from collections import Counter, defaultdict
import csv
import json
import os
from pathlib import Path
import re
from statistics import median
from tempfile import NamedTemporaryFile

from preview_overall_ratings import (
    SEASONS, TIERS, compare, configuration, load_inputs, number, read_json,
    round_coach, standings, tier,
)


ROOT = Path(__file__).resolve().parents[2]
REGISTRY = Path(__file__).with_name("player-rating-overrides.csv")
PUBLISHED = ROOT / "backend/src/main/resources/catalog/players-pilot.tsv"
FIELDS = ["api_football_id", "overall_rating"]
DRAFTS = {"278": 94, "1100": 93, "386828": 92, "9": 88,
          "730": 92, "128384": 87, "762": 90, "133609": 90}
HEADERS = [
    "Identifiant stable", "Nom", "Âge", "Nationalité", "Championnat", "Club",
    "Poste naturel", "Note API 2025-2026", "Note API 2026-2027",
    "Minutes 2025-2026", "Minutes 2026-2027", "Note historique Coach",
    "Note générale automatique", "Provenance de la note", "Correction manuelle",
    "Note générale finale", "Rareté finale",
]


def minutes_by_season(player):
    minutes = dict.fromkeys(SEASONS)
    for block in player["statistics"]:
        year = block["season"]
        played = number(block["data"]["games"].get("minutes"))
        if year in minutes and played is not None and played >= 0:
            minutes[year] = (minutes[year] or 0) + played
    return minutes


def estimate(minutes, age, peer_score, club_bonus):
    if minutes == 0:
        return 58 if age is not None and age <= 21 else 61
    base = 64 if minutes < 270 else 68 if minutes < 900 else 72
    peer_adjustment = max(-2, min(2, (peer_score - 72) / 4)) if peer_score is not None else 0
    return min(78, round_coach(base + peer_adjustment + club_bonus / 4))


def finalize(rows, players, overrides, reliable_minutes):
    peers = defaultdict(list)
    for row in rows:
        if row["B"] is not None and max(row[f"rated_minutes_{year}"] for year in SEASONS) >= 90:
            peers[row["league_id"], row["family"]].append(row["B"])
    peer_scores = {key: median(scores) for key, scores in peers.items() if key[1] and len(scores) >= 10}
    profiles = {player["apiPlayerId"]: player for player in players}
    for row in rows:
        player = profiles[row["id"]]
        minutes = minutes_by_season(player)
        history = row["published_rating"]
        reliable = max(row[f"rated_minutes_{year}"] for year in SEASONS) >= reliable_minutes
        if history is not None and not reliable:
            automatic, source = history, "Historique conservé"
        elif row["B"] is not None:
            automatic, source = row["B"], "Variante B"
        else:
            peer = peer_scores.get((row["league_id"], row["family"]))
            observed = max((value or 0 for value in minutes.values()), default=0)
            automatic = estimate(observed, number(row["age"]), peer, row["club_bonus"])
            source = "Estimée avec temps de jeu" if observed else "Estimée sans temps de jeu observé"
        row.update(automatic=automatic, source=source,
                   nationality=(player.get("profile") or {}).get("nationality"), minutes=minutes)
        row["final"] = overrides.get(row["id"], automatic)
    return rows


def canonical_id(value):
    if type(value) not in (str, int) or not re.fullmatch(r"[1-9][0-9]*", str(value)):
        raise ValueError(f"Identifiant API-Football invalide : {value!r}.")
    return str(value)


def validated_overrides(records, ids, *, workbook=False):
    seen = set()
    result = {}
    for raw_id, value in records:
        ident = canonical_id(raw_id)
        if ident not in ids or ident in seen:
            raise ValueError(f"Identifiant inconnu ou dupliqué : {ident}.")
        seen.add(ident)
        if workbook and value is None:
            continue
        if not workbook and isinstance(value, str) and re.fullmatch(r"0|[1-9][0-9]*", value):
            value = int(value)
        if type(value) is not int or not 0 <= value <= 100:
            raise ValueError(f"Note invalide pour {ident} : un entier de 0 à 100 est requis.")
        result[ident] = value
    if workbook and seen != ids:
        raise ValueError(f"Classeur incomplet : {len(ids - seen)} identifiants manquent.")
    return result


def catalog_ids(players):
    ids = {canonical_id(player["apiPlayerId"]) for player in players}
    if not ids or len(ids) != len(players):
        raise ValueError("Catalogue vide ou identifiants dupliqués.")
    return ids


def read_registry(path, ids):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.reader(stream)
        if next(reader, None) != FIELDS:
            raise ValueError("En-tête inattendu dans le registre des corrections.")
        return validated_overrides(reader, ids)


def read_workbook(path, ids):
    try:
        from openpyxl import load_workbook
    except ImportError as error:
        raise ValueError("Utiliser Python avec openpyxl pour lire le classeur de revue.") from error
    workbook = load_workbook(path, read_only=True, data_only=False)
    try:
        sheet = workbook["Joueurs"]
        rows = sheet.iter_rows(min_row=6, min_col=2, max_col=18, values_only=True)
        if list(next(rows, ())) != HEADERS:
            raise ValueError("En-têtes du tableau Joueurs modifiés ou absents.")
        return validated_overrides(((row[0], row[14]) for row in rows
                                    if row[0] is not None or row[14] is not None), ids, workbook=True)
    finally:
        workbook.close()


def write_registry(path, values):
    with NamedTemporaryFile(mode="w", encoding="utf-8", newline="", dir=path.parent, delete=False) as stream:
        temp = Path(stream.name)
    try:
        with temp.open("w", encoding="utf-8", newline="") as stream:
            writer = csv.writer(stream, lineterminator="\n")
            writer.writerow(FIELDS)
            writer.writerows(sorted(values.items(), key=lambda pair: int(pair[0])))
        os.replace(temp, path)
    finally:
        temp.unlink(missing_ok=True)


def review_values(row, draft):
    return [row["id"], row["name"], row["age"], row["nationality"], row["league"],
            row["club"], row["position"], row["api_2025"], row["api_2026"],
            *(row["minutes"][year] for year in SEASONS), row["published_rating"],
            row["automatic"], row["source"], draft]


def report(rows, proposals):
    def score(row):
        return proposals.get(row["id"], row["final"])

    provenance = Counter(row["source"] for row in rows)
    baseline = Counter(tier(row["final"]) for row in rows)
    review = Counter(tier(score(row)) for row in rows)
    lines = ["# Revue des notes générales", "", f"{len(rows)} joueurs notés.", "",
             *(f"- {count} — {source}" for source, count in sorted(provenance.items())), "",
             f"{sum(row['B'] is None for row in rows)} joueurs sans note API exploitable.",
             f"{len(proposals)} corrections dans le classeur, registre et propositions confondus.",
             "", "| Rareté | Avec registre | Avec saisies du classeur |", "| --- | ---: | ---: |",
             *(f"| {label} | {baseline[label]} | {review[label]} |" for _, label in TIERS),
             "", "## Les 30 premiers du classeur", "",
             "| Rang | Joueur | Club | Automatique | Revue |", "| ---: | --- | --- | ---: | ---: |"]
    top = sorted(rows, key=lambda row: (-score(row), -(row["api_combined"] or 0), int(row["id"])))[:30]
    lines.extend(f"| {rank} | {row['name']} | {row['club']} | {row['automatic']} | {score(row)} |"
                 for rank, row in enumerate(top, 1))
    lines.extend(["", "## Écarts historiques d’au moins 8 points", "",
                  "| Joueur | Historique | Automatique | Revue | Écart après revue |",
                  "| --- | ---: | ---: | ---: | ---: |"])
    historical = [row for row in rows if row["published_rating"] is not None]
    historical.sort(key=lambda row: (-abs(score(row) - row["published_rating"]), int(row["id"])))
    for row in historical:
        delta = score(row) - row["published_rating"]
        if max(abs(delta), abs(row["automatic"] - row["published_rating"])) >= 8:
            lines.append(f"| {row['name']} | {row['published_rating']} | {row['automatic']} | {score(row)} | {delta:+} |")
    lines.extend(["", "Le classement départage les notes égales par la performance API ajustée, puis par l’identifiant.",
                  "Les saisies du classeur restent des propositions jusqu’à validation.", ""])
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    preview = commands.add_parser("preview")
    review_import = commands.add_parser("import-overrides")
    for command in (preview, review_import):
        command.add_argument("--catalog", type=Path, required=True)
    preview.add_argument("--positions", type=Path, required=True)
    preview.add_argument("--cache", type=Path, required=True)
    preview.add_argument("--output", type=Path, required=True)
    preview.add_argument("--with-review-drafts", action="store_true")
    review_import.add_argument("--workbook", type=Path, required=True)
    review_import.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    try:
        if args.command == "import-overrides":
            catalog = read_json(args.catalog)
            if catalog["season"] != 2026:
                raise ValueError("Un export CAT-04 de la saison 2026 est requis.")
            ids = catalog_ids(catalog["players"])
            current = read_registry(REGISTRY, ids)
            proposals = read_workbook(args.workbook, ids)
            changes = {ident: score for ident, score in proposals.items() if current.get(ident) != score}
            for ident, score in sorted(changes.items(), key=lambda pair: int(pair[0])):
                print(f"{ident} : {current.get(ident, '—')} → {score}")
            if args.apply and changes:
                write_registry(REGISTRY, current | changes)
            print(f"{len(changes)} modification(s)" + (" validée(s)." if args.apply else " en prévisualisation."))
            return
        output = args.output.resolve()
        if any(output == root or root in output.parents for root in (ROOT, args.cache.resolve())):
            raise ValueError("L’export doit être hors du dépôt et du cache.")
        players, history, positions = load_inputs(args.catalog, args.positions, PUBLISHED)
        ids = catalog_ids(players)
        overrides = read_registry(REGISTRY, ids)
        proposals = overrides
        if args.with_review_drafts:
            proposals = validated_overrides(DRAFTS.items(), ids) | overrides
        cfg = configuration(None)
        rows, _ = compare(players, standings(args.cache), history, positions, cfg)
        finalize(rows, players, overrides, cfg["reliable_minutes"])
        payload = {"headers": HEADERS, "tiers": TIERS,
                   "rows": [review_values(row, proposals.get(row["id"])) for row in rows]}
        output.mkdir()
        (output / "revue.json").write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
        (output / "rapport.md").write_text(report(rows, proposals), encoding="utf-8")
        print(output)
    except (ValueError, KeyError, OSError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
