
ALTER TABLE clubs
    ADD COLUMN formation_code VARCHAR(12)
        NOT NULL DEFAULT 'F433',

    ADD COLUMN tactic_code VARCHAR(32)
        NOT NULL DEFAULT 'BALANCED';

ALTER TABLE clubs
    ADD CONSTRAINT chk_clubs_formation_code
        CHECK (formation_code IN (
            'F433',
            'F4231',
            'F442',
            'F451',
            'F343',
            'F352',
            'F532',
            'F4141'
        )),

    ADD CONSTRAINT chk_clubs_tactic_code
        CHECK (tactic_code IN (
            'HIGH_PRESS',
            'COMPACT_DEFENSE',
            'WING_PLAY',
            'PATIENT_POSSESSION',
            'FAST_COUNTER',
            'BALANCED'
        ));
