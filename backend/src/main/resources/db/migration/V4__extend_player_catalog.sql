CREATE TABLE leagues (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    country VARCHAR(100) NOT NULL,
    division_level SMALLINT NOT NULL,

    CONSTRAINT chk_leagues_division_level
        CHECK (division_level >= 1)
);

CREATE TABLE real_clubs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    league_id BIGINT NOT NULL,

    CONSTRAINT fk_real_clubs_league
        FOREIGN KEY (league_id)
        REFERENCES leagues(id)
);

UPDATE players
SET position = CASE position
    WHEN 'GK' THEN 'G'
    WHEN 'CB' THEN 'DC'
    WHEN 'LB' THEN 'DG'
    WHEN 'RB' THEN 'DD'
    WHEN 'LWB' THEN 'DGL'
    WHEN 'RWB' THEN 'DDL'
    WHEN 'CDM' THEN 'MDC'
    WHEN 'CM' THEN 'MC'
    WHEN 'CAM' THEN 'MOC'
    WHEN 'LM' THEN 'MG'
    WHEN 'RM' THEN 'MD'
    WHEN 'LW' THEN 'AG'
    WHEN 'RW' THEN 'AD'
    WHEN 'ST' THEN 'BU'
    ELSE position
END;

ALTER TABLE players
    ADD COLUMN nationality VARCHAR(100),
    ADD COLUMN real_club_id BIGINT,

    ADD CONSTRAINT fk_players_real_club
        FOREIGN KEY (real_club_id)
        REFERENCES real_clubs(id)
        ON DELETE SET NULL,

    ADD CONSTRAINT chk_players_position
        CHECK (
            position IN (
                'G', 'DC', 'DG', 'DD', 'DGL', 'DDL',
                'MDC', 'MC', 'MOC', 'MG', 'MD',
                'AG', 'AD', 'BU'
            )
        );

CREATE TABLE player_secondary_positions (
    player_id BIGINT NOT NULL,
    position VARCHAR(10) NOT NULL,

    PRIMARY KEY (player_id, position),

    CONSTRAINT fk_secondary_positions_player
        FOREIGN KEY (player_id)
        REFERENCES players(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_secondary_positions_position
        CHECK (
            position IN (
                'G', 'DC', 'DG', 'DD', 'DGL', 'DDL',
                'MDC', 'MC', 'MOC', 'MG', 'MD',
                'AG', 'AD', 'BU'
            )
        )
);