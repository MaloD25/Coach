import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { map, of, switchMap, type Observable } from 'rxjs';
import { CareerCalendarApi, type CareerLeagueStanding, type ScorersCompetitionCode } from '../../core/calendar/career-calendar-api';
import { type ChampionsLeagueView, type EuropaLeagueView } from '../../core/calendar/champions-league';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';
import { CompetitionBracket, type BracketRound } from '../../shared/components/competition-bracket/competition-bracket';
import { ChampionsLeaguePanel } from '../club-calendar/champions-league-panel';
import { CompetitionScorersPanel } from '../club-calendar/competition-scorers-panel';
import { cupBracket } from '../club-calendar/cup-bracket';

export interface SeasonCompetitionView {
    code: ScorersCompetitionCode;
    title: string;
    europe?: ChampionsLeagueView | EuropaLeagueView;
}

type Detail =
    | { kind: 'loading' | 'error' | 'unavailable' }
    | { kind: 'league'; rows: CareerLeagueStanding[] }
    | { kind: 'cup'; rounds: BracketRound[] };

@Component({
    selector: 'app-season-competition',
    imports: [CompetitionBracket, ChampionsLeaguePanel, CompetitionScorersPanel, ClubLogo],
    template: `
        @let code = competition().code;
        <app-competition-scorers-panel [code]="code" [seasonId]="seasonId()"
            [detailsLabel]="code === 'PILOT_LEAGUE' || code === 'CHAMPIONS_LEAGUE' ? 'Classement' : 'Tableau'">
            @if (competition().europe; as view) {
                <app-champions-league-panel [view]="view" [playerLogoId]="logo()" />
            } @else {
                @let data = detail();
                @switch (data.kind) {
                    @case ('league') {
                        <table aria-label="Classement final">
                            <thead><tr><th>#</th><th>Club</th><th>Pts</th><th>MJ</th><th>Diff.</th></tr></thead>
                            <tbody>
                                @for (row of data.rows; track row.teamId) {
                                    <tr [class.mine]="row.playerControlled">
                                        <td>{{ row.position }}</td>
                                        <td><app-club-logo [clubLogoId]="row.clubLogoId"
                                            [customLogoId]="row.playerControlled ? logo() : null" /> {{ row.teamName }}</td>
                                        <td>{{ row.points }}</td><td>{{ row.played }}</td><td>{{ row.goalDifference }}</td>
                                    </tr>
                                }
                            </tbody>
                        </table>
                    }
                    @case ('cup') {
                        <app-competition-bracket [rounds]="data.rounds" [playerLogoId]="logo()"
                            label="Tableau de la coupe nationale" />
                    }
                    @case ('loading') { <p role="status">Chargement de la compétition…</p> }
                    @case ('unavailable') { <p role="status">Résultats indisponibles pour cette saison.</p> }
                    @case ('error') {
                        <p role="alert">Impossible de charger la compétition.</p>
                        <button type="button" class="coach-close" (click)="load()">Réessayer</button>
                    }
                }
            }
        </app-competition-scorers-panel>
    `,
    styles: `
        table { width: 100%; text-align: left; border-collapse: collapse; }
        th,td { padding: .6em .2em; border-bottom: 1px solid var(--competition-border); }
        .mine { background: #89e6b4; color: #08251e; }
        td:nth-child(2) { overflow-wrap: anywhere; }
        @media (max-width: 480px) { table { font-size: .85rem; } }
    `,
})
export class SeasonCompetition implements OnInit {
    readonly competition = input.required<SeasonCompetitionView>();
    readonly seasonId = input.required<number>();
    readonly logo = input<string | null>(null);
    protected readonly detail = signal<Detail>({ kind: 'loading' });
    private readonly api = inject(CareerCalendarApi);
    private readonly destroyRef = inject(DestroyRef);

    ngOnInit(): void {
        if (!this.competition().europe) this.load();
    }

    protected load(): void {
        // Ces deux routes nationales ne lisent que la saison active.
        const id = this.seasonId();
        const unavailable: Detail = { kind: 'unavailable' };
        this.detail.set({ kind: 'loading' });
        this.api.getSeasonOverview().pipe(
            switchMap((before): Observable<Detail> => {
                if (before?.seasonId !== id) return of(unavailable);
                if (this.competition().code === 'PILOT_LEAGUE') {
                    return this.api.getStandings().pipe(map(rows =>
                        rows.length ? { kind: 'league', rows } : unavailable));
                }
                return this.api.getNationalCup().pipe(map(matches =>
                    matches.length ? { kind: 'cup', rounds: cupBracket(matches, before.sportingFormat) } : unavailable));
            }),
            switchMap(result => result.kind === 'unavailable' ? of(result) :
                this.api.getSeasonOverview().pipe(map(after => after?.seasonId === id ? result : unavailable))),
            takeUntilDestroyed(this.destroyRef),
        ).subscribe({
            next: result => this.detail.set(result),
            error: () => this.detail.set({ kind: 'error' }),
        });
    }
}
