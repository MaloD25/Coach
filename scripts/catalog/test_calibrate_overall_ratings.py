import csv
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from calibrate_overall_ratings import (
    ANCHORS, FEATURES, club_context, coach_reference, contextual_features, evaluate, hybrid, load_reference,
    metrics, train, write_comparison_csv,
)
from preview_overall_ratings import DEFAULTS, compare
from test_preview_overall_ratings import block, player


class CalibratedRatingsTest(unittest.TestCase):
    def test_comparison_csv_keeps_club_name_and_strength_in_separate_columns(self):
        features = dict.fromkeys(FEATURES, 0) | {"club": 0.75}
        row = dict(id="1", club="Équipe de Lyon", proposed=80, manual=82, new_final=82,
                   new_rarity="Titulaire", features=features)
        with TemporaryDirectory() as directory:
            path = Path(directory) / "comparatif.csv"
            write_comparison_csv(path, [row])
            with path.open(encoding="utf-8-sig", newline="") as stream:
                reader = csv.DictReader(stream, delimiter=";")
                values = next(reader)
                self.assertEqual(len(reader.fieldnames), len(set(reader.fieldnames)))
        self.assertEqual("Équipe de Lyon", values["club"])
        self.assertEqual("0.75", values["club_strength"])
        self.assertEqual(["1", "80", "82", "82", "Titulaire"],
                         [values[key] for key in ("id", "proposed", "manual", "new_final", "new_rarity")])

    def test_coach_scale_and_bounded_hybrid(self):
        for rating, expected in ANCHORS:
            self.assertEqual(expected, coach_reference(rating))
        self.assertEqual(90.5, coach_reference(89))
        self.assertEqual((86, 0), hybrid(86, None, 1000))
        self.assertEqual((86, 0), hybrid(86, 30, 90))
        self.assertEqual((85, -1), hybrid(86, 30, 495))
        self.assertEqual((88, 2), hybrid(86, 100, 900))
        self.assertEqual((84, -2), hybrid(86, 30, 1800))
        self.assertEqual((81, 1), hybrid(80, 85, 900))

    def test_fit_does_not_read_validation_targets(self):
        features = dict.fromkeys(FEATURES, 0) | {"intercept": 1}
        rows = [{"id": "1", "features": features}, {"id": "2", "features": features}]
        sample = {"1": {"rating": 61, "split": "calibration"}, "2": {"rating": 80, "split": "validation"}}
        weights = train(rows, sample)
        sample["2"]["rating"] = 98
        self.assertEqual(weights, train(rows, sample))
        self.assertGreater(weights["intercept"], FEATURES["intercept"][0])

    def test_published_rating_and_reference_do_not_change_contextual_validation(self):
        row = dict(B=76, published_rating=90, rated_minutes_2025=600, rated_minutes_2026=100,
                   features=dict.fromkeys(FEATURES, 0) | {"intercept": 1})
        weights = {key: prior for key, (prior, _, _) in FEATURES.items()}
        evaluate(row, weights, None, 900)
        self.assertEqual(90, row["proposed"])
        self.assertEqual(0, row["adjustment"])
        independent = row["independent"]
        evaluate(row, weights, {"rating": 90}, 900)
        self.assertEqual(92, row["reference"])
        self.assertGreater(row["proposed"], row["B"])
        self.assertEqual(independent, row["independent"])

    def test_club_strength_uses_domestic_results_and_nonqualifying_europe(self):
        def fixture(ident, league, stage, goals):
            return {"league": {"id": league, "season": 2025, "round": stage},
                    "fixture": {"id": ident, "status": {"short": "FT"}},
                    "teams": {"home": {"id": 50}, "away": {"id": 51}},
                    "goals": {"home": goals[0], "away": goals[1]}}

        with TemporaryDirectory() as directory:
            path = Path(directory) / "v1-fixtures-from=x-league=39-season=2025-status=FT-AET-PEN-to=y.json"
            samples = [fixture(index, 39, "Regular Season", (1, 0)) for index in range(17)]
            samples += [fixture(17, 2, "Quarter-finals", (1, 0)), fixture(18, 2, "Play-offs", (1, 0))]
            path.write_text(json.dumps({"payload": {"response": samples + samples}}), encoding="utf-8")
            contexts = club_context(Path(directory), {(39, 50): (20, 20)})
        self.assertEqual((0.7, 0.85), contexts[(39, 50)])
        self.assertEqual((0, 0.85), contexts[(39, 51)])

    def test_club_and_role_evidence_is_gated_by_participation(self):
        played = block(2025, 7.5, 2600)
        played["data"]["games"]["lineups"] = 28
        examples = [player(1, played), player(2)]
        rows, _ = compare(examples, {}, {}, {}, DEFAULTS)
        context = {(39, 50): (1, 1)}
        active, reserve = [contextual_features(item, row, context, {"Attacker": 77})
                           for item, row in zip(examples, rows)]
        self.assertGreater(active["role"], 0)
        self.assertGreater(active["club"], reserve["club"])
        self.assertEqual((0, 0, 0), (reserve["role"], reserve["elite"], reserve["minutes"]))

    def test_benchmark_controls_source_and_set_membership(self):
        header = "id,base_overall,source,split,profile\n"
        with TemporaryDirectory() as directory:
            path = Path(directory) / "benchmark.csv"
            valid = ("1,90,https://www.ea.com/1,calibration,Élite\n"
                     "2,70,https://www.ea.com/2,validation,Rotation\n")
            path.write_text(header + valid, encoding="utf-8")
            self.assertEqual(90, load_reference(path, {"1", "2"}, benchmark=True)["1"]["rating"])
            with self.assertRaises(ValueError):
                load_reference(path, {"1"}, benchmark=True)
            for content in (valid.replace("2,70", "1,70"), valid.replace("2,70", "2,0"),
                            valid.replace("validation", "calibration"), valid.replace("www.ea.com", "example.com")):
                path.write_text(header + content, encoding="utf-8")
                with self.assertRaises(ValueError):
                    load_reference(path, {"1", "2"}, benchmark=True)

    def test_metrics_keep_unrated_rows_out_of_b_comparison(self):
        records = [({"B": 85}, 90), ({"B": None}, 45), ({"B": 80}, 80)]
        self.assertEqual("2 / 2.50 / 1 / 100%", metrics(records, "B"))


if __name__ == "__main__":
    unittest.main()
