import { TestBed } from '@angular/core/testing';
import type { BallonOrPlace, PublishedBallonOr } from '../../../core/calendar/ballon-or';
import { ClubJournalBallonOr } from './club-journal-ballon-or';

describe('ClubJournalBallonOr', () => {
  const place = (rank: number, name: string, family: BallonOrPlace['family'] = 'ATTACK'): BallonOrPlace => ({
    rank, name, family, position: family === 'KEEPER' ? 'G' : family === 'DEFENSE' ? 'DC' : 'BU',
    team: 'Association Sportive Internationale de la Côte Atlantique', teamId: rank, playerNumber: 23,
    card: rank === 1 ? {
      catalogPlayerId: 23, realClubId: null, clubLogoId: null, customClubLogoId: 'lion',
      overallRating: 91, cardTier: 'GOAT',
    } : null,
    appearances: 44, minutes: 3820, goals: 17, cleanSheets: 15, cupGoals: 0, cupAppearances: 0,
    saves: null, trophies: ['CHAMPIONS'],
    score: { total: rank === 1 ? 73.234 : 73.233, individual: 41, collective: 14.234, regularity: 10, trophies: 8 },
    byCompetition: [{
      competitionId: 15, competition: { name: 'Ligue des champions', code: 'CHAMPIONS_LEAGUE', foreignLeagueId: null },
      appearances: 9, minutes: 762, goals: 5, cleanSheets: 3,
    }],
  });

  const published = (...podium: BallonOrPlace[]): PublishedBallonOr => ({
    seasonId: 15, startsOn: '2026-08-15', scope: 'INTERNATIONAL', historicalWinner: null,
    snapshot: { schemaVersion: 1, scope: 'INTERNATIONAL', formulaVersion: 'A2-G0.627', podium },
  });

  function render(award: PublishedBallonOr): HTMLElement {
    const fixture = TestBed.createComponent(ClubJournalBallonOr);
    fixture.componentRef.setInput('award', award);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('affiche la saison, la carte historique et le podium dans l’ordre officiel malgré l’arrondi', () => {
    const first = place(1, 'Alexandre Jean de la Côte Atlantique-Montagne Internationale');
    const page = render(published(first, place(2, 'Deuxième Joueur'), place(3, 'Troisième Joueur')));
    const podium = page.querySelector<HTMLDetailsElement>('details')!;
    expect(podium.open).toBe(false);
    podium.open = true;
    expect(page.querySelector('h4')?.textContent).toBe(first.name);
    expect(page.textContent).toContain('Saison 2026/2027');
    expect(page.querySelector('app-player-card .card-rating')?.textContent).toContain('91');
    expect(page.querySelector('.award-podium li img')?.getAttribute('src'))
      .toBe('/images/club-creation/logos/logo-01-lion.png');
    expect([...page.querySelectorAll('.award-podium strong')].map(name => name.textContent))
      .toEqual([first.name, 'Deuxième Joueur', 'Troisième Joueur']);
    expect([...page.querySelectorAll('.podium-score')].map(score => score.textContent?.trim()))
      .toEqual(['73,23 / 100', '73,23 / 100', '73,23 / 100']);
    expect(page.querySelector('.award-competitions')?.textContent).toContain('Ligue des champions · 5 buts');
    expect(page.querySelector('.award-trophies img')?.getAttribute('src')).toContain('trophy-champions-league.webp');
  });

  it.each([1, 2])('affiche exactement %i candidat(s)', count => {
    const page = render(published(place(1, 'Lauréat'), ...[place(2, 'Deuxième')].slice(0, count - 1)));
    expect(page.querySelectorAll('.award-podium li')).toHaveLength(count);
  });

  it.each(['KEEPER', 'DEFENSE'] as const)('adapte les statistiques à la famille %s', family => {
    const page = render(published(place(1, 'Lauréat', family)));
    const labels = [...page.querySelectorAll('.award-winner dt')].map(label => label.textContent);
    expect(labels).toContain('Matchs sans encaisser');
    expect(labels.includes('Buts')).toBe(family === 'DEFENSE');
    expect(labels).not.toContain('Arrêts');
    expect(page.querySelector('.award-competitions')).toBeNull();
  });

  it.each([
    ['PILOT', 'Distinction de la carrière pilote'],
    ['HISTORICAL', 'Récompense historique'],
  ] as const)('conserve l’indice d’une récompense %s sans inventer de podium', (scope, label) => {
    const page = render({
      ...published(), scope, snapshot: null,
      historicalWinner: { name: 'Lauréat historique', team: 'Coach FC', position: 'G',
        points: 133, appearances: 12, goals: 0, cleanSheets: 3 },
    });
    expect(page.textContent).toContain(label);
    expect(page.textContent).toContain('Indice historique133');
    expect(page.textContent).not.toContain('/ 100');
    expect(page.querySelector('.award-podium')).toBeNull();
    expect(page.querySelector('app-player-card')).toBeNull();
  });

  it('signale un résultat indisponible sans masquer l’article', () => {
    const page = render({ ...published(), snapshot: null });
    expect(page.textContent).toContain('indisponibles');
    expect(page.querySelector('details')).toBeNull();
  });
});
