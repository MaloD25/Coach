package com.malo.coach.club;

import com.malo.coach.catalog.player.PlayerPosition;

import com.malo.coach.catalog.player.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class StarterSquadDraw {

    private record Quota(String position, int count) {}

    private static final List<Quota> QUOTAS = List.of(
            new Quota("G", 2),
            new Quota("DG", 2),
            new Quota("DC", 4),
            new Quota("DD", 2),
            new Quota("MDC", 2),
            new Quota("MC", 2),
            new Quota("MOC", 2),
            new Quota("AG", 2),
            new Quota("BU", 2),
            new Quota("AD", 2)
    );

    List<Player> draw(List<Player> eligiblePlayers, Random random) {
        Map<String, List<Player>> byPosition = new HashMap<>();
        Set<Long> seenIds = new HashSet<>();

        for (Player player : eligiblePlayers) {
            Long id = player.getId();
            if (id == null || !seenIds.add(id)) {
                throw new IllegalArgumentException(
                        "Identifiant joueur absent ou en double : " + id);
            }

            String position = PlayerPosition.valueOf(player.getPosition()).ratingPosition().name();
            byPosition.computeIfAbsent(position, key -> new ArrayList<>())
                    .add(player);
        }

        for (Quota quota : QUOTAS) {
            int available = byPosition.getOrDefault(quota.position(), List.of()).size();

            if (available < quota.count()) {
                throw new IllegalStateException(
                        "Effectif de départ impossible au poste " + quota.position()
                                + " (" + available + " disponibles, "
                                + quota.count() + " requis)");
            }
        }

        List<Player> result = new ArrayList<>(22);
        for (Quota quota : QUOTAS) {
            List<Player> candidates = byPosition.get(quota.position());
            Collections.shuffle(candidates, random);
            result.addAll(candidates.subList(0, quota.count()));
        }

        return List.copyOf(result);
    }
}