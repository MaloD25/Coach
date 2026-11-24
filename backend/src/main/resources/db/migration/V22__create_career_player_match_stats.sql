
CREATE TABLE career_player_match_stats (
    fixture_id BIGINT NOT NULL
        REFERENCES career_fixtures(id) ON DELETE CASCADE,

    player_id BIGINT NOT NULL
        REFERENCES players(id),

    goals INTEGER NOT NULL DEFAULT 0
        CHECK (goals >= 0),

    PRIMARY KEY (fixture_id, player_id)
);

CREATE INDEX idx_career_player_match_stats_player
    ON career_player_match_stats(player_id);
