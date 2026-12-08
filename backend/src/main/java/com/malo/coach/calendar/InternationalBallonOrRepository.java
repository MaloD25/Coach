package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.malo.coach.calendar.InternationalBallonOr.Competition;
import com.malo.coach.calendar.InternationalBallonOr.Entry;
import com.malo.coach.calendar.InternationalBallonOr.Totals;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class InternationalBallonOrRepository {
    private final JdbcTemplate jdbc;

    InternationalBallonOrRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<List<Entry>> candidates(long club, long season, Long leagueWinner, Long cupWinner,
            Map<Long, Long> foreignWinners) {
        return jdbc.query("""
                SELECT c.id AS competition_id, c.code, c.foreign_league_id, participants.total AS participants,
                    s.sporting_format,
                    f.id AS fixture_id, f.home_team_id, f.away_team_id, f.home_goals, f.away_goals,
                    cv.complete, cv.source,
                    (ph.team_id IS NOT NULL AND pa.team_id IS NOT NULL) AS registered_pair,
                    (f.round_no = 13 AND f.bracket_slot = 1 AND f.home_goals IS NOT NULL) AS official_final,
                    COALESCE(NULLIF((live.kickoff->>'endMinute')::integer, 0), 90)
                        + CASE WHEN f.home_extra_goals IS NULL THEN 0 ELSE 30 END AS duration,
                    CASE WHEN f.round_no = 13 AND f.bracket_slot = 1 AND f.home_goals IS NOT NULL
                         THEN
                """ + ChampionsLeagueCalendarRepository.FINAL_WINNER_SQL + """
                    END AS european_winner,
                    h.real_club_id AS home_real, a.real_club_id AS away_real,
                    p.team_id, p.player_number, p.player_name, p.position, p.minutes, p.goals, p.saves, t.name
                FROM career_seasons s
                JOIN career_competitions c ON c.season_id = s.id
                LEFT JOIN (
                    SELECT competition_id, COUNT(*) AS total FROM career_competition_participants
                    WHERE season_id = ? GROUP BY competition_id
                ) participants ON participants.competition_id = c.id
                LEFT JOIN career_fixtures f ON f.competition_id = c.id AND f.season_id = s.id
                LEFT JOIN career_competition_participants ph ON ph.competition_id = c.id AND ph.team_id = f.home_team_id
                LEFT JOIN career_competition_participants pa ON pa.competition_id = c.id AND pa.team_id = f.away_team_id
                LEFT JOIN career_match_coverage cv ON cv.fixture_id = f.id
                LEFT JOIN career_live_match_sessions live ON live.fixture_id = f.id AND cv.source = 'LIVE'
                LEFT JOIN career_match_performances p ON p.fixture_id = f.id
                LEFT JOIN career_teams t ON t.id = p.team_id
                LEFT JOIN career_teams h ON h.id = f.home_team_id
                LEFT JOIN career_teams a ON a.id = f.away_team_id
                WHERE s.club_id = ? AND s.id = ? AND (c.calendar_enabled OR c.foreign_league_id IS NOT NULL)
                ORDER BY c.id, f.scheduled_on, f.id, p.team_id, p.player_number
                """, rows -> {
            var competitions = new HashMap<Long, Edition>();
            var candidates = new HashMap<Player, Totals>();
            var teamNames = new HashMap<Long, String>();
            boolean covered = true;
            Fixture fixture = null;
            while (rows.next()) {
                long competitionId = rows.getLong("competition_id");
                var edition = competitions.get(competitionId);
                if (edition == null) {
                    var division = rows.getObject("foreign_league_id", Long.class);
                    edition = new Edition(Competition.from(rows.getString("code"), division != null), division,
                            rows.getInt("participants"), SportingSeasonFormat.valueOf(rows.getString("sporting_format")));
                    competitions.put(competitionId, edition);
                }
                long fixtureId = rows.getLong("fixture_id");
                if (fixtureId == 0) continue;
                if (fixture == null || fixture.id != fixtureId) {
                    covered &= fixture == null || fixture.covered();
                    long home = rows.getLong("home_team_id");
                    long away = rows.getLong("away_team_id");
                    int duration = rows.getInt("duration");
                    fixture = new Fixture(fixtureId, home, away, rows.getObject("home_goals", Integer.class),
                            rows.getObject("away_goals", Integer.class), duration, rows.getBoolean("complete"),
                            rows.getString("source"), edition.division != null);
                    edition.add(fixture);
                    if (edition.division != null) {
                        if (!rows.getBoolean("registered_pair")) {
                            throw new InconsistentAwardDataException("Équipe absente de l’édition étrangère " + edition.division + ".");
                        }
                        Long realWinner = foreignWinners.get(edition.division);
                        if (realWinner != null && realWinner.equals(rows.getObject("home_real", Long.class))) edition.winner = home;
                        if (realWinner != null && realWinner.equals(rows.getObject("away_real", Long.class))) edition.winner = away;
                    } else {
                        edition.winner = switch (edition.kind) {
                            case LEAGUE -> leagueWinner;
                            case CUP -> cupWinner;
                            case CHAMPIONS, EUROPA -> {
                                var winner = rows.getObject("european_winner", Long.class);
                                if (rows.getBoolean("official_final") && winner == null) {
                                    throw new InconsistentAwardDataException("Départage absent pour la finale européenne " + fixtureId + ".");
                                }
                                yield winner == null ? edition.winner : winner;
                            }
                        };
                    }
                }
                long team = rows.getLong("team_id");
                if (team == 0 || !fixture.official()) continue;
                int minutes = rows.getInt("minutes");
                int goals = rows.getInt("goals");
                boolean home = fixture.record(team, minutes, goals);
                if (minutes > 0) {
                    teamNames.put(team, rows.getString("name"));
                    candidates.computeIfAbsent(new Player(team, rows.getLong("player_number")), ignored -> new Totals())
                            .add(competitionId, edition.kind, rows.getString("player_name"), rows.getString("position"),
                                    minutes, home ? fixture.homeGoals : fixture.awayGoals,
                                    home ? fixture.awayGoals : fixture.homeGoals, goals, rows.getObject("saves", Integer.class));
                }
            }
            covered &= fixture == null || fixture.covered();
            if (!completeEditions(competitions, foreignWinners.keySet()) || !covered) return Optional.empty();

            var available = new HashMap<Long, Map<Long, Integer>>();
            var won = new HashMap<Long, Map<Long, Competition>>();
            competitions.forEach((id, edition) -> {
                edition.minutes.forEach((team, minutes) -> available.computeIfAbsent(team, ignored -> new HashMap<>())
                        .put(id, minutes));
                won.computeIfAbsent(edition.winner, ignored -> new HashMap<>()).put(id, edition.kind);
            });
            var result = new ArrayList<Entry>();
            candidates.forEach((player, stats) -> {
                if (stats.eligible()) result.add(stats.entry(player.team, player.number, teamNames.get(player.team),
                        available.get(player.team), won.getOrDefault(player.team, Map.of())));
            });
            return Optional.of(List.copyOf(result));
        }, season, club, season);
    }

    private boolean completeEditions(Map<Long, Edition> editions, Set<Long> expectedDivisions) {
        var foreign = new HashSet<Long>();
        var domestic = new HashSet<Competition>();
        boolean complete = true;
        for (var edition : editions.values()) {
            if (edition.division == null) {
                if (!domestic.add(edition.kind)) throw new InconsistentAwardDataException("Compétition jouable dupliquée.");
            } else {
                foreign.add(edition.division);
            }
            complete &= edition.complete();
        }
        if (!expectedDivisions.containsAll(foreign)) throw new InconsistentAwardDataException("Division étrangère inattendue.");
        return complete && expectedDivisions.size() == 4 && foreign.equals(expectedDivisions)
                && domestic.containsAll(Set.of(Competition.LEAGUE, Competition.CUP));
    }

    static final class InconsistentAwardDataException extends RuntimeException {
        InconsistentAwardDataException(String message) {
            super(message);
        }
    }

    private record Player(long team, long number) {}
    private record Pair(long home, long away) {}

    private static final class Edition {
        private final Competition kind;
        private final Long division;
        private final int participants;
        private final SportingSeasonFormat format;
        private final Map<Long, Integer> minutes = new HashMap<>();
        private final Set<Pair> pairs = new HashSet<>();
        private Long winner;
        private int matches;

        private Edition(Competition kind, Long division, int participants, SportingSeasonFormat format) {
            this.kind = kind;
            this.division = division;
            this.participants = participants;
            this.format = format;
        }

        private void add(Fixture fixture) {
            matches++;
            minutes.merge(fixture.home, fixture.duration, Integer::sum);
            minutes.merge(fixture.away, fixture.duration, Integer::sum);
            if (kind == Competition.LEAGUE && !pairs.add(new Pair(fixture.home, fixture.away))) {
                throw new InconsistentAwardDataException("Rencontre de championnat dupliquée.");
            }
        }

        private boolean complete() {
            int expected = switch (kind) {
                case LEAGUE -> division == null ? format.teams() * (format.teams() - 1) : participants * (participants - 1);
                case CUP -> format.teams() - 1;
                case CHAMPIONS -> 101;
                case EUROPA -> 29;
            };
            if (division != null && (participants < 2 || matches != expected || minutes.size() != participants)) {
                throw new InconsistentAwardDataException("Calendrier étranger incohérent pour la division " + division + ".");
            }
            return expected > 0 && matches == expected && winner != null && minutes.containsKey(winner);
        }
    }

    private static final class Fixture {
        private final long id;
        private final long home;
        private final long away;
        private final Integer homeGoals;
        private final Integer awayGoals;
        private final int duration;
        private final boolean complete;
        private final String source;
        private final boolean foreign;
        private int homeEntries;
        private int awayEntries;
        private int homePlayers;
        private int awayPlayers;
        private int homeScored;
        private int awayScored;

        private Fixture(long id, long home, long away, Integer homeGoals, Integer awayGoals, int duration,
                boolean complete, String source, boolean foreign) {
            this.id = id;
            this.home = home;
            this.away = away;
            this.homeGoals = homeGoals;
            this.awayGoals = awayGoals;
            this.duration = duration;
            this.complete = complete;
            this.source = source;
            this.foreign = foreign;
        }

        private boolean official() {
            return homeGoals != null && awayGoals != null;
        }

        private boolean record(long team, int minutes, int goals) {
            if (minutes > duration || team != home && team != away) {
                throw new InconsistentAwardDataException("Relevé incohérent pour la rencontre " + id + ".");
            }
            if (team == home) {
                homeEntries++;
                if (minutes > 0) homePlayers++;
                homeScored += goals;
            } else {
                awayEntries++;
                if (minutes > 0) awayPlayers++;
                awayScored += goals;
            }
            return team == home;
        }

        private boolean covered() {
            if (!complete) return false;
            if (!official()) throw new InconsistentAwardDataException("Couverture complète sans score officiel pour la rencontre " + id + ".");
            if (foreign != "FOREIGN".equals(source)) {
                throw new InconsistentAwardDataException("Provenance incohérente pour la rencontre " + id + ".");
            }
            boolean live = "LIVE".equals(source);
            if (live ? homeEntries < 11 || awayEntries < 11 || homePlayers == 0 || awayPlayers == 0
                    : homePlayers != 11 || awayPlayers != 11) {
                throw new InconsistentAwardDataException("Couverture complète avec relevés manquants pour la rencontre " + id + ".");
            }
            if (homeScored != homeGoals || awayScored != awayGoals) {
                throw new InconsistentAwardDataException("Buts individuels incohérents pour la rencontre " + id + ".");
            }
            return true;
        }
    }
}
