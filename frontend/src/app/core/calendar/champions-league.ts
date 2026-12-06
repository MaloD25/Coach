import type { CareerLeagueStanding } from './career-calendar-api';

export const CHAMPIONS_LEAGUE = 'CHAMPIONS_LEAGUE';
export const CHAMPIONS_LEAGUE_IMAGE = '/images/club-life/trophy-champions-league.webp';
export const EUROPA_LEAGUE = 'EUROPA_LEAGUE';
export const EUROPA_LEAGUE_IMAGE =
    '/images/club-life/trophy-europa-league.webp';
export const KNOCKOUT_ROUNDS = [
    { code: 'ROUND_OF_16', label: 'Huitièmes de finale', slots: 8, firstRound: 7 },
    { code: 'QUARTER_FINAL', label: 'Quarts de finale', slots: 4, firstRound: 9 },
    { code: 'SEMI_FINAL', label: 'Demi-finales', slots: 2, firstRound: 11 },
    { code: 'FINAL', label: 'Finale', slots: 1, firstRound: 13 },
] as const;

type KnockoutRound = typeof KNOCKOUT_ROUNDS[number]['code'];

export interface EuropeanFixture {
    readonly id: number;
    readonly round: number;
    readonly date: string;
    readonly slot: number | null;
    readonly home: number;
    readonly away: number;
    readonly homeGoals: number | null;
    readonly awayGoals: number | null;
    readonly homeExtra: number | null;
    readonly awayExtra: number | null;
    readonly homePenalties: number | null;
    readonly awayPenalties: number | null;
}

export interface EuropeanTie {
    readonly round: KnockoutRound;
    readonly slot: number;
    readonly matches: readonly {
        readonly key: { readonly round: KnockoutRound; readonly slot: number; readonly leg: number };
        readonly home: CareerLeagueStanding;
        readonly away: CareerLeagueStanding;
    }[];
    readonly aggregate: { readonly homeGoals: number; readonly awayGoals: number } | null;
    readonly winner: CareerLeagueStanding | null;
}

export interface ChampionsLeagueView {
    readonly plan: {
        readonly competitionId: number;
        readonly participants: readonly {
            readonly teamId: number;
            readonly leagueId: number;
            readonly realClubId: number | null;
        }[];
        readonly matchdays: readonly {
            readonly round: number;
            readonly phase: 'LEAGUE' | KnockoutRound;
            readonly leg: number;
            readonly date: string;
        }[];
    };
    readonly teams: readonly {
        readonly id: number;
        readonly name: string;
        readonly playerControlled: boolean;
        readonly clubLogoId: number | null;
    }[];
    readonly results: readonly EuropeanFixture[];
    readonly table: {
        readonly standings: readonly CareerLeagueStanding[];
        readonly complete: boolean;
    };
    readonly knockout: {
        readonly ties: readonly EuropeanTie[];
        readonly champion: CareerLeagueStanding | null;
    } | null;

}
export interface EuropaLeagueView extends Pick<
    ChampionsLeagueView,
    'plan' | 'teams' | 'results'
> {
    readonly extraLeagueId: number | null;
    readonly nextMatch: EuropeanFixture | null;
    readonly knockout: NonNullable<
        ChampionsLeagueView['knockout']
    >;
}
export function isEuropeanCompetition(
    competitionCode: string
): boolean {
    return competitionCode === CHAMPIONS_LEAGUE
        || competitionCode === EUROPA_LEAGUE;
}
export function europeanCompetitionImage(
    competitionCode: string
): string | null {
    switch (competitionCode) {
        case CHAMPIONS_LEAGUE:
            return CHAMPIONS_LEAGUE_IMAGE;

        case EUROPA_LEAGUE:
            return EUROPA_LEAGUE_IMAGE;

        default:
            return null;
    }
}
export function europeanRoundLabel(round: number): string | null {
    const stage = KNOCKOUT_ROUNDS.find(item => round >= item.firstRound
        && round < item.firstRound + (item.code === 'FINAL' ? 1 : 2));
    if (!stage) return null;
    return stage.code === 'FINAL' ? stage.label
        : `${stage.label} · ${round === stage.firstRound ? 'Aller' : 'Retour'}`;
}

export function europeanTieFor(
    view: ChampionsLeagueView | EuropaLeagueView,
    matchId: number
): EuropeanTie | undefined {
    const fixture = view.results.find(
        match => match.id === matchId
    );

    if (!fixture || fixture.slot == null) {
        return undefined;
    }

    const round = view.plan.matchdays.find(
        day => day.round === fixture.round
    )?.phase;

    return view.knockout?.ties.find(
        tie => tie.round === round
            && tie.slot === fixture.slot
    );
}
