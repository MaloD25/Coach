import tempfile
import unittest
from pathlib import Path

from finalize_overall_ratings import (
    catalog_ids, estimate, finalize, read_registry, validated_overrides, write_registry,
)
from preview_overall_ratings import DEFAULTS, compare, tier
from test_preview_overall_ratings import block, player


class FinalRatingsTest(unittest.TestCase):
    def test_variant_b_history_and_manual_zero(self):
        examples = [player(1, block(2026, 8, 900)), player(2, block(2025, 6, 899)),
                    player(3, block(2025, None, 1000)), player(4, block(2026, 7, 100))]
        for item in examples[:3]:
            item["coachKey"] = "coach:" + item["apiPlayerId"]
        rows, _ = compare(examples, {(39, 50): (1, 20)}, {"coach:1": 80, "coach:2": 91, "coach:3": 89},
                          {}, DEFAULTS)
        finalized = finalize(rows, examples, {"2": 0}, 900)
        self.assertEqual((100, 91, 89, finalized[3]["B"]), tuple(row["automatic"] for row in finalized))
        self.assertEqual("Historique conservé", finalized[1]["source"])
        self.assertEqual(0, finalized[1]["final"])
        self.assertEqual("Tkt", tier(finalized[1]["final"]))
        self.assertEqual("Variante B", finalized[3]["source"])

    def test_missing_rating_uses_available_minutes_without_inventing_them(self):
        youth = player(1)
        youth["profile"] = {"age": 19}
        reserve = player(2, block(2025, 0, 900), block(2026, 4.9, 20))
        examples = [youth, reserve]
        rows, _ = compare(examples, {(39, 50): (1, 20)}, {}, {}, DEFAULTS)
        finalized = finalize(rows, examples, {}, 900)
        self.assertEqual((58, 72), tuple(row["final"] for row in finalized))
        self.assertEqual({2025: None, 2026: None}, finalized[0]["minutes"])
        self.assertEqual({2025: 900, 2026: 20}, finalized[1]["minutes"])
        self.assertEqual("Estimée avec temps de jeu", finalized[1]["source"])
        self.assertLessEqual(estimate(3000, 19, 100, 4), 78)

    def test_comparables_have_a_bounded_effect(self):
        example = player(1, block(2025, None, 270))
        peers = [player(index, block(2025, 7.8, 900)) for index in range(2, 12)]
        for population, expected in (([example, *peers[:-1]], 68), ([example, *peers], 70)):
            rows, _ = compare(population, {}, {}, {}, DEFAULTS)
            self.assertEqual(expected, finalize(rows, population, {}, 900)[0]["final"])

    def test_registry_rejects_unknown_duplicate_and_invalid_values(self):
        ids = {"1", "2"}
        invalid = [[("3", "80")], [("1", "80"), ("1", "85")], [("1", "101")],
                   [("1", "-1")], [("1", "84.5")], [("01", "80")]]
        for records in invalid:
            with self.subTest(records=records), self.assertRaises(ValueError):
                validated_overrides(records, ids)
        with self.assertRaises(ValueError):
            catalog_ids([player(1), player(1)])

    def test_workbook_requires_complete_unique_ids_and_numeric_corrections(self):
        ids = {"1", "2"}
        self.assertEqual({"2": 0}, validated_overrides([(2, 0), ("1", None)], ids, workbook=True))
        for records in [[("1", None)], [("1", True), ("2", None)], [("1", 1.5), ("2", None)],
                        [("1", "=80"), ("2", None)], [("1", "80"), ("2", None)]]:
            with self.subTest(records=records), self.assertRaises(ValueError):
                validated_overrides(records, ids, workbook=True)

    def test_registry_round_trip_preserves_approved_values(self):
        ids = {"1", "2", "10"}
        with tempfile.TemporaryDirectory() as directory:
            registry = Path(directory) / "overrides.csv"
            write_registry(registry, {"10": 100, "2": 0})
            previous = read_registry(registry, ids)
            corrections = validated_overrides([(2, None), ("10", 90), ("1", 73)], ids, workbook=True)
            write_registry(registry, previous | corrections)
            self.assertEqual({"1": 73, "2": 0, "10": 90}, read_registry(registry, ids))


if __name__ == "__main__":
    unittest.main()
