ALTER TABLE career_seasons
    ADD COLUMN sporting_format VARCHAR(10) NOT NULL DEFAULT 'LEGACY',
    ADD CONSTRAINT chk_career_sporting_format CHECK (sporting_format IN ('LEGACY', 'FULL_18', 'FULL_20'));
