
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.player.League;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "clubs")
public class Club {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User owner;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "stadium_name", nullable = false, length = 100)
    private String stadiumName;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 100)
    private String country;

    @Column(name = "supporters_name", length = 100)
    private String supportersName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "league_id")
    private League league;

    @Column(name = "logo_id", length = 100)
    private String logoId;

    @Column(name = "home_kit_id", length = 100)
    private String homeKitId;

    @Column(name = "away_kit_id", length = 100)
    private String awayKitId;

    @Column(nullable = false)
    private long balance = 0L;

    @Column(name = "created_at", nullable = false,
            insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Club() {
        // Constructeur requis par JPA
    }

    public Club(
            User owner,
            String name,
            String stadiumName,
            String city,
            String country) {

        this.owner = owner;
        this.name = name;
        this.stadiumName = stadiumName;
        this.city = city;
        this.country = country;
    }

    public Long getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public String getName() {
        return name;
    }

    public String getStadiumName() {
        return stadiumName;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }

    public String getSupportersName() {
        return supportersName;
    }

    public League getLeague() {
        return league;
    }

    public String getLogoId() {
        return logoId;
    }

    public String getHomeKitId() {
        return homeKitId;
    }

    public String getAwayKitId() {
        return awayKitId;
    }

    public long getBalance() {
        return balance;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
