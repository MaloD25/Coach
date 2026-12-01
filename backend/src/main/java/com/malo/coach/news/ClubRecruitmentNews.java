package com.malo.coach.news;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.malo.coach.calendar.CareerCalendarRepository;
import com.malo.coach.calendar.ClubHistoryRepository;
import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClubRecruitmentNews {

    private final CareerCalendarRepository calendar;
    private final ClubHistoryRepository history;
    private final ClubNewsRepository news;

    public ClubRecruitmentNews(CareerCalendarRepository calendar, ClubHistoryRepository history,
            ClubNewsRepository news) {
        this.calendar = calendar;
        this.history = history;
        this.news = news;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(long clubId, long packNumber, List<Player> recruits, List<Long> departures) {
        if (recruits.isEmpty() && departures.isEmpty()) {
            return;
        }
        var date = calendar.findRecruitmentDate(clubId);
        String key = "pack:" + packNumber;
        var playerIds = Stream.concat(recruits.stream().map(Player::getId), departures.stream()).toList();
        var historicalScorers = history.findHistoricalScorers(clubId, playerIds).stream()
                .collect(Collectors.toMap(scorer -> scorer.player().id(), scorer -> scorer));

        if (recruits.size() > 1) {
            String names = recruits.stream().map(Player::getName).collect(Collectors.joining(", "));
            news.insert(clubId, new NewArticle(key + ":recruits", date, Category.RECRUITMENT,
                    "Du mouvement dans l’effectif",
                    ClubNewsEditorial.describe("group-recruits", packNumber, recruits.size(), names), null));
        }
        for (var player : recruits) {
            var tier = CardTier.fromRating(player.getOverallRating());
            boolean returning = historicalScorers.containsKey(player.getId());
            if (!returning && recruits.size() > 1 && tier != CardTier.STAR && tier != CardTier.GOAT) {
                continue;
            }
            String title = returning ? player.getName() + " retrouve le club"
                    : switch (tier) {
                        case GOAT -> player.getName() + ", une recrue de rang GOAT";
                        case STAR -> "Une STAR rejoint l’effectif";
                        default -> "Un renfort au poste " + player.getPosition();
                    };
            news.insert(clubId, new NewArticle(key + ":recruit:" + player.getId(), date,
                    Category.RECRUITMENT, title, ClubNewsEditorial.describe("recruit", packNumber ^ player.getId(), player.getName(),
                            player.getPosition(), tier), null));
        }
        for (long playerId : departures) {
            var scorer = historicalScorers.get(playerId);
            if (scorer != null && scorer.goals() >= 10) {
                news.insert(clubId, new NewArticle(key + ":departure:" + playerId, date,
                        Category.RECRUITMENT, scorer.player().name() + " quitte le club",
                        ClubNewsEditorial.describe("departure", packNumber ^ playerId,
                                scorer.player().name(), scorer.goals()), null));
            }
        }
    }
}
