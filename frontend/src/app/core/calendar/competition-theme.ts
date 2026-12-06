import { CHAMPIONS_LEAGUE, EUROPA_LEAGUE } from './champions-league';

const COMPETITION_THEMES = {
    PILOT_LEAGUE: 'competition-league',
    NATIONAL_CUP: 'competition-cup',
    [CHAMPIONS_LEAGUE]: 'competition-c1',
    [EUROPA_LEAGUE]: 'competition-c3',
} as const;

type CompetitionCode = keyof typeof COMPETITION_THEMES;
type CompetitionTheme = typeof COMPETITION_THEMES[CompetitionCode] | 'competition-neutral';

export function competitionTheme(code?: string | null): CompetitionTheme {
    return code && Object.hasOwn(COMPETITION_THEMES, code)
        ? COMPETITION_THEMES[code as CompetitionCode]
        : 'competition-neutral';
}
