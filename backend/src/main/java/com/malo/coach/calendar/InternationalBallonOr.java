package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.malo.coach.catalog.player.PlayerPosition;

final class InternationalBallonOr {
    enum Competition {
        LEAGUE(100, 4), CUP(80, 2), EUROPA(130, 4), CHAMPIONS(175, 8);

        final int weightPercent;
        final int trophyBonus;

        Competition(int weightPercent, int trophyBonus) {
            this.weightPercent = weightPercent;
            this.trophyBonus = trophyBonus;
        }

        static Competition from(String code, boolean foreign) {
            if (foreign || code.equals("PILOT_LEAGUE")) return LEAGUE;
            return switch (code) {
                case "NATIONAL_CUP" -> CUP;
                case "EUROPA_LEAGUE" -> EUROPA;
                case "CHAMPIONS_LEAGUE" -> CHAMPIONS;
                default -> throw new IllegalStateException("Compétition incompatible avec le Ballon d’Or : " + code);
            };
        }
    }

    // L'ordre résout les égalités de minutes entre familles.
    enum Family {
        ATTACK(55, 26, 1), MIDFIELD(35, 14, .50),
        DEFENSE(20, 6, .58), KEEPER(0, 1, .627);

        final int offense;
        final int goalTarget;
        final double defenseScale;

        Family(int offense, int goalTarget, double defenseScale) {
            this.offense = offense;
            this.goalTarget = goalTarget;
            this.defenseScale = defenseScale;
        }

        static Family from(String position) {
            return switch (PlayerPosition.valueOf(position).family()) {
                case GOALKEEPER -> KEEPER;
                case DEFENDER -> DEFENSE;
                case MIDFIELDER -> MIDFIELD;
                case FORWARD -> ATTACK;
            };
        }
    }

    record Components(double individual, double collective, double regularity, double trophies) {
        double total() {
            return individual + collective + regularity + trophies;
        }
    }

    static Components score(Family family, double weightedGoals, double defensiveSignal,
            double weightedResults, int meaningful, int minutes, int available, int trophies) {
        double offense = clip(weightedGoals / family.goalTarget);
        double defense = clip(.30 + defensiveSignal / (Math.max(18, meaningful) * family.defenseScale));
        double individual = family.offense * offense + (55 - family.offense) * defense;
        double collective = 15 * clip(weightedResults / Math.max(1, 3.75 * meaningful));
        double regularity = 10 * clip((double) minutes / Math.max(1, available) / .80);
        return new Components(individual, collective, regularity, Math.min(20, trophies * (20.0 / 14)));
    }

    private static double clip(double value) {
        return Math.clamp(value, 0, 1);
    }

    static boolean eligible(int minutes, int appearances) {
        return minutes >= 1800 && appearances >= 20;
    }

    static boolean trophyEligible(int minutes, int available) {
        return available > 0 && 10L * minutes >= 3L * available;
    }

    record Entry(long teamId, long number, String team, String name, String position,
            int appearances, int minutes, int goals, int cleanSheets, int cupGoals, int cupAppearances,
            Long saves, List<Competition> trophies, Components score, List<CompetitionStats> byCompetition) {
    }

    record CompetitionStats(long competitionId, int appearances, int minutes, int goals, int cleanSheets) {}

    record Ranked(int position, Entry entry) {}

    static List<Ranked> rank(List<Entry> entries) {
        var ordered = entries.stream().filter(entry -> eligible(entry.minutes(), entry.appearances()))
                .sorted(Comparator.comparingDouble((Entry entry) -> entry.score().total()).reversed()
                        .thenComparing(Comparator.comparingInt(Entry::minutes).reversed())
                        .thenComparing(Comparator.comparingInt(Entry::appearances).reversed())
                        .thenComparingLong(Entry::teamId).thenComparingLong(Entry::number)).toList();
        var result = new ArrayList<Ranked>(ordered.size());
        for (var entry : ordered) result.add(new Ranked(result.size() + 1, entry));
        return List.copyOf(result);
    }

    static final class Totals {
        private final Map<Family, Integer> families = new EnumMap<>(Family.class);
        private final Map<String, Integer> positions = new HashMap<>();
        private final Map<Long, CompetitionStats> competitionStats = new HashMap<>();
        private int minutes;
        private int appearances;
        private int goals;
        private int cleanSheets;
        private int meaningful;
        private int cupGoals;
        private int cupAppearances;
        private long weightedGoals;
        private long weightedResults;
        private long defensiveSignal;
        private Long saves;
        private String name;

        void add(long competitionId, Competition competition, String playerName, String position, int played,
                int scored, int conceded, int individualGoals, Integer individualSaves) {
            if (played <= 0) return;
            position = switch (position) {
                case "DGL" -> "DG";
                case "DDL" -> "DD";
                default -> position;
            };
            name = playerName;
            minutes += played;
            appearances++;
            goals += individualGoals;
            if (individualSaves != null) saves = (saves == null ? 0L : saves) + individualSaves;
            if (competition == Competition.CUP) {
                cupGoals += individualGoals;
                cupAppearances++;
            }
            families.merge(Family.from(position), played, Integer::sum);
            positions.merge(position, played, Integer::sum);
            competitionStats.merge(competitionId,
                    new CompetitionStats(competitionId, 1, played, individualGoals, played >= 60 && conceded == 0 ? 1 : 0),
                    (a, b) -> new CompetitionStats(competitionId, a.appearances() + b.appearances(),
                            a.minutes() + b.minutes(), a.goals() + b.goals(), a.cleanSheets() + b.cleanSheets()));
            weightedGoals += (long) individualGoals * competition.weightPercent;
            if (played >= 60) {
                meaningful++;
                boolean clean = conceded == 0;
                if (clean) cleanSheets++;
                // 100 × (0,60 × (clean − 0,30) + 0,40 × (1,35 − encaissés) / 2).
                int defenseHundredths = 9 + (clean ? 60 : 0) - 20 * conceded;
                defensiveSignal += (long) competition.weightPercent * defenseHundredths;
                weightedResults += (long) competition.weightPercent * (scored > conceded ? 3 : scored == conceded ? 1 : 0);
            }
        }

        Entry entry(long teamId, long number, String team, Map<Long, Integer> available, Map<Long, Competition> won) {
            var family = families.keySet().stream().min(Comparator.<Family>comparingInt(families::get)
                    .reversed().thenComparing(Comparator.naturalOrder())).orElseThrow();
            var position = positions.keySet().stream().filter(post -> Family.from(post) == family)
                    .min(Comparator.<String>comparingInt(positions::get).reversed().thenComparing(Comparator.naturalOrder()))
                    .orElseThrow();
            var titles = won.entrySet().stream().filter(title -> competitionStats.containsKey(title.getKey())
                    && trophyEligible(competitionStats.get(title.getKey()).minutes(), available.getOrDefault(title.getKey(), 0)))
                    .map(Map.Entry::getValue).sorted().toList();
            var score = score(family, weightedGoals / 100.0, defensiveSignal / 10_000.0,
                    weightedResults / 100.0, meaningful, minutes,
                    available.values().stream().mapToInt(Integer::intValue).sum(),
                    titles.stream().mapToInt(title -> title.trophyBonus).sum());
            return new Entry(teamId, number, team, name, position, appearances, minutes, goals, cleanSheets,
                    cupGoals, cupAppearances, saves, titles, score, competitionStats.values().stream()
                            .sorted(Comparator.comparingLong(CompetitionStats::competitionId)).toList());
        }

        boolean eligible() {
            return InternationalBallonOr.eligible(minutes, appearances);
        }
    }
}
