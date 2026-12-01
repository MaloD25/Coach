DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM career_match_performances p
        JOIN career_fixtures f ON f.id = p.fixture_id
        WHERE p.team_id NOT IN (f.home_team_id, f.away_team_id)
    ) THEN
        RAISE EXCEPTION 'A match performance belongs to a team outside its fixture'
            USING ERRCODE = 'check_violation', CONSTRAINT = 'career_match_performance_team';
    END IF;
END;
$$;

CREATE FUNCTION check_career_match_performance_team() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM career_fixtures f
        WHERE f.id = NEW.fixture_id AND NEW.team_id IN (f.home_team_id, f.away_team_id)
    ) THEN
        RAISE EXCEPTION 'Match performance team % does not participate in fixture %', NEW.team_id, NEW.fixture_id
            USING ERRCODE = 'check_violation', CONSTRAINT = 'career_match_performance_team';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER career_match_performance_team
    BEFORE INSERT OR UPDATE OF fixture_id, team_id ON career_match_performances
    FOR EACH ROW EXECUTE FUNCTION check_career_match_performance_team();
