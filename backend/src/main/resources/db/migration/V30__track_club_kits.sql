CREATE TABLE club_kits (
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    model_id VARCHAR(100) NOT NULL,
    primary_color VARCHAR(7) NOT NULL CHECK (primary_color ~ '^#[0-9A-Fa-f]{6}$'),
    secondary_color VARCHAR(7) NOT NULL CHECK (secondary_color ~ '^#[0-9A-Fa-f]{6}$'),
    detail_color VARCHAR(7) NOT NULL CHECK (detail_color ~ '^#[0-9A-Fa-f]{6}$'),
    PRIMARY KEY (club_id, model_id)
);

INSERT INTO club_kits (club_id, model_id, primary_color, secondary_color, detail_color)
SELECT id, COALESCE(home_kit_id, 'classique'), primary_color, secondary_color, detail_color
FROM clubs;

UPDATE clubs SET home_kit_id = 'classique' WHERE home_kit_id IS NULL;

ALTER TABLE clubs
    ALTER COLUMN home_kit_id SET NOT NULL,
    ADD CONSTRAINT fk_clubs_active_kit FOREIGN KEY (id, home_kit_id)
        REFERENCES club_kits (club_id, model_id) DEFERRABLE INITIALLY DEFERRED,
    DROP COLUMN primary_color,
    DROP COLUMN secondary_color,
    DROP COLUMN detail_color;
