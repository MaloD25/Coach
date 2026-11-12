package com.malo.coach.catalog.player;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "goalkeeper_attributes")
public class GoalkeeperAttributes {

    @Id
    @Column(name = "player_id")
    private Long playerId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "player_id")
    private Player player;

    private Short diving;
    private Short handling;
    private Short kicking;
    private Short reflexes;
    private Short speed;
    private Short positioning;

    protected GoalkeeperAttributes() {
    }

    public Long getPlayerId() {
        return playerId;
    }

    public Short getDiving() {
        return diving;
    }

    public Short getHandling() {
        return handling;
    }

    public Short getKicking() {
        return kicking;
    }

    public Short getReflexes() {
        return reflexes;
    }

    public Short getSpeed() {
        return speed;
    }

    public Short getPositioning() {
        return positioning;
    }
}