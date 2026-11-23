CREATE TABLE club_lineup_slots (
    club_id BIGINT NOT NULL,
    slot_index SMALLINT NOT NULL,
    player_id BIGINT NOT NULL,

    CONSTRAINT pk_club_lineup_slots
        PRIMARY KEY (club_id, slot_index),

    CONSTRAINT uq_club_lineup_player
        UNIQUE (club_id, player_id),

    CONSTRAINT chk_club_lineup_slot
        CHECK (slot_index BETWEEN 0 AND 10),

    CONSTRAINT fk_club_lineup_owned_player
        FOREIGN KEY (club_id, player_id)
        REFERENCES club_players(club_id, player_id)
        ON DELETE CASCADE
);