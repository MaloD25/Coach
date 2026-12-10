import type { StoredClubPalette } from '../../shared/kit/club-palette';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, of, switchMap, tap, throwError } from 'rxjs';
import {
    europeanRoundLabel,
    isEuropeanCompetition,
    type ChampionsLeagueView,
    type EuropaLeagueView,
} from './champions-league'; import { CurrentClub } from '../club/current-club';

import { Auth } from '../auth/auth';
import type { BallonOrView } from './ballon-or';

export type ScorersCompetitionCode = 'PILOT_LEAGUE' | 'NATIONAL_CUP' | 'CHAMPIONS_LEAGUE' | 'EUROPA_LEAGUE';

export interface CompetitionScorers {
    readonly seasonId: number;
    readonly competitionCode: ScorersCompetitionCode;
    readonly playedMatches: number;
    readonly fullyCoveredMatches: number;
    readonly complete: boolean;
    readonly scorers: readonly CompetitionScorer[];
}

export interface CompetitionScorer {
    readonly position: number;
    readonly playerNumber: number;
    readonly playerName: string;
    readonly catalogPlayerId: number | null;
    readonly teamId: number;
    readonly teamName: string;
    readonly goals: number;
    readonly appearances: number;
    readonly clubLogoId: number | null;
    readonly customClubLogoId: string | null;
    readonly customClubLogoPalette?: StoredClubPalette | null;
}

export interface CareerNextMatch {
    readonly matchId: number;
    readonly competitionCode: string;
    readonly competitionName: string;
    readonly round: number;
    readonly scheduledOn: string;
    readonly homeTeam: string;
    readonly awayTeam: string;
    readonly playerAtHome: boolean;
    readonly playerAtAway?: boolean;
    readonly fullNationalCup?: boolean;
    readonly homeClubLogoId?: number | null;
    readonly awayClubLogoId?: number | null;
}

export interface CareerCalendarMatch extends CareerNextMatch {
    readonly homeGoals: number | null;
    readonly awayGoals: number | null;
    readonly homePenalties?: number | null;
    readonly awayPenalties?: number | null;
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
    readonly homePenalties?: number | null;
    readonly awayPenalties?: number | null;
    readonly homeClubLogoId?: number | null;
    readonly awayClubLogoId?: number | null;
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
    readonly clubLogoId?: number | null;
}

export interface CareerSeasonOverview {
    readonly seasonId: number;
    readonly sportingFormat: SportingSeasonFormat;
    readonly startsOn: string;
    readonly nextMatch: CareerNextMatch | null;
    readonly completed: boolean;
    readonly playerMatchScheduled?: boolean;
}

export type SportingSeasonFormat = 'LEGACY' | 'FULL_18' | 'FULL_20';

export type NeutralRound = {
    readonly state: 'NEUTRAL_ROUND_READY';
    readonly date: string;
    readonly matchId: null;
    readonly competitionId: number;
    readonly round: number;
};

export type SportingBoundary = NeutralRound
    | { readonly state: 'PLAYER_MATCH_READY'; readonly date: string; readonly matchId: number;
        readonly competitionId: number; readonly round: number }
    | { readonly state: 'FINISHED'; readonly date: null; readonly matchId: null;
        readonly competitionId: null; readonly round: null };

type SportingAdvance = Pick<SportingBoundary, 'date' | 'matchId'> & {
    readonly state: 'NEUTRAL_ROUND_PLAYED' | 'PLAYER_MATCH_READY' | 'FINISHED';
};

export interface CareerSeasonCupReport {
    readonly winner: string;
    readonly winnerClubLogoId?: number | null;
    readonly result:
    | 'VAINQUEUR'
    | 'FINALISTE'
    | 'DEMI_FINALISTE'
    | 'QUART_DE_FINALISTE'
    | 'HUITIEME_DE_FINALISTE'
    | 'TOUR_PRELIMINAIRE'
    | 'NON_QUALIFIE';
}

export interface CareerSeasonReport {
    readonly ballonOr?: BallonOrView;
    readonly seasonId: number;
    readonly startsOn: string;
    readonly clubName: string;
    readonly clubLeague: CareerLeagueStanding;
    readonly leagueWinner: string;
    readonly leagueWinnerClubLogoId?: number | null;
    readonly cup: CareerSeasonCupReport | null;
    readonly trophies: string[];
}

export interface CareerPlayerGoals {
    readonly playerId: number;
    readonly playerName: string;
    readonly goals: number;
}

export function matchRoundLabel(
    match: Pick<CareerNextMatch, 'competitionCode' | 'round' | 'fullNationalCup'>,
    compact = false,
): string {
    if (match.competitionCode === 'NATIONAL_CUP') {
        const round = match.fullNationalCup ? match.round - 2 : match.round;
        switch (round) {
            case -1: return compact ? 'Préliminaire' : 'Tour préliminaire';
            case 0: return compact ? 'Huitième' : 'Huitième de finale';
            case 1: return compact ? 'Quart' : 'Quart de finale';
            case 2: return compact ? 'Demie' : 'Demi-finale';
            case 3: return 'Finale';
            default: return 'Coupe';
        }
    }

    if (isEuropeanCompetition(match.competitionCode)) {
        const label = europeanRoundLabel(match.round);
        if (label) return label;
    }

    return compact ? `J${match.round}` : `Journée ${match.round}`;
}

export function matchVenueLabel(
    match: Pick<
        CareerNextMatch,
        'competitionCode' | 'round' | 'playerAtHome' | 'fullNationalCup'
    >
): string {
    if (
        (isEuropeanCompetition(match.competitionCode) && match.round === 13)
        || isFullNationalCupFinal(match)
    ) {
        return 'Terrain neutre';
    }

    return match.playerAtHome
        ? 'À domicile'
        : 'À l’extérieur';
}

export function cupOutcomeLabel(
    match: CareerNextMatch,
    score: Pick<CareerCalendarMatch, 'homeGoals' | 'awayGoals' | 'homePenalties' | 'awayPenalties'>,
): string {
    if (match.competitionCode !== 'NATIONAL_CUP') return '';

    const winner = cupWinnerSide(score);
    if (winner == null) return '';

    const won = winner === (match.playerAtHome ? 'home' : 'away');

    if ((match.round === 3 && !match.fullNationalCup) || isFullNationalCupFinal(match)) {
        return won ? 'Vainqueur de la Coupe' : 'Finaliste';
    }

    return won ? 'Qualifié' : 'Éliminé';
}

export function isFullNationalCupFinal(
    match: Pick<CareerNextMatch, 'competitionCode' | 'round' | 'fullNationalCup'>,
): boolean {
    return match.competitionCode === 'NATIONAL_CUP' && match.fullNationalCup === true && match.round === 5;
}

export function cupWinnerSide(
    score: Pick<CareerCalendarMatch, 'homeGoals' | 'awayGoals' | 'homePenalties' | 'awayPenalties'>,
): 'home' | 'away' | null {
    const { homeGoals, awayGoals, homePenalties, awayPenalties } = score;
    if (homeGoals == null || awayGoals == null) return null;

    let difference = homeGoals - awayGoals;

    if (difference === 0) {
        if (homePenalties == null || awayPenalties == null) return null;
        difference = homePenalties - awayPenalties;
        if (difference === 0) return null;
    }

    return difference > 0 ? 'home' : 'away';
}

@Injectable({ providedIn: 'root' })
export class CareerCalendarApi {
    private readonly http = inject(HttpClient);
    private readonly auth = inject(Auth);
    private readonly currentClub = inject(CurrentClub);
    private readonly baseUrl = '/api/clubs/me/calendar';

    getCompetitionScorers(code: ScorersCompetitionCode, seasonId?: number) {
        const season = seasonId === undefined ? 'season' : `seasons/${seasonId}`;
        return this.http.get<CompetitionScorers>(`${this.baseUrl}/${season}/competitions/${code}/scorers`);
    }

    getSeasonOverview() {
        return this.http.get<CareerSeasonOverview | null>(`${this.baseUrl}/season`);
    }

    getSportingBoundary(seasonId: number) {
        return this.http.get<SportingBoundary>(`${this.baseUrl}/seasons/${seasonId}/progress`);
    }

    initializeSportingCommand() {
        return this.auth.initializeCsrf();
    }

    advanceNeutralRound(seasonId: number, boundary: NeutralRound) {
        const params = { competitionId: boundary.competitionId, round: boundary.round };
        return this.http.post<SportingAdvance>(`${this.baseUrl}/seasons/${seasonId}/progress`, {}, { params });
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

    getLeagueMatches() {
        return this.http.get<CareerCalendarMatch[]>(`${this.baseUrl}/league-matches`);
    }

    getNationalCup() {
        return this.http.get<CareerCalendarMatch[]>(`${this.baseUrl}/national-cup`);
    }

    getFeatures() {
        return this.http.get<{
            readonly championsLeagueEnabled: boolean;
            readonly europaLeagueEnabled: boolean;
        }>(`${this.baseUrl}/features`);
    }

    getChampionsLeague(seasonId?: number) {
        return this.http.get<ChampionsLeagueView>(`${this.baseUrl}/champions-league`, {
            params: seasonId == null ? {} : { seasonId },
        }).pipe(catchError((error: HttpErrorResponse) =>
            error.status === 404 ? of(null) : throwError(() => error)));
    }

    getEuropaLeague(seasonId?: number) {
        return this.http.get<EuropaLeagueView>(
            `${this.baseUrl}/europa-league`,
            {
                params: seasonId == null
                    ? {}
                    : { seasonId },
            }
        ).pipe(
            catchError((error: HttpErrorResponse) =>
                error.status === 404
                    ? of(null)
                    : throwError(() => error)
            )
        );
    }

    initializeSeason() {
        return this.auth.initializeCsrf().pipe(
            switchMap(() =>
                this.http.post<CareerSeasonInitialization>(`${this.baseUrl}/season`, {}),
            ),
            tap(() => this.currentClub.refresh()),
        );
    }


    getCurrentSeasonReport() {
        return this.http.get<CareerSeasonReport>(
            `${this.baseUrl}/season/report`,
        );
    }

    getSeasonReport(seasonId: number) {
        return this.http.get<CareerSeasonReport>(
            `${this.baseUrl}/seasons/${seasonId}/report`,
        );
    }

    prepareBallonOr(seasonId: number) {
        return this.auth.initializeCsrf().pipe(
            switchMap(() => this.http.post<BallonOrView>(
                `${this.baseUrl}/seasons/${seasonId}/report/ballon-or`,
                {},
            )),
        );
    }

    getCurrentSeasonScorers() {
        return this.http.get<CareerPlayerGoals[]>(
            `${this.baseUrl}/season/scorers`,
        );
    }

    getSeasonScorers(seasonId: number) {
        return this.http.get<CareerPlayerGoals[]>(
            `${this.baseUrl}/seasons/${seasonId}/scorers`,
        );
    }


    startNextSeason() {
        return this.auth.initializeCsrf().pipe(
            switchMap(() =>
                this.http.post<CareerSeasonInitialization>(
                    `${this.baseUrl}/season/next`,
                    {},
                ),
            ),
            tap(() => this.currentClub.refresh()),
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
            tap(() => this.currentClub.refresh()),
        );
    }
}
