CREATE TABLE pack_openings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    opened_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_pack_openings_club_opened_at
    ON pack_openings (club_id, opened_at DESC);