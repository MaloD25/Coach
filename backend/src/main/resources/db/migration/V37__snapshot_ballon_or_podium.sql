ALTER TABLE career_player_awards
    ADD COLUMN ballon_or_snapshot JSONB,
    ADD CONSTRAINT chk_ballon_or_snapshot CHECK (
        ballon_or_snapshot IS NULL OR (
            distinction = 'ballon-or'
            AND (ballon_or_snapshot->>'schemaVersion' = '1') IS TRUE
            AND (ballon_or_snapshot->>'scope' = 'INTERNATIONAL') IS TRUE
            AND (ballon_or_snapshot->>'formulaVersion' <> '') IS TRUE
            AND (jsonb_array_length(ballon_or_snapshot->'podium') BETWEEN 1 AND 3) IS TRUE
            AND (ballon_or_snapshot #>> '{podium,0,rank}' = '1') IS TRUE
            AND (ballon_or_snapshot #>> '{podium,0,teamId}' = winner_team_id::text) IS TRUE
            AND (ballon_or_snapshot #>> '{podium,0,playerNumber}' = winner_player_number::text) IS TRUE
            AND (jsonb_array_length(ballon_or_snapshot->'podium') < 2
                 OR (ballon_or_snapshot #>> '{podium,1,rank}' = '2') IS TRUE)
            AND (jsonb_array_length(ballon_or_snapshot->'podium') < 3
                 OR (ballon_or_snapshot #>> '{podium,2,rank}' = '3') IS TRUE)
        )
    );

CREATE FUNCTION reject_ballon_or_snapshot_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Ballon d''Or snapshot is immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER immutable_ballon_or_snapshot
    BEFORE UPDATE OF ballon_or_snapshot ON career_player_awards
    FOR EACH ROW WHEN (OLD.ballon_or_snapshot IS DISTINCT FROM NEW.ballon_or_snapshot)
    EXECUTE FUNCTION reject_ballon_or_snapshot_update();

ALTER TABLE career_seasons ADD COLUMN ballon_or_unavailability VARCHAR(30)
    CHECK (ballon_or_unavailability IN ('INSUFFICIENT_COVERAGE', 'NO_ELIGIBLE_CANDIDATE'));
