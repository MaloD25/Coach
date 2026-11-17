package com.malo.coach.pack;

import com.malo.coach.catalog.player.Player;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackDrawTest {

    private final PackDraw packDraw = new PackDraw();

    @Test
    void drawsFiveDistinctPlayersNotAlreadyInTheSquad() {
        List<Player> catalog = List.of(
                player(1, 94), player(2, 72), player(3, 79),
                player(4, 84), player(5, 88), player(6, 91),
                player(7, 75), player(7, 75));

        List<Player> cards = packDraw.draw(catalog, Set.of(1L), new Random(42))
                .orElseThrow();

        List<Long> ids = cards.stream().map(Player::getId).toList();
        assertEquals(5, ids.size());
        assertEquals(5, Set.copyOf(ids).size());
        assertTrue(ids.stream().noneMatch(id -> id.equals(1L)));
    }

    @Test
    void ordersCardsFromLeastRareToMostRare() {
        List<Player> catalog = List.of(
                player(1, 94), player(2, 83), player(3, 68),
                player(4, 89), player(5, 75));

        List<Player> cards = packDraw.draw(catalog, Set.of(), new Random(42))
                .orElseThrow();

        assertEquals(
                List.of(3L, 5L, 2L, 4L, 1L),
                cards.stream().map(Player::getId).toList());
    }

    @Test
    void returnsNoPackWhenFewerThanFiveDistinctRecruitsRemain() {
        List<Player> catalog = List.of(
                player(1, 94), player(2, 72), player(3, 79),
                player(4, 84), player(5, 88), player(5, 88));

        assertTrue(packDraw.draw(catalog, Set.of(1L), new Random(42)).isEmpty());
    }

    private static Player player(long id, int rating) {
        Player player = new Player("Joueur " + id, "MC", (short) rating);
        ReflectionTestUtils.setField(player, "id", id);
        return player;
    }
}