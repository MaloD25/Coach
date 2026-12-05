"""Export the verified 2025-2026 standings from the local API-Football cache."""

import argparse
import csv
import json
from datetime import date, datetime
from pathlib import Path


SEASON = 2025
LEAGUES = {39: 20, 61: 18, 78: 18, 135: 20, 140: 20}
HEADER = ("season", "acquired_on", "league_source", "league_source_id", "rank", "club_source", "club_source_id")


def response(cache, endpoint, query, expected_count):
    wrapper = json.loads((cache / f"v1-{endpoint}-{query.replace('&', '-')}.json").read_text(encoding="utf-8-sig"))
    payload = wrapper["payload"]
    if (wrapper["request"] != f"{endpoint}?{query}" or payload["errors"]
            or payload["results"] != len(payload["response"])
            or (expected_count is not None and payload["results"] != expected_count)
            or payload["paging"] != {"current": 1, "total": 1}):
        raise ValueError(f"Réponse API-Football incohérente pour {endpoint}?{query}")
    return wrapper, payload["response"]


def export(cache, output):
    identities_path = Path(__file__).with_name("organization-identities.csv")
    with identities_path.open(encoding="utf-8-sig", newline="") as stream:
        identities = {(row["kind"], int(row["api_football_id"])): (row["source"], row["source_id"])
                      for row in csv.DictReader(stream)}
    rows = []
    seen_clubs = set()
    for league_id, count in LEAGUES.items():
        query = f"league={league_id}&season={SEASON}"
        wrapper, data = response(cache, "standings", query, 1)
        league = data[0]["league"]
        acquired = datetime.fromisoformat(wrapper["acquiredAt"]).date()
        _, metadata = response(cache, "leagues", f"id={league_id}", 1)
        season, = (item for item in metadata[0]["seasons"] if item["year"] == SEASON)
        ended = date.fromisoformat(season["end"])
        if metadata[0]["league"]["id"] != league_id or season["current"] or acquired <= ended:
            raise ValueError(f"Saison encore ouverte ou non vérifiée : {league_id}")
        if league["id"] != league_id or league["season"] != SEASON or len(league["standings"]) != 1:
            raise ValueError(f"Championnat ou saison invalide : {league_id}")
        table = sorted(league["standings"][0], key=lambda row: row["rank"])
        if [row["rank"] for row in table] != list(range(1, count + 1)):
            raise ValueError(f"Rangs incomplets ou en double : {league_id}")
        ids = {row["team"]["id"] for row in table}
        _, participants = response(cache, "teams", query, None)
        participant_ids = {row["team"]["id"] for row in participants}
        # L'endpoint teams inclut également les clubs de D2 engagés dans les barrages.
        playoff_clubs = {61: {1063}, 78: {185}}.get(league_id, set())
        if (len(ids) != count or len(participant_ids) != len(participants)
                or not ids <= participant_ids or not participant_ids - ids <= playoff_clubs or min(ids) <= 0):
            raise ValueError(f"Participants incohérents : {league_id}")
        for row in table:
            club_id = row["team"]["id"]
            played = row["all"]["played"]
            expected = 2 * (count - 1)
            # La LFP a homologué Nantes–Toulouse 0-0 ; le cache ne compte pas ce match.
            if league_id == 61 and club_id in {83, 96} and played == expected - 1:
                played += 1
            if played != expected or not ended <= date.fromisoformat(row["update"][:10]) <= acquired:
                raise ValueError(f"Classement non définitif : {league_id}/{club_id}")
            club = identities.get(("club", club_id), ("api-football", club_id))
            if club in seen_clubs:
                raise ValueError(f"Identité de club en double : {club}")
            seen_clubs.add(club)
            league_key = identities.get(("league", league_id), ("api-football", league_id))
            rows.append((SEASON, acquired.isoformat(), *league_key, row["rank"], *club))
    with output.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(HEADER)
        writer.writerows(rows)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    export(args.cache, args.output)
