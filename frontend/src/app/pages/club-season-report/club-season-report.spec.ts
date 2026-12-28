import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
    type ChampionsLeagueView,
    type EuropaLeagueView,
} from '../../core/calendar/champions-league';

import {
    CareerCalendarApi,
    type CareerSeasonReport,
    type CareerSeasonInitialization,
    type CareerPlayerGoals,
} from '../../core/calendar/career-calendar-api';

import { ClubApi } from '../../core/club/club-api';
import type { BallonOrView } from '../../core/calendar/ballon-or';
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
        getSeasonOverview: vi.fn(),
        getCurrentSeasonReport:
            vi.fn<CareerCalendarApi['getCurrentSeasonReport']>(),

        startNextSeason:
            vi.fn<CareerCalendarApi['startNextSeason']>(),
        prepareBallonOr:
            vi.fn<CareerCalendarApi['prepareBallonOr']>(),

        getSeasonScorers:
            vi.fn<CareerCalendarApi['getSeasonScorers']>(),

        getChampionsLeague:
            vi.fn<CareerCalendarApi['getChampionsLeague']>(),

        getEuropaLeague:
            vi.fn<CareerCalendarApi['getEuropaLeague']>(),
    };

    beforeEach(async () => {

        api.getCurrentSeasonReport.mockReset();

        api.getSeasonOverview.mockReset();
        api.startNextSeason.mockReset();
        api.prepareBallonOr.mockReset();

        api.getSeasonScorers.mockReset();
        api.getSeasonScorers.mockReturnValue(of([]));

        api.getChampionsLeague.mockReset();
        api.getChampionsLeague.mockReturnValue(of(null));

        api.getEuropaLeague.mockReset();
        api.getEuropaLeague.mockReturnValue(of(null));

        await TestBed.configureTestingModule({
            imports: [ClubSeasonReport],
            providers: [
                provideRouter([]),
                {
                    provide: CareerCalendarApi,
                    useValue: api,
                },
                {
                    provide: ClubApi,
                    useValue: {
                        getMyClub: () => of(null),
                    },
                },
            ],
        }).compileComponents();
    });

    // =====================================
    // CHARGEMENT DU BILAN
    // =====================================

    function renderReport() {
        const fixture = TestBed.createComponent(ClubSeasonReport);
        fixture.detectChanges();
        return fixture;
    }

    it('propose seulement les chapitres disponibles et conserve le retour au calendrier', () => {
        api.getCurrentSeasonReport.mockReturnValue(of(report));
        const page = renderReport().nativeElement as HTMLElement;
        const nav = page.querySelector('.chapters')!;
        expect(nav.textContent).toContain('Palmarès');
        expect(page.querySelectorAll('.european')).toHaveLength(2);
        expect(page.querySelectorAll('.pitch .line span')).toHaveLength(11);
        expect(page.querySelector('.pitch app-player-card')).toBeNull();
        expect(nav.textContent).not.toContain('Ballon d’Or');
        expect(nav.querySelector('a[href="/club/calendar"]')).not.toBeNull();
        expect(page.querySelector('.report-trophy-list')?.textContent).toContain('Ligue pilote');
    });

    it('affiche le chargement puis le vrai bilan', () => {

        const response = new Subject<CareerSeasonReport>();

        api.getCurrentSeasonReport.mockReturnValue(response);

        const fixture = renderReport();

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

        const fixture = renderReport();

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

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.querySelector('[role="alert"]'))
            .not.toBeNull();

        page.querySelector<HTMLButtonElement>('.report-feedback button')!.click();

        fixture.detectChanges();

        expect(page.textContent)
            .toContain('BILAN DE SAISON');

        expect(api.getCurrentSeasonReport)
            .toHaveBeenCalledTimes(2);
    });

    // =====================================
    // BILAN DE LIGUE EUROPA
    // =====================================

    it.each([
        {
            won: true,
            round: 'FINAL' as const,
            outcome: 'Vainqueur',
        },
        {
            won: false,
            round: 'FINAL' as const,
            outcome: 'Finaliste',
        },
        {
            won: false,
            round: 'SEMI_FINAL' as const,
            outcome: 'Demi-finaliste',
        },
        {
            won: false,
            round: 'QUARTER_FINAL' as const,
            outcome: 'Quart de finaliste',
        },
        {
            won: false,
            round: 'ROUND_OF_16' as const,
            outcome: 'Huitième de finaliste',
        },
    ])(
        'affiche le parcours de Ligue Europa : $outcome',
        ({ won, round, outcome }) => {

            const player = report.clubLeague;

            const opponent = {
                ...player,
                teamId: 20,
                teamName: 'Liverpool',
                playerControlled: false,
            };

            const otherChampion = {
                ...opponent,
                teamId: 30,
                teamName: 'AS Roma',
            };

            const winner = won ? player : opponent;

            const champion = round === 'FINAL'
                ? winner
                : otherChampion;

            const europe: EuropaLeagueView = {

                plan: {
                    competitionId: 2,
                    participants: [],
                    matchdays: [],
                },

                extraLeagueId: 135,

                teams: [
                    {
                        id: player.teamId,
                        name: player.teamName,
                        playerControlled: true,
                        clubLogoId: null,
                    },
                    {
                        id: opponent.teamId,
                        name: opponent.teamName,
                        playerControlled: false,
                        clubLogoId: 40,
                    },
                    {
                        id: otherChampion.teamId,
                        name: otherChampion.teamName,
                        playerControlled: false,
                        clubLogoId: null,
                    },
                ],

                results: [],

                nextMatch: null,

                knockout: {
                    champion,

                    ties: [{
                        round,
                        slot: 1,

                        matches: [{
                            key: {
                                round,
                                slot: 1,
                                leg: round === 'FINAL' ? 1 : 2,
                            },

                            home: player,
                            away: opponent,
                        }],

                        aggregate: null,

                        winner,
                    }],
                },
            };

            api.getCurrentSeasonReport.mockReturnValue(
                of({
                    ...report,

                    trophies: won
                        ? [...report.trophies, 'Ligue Europa']
                        : report.trophies,
                })
            );

            api.getEuropaLeague.mockReturnValue(
                of(europe)
            );

            const fixture = renderReport();

            const page = fixture.nativeElement as HTMLElement;

            const panel = page.querySelector<HTMLElement>(
                '[aria-labelledby="EUROPA_LEAGUE"]'
            );

            expect(panel).not.toBeNull();

            if (!panel) {
                throw new Error(
                    'Le panneau du bilan européen est introuvable.'
                );
            }

            expect(
                panel.querySelector('h2')?.textContent
            ).toContain('Ligue Europa');

            expect(
                panel.querySelector('.report-cup strong')
                    ?.textContent?.trim()
            ).toBe(outcome);

            expect(
                panel.querySelector('.report-winner')
                    ?.textContent
            ).toContain(champion.teamName);

            expect(
                panel.querySelector('h2 img')
                    ?.getAttribute('src')
            ).toBe(
                '/images/club-life/trophy-europa-league.webp'
            );

            const trophies = page.querySelector(
                '.report-trophies'
            );

            expect(trophies).not.toBeNull();

            expect(
                trophies?.textContent?.includes('Ligue Europa')
            ).toBe(won);

            expect(api.getEuropaLeague)
                .toHaveBeenCalledExactlyOnceWith(
                    report.seasonId
                );

            expect(api.getChampionsLeague)
                .toHaveBeenCalledExactlyOnceWith(
                    report.seasonId
                );
        }
    );

    // =====================================
    // BILAN DE LIGUE DES CHAMPIONS
    // =====================================

    it('affiche une élimination en phase de ligue de Ligue des champions', () => {

        const player = {
            ...report.clubLeague,
            position: 18,
        };

        const champion = {
            ...report.clubLeague,
            position: 1,
            teamId: 20,
            teamName: 'Real Madrid',
            playerControlled: false,
        };

        const europe: ChampionsLeagueView = {

            plan: {
                competitionId: 3,
                participants: [],
                matchdays: [],
            },

            teams: [
                {
                    id: player.teamId,
                    name: player.teamName,
                    playerControlled: true,
                    clubLogoId: null,
                },
                {
                    id: champion.teamId,
                    name: champion.teamName,
                    playerControlled: false,
                    clubLogoId: null,
                },
            ],

            results: [],

            table: {
                standings: [champion, player],
                complete: true,
            },

            knockout: {
                champion,
                ties: [],
            },
        };

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.getChampionsLeague.mockReturnValue(
            of(europe)
        );

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        const panel = page.querySelector<HTMLElement>(
            '[aria-labelledby="CHAMPIONS_LEAGUE"]'
        );

        expect(panel).not.toBeNull();

        if (!panel) {
            throw new Error(
                'Le panneau du bilan européen est introuvable.'
            );
        }

        expect(
            panel.querySelector('h2')?.textContent
        ).toContain('Ligue des champions');

        expect(
            panel.querySelector('.report-cup strong')
                ?.textContent?.trim()
        ).toBe('Éliminé en phase de ligue');

        expect(
            panel.querySelector('.report-winner')
                ?.textContent
        ).toContain('Real Madrid');

        expect(
            panel.querySelector('h2 img')
                ?.getAttribute('src')
        ).toBe(
            '/images/club-life/trophy-champions-league.webp'
        );

        expect(api.getChampionsLeague)
            .toHaveBeenCalledExactlyOnceWith(
                report.seasonId
            );
    });

    // =====================================
    // ABSENCE DE COMPÉTITION EUROPÉENNE
    // =====================================

    it('affiche la finale officielle sans attribuer un parcours au club absent', () => {
        const winner = { ...report.clubLeague, teamName: 'Union', playerControlled: false, clubLogoId: 40 };
        api.getCurrentSeasonReport.mockReturnValue(of(report));
        api.getEuropaLeague.mockReturnValue(of({
            plan: { competitionId: 3, participants: [], matchdays: [
                { round: 13, phase: 'FINAL', leg: 1, date: '2027-05-01' },
            ] },
            teams: [
                { id: 10, name: 'Union', playerControlled: false, clubLogoId: 40 },
                { id: 20, name: 'Paris', playerControlled: false, clubLogoId: 85 },
            ],
            results: [{ id: 3, round: 13, slot: 1, date: '2027-05-01', home: 10, away: 20,
                homeGoals: 1, awayGoals: 1, homeExtra: 0, awayExtra: 0, homePenalties: 5, awayPenalties: 4 }],
            knockout: { ties: [], champion: winner },
            nextMatch: null, extraLeagueId: null,
        }));
        const page = renderReport().nativeElement as HTMLElement;
        const chapter = page.querySelector('.europa')!;
        expect(chapter.textContent).toContain('Club non participant');
        expect(chapter.textContent).toContain('Union　1 – 1　Paris (5 – 4 t.a.b.)');
        expect(chapter.querySelector('.report-winner img')?.getAttribute('src')).toContain('/40.png');
        expect(page.querySelector('.european:not(.europa) button:disabled')).not.toBeNull();
    });

    it('conserve les deux chapitres sans inventer de parcours en l’absence de données', () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        expect(
            page.querySelector(
                '.european .report-cup'
            )
        ).toBeNull();

        expect(page.textContent)
            .toContain('BILAN DE SAISON');

        expect(
            page.querySelector('.start-next-season')
        ).not.toBeNull();

        expect(api.getChampionsLeague)
            .toHaveBeenCalledExactlyOnceWith(
                report.seasonId
            );

        expect(api.getEuropaLeague)
            .toHaveBeenCalledExactlyOnceWith(
                report.seasonId
            );
    });

    // =====================================
    // ERREUR DU BILAN EUROPÉEN
    // =====================================

    it('conserve le bilan national si le bilan européen échoue', () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.getEuropaLeague.mockReturnValue(
            throwError(() => ({ status: 500 }))
        );

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        expect(fixture.componentInstance.state())
            .toBe('ready');

        expect(page.textContent)
            .toContain('Impossible de charger le bilan européen.');

        expect(page.textContent)
            .toContain('BILAN DE SAISON');

        expect(
            page.querySelector(
                '.european .report-cup'
            )
        ).toBeNull();

        expect(
            page.querySelector('.start-next-season')
        ).not.toBeNull();
    });

    // =====================================
    // DÉMARRAGE DE LA SAISON SUIVANTE
    // =====================================

    it('conserve le bilan et empêche le passage de saison pendant la préparation du Ballon d’Or', () => {
        const preparation = new Subject<BallonOrView>();
        api.prepareBallonOr.mockReturnValue(preparation);
        api.startNextSeason.mockReturnValue(new Subject<CareerSeasonInitialization>());
        api.getCurrentSeasonReport.mockReturnValue(of({
            ...report,
            ballonOr: { status: 'NOT_PREPARED', snapshot: null, historicalWinner: null },
        }));
        const fixture = renderReport();
        const page = fixture.nativeElement as HTMLElement;
        const next = page.querySelector<HTMLButtonElement>('.start-next-season')!;
        expect(page.textContent).toContain('Coach FC');
        expect(page.textContent).toContain('Union Nord');
        expect(next.disabled).toBe(false);
        page.querySelector<HTMLButtonElement>('.ceremony-action')!.click();
        fixture.componentInstance.startNextSeason();
        fixture.detectChanges();
        expect(next.disabled).toBe(true);
        expect(api.startNextSeason).not.toHaveBeenCalled();

        preparation.next({ status: 'NO_ELIGIBLE_CANDIDATE', snapshot: null, historicalWinner: null });
        preparation.complete();
        fixture.detectChanges();
        expect(next.disabled).toBe(false);
        next.click();
        expect(api.startNextSeason).toHaveBeenCalledTimes(1);
    });

    it('ne démarre la saison suivante qu’une seule fois', async () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        const creation =
            new Subject<CareerSeasonInitialization>();

        api.startNextSeason.mockReturnValue(creation);

        const navigate = vi.spyOn(
            TestBed.inject(Router),
            'navigate'
        ).mockResolvedValue(true);

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        const button = page.querySelector<HTMLButtonElement>(
            '.start-next-season'
        )!;

        button.click();
        button.click();

        fixture.detectChanges();

        expect(api.startNextSeason)
            .toHaveBeenCalledTimes(1);

        expect(button.disabled).toBe(true);

        creation.next({
            seasonId: 2,
            created: true,
        });

        creation.complete();

        await fixture.whenStable();

        expect(navigate)
            .toHaveBeenCalledWith(['/club/calendar']);
    });

    it('permet de réessayer si la nouvelle saison est refusée', () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.startNextSeason.mockReturnValue(
            throwError(() => ({ status: 409 }))
        );

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        const button = page.querySelector<HTMLButtonElement>(
            '.start-next-season'
        )!;

        button.click();

        fixture.detectChanges();

        expect(page.querySelector('[role="alert"]')?.textContent)
            .toContain(
                'Impossible de démarrer la saison suivante'
            );

        expect(button.disabled).toBe(false);
    });

    // =====================================
    // STATISTIQUES INDIVIDUELLES
    // =====================================

    it('charge les buteurs de la saison du bilan', () => {

        const scorers: CareerPlayerGoals[] = [
            {
                playerId: 15,
                playerName: 'Attaquant test',
                goals: 8,
            },
        ];

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.getSeasonScorers.mockReturnValue(
            of(scorers)
        );

        const fixture = renderReport();

        expect(api.getSeasonScorers)
            .toHaveBeenCalledExactlyOnceWith(1);

        expect(fixture.componentInstance.scorers())
            .toEqual(scorers);

        expect(fixture.componentInstance.scorersState())
            .toBe('ready');
    });

    it('conserve le bilan si les statistiques des buteurs échouent', () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.getSeasonScorers.mockReturnValue(
            throwError(() => ({ status: 500 }))
        );

        const fixture = renderReport();

        expect(fixture.componentInstance.state())
            .toBe('ready');

        expect(fixture.componentInstance.scorersState())
            .toBe('error');

        expect(fixture.componentInstance.scorers())
            .toEqual([]);

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent)
            .toContain('BILAN DE SAISON');

        expect(page.textContent)
            .toContain('Coach FC');

        expect(page.textContent)
            .toContain('Impossible de charger les buteurs.');
    });

    it('affiche le classement des buteurs dans le bilan', () => {

        api.getCurrentSeasonReport.mockReturnValue(
            of(report)
        );

        api.getSeasonScorers.mockReturnValue(of([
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
        ]));

        const fixture = renderReport();

        const page = fixture.nativeElement as HTMLElement;

        expect(page.textContent)
            .toContain('Buteurs de ton club');

        expect(page.textContent)
            .toContain('Attaquant test');

        expect(page.textContent)
            .toContain('Milieu test');

        const rows = page.querySelectorAll('.report-scorer');

        expect(rows.length).toBe(2);

        expect(rows[0].textContent)
            .toContain('Attaquant test');

        expect(rows[0].textContent)
            .toContain('8');

        expect(rows[1].textContent)
            .toContain('Milieu test');

        expect(rows[1].textContent)
            .toContain('3');

        expect(page.querySelector('.report-scorers-note')?.textContent)
            .toContain('buts enregistrés en direct et en simulation rapide');
    });


    it.each(['refused', 'rejected'])('reprend uniquement la navigation après %s', async mode => {
        api.getCurrentSeasonReport.mockReturnValue(of(report));
        api.startNextSeason.mockReturnValue(of({ seasonId: 2, created: true }));
        const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
        if (mode === 'refused') navigate.mockResolvedValueOnce(false);
        else navigate.mockRejectedValueOnce(new Error('Navigation'));
        const fixture = renderReport();
        fixture.componentInstance.startNextSeason();
        await fixture.whenStable();
        expect(fixture.componentInstance.startingNextSeason()).toBe(false);
        fixture.componentInstance.startNextSeason();
        expect(navigate).toHaveBeenCalledTimes(2);
        expect(api.startNextSeason).toHaveBeenCalledTimes(1);
    });

    it('retrouve la nouvelle saison après perte de réponse', () => {
        api.getCurrentSeasonReport.mockReturnValue(of(report));
        api.startNextSeason.mockReturnValue(throwError(() => ({ status: 0 })));
        api.getSeasonOverview.mockReturnValueOnce(throwError(() => ({ status: 503 })))
            .mockReturnValue(of({ seasonId: 2 }));
        const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
        const fixture = renderReport();
        fixture.componentInstance.startNextSeason();
        expect(navigate).not.toHaveBeenCalled();
        fixture.componentInstance.startNextSeason();
        expect(navigate).toHaveBeenCalledWith(['/club/calendar']);
        expect(api.startNextSeason).toHaveBeenCalledTimes(1);
    });
});
