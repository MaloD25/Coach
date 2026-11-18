package com.malo.coach.pack;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.club.Club;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "pack_openings")
public class PackOpening {
    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "confirmed_squad_size")
    private Integer confirmedSquadSize;

    @ElementCollection
    @CollectionTable(name = "pack_confirmation_recruits", joinColumns = @JoinColumn(name = "pack_opening_id"))
    @Column(name = "player_id", nullable = false)
    private Set<Long> confirmedRecruitIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "pack_confirmation_departures", joinColumns = @JoinColumn(name = "pack_opening_id"))
    @Column(name = "player_id", nullable = false)
    private Set<Long> confirmedDepartureIds = new HashSet<>();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "club_id", nullable = false)
    private Club club;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "pack_number", nullable = false, updatable = false)
    private long packNumber;
    @Column(name = "remaining_packs", nullable = false, updatable = false)
    private int remainingPacks;

    @Column(name = "next_refill_at", nullable = false, updatable = false)
    private Instant nextRefillAt;
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "pack_opening_cards", joinColumns = @JoinColumn(name = "pack_opening_id"), inverseJoinColumns = @JoinColumn(name = "player_id"))
    @OrderColumn(name = "reveal_index", nullable = false)
    private List<Player> cards = new ArrayList<>();

    protected PackOpening() {
    }

    PackOpening(Club club, Instant openedAt, long packNumber) {
        this.club = club;
        this.openedAt = openedAt;
        this.packNumber = packNumber;
        this.remainingPacks = 0;
        this.nextRefillAt = PackStock.initial(openedAt).nextRefillAt();
    }

    PackOpening(Club club, Instant openedAt, long packNumber, List<Player> cards) {
        this(club, openedAt, packNumber, cards, PackStock.initial(openedAt).consume(openedAt));
    }

    PackOpening(
            Club club,
            Instant openedAt,
            long packNumber,
            List<Player> cards,
            PackStock stockAfterOpening) {
        this(club, openedAt, packNumber);

        if (cards.size() != 5) {
            throw new IllegalArgumentException("Un pack doit contenir cinq cartes.");
        }

        this.cards.addAll(cards);
        this.remainingPacks = stockAfterOpening.availablePacks();
        this.nextRefillAt = stockAfterOpening.nextRefillAt();
    }

    boolean isConfirmed() {
        return confirmedAt != null;
    }

    Instant getConfirmedAt() {
        return confirmedAt;
    }

    void markConfirmed(Instant now, PackRecruitment.Plan plan) {
        this.confirmedAt = now;
        this.confirmedSquadSize = plan.finalSquadSize();
        this.confirmedRecruitIds.addAll(plan.recruitIds());
        this.confirmedDepartureIds.addAll(plan.departureIds());
    }

    PackRecruitment.Plan getConfirmedPlan() {
        return new PackRecruitment.Plan(
                confirmedRecruitIds.stream().sorted().toList(),
                confirmedDepartureIds.stream().sorted().toList(),
                confirmedSquadSize);
    }

    PackStock getStockAfterOpening() {
        return new PackStock(remainingPacks, nextRefillAt);
    }

    long getPackNumber() {
        return packNumber;
    }

    long getNextPackNumber() {
        return packNumber + 1;
    }

    Instant getOpenedAt() {
        return openedAt;
    }

    List<Player> getCards() {
        return List.copyOf(cards);
    }
}