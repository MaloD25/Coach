"""Prepare or install explicitly authorized API-Sports club logos."""

import argparse
import csv
import io
import json
import re
import stat
import sys
import time
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.error import HTTPError, URLError
from urllib.request import HTTPRedirectHandler, build_opener

from PIL import Image

from preview_overall_ratings import REPO, catalog_file

IDENTITIES = Path(__file__).with_name("organization-identities.csv")
STORAGE = REPO / ".coach-club-logos"
MEDIA = "https://media.api-sports.io/football/teams"
MAX_BYTES = 2 * 1024 * 1024
MAX_SIDE = 1024


def api_id(value):
    if not re.fullmatch(r"[1-9][0-9]{0,9}", value):
        raise ValueError(f"Identifiant API-Football invalide : {value!r}")
    return int(value)


def read_rows(path, separator):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        return list(csv.DictReader(stream, delimiter=separator))


def manifest(clubs, identities):
    aliases = {}
    alias_ids = set()
    for row in identities:
        if row["kind"] != "club":
            continue
        key = (row["source"], row["source_id"])
        ident = api_id(row["api_football_id"])
        if key in aliases or ident in alias_ids:
            raise ValueError("Correspondance de club en double dans le registre.")
        aliases[key] = ident
        alias_ids.add(ident)

    seen_keys, seen_ids = set(), set()
    result = []
    for row in clubs:
        key = (row["source"], row["source_club_id"])
        if not all(key) or key in seen_keys:
            raise ValueError(f"Clé catalogue manquante ou en double : {key!r}")
        seen_keys.add(key)
        ident = api_id(key[1]) if key[0] == "api-football" else aliases.get(key)
        if ident is not None:
            if ident in seen_ids:
                raise ValueError(f"Identifiant API-Football partagé : {ident}")
            seen_ids.add(ident)
        result.append(dict(source=key[0], source_club_id=key[1], club=row["name"],
                           league_source=row["league_source"], league_source_id=row["league_source_id"],
                           api_football_id=ident, file=f"{ident}.png" if ident else None,
                           url=f"{MEDIA}/{ident}.png" if ident else None))
    if not result:
        raise ValueError("Le fichier des clubs est vide.")
    return sorted(result, key=lambda row: (row["source"], row["source_club_id"]))


def safe_path(path, directory=False):
    """Reject symlinks, Windows junctions and special files before reading."""
    try:
        info = path.lstat()
    except FileNotFoundError:
        return False
    expected = stat.S_ISDIR if directory else stat.S_ISREG
    if (getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT
            or not expected(info.st_mode)):
        raise ValueError(f"Chemin de stockage invalide : {path.name}")
    return True


def validate_png(data):
    if not data or len(data) > MAX_BYTES:
        raise ValueError("Taille de fichier PNG invalide.")
    try:
        with Image.open(io.BytesIO(data), formats=["PNG"]) as image:
            if max(image.size) > MAX_SIDE or getattr(image, "n_frames", 1) != 1:
                raise ValueError("Dimensions ou animation PNG non prises en charge.")
            image.verify()
        with Image.open(io.BytesIO(data), formats=["PNG"]) as image:
            image.load()
    except (OSError, SyntaxError, Image.DecompressionBombError) as error:
        raise ValueError("PNG illisible ou incomplet.") from error


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def download(url):
    with build_opener(NoRedirect()).open(url, timeout=15) as response:
        return response.read(MAX_BYTES + 1)


def install(path, data):
    # A same-directory hard link publishes complete bytes and fails if the name exists.
    stream = NamedTemporaryFile(dir=path.parent, delete=False)
    temporary = Path(stream.name)
    try:
        with stream:
            stream.write(data)
        path.hardlink_to(temporary)
    finally:
        temporary.unlink()


def collect(rows, root, allowed, interval, fetch=download, sleep=time.sleep):
    exists = safe_path(root, directory=True)
    if allowed and not exists:
        root.mkdir(exist_ok=True)
        safe_path(root, directory=True)
    attempted = throttled = False
    for row in rows:
        ident = row["api_football_id"]
        row["status"] = "unmapped"
        if ident is None:
            continue
        path = root / f"{api_id(str(ident))}.png"
        try:
            if safe_path(path):
                with path.open("rb") as stream:
                    validate_png(stream.read(MAX_BYTES + 1))
                row["status"] = "available"
                continue
        except (OSError, ValueError):
            row["status"] = "invalid-local"
            continue
        if ident not in allowed or throttled:
            row["status"] = "deferred-rate-limit" if ident in allowed else "missing"
            continue
        if attempted:
            sleep(interval)
        attempted = True
        try:
            data = fetch(f"{MEDIA}/{ident}.png")
            validate_png(data)
            install(path, data)
            row["status"] = "downloaded"
        except HTTPError as error:
            error.close()
            row["status"] = f"http-{error.code}"
            throttled = error.code == 429
        except (URLError, TimeoutError):
            row["status"] = "network-error"
        except ValueError:
            row["status"] = "invalid-download"
        except OSError:
            row["status"] = "write-error"
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--clubs", required=True, type=Path)
    parser.add_argument("--authorized-id", action="append", type=api_id, default=[])
    parser.add_argument("--interval", type=float, default=2.0)
    args = parser.parse_args()
    if not 1 <= args.interval <= 300:
        parser.error("--interval doit être compris entre 1 et 300 secondes.")
    try:
        rows = manifest(read_rows(catalog_file(args.clubs, ".tsv"), "\t"), read_rows(IDENTITIES, ","))
        allowed = set(args.authorized_id)
        if allowed - {row["api_football_id"] for row in rows}:
            raise ValueError("Un identifiant autorisé est absent du manifeste.")
        result = collect(rows, STORAGE, allowed, args.interval)
        print(json.dumps(result, indent=2))
        return int(any(row["api_football_id"] in allowed
                       and row["status"] not in {"available", "downloaded"} for row in result))
    except (KeyError, OSError, ValueError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    sys.exit(main())
