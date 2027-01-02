"""Exercise the disposable restore and HTTP scenario without Docker or network access."""
from contextlib import redirect_stdout
from email.message import Message
from io import BytesIO, StringIO
from itertools import product
import json
import os
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.request import HTTPHandler, Request
from urllib.response import addinfourl

import offline_catalog as catalog
import offline_smoke as smoke


class RestoreTest(unittest.TestCase):
    def setUp(self):
        root = Path(self.enterContext(TemporaryDirectory())).resolve()
        self.enterContext(patch.dict(os.environ, LOCALAPPDATA=str(root)))
        self.enterContext(patch.object(catalog, "ROOT", root))
        self.enterContext(redirect_stdout(StringIO()))
        jar = root / "backend/target/coach-backend-test.jar"
        jar.parent.mkdir(parents=True)
        jar.touch()
        self.users = b"0"
        self.counts = b"1|22|95|5"
        self.docker = self.enterContext(patch.object(catalog, "docker", side_effect=self.respond))
        self.real_fingerprint = catalog.fingerprint
        self.rows = self.enterContext(patch.object(catalog, "fingerprint", return_value=["players", "41"]))
        self.logs = self.enterContext(patch.object(catalog.subprocess, "run", return_value=SimpleNamespace(
            stdout=b"PostgreSQL init process complete. Started CoachBackendApplication", stderr=b"", returncode=0)))
        catalog.backup()
        folder, = catalog.backup_directory().iterdir()
        self.archive = folder.name
        self.docker.reset_mock()

    def respond(self, *args, **kwargs):
        if "PGOPTIONS=-c default_transaction_read_only=on" in args:
            return b"PGDMPtest"
        if args[0] == "run":
            return b"ok" if "COACH_DISPOSABLE_TEST=1" in args else b"a" * 64
        if "psql" in args:
            return self.users if args[-1] == "SELECT count(*) FROM users" else self.counts
        return b""

    def test_fingerprint_reads_a_single_consistent_snapshot(self):
        with patch.object(catalog, "docker", return_value=b"players|10|digest\n41\n") as command:
            snapshot = self.real_fingerprint("disposable")
        self.assertEqual(snapshot, ["players|10|digest", "41"])
        self.assertIn("disposable", command.call_args.args)
        sql = command.call_args.kwargs["data"].decode()
        self.assertTrue(sql.startswith("BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;"))
        self.assertTrue(sql.endswith("COMMIT;"))
        for table in catalog.TABLES + catalog.SEQUENCES:
            self.assertIn("FROM public." + table + " ", sql.replace(";", " "))
        self.assertIn("FROM flyway_schema_history", sql)

    def test_isolated_restore_uses_one_transaction(self):
        catalog.verify(self.archive)
        calls = self.docker.call_args_list
        starts = [c.args for c in calls if c.args[0] == "run"]
        self.assertEqual(len(starts), 4)
        self.assertIn("--network=none", starts[0])
        for args in starts[1:]:
            self.assertIn("--network=container:" + "a" * 64, args)
        self.assertIn("COACH_DISPOSABLE_TEST=1", starts[-1])
        restore, = [c for c in calls if "pg_restore" in c.args]
        self.assertIn("--single-transaction", restore.args)
        self.assertIn("--exit-on-error", restore.args)
        self.assertEqual(restore.kwargs["data"], b"PGDMPtest")
        self.assertEqual(sum(c.args[0] == "stop" for c in calls), 3)

    def test_wrong_schema_prevents_restore(self):
        self.rows.return_value = ["players", "40"]
        with self.assertRaisesRegex(RuntimeError, "Flyway"):
            catalog.verify(self.archive)
        self.assertFalse(any("pg_restore" in c.args for c in self.docker.call_args_list))

    def test_changed_rows_or_existing_accounts_prevent_smoke(self):
        for users, rows, error in [(b"0", ["changed", "41"], "mismatch"),
                                   (b"1", ["players", "41"], "empty account")]:
            with self.subTest(error=error):
                self.users = users
                self.rows.return_value = rows
                with self.assertRaisesRegex(RuntimeError, error):
                    catalog.verify(self.archive)
                self.assertFalse(any("COACH_DISPOSABLE_TEST=1" in c.args for c in self.docker.call_args_list))

    def test_incomplete_state_still_stops_database(self):
        self.counts = b"1|22|94|5"
        with self.assertRaisesRegex(RuntimeError, "Unexpected game state"):
            catalog.verify(self.archive)
        self.docker.assert_called_with("stop", "a" * 64)

    def test_failed_start_prevents_restore(self):
        self.logs.return_value = SimpleNamespace(stdout=b"", stderr=b"", returncode=1)
        with self.assertRaisesRegex(RuntimeError, "startup failed"):
            catalog.verify(self.archive)
        self.docker.assert_called_with("stop", "a" * 64)


class SmokeTest(unittest.TestCase):
    def setUp(self):
        self.requests = []
        self.season_id = 42
        self.posts = []
        self.steps = iter([dict(state="FINISHED")])
        self.result = "AVAILABLE"
        self.next_id = 43
        self.cookies = []
        self.enterContext(patch("http.cookiejar.CookieJar", return_value=self.cookies))
        self.enterContext(patch("urllib.request.build_opener", return_value=self))
        self.enterContext(redirect_stdout(StringIO()))

    def open(self, request, timeout):
        post = isinstance(request, Request)
        url = request.full_url if post else request
        base = "http://127.0.0.1:8080/api/"
        self.requests.append(url)
        self.assertTrue(url.startswith(base))
        path = url.removeprefix(base)
        progress = "clubs/me/calendar/seasons/42/progress"
        body = {}
        if post:
            self.assertEqual(request.get_method(), "POST")
            self.assertEqual(request.get_header("X-xsrf-token"), str(len(self.posts)))
            self.posts.append(path)
            if path == "clubs/me/calendar/season":
                body = dict(seasonId=self.season_id)
            elif path == "clubs/me/calendar/seasons/42/report/ballon-or":
                body = dict(status=self.result)
            elif path == "clubs/me/calendar/season/next":
                body = dict(seasonId=self.next_id)
        elif path == "auth/csrf":
            self.cookies[:] = [SimpleNamespace(name="XSRF-TOKEN", value=str(len(self.posts)))]
        else:
            self.assertEqual(path, progress)
            body = next(self.steps)
        response = BytesIO(json.dumps(body).encode())
        response.status = 200
        return response

    def scenario(self, enabled="1"):
        with patch.dict(os.environ, COACH_DISPOSABLE_TEST=enabled):
            runpy.run_path(str(Path(__file__).with_name("offline_smoke.py")), run_name="__main__")

    def test_requires_disposable_environment(self):
        with self.assertRaises(SystemExit):
            self.scenario("0")
        self.assertEqual(self.posts, [])

    def test_progresses_both_round_types_before_award_and_transition(self):
        self.steps = iter([dict(state="NEUTRAL_ROUND_READY", competitionId=4, round=2),
                           dict(state="PLAYER_MATCH_READY", matchId=86), dict(state="FINISHED")])
        self.scenario()
        self.assertEqual(self.posts, [
            "auth/register", "auth/login", "clubs", "clubs/me/calendar/season", "clubs/me/packs/1/open",
            "clubs/me/calendar/seasons/42/progress?competitionId=4&round=2",
            "clubs/me/calendar/matches/86/play", "clubs/me/calendar/seasons/42/report/ballon-or",
            "clubs/me/calendar/season/next"])

    def test_unknown_state_stops_progress(self):
        self.steps = iter([dict(state="UNKNOWN")])
        with self.assertRaisesRegex(RuntimeError, "Unknown progression"):
            self.scenario()
        self.assertEqual(self.posts[-1], "clubs/me/packs/1/open")

    def test_progress_has_a_finite_limit(self):
        self.steps = iter([dict(state="PLAYER_MATCH_READY", matchId=i) for i in range(1, 66)])
        with self.assertRaisesRegex(RuntimeError, "Season did not finish"):
            self.scenario()
        self.assertEqual(self.posts[-1], "clubs/me/calendar/matches/65/play")

    def test_unavailable_award_prevents_transition(self):
        self.result = "UNAVAILABLE"
        with self.assertRaisesRegex(RuntimeError, "unavailable"):
            self.scenario()
        self.assertNotIn("clubs/me/calendar/season/next", self.posts)

    def test_must_enter_a_new_season(self):
        self.next_id = 42
        with self.assertRaisesRegex(RuntimeError, "did not change"):
            self.scenario()

    def test_bad_season_stops_before_pack_or_progress(self):
        for value in (0, -1, True, 1.5, None, "42", "42/other", 2**63, [], {}):
            with self.subTest(value=value):
                self.season_id = value
                self.requests.clear()
                with self.assertRaises(ValueError):
                    self.scenario()
                self.assertEqual(len(self.requests), 8)
                self.assertTrue(self.requests[-1].endswith("/calendar/season"))

    def test_bad_round_or_match_stops_before_even_requesting_csrf(self):
        for step in (dict(state="PLAYER_MATCH_READY", matchId="1/other"),
                     dict(state="PLAYER_MATCH_READY", matchId=False),
                     dict(state="NEUTRAL_ROUND_READY", competitionId="1&round=3", round=1),
                     dict(state="NEUTRAL_ROUND_READY", competitionId=2**63, round=1),
                     dict(state="NEUTRAL_ROUND_READY", competitionId=1, round=2**31),
                     dict(state="NEUTRAL_ROUND_READY", competitionId=1, round=0)):
            with self.subTest(step=step):
                self.requests.clear()
                self.steps = iter([step])
                with self.assertRaises(ValueError):
                    self.scenario()
                self.assertEqual(len(self.requests), 11)
                self.assertTrue(self.requests[-1].endswith("/seasons/42/progress"))


class RouteTest(unittest.TestCase):
    def test_rejects_free_paths_and_unexpected_arguments_before_io(self):
        with patch.object(smoke.client, "open") as send:
            for args in [("auth/login",), ("clubs/other",), ("https://example.invalid/",),
                         (smoke.Route.PLAY,), (smoke.Route.CLUB, 1), (smoke.Route.ROUND, 1, 2)]:
                with self.subTest(args=args), self.assertRaises(ValueError):
                    smoke.post(*args)
            send.assert_not_called()

    def test_accepts_java_upper_bounds(self):
        self.assertEqual(smoke.post_url(smoke.Route.ROUND, (2**63 - 1, 1, 2**31 - 1)),
                         "http://127.0.0.1:8080/api/clubs/me/calendar/seasons/9223372036854775807/"
                         "progress?competitionId=1&round=2147483647")

    def test_redirects_never_reach_a_second_transport(self):
        requests = [smoke.BASE + "auth/csrf", Request(smoke.BASE + "clubs", data=b"{}", method="POST")]
        targets = ("/api/other", "http://127.0.0.1:9090/", "https://example.invalid/")
        for request, code, target in product(requests, (301, 302, 303, 307, 308), targets):
            with self.subTest(request=request, code=code, target=target):
                url = request.full_url if isinstance(request, Request) else request
                headers = Message()
                headers["Location"] = target
                response = addinfourl(BytesIO(), headers, url, code)
                response.msg = "Redirect"
                with (patch.object(HTTPHandler, "http_open", return_value=response) as http,
                      patch("urllib.request.HTTPSHandler.https_open") as https,
                      patch("socket.create_connection", side_effect=AssertionError("Unexpected network"))):
                    with self.assertRaises(HTTPError) as error:
                        smoke.client.open(request, timeout=15)
                    error.exception.close()
                    self.assertEqual(error.exception.code, code)
                    http.assert_called_once()
                    https.assert_not_called()
