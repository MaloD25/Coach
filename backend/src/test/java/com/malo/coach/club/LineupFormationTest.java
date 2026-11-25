
package com.malo.coach.club;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LineupFormationTest {

    @Test
    void allFormationsContainElevenPlayersAndOneGoalkeeper() {

        for (FormationCode formation : FormationCode.values()) {

            var positions = LineupFormation.positionsFor(formation);

            assertEquals(11, positions.size(), formation.name());

            assertEquals("G", positions.getLast());

            assertEquals(
                    1,
                    positions.stream()
                            .filter("G"::equals)
                            .count());
        }
    }

    @Test
    void formationsHaveTheExpectedLineSizes() {

        var expected = Map.of(
                FormationCode.F433, List.of(3, 3, 4, 1),
                FormationCode.F4231, List.of(1, 3, 2, 4, 1),
                FormationCode.F442, List.of(2, 4, 4, 1),
                FormationCode.F451, List.of(1, 5, 4, 1),
                FormationCode.F343, List.of(3, 4, 3, 1),
                FormationCode.F352, List.of(2, 5, 3, 1),
                FormationCode.F532, List.of(2, 3, 5, 1),
                FormationCode.F4141, List.of(1, 4, 1, 4, 1)
        );

        for (var entry : expected.entrySet()) {

            var actual = LineupFormation.linesFor(entry.getKey())
                    .stream()
                    .map(List::size)
                    .toList();

            assertEquals(entry.getValue(), actual);
        }
    }

    @Test
    void preservesOriginalFourThreeThreePositions() {

        assertEquals(
                List.of(
                        "AG", "BU", "AD",
                        "MC", "MDC", "MOC",
                        "DG", "DC", "DC", "DD",
                        "G"
                ),
                LineupFormation.POSITIONS);
    }
}
