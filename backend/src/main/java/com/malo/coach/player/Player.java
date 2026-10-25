package com.malo.coach.player;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
@Table(name = "players")
public class Player {

    private Short shooting;
    private Short dribbling;
    private Short defending;
    private Short pace;
    private Short passing;
    private Short physical;
    private String nationality;

    @ManyToOne
    @JoinColumn(name = "real_club_id")
    private RealClub realClub;

    @ElementCollection
    @CollectionTable(
        name = "player_secondary_positions",
        joinColumns = @JoinColumn(name = "player_id")
    )
    @Column(name = "position")
    private Set<String> secondaryPositions = new HashSet<>();
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 10)
    private String position;

    @Column(name = "overall_rating", nullable = false)
    private short overallRating;

    protected Player() {
    }

    public Player(String name, String position, short overallRating) {
        this.name = name;
        this.position = position;
        this.overallRating = overallRating;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPosition() {
        return position;
    }

    public short getOverallRating() {
        return overallRating;
    }

    public CardTier getCardTier() {
        return CardTier.fromRating(overallRating);
    }

    public Short getShooting() {
        return shooting;
    }

    public Short getDribbling() {
        return dribbling;
    }

    public Short getDefending() {
        return defending;
    }

    public Short getPace() {
        return pace;
    }

    public Short getPassing() {
        return passing;
    }

    public Short getPhysical() {
        return physical;
    }

    public String getNationality() {
        return nationality;
    }

    public RealClub getRealClub() {
        return realClub;
    }

    public Set<String> getSecondaryPositions() {
        return secondaryPositions;
    }
}