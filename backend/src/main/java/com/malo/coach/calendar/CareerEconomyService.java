package com.malo.coach.calendar;

import com.malo.coach.club.Club;
import com.malo.coach.club.ClubEconomyService;
import com.malo.coach.club.ClubEconomyService.Source;
import org.springframework.stereotype.Component;

@Component
class CareerEconomyService {
    private final ClubEconomyService economy;

    CareerEconomyService(ClubEconomyService economy) {
        this.economy = economy;
    }

    // Called within official match settlement, with the managed club already locked.
    void afterMatch(Club club, OfficialCareerResult result) {
        var competition = EconomyCompetition.valueOf(result.competitionCode());
        long matchIncome = competition.matchIncome(result.outcome());
        if (matchIncome > 0) {
            economy.credit(club, Source.MATCH_WIN, result.fixtureId(), matchIncome);
        }
        if (result.wonTitle()) {
            economy.credit(club, Source.COMPETITION_TITLE, result.competitionId(), competition.titlePrize());
        }
    }

}
