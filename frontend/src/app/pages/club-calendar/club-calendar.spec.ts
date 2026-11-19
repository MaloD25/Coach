import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { vi } from 'vitest';

import {
    CareerCalendarApi,
    type CareerCalendarMatch,
    type CareerLeagueStanding,
    type CareerMatchResult,
    type CareerNextMatch,
    type CareerSeasonInitialization,
    type CareerSeasonOverview,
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

    function seasonWith(nextMatch: CareerNextMatch | null): CareerSeasonOverview {
        return {
            startsOn: '2026-08-15',
            nextMatch,
        };
    }

    const api = {
        getSeasonOverview: vi.fn<CareerCalendarApi['getSeasonOverview']>(),
        getMatches: vi.fn<CareerCalendarApi['getMatches']>(),
        initializeSeason: vi.fn<CareerCalendarApi['initializeSeason']>(),
        playMatch: vi.fn<CareerCalendarApi['playMatch']>(),
        getStandings: vi.fn<CareerCalendarApi['getStandings']>(),
    };

    beforeEach(async () => {
        api.getSeasonOverview.mockReset();
        api.getMatches.mockReset();
        api.getMatches.mockReturnValue(of([]));
        api.initializeSeason.mockReset();
        api.playMatch.mockReset();
        api.getStandings.mockReset();
        api.getStandings.mockReturnValue(of([]));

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

        api.getSeasonOverview
            .mockReturnValueOnce(of(null))
            .mockReturnValueOnce(of(seasonWith(match)));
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

        expect(api.getSeasonOverview).toHaveBeenCalledTimes(2);
        expect(page.textContent).toContain('Malo FC – Union Nord');
        expect(page.textContent).toContain('15/08/2026');
    });

    it('affiche une saison existante sans en recréer une', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent).toContain('Ligue pilote · Journée 1');
        expect(page.querySelector('.start-season-button')).toBeNull();
        expect(api.initializeSeason).not.toHaveBeenCalled();
    });

    it('charge les matchs du mois choisi sans changer le prochain match', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

        const scheduledMatch: CareerCalendarMatch = {
            ...match,
            homeGoals: null,
            awayGoals: null,
        };

        api.getMatches.mockImplementation(month =>
            of(month === '2026-08' ? [scheduledMatch] : []),
        );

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
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
        expect(api.initializeSeason).not.toHaveBeenCalled();
        expect(api.getStandings).toHaveBeenCalledTimes(1);
    });

    it('joue le prochain match une seule fois et conserve le mois consulté', () => {
        const simulation = new Subject<CareerMatchResult>();

        const roundTwo: CareerNextMatch = {
            ...match,
            matchId: 2,
            round: 2,
            scheduledOn: '2026-08-22',
            homeTeam: 'US Port-Saint',
            awayTeam: 'Malo FC',
            playerAtHome: false,
        };

        api.getSeasonOverview
            .mockReturnValueOnce(of(seasonWith(match)))
            .mockReturnValueOnce(of(seasonWith(roundTwo)));
        api.playMatch.mockReturnValue(simulation);

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        page.querySelector<HTMLButtonElement>('.month-next')!.click();
        fixture.detectChanges();

        const playButton = page.querySelector<HTMLButtonElement>('.play-match-button')!;
        playButton.click();
        playButton.click();
        fixture.detectChanges();

        expect(api.playMatch).toHaveBeenCalledTimes(1);
        expect(api.playMatch).toHaveBeenCalledWith(match.matchId);
        expect(playButton.disabled).toBe(true);
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);

        simulation.next({ matchId: match.matchId, round: 1, homeGoals: 2, awayGoals: 1 });
        simulation.complete();
        fixture.detectChanges();

        expect(page.querySelector('.last-match-result')?.textContent)
            .toContain('Malo FC 2 – 1 Union Nord');
        expect(page.querySelector('#next-match-title')?.parentElement?.textContent)
            .toContain('Ligue pilote · Journée 2');
        expect(page.querySelector('#month-title')?.textContent).toContain('septembre 2026');
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(2);
    });

    it('permet de réessayer si la simulation échoue', () => {
        const simulation = new Subject<CareerMatchResult>();

        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
        api.playMatch.mockReturnValue(simulation);

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const playButton = page.querySelector<HTMLButtonElement>('.play-match-button')!;
        playButton.click();
        fixture.detectChanges();

        simulation.error(new Error('Échec de la simulation'));
        fixture.detectChanges();

        expect(page.querySelector('[role="alert"]')?.textContent)
            .toContain('Impossible de jouer le match');
        expect(playButton.disabled).toBe(false);
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
    });

    it('garde le calendrier ouvert après le dernier match de la saison', () => {
        api.getSeasonOverview
            .mockReturnValueOnce(of(seasonWith(match)))
            .mockReturnValueOnce(of(seasonWith(null)));

        api.playMatch.mockReturnValue(
            of({ matchId: match.matchId, round: 1, homeGoals: 0, awayGoals: 0 }),
        );

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        page.querySelector<HTMLButtonElement>('.play-match-button')!.click();
        fixture.detectChanges();

        expect(page.querySelector('.month-grid')).not.toBeNull();
        expect(page.textContent).toContain('Tous les matchs de la saison ont été joués.');
        expect(page.querySelector('.last-match-result')?.textContent)
            .toContain('Malo FC 0 – 0 Union Nord');
        expect(page.querySelector('.play-match-button')).toBeNull();
        expect(page.querySelector('.start-season-button')).toBeNull();
    });

    it('affiche le score enregistré à l’ouverture du calendrier, y compris un 0–0', () => {
        const playedMatch: CareerCalendarMatch = {
            ...match,
            homeGoals: 0,
            awayGoals: 0,
        };

        const upcomingMatch: CareerCalendarMatch = {
            ...match,
            matchId: 2,
            round: 2,
            scheduledOn: '2026-08-22',
            homeTeam: 'US Port-Saint',
            awayTeam: 'Malo FC',
            playerAtHome: false,
            homeGoals: null,
            awayGoals: null,
        };

        api.getSeasonOverview.mockReturnValue(of(seasonWith(upcomingMatch)));
        api.getMatches.mockReturnValue(of([playedMatch, upcomingMatch]));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const matchButtons = page.querySelectorAll<HTMLButtonElement>('.calendar-match');

        expect(matchButtons.length).toBe(2);

        const playedButton = matchButtons[0]!;
        const upcomingButton = matchButtons[1]!;

        expect(playedButton.querySelector('.calendar-match-score')?.textContent)
            .toContain('0 – 0');
        expect(upcomingButton.querySelector('.calendar-match-score')).toBeNull();

        playedButton.click();
        fixture.detectChanges();

        expect(page.querySelector('.selected-match-score')?.textContent)
            .toContain('0 – 0');
        expect(api.playMatch).not.toHaveBeenCalled();
    });

    it('met le club du joueur en évidence et actualise ses points après un match', () => {
        const initialStanding: CareerLeagueStanding = {
            position: 2,
            teamId: 10,
            teamName: 'Malo FC',
            playerControlled: true,
            played: 0,
            wins: 0,
            draws: 0,
            losses: 0,
            goalsFor: 0,
            goalsAgainst: 0,
            goalDifference: 0,
            points: 0,
        };

        const nextMatch: CareerNextMatch = {
            ...match,
            matchId: 2,
            round: 2,
            scheduledOn: '2026-08-22',
        };

        api.getSeasonOverview
            .mockReturnValueOnce(of(seasonWith(match)))
            .mockReturnValueOnce(of(seasonWith(nextMatch)));

        api.getStandings
            .mockReturnValueOnce(of([initialStanding]))
            .mockReturnValueOnce(of([{
                ...initialStanding,
                position: 1,
                played: 1,
                wins: 1,
                goalsFor: 2,
                goalsAgainst: 1,
                goalDifference: 1,
                points: 3,
            }]));

        api.playMatch.mockReturnValue(
            of({ matchId: match.matchId, round: 1, homeGoals: 2, awayGoals: 1 }),
        );

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('.standings-player th')?.textContent?.trim())
            .toBe('Malo FC');
        expect(page.querySelector('.standings-player .standing-points')?.textContent?.trim())
            .toBe('0');

        page.querySelector<HTMLButtonElement>('.play-match-button')!.click();
        fixture.detectChanges();

        expect(api.getStandings).toHaveBeenCalledTimes(2);
        expect(page.querySelector('.standings-player .standing-points')?.textContent?.trim())
            .toBe('3');
    });

    it('affiche l’historique et le classement à l’ouverture d’une saison terminée', () => {
        const playedMatch: CareerCalendarMatch = {
            ...match,
            homeGoals: 0,
            awayGoals: 0,
        };

        api.getSeasonOverview.mockReturnValue(of(seasonWith(null)));
        api.getMatches.mockReturnValue(of([playedMatch]));
        api.getStandings.mockReturnValue(of([{
            position: 1,
            teamId: 10,
            teamName: 'Malo FC',
            playerControlled: true,
            played: 14,
            wins: 10,
            draws: 2,
            losses: 2,
            goalsFor: 24,
            goalsAgainst: 9,
            goalDifference: 15,
            points: 32,
        }]));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('#month-title')?.textContent).toContain('août 2026');
        expect(page.textContent).toContain('Tous les matchs de la saison ont été joués.');
        expect(page.querySelector('.calendar-match-score')?.textContent)
            .toContain('0 – 0');
        expect(page.querySelector('.standings-player .standing-points')?.textContent?.trim())
            .toBe('32');
        expect(page.querySelector('.start-season-button')).toBeNull();
        expect(page.querySelector('.play-match-button')).toBeNull();
        expect(api.initializeSeason).not.toHaveBeenCalled();
        expect(api.getMatches).toHaveBeenCalledWith('2026-08');
        expect(api.getStandings).toHaveBeenCalledTimes(1);
    });

    it('affiche les tirs au but dans l’historique et indique une élimination à l’extérieur', () => {
        const quarter: CareerCalendarMatch = {
            ...match,
            competitionCode: 'NATIONAL_CUP',
            competitionName: 'Coupe nationale',
            round: 1,
            scheduledOn: '2026-09-09',
            homeTeam: 'Union Nord',
            awayTeam: 'Malo FC',
            playerAtHome: false,
            homeGoals: 1,
            awayGoals: 1,
            homePenalties: 4,
            awayPenalties: 3,
        };

        const nextLeagueMatch: CareerNextMatch = {
            ...match,
            matchId: 2,
            round: 5,
            scheduledOn: '2026-09-12',
        };

        api.getSeasonOverview.mockReturnValue(of(seasonWith(nextLeagueMatch)));
        api.getMatches.mockReturnValue(of([quarter]));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page: HTMLElement = fixture.nativeElement;
        const matchButton = page.querySelector<HTMLButtonElement>('.calendar-match')!;
        expect(matchButton.textContent).toContain('Quart');

        matchButton.click();
        fixture.detectChanges();

        const score = page.querySelector('.selected-match-score')?.textContent;
        expect(page.textContent).toContain('Coupe nationale · Quart de finale');
        expect(score).toContain('1 – 1');
        expect(score).toContain('4 – 3 t.a.b.');
        expect(score).toContain('Éliminé');
    });
});