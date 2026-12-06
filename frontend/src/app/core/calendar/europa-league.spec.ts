import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
    HttpTestingController,
    provideHttpClientTesting,
} from '@angular/common/http/testing';

import {
    CareerCalendarApi,
    matchRoundLabel,
    matchVenueLabel,
} from './career-calendar-api';

import {
    CHAMPIONS_LEAGUE,
    EUROPA_LEAGUE,
    isEuropeanCompetition,
} from './champions-league';

import { Auth } from '../auth/auth';
import { CurrentClub } from '../club/current-club';

describe('Europa League', () => {

    it('reconnaît les deux compétitions européennes', () => {
        expect(isEuropeanCompetition(CHAMPIONS_LEAGUE))
            .toBe(true);

        expect(isEuropeanCompetition(EUROPA_LEAGUE))
            .toBe(true);

        expect(isEuropeanCompetition('NATIONAL_CUP'))
            .toBe(false);

        expect(isEuropeanCompetition('PILOT_LEAGUE'))
            .toBe(false);
    });

    it.each([
        [7, 'Huitièmes de finale · Aller'],
        [8, 'Huitièmes de finale · Retour'],
        [9, 'Quarts de finale · Aller'],
        [10, 'Quarts de finale · Retour'],
        [11, 'Demi-finales · Aller'],
        [12, 'Demi-finales · Retour'],
        [13, 'Finale'],
    ])('affiche correctement le tour %i', (round, label) => {
        expect(matchRoundLabel({
            competitionCode: EUROPA_LEAGUE,
            round,
        })).toBe(label);
    });

    it('affiche la finale sur terrain neutre', () => {
        expect(matchVenueLabel({
            competitionCode: EUROPA_LEAGUE,
            round: 13,
            playerAtHome: true,
        })).toBe('Terrain neutre');
    });

    it('conserve le domicile pour les huitièmes', () => {
        expect(matchVenueLabel({
            competitionCode: EUROPA_LEAGUE,
            round: 7,
            playerAtHome: true,
        })).toBe('À domicile');
    });

    it('conserve le déplacement pour les demi-finales', () => {
        expect(matchVenueLabel({
            competitionCode: EUROPA_LEAGUE,
            round: 12,
            playerAtHome: false,
        })).toBe('À l’extérieur');
    });
});

describe('Europa League API', () => {
    let api: CareerCalendarApi;
    let httpMock: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [
                provideHttpClient(),
                provideHttpClientTesting(),
                { provide: Auth, useValue: {} },
                { provide: CurrentClub, useValue: {} },
            ],
        });

        api = TestBed.inject(CareerCalendarApi);
        httpMock = TestBed.inject(HttpTestingController);
    });

    afterEach(() => {
        httpMock.verify();
    });

    it('récupère la compétition de la saison actuelle', () => {
        api.getEuropaLeague().subscribe();

        const request = httpMock.expectOne(
            '/api/clubs/me/calendar/europa-league'
        );

        expect(request.request.method).toBe('GET');

        request.flush({
            plan: {
                competitionId: 1,
                participants: [],
                matchdays: [],
            },
            teams: [],
            results: [],
            extraLeagueId: 135,
            nextMatch: null,
            knockout: {
                ties: [],
                champion: null,
            },
        });
    });

    it('transmet la saison demandée', () => {
        api.getEuropaLeague(2).subscribe();

        const request = httpMock.expectOne(
            req =>
                req.url === '/api/clubs/me/calendar/europa-league'
                && req.params.get('seasonId') === '2'
        );

        expect(request.request.method).toBe('GET');

        request.flush(null);
    });

    it('retourne null lorsqu’aucune édition n’existe', () => {
        let result: unknown = undefined;

        api.getEuropaLeague().subscribe(
            value => result = value
        );

        const request = httpMock.expectOne(
            '/api/clubs/me/calendar/europa-league'
        );

        request.flush(null, {
            status: 404,
            statusText: 'Not Found',
        });

        expect(result).toBeNull();
    });

    it('propage les erreurs serveur', () => {
        let status: number | undefined;

        api.getEuropaLeague().subscribe({
            error: error => status = error.status,
        });

        const request = httpMock.expectOne(
            '/api/clubs/me/calendar/europa-league'
        );

        request.flush(null, {
            status: 500,
            statusText: 'Internal Server Error',
        });

        expect(status).toBe(500);
    });
});