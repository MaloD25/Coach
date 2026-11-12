
package com.malo.coach.catalog.organization;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "leagues")
public class League {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String country;

    @Column(name = "division_level")
    private Short divisionLevel;

    @Column(name = "source", length = 40)
    private String source;

    @Column(name = "source_league_id", length = 120)
    private String sourceLeagueId;

    protected League() {
    }

    public League(
            String name,
            String country,
            short divisionLevel,
            String source,
            String sourceLeagueId) {

        this.name = name;
        this.country = country;
        this.divisionLevel = divisionLevel;
        this.source = source;
        this.sourceLeagueId = sourceLeagueId;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCountry() {
        return country;
    }

    public Short getDivisionLevel() {
        return divisionLevel;
    }

    public String getSource() {
        return source;
    }

    public String getSourceLeagueId() {
        return sourceLeagueId;
    }

    public void updateFromCatalog(
            String name,
            String country,
            short divisionLevel) {

        this.name = name;
        this.country = country;
        this.divisionLevel = divisionLevel;
    }
}
