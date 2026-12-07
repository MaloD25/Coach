package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class LeagueScheduleGenerator {

    List<Fixture> generate(List<Long> teamIds) {
        if (teamIds == null || teamIds.size() < 2 || teamIds.size() % 2 != 0) {
            throw new IllegalArgumentException("La ligue doit avoir un nombre pair d'équipes.");
        }

        return generateWithByes(teamIds);
    }

    List<Fixture> generateWithByes(List<Long> teamIds) {
        if (teamIds == null || teamIds.size() < 2 || teamIds.stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(teamIds).size() != teamIds.size()) {
            throw new IllegalArgumentException(
                    "Les identifiants des équipes doivent être positifs et distincts.");
        }

        List<Long> wheel = new ArrayList<>(teamIds);
        if (wheel.size() % 2 != 0) {
            wheel.add(0L);
        }
        int teamCount = wheel.size();
        int roundsPerLeg = teamCount - 1;
        List<Fixture> firstLeg = new ArrayList<>();

        for (int round = 0; round < roundsPerLeg; round++) {
            boolean swapHomeAndAway = round % 2 != 0;

            for (int pair = 0; pair < teamCount / 2; pair++) {
                long left = wheel.get(pair);
                long right = wheel.get(teamCount - 1 - pair);
                if (left == 0 || right == 0) continue;

                long home = swapHomeAndAway ? right : left;
                long away = swapHomeAndAway ? left : right;

                firstLeg.add(new Fixture(round + 1, home, away));
            }

            // La première équipe reste fixe. Les autres tournent d'un cran.
            wheel.add(1, wheel.remove(teamCount - 1));
        }

        List<Fixture> season = new ArrayList<>(firstLeg);

        // Même ordre au retour, avec inversion du domicile et de l'extérieur.
        for (Fixture fixture : firstLeg) {
            season.add(new Fixture(
                    fixture.round() + roundsPerLeg,
                    fixture.awayTeamId(),
                    fixture.homeTeamId()));
        }

        return List.copyOf(season);
    }

    record Fixture(int round, long homeTeamId, long awayTeamId) {
    }
}
