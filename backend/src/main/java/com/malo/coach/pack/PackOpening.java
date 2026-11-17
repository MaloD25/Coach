package com.malo.coach.pack;

import com.malo.coach.club.Club;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "pack_openings")
public class PackOpening {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "club_id", nullable = false)
    private Club club;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    protected PackOpening() {
    }

    PackOpening(Club club, Instant openedAt) {
        this.club = club;
        this.openedAt = openedAt;
    }

    Instant getOpenedAt() {
        return openedAt;
    }
}