ALTER TABLE pack_openings
    ADD COLUMN remaining_packs INTEGER,
    ADD COLUMN next_refill_at TIMESTAMP WITH TIME ZONE;

UPDATE pack_openings
SET remaining_packs = 0,
    next_refill_at = opened_at + INTERVAL '20 minutes';

ALTER TABLE pack_openings
    ALTER COLUMN remaining_packs SET NOT NULL,
    ALTER COLUMN next_refill_at SET NOT NULL,
    ADD CONSTRAINT chk_pack_openings_remaining_packs
        CHECK (remaining_packs BETWEEN 0 AND 2);