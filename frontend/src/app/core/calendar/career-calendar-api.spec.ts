import { provideHttpClient } from '@angular/common/http';
import {
    HttpTestingController,
    provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import {
    CareerCalendarApi,
    type CareerNextMatch,
    type CareerSeasonInitialization,
} from './career-calendar-api';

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
    });
});