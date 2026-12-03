CREATE TABLE career_opponent_rosters (
    career_club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    real_club_id BIGINT NOT NULL REFERENCES real_clubs(id),
    club_name VARCHAR(100) NOT NULL,
    PRIMARY KEY (career_club_id, real_club_id)
);

CREATE TABLE career_opponent_players (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    career_club_id BIGINT NOT NULL,
    real_club_id BIGINT NOT NULL,
    catalog_player_id BIGINT NOT NULL REFERENCES players(id),
    player_name VARCHAR(100) NOT NULL,
    natural_position VARCHAR(10) NOT NULL CHECK (
        natural_position IN ('G', 'DG', 'DC', 'DD', 'MG', 'MDC', 'MC', 'MOC', 'MD', 'AG', 'BU', 'AD')
    ),
    overall_rating SMALLINT NOT NULL CHECK (overall_rating BETWEEN 0 AND 100),
    CONSTRAINT fk_career_opponent_player_roster FOREIGN KEY (career_club_id, real_club_id)
        REFERENCES career_opponent_rosters (career_club_id, real_club_id) ON DELETE CASCADE,
    CONSTRAINT uq_career_opponent_catalog_player UNIQUE (career_club_id, real_club_id, catalog_player_id)
);

ALTER TABLE career_seasons ADD CONSTRAINT uq_career_season_owner UNIQUE (id, club_id);

ALTER TABLE career_teams
    ADD COLUMN opponent_career_club_id BIGINT,
    ADD COLUMN real_club_id BIGINT,
    ADD CONSTRAINT chk_career_team_opponent_link CHECK (
        (opponent_career_club_id IS NULL AND real_club_id IS NULL)
        OR (opponent_career_club_id IS NOT NULL AND real_club_id IS NOT NULL AND NOT player_controlled)
    ),
    ADD CONSTRAINT fk_career_team_opponent_season FOREIGN KEY (season_id, opponent_career_club_id)
        REFERENCES career_seasons (id, club_id),
    ADD CONSTRAINT fk_career_team_opponent_roster FOREIGN KEY (opponent_career_club_id, real_club_id)
        REFERENCES career_opponent_rosters (career_club_id, real_club_id),
    ADD CONSTRAINT uq_career_team_real_club UNIQUE (season_id, real_club_id);
