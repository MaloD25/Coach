CREATE TABLE goalkeeper_attributes (
    player_id BIGINT PRIMARY KEY,
    diving SMALLINT CHECK (diving BETWEEN 0 AND 100),
    handling SMALLINT CHECK (handling BETWEEN 0 AND 100),
    kicking SMALLINT CHECK (kicking BETWEEN 0 AND 100),
    reflexes SMALLINT CHECK (reflexes BETWEEN 0 AND 100),
    speed SMALLINT CHECK (speed BETWEEN 0 AND 100),
    positioning SMALLINT CHECK (positioning BETWEEN 0 AND 100),

    CONSTRAINT fk_goalkeeper_attributes_player
        FOREIGN KEY (player_id)
        REFERENCES players(id)
        ON DELETE CASCADE
);