"""Assemble the approved CAT-05E ratings and local CAT-04/CAT-05A.2 exports."""

import argparse
from collections import Counter, defaultdict
import csv
from datetime import date
from hashlib import sha256
from pathlib import Path
import re
import unicodedata

from finalize_overall_ratings import REGISTRY, ROOT, canonical_id, catalog_ids, read_registry
from preview_overall_ratings import TIERS, catalog_cache, catalog_file, catalog_output, read_json, tier

PUBLISHED = ROOT / "backend/src/main/resources/catalog"
FAMILIES = {
    "Goalkeeper": ("G",), "Defender": ("DG", "DC", "DD"),
    "Midfielder": ("MDC", "MC", "MOC"), "Attacker": ("AG", "BU", "AD"),
}
POSITIONS = ("G", "DG", "DC", "DD", "MG", "MDC", "MC", "MOC", "MD", "AG", "BU", "AD")
NATURAL_433 = Counter(("AG", "BU", "AD", "MC", "MDC", "MOC", "DG", "DC", "DC", "DD", "G"))
POSITION_FAMILIES = {position: family for family, positions in FAMILIES.items() for position in positions}
POSITION_FAMILIES.update(MG="Midfielder", MD="Midfielder")
LEAGUES = {39, 61, 78, 135, 140}
RARITIES = {"Tkt": 1250, "Rookie": 1171, "Titulaire": 457, "Star": 92, "Goat": 7}
UNKNOWN_NATIONALITY = "Inconnue"
HEADERS = {
    "leagues": "source source_league_id name country division_level".split(),
    "clubs": "source source_club_id name league_source league_source_id".split(),
    "players": "source source_player_id name position overall_rating nationality secondary_positions club_source club_source_id".split(),
    "profiles": ("api_football_id source source_player_id name club_api_id league_api_id position "
                 "position_classification position_source overall_rating rarity manual_rating "
                 "nationality nationality_source birth_date birth_date_source name_source").split(),
}


def read_table(path, delimiter):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream, delimiter=delimiter))


def index_unique(rows, key):
    index = {}
    for row in rows:
        value = key(row)
        if not value or value in index:
            raise ValueError(f"Identifiant vide ou dupliqué : {value!r}.")
        index[value] = row
    return index


def checked_text(value, maximum):
    value = unicodedata.normalize("NFC", value.strip())
    if not value or len(value.encode("utf-16-le")) // 2 > maximum or any(
            unicodedata.category(char) == "Cc" or char == "\ufffd" for char in value):
        raise ValueError(f"Texte TSV invalide : {value!r}.")
    return value


def read_published(directory, identity_dir):
    published = {}
    aliases = {}
    for kind in ("players", "leagues", "clubs"):
        external_id = f"source_{kind[:-1]}_id"
        published[kind] = index_unique(read_table(directory / f"{kind}-pilot.tsv", "\t"),
                                       lambda row: f"{row['source']}:{row[external_id]}")
        aliases[kind] = {key.split(":", 1)[1]: key for key in published[kind] if key.startswith("api-football:")}
    mappings = [(row, "players", row["source_player_id"])
                for row in read_table(identity_dir / "player-identities.csv", ",")]
    mappings += [(row, {"club": "clubs", "league": "leagues"}[row["kind"]], row["source_id"])
                 for row in read_table(identity_dir / "organization-identities.csv", ",")]
    for row, kind, external_id in mappings:
        api_id = canonical_id(row["api_football_id"])
        key = f"{row['source']}:{external_id}"
        if key not in published[kind] or aliases[kind].get(api_id, key) != key:
            raise ValueError(f"Alias historique incohérent pour {kind} {api_id} : {key}.")
        aliases[kind][api_id] = key
    for kind, by_id in aliases.items():
        if len(set(by_id.values())) != len(by_id) or set(by_id.values()) != published[kind].keys():
            raise ValueError(f"Correspondances historiques incomplètes ou ambiguës : {kind}.")
    return published, aliases


def object_key(record, api_id, aliases):
    expected = aliases.get(api_id)
    if (record.get("coachKey") or None) != expected:
        raise ValueError(f"Clé historique incohérente pour {api_id}.")
    source, external_id = (expected or f"api-football:{api_id}").split(":", 1)
    return checked_text(source, 40), checked_text(external_id, 120)


def approved_ratings(ratings, overrides, ids):
    rows = index_unique(ratings, lambda row: canonical_id(row["id"]))
    if rows.keys() != ids:
        raise ValueError("Identifiants différents entre CAT-04 et les notes CAT-05E.")
    scores = {}
    for ident, row in rows.items():
        values = [row[field] for field in ("proposed", "new_final")]
        if any(not re.fullmatch(r"0|[1-9][0-9]?|100", value) for value in values):
            raise ValueError(f"Note CAT-05E invalide pour {ident}.")
        automatic, final = map(int, values)
        manual = overrides.get(ident)
        if (row["manual"] != (str(manual) if manual is not None else "")
                or final != overrides.get(ident, automatic) or row["new_rarity"] != tier(final)):
            raise ValueError(f"Note, correction ou rareté CAT-05E incohérente pour {ident}.")
        scores[ident] = final
    return rows, scores


def squad_positions(cache, club_id):
    path = cache / f"v1-players-squads-team={club_id}-reference=2026.json"
    payload = read_json(path, root=cache)["payload"]
    response = payload["response"]
    if payload["errors"] or len(response) != 1 or str(response[0]["team"]["id"]) != club_id:
        raise ValueError(f"Effectif 2026 invalide pour le club {club_id}.")
    return index_unique(response[0]["players"], lambda row: canonical_id(row["id"]))


def generic_family(value):
    return {"Forward": "Attacker", **{family: family for family in FAMILIES}}.get(value)


def player_name(player, published):
    if published.get("name"):
        return checked_text(published["name"], 100), "catalogue-publie"
    display = player["displayName"]
    try:
        checked = checked_text(display, 100)
    except ValueError:
        return checked_text(player["fullName"], 100), "nom-complet-CAT-04"
    try:
        decoded = display.encode("latin-1").decode("utf-8")
    except UnicodeError:
        decoded = display
    if decoded != display and decoded.split()[-1].casefold() in player["fullName"].casefold():
        return checked_text(player["fullName"], 100), "nom-complet-CAT-04"
    return checked, "nom-affiche-CAT-04"


def observation_pairs(text):
    """Read maximal ASCII position and count runs, including adjacent pairs."""
    cursor = 0
    while cursor < len(text):
        start = cursor
        while cursor < len(text) and "A" <= text[cursor] <= "Z":
            cursor += 1
        if start == cursor or cursor == len(text) or text[cursor] != ":":
            cursor += 1
            continue
        position = text[start:cursor]
        cursor += 1
        digits = cursor
        while cursor < len(text) and "0" <= text[cursor] <= "9":
            cursor += 1
        if digits < cursor:
            yield position, text[digits:cursor]


def resolve_position(ident, existing, player, squad):
    position = existing["position"]
    if position:
        if position not in POSITIONS:
            raise ValueError(f"Poste CAT-05A.2 invalide pour {ident} : {position}.")
        return position, existing["classification"], f"CAT-05A.2/{existing['method']}"

    evidence = (
        (squad.get(ident, {}).get("position"), "effectif-2026"),
        (player.get("referencePosition"), "affectation-CAT-03"),
        (player.get("genericPosition"), "profil-CAT-04"),
        (POSITION_FAMILIES.get(existing["historicalPosition"]), "poste-historique"),
    )
    family, source = next(((generic_family(value), source) for value, source in evidence if generic_family(value)),
                          (None, None))
    if family is None:
        raise ValueError(f"Aucune famille documentée pour {ident}.")

    leaders = []
    for season in (2026, 2025):
        # N'essayer qu'au début de chaque suite de lettres, jamais sur ses suffixes.
        positions = Counter({pos: int(count) for pos, count in
                             observation_pairs(existing[f"observations{season}"])
                             if POSITION_FAMILIES.get(pos) == family})
        ranked = positions.most_common(2)
        if ranked and ranked[0][1] >= 3 and (len(ranked) == 1 or ranked[0][1] >= 2 * ranked[1][1]):
            leaders.append((ranked[0][0], season))
    if leaders and len({position for position, _ in leaders}) == 1:
        observed, season = leaders[0]
        return observed, "observe-cible", f"{source}/{family}/compositions-{season}"

    choices = FAMILIES[family]
    sample = int.from_bytes(sha256(f"coach-natural-position-v1:{ident}".encode()).digest()[:4], "big")
    return choices[sample % len(choices)], "genere-gameplay", f"{source}/{family}/coach-natural-position-v1"


def assemble(players, positions, ratings, scores, overrides, published, aliases, cache):
    tables = {name: {} for name in HEADERS}
    squads = {}
    resolved = []
    for player in sorted(players, key=lambda row: int(row["apiPlayerId"])):
        ident = player["apiPlayerId"]
        league, club = player["currentLeague"], player["currentClub"]
        league_id, club_id = canonical_id(league["apiLeagueId"]), canonical_id(club["apiClubId"])
        if club["leagueConflict"] or club["apiLeagueIds"] != [league["apiLeagueId"]]:
            raise ValueError(f"Championnat incohérent pour le club {club_id}.")
        player_key = object_key(player, ident, aliases["players"])
        league_key = object_key(league, league_id, aliases["leagues"])
        club_key = object_key(club, club_id, aliases["clubs"])

        league_name = checked_text(league["name"], 100)
        if league_id not in tables["leagues"]:
            league_payload = read_json(cache / f"v1-leagues-id={league_id}.json", root=cache)["payload"]
            entries = league_payload["response"]
            if (league_payload["errors"] or len(entries) != 1 or str(entries[0]["league"]["id"]) != league_id
                    or entries[0]["league"]["type"] != "League"
                    or not any(season["year"] == 2026 for season in entries[0]["seasons"])):
                raise ValueError(f"Métadonnées 2026 invalides pour le championnat {league_id}.")
            historical = published["leagues"].get(":".join(league_key), {})
            country = checked_text(historical.get("country") or entries[0]["country"]["name"], 100)
            tables["leagues"][league_id] = (*league_key, league_name, country, 1)
        elif tables["leagues"][league_id][:3] != (*league_key, league_name):
            raise ValueError(f"Données contradictoires pour le championnat {league_id}.")

        club_row = (*club_key, checked_text(club["name"], 100), *league_key)
        if tables["clubs"].setdefault(club_id, club_row) != club_row:
            raise ValueError(f"Données contradictoires pour le club {club_id}.")
        if club_id not in squads:
            squads[club_id] = squad_positions(cache, club_id)
        if ident not in squads[club_id]:
            decision = player["identityProvenance"].get("squadDecision") or {}
            if decision.get("action") != "include":
                raise ValueError(f"{ident} absent de l’effectif 2026 du club {club_id} sans inclusion validée.")

        position_row, rating_row = positions[ident], ratings[ident]
        coach_key = player.get("coachKey") or ""
        if (position_row["coachKey"] != coach_key or rating_row["coach_key"] != coach_key
                or rating_row["position"] != position_row["position"] or rating_row["name"] != player["displayName"]):
            raise ValueError(f"Identité ou poste incohérent entre les phases pour {ident}.")
        position, classification, source = resolve_position(ident, position_row, player, squads[club_id])
        if not position_row["position"]:
            resolved.append((ident, player["displayName"], position, classification, source))
        existing = published["players"].get(":".join(player_key), {})
        name, name_source = player_name(player, existing)
        secondary = tuple(value for value in existing.get("secondary_positions", "").split(";")
                          if value and value != position)
        if len(secondary) != len(set(secondary)) or set(secondary) - set(POSITIONS):
            raise ValueError(f"Postes secondaires historiques invalides pour {ident}.")
        profile = player.get("profile") or {}
        nationality = profile.get("nationality") or existing.get("nationality")
        nationality_source = "CAT-04" if profile.get("nationality") else "catalogue-publie" if nationality else ""
        nationality = checked_text(nationality, 100) if nationality else ""
        birth = profile.get("birthDate") or ""
        if birth and date.fromisoformat(birth).isoformat() != birth:
            raise ValueError(f"Date de naissance invalide pour {ident}.")
        score = scores[ident]
        tables["players"][ident] = (*player_key, name, position, score, nationality or UNKNOWN_NATIONALITY,
                                    ";".join(secondary), *club_key)
        tables["profiles"][ident] = (ident, *player_key, name, club_id, league_id, position, classification, source,
                                     score, tier(score), overrides.get(ident), nationality, nationality_source,
                                     birth, "CAT-04" if birth else "", name_source)
    return tables, resolved


def validate(tables, aliases):
    for kind in ("players", "clubs", "leagues"):
        keys = {":".join(row[:2]) for row in tables[kind].values()}
        if len(keys) != len(tables[kind]) or not set(aliases[kind].values()) <= keys:
            raise ValueError(f"Clés de publication invalides pour {kind}.")
    league_keys = {row[:2] for row in tables["leagues"].values()}
    club_leagues = {row[:2]: row[3:] for row in tables["clubs"].values()}
    if any(key not in league_keys for key in club_leagues.values()):
        raise ValueError("Un club référence un championnat manquant.")
    if any(row[7:] not in club_leagues for row in tables["players"].values()):
        raise ValueError("Un joueur référence un club manquant.")


def report(tables, resolved, aliases, overrides):
    players = tables["profiles"].values()
    by_club = defaultdict(Counter)
    for row in players:
        by_club[row[4]][row[6]] += 1
    lines = ["# CAT-06 — Prévisualisation du catalogue 2026-2027", "",
             f"{len(players)} joueurs, {len(tables['clubs'])} clubs et {len(tables['leagues'])} championnats.",
             f"{len(aliases['players'])} clés historiques conservées, {len(overrides)} corrections de notes validées.",
             f"{sum(not row[12] for row in players)} nationalités et {sum(not row[14] for row in players)} dates de naissance absentes.",
             f"{sum(row[-1] == 'nom-complet-CAT-04' for row in players)} noms affichés remplacés par le nom complet local.",
             "", "## Composition des effectifs", "",
             "| Championnat | Clubs | Joueurs |", "| --- | ---: | ---: |"]
    for ident, row in sorted(tables["leagues"].items()):
        lines.append(f"| {row[2]} | {len({item[4] for item in players if item[5] == ident})} | "
                     f"{sum(item[5] == ident for item in players)} |")
    lines.extend(["", "| Club | Joueurs | Gardiens | Postes manquants pour un 4-3-3 strict |",
                  "| --- | ---: | ---: | --- |"])
    for ident, row in sorted(tables["clubs"].items(), key=lambda item: (item[1][3:], item[1][2])):
        counts = by_club[ident]
        needs = NATURAL_433 - counts
        missing = ", ".join(f"{pos} ×{count}" if count > 1 else pos for pos, count in needs.items())
        lines.append(f"| {row[2]} | {sum(counts.values())} | {counts['G']} | {missing or '—'} |")
    short = [tables["clubs"][ident][2] for ident, counts in by_club.items()
             if sum(counts.values()) < 11 or not counts["G"]]
    lines.extend(["", "Clubs avec moins de 11 joueurs ou sans gardien naturel",
                  ", ".join(sorted(short)) if short else "Aucun.", "",
                  f"{sum(bool(NATURAL_433 - counts) for counts in by_club.values())} clubs demandent au moins "
                  "un placement hors poste pour aligner le 4-3-3 selon les postes naturels exacts.", "",
                  "| Poste | Joueurs |", "| --- | ---: |"])
    position_counts = Counter(row[6] for row in players)
    lines.extend(f"| {position} | {position_counts[position]} |" for position in POSITIONS)
    lines.extend(["", "| Rareté | Joueurs |", "| --- | ---: |"])
    rarity_counts = Counter(row[10] for row in players)
    lines.extend(f"| {label} | {rarity_counts[label]} |" for _, label in TIERS)
    methods = Counter(row[3] for row in resolved)
    lines.extend(["", "## Postes complétés", "",
                  ", ".join(f"{count} {method}" for method, count in sorted(methods.items())), "",
                  "| ID | Joueur | Poste | Classification | Provenance |", "| --- | --- | --- | --- | --- |"])
    lines.extend("| " + " | ".join(row) + " |" for row in resolved)
    lines.extend(["", "Les droits de redistribution doivent être vérifiés avant publication.",
                  "[Conditions API-Football](https://www.api-football.com/terms)", ""])
    return "\n".join(lines)


def write_exports(output, tables):
    for kind, rows in tables.items():
        target = output / (f"{kind}-pilot.tsv" if kind != "profiles" else "profils-catalogue.tsv")
        # The Java readers split on tabs and do not support CSV quoting.
        with target.open("x", encoding="utf-8", newline="") as stream:
            for row in (HEADERS[kind], *(rows[key] for key in sorted(rows, key=int))):
                cells = ["" if cell is None else str(cell) for cell in row]
                if any(re.search(r"[\r\n\t]", cell) for cell in cells):
                    raise ValueError(f"Caractère TSV interdit dans {target.name}.")
                stream.write("\t".join(cells) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("catalog", "positions", "ratings", "cache", "output"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    args = parser.parse_args()
    try:
        cache = catalog_cache(args.cache)
        output = catalog_output(args.output, cache)
        catalog = read_json(args.catalog)
        players = catalog["players"]
        ids = catalog_ids(players)
        if catalog["season"] != 2026 or len(ids) != 2977:
            raise ValueError("Un export CAT-04 de 2 977 joueurs de la saison 2026 est requis.")
        overrides = read_registry(REGISTRY, ids)
        positions = index_unique(read_table(catalog_file(args.positions, ".csv"), ","),
                                 lambda row: canonical_id(row["apiPlayerId"]))
        ratings, scores = approved_ratings(read_table(catalog_file(args.ratings, ".csv"), ";"), overrides, ids)
        if (positions.keys() != ids or len(overrides) != 143 or sum(not row["position"] for row in positions.values()) != 45
                or Counter(map(tier, scores.values())) != RARITIES):
            raise ValueError("Périmètre différent des décisions CAT-05A.2/CAT-05E.")
        published, aliases = read_published(PUBLISHED, REGISTRY.parent)
        tables, resolved = assemble(players, positions, ratings, scores, overrides, published, aliases, cache)
        if ({int(ident) for ident in tables["leagues"]} != LEAGUES or len(tables["clubs"]) != 96
                or len(aliases["players"]) != 51):
            raise ValueError("Le périmètre des organisations ou des clés historiques a changé.")
        validate(tables, aliases)
        output.mkdir()
        write_exports(output, tables)
        (output / "rapport.md").write_text(report(tables, resolved, aliases, overrides), encoding="utf-8")
        print(output)
    except (ValueError, KeyError, OSError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
