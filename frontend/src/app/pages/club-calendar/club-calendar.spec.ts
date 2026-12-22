import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
    CareerCalendarApi,
    type CareerCalendarMatch,
    type CareerLeagueStanding,
    type CareerNextMatch,
    type CareerSeasonInitialization,
    type CareerSeasonOverview,
    type NeutralRound,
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

    function seasonWith(
        nextMatch: CareerNextMatch | null,
        completed = nextMatch === null,
    ): CareerSeasonOverview {
        return {
            seasonId: 1,
            sportingFormat: 'LEGACY',
            startsOn: '2026-08-15',
            nextMatch,
            completed,
        };
    }

    const api = {
        getSeasonOverview: vi.fn<CareerCalendarApi['getSeasonOverview']>(),
        getSportingBoundary: vi.fn<CareerCalendarApi['getSportingBoundary']>(),
        initializeSportingCommand: vi.fn<CareerCalendarApi['initializeSportingCommand']>(),
        advanceNeutralRound: vi.fn<CareerCalendarApi['advanceNeutralRound']>(),
        getMatches: vi.fn<CareerCalendarApi['getMatches']>(),
        initializeSeason: vi.fn<CareerCalendarApi['initializeSeason']>(),
        playMatch: vi.fn<CareerCalendarApi['playMatch']>(),
        getStandings: vi.fn<CareerCalendarApi['getStandings']>(),
        getLeagueMatches: vi.fn<CareerCalendarApi['getLeagueMatches']>(),
        getNationalCup: vi.fn<CareerCalendarApi['getNationalCup']>(),
        getFeatures: vi.fn<CareerCalendarApi['getFeatures']>(),
        getChampionsLeague: vi.fn<CareerCalendarApi['getChampionsLeague']>(),
        getEuropaLeague: vi.fn<CareerCalendarApi['getEuropaLeague']>(),
        getCompetitionScorers: vi.fn<CareerCalendarApi['getCompetitionScorers']>(),
    };

    afterEach(() => vi.restoreAllMocks());

    it('affiche janvier après décembre sans modifier le prochain match', () => {
        const december = { ...match, scheduledOn: '2027-12-20' };
        api.getSeasonOverview.mockReturnValue(of(seasonWith(december)));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const page: HTMLElement = fixture.nativeElement;
        page.querySelector<HTMLButtonElement>('.month-next')!.click();
        fixture.detectChanges();
        expect(api.getMatches).toHaveBeenLastCalledWith('2028-01');
        expect(page.querySelectorAll('.calendar-day')).toHaveLength(42);
        expect(page.querySelector('#next-match-date')?.getAttribute('datetime')).toBe(december.scheduledOn);
        expect(api.playMatch).not.toHaveBeenCalled();
    });

    it.each([['FULL_18', 2], ['FULL_20', 4]] as const)(
        'affiche les emplacements du tableau %s sans inventer des préliminaires',
        (sportingFormat, preliminary) => {
            api.getSeasonOverview.mockReturnValue(of({ ...seasonWith(match), sportingFormat }));
            const fixture = TestBed.createComponent(ClubCalendar);
            fixture.detectChanges();
            const bracket = fixture.componentInstance['cupBracket']();
            expect(bracket.map(round => round.ties.length)).toEqual([preliminary, 8, 4, 2, 1]);
            expect(bracket[0].ties.every(tie => tie === null)).toBe(true);
            expect(bracket[4].label).toBe('Finale');
        },
    );

    it('poursuit une seule fois depuis la frontière et ouvre le bilan après clôture confirmée', () => {
        const season = { ...seasonWith(null, false), sportingFormat: 'FULL_18' } as const;
        const neutral: NeutralRound = {
            state: 'NEUTRAL_ROUND_READY', date: '2027-05-04', matchId: null, competitionId: 7, round: 5,
        };
        const response = new Subject<{ state: 'NEUTRAL_ROUND_PLAYED'; date: string; matchId: null }>();
        api.getSeasonOverview.mockReturnValueOnce(of(season))
            .mockReturnValueOnce(of({ ...season, completed: true }));
        api.getSportingBoundary.mockReset().mockReturnValueOnce(of(neutral)).mockReturnValueOnce(of(neutral))
            .mockReturnValueOnce(of({ state: 'FINISHED', date: null, matchId: null, competitionId: null, round: null }));
        api.initializeSportingCommand.mockReset().mockReturnValue(of(undefined));
        api.advanceNeutralRound.mockReset().mockReturnValue(response);

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const page: HTMLElement = fixture.nativeElement;
        expect(api.getMatches).toHaveBeenCalledWith('2027-05');
        expect(page.querySelector('.season-report-link')).toBeNull();
        const button = page.querySelector<HTMLButtonElement>('.next-match-panel .calendar-button')!;
        button.click();
        button.click();
        fixture.detectChanges();
        expect(button.disabled).toBe(true);
        expect(api.advanceNeutralRound.mock.calls).toEqual([[season.seasonId, neutral]]);
        response.next({ state: 'NEUTRAL_ROUND_PLAYED', date: neutral.date, matchId: null });
        response.complete();
        fixture.detectChanges();
        expect(page.querySelector('.season-report-link')).not.toBeNull();
    });

    beforeEach(async () => {
        api.getCompetitionScorers.mockReset();
        api.getSeasonOverview.mockReset();
        api.getMatches.mockReset();
        api.getMatches.mockReturnValue(of([]));
        api.initializeSeason.mockReset();
        api.playMatch.mockReset();
        api.getStandings.mockReset();
        api.getStandings.mockReturnValue(of([]));
        api.getLeagueMatches.mockReset();
        api.getLeagueMatches.mockReturnValue(of([]));
        api.getNationalCup.mockReset();
        api.getNationalCup.mockReturnValue(of([]));
        api.getFeatures.mockReset();
        api.getFeatures.mockReturnValue(of({
            championsLeagueEnabled: false,
            europaLeagueEnabled: false
        }));
        api.getChampionsLeague.mockReset();
        api.getChampionsLeague.mockReturnValue(of(null));
        api.getEuropaLeague.mockReset();
        api.getEuropaLeague.mockReturnValue(of(null));

        await TestBed.configureTestingModule({
            imports: [ClubCalendar],
            providers: [
                provideRouter([]),
                { provide: CareerCalendarApi, useValue: api },
                { provide: ClubApi, useValue: { getMyClub: () => of(null) } },
            ],
        }).compileComponents();
    });

    it.each([
        ['PILOT_LEAGUE', ['standings-panel', 'cup-panel', 'europe-panel']],
        ['NATIONAL_CUP', ['cup-panel', 'standings-panel', 'europe-panel']],
        ['CHAMPIONS_LEAGUE', ['europe-panel', 'standings-panel', 'cup-panel']],
        ['EUROPA_LEAGUE', ['europe-panel', 'standings-panel', 'cup-panel']],
        ['UNKNOWN', ['standings-panel', 'cup-panel', 'europe-panel']],
        [null, ['standings-panel', 'cup-panel', 'europe-panel']],
    ] as const)('place les panneaux dans l’ordre du prochain match %s', (code, order) => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(code ? { ...match, competitionCode: code } : null)));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page: HTMLElement = fixture.nativeElement;
        const primary = page.querySelector('.competition-primary > .calendar-panel');
        const secondary = [...page.querySelectorAll('.competition-grid > .calendar-panel')];
        expect(primary?.classList.contains(order[0])).toBe(true);
        expect(secondary).toHaveLength(2);
        expect(secondary[0].classList.contains(order[1])).toBe(true);
        expect(secondary[1].classList.contains(order[2])).toBe(true);
        expect(page.querySelector('.calendar-sidebar')?.lastElementChild?.classList.contains('next-match-panel'))
            .toBe(true);
        expect(!!page.querySelector('.next-match-panel .play-match-button')).toBe(code !== null);
        if (code) {
            const themes: Record<string, string> = {
                PILOT_LEAGUE: 'competition-league', NATIONAL_CUP: 'competition-cup',
                CHAMPIONS_LEAGUE: 'competition-c1', EUROPA_LEAGUE: 'competition-c3',
            };
            expect(page.querySelector('.play-match-button')?.classList.contains(themes[code] ?? 'competition-neutral')).toBe(true);
        }
    });

    it('place un seul ticket avant les panneaux sur mobile et conserve le mois à la rotation', () => {
        const media = new EventTarget();
        vi.stubGlobal('matchMedia', () => Object.assign(media, { matches: true }));
        try {
            api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
            const fixture = TestBed.createComponent(ClubCalendar);
            fixture.detectChanges();
            const page: HTMLElement = fixture.nativeElement;
            const sidebar = page.querySelector('.calendar-sidebar')!;
            expect(sidebar.firstElementChild).toBe(page.querySelector('.next-match-panel'));
            expect(page.querySelectorAll('.play-match-button')).toHaveLength(1);
            page.querySelector<HTMLButtonElement>('.month-next')!.click();
            fixture.detectChanges();
            const month = page.querySelector('#month-title')!.textContent;
            media.dispatchEvent(Object.assign(new Event('change'), { matches: false }));
            fixture.detectChanges();
            expect(sidebar.lastElementChild).toBe(page.querySelector('.next-match-panel'));
            expect(page.querySelectorAll('.play-match-button')).toHaveLength(1);
            expect(page.querySelector('#month-title')!.textContent).toBe(month);
            expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
        } finally {
            vi.unstubAllGlobals();
        }
    });

    it('distingue la C1 désactivée d’une saison sans compétition européenne', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        expect(fixture.nativeElement.textContent).toContain('Compétitions européennes indisponibles');
        expect(fixture.nativeElement.querySelector('.europe-panel.competition-neutral')).not.toBeNull();
        expect(api.getChampionsLeague).toHaveBeenCalledTimes(1);
        expect(api.getEuropaLeague).toHaveBeenCalledTimes(1);

        api.getFeatures.mockReturnValue(of({
            championsLeagueEnabled: true,
            europaLeagueEnabled: false
        }));
        fixture.componentInstance.loadNextMatch();
        fixture.detectChanges();
        expect(fixture.nativeElement.textContent).toContain('Club non qualifié pour cette édition');
        expect(fixture.nativeElement.querySelector('.europe-panel.competition-neutral')).not.toBeNull();

        api.getChampionsLeague.mockReturnValue(throwError(() => new Error('Données indisponibles')));
        fixture.componentInstance.loadNextMatch();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector('.europe-panel.competition-neutral')).not.toBeNull();
        expect(fixture.nativeElement.querySelector('.europe-panel .competition-open')).toBeNull();
    });
    it.each([false, true])('affiche la Ligue Europa et ouvre son tableau (panneau principal : %s)', primary => {
        api.getSeasonOverview.mockReturnValue(
            of(seasonWith(primary ? { ...match, competitionCode: 'EUROPA_LEAGUE', round: 7 } : match))
        );

        api.getFeatures.mockReturnValue(of({
            championsLeagueEnabled: true,
            europaLeagueEnabled: true,
        }));

        api.getEuropaLeague.mockReturnValue(of({
            plan: {
                competitionId: 2,
                participants: [],
                matchdays: [{
                    round: 7,
                    phase: 'ROUND_OF_16',
                    leg: 1,
                    date: '2026-09-10',
                }],
            },

            teams: [
                {
                    id: 1,
                    name: 'Malo FC',
                    playerControlled: true,
                    clubLogoId: null,
                },
                {
                    id: 2,
                    name: 'Liverpool',
                    playerControlled: false,
                    clubLogoId: 40,
                },
            ],

            results: [{
                id: 20,
                round: 7,
                date: '2026-09-10',
                slot: 1,
                home: 1,
                away: 2,
                homeGoals: null,
                awayGoals: null,
                homeExtra: null,
                awayExtra: null,
                homePenalties: null,
                awayPenalties: null,
            }],

            extraLeagueId: 135,
            nextMatch: null,

            knockout: {
                ties: [],
                champion: null,
            },
        }));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const host: HTMLElement = fixture.nativeElement;

        const panel = host.querySelector('.europe-panel');

        expect(panel?.classList.contains('competition-c3')).toBe(true);
        expect(panel?.textContent).toContain('Huitièmes de finale');

        if (primary) {
            expect(panel?.textContent).toContain('Ligue Europa');
        } else {
            const trophy = panel?.querySelector<HTMLImageElement>(
                '.europe-preview-trophy'
            );

            expect(trophy).not.toBeNull();
            expect(trophy?.getAttribute('alt')).toBe('Ligue Europa');
            expect(panel?.querySelector('#europe-title')?.textContent).toContain('Ligue Europa');
        }
        if (primary) {
            expect(panel?.closest('.competition-primary')).not.toBeNull();
            const trigger = panel!.querySelector('.competition-open')!;
            const bracket = panel!.querySelector('.europe-bracket[tabindex="0"]')!;
            expect(trigger.compareDocumentPosition(bracket) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        } else {
            expect(panel?.textContent).toContain('Liverpool');
            expect(panel?.querySelector('.europe-bracket')).toBeNull();
        }

        const dialog = host.querySelector('dialog')!;

        dialog.showModal = () =>
            dialog.setAttribute('open', '');

        const target = primary
            ? panel!.querySelector<HTMLElement>('.europe-bracket h3')!
            : panel!.querySelector<HTMLButtonElement>('.competition-open')!;
        if (primary) expect(panel!.querySelector('.competition-open')?.textContent?.trim()).toBe('Voir la compétition →');
        target.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);
        expect(dialog.closest('app-competition-dialog.competition-c3')).not.toBeNull();
        expect(dialog.querySelector('.europe-bracket')).not.toBeNull();
        expect(dialog.querySelector('.europe-tabs')).toBeNull();
        expect(dialog.textContent).toContain('Huitièmes de finale');
        expect(dialog.textContent).toContain('Demi-finales');
        expect(api.getCompetitionScorers).not.toHaveBeenCalled();
        const request = new Subject<import('../../core/calendar/career-calendar-api').CompetitionScorers>();
        api.getCompetitionScorers.mockReturnValue(request);
        const [details, scorers] = dialog.querySelectorAll<HTMLButtonElement>('.views button');
        expect(details.textContent?.trim()).toBe('Tableau');
        expect(scorers.textContent?.trim()).toBe('Buteurs');
        scorers.click();
        fixture.detectChanges();
        expect(api.getCompetitionScorers).toHaveBeenCalledExactlyOnceWith('EUROPA_LEAGUE');
        expect(dialog.querySelector('#competition-details')?.hasAttribute('hidden')).toBe(true);
        details.click();
        scorers.click();
        expect(api.getCompetitionScorers).toHaveBeenCalledTimes(1);
        dialog.removeAttribute('open');
        dialog.dispatchEvent(new Event('close'));
        fixture.detectChanges();
        expect(request.observed).toBe(false);
        panel!.querySelector<HTMLButtonElement>('.competition-open')!.click();
        fixture.detectChanges();
        expect(dialog.querySelector('#competition-details')?.hasAttribute('hidden')).toBe(false);
        dialog.querySelector<HTMLButtonElement>('.views button:last-child')!.click();
        expect(api.getCompetitionScorers).toHaveBeenCalledTimes(2);
    });

    it('place l’ouverture du championnat avant le bouton de réessai du classement', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
        api.getStandings.mockReturnValue(throwError(() => new Error('Classement indisponible')));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const host: HTMLElement = fixture.nativeElement;
        const buttons = host.querySelectorAll('.competition-primary .standings-panel button');
        expect([...buttons].map(button => button.classList.contains('competition-open'))).toEqual([true, false]);
    });
    it('affiche le prochain match européen au-delà du prochain match global', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
        api.getFeatures.mockReturnValue(of({
            championsLeagueEnabled: true,
            europaLeagueEnabled: false
        }));
        api.getChampionsLeague.mockReturnValue(of({
            plan: { competitionId: 1, participants: [], matchdays: [{ round: 1, phase: 'LEAGUE', leg: 1, date: '2026-09-01' }] },
            teams: [
                { id: 1, name: 'Malo FC', playerControlled: true, clubLogoId: null },
                { id: 2, name: 'AS Europe', playerControlled: false, clubLogoId: 541 },
            ],
            results: [{
                id: 9, round: 1, date: '2026-09-01', slot: null, home: 2, away: 1,
                homeGoals: null, awayGoals: null, homeExtra: null, awayExtra: null,
                homePenalties: null, awayPenalties: null
            }],
            table: { standings: [], complete: false },
            knockout: null,
        }));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const host: HTMLElement = fixture.nativeElement;
        expect(host.querySelector('.competition-grid .europe-panel.competition-c1')?.textContent).toContain('AS Europe');
        expect(host.querySelector('.europe-panel')?.textContent).toContain('À l’extérieur');
        expect(host.querySelector('.next-match-panel')?.textContent).toContain('Union Nord');
        expect(host.querySelector('.europe-panel table')).toBeNull();

        const dialog = host.querySelector('dialog')!;
        dialog.showModal = () => dialog.setAttribute('open', '');
        host.querySelector<HTMLButtonElement>('.europe-panel button')!.click();
        fixture.detectChanges();
        expect(dialog.textContent).toContain('AS Europe');
        expect(dialog.open).toBe(true);
        const dialogHost = dialog.closest('app-competition-dialog')!;
        expect(dialogHost.className).toBe('competition-c1');

        dialog.removeAttribute('open');
        dialog.dispatchEvent(new Event('close'));
        fixture.detectChanges();
        expect(dialogHost.className).toBe('competition-neutral');

        for (const [selector, theme] of [
            ['.standings-panel', 'competition-league'],
            ['.cup-panel', 'competition-cup'],
            ['.europe-panel', 'competition-c1'],
        ]) {
            host.querySelector<HTMLButtonElement>(selector + ' .competition-open')!.click();
            fixture.detectChanges();
            expect(dialog.open).toBe(true);
            expect(dialogHost.className).toBe(theme);
            expect(dialog.querySelector('.views button:last-child')?.textContent?.trim()).toBe('Buteurs');
            dialog.removeAttribute('open');
            dialog.dispatchEvent(new Event('close'));
        }

        const europeanMatch = { ...match, matchId: 9, competitionCode: 'CHAMPIONS_LEAGUE', round: 1 };
        api.getSeasonOverview.mockReturnValue(of(seasonWith(europeanMatch)));
        fixture.componentInstance.loadNextMatch();
        fixture.detectChanges();

        const primary = host.querySelector('.competition-primary')!;
        expect(primary.querySelector('.europe-panel.competition-c1')).not.toBeNull();
        expect(primary.querySelector('table[aria-label="Classement européen"]')).not.toBeNull();
        expect(primary.querySelector('.europe-bracket')).toBeNull();
        expect(primary.querySelector('.europe-tabs')).toBeNull();

        api.getSeasonOverview.mockReturnValue(of(seasonWith({ ...europeanMatch, round: 7 })));
        fixture.componentInstance.loadNextMatch();
        fixture.detectChanges();
        expect(host.querySelector('.competition-primary .europe-bracket')).not.toBeNull();
        expect(host.querySelector('.competition-primary table')).toBeNull();
    });

    it('distingue les deux compétitions sur un même jour et conserve la sélection et le prochain match', () => {
        const c1 = { ...match, competitionCode: 'CHAMPIONS_LEAGUE', competitionName: 'Ligue des champions' };
        const c3 = { ...match, matchId: 2, competitionCode: 'EUROPA_LEAGUE', competitionName: 'Ligue Europa' };
        api.getSeasonOverview.mockReturnValue(of(seasonWith(c3)));
        api.getMatches.mockReturnValue(of([
            { ...c1, homeGoals: 2, awayGoals: 0 },
            { ...c3, homeGoals: null, awayGoals: null },
        ]));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const host: HTMLElement = fixture.nativeElement;
        const day = host.querySelector('.calendar-day.has-next-match.competition-neutral')!;
        const c1Button = day.querySelector<HTMLButtonElement>('.calendar-match.competition-c1')!;
        const c3Button = day.querySelector<HTMLButtonElement>('.calendar-match.competition-c3')!;
        expect(c1Button.querySelector('.calendar-match-score.is-won')?.textContent).toContain('2 – 0');
        expect(c3Button.classList.contains('is-next')).toBe(true);
        expect(c3Button.getAttribute('aria-label')).toContain('15/08/2026 · Ligue Europa');
        expect(c3Button.getAttribute('aria-label')).toContain('prochain match');
        expect(c1Button.getAttribute('aria-label')).toContain('score 2 à 0');
        expect(c3Button.querySelector('.calendar-match-score.is-pending')).not.toBeNull();

        c3Button.click();
        fixture.detectChanges();
        const details = fixture.nativeElement.querySelector('#calendar-match-details');
        expect(details.classList.contains('competition-c3')).toBe(true);
        expect(details.querySelector('.match-popover-score strong').textContent).toBe('VS');
        expect(details.querySelector('.selected-match-close').textContent).toBe('Fermer');
        expect(details.querySelector('.play-match-button')).toBeNull();
        expect(c3Button.matches('.competition-c3.is-selected.is-next')).toBe(true);
        expect(c3Button.getAttribute('aria-expanded')).toBe('true');
        expect(c1Button.classList.contains('is-selected')).toBe(false);
        c1Button.click();
        fixture.detectChanges();
        expect(details.classList.contains('competition-c1')).toBe(true);
        expect(details.querySelector('.match-popover-score strong').textContent).toContain('2 – 0');
        expect(api.playMatch).not.toHaveBeenCalled();
    });

    it('charge toutes les journées du championnat uniquement à l’ouverture', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));
        api.getLeagueMatches.mockReturnValue(of([{
            ...match, homeTeam: 'Club A', awayTeam: 'Club B', playerAtHome: false, playerAtAway: false,
            homeGoals: 2, awayGoals: 0,
        }]));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const host: HTMLElement = fixture.nativeElement;
        expect(api.getLeagueMatches).not.toHaveBeenCalled();
        const dialog = host.querySelector('dialog')!;
        dialog.showModal = () => dialog.setAttribute('open', '');
        host.querySelector<HTMLButtonElement>('.standings-panel .competition-open')!.click();
        fixture.detectChanges();
        expect(dialog.textContent).toContain('Club A');
        expect(dialog.textContent).toContain('2 – 0');
        expect(dialog.textContent).toContain('Ligue pilote');
    });
    it.each([
        {
            competitionCode: 'CHAMPIONS_LEAGUE',
            competitionName: 'Ligue des champions',
            theme: 'competition-c1',
            abbreviation: 'C1',
        },
        {
            competitionCode: 'EUROPA_LEAGUE',
            competitionName: 'Ligue Europa',
            theme: 'competition-c3',
            abbreviation: 'C3',
        },
    ])(
        'affiche la finale sur terrain neutre sans raccourci de simulation en $competitionName',
        ({ competitionCode, competitionName, theme, abbreviation }) => {

            const finale = {
                ...match,
                competitionCode,
                competitionName,
                round: 13,
            };

            api.getFeatures.mockReturnValue(of({
                championsLeagueEnabled:
                    competitionCode === 'CHAMPIONS_LEAGUE',
                europaLeagueEnabled:
                    competitionCode === 'EUROPA_LEAGUE',
            }));

            api.getSeasonOverview.mockReturnValue(of(seasonWith(finale)));

            api.getMatches.mockReturnValue(of([{
                ...finale,
                homeGoals: null,
                awayGoals: null,
            }]));

            const fixture = TestBed.createComponent(ClubCalendar);
            fixture.detectChanges();

            expect(fixture.nativeElement.textContent)
                .toContain('Finale');

            expect(fixture.nativeElement.textContent)
                .toContain('Terrain neutre');

            const host: HTMLElement = fixture.nativeElement;
            expect(host.querySelector(
                `.calendar-day.${theme} .calendar-match.${theme} .calendar-match-competition`
            )?.textContent?.trim()).toBe(abbreviation);
            expect(host.querySelector(`.calendar-legend .${theme}`)?.parentElement?.textContent)
                .toContain(`${competitionName} (${abbreviation})`);

            expect(host.textContent).not.toContain('Simulation rapide');
            expect(host.querySelector('.play-match-button')).not.toBeNull();
            expect(api.playMatch).not.toHaveBeenCalled();
        }
    );

    it.each([false, true])('ouvre le tableau de coupe et restaure le focus (panneau principal : %s)', primary => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(
            primary ? { ...match, competitionCode: 'NATIONAL_CUP' } : match)));
        const cup = { ...match, competitionCode: 'NATIONAL_CUP', homeGoals: null, awayGoals: null };
        api.getNationalCup.mockReturnValue(of([
            { ...cup, matchId: 7, awayClubLogoId: 541, homeGoals: 0, awayGoals: 0, homePenalties: 3, awayPenalties: 4 },
            {
                ...cup, matchId: 6, homeTeam: 'Club à domicile', awayTeam: 'Malo FC',
                playerAtHome: false, playerAtAway: true, homeClubLogoId: 541
            },
            { ...cup, matchId: 8, playerAtHome: false, playerAtAway: false },
        ]));
        vi.spyOn(TestBed.inject(ClubApi), 'getMyClub').mockReturnValue(of({
            id: 1, name: 'Malo FC', logoId: 'lion', stadiumName: 'Stade', city: 'Paris',
            country: 'France', supportersName: null, homeKitId: 'classique',
            primaryColor: '#006341', secondaryColor: '#ffffff', detailColor: '#000000',
            balance: 0, supportersCount: 0, stadiumLevel: 1,
        }));
        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const dialog: HTMLDialogElement = fixture.nativeElement.querySelector('dialog');
        dialog.showModal = () => dialog.setAttribute('open', '');
        const page: HTMLElement = fixture.nativeElement;
        expect(!!page.querySelector('.competition-primary .cup-bracket')).toBe(primary);
        const trigger = page.querySelector<HTMLButtonElement>('.cup-panel .competition-open')!;
        if (primary) {
            const preview = page.querySelector('.competition-primary .cup-bracket[tabindex="0"]')!;
            expect(preview.querySelector('h3')?.textContent).toBe('Quarts de finale');
            expect(preview.querySelectorAll('.cup-row')).toHaveLength(4);
            expect(preview.querySelector('.cup-player')?.textContent).toContain('TAB 3 – 4');
            expect(trigger.compareDocumentPosition(preview) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        }
        trigger.click();
        fixture.detectChanges();

        const bracket: HTMLElement = dialog.querySelector('.cup-bracket')!;
        expect(dialog.open).toBe(true);
        expect(dialog.closest('app-competition-dialog.competition-cup')).not.toBeNull();
        expect(bracket.querySelector('img[src="/api/club-logos/541.png?size=64"]')).not.toBeNull();
        const slots = bracket.querySelectorAll('.slot');
        expect(slots).toHaveLength(7);
        expect(slots[0].querySelector('.is-player img')?.getAttribute('src')).toContain('logo-01-lion.png');
        expect([...slots[0].querySelectorAll('.score')].map(score => score.textContent)).toEqual(['0', '0']);
        expect(slots[0].querySelector('.is-winner .clipped-name')?.textContent).toBe('Union Nord');
        expect(slots[0].querySelector('.tie-note')?.textContent?.trim()).toBe('TAB 3–4');
        expect(slots[1].querySelector('.is-player .clipped-name')?.textContent).toBe('Malo FC');
        expect(slots[1].querySelectorAll('img')[1].getAttribute('src')).toContain('logo-01-lion.png');
        expect([...slots[1].querySelectorAll('.score')].map(score => score.textContent)).toEqual(['–', '–']);
        expect([...slots[2].querySelectorAll('img')].map(img => img.getAttribute('src')))
            .toEqual(['/images/club-generic.svg', '/images/club-generic.svg']);
        expect(slots[3].querySelectorAll('.unknown')).toHaveLength(2);
        expect(slots[3].querySelector('app-club-logo')).toBeNull();
        expect(api.getNationalCup).toHaveBeenCalledTimes(1);
        const focus = vi.spyOn(trigger, 'focus');
        dialog.removeAttribute('open');
        dialog.dispatchEvent(new Event('close'));
        fixture.detectChanges();
        expect(focus).toHaveBeenCalledOnce();
        expect(dialog.querySelector('.cup-bracket')).toBeNull();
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
        const ticket = page.querySelector('.next-match-panel');
        expect(ticket?.querySelector('.ticket-teams')?.textContent).toContain('Malo FC');
        expect(ticket?.querySelector('.ticket-teams')?.textContent).toContain('Union Nord');
        expect(ticket?.querySelector('time')?.getAttribute('datetime')).toBe('2026-08-15');
    }, 15_000);

    it('affiche une saison existante sans en recréer une', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('.season-badge')?.textContent).toContain('Saison 2026/27');
        expect(page.querySelector('.ticket-competition')?.textContent).toContain('Ligue pilote · J1');
        expect(page.querySelector('.start-season-button')).toBeNull();
        expect(api.initializeSeason).not.toHaveBeenCalled();
        expect(page.querySelector('.season-report-link')).toBeNull();
    });

    it('ouvre automatiquement août 2027 pour la deuxième saison', () => {
        api.getSeasonOverview.mockReturnValue(of({
            seasonId: 2,
            sportingFormat: 'LEGACY',
            startsOn: '2027-08-15',
            nextMatch: {
                ...match,
                matchId: 200,
                scheduledOn: '2027-08-15',
            },
            completed: false,
        }));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        // La deuxième saison est correctement identifiée.
        expect(page.querySelector('.season-badge')?.textContent)
            .toContain('Saison 2027/28');

        // Le calendrier doit ouvrir août 2027.
        expect(page.querySelector('#month-title')?.textContent)
            .toContain('août 2027');

        // Les rencontres de la nouvelle saison sont demandées.
        expect(api.getMatches)
            .toHaveBeenCalledWith('2027-08');

        // Le classement est rechargé.
        expect(api.getStandings)
            .toHaveBeenCalledTimes(1);

        // Le prochain match appartient à la nouvelle saison.
        expect(page.querySelector('.next-match-panel time')
            ?.getAttribute('datetime'))
            .toBe('2027-08-15');

        // Aucun nouveau calendrier n'est généré depuis Angular.
        expect(api.initializeSeason)
            .not.toHaveBeenCalled();
    });


    it('charge les matchs du mois choisi sans changer le prochain match', () => {
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

        const scheduledMatch: CareerCalendarMatch = {
            ...match,
            matchId: 2,
            competitionCode: 'NATIONAL_CUP',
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

        expect(matchButton.getAttribute('aria-expanded')).toBe('true');
        expect(page.querySelector('.match-popover-fixture')).not.toBeNull();
        expect(page.querySelector('.competition-primary .standings-panel')).not.toBeNull();

        page.querySelector<HTMLButtonElement>('.month-next')!.click();
        fixture.detectChanges();

        expect(api.getMatches).toHaveBeenLastCalledWith('2026-09');
        expect(page.querySelector('#month-title')?.textContent).toContain('septembre 2026');
        expect(page.querySelector('.calendar-match')).toBeNull();
        expect(page.querySelector('.match-popover-fixture')).toBeNull();
        expect(page.querySelector('.competition-primary .standings-panel')).not.toBeNull();
        expect(page.querySelector('.ticket-teams')?.textContent).toContain('Union Nord');
        expect(page.querySelector('#next-match-date')?.getAttribute('datetime')).toBe('2026-08-15');
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
        expect(api.initializeSeason).not.toHaveBeenCalled();
        expect(api.getStandings).toHaveBeenCalledTimes(1);
    });

    it('ouvre le direct une seule fois et ne simule pas le match depuis le calendrier', async () => {
        let finishNavigation!: (opened: boolean) => void;
        const navigation = new Promise<boolean>(resolve => {
            finishNavigation = resolve;
        });
        const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockReturnValue(navigation);
        api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();
        const page = fixture.nativeElement as HTMLElement;

        page.querySelector<HTMLButtonElement>('.month-next')!.click();
        fixture.detectChanges();

        const playButton = page.querySelector<HTMLButtonElement>('.play-match-button')!;
        playButton.click();
        playButton.click();
        fixture.detectChanges();

        expect(navigate).toHaveBeenCalledExactlyOnceWith(['/club/match', match.matchId]);
        expect(api.playMatch).not.toHaveBeenCalled();
        expect(playButton.disabled).toBe(true);

        finishNavigation(true);
        await fixture.whenStable();
        fixture.detectChanges();

        expect(playButton.disabled).toBe(false);
        expect(page.querySelector('#month-title')?.textContent).toContain('septembre 2026');
        expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
        expect(api.getStandings).toHaveBeenCalledTimes(1);
    });

    it.each(['annulée', 'rejetée'] as const)(
        'permet de réessayer si la navigation est %s',
        async failure => {
            const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
            if (failure === 'annulée') {
                navigate.mockResolvedValueOnce(false);
            } else {
                navigate.mockRejectedValueOnce(new Error('Navigation échouée'));
            }
            navigate.mockResolvedValueOnce(true);
            api.getSeasonOverview.mockReturnValue(of(seasonWith(match)));

            const fixture = TestBed.createComponent(ClubCalendar);
            fixture.detectChanges();
            const page = fixture.nativeElement as HTMLElement;
            const playButton = page.querySelector<HTMLButtonElement>('.play-match-button')!;

            playButton.click();
            await fixture.whenStable();
            fixture.detectChanges();

            expect(page.querySelector('.next-match-panel [role="alert"]')?.textContent)
                .toContain('Impossible d’ouvrir le match');
            expect(playButton.disabled).toBe(false);

            playButton.click();
            await fixture.whenStable();
            fixture.detectChanges();

            expect(navigate).toHaveBeenCalledTimes(2);
            expect(navigate).toHaveBeenLastCalledWith(['/club/match', match.matchId]);
            expect(page.querySelector('.next-match-panel [role="alert"]')).toBeNull();
            expect(api.playMatch).not.toHaveBeenCalled();
            expect(api.getSeasonOverview).toHaveBeenCalledTimes(1);
        },
    );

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
        expect(upcomingButton.querySelector('.calendar-match-score.is-pending')?.textContent?.trim()).toBe('–');

        playedButton.click();
        fixture.detectChanges();

        expect(page.querySelector('.match-popover-score strong')?.textContent)
            .toContain('0 – 0');
        expect(api.playMatch).not.toHaveBeenCalled();
    });

    it('charge les nouveaux points du club quand le joueur revient du match', async () => {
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

        const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('.standings-player th')?.textContent?.trim())
            .toBe('Malo FC');
        expect(page.querySelector('.standings-player .standing-points')?.textContent?.trim())
            .toBe('0');

        page.querySelector<HTMLButtonElement>('.play-match-button')!.click();
        await fixture.whenStable();

        expect(navigate).toHaveBeenCalledWith(['/club/match', match.matchId]);
        expect(api.getStandings).toHaveBeenCalledTimes(1);

        fixture.destroy();
        const returned = TestBed.createComponent(ClubCalendar);
        returned.detectChanges();
        const returnedPage = returned.nativeElement as HTMLElement;

        expect(api.getSeasonOverview).toHaveBeenCalledTimes(2);
        expect(api.getStandings).toHaveBeenCalledTimes(2);
        expect(returnedPage.querySelector('.standings-player .standing-points')?.textContent?.trim())
            .toBe('3');
        expect(returnedPage.querySelector('.ticket-competition')?.textContent).toContain('J2');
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
        expect(page.textContent).toContain('La saison est terminée !');
        expect(page.querySelector('.season-report-link')).not.toBeNull(); expect(page.querySelector('.calendar-match-score')?.textContent)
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
        expect(matchButton.querySelector('.calendar-match-competition')?.textContent).toContain('Coupe');

        matchButton.click();
        fixture.detectChanges();

        expect(page.querySelector('.match-popover-title')?.textContent).toContain('Coupe nationale · Quart');
        expect(page.querySelector('.match-popover-score strong')?.textContent).toContain('1 – 1');
        expect(page.querySelector('.match-popover-score small')?.textContent).toContain('4 – 3 t.a.b.');
        expect(page.querySelector('.match-popover-outcome')?.textContent).toContain('Éliminé');
        expect(page.querySelector('.match-popover-footer')?.textContent).toContain('À l’extérieur');
    });

    it('propose le bilan quand il n’y a plus de prochain match', () => {
        api.getSeasonOverview.mockReturnValue(
            of(seasonWith(null))
        );

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('.play-match-button')).toBeNull();

        const reportLink = page.querySelector<HTMLAnchorElement>(
            '.season-report-link'
        );

        expect(reportLink).not.toBeNull();
        expect(reportLink?.getAttribute('href'))
            .toBe('/club/season-report');
    });

    it('masque le bilan tant que la saison n’est pas clôturée', () => {
        api.getSeasonOverview.mockReturnValue(
            of(seasonWith(null, false))
        );

        const fixture = TestBed.createComponent(ClubCalendar);
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent)
            .toContain('Clôture des autres compétitions en cours.');

        expect(page.querySelector('.season-report-link'))
            .toBeNull();

        expect(page.querySelector('.play-match-button'))
            .toBeNull();
    });

});
