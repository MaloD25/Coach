import { ProfileSettings } from '../../core/profile/profile-settings';

import {
  Component,
  Input,
} from '@angular/core';
import {
  CHAMPIONS_LEAGUE_IMAGE,
  EUROPA_LEAGUE_IMAGE,
} from '../../core/calendar/champions-league';
import { HttpErrorResponse } from '@angular/common/http';

import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';

import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
  CareerCalendarApi,
  CareerNextMatch,
} from '../../core/calendar/career-calendar-api';

import {
  ClubApi,
  ClubResponse,
  SquadPlayerResponse,
} from '../../core/club/club-api';

import {
  PackApi,
  PackAvailability,
} from '../../core/pack/pack-api';

import {
  KitPreview,
} from '../../shared/components/kit-preview/kit-preview';

import { ClubDashboard } from './club-dashboard';

/*
 * Remplacement du rendu graphique du maillot.
 * Nous vérifions les données transmises sans
 * charger les images ni utiliser le canvas.
 */

@Component({
  selector: 'app-kit-preview',
  template: '',
})
class KitPreviewStub {
  @Input() storedLogoPalette?: unknown;
  @Input() kitStyle = 'classique';

  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
}

describe('ClubDashboard', () => {

  let component: ClubDashboard;
  let fixture: ComponentFixture<ClubDashboard>;

  let clubApiMock: {
    getMyNews: ReturnType<typeof vi.fn>;
    getMyClub: ReturnType<typeof vi.fn>;
    getMySquad: ReturnType<typeof vi.fn>;
    getMyMatchConfiguration: ReturnType<typeof vi.fn>;
  };

  let calendarApiMock: {
    getSeasonOverview: ReturnType<typeof vi.fn>;
  };

  let packApiMock: {
    getAvailability: ReturnType<typeof vi.fn>;
  };

  // =====================================
  // DONNÉES DE TEST
  // =====================================

  const testClub: ClubResponse = {
    id: 1,
    name: 'FC Montpellier',
    stadiumName: 'Stade des Lions',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les Lions',
    logoId: 'lion',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36',
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1,
  };

  const testSquad: SquadPlayerResponse[] = [
    {
      id: 1,
      name: 'Joueur A',
      position: 'MC',
      overallRating: 80,
      cardTier: 'TITULAIRE',
    },
    {
      id: 2,
      name: 'Kylian Mbappé',
      position: 'BU',
      overallRating: 94,
      cardTier: 'GOAT',
    },
    {
      id: 3,
      name: 'Joueur B',
      position: 'AD',
      overallRating: 89,
      cardTier: 'STAR',
    },
  ];

  const fullPackReserve: PackAvailability = {
    available: true,
    nextAvailableAt: null,
    packNumber: 3,
    availablePacks: 3,
    nextRefillAt: null,
  };

  const nextMatch: CareerNextMatch = {
    matchId: 2,
    competitionCode: 'PILOT_LEAGUE',
    competitionName: 'Ligue pilote',
    round: 2,
    scheduledOn: '2026-08-22',
    homeTeam: 'US Port-Saint',
    awayTeam: testClub.name,
    playerAtHome: false,
  };

  // =====================================
  // INITIALISATION
  // =====================================

  beforeEach(async () => {

    clubApiMock = {
      getMyNews: vi.fn().mockReturnValue(of([])),
      getMyClub: vi.fn().mockReturnValue(
        of(testClub)
      ),

      getMySquad: vi.fn().mockReturnValue(
        of(testSquad)
      ),

      getMyMatchConfiguration: vi.fn().mockReturnValue(
        of({
          formationCode: 'F433',
          tacticCode: 'BALANCED',
        })
      ),
    };

    calendarApiMock = {
      getSeasonOverview: vi.fn().mockReturnValue(of(null)),
    };

    packApiMock = {
      getAvailability: vi.fn().mockReturnValue(
        of(fullPackReserve)
      ),
    };

    await TestBed.configureTestingModule({
      imports: [ClubDashboard],
      providers: [
        provideRouter([]),

        {
          provide: ClubApi,
          useValue: clubApiMock,
        },

        {
          provide: CareerCalendarApi,
          useValue: calendarApiMock,
        },

        {
          provide: PackApi,
          useValue: packApiMock,
        },
      ],
    })
      .overrideComponent(ClubDashboard, {
        remove: {
          imports: [KitPreview],
        },
        add: {
          imports: [KitPreviewStub],
        },
      })
      .compileComponents();

    fixture = TestBed.createComponent(ClubDashboard);
    component = fixture.componentInstance;
  });

  it.each([
    [true, '/club/season-report', 'La saison est terminée'],
    [false, '/club/calendar', 'rencontres adverses'],
  ])('préserve la destination sans match, saison terminée %s', (completed, href, message) => {
    calendarApiMock.getSeasonOverview.mockReturnValue(of({
      startsOn: '2029-08-01', completed, nextMatch: null, sportingFormat: 'FULL_18',
    }));
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.querySelector('.location')?.textContent).toContain('Saison 2029/30');
    expect(page.querySelector('.match-button')?.getAttribute('href')).toBe(href);
    expect(page.querySelector('.match-details')?.textContent).toContain(message);
    expect(page.querySelector('.pack-button')?.getAttribute('href')).toBe('/club/packs');
  });

  it('affiche la coupe et le bon blason sans attribuer le club à un duel neutre', () => {
    calendarApiMock.getSeasonOverview.mockReturnValue(of({
      nextMatch: { ...nextMatch, competitionCode: 'NATIONAL_CUP', competitionName: 'Coupe',
        playerAtHome: false, playerAtAway: false, homeClubLogoId: 541, awayClubLogoId: 85 },
    }));
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    const teams = page.querySelectorAll('.competition-cup .team img');
    expect([...teams].map(image => image.getAttribute('src'))).toEqual([
      '/api/club-logos/541.png?size=64', '/api/club-logos/85.png?size=64',
    ]);
  });

  it('arrête le compteur au départ et limite les appels après expiration', () => {
    vi.useFakeTimers();
    try {
      packApiMock.getAvailability.mockReturnValue(of({
        availablePacks: 1, nextRefillAt: new Date(Date.now() + 1000).toISOString(),
      }));
      fixture.detectChanges();
      expect(component.packStatusText()).toBe('1 pack disponible');
      vi.advanceTimersByTime(4000);
      expect(packApiMock.getAvailability).toHaveBeenCalledTimes(2);
      fixture.destroy();
      vi.advanceTimersByTime(10000);
      expect(packApiMock.getAvailability).toHaveBeenCalledTimes(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('affiche le rappel de disponibilité sans remplacer les informations de réserve', () => {
    const settings = TestBed.inject(ProfileSettings);
    vi.spyOn(settings, 'value').mockReturnValue({ ...settings.value(), packNotifications: true });
    fixture.detectChanges();
    const dashboard: HTMLElement = fixture.nativeElement;
    expect(dashboard.querySelector('.pack-description[role="status"]')?.textContent).toContain('ouvrir un pack');
    expect(dashboard.querySelector('.pack-description')?.textContent).toContain('3 packs disponibles');
  });

  // =====================================
  // CRÉATION DU COMPOSANT
  // =====================================

  it('doit créer le dashboard', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();

    expect(clubApiMock.getMyClub)
      .toHaveBeenCalledTimes(1);

    expect(clubApiMock.getMySquad)
      .toHaveBeenCalledTimes(1);

    expect(clubApiMock.getMyMatchConfiguration)
      .toHaveBeenCalledTimes(1);

    expect(calendarApiMock.getSeasonOverview)
      .toHaveBeenCalledTimes(1);

    expect(packApiMock.getAvailability)
      .toHaveBeenCalledTimes(1);
  });

  // =====================================
  // CLUB ET MAILLOT
  // =====================================

  it('affiche le vrai nom et le blason du club', () => {

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    const matchLogo =
      html.querySelector<HTMLImageElement>(
        '.dashboard-club-logo img'
      );

    const navbarLogo =
      html.querySelector<HTMLImageElement>(
        '.navbar-club-logo img'
      );

    expect(component.club()?.name)
      .toBe('FC Montpellier');

    expect(html.textContent)
      .toContain('FC Montpellier');

    expect(matchLogo?.getAttribute('src'))
      .toContain('logo-01-lion.png');

    expect(navbarLogo?.getAttribute('src'))
      .toContain('logo-01-lion.png');

    expect(component.loading()).toBe(false);
  });

  it('transmet les couleurs et le logo au maillot', () => {

    fixture.detectChanges();

    const kitDebug = fixture.debugElement.query(
      By.directive(KitPreviewStub)
    );

    expect(kitDebug).not.toBeNull();

    const kit = kitDebug.componentInstance as KitPreviewStub;

    expect(kit.primary).toBe('#006341');
    expect(kit.secondary).toBe('#F6F0DC');
    expect(kit.details).toBe('#F4BB36');
    expect(kit.logoId).toBe('lion');
  });

  it('affiche une erreur si le chargement du club échoue', () => {

    clubApiMock.getMyClub.mockReturnValue(
      throwError(() =>
        new HttpErrorResponse({ status: 500 })
      )
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.errorMessage()).not.toBe('');

    expect(
      html.querySelector('.dashboard-error[role="alert"]')
    ).not.toBeNull();

    expect(component.loading()).toBe(false);
  });

  // =====================================
  // PROCHAIN MATCH
  // =====================================

  it('affiche le prochain match dans le bon ordre', () => {

    calendarApiMock.getSeasonOverview.mockReturnValue(
      of({ startsOn: '2026-08-01', nextMatch: { ...nextMatch, homeClubLogoId: 541 } })
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    const card =
      html.querySelector('.next-match-card')!;

    const names = Array.from(
      card.querySelectorAll('.team h3'),
      element => element.textContent?.trim()
    );

    expect(names).toEqual([
      'US Port-Saint',
      'FC Montpellier',
    ]);

    const teams = card.querySelectorAll('.team');
    expect(teams[0]?.querySelector('app-club-logo img')?.getAttribute('src'))
      .toBe('/api/club-logos/541.png?size=64');

    expect(
      teams[1]?.querySelector('.dashboard-club-logo')
    ).not.toBeNull();

    expect(card.textContent)
      .toContain('Ligue pilote');

    expect(card.textContent)
      .toContain('Journée 2');

    expect(card.textContent)
      .toContain('22/08/2026');

    expect(card.textContent)
      .toContain('À l’extérieur');

    expect(
      card.querySelector('a.match-button')
        ?.getAttribute('href')
    ).toBe('/club/match/2');
  });

  it('affiche un état vide sans prochain match', () => {

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    const card =
      html.querySelector('.next-match-card')!;

    expect(card.textContent)
      .toContain('Aucun prochain match programmé.');

    expect(
      card.querySelector('a.match-button')
        ?.getAttribute('href')
    ).toBe('/club/calendar');
  });

  it('affiche la dernière actualité et donne accès à Vie du club', () => {
    clubApiMock.getMyNews.mockReturnValue(of([{
      id: '2', date: '2026-08-16', category: 'MATCH',
      title: 'Une victoire pour Montpellier', description: 'Un premier succès.',
    }]));
    fixture.detectChanges();

    const panel: HTMLElement = fixture.nativeElement.querySelector('.club-panel');
    expect(clubApiMock.getMyNews).toHaveBeenCalledExactlyOnceWith(1);
    expect(panel.querySelector('app-kit-preview')).not.toBeNull();
    expect(panel.querySelector('h3')?.textContent).toContain('Une victoire pour Montpellier');
    expect(panel.querySelector('time')?.textContent).toContain('16 août 2026');
    expect(panel.querySelector('.club-news-meta span')?.textContent).toBe('Journal du jour');
    expect(panel.querySelector('a.panel-action')?.getAttribute('href')).toBe('/club/life');
  });

  it('affiche un journal vide pour un club sans actualité', () => {
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.club-news-card').textContent)
      .toContain('Aucune actualité publiée.');
  });

  it('garde le club visible si le calendrier échoue', () => {

    calendarApiMock.getSeasonOverview.mockReturnValue(
      throwError(() =>
        new HttpErrorResponse({ status: 500 })
      )
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(
      html.querySelector(
        '.next-match-card [role="alert"]'
      )?.textContent
    ).toContain('Impossible de charger le prochain match.');

    expect(
      html.querySelector('.navbar-club-logo img')
    ).not.toBeNull();

    expect(
      html.querySelector('.club-banner')?.textContent
    ).toContain('FC Montpellier');
  });

  // =====================================
  // MEILLEUR JOUEUR
  // =====================================

  it('sélectionne automatiquement le joueur le mieux noté', () => {

    fixture.detectChanges();

    const bestPlayer = component.bestPlayer();

    expect(bestPlayer).not.toBeNull();

    expect(bestPlayer?.id).toBe(2);
    expect(bestPlayer?.name).toBe('Kylian Mbappé');
    expect(bestPlayer?.overallRating).toBe(94);

    const html = fixture.nativeElement as HTMLElement;

    const card = html.querySelector(
      '.featured-player-card'
    );

    expect(card).not.toBeNull();

    expect(card?.textContent).toContain('94');
    expect(card?.textContent).toContain('Kylian Mbappé');
  });

  it('affiche un autre joueur si sa note est meilleure', () => {

    clubApiMock.getMySquad.mockReturnValue(
      of([
        ...testSquad,
        {
          id: 4,
          name: 'Nouveau champion',
          position: 'BU',
          overallRating: 97,
          cardTier: 'GOAT',
        },
      ])
    );

    fixture.detectChanges();

    expect(component.bestPlayer()?.name)
      .toBe('Nouveau champion');

    expect(component.bestPlayer()?.overallRating)
      .toBe(97);

    const html = fixture.nativeElement as HTMLElement;

    expect(
      html.querySelector('.featured-player-card')
        ?.textContent
    ).toContain('Nouveau champion');
  });

  it('gère correctement un effectif vide', () => {

    clubApiMock.getMySquad.mockReturnValue(
      of([])
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.bestPlayer()).toBeNull();

    expect(
      html.querySelector('.featured-player-card')
    ).toBeNull();

    expect(
      html.querySelector('.featured-player-placeholder')
    ).not.toBeNull();

    expect(
      html.querySelector('.squad-count-value')
        ?.textContent
    ).toContain('0 / 30');
  });

  it('isole une erreur de chargement de l effectif', () => {

    clubApiMock.getMySquad.mockReturnValue(
      throwError(() =>
        new HttpErrorResponse({ status: 500 })
      )
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.squadError()).not.toBe('');

    expect(component.bestPlayer()).toBeNull();

    // Les autres parties du dashboard fonctionnent.
    expect(component.club()?.name)
      .toBe('FC Montpellier');

    expect(component.packCountdown()).toBe('3/3');

    expect(
      html.querySelector('.squad-feedback[role="alert"]')
    ).not.toBeNull();
  });

  // =====================================
  // FORMATION DYNAMIQUE
  // =====================================

  it('affiche la formation réellement enregistrée', () => {

    clubApiMock.getMyMatchConfiguration.mockReturnValue(
      of({
        formationCode: 'F352',
        tacticCode: 'FAST_COUNTER',
      })
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.formation().label)
      .toBe('3-5-2');

    expect(
      html.querySelector('.formation')?.textContent?.trim()
    ).toBe('3-5-2');

    const markers = component.miniPitchMarkers();

    expect(markers).toHaveLength(11);

    // Deux attaquants en première ligne.
    expect(markers[0].top).toBe(18);
    expect(markers[1].top).toBe(18);

    // Le gardien est toujours le dernier.
    expect(markers[10].top).toBe(90);

    expect(
      html.querySelectorAll('.mini-pitch .player')
    ).toHaveLength(11);
  });

  // =====================================
  // PACKS
  // =====================================

  it('affiche le véritable état de la réserve de packs', () => {

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.packCountdown()).toBe('3/3');

    expect(
      html.querySelector('.pack-timer')?.textContent?.trim()
    ).toBe('3/3');

    expect(component.packStatusText())
      .toContain('Réserve pleine');

    expect(packApiMock.getAvailability)
      .toHaveBeenCalledTimes(1);
  });

  it('calcule le temps restant avant le prochain pack', () => {

    const nextRefillAt = new Date(
      Date.now() + 90_000
    ).toISOString();

    packApiMock.getAvailability.mockReturnValue(
      of({
        available: false,
        nextAvailableAt: nextRefillAt,
        packNumber: 2,
        availablePacks: 1,
        nextRefillAt,
      })
    );

    fixture.detectChanges();

    const countdown = component.packCountdown();

    // 90 secondes correspondent à environ 01:30.
    expect(countdown).toMatch(/^01:(29|30)$/);

    const html = fixture.nativeElement as HTMLElement;

    expect(
      html.querySelector('.pack-timer')?.textContent?.trim()
    ).toBe(countdown);
  });

  it('garde le dashboard visible si les packs échouent', () => {

    packApiMock.getAvailability.mockReturnValue(
      throwError(() =>
        new HttpErrorResponse({ status: 500 })
      )
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.packError())
      .toContain('Impossible de charger les packs.');

    expect(component.packCountdown()).toBe('--:--');

    expect(
      html.querySelector('.pack-feedback[role="alert"]')
    ).not.toBeNull();

    // Les informations du club restent disponibles.
    expect(component.club()?.name)
      .toBe('FC Montpellier');

    expect(component.bestPlayer()?.overallRating)
      .toBe(94);
  });
  it.each([
    {
      competitionCode: 'CHAMPIONS_LEAGUE',
      competitionName: 'Ligue des champions',
      image: CHAMPIONS_LEAGUE_IMAGE,
    },
    {
      competitionCode: 'EUROPA_LEAGUE',
      competitionName: 'Ligue Europa',
      image: EUROPA_LEAGUE_IMAGE,
    },
  ])(
    'affiche correctement une finale de $competitionName',
    ({ competitionCode, competitionName, image }) => {

      calendarApiMock.getSeasonOverview.mockReturnValue(
        of({ nextMatch: {
          ...nextMatch,
          competitionCode,
          competitionName,
          round: 13,
        } })
      );

      fixture.detectChanges();

      const html = fixture.nativeElement as HTMLElement;

      const card = html.querySelector('.next-match-card')!;

      expect(card.textContent)
        .toContain(competitionName);

      expect(card.textContent)
        .toContain('Finale');

      expect(card.textContent)
        .toContain('Terrain neutre');

      expect(
        card.querySelector('.match-details img')
          ?.getAttribute('src')
      ).toBe(image);

      expect(
        html.querySelector('.calendar-round img')
          ?.getAttribute('src')
      ).toBe(image);

      expect(
        card.querySelector('a.match-button')
          ?.getAttribute('href')
      ).toBe('/club/match/2');
    }
  );
});
