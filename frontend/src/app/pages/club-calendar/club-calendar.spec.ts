import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { vi } from 'vitest';

import {
    CareerCalendarApi,
    type CareerNextMatch,
    type CareerSeasonInitialization,
} from '../../core/calendar/career-calendar-api';
import { ClubApi } from '../../core/club/club-api';
import { ClubCalendar } from './club-calendar';

describe('ClubCalendar', () => {
    const match: CareerNextMatch = {
        matchId: 1,
        competitionCode: 'PILOT_LEAGUE',
        competitionName: 'Ligue pilote',
        round: 1,
        scheduledOn: '2026-08-15',
        homeTeam: 'Malo FC',
        awayTeam: 'Union Nord',
        playerAtHome: true,
    };

    const api = {
        getNextMatch: vi.fn<CareerCalendarApi['getNextMatch']>(),
        initializeSeason: vi.fn<CareerCalendarApi['initializeSeason']>(),
    };

    beforeEach(async () => {
        api.getNextMatch.mockReset();
        api.initializeSeason.mockReset();

        await TestBed.configureTestingModule({
            imports: [ClubCalendar],
            providers: [
                provideRouter([]),
                { provide: CareerCalendarApi, useValue: api },
                { provide: ClubApi, useValue: { getMyClub: () => of(null) } },
            ],
        }).compileComponents();
    });

    it('attend le clic pour créer la saison et ignore un double clic', () => {
        const initialization = new Subject<CareerSeasonInitialization>();

        api.getNextMatch.mockReturnValueOnce(of(null)).mockReturnValueOnce(of(match));
        api.initializeSeason.mockReturnValue(initialization);

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(api.initializeSeason).not.toHaveBeenCalled();

        const button = page.querySelector<HTMLButtonElement>('.start-season-button')!;
        button.click();
        button.click();
        fixture.detectChanges();

        expect(api.initializeSeason).toHaveBeenCalledTimes(1);
        expect(page.textContent).toContain('Création de ta saison');

        initialization.next({ seasonId: 1, created: true });
        initialization.complete();
        fixture.detectChanges();

        expect(api.getNextMatch).toHaveBeenCalledTimes(2);
        expect(page.textContent).toContain('Malo FC – Union Nord');
        expect(page.textContent).toContain('15/08/2026');
    });

    it('affiche une saison existante sans en recréer une', () => {
        api.getNextMatch.mockReturnValue(of(match));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent).toContain('Ligue pilote · Journée 1');
        expect(page.querySelector('.start-season-button')).toBeNull();
        expect(api.initializeSeason).not.toHaveBeenCalled();
    });
});