
package com.malo.coach.calendar;

import com.malo.coach.club.ClubRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CareerSeasonReportService {

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;
    private final BallonOrSnapshotRepository snapshots;
    private final BallonOrCompetitionPaths competitionPaths;

    public CareerSeasonReportService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            CareerSeasonReportRepository reports, BallonOrSnapshotRepository snapshots,
            BallonOrCompetitionPaths competitionPaths) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.reports = reports;
        this.snapshots = snapshots;
        this.competitionPaths = competitionPaths;
    }

    @Transactional(readOnly = true)
    public Report getCurrentReport(String ownerEmail) {
        return createReport(ownerEmail, null);
    }

    @Transactional(readOnly = true)
    public Report getReport(String ownerEmail, long seasonId) {
        return createReport(ownerEmail, seasonId);
    }

    private Report createReport(
            String ownerEmail,
            Long requestedSeasonId) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        var season = (
                requestedSeasonId == null
                        ? calendar.findLatestSeason(club.getId())
                        : calendar.findSeasonForClub(
                                club.getId(),
                                requestedSeasonId)
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Saison introuvable pour ce club."));

        long seasonId = season.id();

        if (!calendar.isSeasonCompleted(seasonId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La saison n'est pas encore terminée.");
        }

        // Classement final de championnat.
        List<CareerLeagueStanding> standings =
                calendar.findPilotLeagueStandings(seasonId);

        if (standings.isEmpty()) {
            throw new IllegalStateException(
                    "Classement de championnat introuvable.");
        }

        CareerLeagueStanding clubStanding = standings.stream()
                .filter(CareerLeagueStanding::playerControlled)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Le club du joueur est absent du classement."));

        CareerLeagueStanding champion = standings.getFirst();

        // Résultats de la coupe nationale.
        var cupWinner = reports.findCupWinner(seasonId)
                .orElseThrow(() -> new IllegalStateException(
                        "Résultat de la finale de coupe introuvable."));

        int lastCupRound = reports.findPlayerLastCupRound(
                seasonId);

        boolean wonCup =
                cupWinner.teamId() == clubStanding.teamId();

        var cupFormat = NationalCupFormat.forTeams(reports.findCupTeamCount(seasonId));
        String cupResult = lastCupRound == 0 ? "NON_QUALIFIE" : switch (cupFormat.phase(lastCupRound)) {
            case PRELIMINARY -> "TOUR_PRELIMINAIRE";
            case ROUND_OF_16 -> "HUITIEME_DE_FINALISTE";
            case QUARTER_FINAL -> "QUART_DE_FINALISTE";
            case SEMI_FINAL -> "DEMI_FINALISTE";
            case FINAL -> wonCup ? "VAINQUEUR" : "FINALISTE";
        };

        // Palmarès du club.
        List<String> trophies = new ArrayList<>();

        if (clubStanding.position() == 1) {
            trophies.add("Ligue pilote");
        }

        if (wonCup) {
            trophies.add("Coupe nationale");
        }

        return new Report(
                seasonId,
                season.startsOn(),
                clubStanding.teamName(),
                clubStanding,
                champion.teamName(),
                new CupReport(
                        cupWinner.teamName(),
                        cupResult, cupWinner.clubLogoId()),
                List.copyOf(trophies),
                champion.clubLogoId(),
                competitionPaths.read(club.getId(), seasonId, snapshots.find(club.getId(), seasonId),
                        standings, java.util.Optional.of(cupWinner)));
    }

    public record CupReport(
            String winner,
            String result,
            Long winnerClubLogoId) {
    }

    public record Report(
            long seasonId,
            LocalDate startsOn,
            String clubName,
            CareerLeagueStanding clubLeague,
            String leagueWinner,
            CupReport cup,
            List<String> trophies,
            Long leagueWinnerClubLogoId,
            BallonOrCompetitionPaths.View ballonOr) {
    }
}
