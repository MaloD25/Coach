ALTER TABLE pack_openings
    ADD COLUMN confirmed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN confirmed_squad_size INTEGER,
    ADD CONSTRAINT chk_pack_confirmation_complete
        CHECK ((confirmed_at IS NULL) = (confirmed_squad_size IS NULL)),
    ADD CONSTRAINT chk_pack_confirmed_squad_size
        CHECK (confirmed_squad_size BETWEEN 0 AND 30);

CREATE TABLE pack_confirmation_recruits (
    pack_opening_id BIGINT NOT NULL REFERENCES pack_openings(id) ON DELETE CASCADE,
    player_id BIGINT NOT NULL REFERENCES players(id),
    PRIMARY KEY (pack_opening_id, player_id)
);

CREATE TABLE pack_confirmation_departures (
    pack_opening_id BIGINT NOT NULL REFERENCES pack_openings(id) ON DELETE CASCADE,
    player_id BIGINT NOT NULL REFERENCES players(id),
    PRIMARY KEY (pack_opening_id, player_id)
);