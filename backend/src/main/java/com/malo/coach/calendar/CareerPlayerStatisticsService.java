
package com.malo.coach.calendar;

import java.util.List;

import com.malo.coach.club.ClubRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CareerPlayerStatisticsService {

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final CareerPlayerMatchStatsRepository stats;

    public CareerPlayerStatisticsService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            CareerPlayerMatchStatsRepository stats) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.stats = stats;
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
