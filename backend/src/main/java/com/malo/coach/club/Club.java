
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.catalog.organization.League;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

import com.malo.coach.catalog.player.Player;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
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

    @Enumerated(EnumType.STRING)
    @Column(name = "european_choice", length = 20)
    private EuropeanChoice europeanChoice;

    public EuropeanChoice getEuropeanChoice() {
        return europeanChoice;
    }

    void chooseEuropeanCompetition(EuropeanChoice choice) {
        europeanChoice = choice;
    }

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

    @Embedded
    private LogoPalette logoPalette;

    @Column(name = "home_kit_id", nullable = false, length = 100)
    private String homeKitId;

    @Column(name = "away_kit_id", length = 100)
    private String awayKitId;

    @ElementCollection
    @CollectionTable(name = "club_kits", joinColumns = @JoinColumn(name = "club_id"))
    @MapKeyColumn(name = "model_id", length = 100)
    private Map<String, KitPalette> kits = new HashMap<>();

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
        this.homeKitId = KitCatalog.STARTER;
        kits.put(homeKitId, new KitPalette("#006341", "#F6F0DC", "#F4BB36"));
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

    public LogoPalette getLogoPalette() {
        return logoPalette;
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
        return kits.get(homeKitId).primaryColor();
    }

    public String getSecondaryColor() {
        return kits.get(homeKitId).secondaryColor();
    }

    public String getDetailColor() {
        return kits.get(homeKitId).detailColor();
    }

    public void customize(
            String supportersName,
            String logoId,
            String homeKitId,
            String primaryColor,
            String secondaryColor,
            String detailColor) {
        customize(supportersName, logoId, homeKitId, primaryColor, secondaryColor, detailColor, null);
    }

    void customize(
            String supportersName,
            String logoId,
            String homeKitId,
            String primaryColor,
            String secondaryColor,
            String detailColor,
            LogoPalette logoPalette) {
        if (id != null) {
            throw new IllegalStateException("La personnalisation initiale exige un nouveau club.");
        }
        if (!KitCatalog.isStarter(homeKitId)) {
            throw new IllegalArgumentException("Ce modèle de maillot ne peut pas être choisi au départ.");
        }
        if (!LogoPalette.isCompatible(logoId, logoPalette)) {
            throw new IllegalArgumentException("Logo inconnu ou palette incompatible avec le logo.");
        }

        var kitPalette = new KitPalette(primaryColor, secondaryColor, detailColor).normalized();
        this.supportersName = supportersName;
        this.logoId = logoId;
        this.logoPalette = logoPalette == null ? null : logoPalette.normalized();
        kits.clear();
        kits.put(homeKitId, kitPalette);
        activateKit(homeKitId);
    }

    Map<String, KitPalette> getKits() {
        return Map.copyOf(kits);
    }

    boolean ownsKit(String modelId) {
        return kits.containsKey(modelId);
    }

    void addKit(String modelId, KitPalette palette) {
        if (kits.putIfAbsent(modelId, palette) != null) {
            throw new IllegalStateException("Ce modèle de maillot est déjà possédé.");
        }
    }

    void activateKit(String modelId) {
        if (!ownsKit(modelId)) {
            throw new IllegalArgumentException("Ce modèle de maillot n’appartient pas au club.");
        }
        homeKitId = modelId;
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

    public boolean hasGoalkeeperAfterDepartures(Set<Long> departureIds) {
        return squadPlayers.stream()
                .filter(player -> !departureIds.contains(player.getId()))
                .anyMatch(Player::isGoalkeeper);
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
