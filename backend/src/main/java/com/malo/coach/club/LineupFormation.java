
package com.malo.coach.club;

import java.util.List;
import java.util.Objects;

public final class LineupFormation {

    private LineupFormation() {
    }

    // Compatibilité avec les compositions 4-3-3 existantes.
    public static final List<String> POSITIONS =
            positionsFor(FormationCode.F433);

    // Lignes ordonnées de l'attaque vers le gardien.
    public static List<List<String>> linesFor(FormationCode formation) {

        return switch (Objects.requireNonNull(formation)) {

            case F433 -> List.of(
                    List.of("AG", "BU", "AD"),
                    List.of("MC", "MDC", "MOC"),
                    List.of("DG", "DC", "DC", "DD"),
                    List.of("G")
            );

            case F4231 -> List.of(
                    List.of("BU"),
                    List.of("AG", "MOC", "AD"),
                    List.of("MDC", "MDC"),
                    List.of("DG", "DC", "DC", "DD"),
                    List.of("G")
            );

            case F442 -> List.of(
                    List.of("BU", "BU"),
                    List.of("AG", "MC", "MC", "AD"),
                    List.of("DG", "DC", "DC", "DD"),
                    List.of("G")
            );

            case F451 -> List.of(
                    List.of("BU"),
                    List.of("AG", "MC", "MDC", "MC", "AD"),
                    List.of("DG", "DC", "DC", "DD"),
                    List.of("G")
            );

            case F343 -> List.of(
                    List.of("AG", "BU", "AD"),
                    List.of("MC", "MDC", "MDC", "MC"),
                    List.of("DC", "DC", "DC"),
                    List.of("G")
            );

            case F352 -> List.of(
                    List.of("BU", "BU"),
                    List.of("AG", "MC", "MDC", "MC", "AD"),
                    List.of("DC", "DC", "DC"),
                    List.of("G")
            );

            case F532 -> List.of(
                    List.of("BU", "BU"),
                    List.of("MC", "MDC", "MC"),
                    List.of("DG", "DC", "DC", "DC", "DD"),
                    List.of("G")
            );

            case F4141 -> List.of(
                    List.of("BU"),
                    List.of("AG", "MC", "MOC", "AD"),
                    List.of("MDC"),
                    List.of("DG", "DC", "DC", "DD"),
                    List.of("G")
            );
        };
    }

    public static List<String> positionsFor(FormationCode formation) {
        return linesFor(formation).stream()
                .flatMap(List::stream)
                .toList();
    }
}
