import { ProfileSettings } from '../../core/profile/profile-settings';

import {
  CHAMPIONS_LEAGUE_IMAGE,
  EUROPA_LEAGUE_IMAGE,
} from '../../core/calendar/champions-league';
import { HttpErrorResponse } from '@angular/common/http';

import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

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
} from '../../core/club/club-api';

import {
  PackApi,
  PackAvailability,
} from '../../core/pack/pack-api';

import { ClubDashboard } from './club-dashboard';

describe('ClubDashboard', () => {

  let component: ClubDashboard;
  let fixture: ComponentFixture<ClubDashboard>;

  let clubApiMock: {
    getMyClub: ReturnType<typeof vi.fn>;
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
      getMyClub: vi.fn().mockReturnValue(
        of(testClub)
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
    expect(page.querySelector('.next-match-card')?.getAttribute('href')).toBe(href);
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

    expect(card.matches('a.next-match-card')).toBe(true);
    expect(card.querySelectorAll('.custom-crest')).toHaveLength(1);
    expect(card.querySelector('.team:last-child .custom-crest')).not.toBeNull();
    expect(html.querySelector('.crest .custom-crest')).toBeNull();
    expect(card.querySelector('a, button')).toBeNull();
    expect(html.querySelector('details')).toBeNull();
    expect(html.querySelector('nav a[href="/club/life"]')).not.toBeNull();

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
      card.getAttribute('href')
    ).toBe('/club/calendar');
  });

  it('affiche un état vide sans prochain match', () => {

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    const card =
      html.querySelector('.next-match-card')!;

    expect(card.textContent)
      .toContain('Aucun prochain match programmé.');

    expect(
      card.getAttribute('href')
    ).toBe('/club/calendar');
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
      html.querySelector('.identity')?.textContent
    ).toContain('FC Montpellier');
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
        card.getAttribute('href')
      ).toBe('/club/calendar');
    }
  );
});
