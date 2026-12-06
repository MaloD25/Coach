
package com.malo.coach.calendar;

import java.util.List;
import java.util.Set;

import com.malo.coach.club.ClubRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CareerPlayerStatisticsService {
    private static final Set<String> COMPETITION_CODES =
            Set.of("PILOT_LEAGUE", "NATIONAL_CUP", "CHAMPIONS_LEAGUE", "EUROPA_LEAGUE");

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final CareerPlayerMatchStatsRepository stats;
    private final CareerMatchPerformanceRepository performances;

    public CareerPlayerStatisticsService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            CareerPlayerMatchStatsRepository stats,
            CareerMatchPerformanceRepository performances) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.stats = stats;
        this.performances = performances;
    }

    @Transactional(readOnly = true)
    public CompetitionScorers getCompetitionScorers(String ownerEmail, Long seasonId, String code) {
        if (!COMPETITION_CODES.contains(code) || (seasonId != null && seasonId <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Saison ou compétition invalide.");
        }
        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable."));
        var season = (seasonId == null ? calendar.findLatestSeason(club.getId())
                : calendar.findSeasonForClub(club.getId(), seasonId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saison introuvable pour ce club."));
        return performances.findScorers(club.getId(), season.id(), code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compétition introuvable pour cette saison."));
    }

    @Transactional(readOnly = true)
    public List<CareerPlayerMatchStatsRepository.PlayerGoals>
            getCurrentSeasonScorers(String ownerEmail) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        return calendar.findLatestSeason(club.getId())
                .map(season -> stats.findSeasonTopScorers(season.id()))
                .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<CareerPlayerMatchStatsRepository.PlayerGoals>
            getSeasonScorers(String ownerEmail, long seasonId) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        var season = calendar.findSeasonForClub(
                club.getId(),
                seasonId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Saison introuvable pour ce club."));

        return stats.findSeasonTopScorers(season.id());
    }
}
