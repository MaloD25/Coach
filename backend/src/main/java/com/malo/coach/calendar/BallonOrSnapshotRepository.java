package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.malo.coach.calendar.CareerAwardRepository.Candidate;
import com.malo.coach.catalog.organization.ClubLogoReference;
import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.LogoPalette;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
class BallonOrSnapshotRepository {
    private static final String FORMULA_VERSION = "A2-G0.627";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    BallonOrSnapshotRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    Snapshot capture(long season, List<InternationalBallonOr.Ranked> podium) {
        var editions = jdbc.query("""
                SELECT id, code, name, foreign_league_id FROM career_competitions WHERE season_id = ?
                """, rows -> {
            var result = new HashMap<Long, Edition>();
            while (rows.next())
                result.put(rows.getLong(1), new Edition(
                        rows.getString(2), rows.getString(3), rows.getObject(4, Long.class)));
            return result;
        }, season);
        // Une requête groupée. Les identifiants sont obtenus du classement serveur,
        // jamais du client.
        var keys = new ArrayList<Object>();
        for (var rank : podium) {
            keys.add(rank.entry().teamId());
            keys.add(rank.entry().number());
        }
        keys.add(season);
        String values = String.join(", ", java.util.Collections.nCopies(podium.size(), "(?::bigint, ?::bigint)"));
        var cards = jdbc
                .query("""
                                        SELECT t.id, keys.number, r.id AS real_club, r.source, r.source_club_id,
                                            owner.logo_id AS custom_logo, owner.logo_primary_color, owner.logo_secondary_color, owner.logo_detail_color,
                                            CASE WHEN t.player_controlled THEN catalog.id ELSE p.catalog_player_id END AS catalog_id,
                        CASE WHEN t.player_controlled THEN catalog.overall_rating ELSE p.overall_rating END AS overall_rating
                                        FROM (VALUES
                                        """
                        + values + """
                                ) AS keys(team, number)
                                JOIN career_teams t ON t.id = keys.team
                                JOIN career_seasons s ON s.id = t.season_id
                                LEFT JOIN clubs owner ON owner.id = s.club_id AND t.player_controlled
                                LEFT JOIN real_clubs r ON r.id = t.real_club_id
                                LEFT JOIN players catalog ON t.player_controlled AND catalog.id = keys.number
                                LEFT JOIN career_opponent_players p ON p.id = keys.number
                                    AND p.career_club_id = t.opponent_career_club_id AND p.real_club_id = t.real_club_id
                                WHERE s.id = ?
                                """, rows -> {
                            var result = new HashMap<Key, Card>();
                            while (rows.next()) {
                                var rating = rows.getObject("overall_rating", Integer.class);
                                result.put(new Key(rows.getLong(1), rows.getLong(2)), new Card(
                                        rows.getObject("catalog_id", Long.class),
                                        rows.getObject("real_club", Long.class),
                                        ClubLogoReference.from(rows.getString("source"),
                                                rows.getString("source_club_id")),
                                        rows.getString("custom_logo"),
                                        LogoPalette.fromStored(rows.getString("logo_primary_color"),
                                                rows.getString("logo_secondary_color"),
                                                rows.getString("logo_detail_color")),
                                        rating, rating == null ? null : CardTier.fromRating(rating).name()));
                            }
                            return result;
                        }, keys.toArray());
        var players = podium.stream().map(rank -> {
            var entry = rank.entry();
            var breakdown = entry.byCompetition().stream().map(stats -> new CompetitionLine(
                    stats.competitionId(), editions.get(stats.competitionId()), stats.appearances(),
                    stats.minutes(), stats.goals(), stats.cleanSheets())).toList();
            var score = entry.score();
            return new Place(rank.position(), entry.teamId(), entry.number(), entry.name(), entry.team(),
                    entry.position(),
                    InternationalBallonOr.Family.from(entry.position()).name(),
                    cards.get(new Key(entry.teamId(), entry.number())),
                    entry.appearances(), entry.minutes(), entry.goals(), entry.cleanSheets(), entry.cupGoals(),
                    entry.cupAppearances(), entry.saves(), entry.trophies(),
                    new Scores(score.individual(), score.collective(), score.regularity(), score.trophies(),
                            score.total()),
                    breakdown);
        }).toList();
        return new Snapshot(1, "INTERNATIONAL", FORMULA_VERSION, players);
    }

    View find(long club, long season) {
        return jdbc.queryForObject(
                """
                        SELECT s.ballon_or_unavailability, a.ballon_or_snapshot::text AS snapshot,
                            a.winner_team_id, a.winner_player_number, a.winner_name, a.winner_team, a.winner_position, a.points,
                            a.appearances, a.goals, a.clean_sheets,
                            EXISTS (SELECT 1 FROM career_seasons later WHERE later.club_id = s.club_id
                                    AND later.starts_on > s.starts_on) AS archived,
                            EXISTS (SELECT 1 FROM career_fixtures f JOIN career_competitions c ON c.id = f.competition_id
                                    JOIN career_teams t ON t.season_id = f.season_id AND t.id IN (f.home_team_id, f.away_team_id)
                                    WHERE f.season_id = s.id AND c.code = 'PILOT_LEAGUE' AND t.real_club_id IS NOT NULL) AS international
                        FROM career_seasons s
                        LEFT JOIN LATERAL (
                            SELECT * FROM career_player_awards WHERE season_id = s.id AND distinction = 'ballon-or'
                            ORDER BY period_start, scope LIMIT 1
                        ) a ON TRUE
                        WHERE s.id = ? AND s.club_id = ?
                        """,
                (row, index) -> {
                    var raw = row.getString("snapshot");
                    if (raw != null)
                        return new View("AVAILABLE", json.readValue(raw, Snapshot.class), null);
                    if (row.getString("winner_name") != null) {
                        return new View("HISTORICAL", null, new HistoricalWinner(row.getLong("winner_team_id"),
                                row.getLong("winner_player_number"), row.getString("winner_name"),
                                row.getString("winner_team"),
                                row.getString("winner_position"), row.getLong("points"), row.getInt("appearances"),
                                row.getInt("goals"), row.getInt("clean_sheets")));
                    }
                    var unavailable = row.getString("ballon_or_unavailability");
                    if (unavailable != null)
                        return new View(unavailable, null, null);
                    if (!row.getBoolean("international"))
                        return new View("PILOT", null, null);
                    return new View(row.getBoolean("archived") ? "HISTORICAL_UNAVAILABLE" : "NOT_PREPARED", null, null);
                }, season, club);
    }

    void markUnavailable(long club, long season, String reason) {
        jdbc.update("""
                UPDATE career_seasons SET ballon_or_unavailability = ?
                WHERE id = ? AND club_id = ? AND ballon_or_unavailability IS NULL
                """, reason, season, club);
    }

    String serialize(Snapshot snapshot) {
        return json.writeValueAsString(snapshot);
    }

    record View(String status, Snapshot snapshot, HistoricalWinner historicalWinner) {
    }

    record HistoricalWinner(long teamId, long playerNumber, String name, String team, String position, long points,
            int appearances, int goals, int cleanSheets) {
    }

    record Snapshot(int schemaVersion, String scope, String formulaVersion, List<Place> podium) {
    }

    record Card(Long catalogPlayerId, Long realClubId, Long clubLogoId, String customClubLogoId,
            @JsonInclude(JsonInclude.Include.NON_NULL) LogoPalette customClubLogoPalette, Integer overallRating,
            String cardTier) {
    }

    record Edition(String code, String name, Long foreignLeagueId) {
    }

    record CompetitionLine(long competitionId, Edition competition, int appearances, int minutes, int goals,
            int cleanSheets) {
    }

    record Scores(double individual, double collective, double regularity, double trophies, double total) {
    }

    record Place(int rank, long teamId, long playerNumber, String name, String team, String position, String family,
            Card card, int appearances, int minutes, int goals, int cleanSheets, int cupGoals, int cupAppearances,
            Long saves, List<InternationalBallonOr.Competition> trophies, Scores score,
            List<CompetitionLine> byCompetition) {
        Candidate asCandidate() {
            return new Candidate(teamId, team, playerNumber, name, position, appearances, goals, cleanSheets,
                    Math.round(score.total), cupAppearances, cupGoals, saves);
        }
    }

    private record Key(long team, long number) {
    }
}
