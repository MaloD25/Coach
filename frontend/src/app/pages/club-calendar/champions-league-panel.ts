import { OverflowFocus } from '../../shared/overflow-focus';
import { DatePipe } from '@angular/common';
import { afterRenderEffect, Component, computed, ElementRef, input, signal, viewChild } from '@angular/core';
import {
    KNOCKOUT_ROUNDS,
    type ChampionsLeagueView,
    type EuropeanFixture,
    type EuropeanTie,
    type EuropaLeagueView,
} from '../../core/calendar/champions-league';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';
import {
    CompetitionBracket,
    type BracketRound,
    type BracketScore,
    type BracketTeam,
    type BracketTie,
} from '../../shared/components/competition-bracket/competition-bracket';
import type { CareerLeagueStanding } from '../../core/calendar/career-calendar-api';

@Component({
    selector: 'app-champions-league-panel',
    imports: [OverflowFocus, ClubLogo, DatePipe, CompetitionBracket],
    host: { '[class.competition-preview]': 'previewTab() !== null' },
    templateUrl: './champions-league-panel.html',
    styleUrl: './champions-league-panel.css',
})
export class ChampionsLeaguePanel {
    private readonly leagueScroll = viewChild<ElementRef<HTMLElement>>('leagueScroll');

    constructor() {
        afterRenderEffect(() => {
            const area = this.leagueScroll()?.nativeElement;
            if (!area || !this.playerStanding() || this.previewTab() !== 'league' ||
                !globalThis.matchMedia?.('(max-width: 1199px)').matches) return;
            const row = area.querySelector('.europe-player');
            if (!row) return;
            // Centrer uniquement la liste, sans déplacer la page ni le focus.
            area.scrollTop += row.getBoundingClientRect().top - area.getBoundingClientRect().top
                - (area.clientHeight - row.clientHeight) / 2;
        });
    }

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
    protected readonly bracket = computed<BracketRound[]>(() => {
        const view = this.view();
        return KNOCKOUT_ROUNDS.map(({ code, label, slots, firstRound }) => ({
            label,
            ties: Array.from({ length: slots }, (_, index) => {
                const slot = index + 1;
                const tie = view.knockout?.ties.find(item => item.round === code && item.slot === slot);
                if (!tie) return null;

                const firstResult = view.results.find(fixture => fixture.round === firstRound && fixture.slot === slot);
                const returnResult = code === 'FINAL' ? undefined
                    : view.results.find(fixture => fixture.round === firstRound + 1 && fixture.slot === slot);
                return bracketTie(tie, firstResult, returnResult);
            }),
        }));
    });
}

function bracketTie(
    tie: EuropeanTie,
    firstResult: EuropeanFixture | undefined,
    returnResult: EuropeanFixture | undefined,
): BracketTie | null {
    const firstLeg = tie.matches.find(match => match.key.leg === 1);
    if (!firstLeg) return null;

    const firstTeamId = firstLeg.home.teamId;
    const secondTeamId = firstLeg.away.teamId;
    const final = tie.round === 'FINAL';
    const returnLeg = tie.matches.find(match => match.key.leg === 2);
    const aggregate = tie.aggregate;
    // Le cumul est fourni dans l'ordre domicile/extérieur du retour, même après l'aller seul.
    const score = aggregate && returnLeg
        ? inDisplayOrder([aggregate.homeGoals, aggregate.awayGoals], returnLeg.home.teamId, firstTeamId)
        : final || returnResult?.homeGoals == null ? matchScore(firstResult) : null;
    const decider = final ? firstResult : returnResult;
    const penalties = decider?.homePenalties != null && decider.awayPenalties != null
        ? inDisplayOrder([decider.homePenalties, decider.awayPenalties], decider.home, firstTeamId)
        : null;

    const winnerId = tie.winner?.teamId;
    return {
        teams: [bracketTeam(firstLeg.home), bracketTeam(firstLeg.away)],
        score,
        penalties,
        winner: winnerId === firstTeamId ? 0 : winnerId === secondTeamId ? 1 : null,
        provisional: !final && score != null && winnerId == null,
    };
}

function inDisplayOrder(score: BracketScore, sourceHomeId: number, firstTeamId: number): BracketScore {
    return sourceHomeId === firstTeamId ? score : [score[1], score[0]];
}

function matchScore(match: EuropeanFixture | undefined): BracketScore | null {
    if (match?.homeGoals == null || match.awayGoals == null) return null;
    return [match.homeGoals, match.awayGoals];
}

function bracketTeam(team: CareerLeagueStanding): BracketTeam {
    return { name: team.teamName, clubLogoId: team.clubLogoId, playerControlled: team.playerControlled };
}
