CREATE TABLE career_live_match_sessions (
    fixture_id BIGINT PRIMARY KEY REFERENCES career_fixtures(id) ON DELETE CASCADE,
    kickoff JSONB NOT NULL
);