import io
import stat
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import Mock
from urllib.error import HTTPError, URLError

from PIL import Image

from collect_club_logos import MEDIA, NoRedirect, collect, install, manifest, validate_png


def club(ident, source="api-football"):
    return dict(source=source, source_club_id=ident, name="Club",
                league_source="api-football", league_source_id="61")


def png(size=(2, 2)):
    stream = io.BytesIO()
    Image.new("RGBA", size, (0, 0, 0, 17)).save(stream, "PNG")
    return stream.getvalue()


class ClubLogoTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name) / "logos"

    def test_resolves_direct_and_historical_identity(self):
        aliases = [dict(kind="club", source="wikidata", source_id="Q42", api_football_id="99")]
        rows = manifest([club("15"), club("Q42", "wikidata"), club("Q43", "wikidata")], aliases)
        self.assertEqual([15, 99, None], [row["api_football_id"] for row in rows])
        self.assertEqual(f"{MEDIA}/99.png", rows[1]["url"])

    def test_rejects_duplicate_keys_ids_and_aliases(self):
        alias = dict(kind="club", source="wikidata", source_id="Q42", api_football_id="15")
        for clubs, aliases in (([club("15")] * 2, []), ([club("15"), club("Q42", "wikidata")], [alias]),
                               ([club("15")], [alias, alias])):
            with self.subTest(clubs=clubs, aliases=aliases), self.assertRaises(ValueError):
                manifest(clubs, aliases)

    def test_preview_makes_no_requests_and_creates_no_directory(self):
        fetch = Mock()
        rows = collect(manifest([club("15")], []), self.root, set(), 2, fetch)
        self.assertEqual("missing", rows[0]["status"])
        self.assertFalse(self.root.exists())
        fetch.assert_not_called()

    def test_only_authorized_images_are_fetched_and_original_bytes_are_reused(self):
        image = png()
        fetch = Mock(return_value=image)
        rows = manifest([club("15"), club("16")], [])
        self.assertEqual(["downloaded", "missing"],
                         [r["status"] for r in collect(rows, self.root, {15}, 2, fetch)])
        self.assertEqual(image, (self.root / "15.png").read_bytes())
        self.assertEqual("available", collect(rows, self.root, {15}, 2, fetch)[0]["status"])
        fetch.assert_called_once_with(f"{MEDIA}/15.png")

    def test_preserves_invalid_local_file_and_rejects_bad_downloads(self):
        self.root.mkdir()
        local = self.root / "15.png"
        local.write_bytes(b"invalid")
        fetch = Mock(return_value=png()[:-18])
        rows = collect(manifest([club("15"), club("16")], []), self.root, {15, 16}, 2, fetch)
        self.assertEqual(["invalid-local", "invalid-download"], [r["status"] for r in rows])
        self.assertEqual(b"invalid", local.read_bytes())
        self.assertFalse((self.root / "16.png").exists())
        fetch.assert_called_once_with(f"{MEDIA}/16.png")
        with self.assertRaises(ValueError):
            validate_png(png((1025, 1)))

    def test_handles_http_missing_network_and_rate_limiting(self):
        fetch = Mock(side_effect=[HTTPError("", 404, "", {}, None), URLError("unreachable"),
                                  HTTPError("", 429, "", {}, None)])
        sleep = Mock()
        rows = collect(manifest([club(str(i)) for i in range(15, 19)], []),
                       self.root, {15, 16, 17, 18}, 2, fetch, sleep)
        self.assertEqual(["http-404", "network-error", "http-429", "deferred-rate-limit"],
                         [r["status"] for r in rows])
        self.assertEqual([((2,), {}), ((2,), {})], sleep.call_args_list)
        self.assertEqual(3, fetch.call_count)
        self.assertIsNone(NoRedirect().redirect_request(None, None, 302, "", {}, "https://example.test/"))

    def test_rejects_invalid_paths_and_never_overwrites(self):
        with self.assertRaises(ValueError):
            manifest([club("../15")], [])
        self.root.mkdir()
        path = self.root / "15.png"
        path.write_bytes(b"original")
        with self.assertRaises(FileExistsError):
            install(path, png())
        self.assertEqual(b"original", path.read_bytes())
        self.assertEqual([path], list(self.root.iterdir()))
        with self.assertRaises(ValueError):
            collect([], path, set(), 2)

    def test_rejects_redirected_local_storage(self):
        outside = self.root.with_name("outside")
        outside.mkdir()
        try:
            self.root.symlink_to(outside, target_is_directory=True)
        except OSError as error:
            self.skipTest(f"Liens symboliques indisponibles : {error}")
        with self.assertRaises(ValueError):
            collect([], self.root, set(), 2)
        self.root.unlink()
        self.root.mkdir()
        (self.root / "15.png").symlink_to(outside / "external.png")
        fetch = Mock()
        rows = collect(manifest([club("15")], []), self.root, {15}, 2, fetch)
        self.assertEqual("invalid-local", rows[0]["status"])
        fetch.assert_not_called()

    def test_rejects_windows_reparse_points_even_when_reported_as_directories(self):
        root = Mock()
        root.lstat.return_value = SimpleNamespace(st_mode=stat.S_IFDIR,
                                                   st_file_attributes=stat.FILE_ATTRIBUTE_REPARSE_POINT)
        with self.assertRaises(ValueError):
            collect([], root, set(), 2)


if __name__ == "__main__":
    unittest.main()
