import { afterNextRender, ElementRef, Injector, viewChild, Component, computed, DestroyRef, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, map, of, switchMap } from 'rxjs';
import type { BallonOrClubPath, BallonOrPlace, BallonOrView } from '../../core/calendar/ballon-or';
import { ballonOrCard, formatBallonOrNumber } from '../../core/calendar/ballon-or-presentation';
import { CareerCalendarApi } from '../../core/calendar/career-calendar-api';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { ProfileSettings } from '../../core/profile/profile-settings';

const REVEAL_DELAYS = [1700, 3900, 6700];
const RANK_LABELS = ['Lauréat', '2e place', '3e place'];
const FINISH_LABELS: Record<NonNullable<BallonOrClubPath['finish']>, string> = {
    LEAGUE_PHASE: 'Éliminé en phase de ligue',
    ROUND_OF_16: 'Huitième de finale',
    QUARTER_FINAL: 'Quart de finale',
    SEMI_FINAL: 'Demi-finale',
    FINALIST: 'Finaliste',
    WINNER: 'Vainqueur',
};

@Component({
    selector: 'app-ballon-or-ceremony',
    imports: [PlayerCard],
    templateUrl: './ballon-or-ceremony.html',
    styleUrl: './ballon-or-ceremony.css',
})
export class BallonOrCeremony {
    readonly award = input.required<BallonOrView>();
    readonly seasonId = input.required<number>();
    readonly season = input.required<string>();
    readonly transitioning = input(false);
    readonly preparingChange = output<boolean>();

    private readonly stage = viewChild.required<ElementRef<HTMLDialogElement>>('stage');
    private readonly trigger = viewChild<ElementRef<HTMLButtonElement>>('trigger');
    private readonly injector = inject(Injector);
    private readonly api = inject(CareerCalendarApi);
    private readonly settings = inject(ProfileSettings);
    private readonly destroyRef = inject(DestroyRef);
    private readonly prepared = signal<BallonOrView | null>(null);
    private readonly lastRevealedRank = signal(4);
    private readonly timers: ReturnType<typeof setTimeout>[] = [];

    protected readonly view = computed(() => this.prepared() ?? this.award());
    protected readonly preparing = signal(false);
    protected readonly error = signal(false);
    protected readonly open = signal(false);
    protected readonly animateReveals = signal(false);
    protected readonly announcement = signal('');
    protected readonly selectedRank = signal(1);
    protected readonly complete = computed(() => this.lastRevealedRank() === 1);
    protected readonly podium = computed(() => {
        const places = this.view().snapshot?.podium ?? [];
        return [2, 1, 3].flatMap(rank => places.filter(place => place.rank === rank));
    });
    protected readonly selectedPlayer = computed(() => this.podium().find(place => place.rank === this.selectedRank()));
    protected readonly canOpen = computed(() =>
        this.view().status === 'NOT_PREPARED'
        || this.podium().length > 0
        || this.view().historicalWinner !== null,
    );
    protected readonly rankLabels = RANK_LABELS;
    protected readonly formatNumber = formatBallonOrNumber;
    protected readonly playerCard = ballonOrCard;

    constructor() {
        this.destroyRef.onDestroy(() => this.clearTimers());
    }

    protected activate(): void {
        if (this.transitioning() || this.preparing()) return;

        if (this.open()) {
            if (this.complete()) {
                this.dismiss();
            } else {
                this.revealAll();
            }
            return;
        }

        if (this.view().status === 'NOT_PREPARED') this.prepare();
        else this.beginCeremony();
    }

    protected dismiss(): void {
        this.clearTimers();
        if (!this.complete()) this.lastRevealedRank.set(4);
        this.open.set(false);
        this.animateReveals.set(false);
        this.announcement.set('');
        if (this.stage().nativeElement.open) this.stage().nativeElement.close();
        afterNextRender(() => this.trigger()?.nativeElement.focus(), { injector: this.injector });
    }

    protected revealed(place: BallonOrPlace): boolean {
        return place.rank >= this.lastRevealedRank();
    }

    protected selectPlayer(place: BallonOrPlace): void {
        if (!this.complete() || this.selectedRank() === place.rank) return;
        this.animateReveals.set(false);
        this.selectedRank.set(place.rank);
        this.announcement.set(`${RANK_LABELS[place.rank - 1]} : ${place.name}`);
    }

    protected pathLabel(path: BallonOrClubPath): string {
        if (path.position === 1) return '1er — Champion';
        if (path.position !== null) return `${path.position}e`;
        return path.finish ? FINISH_LABELS[path.finish] : 'Résultat indisponible';
    }

    protected readonly competitionRows = computed(() => {
        const player = this.selectedPlayer();
        if (!player) return [];
        const paths = this.view().clubPaths?.[player.teamId] ?? [];
        const goals = new Map<string, { name: string; goals: number }>();
        for (const line of player.byCompetition) {
            const competition = line.competition;
            if (!competition || !line.appearances || player.family === 'KEEPER') continue;
            const key = competition.foreignLeagueId == null
                ? competition.code : 'FOREIGN_LEAGUE:' + competition.foreignLeagueId;
            goals.set(key, { name: competition.name, goals: line.goals });
        }
        const rows = paths.map(path => ({
            code: path.code,
            name: path.name,
            result: this.pathLabel(path),
            goals: goals.get(path.code)?.goals,
        }));
        for (const [code, line] of goals) {
            if (!paths.some(path => path.code === code)) {
                rows.push({ code, name: line.name, result: '—', goals: line.goals });
            }
        }
        return rows;
    });

    private prepare(): void {
        const seasonId = this.seasonId();
        const retrying = this.error();
        this.error.set(false);
        this.preparing.set(true);
        this.preparingChange.emit(true);

        const read = () => this.api.getSeasonReport(seasonId).pipe(map(report => report.ballonOr));
        const post = () => this.api.prepareBallonOr(seasonId).pipe(catchError(() => read()));
        const request = retrying
            ? read().pipe(switchMap(view => view && view.status !== 'NOT_PREPARED' ? of(view) : post()))
            : post();

        request.pipe(
            catchError(() => of(undefined)),
            takeUntilDestroyed(this.destroyRef),
            finalize(() => {
                this.preparing.set(false);
                this.preparingChange.emit(false);
            }),
        ).subscribe(view => {
            if (!view || view.status === 'NOT_PREPARED') {
                this.error.set(true);
                return;
            }
            this.prepared.set(view);
            if (view.snapshot?.podium.length || view.historicalWinner) this.beginCeremony();
        });
    }

    private beginCeremony(): void {
        this.selectedRank.set(1);
        this.open.set(true);
        afterNextRender(() => {
            if (this.open()) this.stage().nativeElement.showModal();
        }, { injector: this.injector });
        if (this.complete()) return;

        if (!this.podium().length || this.settings.reducedMotion() || !this.settings.value().ballonOrAnimation) {
            this.revealAll();
            return;
        }

        this.animateReveals.set(true);
        const places = [...this.podium()].sort((a, b) => b.rank - a.rank);
        places.forEach((place, index) => {
            this.timers.push(setTimeout(() => {
                this.lastRevealedRank.set(place.rank);
                this.announcement.set(`${RANK_LABELS[place.rank - 1]} : ${place.name}`);
            }, REVEAL_DELAYS[index]));
        });
    }

    private revealAll(): void {
        this.clearTimers();
        this.animateReveals.set(false);
        this.lastRevealedRank.set(1);
        const name = this.selectedPlayer()?.name ?? this.view().historicalWinner?.name;
        if (name) this.announcement.set(`Ballon d’Or : ${name}`);
    }

    private clearTimers(): void {
        this.timers.splice(0).forEach(timer => clearTimeout(timer));
    }
}
