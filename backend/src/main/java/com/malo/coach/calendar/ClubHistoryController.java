package com.malo.coach.calendar;

import java.security.Principal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clubs/me/history")
public class ClubHistoryController {

    private final ClubHistoryService history;

    public ClubHistoryController(
            ClubHistoryService history) {

        this.history = history;
    }

    @GetMapping
    public ClubHistoryService.HistoryResponse getHistory(
            Principal principal) {

        return history.getHistory(principal.getName());
    }

    @GetMapping("/scorers")
    public List<ClubHistoryRepository.TopScorer>
            getHistoricalScorers(Principal principal) {

        return history.getHistoricalScorers(
                principal.getName());
    }
}