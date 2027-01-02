import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import offline_catalog as catalog


class OfflineCatalogTest(unittest.TestCase):
    def setUp(self):
        self.base = Path(self.enterContext(TemporaryDirectory())).resolve()
        self.enterContext(patch.dict(os.environ, LOCALAPPDATA=str(self.base)))
        self.command = self.enterContext(patch.object(catalog, "docker", return_value=b"PGDMPtest"))
        self.rows = self.enterContext(patch.object(catalog, "fingerprint", return_value=["41"]))

    def test_only_catalog_is_selected_and_tampering_blocks_restore(self):
        catalog.backup()
        args = self.command.call_args.args
        self.assertIn("PGOPTIONS=-c default_transaction_read_only=on", args)
        selection = args[-1].split(" -t ")[1:]
        self.assertEqual(set(selection), {"public." + name for name in (
            "players", "real_clubs", "leagues", "goalkeeper_attributes", "player_secondary_positions",
            "leagues_id_seq", "real_clubs_id_seq", "players_id_seq")})
        folder, = catalog.backup_directory().iterdir()
        manifest = json.loads((folder / "manifest.json").read_text())
        self.assertEqual(manifest["rows"], ["41"])
        for path in (folder / "catalog.dump", folder / catalog.RANKINGS.name):
            data = path.read_bytes()
            path.write_bytes(data + b"x")
            with self.assertRaisesRegex(ValueError, "mismatch"):
                catalog.verify(folder.name)
            path.write_bytes(data)
        self.command.assert_called_once()

    def test_concurrent_change_leaves_no_archive(self):
        self.rows.side_effect = [["old"], ["new"]]
        with self.assertRaisesRegex(RuntimeError, "concurrent"):
            catalog.backup()
        self.assertFalse(catalog.backup_directory().exists())

    def test_invalid_destinations_and_paths_are_rejected_before_docker(self):
        for name in ("../api01-0000000000000000", "coach-database-1", "--help"):
            with self.assertRaises(ValueError):
                catalog.verify(name)
        (self.base / ".git").touch()
        with self.assertRaisesRegex(ValueError, "outside"):
            catalog.backup()
        with patch.dict(os.environ, LOCALAPPDATA=""):
            with self.assertRaisesRegex(ValueError, "absolute"):
                catalog.backup()
        self.command.assert_not_called()

    def test_cleanup_targets_only_created_container_even_on_failure(self):
        self.command.return_value = b"a" * 64
        with self.assertRaisesRegex(RuntimeError, "failed"):
            with catalog.isolated("--network=none", "postgres:17", env={}):
                raise RuntimeError("failed")
        self.command.assert_called_with("stop", "a" * 64)
