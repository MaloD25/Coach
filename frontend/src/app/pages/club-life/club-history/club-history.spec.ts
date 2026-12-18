import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import {
  ClubHistory,
  type ClubHistoryStats,
  type ClubTopScorer,
} from './club-history';

describe('ClubHistory', () => {

  let fixture: ComponentFixture<ClubHistory>;

  const stats: ClubHistoryStats = {
    seasons: 4,
    wins: 62,
    goalsFor: 184,
    goalsAgainst: 91,
  };

  const scorer: ClubTopScorer = {
    player: {
      name: 'Erling Haaland',
      position: 'BU',
      overallRating: 91,
      cardTier: 'STAR',
    },
    goals: 68,
  };

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [ClubHistory],
    }).compileComponents();

    fixture = TestBed.createComponent(ClubHistory);

    fixture.componentRef.setInput('stats', stats);

    fixture.componentRef.setInput(
      'topScorer',
      scorer
    );
  });

  it('crée le composant', () => {

    fixture.detectChanges();

    expect(fixture.componentInstance)
      .toBeTruthy();
  });

  it('affiche les quatre statistiques historiques', () => {

    fixture.detectChanges();

    const values = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll('.history-stat-value')
    );

    expect(
      values.map(value => value.textContent?.trim())
    ).toEqual(['4', '62', '184', '91']);
  });

  it('affiche la carte et les buts du meilleur buteur', () => {

    fixture.detectChanges();

    const element =
      fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.history-player')?.getAttribute('aria-label'))
      .toContain('Erling Haaland, 68 buts');

    expect(
      element.querySelector('app-player-card')
    ).not.toBeNull();

    expect(element.textContent)
      .toContain('Erling Haaland');

    expect(element.textContent)
      .toContain('68 buts');
  });

  it('gère une absence de meilleur buteur', () => {

    fixture.componentRef.setInput(
      'topScorer',
      null
    );

    fixture.detectChanges();

    const element =
      fixture.nativeElement as HTMLElement;

    expect(
      element.querySelector('app-player-card')
    ).toBeNull();

    expect(element.textContent)
      .toContain('Aucun meilleur buteur disponible.');
  });

  it('affiche correctement des statistiques à zéro', () => {

    fixture.componentRef.setInput('stats', {
      seasons: 0,
      wins: 0,
      goalsFor: 0,
      goalsAgainst: 0,
    });

    fixture.detectChanges();

    const values = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll('.history-stat-value')
    );

    expect(
      values.map(value => value.textContent?.trim())
    ).toEqual(['0', '0', '0', '0']);
  });

  it('distingue des statistiques indisponibles de vrais zéros', () => {

    fixture.componentRef.setInput('stats', null);

    fixture.detectChanges();

    const values = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll('.history-stat-value')
    );

    expect(
      values.map(value => value.textContent?.trim())
    ).toEqual(['—', '—', '—', '—']);
  });
});
