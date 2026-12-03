import tempfile
import unittest
from pathlib import Path

from build_final_catalog import HEADERS
from verify_postgres_catalog import compare_entity_rows, keys_by_source, read_records


class PostgresCatalogVerificationTest(unittest.TestCase):
    def test_existing_ids_and_outside_players_are_preserved(self):
        key = ("wikidata", "Q1", "17")
        extra = ("", "", "21")
        old = [*key, "Prénom Nom", "AG", "80", "France", "wikidata", "Q2", "old-hash"]
        outside = [*extra, "Hors catalogue", "BU", "70", "", "", "", "same-hash"]
        expected = ["wikidata", "Q1", "Prénom Nom", "AD", "85", "France", "AG;BU", "wikidata", "Q2"]
        new = [*key, *expected[2:6], *expected[7:], "new-hash"]
        before = {key: old, extra: outside}
        after = {key: new, extra: outside.copy()}
        specs = HEADERS["players"]
        rows = [dict(zip(specs, expected))]
        self.assertEqual(1, compare_entity_rows(before, after, specs, rows, {"17": ["BU", "AG"]})[1])
        changed_id = ("wikidata", "Q1", "42")
        with self.assertRaises(ValueError):
            compare_entity_rows(before, {changed_id: new, extra: outside}, specs, rows, {})
        after[extra][-1] = "changed"
        with self.assertRaisesRegex(ValueError, "hors catalogue"):
            compare_entity_rows(before, after, specs, rows, {"17": ["AG", "BU"]})

    def test_duplicate_external_keys_are_detected_despite_unique_db_ids(self):
        with self.assertRaises(ValueError):
            keys_by_source([("api-football", "7", "1"), ("api-football", "7", "2")])

    def test_orphans_and_missing_fk_export_are_detected(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "rows.tsv"
            path.write_text("fk\tclub_player_fk\tclub_players\t0\n", encoding="utf-8")
            self.assertEqual(1, len(read_records(path)["fk"]))
            for value in ("fk\tclub_player_fk\tclub_players\t1\n", ""):
                path.write_text(value, encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "orpheline"):
                    read_records(path)


if __name__ == "__main__":
    unittest.main()
