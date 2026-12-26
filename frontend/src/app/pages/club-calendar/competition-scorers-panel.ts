import { OverflowFocus } from '../../shared/overflow-focus';
import { Component, DestroyRef, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
    CareerCalendarApi,
    type CompetitionScorers,
    type ScorersCompetitionCode,
} from '../../core/calendar/career-calendar-api';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';

type ScorersState =
    | { kind: 'idle' | 'loading' | 'error' }
    | { kind: 'ready'; data: CompetitionScorers };

@Component({
    selector: 'app-competition-scorers-panel',
    imports: [OverflowFocus, ClubLogo],
    templateUrl: './competition-scorers-panel.html',
    styleUrl: './competition-scorers-panel.css',
})
export class CompetitionScorersPanel {
    readonly code = input.required<ScorersCompetitionCode>();
    readonly seasonId = input<number>();
    readonly detailsLabel = input.required<string>();
    private readonly api = inject(CareerCalendarApi);
    private readonly destroyRef = inject(DestroyRef);
    protected readonly showingScorers = signal(false);
    protected readonly state = signal<ScorersState>({ kind: 'idle' });

    protected showScorers(): void {
        this.showingScorers.set(true);
        if (this.state().kind === 'idle') this.load();
    }

    protected load(): void {
        if (this.state().kind === 'loading') return;
        this.state.set({ kind: 'loading' });
        const season = this.seasonId();
        const scorers = season === undefined
            ? this.api.getCompetitionScorers(this.code())
            : this.api.getCompetitionScorers(this.code(), season);
        scorers.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: data => this.state.set(season !== undefined &&
                (data.seasonId !== season || data.competitionCode !== this.code())
                ? { kind: 'error' } : { kind: 'ready', data }),
            error: () => this.state.set({ kind: 'error' }),
        });
    }
}
