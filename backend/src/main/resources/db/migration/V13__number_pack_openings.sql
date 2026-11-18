ALTER TABLE pack_openings ADD COLUMN pack_number BIGINT;

WITH numbered AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY club_id ORDER BY opened_at, id
           ) AS pack_number
    FROM pack_openings
)
UPDATE pack_openings p
SET pack_number = n.pack_number
FROM numbered n
WHERE p.id = n.id;

ALTER TABLE pack_openings
    ALTER COLUMN pack_number SET NOT NULL,
    ADD CONSTRAINT chk_pack_openings_number CHECK (pack_number > 0),
    ADD CONSTRAINT uq_pack_openings_club_number UNIQUE (club_id, pack_number);