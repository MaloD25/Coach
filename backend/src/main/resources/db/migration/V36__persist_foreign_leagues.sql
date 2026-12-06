ALTER TABLE career_competitions
    ADD COLUMN foreign_league_id BIGINT REFERENCES leagues(id),
    ADD CONSTRAINT uq_career_foreign_league UNIQUE (season_id, foreign_league_id),
    ADD CONSTRAINT chk_career_foreign_league CHECK (
        (foreign_league_id IS NULL AND code NOT LIKE 'FOREIGN_LEAGUE:%')
        OR (foreign_league_id IS NOT NULL AND NOT calendar_enabled
            AND code = 'FOREIGN_LEAGUE:' || foreign_league_id)
    );

ALTER TABLE career_match_coverage
    DROP CONSTRAINT career_match_coverage_source_check,
    ADD CONSTRAINT career_match_coverage_source_check
        CHECK (source IN ('QUICK', 'LIVE', 'FOREIGN'));

ALTER TABLE career_fixtures ADD COLUMN foreign_fixture BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_career_foreign_fixture_pair
    ON career_fixtures (competition_id, home_team_id, away_team_id) WHERE foreign_fixture;

CREATE FUNCTION validate_career_foreign_fixture() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    league BIGINT;
BEGIN
    SELECT foreign_league_id INTO league FROM career_competitions WHERE id = NEW.competition_id;
    IF TG_OP = 'UPDATE' THEN
        IF OLD.foreign_fixture OR league IS NOT NULL THEN
            RAISE EXCEPTION 'Foreign fixtures are immutable' USING ERRCODE = '23514';
        END IF;
    END IF;
    IF league IS NULL THEN
        NEW.foreign_fixture := FALSE;
        RETURN NEW;
    END IF;
    NEW.foreign_fixture := TRUE;

    IF NEW.home_goals IS NULL OR NEW.away_goals IS NULL
        OR NEW.cup_slot IS NOT NULL OR NEW.bracket_slot IS NOT NULL
        OR league = (SELECT c.league_id FROM career_seasons s JOIN clubs c ON c.id = s.club_id
                     WHERE s.id = NEW.season_id)
        OR 2 <> (SELECT COUNT(*) FROM career_teams t JOIN real_clubs r ON r.id = t.real_club_id
                 WHERE t.season_id = NEW.season_id AND t.id IN (NEW.home_team_id, NEW.away_team_id)
                   AND r.league_id = league)
    THEN
        RAISE EXCEPTION 'Invalid foreign fixture' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER validate_career_foreign_fixture
    BEFORE INSERT ON career_fixtures
    FOR EACH ROW EXECUTE FUNCTION validate_career_foreign_fixture();

-- Existing fixtures keep their original update behavior. Foreign results are written once.
CREATE TRIGGER protect_career_foreign_fixture
    BEFORE UPDATE ON career_fixtures
    FOR EACH ROW EXECUTE FUNCTION validate_career_foreign_fixture();

CREATE FUNCTION validate_career_foreign_performance() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM career_fixtures f
        WHERE f.id = NEW.fixture_id AND f.foreign_fixture
          AND (NEW.minutes > 90
               OR NOT EXISTS (
                   SELECT 1 FROM career_teams t JOIN career_opponent_players p
                     ON p.career_club_id = t.opponent_career_club_id AND p.real_club_id = t.real_club_id
                   WHERE t.id = NEW.team_id AND p.id = NEW.player_number
               ))
    ) THEN
        RAISE EXCEPTION 'Invalid foreign performance' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER validate_career_foreign_performance
    BEFORE INSERT OR UPDATE ON career_match_performances
    FOR EACH ROW EXECUTE FUNCTION validate_career_foreign_performance();
