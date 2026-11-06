
ALTER TABLE clubs
    ADD COLUMN primary_color VARCHAR(7)
        NOT NULL DEFAULT '#006341',

    ADD COLUMN secondary_color VARCHAR(7)
        NOT NULL DEFAULT '#F6F0DC',

    ADD COLUMN detail_color VARCHAR(7)
        NOT NULL DEFAULT '#F4BB36';

ALTER TABLE clubs
    ADD CONSTRAINT chk_clubs_primary_color
        CHECK (primary_color ~ '^#[0-9A-Fa-f]{6}$'),

    ADD CONSTRAINT chk_clubs_secondary_color
        CHECK (secondary_color ~ '^#[0-9A-Fa-f]{6}$'),

    ADD CONSTRAINT chk_clubs_detail_color
        CHECK (detail_color ~ '^#[0-9A-Fa-f]{6}$');
