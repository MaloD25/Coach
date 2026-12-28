import unittest

from build_final_catalog import (
    observation_pairs, approved_ratings, checked_text, index_unique, object_key, player_name, resolve_position, validate,
)


class FinalCatalogTest(unittest.TestCase):
    def test_incomplete_current_observations_fall_back_to_previous_season(self):
        row = dict(position="", historicalPosition="DC", observations2026="DG: DD",
                   observations2025="DG:4 DD:2")
        self.assertEqual(("DG", "observe-cible", "poste-historique/Defender/compositions-2025"),
                         resolve_position("42", row, {}, {}))

    def test_observation_pairs_preserve_ascii_boundaries_and_duplicates(self):
        self.assertEqual([("DD", "03"), ("DC", "5"), ("DD", "2"), ("G", "0")],
                         list(observation_pairs("éDD:03DC:5;DG:-1 DD:2G:0.1 AG:４")))
        self.assertEqual([], list(observation_pairs("X" * 250000 + ": :3 DC:")))
        self.assertEqual([("DG", "8")], list(observation_pairs("A:" * 50000 + "DG:8")))

    def test_long_unknown_positions_do_not_match_valid_suffixes(self):
        row = dict(position="", historicalPosition="DC", observations2025="",
                   observations2026="X" * 100000 + "DC:999, DG:3 DD:1")
        self.assertEqual(("DG", "observe-cible", "poste-historique/Defender/compositions-2026"),
                         resolve_position("42", row, {}, {}))
        row["observations2026"] = "DC:1, DD:8, DC:12"
        self.assertEqual("genere-gameplay", resolve_position("42", row, {}, {})[1])

    def test_exact_approved_notes_and_explicit_confirmation(self):
        row = dict(id="1", proposed="85", new_final="85", manual="85", new_rarity="Titulaire")
        self.assertEqual({"1": 85}, approved_ratings([row], {"1": 85}, {"1"})[1])
        for change in (dict(manual=""), dict(new_final="86"), dict(new_rarity="Star"), dict(proposed="101")):
            with self.subTest(change=change), self.assertRaises(ValueError):
                approved_ratings([row | change], {"1": 85}, {"1"})
        with self.assertRaises(ValueError):
            approved_ratings([row, row], {"1": 85}, {"1"})

    def test_historical_alias_cannot_be_replaced_by_provider_key(self):
        aliases = {"1100": "wikidata:Q28967995"}
        self.assertEqual(("wikidata", "Q28967995"), object_key({"coachKey": aliases["1100"]}, "1100", aliases))
        self.assertEqual(("api-football", "22"), object_key({}, "22", aliases))
        with self.assertRaises(ValueError):
            object_key({"coachKey": "api-football:1100"}, "1100", aliases)
        with self.assertRaises(ValueError):
            index_unique(["1", "1"], lambda value: value)

    def test_squad_family_has_priority_and_resolution_is_reproducible(self):
        player = {"referencePosition": "Attacker", "genericPosition": "Midfielder"}
        existing = dict(position="", historicalPosition="", observations2026="AG:8 | DG:3 | DD:3",
                        observations2025="")
        squad = {"11": {"position": "Defender"}}
        position = resolve_position("11", existing, player, squad)
        self.assertEqual(position, resolve_position("11", existing, player, squad))
        self.assertIn(position[0], ("DG", "DC", "DD"))
        self.assertEqual("genere-gameplay", position[1])
        self.assertEqual("DG", resolve_position("11", existing | {"observations2026": "DG:6 | DD:2"},
                                               player, squad)[0])
        self.assertEqual("observe-cible", resolve_position("11", existing | {"observations2026": "DG:6"},
                                                          player, squad)[1])

    def test_preserves_prior_post_and_rejects_unknown_family(self):
        existing = dict(position="MG", classification="observe", method="current-season")
        self.assertEqual("MG", resolve_position("1", existing, {}, {"1": {"position": "Goalkeeper"}})[0])
        with self.assertRaises(ValueError):
            resolve_position("1", dict(position="", historicalPosition=""), {}, {})

    def test_invalid_display_name_can_use_consolidated_full_name(self):
        self.assertEqual(("Marin Ljubičić", "nom-complet-CAT-04"),
                         player_name(dict(displayName="M. LjubiÄ\x8diÄ\x87", fullName="Marin Ljubičić"), {}))
        self.assertEqual(("Oscar Winther Højlund", "nom-complet-CAT-04"),
                         player_name(dict(displayName="O. HÃ¸jlund", fullName="Oscar Winther Højlund"), {}))
        self.assertEqual("João", checked_text("Joa\u0303o", 100))
        with self.assertRaises(ValueError):
            checked_text("Joueur\tInvalide", 100)

    def test_rejects_a_missing_organization_relation(self):
        aliases = {"players": {}, "leagues": {}, "clubs": {}}
        tables = {"leagues": {"1": ("a", "1", "Ligue", "France", 1)},
                  "clubs": {"2": ("a", "2", "Club", "a", "1")},
                  "players": {"3": ("a", "3", "Joueur", "BU", 75, "Inconnue", "", "a", "2")}}
        validate(tables, aliases)
        with self.assertRaises(ValueError):
            validate(tables | {"clubs": {}}, aliases)


if __name__ == "__main__":
    unittest.main()
