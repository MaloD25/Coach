package com.malo.coach.catalog.player;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

import com.malo.coach.catalog.organization.RealClub;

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

    @Column(name = "source", length = 40)
    private String source;

    @Column(name = "source_player_id", length = 120)
    private String sourcePlayerId;

    @ManyToOne
    @JoinColumn(name = "real_club_id")
    private RealClub realClub;

    @ElementCollection
    @CollectionTable(name = "player_secondary_positions", joinColumns = @JoinColumn(name = "player_id"))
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

    public Player(
            String name,
            String position,
            short overallRating,
            String source,
            String sourcePlayerId) {

        this(name, position, overallRating);

        if (source == null || source.isBlank()
                || sourcePlayerId == null || sourcePlayerId.isBlank()) {
            throw new IllegalArgumentException(
                    "La source et l'identifiant externe sont obligatoires.");
        }

        this.source = source.trim();
        this.sourcePlayerId = sourcePlayerId.trim();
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

    public boolean isGoalkeeper() {
        return "G".equals(getPosition());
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

    public String getSource() {
        return source;
    }

    public String getSourcePlayerId() {
        return sourcePlayerId;
    }

    public void updateFromCatalog(
            String name,
            String position,
            short overallRating,
            String nationality,
            Set<String> secondaryPositions) {

        this.name = name;
        this.position = position;
        this.overallRating = overallRating;
        this.nationality = nationality;

        this.secondaryPositions.clear();
        this.secondaryPositions.addAll(secondaryPositions);
    }

    public void assignRealClub(RealClub realClub) {
        if (realClub == null) {
            throw new IllegalArgumentException(
                    "Le club réel est obligatoire.");
        }

        this.realClub = realClub;
    }

}
