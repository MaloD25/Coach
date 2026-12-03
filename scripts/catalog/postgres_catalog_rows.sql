BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SELECT 'league', source, source_league_id, id, name, country, division_level
FROM public.leagues ORDER BY id;
SELECT 'club', c.source, c.source_club_id, c.id, c.name, l.source, l.source_league_id
FROM public.real_clubs c JOIN public.leagues l ON l.id = c.league_id ORDER BY c.id;
SELECT 'player', p.source, p.source_player_id, p.id, p.name, p.position, p.overall_rating, p.nationality,
       c.source, c.source_club_id, encode(sha256(convert_to(to_jsonb(p)::text, 'UTF8')), 'hex')
FROM public.players p LEFT JOIN public.real_clubs c ON c.id = p.real_club_id ORDER BY p.id;
SELECT 'secondary', player_id, position FROM public.player_secondary_positions ORDER BY player_id, position;

SELECT format(
    'SELECT %L, %L, %L, count(*) FROM %s child WHERE %s AND NOT EXISTS (SELECT 1 FROM %s parent WHERE %s);',
    'fk', con.conname, con.conrelid::regclass, con.conrelid::regclass,
    string_agg(format('child.%I IS NOT NULL', ca.attname), ' AND ' ORDER BY k.ord),
    con.confrelid::regclass,
    string_agg(format('parent.%I = child.%I', pa.attname, ca.attname), ' AND ' ORDER BY k.ord))
FROM pg_constraint con
JOIN pg_namespace n ON n.oid = con.connamespace
CROSS JOIN LATERAL unnest(con.conkey, con.confkey) WITH ORDINALITY AS k(child_num, parent_num, ord)
JOIN pg_attribute ca ON ca.attrelid = con.conrelid AND ca.attnum = k.child_num
JOIN pg_attribute pa ON pa.attrelid = con.confrelid AND pa.attnum = k.parent_num
WHERE con.contype = 'f' AND n.nspname = 'public'
GROUP BY con.oid, con.conname, con.conrelid, con.confrelid
ORDER BY con.conrelid::regclass::text, con.conname
\gexec
COMMIT;
