CREATE TABLE pack_opening_cards (
    pack_opening_id BIGINT NOT NULL REFERENCES pack_openings(id) ON DELETE CASCADE,
    reveal_index INTEGER NOT NULL CHECK (reveal_index BETWEEN 0 AND 4),
    player_id BIGINT NOT NULL REFERENCES players(id),

    PRIMARY KEY (pack_opening_id, reveal_index),
    UNIQUE (pack_opening_id, player_id)
);