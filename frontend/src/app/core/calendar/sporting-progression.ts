import { defer, EMPTY, expand, switchMap, throwError } from 'rxjs';
import type { CareerCalendarApi, SportingBoundary } from './career-calendar-api';

// Cinq tours nationaux, treize journées/tours de C1 et sept tours de C3.
const MAX_NEUTRAL_ROUNDS = 25;

export function continueSportingSeason(
    api: Pick<CareerCalendarApi, 'advanceNeutralRound' | 'getSportingBoundary' | 'initializeSportingCommand'>,
    seasonId: number,
) {
    return defer(() => {
        const attempted = new Set<string>();
        return api.initializeSportingCommand().pipe(
            switchMap(() => api.getSportingBoundary(seasonId)),
            expand((boundary: SportingBoundary) => {
                if (boundary.state !== 'NEUTRAL_ROUND_READY') return EMPTY;
                const key = `${boundary.competitionId}/${boundary.round}`;
                if (attempted.has(key) || attempted.size >= MAX_NEUTRAL_ROUNDS) {
                    return throwError(() => new Error('La progression sportive est bloquée.'));
                }
                attempted.add(key);
                return api.advanceNeutralRound(seasonId, boundary).pipe(
                    switchMap(() => api.getSportingBoundary(seasonId)),
                );
            }, 1),
        );
    });
}
