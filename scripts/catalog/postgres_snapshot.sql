BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SELECT current_database(), current_setting('server_version'), pg_database_size(current_database());
SELECT version, description, success FROM public.flyway_schema_history ORDER BY installed_rank;

SELECT format(
    'SELECT %L, count(*), encode(sha256(convert_to(coalesce(string_agg(to_jsonb(t)::text,chr(10) ORDER BY to_jsonb(t)::text),%L),%L)),%L) FROM public.%I t;',
    tablename, '', 'UTF8', 'hex', tablename)
FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename
\gexec
COMMIT;
