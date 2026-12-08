import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import type { CareerCalendarApi, NeutralRound, SportingBoundary } from './career-calendar-api';
import { continueSportingSeason } from './sporting-progression';

describe('continueSportingSeason', () => {
    const round: NeutralRound = {
        state: 'NEUTRAL_ROUND_READY', date: '2027-05-01', matchId: null, competitionId: 2, round: 4,
    };
    const finished: SportingBoundary = {
        state: 'FINISHED', date: null, matchId: null, competitionId: null, round: null,
    };
    const match: SportingBoundary = { ...round, state: 'PLAYER_MATCH_READY', matchId: 73 };
    const played = { state: 'NEUTRAL_ROUND_PLAYED', date: round.date, matchId: null } as const;

    function setup() {
        return {
            initializeSportingCommand: vi.fn<CareerCalendarApi['initializeSportingCommand']>().mockReturnValue(of(undefined)),
            getSportingBoundary: vi.fn<CareerCalendarApi['getSportingBoundary']>(),
            advanceNeutralRound: vi.fn<CareerCalendarApi['advanceNeutralRound']>().mockReturnValue(of(played)),
        };
    }

    it.each([finished, match])('règle les tours en séquence puis termine sur $state', end => {
        const api = setup();
        const next = { ...round, round: 5 };
        api.getSportingBoundary.mockReturnValueOnce(of(round)).mockReturnValueOnce(of(next)).mockReturnValueOnce(of(end));
        const states: SportingBoundary[] = [];

        continueSportingSeason(api, 7).subscribe(state => states.push(state));

        expect(states).toEqual([round, next, end]);
        expect(api.initializeSportingCommand).toHaveBeenCalledTimes(1);
        expect(api.advanceNeutralRound.mock.calls).toEqual([[7, round], [7, next]]);
    });

    it('détecte une échéance répétée avant toute seconde écriture', () => {
        const api = setup();
        api.getSportingBoundary.mockReturnValue(of(round));
        const error = vi.fn();
        continueSportingSeason(api, 7).subscribe({ error });
        expect(error).toHaveBeenCalledTimes(1);
        expect(api.advanceNeutralRound).toHaveBeenCalledTimes(1);
    });

    it('arrête sur un conflit et relit le serveur lors d’une reprise explicite', () => {
        const api = setup();
        api.getSportingBoundary.mockReturnValueOnce(of(round)).mockReturnValueOnce(of(finished));
        api.advanceNeutralRound.mockReturnValueOnce(throwError(() => ({ status: 409 })));
        const error = vi.fn();
        continueSportingSeason(api, 7).subscribe({ error });
        expect(error).toHaveBeenCalledWith({ status: 409 });
        expect(api.getSportingBoundary).toHaveBeenCalledTimes(1);

        continueSportingSeason(api, 7).subscribe();
        expect(api.getSportingBoundary).toHaveBeenCalledTimes(2);
        expect(api.advanceNeutralRound).toHaveBeenCalledTimes(1);
    });

    it('ne lance aucune autre requête après désabonnement', () => {
        const api = setup();
        const response = new Subject<typeof played>();
        api.getSportingBoundary.mockReturnValue(of(round));
        api.advanceNeutralRound.mockReturnValue(response);
        const subscription = continueSportingSeason(api, 7).subscribe();
        subscription.unsubscribe();
        response.next(played);
        expect(api.getSportingBoundary).toHaveBeenCalledTimes(1);
    });
});
