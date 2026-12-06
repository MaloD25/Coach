package com.malo.coach.calendar;

import com.malo.coach.club.ClubRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClubHistoryService {

    private final ClubRepository clubs;
    private final ClubHistoryRepository history;
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;
    private final ChampionsLeagueCalendarRepository european;

    public ClubHistoryService(
            ClubRepository clubs,
            ClubHistoryRepository history,
            CareerCalendarRepository calendar,
            CareerSeasonReportRepository reports, ChampionsLeagueCalendarRepository european) {

        this.clubs = clubs;
        this.history = history;
        this.calendar = calendar;
        this.reports = reports;
        this.european = european;
    }

    @Transactional(readOnly = true)
    public HistoryResponse getHistory(String ownerEmail) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        long clubId = club.getId();

        var trophySeasons = findTrophySeasons(clubId);

        return new HistoryResponse(
                history.findHistoryStats(clubId),
                countTrophies(trophySeasons),
                history.findTopScorer(clubId).orElse(null),
                trophySeasons);
    }

    @Transactional(readOnly = true)
    public List<ClubHistoryRepository.TopScorer> getHistoricalScorers(String ownerEmail) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        return history.findHistoricalScorers(club.getId());
    }

    @Transactional(readOnly = true)
    public TrophyCounts findTrophyCounts(long clubId) {

        return countTrophies(findTrophySeasons(clubId));
    }

    @Transactional(readOnly = true)
    public TrophySeasons findTrophySeasons(long clubId) {

        List<TrophySeason> leagueTitles = new ArrayList<>();
        List<TrophySeason> nationalCups = new ArrayList<>();
        List<TrophySeason> europeanTitles = new ArrayList<>();
        List<TrophySeason> europaTitles = new ArrayList<>();

        for (var season : history.findSeasonTeams(clubId)) {

            long seasonId = season.seasonId();
            long teamId = season.teamId();

            var trophySeason = new TrophySeason(
                    seasonId,
                    season.startsOn());

            // Championnat national.

            if (findOfficialLeagueStanding(seasonId)
                    .filter(standing -> standing.position() == 1).isPresent()) {
                leagueTitles.add(trophySeason);
            }

            // Coupe nationale.

            boolean wonCup = reports.findCupWinner(seasonId)
                    .map(winner -> winner.teamId() == teamId)
                    .orElse(false);

            if (wonCup) {
                nationalCups.add(trophySeason);
            }
            if (european.wonTitle(seasonId, teamId, ChampionsLeagueCalendarRepository.CODE)) {
                europeanTitles.add(trophySeason);
            }
            if (european.wonTitle(seasonId, teamId, ChampionsLeagueCalendarRepository.EUROPA)) {
                europaTitles.add(trophySeason);
            }
        }

        return new TrophySeasons(
                List.copyOf(europeanTitles),
                List.copyOf(europaTitles),
                List.copyOf(leagueTitles),
                List.copyOf(nationalCups));
    }

    public Optional<CareerLeagueStanding> findOfficialLeagueStanding(long seasonId) {
        if (!calendar.isSeasonCompleted(seasonId)) {
            return Optional.empty();
        }
        return calendar.findPilotLeagueStandings(seasonId).stream()
                .filter(CareerLeagueStanding::playerControlled)
                .findFirst();
    }

    public Optional<LocalDate> findLatestTrophySeasonBefore(long clubId, LocalDate startsOn) {
        return java.util.stream.Stream.concat(
                calendar.findLatestLeagueTitleBefore(clubId, startsOn).stream(),
                reports.findLatestCupTitleBefore(clubId, startsOn).stream())
                .max(LocalDate::compareTo);
    }

    private TrophyCounts countTrophies(TrophySeasons seasons) {

        return new TrophyCounts(
                seasons.championsLeague().size(),
                seasons.europaLeague().size(),
                seasons.league().size(),
                seasons.nationalCup().size());
    }

    public record TrophySeason(
            long seasonId,
            LocalDate startsOn) {
    }

    public record TrophySeasons(
            List<TrophySeason> championsLeague,
            List<TrophySeason> europaLeague,
            List<TrophySeason> league,
            List<TrophySeason> nationalCup) {
    }

    public record TrophyCounts(
            long championsLeague,
            long europaLeague,
            long league,
            long nationalCup) {
    }

    public record HistoryResponse(
            ClubHistoryRepository.HistoryStats stats,
            TrophyCounts trophies,
            ClubHistoryRepository.TopScorer topScorer,
            TrophySeasons trophySeasons) {
    }
}
