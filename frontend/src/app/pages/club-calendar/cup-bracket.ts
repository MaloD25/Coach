import { cupWinnerSide, type CareerCalendarMatch, type SportingSeasonFormat } from '../../core/calendar/career-calendar-api';
import type { BracketRound, BracketTie } from '../../shared/components/competition-bracket/competition-bracket';

const CUP_ROUNDS = [
    { round: 1, label: 'Quarts de finale', slots: 4 },
    { round: 2, label: 'Demi-finales', slots: 2 },
    { round: 3, label: 'Finale', slots: 1 },
] as const;

export function cupRounds(format: SportingSeasonFormat) {
    if (format === 'LEGACY') return CUP_ROUNDS;
    return [
        { round: 1, label: 'Tour préliminaire', slots: format === 'FULL_18' ? 2 : 4 },
        { round: 2, label: 'Huitièmes de finale', slots: 8 },
        ...CUP_ROUNDS.map(round => ({ ...round, round: round.round + 2 })),
    ];
}

function cupTie(match: CareerCalendarMatch | undefined): BracketTie | null {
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


export function cupBracket(matches: readonly CareerCalendarMatch[], format: SportingSeasonFormat): BracketRound[] {
    return cupRounds(format).map(({ round, label, slots }) => {
        // Conserver l’ordre des emplacements fourni par le serveur.
        const fixtures = matches.filter(match => match.round === round);
        return { label, ties: Array.from({ length: slots }, (_, index) => cupTie(fixtures[index])) };
    });
}
