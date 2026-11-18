package com.malo.coach.pack;

import com.malo.coach.catalog.player.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

final class PackDraw {

    private static final int PACK_SIZE = 5;

    Optional<List<Player>> draw(
            List<Player> catalog,
            Set<Long> ownedPlayerIds,
            Random random) {

        Map<Long, Player> eligibleById = new LinkedHashMap<>();

        for (Player player : catalog) {
            Long id = Objects.requireNonNull(
                    player.getId(), "Un joueur du catalogue doit avoir un identifiant.");

            if (!ownedPlayerIds.contains(id)) {
                eligibleById.putIfAbsent(id, player);
            }
        }

        if (eligibleById.size() < PACK_SIZE) {
            return Optional.empty();
        }

        List<Player> candidates = new ArrayList<>(eligibleById.values());
        Collections.shuffle(candidates, random);

        List<Player> cards = new ArrayList<>(candidates.subList(0, PACK_SIZE));
        cards.sort(Comparator.comparing(Player::getCardTier)
                .thenComparingInt(Player::getOverallRating)
                .thenComparing(Player::getId));

        return Optional.of(List.copyOf(cards));
    }
}