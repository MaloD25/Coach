
-- Identification externe des joueurs pour les imports.

ALTER TABLE players
    ADD COLUMN source VARCHAR(40),
    ADD COLUMN source_player_id VARCHAR(120);

-- Une source et un identifiant doivent être renseignés ensemble.
-- Les anciennes fiches peuvent conserver les deux champs à NULL.

ALTER TABLE players
    ADD CONSTRAINT chk_players_source_identity_pair
    CHECK (
        (source IS NULL AND source_player_id IS NULL)
        OR
        (source IS NOT NULL AND source_player_id IS NOT NULL)
    );

-- Empêche d'importer deux fois le même joueur
-- depuis la même source.

CREATE UNIQUE INDEX uq_players_source_player_id
    ON players (source, source_player_id)
    WHERE source_player_id IS NOT NULL;
