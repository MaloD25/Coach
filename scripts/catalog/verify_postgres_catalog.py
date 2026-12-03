"""Verify CAT-07 snapshots and the approved exports without opening a DB connection."""

import argparse
from collections import Counter
from pathlib import Path
import re

from build_final_catalog import HEADERS, POSITIONS, RARITIES, read_table
from finalize_overall_ratings import REGISTRY
from preview_overall_ratings import tier

CATALOG_TABLES = {"leagues", "real_clubs", "players", "player_secondary_positions"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_snapshot(path):
    lines = path.read_text(encoding="utf-8").splitlines()
    migrations = []
    tables = {}
    for line in lines[1:]:
        name, count, value = line.split("\t")
        if re.fullmatch(r"[a-f0-9]{64}", value):
            require(name not in tables, f"Table répétée dans {path.name} : {name}")
            tables[name] = (int(count), value)
        else:
            migrations.append((name, count, value))
    require(len(migrations) > 0 and all(row[2] == "t" for row in migrations),
            f"Historique Flyway invalide dans {path.name}.")
    require(CATALOG_TABLES <= tables.keys(), f"Tables du catalogue absentes dans {path.name}.")
    return migrations, tables


def read_records(path):
    kinds = {"league": {}, "club": {}, "player": {}, "secondary": {}, "fk": {}}
    for line in path.read_text(encoding="utf-8").splitlines():
        kind, *row = line.split("\t")
        key = tuple(row[:3]) if kind in {"league", "club", "player"} else tuple(row[:2])
        require(key not in kinds[kind], f"Enregistrement répété dans {path.name} : {kind} {key}")
        kinds[kind][key] = row
    require(bool(kinds["fk"]) and all(row[-1] == "0" for row in kinds["fk"].values()),
            f"Référence orpheline ou inventaire des clés étrangères absent dans {path.name}.")
    return kinds


def keys_by_source(records):
    lookup = {}
    for source, external_id, internal_id in records:
        if not (source or external_id):
            continue
        key = (source, external_id)
        require(bool(source and external_id) and key not in lookup, f"Clé externe invalide ou dupliquée : {key}")
        lookup[key] = (source, external_id, internal_id)
    return lookup


def compare_entity_rows(before, after, spec, rows, secondary):
    old_keys, new_keys = keys_by_source(before), keys_by_source(after)
    expected = {(row[spec[0]], row[spec[1]]): [row[field] for field in spec[2:]] for row in rows}
    require(len(expected) == len(rows), f"Clé dupliquée dans l’export {spec[1]}.")
    require(before.keys() <= after.keys(), f"Identifiant interne modifié ou supprimé pour {spec[1]}.")
    require(expected.keys() <= new_keys.keys(), f"Clé importée manquante pour {spec[1]}.")
    require(len(after) == len(before) + len(expected.keys() - old_keys.keys()),
            f"Création imprévue pour {spec[1]}.")
    for key, fields in expected.items():
        found = after[new_keys[key]]
        if spec[1] == "source_player_id":
            # Secondary positions are a separate JPA collection. Row hash is last.
            actual = found[3:-3] + [";".join(sorted(secondary.get(found[2], ())))] + found[-3:-1]
            fields = fields.copy()
            fields[4] = ";".join(sorted(fields[4].split(";")))
        else:
            actual = found[3:]
        require(actual == fields, f"Valeur importée différente pour {key}.")
    for key in before:
        if key[:2] not in expected:
            require(before[key] == after[key], f"Fiche hors catalogue modifiée : {key}")
    return expected, len(expected.keys() & old_keys.keys())


def verify(evidence, exports):
    stages = ("developpement-avant", "restauration", "premier-import", "second-import", "developpement-apres")
    source, restore, first, second, source_end = [
        read_snapshot(evidence / f"{stage}.tsv") for stage in stages
    ]
    require(source == restore == source_end, "Restauration divergente ou base de développement modifiée.")
    require(first == second, "Le second import a modifié les données ou l’historique Flyway.")
    require(restore[0] == first[0] and restore[1].keys() == first[1].keys(), "Le schéma attendu a changé.")
    for table in restore[1].keys() - CATALOG_TABLES:
        require(restore[1][table] == first[1][table], f"Données existantes modifiées dans {table}.")

    before, after, after_second = [read_records(evidence / f"catalogue-{stage}.tsv") for stage in stages[1:4]]
    require(after == after_second, "Le second import a modifié les identifiants ou les valeurs du catalogue.")
    require(before["fk"] == after["fk"], "Inventaire des relations différent après l’import.")
    secondary = {}
    for player_id, position in after["secondary"]:
        secondary.setdefault(player_id, []).append(position)
    results = {}
    for kind in ("league", "club", "player"):
        columns = HEADERS[f"{kind}s"]
        rows = read_table(exports / f"{kind}s-pilot.tsv", "\t")
        results[kind] = compare_entity_rows(before[kind], after[kind], columns, rows, secondary)

    expected, historical = results["player"]
    require((len(results["league"][0]), len(results["club"][0]), len(expected), historical) == (5, 96, 2977, 51),
            "Population attendue ou clés historiques non conformes.")
    require({row[4] for row in after["player"].values()} <= set(POSITIONS), "Poste naturel invalide en base.")
    owners = {key[2] for key in before["player"] if key[:2] not in expected}
    old_secondary = {key for key in before["secondary"] if key[0] in owners}
    new_secondary = {key for key in after["secondary"] if key[0] in owners}
    require(old_secondary == new_secondary, "Poste secondaire hors catalogue modifié.")
    profile_rows = read_table(exports / "profils-catalogue.tsv", "\t")
    profiles = {row["api_football_id"]: row for row in profile_rows}
    profile_keys = {(row["source"], row["source_player_id"]) for row in profile_rows}
    require(len(profiles) == len(profile_rows) == len(profile_keys) == len(expected) and profile_keys == expected.keys(),
            "Les profils ne correspondent pas aux fiches importées.")
    for row in profile_rows:
        key = (row["source"], row["source_player_id"])
        require(expected[key][2] == row["overall_rating"] and tier(int(expected[key][2])) == row["rarity"],
                f"Note ou rareté différente de CAT-05E : {key}")
    corrections = read_table(REGISTRY, ",")
    require(len(corrections) == 143, "Nombre de corrections différent de CAT-05E.")
    for row in corrections:
        profile = profiles[row["api_football_id"]]
        key = (profile["source"], profile["source_player_id"])
        require(expected[key][2] == profile["overall_rating"] == row["overall_rating"],
                f"Correction non appliquée : {key}")
    rarities = Counter(tier(int(fields[2])) for fields in expected.values())
    require(rarities == RARITIES, "Distribution des raretés différente de CAT-05E.")
    return len(restore[1]) - len(CATALOG_TABLES), len(after["fk"]), len(after["player"]) - len(expected)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--exports", type=Path, required=True)
    args = parser.parse_args()
    try:
        unchanged, fks, outside = verify(args.evidence, args.exports)
    except (ValueError, KeyError, OSError) as error:
        parser.error(str(error))
    print(f"2 977 joueurs conformes, 51 identifiants historiques, 143 corrections et raretés vérifiées.")
    print(f"{unchanged} tables hors catalogue inchangées, {fks} clés étrangères contrôlées, "
          f"{outside} joueurs hors périmètre conservés.")


if __name__ == "__main__":
    main()
