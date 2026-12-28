import { provideHttpClient } from '@angular/common/http';
import {
    HttpTestingController,
    provideHttpClientTesting,
} from '@angular/common/http/testing';
import type { Observable } from 'rxjs';
import { vi } from 'vitest';
import { TestBed } from '@angular/core/testing';

import {
    CareerCalendarApi,
    type CareerNextMatch,
    type CareerSeasonInitialization,
    type CareerSeasonReport,
    type CareerPlayerGoals,
    type NeutralRound,
    matchRoundLabel,
    matchVenueLabel,
} from './career-calendar-api';
import { CurrentClub } from '../club/current-club';
import type { BallonOrView } from './ballon-or';

describe('CareerCalendarApi', () => {
    const baseUrl = '/api/clubs/me/calendar';

    let api: CareerCalendarApi;
    let httpMock: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [provideHttpClient(), provideHttpClientTesting()],
        });

        api = TestBed.inject(CareerCalendarApi);
        httpMock = TestBed.inject(HttpTestingController);
    });

    afterEach(() => {
        httpMock.verify();
    });

    for (const competition of ['champions-league', 'europa-league']) {
        for (const season of [undefined, 42]) {
            it(`distingue l’absence de ${competition} d’une panne (saison ${season ?? 'actuelle'})`, () => {
                const load = (): Observable<unknown> => competition === 'champions-league'
                    ? api.getChampionsLeague(season) : api.getEuropaLeague(season);
                const url = `${baseUrl}/${competition}${season ? '?seasonId=42' : ''}`;
                const next = vi.fn();
                const error = vi.fn();
                load().subscribe({ next, error });
                httpMock.expectOne(url).flush(null, { status: 404, statusText: 'Not Found' });
                expect(next).toHaveBeenCalledWith(null);
                expect(error).not.toHaveBeenCalled();
                load().subscribe({ next, error });
                httpMock.expectOne(url).flush(null, { status: 503, statusText: 'Unavailable' });
                expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 503 }));
                expect(next).toHaveBeenCalledTimes(1);
            });
        }
    }

    it('adresse chaque commande au tour et à la compétition de la saison lue', () => {
        const boundary: NeutralRound = {
            state: 'NEUTRAL_ROUND_READY', date: '2027-05-01', matchId: null, competitionId: 9, round: 5,
        };
        const url = `${baseUrl}/seasons/12/progress`;
        api.getSportingBoundary(12).subscribe(value => expect(value).toEqual(boundary));
        httpMock.expectOne({ method: 'GET', url }).flush(boundary);
        api.advanceNeutralRound(12, boundary).subscribe();
        const command = httpMock.expectOne({ method: 'POST', url: `${url}?competitionId=9&round=5` });
        expect(command.request.body).toEqual({});
        command.flush({ state: 'NEUTRAL_ROUND_PLAYED', date: boundary.date, matchId: null });
    });

    it('distingue la finale historique du même numéro en coupe complète', () => {
        const cup = { competitionCode: 'NATIONAL_CUP', round: 3, playerAtHome: true };
        expect(matchRoundLabel(cup)).toBe('Finale');
        expect(matchVenueLabel(cup)).toBe('À domicile');
        expect(matchRoundLabel({ ...cup, fullNationalCup: true })).toBe('Quart de finale');
        expect(matchVenueLabel({ ...cup, round: 5, fullNationalCup: true })).toBe('Terrain neutre');
    });

    it('récupère le prochain match sans créer de saison', () => {
        const nextMatch: CareerNextMatch = {
            matchId: 1,
            competitionCode: 'PILOT_LEAGUE',
            competitionName: 'Ligue pilote',
            round: 1,
            scheduledOn: '2026-08-15',
            homeTeam: 'Malo FC',
            awayTeam: 'Union Nord',
            playerAtHome: true,
        };

        let result: CareerNextMatch | null | undefined;

        api.getNextMatch().subscribe(match => {
            result = match;
        });

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/next-match`,
        }).flush(nextMatch);

        expect(result).toEqual(nextMatch);
    });

    it('renvoie null quand le club n’a pas encore de saison', () => {
        let result: CareerNextMatch | null | undefined;

        api.getNextMatch().subscribe(match => {
            result = match;
        });

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/next-match`,
        }).flush(null, { status: 204, statusText: 'No Content' });

        expect(result).toBeNull();
    });

    it('prépare le jeton CSRF avant de demander la création de la saison', () => {
        let result: CareerSeasonInitialization | undefined;

        api.initializeSeason().subscribe(season => {
            result = season;
        });

        httpMock.expectNone({ method: 'POST', url: `${baseUrl}/season` });

        httpMock.expectOne({
            method: 'GET',
            url: '/api/auth/csrf',
        }).flush(null);

        const request = httpMock.expectOne({
            method: 'POST',
            url: `${baseUrl}/season`,
        });

        expect(request.request.body).toEqual({});

        request.flush(
            { seasonId: 42, created: true },
            { status: 201, statusText: 'Created' },
        );

        expect(result).toEqual({ seasonId: 42, created: true });
        httpMock.expectOne('/api/clubs/me').flush({ balance: 0 });
    });

    it('récupère le bilan de la saison terminée', () => {
        const report: CareerSeasonReport = {
            seasonId: 42,
            startsOn: '2026-08-15',
            clubName: 'Coach FC',
            clubLeague: {
                position: 1,
                teamId: 10,
                teamName: 'Coach FC',
                playerControlled: true,
                played: 14,
                wins: 12,
                draws: 1,
                losses: 1,
                goalsFor: 35,
                goalsAgainst: 8,
                goalDifference: 27,
                points: 37,
            },
            leagueWinner: 'Coach FC',
            cup: {
                winner: 'Union Nord',
                result: 'DEMI_FINALISTE',
            },
            trophies: ['Ligue pilote'],
        };

        let result: CareerSeasonReport | undefined;

        api.getCurrentSeasonReport().subscribe(value => {
            result = value;
        });

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/season/report`,
        }).flush(report);

        expect(result).toEqual(report);
    });

    it('permet de consulter le bilan d’une ancienne saison', () => {
        let received: CareerSeasonReport | undefined;
        api.getSeasonReport(42).subscribe(report => received = report);

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/seasons/42/report`,
        }).flush({
            seasonId: 42,
            startsOn: '2026-08-15',
        });
        expect(received).toMatchObject({ seasonId: 42, startsOn: '2026-08-15' });
    });

    it('prépare le CSRF avant de demander le résultat officiel du Ballon d’Or pour la saison choisie', () => {
        const url = `${baseUrl}/seasons/42/report/ballon-or`;
        const response: BallonOrView = {
            status: 'NO_ELIGIBLE_CANDIDATE', snapshot: null, historicalWinner: null,
        };
        let result: BallonOrView | undefined;
        api.prepareBallonOr(42).subscribe(value => { result = value; });

        httpMock.expectNone({ method: 'POST', url });
        httpMock.expectOne({ method: 'GET', url: '/api/auth/csrf' }).flush(null);
        const request = httpMock.expectOne({ method: 'POST', url });
        expect(request.request.body).toEqual({});
        request.flush(response);
        expect(result).toEqual(response);
    });

    it('prépare le CSRF avant de commencer la saison suivante', () => {
        let result: CareerSeasonInitialization | undefined;

        api.startNextSeason().subscribe(value => {
            result = value;
        });

        httpMock.expectNone({
            method: 'POST',
            url: `${baseUrl}/season/next`,
        });

        httpMock.expectOne({
            method: 'GET',
            url: '/api/auth/csrf',
        }).flush(null);

        const request = httpMock.expectOne({
            method: 'POST',
            url: `${baseUrl}/season/next`,
        });

        expect(request.request.body).toEqual({});

        request.flush(
            { seasonId: 43, created: true },
            { status: 201, statusText: 'Created' },
        );

        expect(result).toEqual({
            seasonId: 43,
            created: true,
        });
        httpMock.expectOne('/api/clubs/me').flush({ balance: 250 });
        expect(TestBed.inject(CurrentClub).club()?.balance).toBe(250);
    });

    it('recharge le solde une fois après une simulation rapide validée', () => {
        const club = TestBed.inject(CurrentClub);
        club.load().subscribe();
        httpMock.expectOne('/api/clubs/me').flush({ balance: 100 });

        api.playMatch(42).subscribe();
        httpMock.expectOne('/api/auth/csrf').flush(null);
        const match = httpMock.expectOne({ method: 'POST', url: `${baseUrl}/matches/42/play` });
        httpMock.expectNone('/api/clubs/me');
        match.flush({ matchId: 42, homeGoals: 1, awayGoals: 0 });

        expect(club.club()).toBeUndefined();
        club.load().subscribe();
        httpMock.expectOne('/api/clubs/me').flush({ balance: 125 });
        expect(club.club()?.balance).toBe(125);
    });

    it('ne recharge pas le solde lorsque la simulation rapide échoue', () => {
        const club = TestBed.inject(CurrentClub);
        club.load().subscribe();
        httpMock.expectOne('/api/clubs/me').flush({ balance: 100 });
        const failure = vi.fn();
        api.playMatch(42).subscribe({ error: failure });
        httpMock.expectOne('/api/auth/csrf').flush(null);
        httpMock.expectOne({ method: 'POST', url: `${baseUrl}/matches/42/play` })
            .flush(null, { status: 409, statusText: 'Conflict' });
        httpMock.expectNone('/api/clubs/me');
        expect(failure).toHaveBeenCalledWith(expect.objectContaining({ status: 409 }));
        expect(club.club()?.balance).toBe(100);
    });

    it('récupère les meilleurs buteurs de la saison actuelle', () => {
        const scorers: CareerPlayerGoals[] = [
            {
                playerId: 15,
                playerName: 'Attaquant test',
                goals: 8,
            },
            {
                playerId: 28,
                playerName: 'Milieu test',
                goals: 3,
            },
        ];

        let result: CareerPlayerGoals[] | undefined;

        api.getCurrentSeasonScorers().subscribe(value => {
            result = value;
        });

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/season/scorers`,
        }).flush(scorers);

        expect(result).toEqual(scorers);
    });

    it('récupère les buteurs d’une ancienne saison', () => {
        let result: CareerPlayerGoals[] | undefined;

        api.getSeasonScorers(42).subscribe(value => {
            result = value;
        });

        httpMock.expectOne({
            method: 'GET',
            url: `${baseUrl}/seasons/42/scorers`,
        }).flush([
            {
                playerId: 15,
                playerName: 'Attaquant test',
                goals: 12,
            },
        ]);

        expect(result).toEqual([
            {
                playerId: 15,
                playerName: 'Attaquant test',
                goals: 12,
            },
        ]);
    });

});
