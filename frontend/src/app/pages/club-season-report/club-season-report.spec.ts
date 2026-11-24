
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
    CareerCalendarApi,
    type CareerSeasonReport
} from '../../core/calendar/career-calendar-api';
import { ClubApi } from '../../core/club/club-api';
import { ClubSeasonReport } from './club-season-report';

describe('ClubSeasonReport', () => {

    const report: CareerSeasonReport = {
        seasonId: 1,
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

    const api = {
        getCurrentSeasonReport:
            vi.fn<CareerCalendarApi['getCurrentSeasonReport']>(),
    };

    beforeEach(async () => {
        api.getCurrentSeasonReport.mockReset();

        await TestBed.configureTestingModule({
            imports: [ClubSeasonReport],
            providers: [
                provideRouter([]),
                { provide: CareerCalendarApi, useValue: api },
                {
                    provide: ClubApi,
                    useValue: { getMyClub: () => of(null) },
                },
            ],
        }).compileComponents();
    });

    it('affiche le chargement puis le vrai bilan', () => {
        const response = new Subject<CareerSeasonReport>();

        api.getCurrentSeasonReport.mockReturnValue(response);

        const fixture = TestBed.createComponent(ClubSeasonReport);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('[role="status"]')?.textContent)
            .toContain('Chargement du bilan');

        response.next(report);
        response.complete();
        fixture.detectChanges();

        expect(page.textContent).toContain('SAISON 2026/27');
        expect(page.textContent).toContain('Coach FC');
        expect(page.textContent).toContain('37');
        expect(page.textContent).toContain('Demi-finaliste');
        expect(page.textContent).toContain('Union Nord');
        expect(page.textContent).toContain('Ligue pilote');
    });

    it('refuse le bilan si la saison est en cours', () => {
        api.getCurrentSeasonReport.mockReturnValue(
            throwError(() => ({ status: 409 }))
        );

        const fixture = TestBed.createComponent(ClubSeasonReport);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent)
            .toContain('La saison est encore en cours');
    });

    it('permet de réessayer après une erreur', () => {
        api.getCurrentSeasonReport
            .mockReturnValueOnce(
                throwError(() => ({ status: 500 }))
            )
            .mockReturnValueOnce(of(report));

        const fixture = TestBed.createComponent(ClubSeasonReport);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('[role="alert"]'))
            .not.toBeNull();

        page.querySelector<HTMLButtonElement>('button')!.click();
        fixture.detectChanges();

        expect(page.textContent).toContain('BILAN DE SAISON');
        expect(api.getCurrentSeasonReport).toHaveBeenCalledTimes(2);
    });
});
