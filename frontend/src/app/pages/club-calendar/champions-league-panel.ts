import { DatePipe } from '@angular/common';
import { Component, computed, input, signal } from '@angular/core';
import {
    KNOCKOUT_ROUNDS,
    type ChampionsLeagueView,
    type EuropaLeagueView,
} from '../../core/calendar/champions-league';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';

@Component({
    selector: 'app-champions-league-panel',
    imports: [ClubLogo, DatePipe],
    host: { '[class.competition-preview]': 'previewTab() !== null' },
    templateUrl: './champions-league-panel.html',
    styleUrl: './champions-league-panel.css',
})
export class ChampionsLeaguePanel {
    readonly view = input.required<
        ChampionsLeagueView | EuropaLeagueView
    >();
    protected readonly leagueView = computed(() => {
        const view = this.view();

        return 'table' in view ? view : null;
    });
    readonly playerLogoId = input<string | null>(null);
    readonly previewTab = input<'league' | 'knockout' | null>(null);
    protected readonly tab = signal<'league' | 'knockout'>('league');
    protected readonly visibleTab = computed(() => this.previewTab() ?? this.tab());
    protected readonly matchdays = computed(() => this.view().plan.matchdays
        .filter(day => day.phase === 'LEAGUE')
        .map(day => ({
            ...day,
            matches: this.view().results.filter(match => match.round === day.round).map(match => ({
                ...match,
                homeTeam: this.view().teams.find(team => team.id === match.home),
                awayTeam: this.view().teams.find(team => team.id === match.away),
            })),
        })));
    protected readonly playerStanding = computed(() =>
        this.leagueView()?.table.standings.find(
            row => row.playerControlled
        )
    );
    protected readonly playerParticipates = computed(() => {
        const league = this.leagueView();

        return league
            ? league.table.standings.some(
                team => team.playerControlled
            )
            : this.view().teams.some(
                team => team.playerControlled
            );
    });

    protected readonly playerEliminated = computed(() =>
        this.view().knockout?.ties.some(tie =>
            tie.matches.some(match =>
                match.home.playerControlled
                || match.away.playerControlled
            )
            && tie.winner != null
            && !tie.winner.playerControlled
        ) ?? false
    );
    protected readonly playerQualified = computed(() => this.view().knockout?.ties.some(tie =>
        tie.round === 'ROUND_OF_16' && tie.matches.some(match =>
            match.home.playerControlled || match.away.playerControlled)) ?? false);
    protected readonly stages = computed(() => {
        const view = this.view();
        return KNOCKOUT_ROUNDS.map(stage => ({
            ...stage,
            slots: Array.from({ length: stage.slots }, (_, index) => {
                const slot = index + 1;
                const tie = view.knockout?.ties.find(item => item.round === stage.code && item.slot === slot);
                const matches = tie?.matches.map(match => {
                    const round = stage.firstRound + match.key.leg - 1;
                    return {
                        ...match,
                        date: view.plan.matchdays.find(day => day.round === round)?.date,
                        score: view.results.find(fixture => fixture.round === round && fixture.slot === slot),
                    };
                });
                return { slot, tie, matches };
            }),
        }));
    });
}
