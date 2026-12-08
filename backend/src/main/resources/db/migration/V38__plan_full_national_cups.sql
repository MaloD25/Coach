ALTER TABLE career_competitions
    ADD COLUMN national_cup_team_count INTEGER,
    ADD CONSTRAINT chk_career_full_cup_format CHECK (
        national_cup_team_count IS NULL OR (code = 'NATIONAL_CUP' AND national_cup_team_count IN (18, 20))
    ),
    ADD CONSTRAINT uq_career_full_cup_format UNIQUE (id, national_cup_team_count);

CREATE TABLE career_national_cup_dates (
    competition_id BIGINT NOT NULL,
    team_count INTEGER NOT NULL,
    round_no INTEGER NOT NULL CHECK (round_no BETWEEN 1 AND 5),
    scheduled_on DATE NOT NULL,
    PRIMARY KEY (competition_id, round_no),
    UNIQUE (competition_id, scheduled_on),
    UNIQUE (competition_id, round_no, scheduled_on),
    FOREIGN KEY (competition_id, team_count)
        REFERENCES career_competitions (id, national_cup_team_count) ON DELETE CASCADE
);

CREATE TABLE career_national_cup_seeds (
    season_id BIGINT NOT NULL,
    competition_id BIGINT NOT NULL,
    seed_slot INTEGER NOT NULL CHECK (seed_slot BETWEEN 1 AND 16),
    team_id BIGINT,
    preliminary_slot INTEGER CHECK (preliminary_slot BETWEEN 1 AND 4),
    PRIMARY KEY (competition_id, seed_slot),
    UNIQUE (competition_id, team_id),
    UNIQUE (competition_id, preliminary_slot),
    FOREIGN KEY (season_id, competition_id)
        REFERENCES career_competitions (season_id, id) ON DELETE CASCADE,
    FOREIGN KEY (season_id, team_id) REFERENCES career_teams (season_id, id),
    CHECK ((team_id IS NULL) <> (preliminary_slot IS NULL))
);

ALTER TABLE career_fixtures
    ADD COLUMN full_cup_team_count INTEGER,
    ADD COLUMN full_cup_round INTEGER GENERATED ALWAYS AS (
        CASE WHEN full_cup_team_count IS NOT NULL THEN round_no END
    ) STORED,
    ADD CONSTRAINT fk_career_full_cup_format FOREIGN KEY (competition_id, full_cup_team_count)
        REFERENCES career_competitions (id, national_cup_team_count),
    ADD CONSTRAINT fk_career_full_cup_date FOREIGN KEY (competition_id, full_cup_round, scheduled_on)
        REFERENCES career_national_cup_dates (competition_id, round_no, scheduled_on),
    DROP CONSTRAINT chk_career_cup_slot,
    ADD CONSTRAINT chk_career_cup_slot CHECK (
        (full_cup_team_count IS NULL AND (
            cup_slot IS NULL
            OR (round_no = 1 AND cup_slot BETWEEN 1 AND 4)
            OR (round_no = 2 AND cup_slot BETWEEN 1 AND 2)
            OR (round_no = 3 AND cup_slot = 1)
        ))
        OR (full_cup_team_count IS NOT NULL AND cup_slot IS NOT NULL AND (
            (round_no = 1 AND cup_slot BETWEEN 1 AND full_cup_team_count - 16)
            OR (round_no = 2 AND cup_slot BETWEEN 1 AND 8)
            OR (round_no = 3 AND cup_slot BETWEEN 1 AND 4)
            OR (round_no = 4 AND cup_slot BETWEEN 1 AND 2)
            OR (round_no = 5 AND cup_slot = 1)
        ))
    ),
    DROP CONSTRAINT chk_career_fixture_extra_time,
    ADD CONSTRAINT chk_career_fixture_extra_time CHECK (
        (home_extra_goals IS NULL AND away_extra_goals IS NULL
            AND (full_cup_team_count IS NULL OR home_goals IS NULL OR home_goals <> away_goals))
        OR ((bracket_slot IS NOT NULL OR full_cup_team_count IS NOT NULL)
            AND home_goals IS NOT NULL AND away_goals IS NOT NULL
            AND home_extra_goals IS NOT NULL AND away_extra_goals IS NOT NULL
            AND home_extra_goals BETWEEN 0 AND home_goals AND away_extra_goals BETWEEN 0 AND away_goals
            AND (full_cup_team_count IS NULL OR home_goals - home_extra_goals = away_goals - away_extra_goals))
    );
