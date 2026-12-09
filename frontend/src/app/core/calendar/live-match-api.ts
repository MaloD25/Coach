import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { switchMap, tap, type Observable } from 'rxjs';

import { Auth } from '../auth/auth';
import type { SquadPlayerResponse, TacticCode } from '../club/club-api';
import { CurrentClub } from '../club/current-club';
import type { CareerCalendarMatch, CareerMatchResult } from './career-calendar-api';

export interface LiveMatchTeam {
    readonly squad: readonly SquadPlayerResponse[];
    readonly starterIds: readonly number[];
}

export interface LiveMatchKickoff {
    readonly fixture: CareerCalendarMatch;
    readonly home: LiveMatchTeam;
    readonly away: LiveMatchTeam;
    readonly minute: number;
    readonly homeGoals: number;
    readonly awayGoals: number;
    readonly tacticCode?: TacticCode;
    readonly endMinute?: number;
}

export interface LiveMatchLineup {
    readonly starterIds: readonly number[];
    readonly benchIds: readonly number[];
    readonly substitutionsRemaining: number;
    readonly goalkeeperId?: number;
}

export interface LiveMatchEvent {
    readonly minute: number;
    readonly side: 'HOME' | 'AWAY';
    readonly type:
    | 'GOAL'
    | 'SAVE'
    | 'SHOT'
    | 'SUBSTITUTION'
    | 'YELLOW_CARD'
    | 'SECOND_YELLOW_CARD'
    | 'RED_CARD';
    readonly playerId: number;
    readonly incomingPlayerId: number | null;
}

export interface LiveMatchProgress {
    readonly minute: number;
    readonly endMinute?: number;
    readonly homeGoals: number;
    readonly awayGoals: number;
    readonly finished: boolean;
    readonly events: readonly LiveMatchEvent[];
    readonly homeLineup: LiveMatchLineup;
    readonly awayLineup: LiveMatchLineup;
    readonly phase?: 'PLAYING' | 'SHOOTOUT' | 'READY_TO_FINISH' | 'OFFICIAL';
    readonly shootout?: LiveShootout | null;
}

export type KickDirection = 'TOP_LEFT' | 'TOP_RIGHT' | 'BOTTOM_LEFT' | 'BOTTOM_RIGHT' | 'CENTER';
export type KickOutcome = 'GOAL' | 'SAVED' | 'MISS';

interface ShootoutTurn {
    readonly index: number;
    readonly side: LiveMatchEvent['side'];
    readonly takerId: number;
    readonly goalkeeperId: number;
}

export interface ShootoutKick extends ShootoutTurn {
    readonly shot: KickDirection;
    readonly dive: KickDirection;
    readonly outcome: KickOutcome;
}

export interface LiveShootout {
    readonly home: number;
    readonly away: number;
    readonly kicks: readonly ShootoutKick[];
    readonly nextKick: (ShootoutTurn & { readonly choice: 'SHOT' | 'DIVE' }) | null;
}

export interface LiveMatchSubstitution {
    readonly expectedMinute: number;
    readonly outgoingPlayerId: number;
    readonly incomingPlayerId: number;
}

@Injectable({ providedIn: 'root' })
export class LiveMatchApi {
    private readonly http = inject(HttpClient);
    private readonly auth = inject(Auth);
    private readonly currentClub = inject(CurrentClub);
    private readonly baseUrl = '/api/clubs/me/calendar/matches';

    start(matchId: number): Observable<LiveMatchKickoff> {
        return this.auth.initializeCsrf().pipe(
            switchMap(() => this.http.post<LiveMatchKickoff>(this.url(matchId), null)),
        );
    }

    getProgress(matchId: number): Observable<LiveMatchProgress> {
        return this.http.get<LiveMatchProgress>(`${this.url(matchId)}/progress`);
    }

    advance(matchId: number, targetMinute: number): Observable<LiveMatchProgress> {
        return this.http.post<LiveMatchProgress>(
            `${this.url(matchId)}/advance`,
            { targetMinute },
        );
    }

    substitute(matchId: number, change: LiveMatchSubstitution): Observable<LiveMatchProgress> {
        return this.http.post<LiveMatchProgress>(`${this.url(matchId)}/substitutions`, change);
    }

    playKick(matchId: number, expectedKickIndex: number, direction: KickDirection): Observable<LiveMatchProgress> {
        return this.http.post<LiveMatchProgress>(`${this.url(matchId)}/shootout/kicks`, { expectedKickIndex, direction });
    }

    finish(matchId: number): Observable<CareerMatchResult> {
        return this.http.post<CareerMatchResult>(`${this.url(matchId)}/finish`, null).pipe(
            tap(() => this.currentClub.refresh()),
        );
    }

    private url(matchId: number): string {
        return `${this.baseUrl}/${matchId}/live`;
    }
}
