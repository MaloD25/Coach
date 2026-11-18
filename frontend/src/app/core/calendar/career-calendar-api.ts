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

export interface CareerCalendarMatch extends CareerNextMatch {
    readonly homeGoals: number | null;
    readonly awayGoals: number | null;
}

export interface CareerSeasonInitialization {
    readonly seasonId: number;
    readonly created: boolean;
}

export interface CareerMatchResult {
    readonly matchId: number;
    readonly round: number;
    readonly homeGoals: number;
    readonly awayGoals: number;
}

export interface CareerLeagueStanding {
    readonly position: number;
    readonly teamId: number;
    readonly teamName: string;
    readonly playerControlled: boolean;
    readonly played: number;
    readonly wins: number;
    readonly draws: number;
    readonly losses: number;
    readonly goalsFor: number;
    readonly goalsAgainst: number;
    readonly goalDifference: number;
    readonly points: number;
}

export interface CareerSeasonOverview {
    readonly startsOn: string;
    readonly nextMatch: CareerNextMatch | null;
}

@Injectable({ providedIn: 'root' })
export class CareerCalendarApi {
    private readonly http = inject(HttpClient);
    private readonly auth = inject(Auth);
    private readonly baseUrl = '/api/clubs/me/calendar';

    getSeasonOverview() {
        return this.http.get<CareerSeasonOverview | null>(`${this.baseUrl}/season`);
    }

    getNextMatch() {
        return this.http.get<CareerNextMatch | null>(`${this.baseUrl}/next-match`);
    }

    getMatches(month: string) {
        return this.http.get<CareerCalendarMatch[]>(`${this.baseUrl}/matches`, {
            params: { month },
        });
    }

    getStandings() {
        return this.http.get<CareerLeagueStanding[]>(`${this.baseUrl}/standings`);
    }

    initializeSeason() {
        return this.auth.initializeCsrf().pipe(
            switchMap(() =>
                this.http.post<CareerSeasonInitialization>(`${this.baseUrl}/season`, {}),
            ),
        );
    }

    playMatch(matchId: number) {
        return this.auth.initializeCsrf().pipe(
            switchMap(() =>
                this.http.post<CareerMatchResult>(
                    `${this.baseUrl}/matches/${matchId}/play`,
                    {},
                ),
            ),
        );
    }
}