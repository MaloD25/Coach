package com.malo.coach.calendar;

import java.security.Principal;
import java.util.List;

import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.TacticCode;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/clubs/me/calendar/matches")
public class LiveMatchSessionController {

    private final LiveMatchSessionService sessions;
    private final PostMatchSportingProgress postMatchProgress;

    public LiveMatchSessionController(LiveMatchSessionService sessions, PostMatchSportingProgress postMatchProgress) {
        this.sessions = sessions;
        this.postMatchProgress = postMatchProgress;
    }

    @PostMapping("/{matchId}/live")
    public KickoffResponse start(
            @PathVariable("matchId") long matchId, Principal principal) {
        try {
            var kickoff = sessions.start(principal.getName(), matchId);
            return new KickoffResponse(kickoff.fixture(), TeamResponse.from(kickoff.home()),
                    TeamResponse.from(kickoff.away()), kickoff.minute(), kickoff.homeGoals(), kickoff.awayGoals(),
                    kickoff.tacticCode(), kickoff.endMinute());
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    public record KickoffResponse(CareerMatch fixture, TeamResponse home, TeamResponse away,
            int minute, int homeGoals, int awayGoals, TacticCode tacticCode, Integer endMinute) {}

    public record TeamResponse(List<SquadPlayerResponse> squad, List<Long> starterIds) {
        private static TeamResponse from(LiveMatchSessionService.Team team) {
            return new TeamResponse(team.squad(), team.starterIds());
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

    @PostMapping("/{matchId}/live/shootout/kicks")
    public LiveMatchSessionService.LiveProgress playKick(@PathVariable("matchId") long matchId,
            @RequestBody KickRequest request, Principal principal) {
        var index = request.expectedKickIndex();
        if (index == null || !index.isIntegralNumber() || !index.canConvertToInt() || index.intValue() < 0
                || request.direction() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "L’index et la direction du tir sont obligatoires.");
        }
        var direction = InteractiveShootout.parseDirection(request.direction())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Direction de tir inconnue."));
        try {
            return sessions.playKick(principal.getName(), matchId, index.intValue(), direction);
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException
                | LiveMatchSessionService.SessionNotStartedException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }

    public record KickRequest(JsonNode expectedKickIndex, String direction) {}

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
            var result = sessions.finish(principal.getName(), matchId);
            postMatchProgress.advance(principal.getName(), matchId);
            return result;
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
