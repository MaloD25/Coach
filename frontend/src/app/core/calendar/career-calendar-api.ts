import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { switchMap } from 'rxjs';

import { Auth } from '../auth/auth';

export interface CareerNextMatch {
    readonly matchId: number;
    readonly competitionCode: string;
    readonly competitionName: string;
    readonly round: number;
    readonly scheduledOn: string;
    readonly homeTeam: string;
    readonly awayTeam: string;
    readonly playerAtHome: boolean;
}

export interface CareerSeasonInitialization {
    readonly seasonId: number;
    readonly created: boolean;
}

@Injectable({ providedIn: 'root' })
export class CareerCalendarApi {
    private readonly http = inject(HttpClient);
    private readonly auth = inject(Auth);
    private readonly baseUrl = '/api/clubs/me/calendar';

    getNextMatch() {
        return this.http.get<CareerNextMatch | null>(`${this.baseUrl}/next-match`);
    }

    getMatches(month: string) {
        return this.http.get<CareerNextMatch[]>(`${this.baseUrl}/matches`, {
            params: { month },
        });
    }

    initializeSeason() {
        return this.auth.initializeCsrf().pipe(
            switchMap(() =>
                this.http.post<CareerSeasonInitialization>(`${this.baseUrl}/season`, {}),
            ),
        );
    }
}