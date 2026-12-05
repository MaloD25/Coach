import { TestBed } from '@angular/core/testing';
import type { CareerLeagueStanding } from '../../core/calendar/career-calendar-api';
import type { ChampionsLeagueView, EuropeanFixture } from '../../core/calendar/champions-league';
import { ChampionsLeaguePanel } from './champions-league-panel';

const standings: CareerLeagueStanding[] = Array.from({ length: 24 }, (_, index) => ({
    position: index + 1,
    teamId: index + 1,
    teamName: `Club ${index + 1}`,
    playerControlled: index === 0,
    played: 6, wins: 3, draws: 2, losses: 1, goalsFor: 8, goalsAgainst: 4, goalDifference: 4, points: 11,
}));

const empty: ChampionsLeagueView = {
    plan: { competitionId: 1, participants: [], matchdays: [] },
    teams: [], results: [], table: { complete: false, standings }, knockout: null,
};

function score(round: number, home: number, away: number, homeGoals: number, awayGoals: number): EuropeanFixture {
    return {
        id: round, round, date: '2026-10-06', slot: 1, home, away,
        homeGoals, awayGoals, homeExtra: null, awayExtra: null, homePenalties: null, awayPenalties: null,
    };
}

describe('ChampionsLeaguePanel', () => {
    it('met en évidence les seize places sans annoncer de qualification provisoire', () => {
        const fixture = TestBed.createComponent(ChampionsLeaguePanel);
        fixture.componentRef.setInput('view', empty);
        fixture.detectChanges();
        const element: HTMLElement = fixture.nativeElement;

        expect(element.querySelectorAll('tbody tr')).toHaveLength(24);
        expect(element.querySelectorAll('.europe-top')).toHaveLength(16);
        expect(element.querySelector('.europe-player')?.textContent).toContain('Club 1');
        expect(element.textContent).not.toContain('Qualifié');
        (element.querySelector('.europe-tabs button:last-child') as HTMLButtonElement).click();
        fixture.detectChanges();
        expect(element.textContent).toContain('Participants à déterminer');
        expect(element.textContent).toContain('Demi-finales');
    });

    it('présente les scores de l’aller et du retour, le cumul et le vainqueur officiels', () => {
        const first = standings[0];
        const opponent = standings[15];
        const fixture = TestBed.createComponent(ChampionsLeaguePanel);
        fixture.componentRef.setInput('view', {
            ...empty,
            table: { complete: true, standings },
            results: [score(7, 16, 1, 2, 1), { ...score(8, 1, 16, 1, 0), homePenalties: 4, awayPenalties: 3 }],
            knockout: {
                champion: first,
                ties: [{
                    round: 'ROUND_OF_16', slot: 1,
                    matches: [
                        { key: { round: 'ROUND_OF_16', slot: 1, leg: 1 }, home: opponent, away: first },
                        { key: { round: 'ROUND_OF_16', slot: 1, leg: 2 }, home: first, away: opponent },
                    ],
                    winner: first, aggregate: { homeGoals: 2, awayGoals: 2 },
                }],
            },
        } satisfies ChampionsLeagueView);
        fixture.detectChanges();
        const text = fixture.nativeElement.textContent;
        expect(text).toContain('Les 16 premiers sont qualifiés.');
        fixture.nativeElement.querySelector('.europe-tabs button:last-child').click();
        fixture.detectChanges();
        const bracketText = fixture.nativeElement.textContent;
        expect(bracketText).toContain('Aller');
        expect(bracketText).toContain('Retour');
        expect(bracketText).toContain('2 – 1');
        expect(bracketText).toContain('4 – 3 t.a.b.');
        expect(bracketText).toContain('Cumul · Club 1 2 – 2 Club 16');
        expect(bracketText).toContain('Qualifié : Club 1');
        expect(bracketText).toContain('Vainqueur : Club 1');
    });
});
