CREATE TABLE club_economy_transactions (
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    source_type VARCHAR(40) NOT NULL,
    source_id BIGINT NOT NULL CHECK (source_id > 0),
    amount BIGINT NOT NULL CHECK (amount <> 0),
    PRIMARY KEY (club_id, source_type, source_id)
);
