ALTER TABLE clubs
    ADD COLUMN logo_primary_color VARCHAR(7),
    ADD COLUMN logo_secondary_color VARCHAR(7),
    ADD COLUMN logo_detail_color VARCHAR(7),
    ADD CONSTRAINT ck_clubs_logo_palette CHECK (
        CASE WHEN logo_id IN (
            'lion-royal', 'burger', 'dragon', 'eagle', 'flip-flop', 'hk', 'kingfisher', 'v', 'wolf'
        ) THEN
            logo_primary_color IS NOT NULL AND logo_primary_color ~ '^#[0-9A-Fa-f]{6}$'
            AND logo_secondary_color IS NOT NULL AND logo_secondary_color ~ '^#[0-9A-Fa-f]{6}$'
            AND logo_detail_color IS NOT NULL AND logo_detail_color ~ '^#[0-9A-Fa-f]{6}$'
        ELSE
            logo_primary_color IS NULL AND logo_secondary_color IS NULL AND logo_detail_color IS NULL
        END
    );
