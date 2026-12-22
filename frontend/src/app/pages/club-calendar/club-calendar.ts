import { LEAGUE_TROPHIES } from '../../core/calendar/league-trophies';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import {
    catchError,
    forkJoin,
    finalize,
    map,
    of,
    Subject,
    switchMap,
} from 'rxjs';
import {
    CareerCalendarApi,
    cupOutcomeLabel,
    cupWinnerSide,
    matchRoundLabel,
    matchVenueLabel,
    type CareerCalendarMatch,
    type CareerLeagueStanding,
    type CareerNextMatch,
    type CareerSeasonOverview,
    type SportingBoundary,
    type SportingSeasonFormat,
} from '../../core/calendar/career-calendar-api';
import { continueSportingSeason } from '../../core/calendar/sporting-progression';
import {
    CHAMPIONS_LEAGUE,
    EUROPA_LEAGUE,
    europeanCompetitionImage,
    isEuropeanCompetition,
    KNOCKOUT_ROUNDS,
    type ChampionsLeagueView,
    type EuropaLeagueView,
} from '../../core/calendar/champions-league';
import { competitionTheme } from '../../core/calendar/competition-theme';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { CompetitionDialog } from '../../shared/components/competition-dialog/competition-dialog';
import { CompetitionScorersPanel } from './competition-scorers-panel';
import type { ScorersCompetitionCode } from '../../core/calendar/career-calendar-api';
import { CompetitionBracket, type BracketRound, type BracketTie } from '../../shared/components/competition-bracket/competition-bracket';
import { ChampionsLeaguePanel } from './champions-league-panel';

type CalendarState =
    | { kind: 'loading' }
    | { kind: 'no-season' }
    | { kind: 'starting' }
    | {
        kind: 'ready';
        match: CareerNextMatch | null;
        completed: boolean;
    }
    | { kind: 'error'; message: string };

type MonthState =
    | { kind: 'loading' }
    | { kind: 'ready'; matches: CareerCalendarMatch[] }
    | { kind: 'error' };

type CupState =
    | { kind: 'idle' | 'loading' | 'error' }
    | { kind: 'ready'; matches: CareerCalendarMatch[] };

type StandingsState =
    | { kind: 'loading' }
    | { kind: 'ready'; rows: CareerLeagueStanding[] }
    | { kind: 'error' };

type EuropeState =
    | { kind: 'loading' | 'disabled' | 'absent' | 'error' }
    | {
        kind: 'ready';
        competitionCode: typeof CHAMPIONS_LEAGUE;
        view: ChampionsLeagueView;
    }
    | {
        kind: 'ready';
        competitionCode: typeof EUROPA_LEAGUE;
        view: EuropaLeagueView;
    };

const COMPETITION_PANELS = ['league', 'cup', 'europe'] as const;
type CompetitionPanel = typeof COMPETITION_PANELS[number];

const CUP_ROUNDS = [
    { round: 1, label: 'Quarts de finale', slots: 4 },
    { round: 2, label: 'Demi-finales', slots: 2 },
    { round: 3, label: 'Finale', slots: 1 },
] as const;

function cupRounds(format: SportingSeasonFormat) {
    if (format === 'LEGACY') return CUP_ROUNDS;
    return [
        { round: 1, label: 'Tour préliminaire', slots: format === 'FULL_18' ? 2 : 4 },
        { round: 2, label: 'Huitièmes de finale', slots: 8 },
        ...CUP_ROUNDS.map(round => ({ ...round, round: round.round + 2 })),
    ];
}

@Component({
    selector: 'app-club-calendar',
    host: { 'data-coach-theme': 'master' },
    imports: [ClubLogo, DatePipe, NgTemplateOutlet, PrivateNavbar, RouterLink, ChampionsLeaguePanel,
        CompetitionDialog, CompetitionBracket, CompetitionScorersPanel],
    templateUrl: './club-calendar.html',
    styleUrls: [
        './club-calendar.css',
        './match-ticket.css',
    ],
})
export class ClubCalendar implements OnInit {
    readonly matchRoundLabel = matchRoundLabel;
    readonly matchVenueLabel = matchVenueLabel;
    readonly cupOutcomeLabel = cupOutcomeLabel;
    protected readonly championsLeague = CHAMPIONS_LEAGUE;
    protected readonly europaLeague = EUROPA_LEAGUE;
    protected readonly isEuropeanCompetition = isEuropeanCompetition;

    protected readonly competitionImage = europeanCompetitionImage;
    protected readonly competitionTheme = competitionTheme;
    protected readonly leagueTrophy = computed(() => {
        const image = LEAGUE_TROPHIES[this.club()?.country ?? ''];
        return image ? '/images/club-life/' + image : null;
    });
    protected readonly leagueTheme = competitionTheme('PILOT_LEAGUE');
    protected readonly cupTheme = competitionTheme('NATIONAL_CUP');

    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly router = inject(Router);
    private readonly destroyRef = inject(DestroyRef);
    private readonly singleColumn = globalThis.matchMedia?.('(max-width: 959px)');
    protected readonly ticketFirst = signal(this.singleColumn?.matches ?? false);

    protected readonly club = signal<ClubResponse | null>(null);
    private readonly seasonStartsOn = signal('');
    private readonly activeSeasonId = signal<number | null>(null);
    protected readonly sportingFormat = signal<SportingSeasonFormat>('LEGACY');
    protected readonly sportingBoundary = signal<SportingBoundary | null>(null);
    protected readonly progressing = signal(false);
    protected readonly progressError = signal('');
    private readonly monthRequests = new Subject<string>();
    private readonly standingsRequests = new Subject<void>();
    private readonly europeRequests = new Subject<void>();
    private readonly monthFormatter = new Intl.DateTimeFormat('fr-FR', {
        month: 'long',
        year: 'numeric',
        timeZone: 'UTC',
    });

    readonly state = signal<CalendarState>({ kind: 'loading' });
    protected readonly primaryCompetition = computed<CompetitionPanel>(() => {
        const state = this.state();
        const code = state.kind === 'ready' ? state.match?.competitionCode : undefined;
        if (code === 'NATIONAL_CUP') return 'cup';
        if (code && isEuropeanCompetition(code)) return 'europe';
        return 'league';
    });
    protected readonly secondaryCompetitions = computed(() =>
        COMPETITION_PANELS.filter(panel => panel !== this.primaryCompetition()));
    protected readonly primaryEuropeTab = computed(() => {
        const state = this.state();
        const match = state.kind === 'ready' ? state.match : null;
        return match?.competitionCode === CHAMPIONS_LEAGUE && match.round < KNOCKOUT_ROUNDS[0].firstRound
            ? 'league' : 'knockout';
    });
    readonly monthState = signal<MonthState>({ kind: 'loading' });
    readonly standingsState = signal<StandingsState>({ kind: 'loading' });
    protected standingsPreview(
        rows: CareerLeagueStanding[],
    ): CareerLeagueStanding[] {

        const visibleRows = 9;

        const playerIndex = rows.findIndex(
            row => row.playerControlled
        );

        if (playerIndex === -1) {
            return rows.slice(0, visibleRows);
        }

        const start = Math.max(
            0,
            Math.min(
                playerIndex - Math.floor(visibleRows / 2),
                rows.length - visibleRows
            )
        );

        return rows.slice(start, start + visibleRows);
    }
    protected readonly cupState = signal<CupState>({ kind: 'idle' });
    protected readonly europeState = signal<EuropeState>({ kind: 'loading' });
    protected readonly europeName = computed(() => {
        const state = this.europeState();

        if (state.kind !== 'ready') {
            return 'Europe';
        }

        return state.competitionCode === CHAMPIONS_LEAGUE
            ? 'Ligue des champions'
            : 'Ligue Europa';
    });

    protected readonly europeImage = computed(() => {
        const state = this.europeState();

        return state.kind === 'ready'
            ? this.competitionImage(state.competitionCode)
            : null;
    });
    protected readonly activeCompetition = signal<CompetitionPanel | null>(null);
    protected readonly dialogCompetitionCodes = computed<readonly ScorersCompetitionCode[]>(() => {
        switch (this.activeCompetition()) {
            case 'league': return ['PILOT_LEAGUE'];
            case 'cup': return ['NATIONAL_CUP'];
            case 'europe': {
                const europe = this.europeState();
                return europe.kind === 'ready' ? [europe.competitionCode] : [];
            }
            default: return [];
        }
    });
    protected readonly europeTheme = computed(() => {
        const state = this.europeState();
        return competitionTheme(state.kind === 'ready' ? state.competitionCode : null);
    });
    protected readonly dialogTheme = computed(() => {
        switch (this.activeCompetition()) {
            case 'league': return this.leagueTheme;
            case 'cup': return this.cupTheme;
            case 'europe': return this.europeTheme();
            default: return competitionTheme();
        }
    });
    protected readonly leagueFixtures = signal<CupState>({ kind: 'idle' });
    protected readonly leagueRounds = computed(() => this.rounds(this.leagueFixtures()));
    protected readonly cupBracket = computed<BracketRound[]>(() => {
        const rounds = this.rounds(this.cupState());
        return cupRounds(this.sportingFormat()).map(({ round, label, slots }) => {
            const matches = rounds.find(group => group.round === round)?.matches ?? [];
            return {
                label,
                // L'API ordonne déjà les matchs par emplacement dans chaque tour.
                ties: Array.from({ length: slots }, (_, index) => this.cupTie(matches[index])),
            };
        });
    });
    protected readonly currentCupRound = computed(() => {
        const round = this.cupPreview()?.round;
        const index = cupRounds(this.sportingFormat()).findIndex(item => item.round === round);
        return this.cupBracket()[index];
    });

    protected readonly leagueName = computed(() => this.leagueRounds()[0]?.matches[0]?.competitionName
        ?? 'Championnat');

    protected readonly europeanPreview = computed<CareerNextMatch | null>(() => {
        const state = this.europeState();

        if (state.kind !== 'ready') return null;

        const { teams, results } = state.view;

        const player = teams.find(
            team => team.playerControlled
        );

        if (!player) return null;

        const next = results
            .filter(match =>
                match.homeGoals == null
                && match.awayGoals == null
                && (
                    match.home === player.id
                    || match.away === player.id
                )
            )
            .sort((a, b) =>
                a.date.localeCompare(b.date)
                || a.round - b.round
            )[0];

        if (!next) return null;

        const home = teams.find(team => team.id === next.home);
        const away = teams.find(team => team.id === next.away);

        if (!home || !away) return null;

        return {
            matchId: next.id,
            round: next.round,
            scheduledOn: next.date,
            competitionCode: state.competitionCode,
            competitionName: this.europeName(),
            homeTeam: home.name,
            awayTeam: away.name,
            homeClubLogoId: home.clubLogoId,
            awayClubLogoId: away.clubLogoId,
            playerAtHome: next.home === player.id,
            playerAtAway: next.away === player.id,
        };
    });
    protected readonly europeSummary = computed(() => {
        const state = this.europeState();

        if (state.kind === 'disabled') {
            return 'Compétitions européennes indisponibles.';
        }

        if (state.kind === 'loading') {
            return 'Chargement…';
        }

        if (state.kind === 'error') {
            return 'Impossible de charger la compétition européenne.';
        }

        if (
            state.kind !== 'ready'
            || !state.view.teams.some(team => team.playerControlled)
        ) {
            return 'Club non qualifié pour cette édition.';
        }

        if (state.view.knockout?.champion) {
            return 'Compétition terminée.';
        }

        const playedTies = state.view.knockout?.ties.filter(tie =>
            tie.matches.some(match =>
                match.home.playerControlled
                || match.away.playerControlled
            )
        ) ?? [];

        const eliminatedInKnockout = playedTies.some(
            tie => tie.winner && !tie.winner.playerControlled
        );

        if (eliminatedInKnockout) {
            return 'Club éliminé.';
        }

        if (state.competitionCode === CHAMPIONS_LEAGUE) {
            const player = state.view.table.standings.find(
                team => team.playerControlled
            );

            if (
                state.view.table.complete
                && (player?.position ?? Infinity) > 16
            ) {
                return 'Club éliminé.';
            }
        }

        return 'Prochain adversaire à déterminer.';
    });
    readonly month = signal('');
    readonly selectedMatch = signal<CareerCalendarMatch | null>(null);
    readonly playingMatch = signal(false);
    readonly playError = signal('');
    readonly weekdays = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];

    readonly clubName = computed(() => this.club()?.name ?? 'Mon club');


    readonly seasonLabel = computed(() => {
        const year = this.seasonStartsOn().slice(0, 4);
        if (!/^\d{4}$/.test(year)) return 'Saison en cours';

        const endYear = String(Number(year) + 1).slice(-2);
        return `Saison ${year}/${endYear}`;
    });

    readonly monthLabel = computed(() => {
        const month = this.month();
        return month ? this.monthFormatter.format(new Date(`${month}-01T00:00:00Z`)) : '';
    });

    readonly cupPreview = computed<CareerNextMatch | null>(() => {
        const view = this.state();
        if (view.kind !== 'ready') return null;

        if (view.match?.competitionCode === 'NATIONAL_CUP') {
            return view.match;
        }

        const cup = this.cupState();
        if (cup.kind !== 'ready') return null;
        const match = cup.matches
            .filter(match => (match.playerAtHome || match.playerAtAway)
                && match.homeGoals == null && match.awayGoals == null)
            .sort((a, b) => a.scheduledOn.localeCompare(b.scheduledOn) || a.matchId - b.matchId)[0];
        return match ?? null;
    });

    readonly days = computed(() => {
        const month = this.month();
        if (!month) return [];

        const first = new Date(`${month}-01T00:00:00Z`);
        const startOffset = (first.getUTCDay() + 6) % 7;
        const last = new Date(first);
        last.setUTCMonth(last.getUTCMonth() + 1, 0);

        const view = this.monthState();
        const matchesByDate = new Map<string, CareerCalendarMatch[]>();

        if (view.kind === 'ready') {
            for (const match of view.matches) {
                const matches = matchesByDate.get(match.scheduledOn) ?? [];
                matches.push(match);
                matchesByDate.set(match.scheduledOn, matches);
            }
        }

        const cellCount = Math.ceil((startOffset + last.getUTCDate()) / 7) * 7;

        return Array.from({ length: cellCount }, (_, index) => {
            const date = new Date(first);
            date.setUTCDate(1 - startOffset + index);

            const iso = date.toISOString().slice(0, 10);

            return {
                iso,
                number: date.getUTCDate(),
                inMonth: date.getUTCMonth() === first.getUTCMonth(),
                matches: matchesByDate.get(iso) ?? [],
            };
        });
    });

    ngOnInit(): void {
        const reorder = (event: MediaQueryListEvent) => this.ticketFirst.set(event.matches);
        this.singleColumn?.addEventListener('change', reorder);
        this.destroyRef.onDestroy(() => this.singleColumn?.removeEventListener('change', reorder));

        this.clubs.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => this.club.set(club),
                error: () => this.club.set(null),
            });

        this.monthRequests.pipe(
            switchMap(month => this.calendar.getMatches(month).pipe(
                map((matches): MonthState => ({ kind: 'ready', matches })),
                catchError(() => of<MonthState>({ kind: 'error' })),
            )),
            takeUntilDestroyed(this.destroyRef),
        ).subscribe(view => this.monthState.set(view));

        this.standingsRequests.pipe(
            switchMap(() => this.calendar.getStandings().pipe(
                map((rows): StandingsState => ({ kind: 'ready', rows })),
                catchError(() => of<StandingsState>({ kind: 'error' })),
            )),
            takeUntilDestroyed(this.destroyRef),
        ).subscribe(view => this.standingsState.set(view));

        this.europeRequests.pipe(
            switchMap(() => forkJoin({
                features: this.calendar.getFeatures(),

                champions: this.calendar.getChampionsLeague().pipe(
                    catchError(() => of('error' as const))
                ),

                europa: this.calendar.getEuropaLeague().pipe(
                    catchError(() => of('error' as const))
                ),
            }).pipe(
                map(({ features, champions, europa }): EuropeState => {

                    if (
                        champions !== 'error'
                        && champions?.teams.some(
                            team => team.playerControlled
                        )
                    ) {
                        return {
                            kind: 'ready',
                            competitionCode: CHAMPIONS_LEAGUE,
                            view: champions,
                        };
                    }

                    if (
                        europa !== 'error'
                        && europa?.teams.some(
                            team => team.playerControlled
                        )
                    ) {
                        return {
                            kind: 'ready',
                            competitionCode: EUROPA_LEAGUE,
                            view: europa,
                        };
                    }

                    if (
                        champions === 'error'
                        || europa === 'error'
                    ) {
                        return { kind: 'error' };
                    }

                    if (
                        !features.championsLeagueEnabled
                        && !features.europaLeagueEnabled
                    ) {
                        return { kind: 'disabled' };
                    }

                    return { kind: 'absent' };
                }),

                catchError(() => of<EuropeState>({
                    kind: 'error',
                })),
            )),

            takeUntilDestroyed(this.destroyRef),

        ).subscribe(view => this.europeState.set(view));

        this.loadNextMatch();
    }

    loadNextMatch(): void {
        if (this.state().kind === 'starting' || this.progressing()) return;

        this.state.set({ kind: 'loading' });

        this.calendar.getSeasonOverview()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: season => {
                    if (season) {
                        this.showSeason(season);
                    } else {
                        this.state.set({ kind: 'no-season' });
                    }
                },
                error: () => this.state.set({
                    kind: 'error',
                    message: 'Impossible de charger la saison.',
                }),
            });
    }

    protected continueSeason(): void {
        const seasonId = this.activeSeasonId();
        if (seasonId === null || this.progressing() || this.sportingFormat() === 'LEGACY') return;

        this.progressError.set('');
        this.progressing.set(true);
        continueSportingSeason(this.calendar, seasonId).pipe(
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.progressing.set(false)),
        ).subscribe({
            next: boundary => this.sportingBoundary.set(boundary),
            error: () => {
                this.refreshSportingViews();
                this.progressError.set('Impossible de poursuivre la saison. Réessaie.');
            },
            complete: () => {
                if (!this.destroyRef.destroyed) this.refreshSportingViews();
            },
        });
    }

    private refreshSportingViews(): void {
        this.progressing.set(false);
        this.reloadMonth();
        this.loadNextMatch();
    }

    loadStandings(): void {
        this.standingsState.set({ kind: 'loading' });
        this.standingsRequests.next();
    }

    protected openPrimaryPanel(event: MouseEvent, primary: boolean): void {
        if (!primary || !(event.target instanceof Element) || event.target.closest('button, a')) return;
        const panel = event.currentTarget as HTMLElement;
        const trigger = panel.querySelector<HTMLButtonElement>('.competition-open');
        trigger?.focus();
        trigger?.click();
    }

    protected openCompetition(kind: CompetitionPanel, dialog: CompetitionDialog, trigger: HTMLElement): void {
        this.activeCompetition.set(kind);
        if (kind === 'league') this.loadLeagueFixtures();
        if (kind === 'cup') this.loadCup();
        dialog.open(trigger);
    }

    protected loadLeagueFixtures(): void {
        const { kind } = this.leagueFixtures();
        if (kind === 'ready' || kind === 'loading') return;
        this.leagueFixtures.set({ kind: 'loading' });
        this.calendar.getLeagueMatches().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: matches => this.leagueFixtures.set({ kind: 'ready', matches }),
            error: () => this.leagueFixtures.set({ kind: 'error' }),
        });
    }

    private cupTie(match: CareerCalendarMatch | undefined): BracketTie | null {
        if (!match) return null;
        const winner = cupWinnerSide(match);
        const { homeGoals, awayGoals, homePenalties, awayPenalties } = match;
        return {
            teams: [
                { name: match.homeTeam, clubLogoId: match.homeClubLogoId, playerControlled: match.playerAtHome },
                { name: match.awayTeam, clubLogoId: match.awayClubLogoId, playerControlled: match.playerAtAway },
            ],
            score: homeGoals != null && awayGoals != null ? [homeGoals, awayGoals] : null,
            penalties: homePenalties != null && awayPenalties != null ? [homePenalties, awayPenalties] : null,
            winner: winner == null ? null : winner === 'home' ? 0 : 1,
        };
    }

    private rounds(state: CupState) {
        const groups = new Map<number, CareerCalendarMatch[]>();
        for (const match of state.kind === 'ready' ? state.matches : []) {
            const group = groups.get(match.round) ?? [];
            group.push(match);
            groups.set(match.round, group);
        }
        return [...groups].map(([round, matches]) => ({ round, matches }));
    }

    protected loadCup(): void {
        const { kind } = this.cupState();
        if (kind === 'ready' || kind === 'loading') return;
        this.cupState.set({ kind: 'loading' });
        this.calendar.getNationalCup().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: matches => this.cupState.set({ kind: 'ready', matches }),
            error: () => this.cupState.set({ kind: 'error' }),
        });
    }

    startSeason(): void {
        if (this.state().kind !== 'no-season') return;

        this.state.set({ kind: 'starting' });

        this.calendar.initializeSeason()
            .pipe(
                switchMap(() => this.calendar.getSeasonOverview()),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe({
                next: season => {
                    if (season) {
                        this.showSeason(season);
                    } else {
                        this.state.set({
                            kind: 'error',
                            message: 'La saison n’a pas été trouvée après son initialisation.',
                        });
                    }
                },
                error: () => this.state.set({
                    kind: 'error',
                    message: 'Impossible de terminer le démarrage de la saison.',
                }),
            });
    }

    async playNextMatch(): Promise<void> {
        const view = this.state();
        if (view.kind !== 'ready' || !view.match || this.playingMatch()) return;

        this.playingMatch.set(true);
        this.playError.set('');

        try {
            const opened = await this.router.navigate(['/club/match', view.match.matchId]);

            if (!opened) {
                this.playError.set('Impossible d’ouvrir le match. Réessaie.');
            }
        } catch {
            this.playError.set('Impossible d’ouvrir le match. Réessaie.');
        } finally {
            this.playingMatch.set(false);
        }
    }

    changeMonth(offset: number): void {
        const month = this.month();
        if (!month) return;

        const date = new Date(`${month}-01T00:00:00Z`);
        date.setUTCMonth(date.getUTCMonth() + offset);

        this.openMonth(date.toISOString().slice(0, 7));
    }

    reloadMonth(): void {
        const month = this.month();
        if (month) this.openMonth(month);
    }

    private showSeason(season: CareerSeasonOverview): void {
        this.activeSeasonId.set(season.seasonId);
        this.sportingFormat.set(season.sportingFormat);
        this.sportingBoundary.set(null);
        this.leagueFixtures.set({ kind: 'idle' });
        this.cupState.set({ kind: 'idle' });
        this.loadCup();
        this.seasonStartsOn.set(season.startsOn);

        const match = season.nextMatch;

        this.state.set({
            kind: 'ready',
            match,
            completed: season.completed,
        });

        if (!this.month() && (season.sportingFormat === 'LEGACY' || match || season.completed)) {
            const referenceDate = match?.scheduledOn ?? season.startsOn;
            this.openMonth(referenceDate.slice(0, 7));
        }
        if (season.sportingFormat !== 'LEGACY' && !match && !season.completed) {
            this.calendar.getSportingBoundary(season.seasonId).pipe(
                takeUntilDestroyed(this.destroyRef),
            ).subscribe({
                next: boundary => {
                    this.sportingBoundary.set(boundary);
                    if (!this.month()) this.openMonth((boundary.date ?? season.startsOn).slice(0, 7));
                },
                error: () => {
                    this.progressError.set('Impossible de charger la progression. Réessaie.');
                    if (!this.month()) this.openMonth(season.startsOn.slice(0, 7));
                },
            });
        }

        this.loadStandings();
        this.europeState.set({ kind: 'loading' });
        this.europeRequests.next();
    }

    private openMonth(month: string): void {
        this.month.set(month);
        this.selectedMatch.set(null);
        this.monthState.set({ kind: 'loading' });
        this.monthRequests.next(month);
    }
}
