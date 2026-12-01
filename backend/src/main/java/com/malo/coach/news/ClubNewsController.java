package com.malo.coach.news;

import java.security.Principal;
import java.util.List;

import com.malo.coach.club.ClubRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ClubNewsController {

    private final ClubRepository clubs;
    private final ClubNewsRepository news;

    public ClubNewsController(ClubRepository clubs, ClubNewsRepository news) {
        this.clubs = clubs;
        this.news = news;
    }

    @GetMapping("/api/clubs/me/news")
    public List<ClubNewsRepository.Article> getNews(
            Principal principal,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") long offset) {
        if (limit < 1 || limit > 100 || offset < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pagination invalide.");
        }
        var club = clubs.findByOwner_Email(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable."));
        return news.findPage(club.getId(), limit, offset);
    }
}
