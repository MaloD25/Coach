import math
import unittest
from collections import Counter

from calibrate_final import Metrics, Parameters, defense_variants, keeps_defender_thresholds, select_defense


class DefenderThresholdsTest(unittest.TestCase):
    def test_compares_both_thresholds_with_absolute_tolerance(self):
        cases = (
            (6, .58, True),
            (math.nextafter(6, math.inf), math.nextafter(.58, -math.inf), True),
            (6.000001, .58, False),
            (6, .580001, False),
            (5.5, .58, False),
            (6, .56, False),
        )
        for goals, defense, expected in cases:
            with self.subTest(goals=goals, defense=defense):
                self.assertEqual(expected, keeps_defender_thresholds(goals, defense))

    def test_grid_keeps_the_reference_once(self):
        settings = defense_variants()
        self.assertEqual(45, len(settings))
        self.assertEqual(1, list(settings.values()).count(settings['reference']))

    def test_prefers_keeping_defender_thresholds_even_with_rounding(self):
        settings = {
            'keeper-only': Parameters((1, math.nextafter(6, math.inf), 14, 26),
                                      (.627, math.nextafter(.58, -math.inf), .50, .47)),
            'keeper-and-defenders': Parameters((1, 5.5, 14, 26), (.627, .56, .50, .47)),
        }
        metrics = {key: Metrics() for key in settings}
        metrics['keeper-only'].positions[0] = Counter(G=6, D=11, M=24, A=59)
        metrics['keeper-and-defenders'].positions[0] = Counter(G=5, D=10, M=25, A=60)
        for result in metrics.values():
            result.seasons = 100
        self.assertEqual('keeper-only', select_defense(settings, metrics))
        self.assertEqual('keeper-only', select_defense(dict(reversed(list(settings.items()))), metrics))
