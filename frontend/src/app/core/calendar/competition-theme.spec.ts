import { competitionTheme } from './competition-theme';

describe('competitionTheme', () => {
    it.each([
        ['PILOT_LEAGUE', 'competition-league'],
        ['NATIONAL_CUP', 'competition-cup'],
        ['CHAMPIONS_LEAGUE', 'competition-c1'],
        ['EUROPA_LEAGUE', 'competition-c3'],
    ])('associe %s à %s', (code, theme) => {
        expect(competitionTheme(code)).toBe(theme);
    });

    it.each([undefined, null, '', 'UNKNOWN', 'constructor'])('utilise le thème neutre pour %s', code => {
        expect(competitionTheme(code)).toBe('competition-neutral');
    });
});
