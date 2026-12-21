import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { By } from '@angular/platform-browser';
import { ClubLogo } from '../club-logo/club-logo';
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
      providers: [
        provideRouter([{ path: '**', component: Home }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PrivateNavbar);
    component = fixture.componentInstance;
    club = TestBed.inject(CurrentClub);
    http = TestBed.inject(HttpTestingController);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('déplace le biseau depuis la position visible de l’onglet précédent', async () => {
    const router = TestBed.inject(Router);
    const navbar: HTMLElement = fixture.nativeElement;
    await router.navigateByUrl('/club');
    await fixture.whenStable();
    const [home, squad] = navbar.querySelectorAll<HTMLElement>('.nav-marker');
    home.getBoundingClientRect = () => new DOMRect(10, 0, 60, 44);
    squad.getBoundingClientRect = () => new DOMRect(70, 0, 80, 44);
    await router.navigateByUrl('/club/squad');
    await fixture.whenStable();
    expect(squad.classList.contains('moving')).toBe(true);
    expect(squad.style.getPropertyValue('--from-x')).toBe('-60px');
    expect(squad.style.getPropertyValue('--from-scale')).toBe('0.75');
  });

  it('signale uniquement la destination courante après chaque navigation', async () => {
    const router = TestBed.inject(Router);
    const navbar: HTMLElement = fixture.nativeElement;
    expect(navbar.querySelector('.coach-logo')?.getAttribute('src')).toBe('/images/coach/mark-light.svg');
    expect(navbar.querySelectorAll('nav')).toHaveLength(1);
    expect(navbar.getAttribute('data-coach-theme')).toBe('master');
    expect(navbar.querySelectorAll('nav .nav-marker')).toHaveLength(5);
    for (const link of navbar.querySelectorAll<HTMLAnchorElement>('nav a')) {
      await router.navigateByUrl(link.pathname);
      await fixture.whenStable();
      expect([...navbar.querySelectorAll('nav a.active')]).toEqual([link]);
      expect([...navbar.querySelectorAll('nav a[aria-current="page"]')]).toEqual([link]);
    }

    await router.navigateByUrl('/club/match/42');
    await fixture.whenStable();
    expect(navbar.querySelector('nav .active, nav [aria-current]')).toBeNull();
  });

  it('conserve le blason personnalisé et l’accès au profil après une dépense', () => {
    const logoPalette = { primaryColor: '#006341', secondaryColor: '#F6F0DC', detailColor: '#F4BB36' };
    fixture.componentRef.setInput('clubIdentity', { logoId: 'lion', logoPalette });
    fixture.componentRef.setInput('clubName', 'Coach FC');
    club.load().subscribe();
    http.expectOne('/api/clubs/me').flush({ balance: 150 });
    fixture.detectChanges();

    club.applyShopUpdate(club.club(), { balance: 50 });
    fixture.detectChanges();
    const logo: ClubLogo = fixture.debugElement.query(By.directive(ClubLogo)).componentInstance;
    expect(logo.customLogoId()).toBe('lion');
    expect(logo.storedPalette()).toEqual(logoPalette);
    const navbar: HTMLElement = fixture.nativeElement;
    expect(navbar.querySelector('.wallet')?.textContent?.trim()).toBe('50');
    expect(navbar.querySelector('[aria-label="Blason de Coach FC"]')).toBeTruthy();
    expect(navbar.querySelector('button[aria-label="Ouvrir mon profil"][aria-haspopup="dialog"]')).toBeTruthy();
  });

  it('conserve les liens privés et ne charge pas elle-même le club', () => {
    expect(component).toBeTruthy();
    fixture.detectChanges();
    const navbar: HTMLElement = fixture.nativeElement;
    expect([...navbar.querySelectorAll('nav a')].map(link => link.getAttribute('href')))
      .toEqual(['/club', '/club/squad', '/club/packs', '/club/calendar', '/club/life']);
    expect(navbar.querySelector('.wallet')).toBeNull();
    http.expectNone('/api/clubs/me');
  });

  it.each([[0, '0'], [1234567, '1\u202f234\u202f567'], [123456789012, '123\u202f456\u202f789\u202f012']])(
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
