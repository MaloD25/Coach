ALTER TABLE clubs ADD COLUMN european_choice VARCHAR(20)
    CHECK (european_choice IN ('NONE', 'CHAMPIONS_LEAGUE', 'EUROPA_LEAGUE'));

CREATE TABLE career_european_rankings (
    season_id BIGINT NOT NULL REFERENCES career_seasons(id) ON DELETE CASCADE,
    league_id BIGINT NOT NULL REFERENCES leagues(id),
    ranking_position INTEGER NOT NULL CHECK (ranking_position > 0),
    real_club_id BIGINT NOT NULL REFERENCES real_clubs(id),
    PRIMARY KEY (season_id, league_id, ranking_position),
    UNIQUE (season_id, real_club_id)
);

ALTER TABLE career_fixtures
    ADD COLUMN home_extra_goals INTEGER,
    ADD COLUMN away_extra_goals INTEGER,
    ADD CONSTRAINT chk_career_fixture_extra_time CHECK (
        (home_extra_goals IS NULL AND away_extra_goals IS NULL)
        OR (bracket_slot IS NOT NULL AND home_goals IS NOT NULL AND away_goals IS NOT NULL
            AND home_extra_goals IS NOT NULL AND away_extra_goals IS NOT NULL
            AND home_extra_goals BETWEEN 0 AND home_goals AND away_extra_goals BETWEEN 0 AND away_goals)
    ),
    DROP CONSTRAINT chk_career_cup_penalties,
    ADD CONSTRAINT chk_career_cup_penalties CHECK (
        (home_penalties IS NULL AND away_penalties IS NULL
            AND (cup_slot IS NULL OR home_goals IS NULL OR home_goals <> away_goals))
        OR (home_penalties IS NOT NULL AND away_penalties IS NOT NULL
            AND home_penalties >= 0 AND away_penalties >= 0 AND home_penalties <> away_penalties
            AND home_goals IS NOT NULL AND away_goals IS NOT NULL
            AND ((cup_slot IS NOT NULL AND home_goals = away_goals)
                 OR (bracket_slot IS NOT NULL AND home_extra_goals IS NOT NULL)))
    );
