CREATE TABLE career_match_coverage (
    fixture_id BIGINT PRIMARY KEY REFERENCES career_fixtures(id) ON DELETE CASCADE,
    source VARCHAR(10) NOT NULL CHECK (source IN ('QUICK', 'LIVE')),
    complete BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE career_match_performances (
    fixture_id BIGINT NOT NULL REFERENCES career_match_coverage(fixture_id) ON DELETE CASCADE,
    team_id BIGINT NOT NULL REFERENCES career_teams(id),
    player_number BIGINT NOT NULL CHECK (player_number > 0),
    player_name VARCHAR(100) NOT NULL,
    position VARCHAR(10) NOT NULL,
    minutes INTEGER NOT NULL CHECK (minutes >= 0),
    goals INTEGER NOT NULL CHECK (goals >= 0),
    saves INTEGER CHECK (saves >= 0),
    PRIMARY KEY (fixture_id, team_id, player_number)
);

CREATE INDEX idx_career_performances_team_player
    ON career_match_performances (team_id, player_number, fixture_id);

CREATE TABLE career_player_awards (
    season_id BIGINT NOT NULL REFERENCES career_seasons(id) ON DELETE CASCADE,
    scope VARCHAR(40) NOT NULL,
    distinction VARCHAR(40) NOT NULL,
    period_start DATE NOT NULL,
    awarded_on DATE NOT NULL,
    winner_team_id BIGINT NOT NULL,
    winner_player_number BIGINT NOT NULL,
    winner_name VARCHAR(100) NOT NULL,
    winner_team VARCHAR(100) NOT NULL,
    winner_position VARCHAR(10) NOT NULL,
    appearances INTEGER NOT NULL,
    goals INTEGER NOT NULL,
    clean_sheets INTEGER NOT NULL,
    points BIGINT NOT NULL,
    PRIMARY KEY (season_id, scope, distinction, period_start),
    FOREIGN KEY (season_id, winner_team_id) REFERENCES career_teams (season_id, id)
);
