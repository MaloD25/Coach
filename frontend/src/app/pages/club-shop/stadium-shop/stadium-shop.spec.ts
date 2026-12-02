import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CurrentClub } from '../../../core/club/current-club';
import type { ClubStadium } from '../../../core/club/stadium-catalog';
import { PrivateNavbar } from '../../../shared/components/private-navbar/private-navbar';
import { StadiumShop } from './stadium-shop';

describe('StadiumShop', () => {
  const stadiumUrl = '/api/clubs/me/stadium';
  const clubUrl = '/api/clubs/me';
  const initial: ClubStadium = {
    stadiumName: 'Arena Coach',
    current: { level: 1, name: 'Stade municipal', capacity: 1000, price: 0 },
    nextUpgrade: { level: 2, name: 'Stade local', capacity: 5000, price: 1000 },
    balance: 1000,
  };
  const upgraded: ClubStadium = {
    ...initial,
    current: initial.nextUpgrade!,
    nextUpgrade: { level: 3, name: 'Stade régional', capacity: 15000, price: 5000 },
    balance: 0,
  };

  let fixture: ComponentFixture<StadiumShop>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [StadiumShop, PrivateNavbar],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(StadiumShop);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function show(state = initial): void {
    fixture.detectChanges();
    http.expectOne({ method: 'GET', url: stadiumUrl }).flush(state);
    fixture.detectChanges();
  }

  function buyButton(): HTMLButtonElement {
    return fixture.nativeElement.querySelector('.stadium-buy-button');
  }

  function confirm() {
    buyButton().click();
    fixture.detectChanges();
    buyButton().click();
    http.expectOne('/api/auth/csrf').flush(null);
    return http.expectOne({ method: 'POST', url: stadiumUrl + '/upgrades' });
  }

  it('n’affiche aucun achat si le stade est indisponible et permet de recharger', () => {
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Chargement du stade');
    http.expectOne(stadiumUrl).flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Stade indisponible');
    expect(fixture.nativeElement.querySelector('.stadium-shop-image')).toBeNull();
    expect(buyButton()).toBeNull();

    fixture.nativeElement.querySelector('.stadium-secondary-button').click();
    http.expectOne(stadiumUrl).flush(initial);
    fixture.detectChanges();
    expect(buyButton().disabled).toBe(false);
  });

  it('affiche les capacités et le prix renvoyés par le serveur', () => {
    show();
    expect(buyButton().textContent?.trim()).toBe('Acheter · 1\u202f000 Moskitos');
    expect(fixture.nativeElement.querySelector('.current-capacity strong').textContent.trim()).toBe('1\u202f000');
    expect(fixture.nativeElement.querySelector('.next-capacity strong').textContent.trim()).toBe('5\u202f000');
    expect(fixture.nativeElement.querySelector('.stadium-shop-image').getAttribute('src'))
      .toContain('stadium-level-2.webp');
  });

  it('demande confirmation et permet d’annuler sans paiement', () => {
    show();
    buyButton().click();
    fixture.detectChanges();
    buyButton().dispatchEvent(new MouseEvent('click', { detail: 2 }));
    expect(fixture.nativeElement.textContent).toContain('Confirmer l’achat du niveau 2');
    fixture.nativeElement.querySelector('.stadium-secondary-button').click();
    fixture.detectChanges();
    expect(buyButton().textContent).toContain('Acheter');
    http.expectNone('/api/auth/csrf');
    http.expectNone(stadiumUrl + '/upgrades');
  });

  it('achète une seule fois et actualise la navbar avec le solde de la réponse', () => {
    const club = TestBed.inject(CurrentClub);
    club.load().subscribe();
    http.expectOne(clubUrl).flush({ id: 1, stadiumLevel: 1, balance: 1000 });
    const navbar = TestBed.createComponent(PrivateNavbar);
    show();
    const request = confirm();
    fixture.detectChanges();
    expect(request.request.body).toEqual({ targetLevel: 2 });
    expect(buyButton().disabled).toBe(true);
    buyButton().click();
    http.expectNone(stadiumUrl + '/upgrades');
    navbar.detectChanges();
    expect(navbar.nativeElement.querySelector('.wallet').textContent.trim()).toBe('1\u202f000');

    request.flush(upgraded);
    fixture.detectChanges();
    navbar.detectChanges();
    expect(navbar.nativeElement.querySelector('.wallet').textContent.trim()).toBe('0');
    expect(club.club()?.stadiumLevel).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Amélioration confirmée.');
    expect(fixture.nativeElement.querySelector('.current-capacity strong').textContent.trim()).toBe('5\u202f000');
    http.expectNone(clubUrl);
  });

  it('bloque l’achat si le solde est insuffisant et masque le bouton au niveau maximal', () => {
    show({ ...initial, balance: 999 });
    expect(buyButton().disabled).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Solde de Moskitos insuffisant');

    fixture.destroy();
    fixture = TestBed.createComponent(StadiumShop);
    show({
      ...initial,
      current: { level: 5, name: 'Stade international', capacity: 70000, price: 100000 },
      nextUpgrade: null,
    });
    expect(buyButton()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Niveau maximal atteint');
  });

  it('vérifie l’état auprès du serveur après un résultat de paiement incertain', () => {
    const club = TestBed.inject(CurrentClub);
    club.load().subscribe();
    http.expectOne(clubUrl).flush({ id: 1, stadiumLevel: 1, balance: 1000 });
    show();
    const request = confirm();
    request.error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(buyButton()).toBeNull();
    expect(club.club()).toBeUndefined();
    http.expectOne(clubUrl).flush({ id: 1, stadiumLevel: 2, balance: 0 });
    http.expectOne(stadiumUrl).flush(upgraded);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('paiement n’a pas pu être confirmé');
    expect(fixture.nativeElement.querySelector('.current-capacity strong').textContent.trim()).toBe('5\u202f000');
    expect(club.club()?.balance).toBe(0);
  });

  it('affiche le refus métier et relit le solde avant de réautoriser l’achat', () => {
    show();
    const request = confirm();
    request.flush({ detail: 'Solde de Moskitos insuffisant.' }, { status: 409, statusText: 'Conflict' });
    http.expectOne(stadiumUrl).flush({ ...initial, balance: 100 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Solde de Moskitos insuffisant.');
    expect(buyButton().disabled).toBe(true);
  });
});
