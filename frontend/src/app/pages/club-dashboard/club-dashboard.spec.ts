
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { ClubDashboard } from './club-dashboard';
import { ClubApi, ClubResponse } from '../../core/club/club-api';

describe('ClubDashboard', () => {
  let component: ClubDashboard;
  let fixture: ComponentFixture<ClubDashboard>;
  let clubApiMock: {
    getMyClub: ReturnType<typeof vi.fn>
  };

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
    balance: 0
  };

  beforeEach(async () => {
    clubApiMock = {
      getMyClub: vi.fn().mockReturnValue(of(testClub))
    };

    await TestBed.configureTestingModule({
      imports: [ClubDashboard],
      providers: [
        provideRouter([]),
        { provide: ClubApi, useValue: clubApiMock }
      ]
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

    expect(component.club()?.name).toBe('FC Montpellier');
    expect(html.textContent).toContain('FC Montpellier');

    const logo = html.querySelector(
      '.dashboard-club-logo'
    ) as HTMLImageElement;

    expect(logo.getAttribute('src')).toContain(
      'logo-01-lion.png'
    );

    const navbarLogo = html.querySelector(
      '.navbar-club-logo'
    ) as HTMLImageElement;

    expect(navbarLogo).not.toBeNull();

    expect(navbarLogo.getAttribute('src')).toContain(
      'logo-01-lion.png'
    );

    expect(clubApiMock.getMyClub).toHaveBeenCalledTimes(1);
    expect(component.loading()).toBe(false);

  });

  it('affiche une erreur si le chargement échoue', () => {
    clubApiMock.getMyClub.mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 500
      }))
    );

    fixture.detectChanges();

    const html = fixture.nativeElement as HTMLElement;

    expect(component.errorMessage()).not.toBe('');
    expect(html.querySelector('[role="alert"]')).not.toBeNull();
    expect(component.loading()).toBe(false);
  });
});
