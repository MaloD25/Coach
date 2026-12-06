ALTER TABLE career_competitions
    ADD COLUMN extra_league_id BIGINT REFERENCES leagues(id),
    ADD CONSTRAINT chk_europa_extra_league CHECK (
        (code = 'EUROPA_LEAGUE' AND extra_league_id IS NOT NULL)
        OR (code <> 'EUROPA_LEAGUE' AND extra_league_id IS NULL)
    );
