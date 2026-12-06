package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ForeignLeagueTable {
    private final Map<Long, Totals> clubs = new HashMap<>();

    ForeignLeagueTable(List<Club> participants) {
        for (var club : participants) {
            if (clubs.putIfAbsent(club.id(), new Totals(club)) != null) {
                throw new IllegalArgumentException("Un club figure plusieurs fois dans le championnat.");
            }
        }
    }

    void record(long home, long away, int homeGoals, int awayGoals) {
        clubs.get(home).record(homeGoals, awayGoals);
        clubs.get(away).record(awayGoals, homeGoals);
    }

    List<Standing> standings() {
        var ranked = clubs.values().stream().sorted(Comparator.comparingInt(Totals::points).reversed()
                .thenComparing(Comparator.comparingInt((Totals row) -> row.scored - row.conceded).reversed())
                .thenComparing(Comparator.comparingInt((Totals row) -> row.scored).reversed())
                .thenComparing(row -> row.club.name())
                .thenComparingLong(row -> row.club.id())).toList();
        var standings = new ArrayList<Standing>(ranked.size());
        for (var row : ranked) {
            standings.add(new Standing(standings.size() + 1, row.club.id(), row.club.name(),
                    row.wins + row.draws + row.losses, row.wins, row.draws, row.losses, row.scored, row.conceded,
                    row.scored - row.conceded, row.points()));
        }
        return List.copyOf(standings);
    }

    private static final class Totals {
        private final Club club;
        private int wins;
        private int draws;
        private int losses;
        private int scored;
        private int conceded;

        private Totals(Club club) {
            this.club = club;
        }

        private void record(int goalsFor, int goalsAgainst) {
            scored += goalsFor;
            conceded += goalsAgainst;
            if (goalsFor > goalsAgainst) {
                wins++;
            } else if (goalsFor == goalsAgainst) {
                draws++;
            } else {
                losses++;
            }
        }

        private int points() {
            return 3 * wins + draws;
        }
    }

    record Club(long id, String name) {
    }

    record Standing(int position, long clubId, String name, int played, int wins, int draws, int losses,
            int goalsFor, int goalsAgainst, int goalDifference, int points) {
    }
}
