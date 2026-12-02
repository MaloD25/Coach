ALTER TABLE clubs
    ADD COLUMN supporters_count BIGINT NOT NULL DEFAULT 0 CHECK (supporters_count >= 0);

CREATE TABLE club_supporter_events (
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    fixture_id BIGINT REFERENCES career_fixtures(id) ON DELETE CASCADE,
    trophy_competition_id BIGINT REFERENCES career_competitions(id) ON DELETE CASCADE,
    requested_delta INTEGER NOT NULL,
    applied_delta INTEGER NOT NULL,
    CHECK ((fixture_id IS NULL) <> (trophy_competition_id IS NULL)),
    UNIQUE (club_id, fixture_id),
    UNIQUE (club_id, trophy_competition_id)
);
