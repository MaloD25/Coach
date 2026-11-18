ALTER TABLE career_fixtures
    ADD COLUMN home_goals INTEGER,
    ADD COLUMN away_goals INTEGER,
    ADD CONSTRAINT chk_career_fixture_scores
        CHECK (
            (home_goals IS NULL AND away_goals IS NULL)
            OR (
                home_goals IS NOT NULL
                AND away_goals IS NOT NULL
                AND home_goals >= 0
                AND away_goals >= 0
            )
        );