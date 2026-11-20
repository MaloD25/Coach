package com.malo.coach.calendar;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;

@RestController
@RequestMapping("/api/clubs/me/calendar/matches")
public class LiveMatchSessionController {

    private final LiveMatchSessionService sessions;

    public LiveMatchSessionController(LiveMatchSessionService sessions) {
        this.sessions = sessions;
    }

    @PostMapping("/{matchId}/live")
    public LiveMatchSessionService.Kickoff start(
            @PathVariable("matchId") long matchId, Principal principal) {
        try {
            return sessions.start(principal.getName(), matchId);
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    @PostMapping("/{matchId}/live/advance")
    public LiveMatchSessionService.LiveProgress advance(
            @PathVariable("matchId") long matchId,
            @RequestBody AdvanceRequest request,
            Principal principal) {
        try {
            return sessions.advance(principal.getName(), matchId, request.targetMinute());
        } catch (LiveMatchSessionService.InvalidTargetMinuteException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException
                | LiveMatchSessionService.SessionNotStartedException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    public record AdvanceRequest(int targetMinute) {
    }

    @PostMapping("/{matchId}/live/substitutions")
    public LiveMatchSessionService.LiveProgress substitute(
            @PathVariable("matchId") long matchId,
            @RequestBody SubstitutionRequest request,
            Principal principal) {
        if (request.expectedMinute() == null || request.outgoingPlayerId() == null
                || request.incomingPlayerId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "La minute et les deux joueurs sont obligatoires.");
        }

        try {
            return sessions.substitute(
                    principal.getName(),
                    matchId,
                    request.expectedMinute(),
                    request.outgoingPlayerId(),
                    request.incomingPlayerId());
        } catch (LiveMatchSessionService.InvalidSubstitutionException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException
                | LiveMatchSessionService.SessionNotStartedException
                | LiveMatchSessionService.SubstitutionConflictException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    public record SubstitutionRequest(
            Integer expectedMinute, Long outgoingPlayerId, Long incomingPlayerId) {
    }

    @PostMapping("/{matchId}/live/finish")
    public CareerMatchSimulationService.MatchResult finish(
            @PathVariable("matchId") long matchId, Principal principal) {
        try {
            return sessions.finish(principal.getName(), matchId);
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException
                | LiveMatchSessionService.SessionNotStartedException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    @GetMapping("/{matchId}/live/progress")
    public LiveMatchSessionService.LiveProgress getProgress(
            @PathVariable("matchId") long matchId, Principal principal) {
        try {
            return sessions.getProgress(principal.getName(), matchId);
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (LiveMatchSessionService.SessionNotStartedException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }
}