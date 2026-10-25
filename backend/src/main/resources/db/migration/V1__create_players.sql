CREATE TABLE players (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    position VARCHAR(10) NOT NULL,
    overall_rating SMALLINT NOT NULL,
    CONSTRAINT chk_players_overall_rating
        CHECK (overall_rating BETWEEN 0 AND 100)
);
