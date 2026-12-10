import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CurrentClub } from '../../../core/club/current-club';
import { Home } from '../../../pages/home/home';

import { PrivateNavbar } from './private-navbar';

describe('PrivateNavbar', () => {
  let component: PrivateNavbar;
  let fixture: ComponentFixture<PrivateNavbar>;
  let club: CurrentClub;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PrivateNavbar, Home],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(PrivateNavbar);
    component = fixture.componentInstance;
    club = TestBed.inject(CurrentClub);
    http = TestBed.inject(HttpTestingController);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('conserve les liens privés et ne charge pas elle-même le club', () => {
    expect(component).toBeTruthy();
    fixture.detectChanges();
    const navbar: HTMLElement = fixture.nativeElement;
    expect([...navbar.querySelectorAll('nav a')].map(link => link.getAttribute('href')))
      .toEqual(['/club', '/club/squad', '/club/packs', '/club/calendar', '/club/life']);
    expect(navbar.querySelector('.wallet')).toBeNull();
    http.expectNone('/api/clubs/me');
  });

  it.each([[0, '0'], [1234567, '1\u202f234\u202f567']])(
    'affiche le solde %s avec un intitulé accessible',
    (balance, formatted) => {
      club.load().subscribe();
      http.expectOne('/api/clubs/me').flush({ balance });
      fixture.detectChanges();

      const wallet: HTMLElement = fixture.nativeElement.querySelector('.wallet');
      expect(wallet.textContent?.trim()).toBe(formatted);
      expect(wallet.getAttribute('aria-label')).toBe('Solde en Moskitos : ' + formatted);
    },
  );

  it('masque le solde pendant une actualisation échouée et quand aucun club ne répond', () => {
    club.load().subscribe();
    http.expectOne('/api/clubs/me').flush({ balance: 150 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.wallet')).not.toBeNull();

    club.refresh();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.wallet')).toBeNull();
    http.expectOne('/api/clubs/me').flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.wallet')).toBeNull();

    club.load().subscribe();
    http.expectOne('/api/clubs/me').flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.wallet')).toBeNull();
  });

  it('ne montre aucun solde sur la page publique avec un club déjà chargé', () => {
    club.load().subscribe();
    http.expectOne('/api/clubs/me').flush({ balance: 150 });
    const home = TestBed.createComponent(Home);
    home.detectChanges();
    expect(home.nativeElement.querySelector('app-private-navbar, .wallet')).toBeNull();
  });
});
