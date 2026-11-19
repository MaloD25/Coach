import { DatePipe } from '@angular/common';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, map, of, Subject, switchMap } from 'rxjs';

import {
    CareerCalendarApi,
    cupOutcomeLabel,
    matchRoundLabel,
    type CareerCalendarMatch,
    type CareerLeagueStanding,
    type CareerMatchResult,
    type CareerNextMatch,
    type CareerSeasonOverview,
} from '../../core/calendar/career-calendar-api';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

type CalendarState =
    | { kind: 'loading' }
    | { kind: 'no-season' }
    | { kind: 'starting' }
    | { kind: 'ready'; match: CareerNextMatch | null }
    | { kind: 'error'; message: string };

type MonthState =
    | { kind: 'loading' }
    | { kind: 'ready'; matches: CareerCalendarMatch[] }
    | { kind: 'error' };

type StandingsState =
    | { kind: 'loading' }
    | { kind: 'ready'; rows: CareerLeagueStanding[] }
    | { kind: 'error' };

@Component({
    selector: 'app-club-calendar',
    imports: [DatePipe, PrivateNavbar],
    templateUrl: './club-calendar.html',
    styleUrl: './club-calendar.css',
})
export class ClubCalendar implements OnInit {
    readonly matchRoundLabel = matchRoundLabel;
    readonly cupOutcomeLabel = cupOutcomeLabel;
    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly club = signal<ClubResponse | null>(null);
    private readonly monthRequests = new Subject<string>();
    private readonly standingsRequests = new Subject<void>();

    private readonly clubLogos: Readonly<Record<string, string>> = {
        lion: '/images/club-creation/logos/logo-01-lion.png',
        montagne: '/images/club-creation/logos/logo-02-montagne.png',
        tour: '/images/club-creation/logos/logo-03-tour.png',
    };

    private readonly monthFormatter = new Intl.DateTimeFormat('fr-FR', {
        month: 'long',
        year: 'numeric',
        timeZone: 'UTC',
    });

    readonly state = signal<CalendarState>({ kind: 'loading' });
    readonly monthState = signal<MonthState>({ kind: 'loading' });
    readonly standingsState = signal<StandingsState>({ kind: 'loading' });
    readonly month = signal('');
    readonly selectedMatch = signal<CareerCalendarMatch | null>(null);
    readonly playingMatch = signal(false);
    readonly playError = signal('');
    readonly lastPlayed = signal<{
        match: CareerNextMatch;
        result: CareerMatchResult;
    } | null>(null);
    readonly weekdays = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];

    readonly clubName = computed(() => this.club()?.name ?? 'Mon club');

    readonly clubLogoUrl = computed(() => {
        const logoId = this.club()?.logoId;
        return logoId ? this.clubLogos[logoId] ?? null : null;
    });

    readonly monthLabel = computed(() => {
        const month = this.month();
        return month ? this.monthFormatter.format(new Date(`${month}-01T00:00:00Z`)) : '';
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

        this.loadNextMatch();
    }

    loadNextMatch(): void {
        if (this.state().kind === 'starting') return;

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

    loadStandings(): void {
        this.standingsState.set({ kind: 'loading' });
        this.standingsRequests.next();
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

    playNextMatch(): void {
        const view = this.state();

        if (view.kind !== 'ready' || !view.match || this.playingMatch()) {
            return;
        }

        const match = view.match;

        this.playingMatch.set(true);
        this.playError.set('');

        this.calendar.playMatch(match.matchId)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.playingMatch.set(false)),
            )
            .subscribe({
                next: result => {
                    this.lastPlayed.set({ match, result });
                    this.loadNextMatch();
                    this.reloadMonth();
                },
                error: () => this.playError.set(
                    'Impossible de jouer le match. Réessaie.',
                ),
            });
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
        const match = season.nextMatch;
        this.state.set({ kind: 'ready', match });

        if (!this.month()) {
            const referenceDate = match?.scheduledOn ?? season.startsOn;
            this.openMonth(referenceDate.slice(0, 7));
        }

        this.loadStandings();
    }

    private openMonth(month: string): void {
        this.month.set(month);
        this.selectedMatch.set(null);
        this.monthState.set({ kind: 'loading' });
        this.monthRequests.next(month);
    }
}