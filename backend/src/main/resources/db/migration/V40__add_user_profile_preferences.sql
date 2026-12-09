ALTER TABLE users
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN match_speed INTEGER NOT NULL DEFAULT 1 CHECK (match_speed IN (1, 2, 4)),
    ADD COLUMN ballon_or_animation BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN reduced_motion BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN confirm_quick_simulation BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN pack_notifications BOOLEAN NOT NULL DEFAULT FALSE;

-- A club deletion cascades along several branches of the same ownership tree.
-- Keep the existing foreign keys immediate except when explicitly deferred for account deletion.
ALTER TABLE career_fixtures
    ALTER CONSTRAINT fk_career_fixture_home_team DEFERRABLE INITIALLY IMMEDIATE,
    ALTER CONSTRAINT fk_career_fixture_away_team DEFERRABLE INITIALLY IMMEDIATE,
    ALTER CONSTRAINT fk_career_full_cup_format DEFERRABLE INITIALLY IMMEDIATE,
    ALTER CONSTRAINT fk_career_full_cup_date DEFERRABLE INITIALLY IMMEDIATE;
ALTER TABLE career_teams
    ALTER CONSTRAINT fk_career_team_opponent_season DEFERRABLE INITIALLY IMMEDIATE,
    ALTER CONSTRAINT fk_career_team_opponent_roster DEFERRABLE INITIALLY IMMEDIATE;
ALTER TABLE career_match_performances
    ALTER CONSTRAINT career_match_performances_team_id_fkey DEFERRABLE INITIALLY IMMEDIATE;
ALTER TABLE career_player_awards
    ALTER CONSTRAINT career_player_awards_season_id_winner_team_id_fkey DEFERRABLE INITIALLY IMMEDIATE;
ALTER TABLE career_national_cup_seeds
    ALTER CONSTRAINT career_national_cup_seeds_season_id_team_id_fkey DEFERRABLE INITIALLY IMMEDIATE;
