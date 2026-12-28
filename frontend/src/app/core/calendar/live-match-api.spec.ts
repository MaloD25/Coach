import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CurrentClub } from '../club/current-club';

import { LiveMatchApi, type LiveMatchKickoff, type LiveMatchProgress } from './live-match-api';

describe('LiveMatchApi', () => {
    const url = '/api/clubs/me/calendar/matches/42/live';
    let api: LiveMatchApi;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [provideHttpClient(), provideHttpClientTesting()],
        });

        api = TestBed.inject(LiveMatchApi);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('adresse chaque tentative à son index et conserve la réponse du serveur', () => {
        const received = vi.fn();
        api.playKick(42, 3, 'TOP_RIGHT').subscribe(received);
        const request = http.expectOne({ method: 'POST', url: url + '/shootout/kicks' });
        expect(request.request.body).toEqual({ expectedKickIndex: 3, direction: 'TOP_RIGHT' });
        const progress = { phase: 'SHOOTOUT', shootout: { home: 2, away: 1 } };
        request.flush(progress);
        expect(received).toHaveBeenCalledWith(progress);
    });

    it('permet de relire le tour serveur sans rejouer un tir dont la réponse est perdue', () => {
        const error = vi.fn();
        api.playKick(42, 3, 'TOP_RIGHT').subscribe({ error });
        http.expectOne(url + '/shootout/kicks').error(new ProgressEvent('error'));
        expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 0 }));

        const received = vi.fn();
        api.getProgress(42).subscribe(received);
        const progress = { phase: 'SHOOTOUT', shootout: { home: 2, away: 1 } };
        http.expectOne({ method: 'GET', url: url + '/progress' }).flush(progress);
        expect(received).toHaveBeenCalledWith(progress);
        http.expectNone(request => request.method === 'POST');
    });

    it('bloque le coup d’envoi si le jeton est indisponible', () => {
        const error = vi.fn();
        api.start(42).subscribe({ error });
        http.expectOne('/api/auth/csrf').error(new ProgressEvent('error'));
        expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 0 }));
        http.expectNone(request => request.method === 'POST');
    });

    it('prépare le CSRF avant le coup d’envoi', () => {
        const kickoff: LiveMatchKickoff = {
            fixture: {
                matchId: 42,
                competitionCode: 'PILOT_LEAGUE',
                competitionName: 'Ligue pilote',
                round: 1,
                scheduledOn: '2026-08-15',
                homeTeam: 'Malo FC',
                awayTeam: 'Union Nord',
                playerAtHome: true,
                homeGoals: null,
                awayGoals: null,
            },
            home: { squad: [], starterIds: [] },
            away: { squad: [], starterIds: [] },
            minute: 0,
            homeGoals: 0,
            awayGoals: 0,
        };

        const result = vi.fn();
        api.start(42).subscribe(result);

        http.expectNone({ method: 'POST', url });
        http.expectOne({ method: 'GET', url: '/api/auth/csrf' }).flush(null);

        const request = http.expectOne({ method: 'POST', url });
        expect(request.request.body).toBeNull();
        request.flush(kickoff);

        expect(result).toHaveBeenCalledWith(kickoff);
    });

    it('envoie la minute cible sans redemander de jeton CSRF', () => {
        const progress: LiveMatchProgress = {
            minute: 15,
            homeGoals: 1,
            awayGoals: 0,
            finished: false,
            events: [
                { minute: 14, side: 'HOME', type: 'GOAL', playerId: 3, incomingPlayerId: null },
            ],
            homeLineup: { starterIds: [3], benchIds: [12], substitutionsRemaining: 5 },
            awayLineup: { starterIds: [101], benchIds: [], substitutionsRemaining: 5 },
        };

        const result = vi.fn();
        api.advance(42, 15).subscribe(result);

        http.expectNone('/api/auth/csrf');

        const request = http.expectOne({ method: 'POST', url: `${url}/advance` });
        expect(request.request.body).toEqual({ targetMinute: 15 });
        request.flush(progress);

        expect(result).toHaveBeenCalledWith(progress);
    });

    it('envoie la minute affichée et les deux joueurs pour un remplacement', () => {
        const change = { expectedMinute: 15, outgoingPlayerId: 3, incomingPlayerId: 12 };
        api.substitute(42, change).subscribe();

        const request = http.expectOne({ method: 'POST', url: `${url}/substitutions` });
        expect(request.request.body).toEqual(change);
        request.flush({});
    });

    it('demande le résultat officiel sans envoyer de score et conserve les tirs au but', () => {
        const score = {
            matchId: 42,
            round: 1,
            homeGoals: 0,
            awayGoals: 0,
            homePenalties: 4,
            awayPenalties: 3,
        };

        const result = vi.fn();
        api.finish(42).subscribe(result);

        const request = http.expectOne({ method: 'POST', url: `${url}/finish` });
        expect(request.request.body).toBeNull();
        http.expectNone('/api/clubs/me');
        request.flush(score);

        expect(result).toHaveBeenCalledWith(score);
        http.expectOne('/api/clubs/me').flush({ balance: 515 });
        expect(TestBed.inject(CurrentClub).club()?.balance).toBe(515);
    });
});
