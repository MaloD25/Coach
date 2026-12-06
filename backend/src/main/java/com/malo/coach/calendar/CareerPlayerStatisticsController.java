
package com.malo.coach.calendar;

import java.security.Principal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clubs/me/calendar")
public class CareerPlayerStatisticsController {

    private final CareerPlayerStatisticsService statistics;

    public CareerPlayerStatisticsController(
            CareerPlayerStatisticsService statistics) {

        this.statistics = statistics;
    }

    @GetMapping("/season/competitions/{code}/scorers")
    public CompetitionScorers currentCompetitionScorers(@PathVariable String code, Principal principal) {
        return statistics.getCompetitionScorers(principal.getName(), null, code);
    }

    @GetMapping("/seasons/{seasonId}/competitions/{code}/scorers")
    public CompetitionScorers historicalCompetitionScorers(
            @PathVariable long seasonId, @PathVariable String code, Principal principal) {
        return statistics.getCompetitionScorers(principal.getName(), seasonId, code);
    }

    @GetMapping("/season/scorers")
    public List<CareerPlayerMatchStatsRepository.PlayerGoals>
            currentSeasonScorers(Principal principal) {

        return statistics.getCurrentSeasonScorers(
                principal.getName());
    }

    @GetMapping("/seasons/{seasonId}/scorers")
    public List<CareerPlayerMatchStatsRepository.PlayerGoals>
            historicalSeasonScorers(
                    @PathVariable long seasonId,
                    Principal principal) {

        return statistics.getSeasonScorers(
                principal.getName(),
                seasonId);
    }
}
