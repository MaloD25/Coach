
package com.malo.coach.catalog.organization;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "real_clubs")
public class RealClub {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @ManyToOne(optional = false)
    @JoinColumn(name = "league_id")
    private League league;

    @Column(name = "source", length = 40)
    private String source;

    @Column(name = "source_club_id", length = 120)
    private String sourceClubId;

    protected RealClub() {
    }

    public RealClub(
            String name,
            League league,
            String source,
            String sourceClubId) {

        this.name = name;
        this.league = league;
        this.source = source;
        this.sourceClubId = sourceClubId;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public League getLeague() {
        return league;
    }

    public String getSource() {
        return source;
    }

    public String getSourceClubId() {
        return sourceClubId;
    }

    public void updateFromCatalog(
            String name,
            League league) {

        this.name = name;
        this.league = league;
    }
}
