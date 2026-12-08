-- Read-only. Run before and after the dedicated HTTP benchmark.
SELECT version();

SELECT l.name AS division, count(DISTINCT r.id) AS clubs, count(p.id) AS players
FROM leagues l
JOIN real_clubs r ON r.league_id = l.id
LEFT JOIN players p ON p.real_club_id = r.id
GROUP BY l.id, l.name
ORDER BY l.name;

WITH rosters AS (
    SELECT r.id, count(p.id) AS players, count(p.id) FILTER (WHERE p.position = 'G') AS goalkeepers
    FROM real_clubs r LEFT JOIN players p ON p.real_club_id = r.id
    GROUP BY r.id
)
SELECT count(*) AS clubs, min(players) AS min_players,
       count(*) FILTER (WHERE players < 11 OR goalkeepers = 0) AS invalid
FROM rosters;

SELECT relname, n_live_tup AS estimated_rows,
       pg_table_size(relid) AS table_bytes, pg_indexes_size(relid) AS index_bytes,
       pg_total_relation_size(relid) AS total_bytes
FROM pg_stat_user_tables
WHERE relname ~ '^(career_|club_)' OR relname IN ('clubs', 'players', 'real_clubs', 'leagues', 'users')
ORDER BY total_bytes DESC, relname;

SELECT s.sporting_format, count(DISTINCT s.club_id) AS careers,
       count(DISTINCT s.id) AS seasons, sum(f.fixtures) AS fixtures,
       sum(f.official) AS official, sum(f.foreign_fixtures) AS foreign_fixtures
FROM career_seasons s
CROSS JOIN LATERAL (
    SELECT count(*) AS fixtures, count(*) FILTER (WHERE home_goals IS NOT NULL) AS official,
           count(*) FILTER (WHERE foreign_fixture) AS foreign_fixtures
    FROM career_fixtures WHERE season_id = s.id
) f
GROUP BY s.sporting_format
ORDER BY s.sporting_format;

SELECT s.sporting_format, f.foreign_fixture, count(*) AS performances
FROM career_match_performances p
JOIN career_fixtures f ON f.id = p.fixture_id
JOIN career_seasons s ON s.id = f.season_id
GROUP BY s.sporting_format, f.foreign_fixture
ORDER BY 1, 2;

WITH ledger AS (
    SELECT f.season_id, c.code, e.source_type, e.amount
    FROM club_economy_transactions e
    JOIN career_fixtures f ON f.id = e.source_id AND e.source_type = 'MATCH_WIN'
    JOIN career_competitions c ON c.id = f.competition_id
    UNION ALL
    SELECT c.season_id, c.code, e.source_type, e.amount
    FROM club_economy_transactions e
    JOIN career_competitions c ON c.id = e.source_id AND e.source_type = 'COMPETITION_TITLE'
)
SELECT season_id, code, source_type, count(*) AS payments, sum(amount) AS amount
FROM ledger GROUP BY season_id, code, source_type
ORDER BY season_id, code, source_type;

SELECT s.sporting_format, c.code, count(*) AS official,
       round(avg(f.home_goals + f.away_goals), 3) AS goals_per_fixture
FROM career_fixtures f
JOIN career_seasons s ON s.id = f.season_id
JOIN career_competitions c ON c.id = f.competition_id
WHERE f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
GROUP BY s.sporting_format, c.code
ORDER BY 1, 2;

SELECT calls, round(total_exec_time::numeric, 1) AS total_ms,
       round(mean_exec_time::numeric, 2) AS mean_ms, rows,
       shared_blks_hit, shared_blks_read, left(regexp_replace(query, '[[:space:]]+', ' ', 'g'), 125) AS statement
FROM pg_stat_statements
WHERE dbid = (SELECT oid FROM pg_database WHERE datname = current_database())
ORDER BY total_exec_time DESC
LIMIT 15;

SELECT state, wait_event_type, wait_event, count(*)
FROM pg_stat_activity
WHERE datname = current_database() AND backend_type = 'client backend'
GROUP BY state, wait_event_type, wait_event;
