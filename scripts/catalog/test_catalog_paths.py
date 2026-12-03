import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from preview_overall_ratings import catalog_cache, catalog_output, read_json


class CatalogPathsTest(unittest.TestCase):
    def setUp(self):
        scratch = self.enterContext(TemporaryDirectory())
        self.root = Path(scratch).resolve() / "work"
        self.outside = self.root.with_name("work-neighbour")
        self.root.mkdir()
        self.outside.mkdir()
        self.enterContext(patch("preview_overall_ratings.gettempdir", return_value=str(self.root)))
        self.enterContext(patch.dict(os.environ, {name: "" for name in (
            "COACH_CATALOG_ROOTS", "LOCALAPPDATA", "OneDrive", "OneDriveConsumer", "OneDriveCommercial",
        )}))

    def test_reads_json_in_temp_onedrive_and_configured_root(self):
        source = self.root / "profile.JSON"
        source.write_text('{"season": 2026}', encoding="utf-8-sig")
        self.assertEqual({"season": 2026}, read_json(source))
        external = self.outside / source.name
        external.write_bytes(source.read_bytes())
        for variable in ("OneDrive", "COACH_CATALOG_ROOTS"):
            with patch.dict(os.environ, {variable: str(self.outside)}):
                self.assertEqual({"season": 2026}, read_json(external))

    def test_rejects_escape_through_dot_dot_or_similar_prefix(self):
        source = self.outside / "private.json"
        source.write_text("{}", encoding="utf-8")
        for candidate in (source, self.root / ".." / self.outside.name / source.name):
            with self.assertRaisesRegex(ValueError, "hors des répertoires"):
                read_json(candidate)

    def test_rejects_non_regular_or_wrong_type(self):
        source = self.root / "profile.txt"
        source.write_text("{}", encoding="utf-8")
        directory = self.root / "directory.json"
        directory.mkdir()
        for candidate in (source, directory):
            with self.assertRaises(ValueError):
                read_json(candidate)

    def test_rejects_symlink_escape_and_cache_links(self):
        source = self.outside / "private.json"
        source.write_text("{}", encoding="utf-8")
        link = self.root / "link.json"
        directory_link = self.root / "linked-directory"
        try:
            link.symlink_to(source)
            directory_link.symlink_to(self.outside, target_is_directory=True)
        except OSError as error:
            self.skipTest(f"Création de liens symboliques indisponible : {error}")
        for candidate in (link, directory_link / source.name):
            with self.assertRaises(ValueError):
                read_json(candidate)
        with patch.dict(os.environ, {"COACH_CATALOG_ROOTS": str(self.outside)}):
            with self.assertRaises(ValueError):
                read_json(directory_link / source.name, root=self.root)
            with self.assertRaises(ValueError):
                catalog_output(directory_link / "new", self.root / "cache")

    def test_cache_default_and_output_exclusion(self):
        cache = self.outside / "Coach/catalog-cache"
        cache.mkdir(parents=True)
        source = cache / "league.json"
        source.write_text("{}", encoding="utf-8")
        with patch.dict(os.environ, {"LOCALAPPDATA": str(self.outside)}):
            self.assertEqual(cache, catalog_cache(cache))
            self.assertEqual({}, read_json(source, root=cache))
        default_cache = self.root / "cache"
        default_cache.mkdir()
        self.assertEqual(self.root / "new-review", catalog_output(self.root / "new-review", default_cache))
        with self.assertRaisesRegex(ValueError, "hors du dépôt et du cache"):
            catalog_output(default_cache / "new-review", default_cache)
