package com.malo.coach.club;

import com.malo.coach.catalog.player.Player;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class StarterSquadDrawTest {

    private final StarterSquadDraw draw = new StarterSquadDraw();

    @Test
    void draws22DistinctPlayersWithTheExactPositionQuotas() {
        List<Player> result = draw.draw(catalog(false), new Random(42));

        assertEquals(22, result.size());
        assertEquals(22L, result.stream().map(Player::getId).distinct().count());
        assertEquals(
                Map.of("G", 2L, "DG", 2L, "DC", 4L, "DD", 2L,
                        "MDC", 2L, "MC", 2L, "MOC", 2L,
                        "AG", 2L, "BU", 2L, "AD", 2L),
                result.stream().collect(
                        Collectors.groupingBy(Player::getPosition, Collectors.counting()))
        );
    }

    @Test
    void canFillBothWingQuotasWithWideMidfielders() {
        var pool = catalog(false).stream().map(player -> {
            String position = switch (player.getPosition()) {
                case "AG" -> "MG";
                case "AD" -> "MD";
                default -> player.getPosition();
            };
            var updated = new Player(player.getName(), position, player.getOverallRating());
            ReflectionTestUtils.setField(updated, "id", player.getId());
            return updated;
        }).toList();
        var result = draw.draw(pool, new Random(42));
        assertEquals(22, result.size());
        assertEquals(2, result.stream().filter(player -> player.getPosition().equals("MG")).count());
        assertEquals(2, result.stream().filter(player -> player.getPosition().equals("MD")).count());
    }

    @Test
    void ignoresRatingsWhenSelectingPlayers() {
        List<Long> first = draw.draw(catalog(false), new Random(42))
                .stream().map(Player::getId).toList();
        List<Long> second = draw.draw(catalog(true), new Random(42))
                .stream().map(Player::getId).toList();

        assertEquals(first, second);
    }

    @Test
    void reportsMissingPrimaryPositionEvenWithASecondaryOption() {
        List<Player> players = new ArrayList<>(catalog(false));
        Player remainingLeftWinger = players.stream()
                .filter(player -> player.getPosition().equals("AG"))
                .findFirst().orElseThrow();

        players.removeIf(player -> player.getPosition().equals("AG")
                && player != remainingLeftWinger);

        players.stream().filter(player -> player.getPosition().equals("AD"))
                .findFirst().orElseThrow().getSecondaryPositions().add("AG");

        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> draw.draw(players, new Random(42))
        );
        assertTrue(error.getMessage().contains("AG (1 disponibles, 2 requis)"));
    }

    @Test
    void rejectsDuplicatePlayerIds() {
        List<Player> players = new ArrayList<>(catalog(false));
        players.add(players.getFirst());

        assertThrows(IllegalArgumentException.class,
                () -> draw.draw(players, new Random(42)));
    }

    private static List<Player> catalog(boolean reverseRatings) {
        List<Player> players = new ArrayList<>();
        long id = 1;

        for (String position : List.of("G", "DG", "DC", "DD", "MDC",
                "MC", "MOC", "AG", "BU", "AD")) {
            for (int i = 0; i < 5; i++) {
                short rating = (short) (reverseRatings ? 100 - id : id);
                Player player = new Player("Joueur " + id, position, rating);
                ReflectionTestUtils.setField(player, "id", id);
                players.add(player);
                id++;
            }
        }

        return List.copyOf(players);
    }
}