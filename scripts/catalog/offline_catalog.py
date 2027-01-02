"""Private catalogue backup and disposable offline restore for Coach (PostgreSQL 17)."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import time
from contextlib import contextmanager

ROOT = Path(__file__).resolve().parents[2]
TABLES = ("leagues", "real_clubs", "players", "player_secondary_positions", "goalkeeper_attributes")
SEQUENCES = tuple(table + "_id_seq" for table in TABLES[:3])
SOURCE = "coach-database-1"
RANKINGS = ROOT / "backend/src/main/resources/catalog/european-rankings-2025.tsv"


def docker(*args, data=None, env=None):
    return subprocess.run(["docker", *args], input=data, stdout=subprocess.PIPE,
                          env=env, check=True, timeout=600).stdout


def fingerprint(container):
    queries = [
        f"SELECT '{table}',count(*),encode(sha256(convert_to(coalesce("
        f"string_agg(row_data,'' ORDER BY row_data COLLATE \"C\"),''),'UTF8')),'hex') "
        f"FROM (SELECT to_jsonb(t)::text row_data FROM public.{table} t) rows;"
        for table in TABLES
    ]
    queries.extend(f"SELECT '{seq}',last_value,is_called FROM public.{seq};" for seq in SEQUENCES)
    queries.append("SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1;")
    sql = "BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;\n" + "\n".join(queries) + "\nCOMMIT;"
    return docker("exec", "-i", container, "sh", "-c",
                  'psql -XqAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
                  data=sql.encode()).decode().splitlines()


def digest(data):
    return hashlib.sha256(data).hexdigest()


def backup_directory():
    base = Path(os.environ.get("LOCALAPPDATA", ""))
    if not base.is_absolute():
        raise ValueError("An absolute LOCALAPPDATA is required")
    directory = (base / "Coach" / "backups").resolve()
    if any((parent / ".git").exists() for parent in (directory, *directory.parents)):
        raise ValueError("Backup directory must be outside the repository")
    return directory


def backup():
    directory = backup_directory()
    before = fingerprint(SOURCE)
    selection = " ".join("-t public." + name for name in TABLES + SEQUENCES)
    data = docker("exec", "-e", "PGOPTIONS=-c default_transaction_read_only=on", SOURCE,
                  "sh", "-c", 'pg_dump -Fc -a --strict-names -U "$POSTGRES_USER" '
                  '-d "$POSTGRES_DB" ' + selection)
    if not data.startswith(b"PGDMP") or before != fingerprint(SOURCE):
        raise RuntimeError("Invalid archive or concurrent catalogue change")
    folder = directory / ("api01-" + secrets.token_hex(8))
    folder.mkdir(parents=True, exist_ok=False)
    (folder / "catalog.dump").write_bytes(data)
    rankings = RANKINGS.read_bytes()
    (folder / RANKINGS.name).write_bytes(rankings)
    manifest = dict(sha256=digest(data), rankings=digest(rankings), rows=before)
    (folder / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(folder.name, manifest["sha256"])


@contextmanager
def isolated(*args, env):
    container = docker("run", "--pull=never", "-d", "--rm", *args, env=env).decode().strip()
    if not re.fullmatch("[0-9a-f]{64}", container):
        raise RuntimeError("Unexpected Docker ID")
    try:
        yield container
    finally:
        docker("stop", container)


def wait_until(container, marker):
    for _ in range(120):
        logs = subprocess.run(["docker", "logs", container], capture_output=True, timeout=10)
        if marker in logs.stdout + logs.stderr:
            return
        if logs.returncode:
            break
        time.sleep(1)
    raise RuntimeError("Container startup failed or timed out")


def verify(name):
    if not re.fullmatch("api01-[0-9a-f]{16}", name):
        raise ValueError("Invalid archive name")
    folder = backup_directory() / name
    files = ("manifest.json", "catalog.dump", RANKINGS.name)
    if any((folder / f).resolve() != folder / f for f in files):
        raise ValueError("Invalid archive directory")
    manifest = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    data = (folder / "catalog.dump").read_bytes()
    if (digest(data) != manifest["sha256"] or digest(RANKINGS.read_bytes()) != manifest["rankings"]
            or digest((folder / RANKINGS.name).read_bytes()) != manifest["rankings"]):
        raise ValueError("Archive or ranking mismatch")
    jar, = (ROOT / "backend/target").glob("coach-backend-*.jar")
    password = secrets.token_hex(32)
    env = dict(os.environ, POSTGRES_PASSWORD=password, SPRING_DATASOURCE_PASSWORD=password)
    with isolated("--network=none", "-e", "POSTGRES_PASSWORD", "-e", "POSTGRES_DB=coach_check",
                  "-e", "POSTGRES_USER=coach_check", "postgres:17", env=env) as db:
        wait_until(db, b"PostgreSQL init process complete")
        network = "--network=container:" + db
        app = (network, "--mount", f"type=bind,src={jar},dst=/coach.jar,readonly",
               "-e", "SPRING_DATASOURCE_PASSWORD", "-e", "SPRING_DATASOURCE_USERNAME=coach_check",
               "-e", "SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/coach_check",
               "maven:3.9-eclipse-temurin-25", "java", "-jar", "/coach.jar")
        with isolated(*app, env=env) as backend:
            wait_until(backend, b"Started CoachBackendApplication")
        if manifest["rows"][-1] != fingerprint(db)[-1]:
            raise RuntimeError("Flyway version mismatch")
        docker("exec", "-i", db, "pg_restore", "--single-transaction", "--exit-on-error",
               "--no-owner", "--no-acl", "-U", "coach_check", "-d", "coach_check", data=data)
        if fingerprint(db) != manifest["rows"]:
            raise RuntimeError("Table, sequence or Flyway mismatch")
        if docker("exec", db, "psql", "-XAt", "-U", "coach_check", "-d", "coach_check",
                  "-c", "SELECT count(*) FROM users").strip() != b"0":
            raise RuntimeError("Expected an empty account table")
        print("Restoration verified", flush=True)
        with isolated(*app, env=env) as backend:
            wait_until(backend, b"Started CoachBackendApplication")
            smoke = Path(__file__).with_name("offline_smoke.py").read_bytes()
            print(docker("run", "--pull=never", "--rm", "-i", network,
                         "-e", "COACH_DISPOSABLE_TEST=1", "python:3.13-slim",
                         "python", "-", data=smoke).decode())
            counts = docker("exec", db, "psql", "-XAt", "-U", "coach_check", "-d", "coach_check",
                            "-c", "SELECT (SELECT count(*) FROM users), (SELECT count(*) FROM club_players),"
                            "(SELECT count(*) FROM career_opponent_rosters), (SELECT count(*) FROM pack_opening_cards)")
            print("Users, squad, rosters, cards:", counts.decode().strip())
            if counts.strip() != b"1|22|95|5":
                raise RuntimeError("Unexpected game state")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--backup", action="store_true")
    action.add_argument("--verify", metavar="ARCHIVE")
    options = parser.parse_args()
    if options.backup:
        backup()
    else:
        verify(options.verify)
