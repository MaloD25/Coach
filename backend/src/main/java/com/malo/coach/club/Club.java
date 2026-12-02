
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.catalog.organization.League;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

import com.malo.coach.catalog.player.Player;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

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

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "club_players", joinColumns = @JoinColumn(name = "club_id"), inverseJoinColumns = @JoinColumn(name = "player_id"))
    private Set<Player> squadPlayers = new HashSet<>();

    @Column(name = "logo_id", length = 100)
    private String logoId;

    @Column(name = "home_kit_id", length = 100)
    private String homeKitId;

    @Column(name = "away_kit_id", length = 100)
    private String awayKitId;

    @Column(name = "primary_color", nullable = false, length = 7)
    private String primaryColor = "#006341";

    @Column(name = "secondary_color", nullable = false, length = 7)
    private String secondaryColor = "#F6F0DC";

    @Column(name = "detail_color", nullable = false, length = 7)
    private String detailColor = "#F4BB36";

    @Column(nullable = false)
    private long balance = 0L;

    @Column(name = "stadium_level", nullable = false)
    private int stadiumLevel = 1;

    @Column(name = "supporters_count", nullable = false)
    private long supportersCount;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "formation_code", nullable = false, length = 12)
    private FormationCode formationCode = FormationCode.F433;

    @Enumerated(EnumType.STRING)
    @Column(name = "tactic_code", nullable = false, length = 32)
    private TacticCode tacticCode = TacticCode.BALANCED;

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

    public int getStadiumLevel() {
        return stadiumLevel;
    }

    void upgradeStadiumTo(int targetLevel) {
        if (targetLevel != stadiumLevel + 1 || StadiumCatalog.at(targetLevel) == null) {
            throw new IllegalArgumentException("Seul le niveau de stade suivant est accessible.");
        }
        stadiumLevel = targetLevel;
    }

    public void applyBalanceChange(long amount) {
        long updated = Math.addExact(balance, amount);
        if (updated < 0) {
            throw new IllegalArgumentException("Le solde du club ne peut pas être négatif.");
        }
        balance = updated;
    }

    public long getSupportersCount() {
        return supportersCount;
    }

    public void applySupporterChange(int delta) {
        supportersCount = Math.max(0, Math.addExact(supportersCount, delta));
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public String getSecondaryColor() {
        return secondaryColor;
    }

    public String getDetailColor() {
        return detailColor;
    }

    public void customize(
            String supportersName,
            String logoId,
            String homeKitId,
            String primaryColor,
            String secondaryColor,
            String detailColor) {

        this.supportersName = supportersName;
        this.logoId = logoId;
        this.homeKitId = homeKitId;
        this.primaryColor = primaryColor;
        this.secondaryColor = secondaryColor;
        this.detailColor = detailColor;
    }

    public FormationCode getFormationCode() {
        return formationCode;
    }

    public TacticCode getTacticCode() {
        return tacticCode;
    }

    void addSquadPlayer(Player player) {
        squadPlayers.add(player);
    }

    public void applyPackRecruitment(Set<Long> departureIds, List<Player> recruits) {
        squadPlayers.removeIf(player -> departureIds.contains(player.getId()));
        squadPlayers.addAll(recruits);
    }

    Set<Player> getSquadPlayers() {
        return Set.copyOf(squadPlayers);
    }

    public void changeMatchConfiguration(
            FormationCode formation,
            TacticCode tactic) {

        this.formationCode = java.util.Objects.requireNonNull(
                formation,
                "La formation est obligatoire.");

        this.tacticCode = java.util.Objects.requireNonNull(
                tactic,
                "La tactique est obligatoire.");
    }

}
