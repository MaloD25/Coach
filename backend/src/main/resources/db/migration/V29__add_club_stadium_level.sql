ALTER TABLE clubs
    ADD COLUMN stadium_level INTEGER NOT NULL DEFAULT 1
        CHECK (stadium_level BETWEEN 1 AND 5);
