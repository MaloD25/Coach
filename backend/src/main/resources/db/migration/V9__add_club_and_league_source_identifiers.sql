
-- Identifiants externes des championnats

ALTER TABLE leagues
    ADD COLUMN source VARCHAR(40),
    ADD COLUMN source_league_id VARCHAR(120);

ALTER TABLE leagues
    ADD CONSTRAINT chk_leagues_source_identity
    CHECK (
        (source IS NULL AND source_league_id IS NULL)
        OR
        (source IS NOT NULL AND source_league_id IS NOT NULL)
    );

CREATE UNIQUE INDEX uq_leagues_source_id
    ON leagues (source, source_league_id)
    WHERE source_league_id IS NOT NULL;


-- Identifiants externes des clubs réels

ALTER TABLE real_clubs
    ADD COLUMN source VARCHAR(40),
    ADD COLUMN source_club_id VARCHAR(120);

ALTER TABLE real_clubs
    ADD CONSTRAINT chk_real_clubs_source_identity
    CHECK (
        (source IS NULL AND source_club_id IS NULL)
        OR
        (source IS NOT NULL AND source_club_id IS NOT NULL)
    );

CREATE UNIQUE INDEX uq_real_clubs_source_id
    ON real_clubs (source, source_club_id)
    WHERE source_club_id IS NOT NULL;
