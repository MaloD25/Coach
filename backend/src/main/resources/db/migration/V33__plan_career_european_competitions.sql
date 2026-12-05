ALTER TABLE career_competitions
    ADD COLUMN calendar_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE career_competition_participants (
    season_id BIGINT NOT NULL,
    competition_id BIGINT NOT NULL,
    team_id BIGINT NOT NULL,
    league_id BIGINT NOT NULL REFERENCES leagues(id),
    PRIMARY KEY (competition_id, team_id),
    FOREIGN KEY (season_id, competition_id)
        REFERENCES career_competitions (season_id, id) ON DELETE CASCADE,
    FOREIGN KEY (season_id, team_id)
        REFERENCES career_teams (season_id, id) ON DELETE CASCADE
);

CREATE TABLE career_competition_matchdays (
    competition_id BIGINT NOT NULL REFERENCES career_competitions(id) ON DELETE CASCADE,
    round_no INTEGER NOT NULL CHECK (round_no > 0),
    phase VARCHAR(20) NOT NULL,
    leg INTEGER NOT NULL CHECK (leg IN (1, 2)),
    scheduled_on DATE NOT NULL,
    PRIMARY KEY (competition_id, round_no),
    UNIQUE (competition_id, scheduled_on)
);

ALTER TABLE career_fixtures
    ADD COLUMN bracket_slot INTEGER CHECK (bracket_slot > 0),
    ADD CONSTRAINT uq_career_fixture_bracket_slot UNIQUE (competition_id, round_no, bracket_slot),
    ADD CONSTRAINT chk_career_fixture_slot_kind CHECK (cup_slot IS NULL OR bracket_slot IS NULL);
