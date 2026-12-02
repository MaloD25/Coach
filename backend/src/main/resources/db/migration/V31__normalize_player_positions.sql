ALTER TABLE players DROP CONSTRAINT chk_players_position;
ALTER TABLE player_secondary_positions DROP CONSTRAINT chk_secondary_positions_position;

UPDATE players
SET position = CASE position WHEN 'DGL' THEN 'DG' WHEN 'DDL' THEN 'DD' END
WHERE position IN ('DGL', 'DDL');

INSERT INTO player_secondary_positions (player_id, position)
SELECT player_id, CASE position WHEN 'DGL' THEN 'DG' WHEN 'DDL' THEN 'DD' END
FROM player_secondary_positions
WHERE position IN ('DGL', 'DDL')
ON CONFLICT (player_id, position) DO NOTHING;

DELETE FROM player_secondary_positions WHERE position IN ('DGL', 'DDL');

ALTER TABLE players ADD CONSTRAINT chk_players_position
    CHECK (position IN ('G', 'DG', 'DC', 'DD', 'MG', 'MDC', 'MC', 'MOC', 'MD', 'AG', 'BU', 'AD'));
ALTER TABLE player_secondary_positions ADD CONSTRAINT chk_secondary_positions_position
    CHECK (position IN ('G', 'DG', 'DC', 'DD', 'MG', 'MDC', 'MC', 'MOC', 'MD', 'AG', 'BU', 'AD'));
