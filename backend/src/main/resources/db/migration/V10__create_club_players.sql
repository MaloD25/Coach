CREATE TABLE club_players (
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    player_id BIGINT NOT NULL REFERENCES players(id),
    PRIMARY KEY (club_id, player_id)
);

CREATE INDEX idx_club_players_player_id ON club_players(player_id);