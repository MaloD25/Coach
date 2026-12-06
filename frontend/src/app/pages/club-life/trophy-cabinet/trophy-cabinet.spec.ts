import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import {
  TrophyCabinet,
  type TrophyCounts,
} from './trophy-cabinet';

describe('TrophyCabinet', () => {

  let fixture: ComponentFixture<TrophyCabinet>;
  let component: TrophyCabinet;

  const emptyCounts: TrophyCounts = {
    championsLeague: 0,
    europaLeague: 0,
    league: 0,
    nationalCup: 0,
  };

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [TrophyCabinet],
    }).compileComponents();

    fixture = TestBed.createComponent(TrophyCabinet);
    component = fixture.componentInstance;

    fixture.componentRef.setInput(
      'country',
      'France'
    );

    fixture.componentRef.setInput(
      'counts',
      emptyCounts
    );
  });

  it('crée les quatre emplacements de trophées', () => {

    fixture.detectChanges();

    expect(component.trophies()).toHaveLength(4);

    expect(
      fixture.nativeElement.querySelectorAll(
        '.trophy-slot'
      )
    ).toHaveLength(4);
  });

  it('affiche les plaques même sans aucun titre', () => {

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll(
        '.trophy-plaque'
      )
    ).toHaveLength(4);

    expect(
      fixture.nativeElement.querySelectorAll(
        '.trophy-image'
      )
    ).toHaveLength(0);

    const counters = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll('.trophy-count')
    );

    expect(
      counters.map(counter => counter.textContent?.trim())
    ).toEqual(['×0', '×0', '×0', '×0']);
  });

  it('affiche uniquement les trophées remportés', () => {

    fixture.componentRef.setInput('counts', {
      championsLeague: 1,
      europaLeague: 0,
      league: 2,
      nationalCup: 0,
    });

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll(
        '.trophy-image'
      )
    ).toHaveLength(2);

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="champions-league"] .trophy-image'
      )
    ).not.toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="europa-league"] .trophy-image'
      )
    ).toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="league"] .trophy-count'
      ).textContent.trim()
    ).toBe('×2');
  });

  it.each([
    ['France', 'trophy-france.webp'],
    ['Angleterre', 'trophy-england.webp'],
    ['Espagne', 'trophy-spain.webp'],
    ['Allemagne', 'trophy-germany.webp'],
    ['Italie', 'trophy-italy.webp'],
  ])(
    'sélectionne le trophée de championnat pour %s',
    (country, filename) => {

      fixture.componentRef.setInput(
        'country',
        country
      );

      fixture.detectChanges();

      expect(component.leagueTrophyImage()).toBe(
        '/images/club-life/' + filename
      );
    }
  );

  it('actualise le palmarès lorsque les compteurs changent', () => {

    fixture.detectChanges();

    fixture.componentRef.setInput('counts', {
      ...emptyCounts,
      nationalCup: 1,
    });

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="national-cup"] .trophy-image'
      )
    ).not.toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="national-cup"] .trophy-count'
      ).textContent.trim()
    ).toBe('×1');
  });

  it('affiche le blason du club', () => {

    fixture.componentRef.setInput(
      'logoUrl',
      '/images/club-creation/logos/logo-01-lion.png'
    );

    fixture.detectChanges();

    const logo = fixture.nativeElement.querySelector(
      '.cabinet-logo'
    ) as HTMLImageElement;

    expect(logo.getAttribute('src')).toBe(
      '/images/club-creation/logos/logo-01-lion.png'
    );
  });
  it('distingue un palmarès indisponible d’un palmarès vide', () => {

    fixture.componentRef.setInput(
      'counts',
      null
    );

    fixture.detectChanges();

    const element =
      fixture.nativeElement as HTMLElement;

    const counters = Array.from(
      element.querySelectorAll('.trophy-count')
    );

    expect(
      counters.map(counter =>
        counter.textContent?.trim()
      )
    ).toEqual(['—', '—', '—', '—']);

    expect(
      element.querySelectorAll('.trophy-image')
    ).toHaveLength(0);
  });
  it('affiche le trophée de Ligue Europa après une victoire', () => {

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(
        '[data-trophy="europa-league"] .trophy-image'
      )
    ).toBeNull();

    fixture.componentRef.setInput('counts', {
      ...emptyCounts,
      europaLeague: 1,
    });

    fixture.detectChanges();

    const slot = fixture.nativeElement.querySelector(
      '[data-trophy="europa-league"]'
    ) as HTMLElement;

    expect(
      slot.querySelector('.trophy-image')
        ?.getAttribute('src')
    ).toBe('/images/club-life/trophy-europa-league.webp');

    expect(
      slot.querySelector('.trophy-count')
        ?.textContent?.trim()
    ).toBe('×1');

    expect(
      fixture.nativeElement.querySelectorAll('.trophy-image')
    ).toHaveLength(1);
  });
});