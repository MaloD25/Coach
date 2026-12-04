import { ClubLogo, customClubLogoUrl } from '../../shared/components/club-logo/club-logo';
import { DatePipe } from '@angular/common';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { catchError, map, of, Subject, switchMap } from 'rxjs';

import {
    CareerCalendarApi,
    cupOutcomeLabel,
    matchRoundLabel,
    type CareerCalendarMatch,
    type CareerLeagueStanding,
    type CareerNextMatch,
    type CareerSeasonOverview,
} from '../../core/calendar/career-calendar-api';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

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

interface CupPreview {
    match: CareerNextMatch;
    label: string;
}

@Component({
    selector: 'app-club-calendar',
    imports: [ClubLogo, DatePipe, PrivateNavbar, RouterLink], templateUrl: './club-calendar.html',
    styleUrl: './club-calendar.css',
})
export class ClubCalendar implements OnInit {
    readonly matchRoundLabel = matchRoundLabel;
    readonly cupOutcomeLabel = cupOutcomeLabel;

    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly router = inject(Router);
    private readonly destroyRef = inject(DestroyRef);

    protected readonly club = signal<ClubResponse | null>(null);
    private readonly seasonStartsOn = signal('');
    private readonly monthRequests = new Subject<string>();
    private readonly standingsRequests = new Subject<void>();

    private readonly monthFormatter = new Intl.DateTimeFormat('fr-FR', {
        month: 'long',
        year: 'numeric',
        timeZone: 'UTC',
    });

    readonly state = signal<CalendarState>({ kind: 'loading' });
    readonly monthState = signal<MonthState>({ kind: 'loading' });
    readonly standingsState = signal<StandingsState>({ kind: 'loading' });
    protected readonly cupState = signal<CupState>({ kind: 'idle' });
    readonly month = signal('');
    readonly selectedMatch = signal<CareerCalendarMatch | null>(null);
    readonly playingMatch = signal(false);
    readonly playError = signal('');
    readonly weekdays = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];

    readonly clubName = computed(() => this.club()?.name ?? 'Mon club');

    readonly clubLogoUrl = computed(() => customClubLogoUrl(this.club()?.logoId));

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

    readonly cupPreview = computed<CupPreview | null>(() => {
        const view = this.state();
        if (view.kind !== 'ready') return null;

        if (view.match?.competitionCode === 'NATIONAL_CUP') {
            return { match: view.match, label: 'Prochain match' };
        }

        const monthView = this.monthState();
        if (monthView.kind !== 'ready') return null;

        const match = monthView.matches
            .filter(match => match.competitionCode === 'NATIONAL_CUP'
                && match.homeGoals == null && match.awayGoals == null)
            .sort((a, b) => a.scheduledOn.localeCompare(b.scheduledOn) || a.matchId - b.matchId)[0];

        return match ? { match, label: 'Match programmé ce mois-ci' } : null;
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

    protected loadCup(): void {
        const { kind } = this.cupState();
        if (kind === 'ready' || kind === 'loading') return;
        this.cupState.set({ kind: 'loading' });
        this.calendar.getNationalCup().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: matches => this.cupState.set({ kind: 'ready', matches }),
            error: () => this.cupState.set({ kind: 'error' }),
        });
    }

    protected isKnownAwayClub(match: CareerCalendarMatch): boolean {
        if (match.playerAtHome) return false;
        const overview = this.state();
        const month = this.monthState();
        return (overview.kind === 'ready' && overview.match?.matchId === match.matchId)
            || (month.kind === 'ready' && month.matches.some(own => own.matchId === match.matchId));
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
        this.seasonStartsOn.set(season.startsOn);

        const match = season.nextMatch;

        this.state.set({
            kind: 'ready',
            match,
            completed: season.completed,
        });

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
