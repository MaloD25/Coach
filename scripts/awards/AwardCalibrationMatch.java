package com.malo.coach.calendar;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.SplittableRandom;
import java.util.StringJoiner;

// Offline bridge. The caller supplies fictional selections and the competition format.
final class AwardCalibrationMatch {
    public static void main(String[] args) throws Exception {
        var simulator = new MatchScoreSimulator();
        var allocator = new SimulatedGoalAllocator();
        try (var input = new BufferedReader(new InputStreamReader(System.in))) {
            for (String line; (line = input.readLine()) != null;) {
                var fields = line.split(" ");
                var random = new SplittableRandom(Long.parseLong(fields[0]));
                var score = simulator.simulate(Double.parseDouble(fields[1]), Double.parseDouble(fields[2]),
                        random.split(), Boolean.parseBoolean(fields[3]), Integer.parseInt(fields[4]));
                var output = new StringJoiner(" ");
                output.add(Integer.toString(score.homeGoals())).add(Integer.toString(score.awayGoals()));
                for (int side = 0; side < 2; side++) {
                    var candidates = new ArrayList<SimulatedGoalAllocator.Candidate>();
                    var starters = fields[5 + side].split(",");
                    for (int index = 0; index < starters.length; index++) {
                        var attributes = starters[index].split(":");
                        candidates.add(new SimulatedGoalAllocator.Candidate(index + 1L, attributes[0],
                                Integer.parseInt(attributes[1])));
                    }
                    var goals = allocator.allocate(candidates, side == 0 ? score.homeGoals() : score.awayGoals(),
                            random.split());
                    for (int index = 0; index < starters.length; index++) {
                        output.add(Integer.toString(goals.getOrDefault(index + 1L, 0)));
                    }
                }
                System.out.println(output);
            }
        }
    }
}
