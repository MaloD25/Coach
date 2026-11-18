import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
  CareerCalendarApi,
  CareerNextMatch,
} from '../../core/calendar/career-calendar-api';
import { ClubApi, ClubResponse } from '../../core/club/club-api';
import { ClubDashboard } from './club-dashboard';

describe('ClubDashboard', () => {
  let component: ClubDashboard;
  let fixture: ComponentFixture<ClubDashboard>;
  let clubApiMock: { getMyClub: ReturnType<typeof vi.fn> };
  let calendarApiMock: { getNextMatch: ReturnType<typeof vi.fn> };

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
  };

  beforeEach(async () => {
    clubApiMock = {
      getMyClub: vi.fn().mockReturnValue(of(testClub)),
    };

    calendarApiMock = {
      getNextMatch: vi.fn().mockReturnValue(of(null)),
    };

    await TestBed.configureTestingModule({
      imports: [ClubDashboard],
      providers: [
        provideRouter([]),
        { provide: ClubApi, useValue: clubApiMock },
        { provide: CareerCalendarApi, useValue: calendarApiMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ClubDashboard);
    component = fixture.componentInstance;
  });

  it('doit créer le dashboard', () => {
    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it('affiche le vrai nom et le blason du club', () => {
    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;
    const logo = html.querySelector<HTMLImageElement>('.dashboard-club-logo');
    const navbarLogo = html.querySelector<HTMLImageElement>('.navbar-club-logo');

    expect(component.club()?.name).toBe('FC Montpellier');
    expect(html.textContent).toContain('FC Montpellier');
    expect(logo?.getAttribute('src')).toContain('logo-01-lion.png');
    expect(navbarLogo?.getAttribute('src')).toContain('logo-01-lion.png');
    expect(clubApiMock.getMyClub).toHaveBeenCalledTimes(1);
    expect(component.loading()).toBe(false);
  });

  it('affiche une erreur si le chargement du club échoue', () => {
    clubApiMock.getMyClub.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500 })),
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.errorMessage()).not.toBe('');
    expect(html.querySelector('[role="alert"]')).not.toBeNull();
    expect(component.loading()).toBe(false);
  });

  it('affiche le prochain match à l’extérieur dans l’ordre domicile – extérieur', () => {
    const nextMatch: CareerNextMatch = {
      matchId: 2,
      competitionCode: 'LEAGUE',
      competitionName: 'Ligue pilote',
      round: 2,
      scheduledOn: '2026-08-22',
      homeTeam: 'US Port-Saint',
      awayTeam: testClub.name,
      playerAtHome: false,
    };

    calendarApiMock.getNextMatch.mockReturnValue(of(nextMatch));
    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;
    const card = html.querySelector('.next-match-card')!;
    const teamElements = card.querySelectorAll('.team');
    const teamNames = Array.from(
      card.querySelectorAll('.team h3'),
      (element) => element.textContent?.trim(),
    );

    expect(teamNames).toEqual(['US Port-Saint', 'FC Montpellier']);
    expect(teamElements[1]?.querySelector('.dashboard-club-logo')).toBeTruthy();
    expect(card.textContent).toContain('Ligue pilote · Journée 2');
    expect(card.textContent).toContain('22/08/2026');
    expect(card.textContent).toContain('À l’extérieur');
    expect(card.querySelector('a.match-button')?.getAttribute('href'))
      .toBe('/club/calendar');
    expect(calendarApiMock.getNextMatch).toHaveBeenCalledTimes(1);
  });

  it('affiche un état vide quand aucun match n’est programmé', () => {
    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;
    const card = html.querySelector('.next-match-card')!;

    expect(card.textContent).toContain('Aucun prochain match programmé.');
    expect(card.querySelector('[role="alert"]')).toBeNull();
  });

  it('affiche une erreur de match sans masquer les informations du club', () => {
    calendarApiMock.getNextMatch.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500 })),
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(html.querySelector('.next-match-card [role="alert"]')?.textContent)
      .toContain('Impossible de charger le prochain match.');
    expect(html.querySelector('.navbar-club-logo')).not.toBeNull();
    expect(html.querySelector('.club-banner')?.textContent)
      .toContain('FC Montpellier');
  });
});