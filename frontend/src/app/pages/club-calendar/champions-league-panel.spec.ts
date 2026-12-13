import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import type { CareerLeagueStanding } from '../../core/calendar/career-calendar-api';
import type { ChampionsLeagueView, EuropeanFixture, EuropeanTie, EuropaLeagueView } from '../../core/calendar/champions-league';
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
    it('centre le club dans l’aperçu compact sans faire défiler le classement détaillé', () => {
        vi.stubGlobal('matchMedia', () => ({ matches: true }));
        const bounds = vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect')
            .mockImplementation(function (this: HTMLElement) {
                return new DOMRect(0, this.classList.contains('europe-player') ? 210 : 10, 300, 30);
            });
        const heights = vi.spyOn(Element.prototype, 'clientHeight', 'get')
            .mockImplementation(function (this: Element) {
                return this.classList.contains('europe-table-scroll') ? 150 : 30;
            });
        try {
            const fixture = TestBed.createComponent(ChampionsLeaguePanel);
            fixture.componentRef.setInput('view', empty);
            fixture.detectChanges();
            const scroll = fixture.nativeElement.querySelector('.europe-table-scroll') as HTMLElement;
            expect(scroll.scrollTop).toBe(0);
            fixture.componentRef.setInput('previewTab', 'league');
            fixture.detectChanges();
            expect(scroll.scrollTop).toBe(140);
        } finally {
            bounds.mockRestore();
            heights.mockRestore();
            vi.unstubAllGlobals();
        }
    });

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
        const unknown = element.querySelector('.europe-bracket .slot')!;
        expect(unknown.querySelectorAll('.team-name.unknown')).toHaveLength(2);
        expect(unknown.textContent).toContain('À déterminer');
        expect(unknown.querySelector('app-club-logo')).toBeNull();
        expect([...unknown.querySelectorAll('.score')].map(score => score.textContent)).toEqual(['–', '–']);
        expect(element.textContent).toContain('Demi-finales');
    });

    it('réoriente le cumul du retour et attend le vainqueur officiel après l’aller', () => {
        const player = standings[0];
        const opponent = { ...standings[15], clubLogoId: 541 };
        const firstLeg = score(7, opponent.teamId, player.teamId, 2, 0);
        const returnLeg = score(8, player.teamId, opponent.teamId, 3, 0);
        const tie: EuropeanTie = {
            round: 'ROUND_OF_16', slot: 1,
            matches: [
                { key: { round: 'ROUND_OF_16', slot: 1, leg: 1 }, home: opponent, away: player },
                { key: { round: 'ROUND_OF_16', slot: 1, leg: 2 }, home: player, away: opponent },
            ],
            winner: null, aggregate: { homeGoals: 0, awayGoals: 2 },
        };
        const view = { ...empty, table: { complete: true, standings }, results: [firstLeg] };
        const fixture = TestBed.createComponent(ChampionsLeaguePanel);
        fixture.componentRef.setInput('playerLogoId', 'lion');
        fixture.componentRef.setInput('view', {
            ...view, knockout: { champion: null, ties: [tie] },
        } satisfies ChampionsLeagueView);
        fixture.detectChanges();
        const panel: HTMLElement = fixture.nativeElement;
        expect(panel.textContent).toContain('Les 16 premiers sont qualifiés.');
        panel.querySelector<HTMLButtonElement>('.europe-tabs button:last-child')!.click();
        fixture.detectChanges();

        const slot = panel.querySelector('.europe-bracket .slot')!;
        const names = () => [...slot.querySelectorAll('.clipped-name')].map(name => name.textContent);
        const scores = () => [...slot.querySelectorAll('.score')].map(score => score.textContent);
        expect(names()).toEqual(['Club 16', 'Club 1']);
        expect(scores()).toEqual(['2', '0']);
        expect(slot.querySelector('.tie-note')?.textContent?.trim()).toBe('Cumul provisoire');
        expect(slot.querySelector('.is-winner')).toBeNull();
        expect(slot.querySelector('.is-player .clipped-name')?.textContent).toBe('Club 1');
        expect(slot.querySelector('.is-player .sr-only')?.textContent).toBe('Ton club');
        expect(slot.querySelector('img[src="/api/club-logos/541.png?size=64"]')).not.toBeNull();
        expect(slot.querySelector('.is-player img')?.getAttribute('src')).toContain('logo-01-lion.png');

        fixture.componentRef.setInput('view', {
            ...view, results: [firstLeg, returnLeg],
            knockout: { champion: null, ties: [{ ...tie, winner: player, aggregate: { homeGoals: 3, awayGoals: 2 } }] },
        } satisfies ChampionsLeagueView);
        fixture.detectChanges();
        expect(scores()).toEqual(['2', '3']);
        expect(slot.querySelector('.is-winner .clipped-name')?.textContent).toBe('Club 1');
        expect(slot.querySelector('.is-winner .winner-marker + .sr-only')?.textContent).toBe('Qualifié');
        expect(slot.querySelector('.tie-note')).toBeNull();

        fixture.componentRef.setInput('view', {
            ...view, results: [firstLeg, { ...returnLeg, homeGoals: 2, homePenalties: 5, awayPenalties: 4 }],
            knockout: { champion: null, ties: [{ ...tie, winner: player, aggregate: { homeGoals: 2, awayGoals: 2 } }] },
        } satisfies ChampionsLeagueView);
        fixture.detectChanges();
        expect(scores()).toEqual(['2', '2']);
        expect(slot.querySelector('.tie-note')?.textContent?.trim()).toBe('TAB 4–5');
        expect(slot.querySelector('.is-winner .clipped-name')?.textContent).toBe('Club 1');
    });

    it('affiche le score officiel d’une finale C3 à 90 ou 120 minutes, avec ou sans tirs au but', () => {
        const home = standings[0];
        const away = standings[1];
        const final: EuropeanTie = {
            round: 'FINAL', slot: 1,
            matches: [{ key: { round: 'FINAL', slot: 1, leg: 1 }, home, away }],
            winner: null, aggregate: null,
        };
        const fixture = TestBed.createComponent(ChampionsLeaguePanel);
        const update = (result?: EuropeanFixture, winner: CareerLeagueStanding | null = null) => {
            fixture.componentRef.setInput('view', {
                plan: { competitionId: 2, participants: [], matchdays: [] },
                teams: [{ id: home.teamId, name: home.teamName, playerControlled: true, clubLogoId: null }],
                results: result ? [result] : [], nextMatch: null, extraLeagueId: null,
                knockout: { champion: winner, ties: [{ ...final, winner }] },
            } satisfies EuropaLeagueView);
            fixture.detectChanges();
        };
        update();
        const panel: HTMLElement = fixture.nativeElement;
        const slot = panel.querySelector('.europe-bracket .round:last-child .slot')!;
        const scores = () => [...slot.querySelectorAll('.score')].map(score => score.textContent);
        expect(scores()).toEqual(['–', '–']);
        expect(slot.querySelector('.is-winner')).toBeNull();

        update(score(13, home.teamId, away.teamId, 2, 1), home);
        expect(scores()).toEqual(['2', '1']);

        const result = score(13, home.teamId, away.teamId, 0, 0);
        update({ ...result, homeGoals: 1, homeExtra: 1, awayExtra: 0 }, home);
        expect(scores()).toEqual(['1', '0']);
        expect(slot.querySelector('.is-winner .winner-marker + .sr-only')?.textContent).toBe('Vainqueur');

        update({ ...result, homeGoals: 1, awayGoals: 1, homeExtra: 1, awayExtra: 1,
            homePenalties: 4, awayPenalties: 5 }, away);
        expect(scores()).toEqual(['1', '1']);
        expect(slot.querySelector('.tie-note')?.textContent?.trim()).toBe('TAB 4–5');
        expect(slot.querySelector('.is-winner .clipped-name')?.textContent).toBe('Club 2');
        expect(panel.querySelector('.europe-status')?.textContent).toContain('Vainqueur : Club 2');
    });
});
