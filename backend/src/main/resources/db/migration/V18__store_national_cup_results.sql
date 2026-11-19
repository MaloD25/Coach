ALTER TABLE career_fixtures
    ADD COLUMN cup_slot INTEGER,
    ADD COLUMN home_penalties INTEGER,
    ADD COLUMN away_penalties INTEGER,
    ADD CONSTRAINT uq_career_cup_slot
        UNIQUE (competition_id, round_no, cup_slot),
    ADD CONSTRAINT chk_career_cup_slot
        CHECK (
            cup_slot IS NULL
            OR (round_no = 1 AND cup_slot BETWEEN 1 AND 4)
            OR (round_no = 2 AND cup_slot BETWEEN 1 AND 2)
            OR (round_no = 3 AND cup_slot = 1)
        ),
    ADD CONSTRAINT chk_career_cup_penalties
        CHECK (
            (
                home_penalties IS NULL
                AND away_penalties IS NULL
                AND (
                    cup_slot IS NULL
                    OR home_goals IS NULL
                    OR home_goals <> away_goals
                )
            )
            OR (
                cup_slot IS NOT NULL
                AND home_goals IS NOT NULL
                AND away_goals IS NOT NULL
                AND home_goals = away_goals
                AND home_penalties IS NOT NULL
                AND away_penalties IS NOT NULL
                AND home_penalties >= 0
                AND away_penalties >= 0
                AND home_penalties <> away_penalties
            )
        );