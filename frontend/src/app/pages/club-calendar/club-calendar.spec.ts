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
        getMatches: vi.fn<CareerCalendarApi['getMatches']>(),
        initializeSeason: vi.fn<CareerCalendarApi['initializeSeason']>(),
    };

    beforeEach(async () => {
        api.getNextMatch.mockReset();
        api.getMatches.mockReset();
        api.getMatches.mockReturnValue(of([]));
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

    it('charge les matchs du mois choisi sans changer le prochain match', () => {
        api.getNextMatch.mockReturnValue(of(match));
        api.getMatches.mockImplementation(month => of(month === '2026-08' ? [match] : []));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const matchButton = page.querySelector<HTMLButtonElement>('.calendar-match')!;

        expect(api.getMatches).toHaveBeenCalledWith('2026-08');
        expect(page.querySelector('#month-title')?.textContent).toContain('août 2026');
        expect(matchButton.closest('.calendar-day')?.querySelector('time')?.dateTime)
            .toBe('2026-08-15');

        matchButton.click();
        fixture.detectChanges();

        expect(page.querySelector('#selected-match-title')).not.toBeNull();

        page.querySelector<HTMLButtonElement>('.month-next')!.click();
        fixture.detectChanges();

        expect(api.getMatches).toHaveBeenLastCalledWith('2026-09');
        expect(page.querySelector('#month-title')?.textContent).toContain('septembre 2026');
        expect(page.querySelector('.calendar-match')).toBeNull();
        expect(page.querySelector('#selected-match-title')).toBeNull();
        expect(page.querySelector('#next-match-title')?.parentElement?.textContent)
            .toContain('Malo FC – Union Nord');
        expect(api.getNextMatch).toHaveBeenCalledTimes(1);
        expect(api.initializeSeason).not.toHaveBeenCalled();
    });
});