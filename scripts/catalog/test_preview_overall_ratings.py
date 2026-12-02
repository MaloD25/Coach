import unittest

from preview_overall_ratings import ANCHORS, DEFAULTS, coach_scale, compare, ratings_for, round_coach, tier


def block(season, rating, minutes, league=39, club=50):
    return {"season": season, "apiCompetitionId": league, "apiClubId": club,
            "data": {"games": {"rating": rating, "minutes": minutes}}}


def player(identifier, *blocks, family="Attacker"):
    return {"apiPlayerId": str(identifier), "displayName": f"Joueur {identifier}",
            "currentClub": {"name": "Club", "apiClubId": 50},
            "currentLeague": {"name": "Ligue", "apiLeagueId": 39},
            "genericPosition": family, "statistics": blocks}


class OverallRatingsTest(unittest.TestCase):
    def test_interpolation_rounding_and_rarity_thresholds(self):
        for api, coach in ANCHORS:
            self.assertEqual(coach, coach_scale(api))
        self.assertAlmostEqual(75, coach_scale(6.7))
        self.assertEqual(0, round_coach(-10))
        self.assertEqual(71, round_coach(70.5))
        self.assertEqual(100, round_coach(103))
        self.assertEqual(["Tkt", "Rookie", "Rookie", "Titulaire", "Titulaire", "Star", "Star", "Goat"],
                         [tier(score) for score in (69, 70, 78, 79, 85, 86, 91, 92)])

    def test_weights_use_only_rated_minutes_and_keep_missing_distinct(self):
        example = player(1, block(2025, "6", 300), block(2025, "7", 600, club=51),
                         block(2026, 8, 450), block(2026, 4.99, 900, club=51),
                         block(2026, 0, 40, club=52), block(2026, None, 300, club=53))
        row = ratings_for(example, {}, DEFAULTS)
        self.assertAlmostEqual(6 + 2 / 3, row["api_2025"])
        self.assertEqual(8, row["api_2026"])
        self.assertAlmostEqual(0.75, row["weight_2025"])
        self.assertAlmostEqual(7, row["api_weighted"])
        self.assertEqual(450, row["rated_minutes_2026"])
        self.assertEqual(1, row["low_2026"])
        self.assertEqual(1, row["zero_rating_blocks"])
        self.assertIsNone(ratings_for(player(2, block(2026, 4, 90)), {}, DEFAULTS)["api_weighted"])

    def test_small_sample_is_attenuated_but_no_rating_is_invented(self):
        rows, _ = compare([player(1, block(2025, 7, 900)), player(2, block(2026, 9.5, 90)),
                           player(3, block(2026, 0, 900))], {}, {}, {}, DEFAULTS)
        self.assertAlmostEqual(7.25, rows[1]["api_combined"])
        self.assertEqual(9.5, rows[1]["api_weighted"])
        self.assertTrue(all(rows[2][variant] is None for variant in "ABC"))

    def test_club_bands_and_attenuation_apply_only_to_the_current_club(self):
        example = player(1, block(2025, 7, 900), block(2026, 7, 450), block(2026, 7, 900, club=51))
        for rank, full_bonus in ((2, 4), (5, 3), (10, 2), (15, 1), (16, 0)):
            row = ratings_for(example, {(39, 50): (rank, 20)}, DEFAULTS)
            self.assertEqual(full_bonus, row["club_bonus_full"])
            self.assertEqual(full_bonus / 2, row["club_bonus"])
        self.assertEqual(0, ratings_for(example, {}, DEFAULTS)["club_bonus"])

    def test_family_correction_is_bounded_and_changes_only_c(self):
        cfg = {**DEFAULTS, "family_minimum_players": 1}
        examples = [player(1, block(2025, 8, 900), family="Goalkeeper"), player(2, block(2025, 6, 900))]
        rows, shifts = compare(examples, {}, {}, {}, cfg)
        self.assertEqual((1, -2), shifts["Goalkeeper"])
        self.assertEqual((1, 2), shifts["Attacker"])
        self.assertEqual((96, 96, 94), tuple(rows[0][key] for key in "ABC"))
        self.assertEqual((64, 64, 66), tuple(rows[1][key] for key in "ABC"))


if __name__ == "__main__":
    unittest.main()
