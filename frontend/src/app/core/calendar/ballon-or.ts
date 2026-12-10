import type { StoredClubPalette } from '../../shared/kit/club-palette';
import type { CardTier } from '../../shared/components/player-card/player-card';

export type BallonOrStatus =
    | 'NOT_PREPARED' | 'AVAILABLE' | 'INSUFFICIENT_COVERAGE'
    | 'NO_ELIGIBLE_CANDIDATE' | 'PILOT' | 'HISTORICAL' | 'HISTORICAL_UNAVAILABLE';

export type BallonOrTrophy = 'LEAGUE' | 'CUP' | 'EUROPA' | 'CHAMPIONS';

export interface BallonOrView {
    readonly status: BallonOrStatus;
    readonly snapshot: {
        readonly schemaVersion: number;
        readonly scope: string;
        readonly formulaVersion: string;
        readonly podium: readonly BallonOrPlace[];
    } | null;
    readonly historicalWinner: {
        readonly teamId: number;
        readonly playerNumber: number;
        readonly name: string;
        readonly team: string;
        readonly position: string;
        readonly points: number;
        readonly appearances: number;
        readonly goals: number;
        readonly cleanSheets: number;
    } | null;
    readonly clubPaths?: Readonly<Record<number, readonly BallonOrClubPath[]>>;
}

export interface BallonOrClubPath {
    readonly code: string;
    readonly name: string;
    readonly position: number | null;
    readonly finish: 'LEAGUE_PHASE' | 'ROUND_OF_16' | 'QUARTER_FINAL' | 'SEMI_FINAL' | 'FINALIST' | 'WINNER' | null;
}

export interface PublishedBallonOr {
    readonly seasonId: number;
    readonly startsOn: string;
    readonly scope: 'INTERNATIONAL' | 'HISTORICAL' | 'PILOT';
    readonly snapshot: BallonOrView['snapshot'];
    readonly historicalWinner: Omit<NonNullable<BallonOrView['historicalWinner']>, 'teamId' | 'playerNumber'> | null;
}

export interface BallonOrPlace {
    readonly rank: number;
    readonly teamId: number;
    readonly playerNumber: number;
    readonly name: string;
    readonly team: string;
    readonly position: string;
    readonly family: 'ATTACK' | 'MIDFIELD' | 'DEFENSE' | 'KEEPER';
    readonly card: {
        readonly catalogPlayerId: number | null;
        readonly realClubId: number | null;
        readonly clubLogoId: number | null;
        readonly customClubLogoId: string | null;
        readonly customClubLogoPalette?: StoredClubPalette | null;
        readonly overallRating: number | null;
        readonly cardTier: CardTier | null;
    } | null;
    readonly appearances: number;
    readonly minutes: number;
    readonly goals: number;
    readonly cleanSheets: number;
    readonly cupGoals: number;
    readonly cupAppearances: number;
    readonly saves: number | null;
    readonly trophies: readonly BallonOrTrophy[];
    readonly score: {
        readonly individual: number;
        readonly collective: number;
        readonly regularity: number;
        readonly trophies: number;
        readonly total: number;
    };
    readonly byCompetition: readonly {
        readonly competitionId: number;
        readonly competition: {
            readonly code: string;
            readonly name: string;
            readonly foreignLeagueId: number | null;
        } | null;
        readonly appearances: number;
        readonly minutes: number;
        readonly goals: number;
        readonly cleanSheets: number;
    }[];
}
