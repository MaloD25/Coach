import { Component, Input } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ClubShop } from './club-shop';
import type { ClubResponse } from '../../core/club/club-api';
import { CurrentClub } from '../../core/club/current-club';
import type { ClubKitCollection, KitOffer } from '../../core/club/club-kits';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';

@Component({ selector: 'app-kit-preview', template: '' })
class KitPreviewStub {
  @Input() resolution = 1024;
  @Input() storedLogoPalette?: unknown;
  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
  @Input() kitStyle = 'classique';
}

describe('ClubShop', () => {
  const clubUrl = '/api/clubs/me';
  const kitUrl = clubUrl + '/kits';
  const club: ClubResponse = {
    id: 1, name: 'FC Doudou', stadiumName: 'Arena Coach', city: 'Montpellier', country: 'France',
    supportersName: null, logoId: 'montagne', homeKitId: 'classique', primaryColor: '#ffffff',
    secondaryColor: '#006341', detailColor: '#003322', balance: 5000, supportersCount: 0, stadiumLevel: 1,
  };
  const catalogue: readonly KitOffer[] = [
    { id: 'classique', name: 'Classique', price: 2500 },
    { id: 'rayures', name: 'Rayures', price: 2500 },
    { id: 'diagonale', name: 'Diagonale', price: 2500 },
    { id: 'bande-laterale', name: 'Bande latérale', price: 3000 },
    { id: 'bicolore', name: 'Bicolore', price: 3000 },
    { id: 'bandes-horizontales', name: 'Bandes horizontales', price: 3500 },
    { id: 'bande-centrale', name: 'Bande centrale', price: 4000 },
    { id: 'chevron', name: 'Chevron', price: 5000 },
    { id: 'epaules-contrastees', name: 'Épaules contrastées', price: 6000 },
    { id: 'damier', name: 'Damier', price: 7500 },
  ];
  const initial: ClubKitCollection = {
    activeModelId: 'classique', balance: 5000,
    owned: [{ modelId: 'classique', palette: {
      primaryColor: '#ffffff', secondaryColor: '#006341', detailColor: '#003322',
    } }],
  };
  const palette = { primaryColor: '#AABBCC', secondaryColor: '#123456', detailColor: '#ABCDEF' };
  const purchased: ClubKitCollection = {
    ...initial, balance: 0, owned: [...initial.owned, { modelId: 'diagonale', palette }],
  };
  let fixture: ComponentFixture<ClubShop>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ClubShop],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).overrideComponent(ClubShop, {
      remove: { imports: [KitPreview] },
      add: { imports: [KitPreviewStub] },
    });
    fixture = TestBed.createComponent(ClubShop);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function show(collection = initial): void {
    fixture.detectChanges();
    http.match(clubUrl).forEach(request => request.flush({ ...club, balance: collection.balance }));
    fixture.detectChanges();
    http.expectOne(kitUrl + '/catalog').flush(catalogue);
    http.expectOne(kitUrl).flush(collection);
    fixture.detectChanges();
  }

  function button(): HTMLButtonElement {
    return fixture.nativeElement.querySelector('.kit-buy-button');
  }

  function select(index: number): void {
    fixture.nativeElement.querySelectorAll('.kit-option')[index].click();
    fixture.detectChanges();
  }

  function confirm() {
    button().click();
    fixture.detectChanges();
    button().click();
    http.expectOne('/api/auth/csrf').flush(null);
    return http.expectOne({ method: 'POST', url: kitUrl + '/purchases' });
  }

  it('garde la couleur en aperçu sans achat ni activation', () => {
    show();
    select(1);
    const input = fixture.nativeElement.querySelector('input[type=color]') as HTMLInputElement;
    input.value = '#aabbcc';
    input.dispatchEvent(new Event('input'));
    select(2);
    select(1);
    expect(fixture.nativeElement.querySelector('.color-option span').textContent.trim()).toBe('#aabbcc');
    expect(fixture.componentInstance.collection()?.activeModelId).toBe('classique');
    http.expectNone(kitUrl + '/purchases');
    http.expectNone(kitUrl + '/active');
  });

  it('conserve les catégories et affiche le catalogue officiel en Moskitos', () => {
    show();
    expect(fixture.nativeElement.querySelector('.shop-tabs').textContent).toContain('Maillots');
    expect(fixture.nativeElement.querySelector('.shop-tabs').textContent).toContain('Stades');
    const prices = [...fixture.nativeElement.querySelectorAll('.kit-price')].map(entry => entry.textContent.trim());
    expect(prices).toEqual(catalogue.map(offer => fixture.componentInstance.formatPrice(offer.price)));
    expect(prices).toHaveLength(10);
    expect(fixture.nativeElement.querySelector('.kit-state.equipped').textContent.trim()).toBe('Équipé');
    expect(fixture.componentInstance.palette()).toEqual({
      primary: '#ffffff', secondary: '#006341', details: '#003322',
    });
    select(1);
    expect(fixture.nativeElement.querySelector('.kit-customization h2').textContent.trim()).toBe('Rayures');
  });

  it('affiche la palette du maillot possédé sans autoriser de modification ou de paiement', () => {
    show(purchased);
    expect(button()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Maillot possédé.');
    const colors = [...fixture.nativeElement.querySelectorAll('input[type=color]')] as HTMLInputElement[];
    expect(colors.every(color => color.disabled)).toBe(true);
    expect(colors.map(color => color.value)).toEqual(['#aabbcc', '#123456', '#abcdef']);
    select(0);
    expect(fixture.nativeElement.textContent).toContain('Maillot possédé et actif.');
  });

  it('envoie les trois couleurs une seule fois, actualise le solde et conserve le maillot actif', () => {
    show();
    const colors = [...fixture.nativeElement.querySelectorAll('input[type=color]')] as HTMLInputElement[];
    ['#aabbcc', '#123456', '#abcdef'].forEach((value, index) => {
      colors[index].value = value;
      colors[index].dispatchEvent(new Event('input'));
    });
    const payment = confirm();
    expect(fixture.componentInstance.gallery()[2].colors?.primary).toBe('#ffffff');
    expect(payment.request.body).toEqual({
      modelId: 'diagonale',
      palette: { primaryColor: '#aabbcc', secondaryColor: '#123456', detailColor: '#abcdef' },
    });
    fixture.detectChanges();
    expect(button().disabled).toBe(true);
    button().click();
    http.expectNone(kitUrl + '/purchases');
    payment.flush(purchased);
    fixture.detectChanges();
    expect(button()).toBeNull();
    expect(fixture.nativeElement.querySelector('.wallet').textContent.trim()).toBe('0');
    const shared = TestBed.inject(CurrentClub).club();
    expect(shared?.homeKitId).toBe('classique');
    expect(shared?.primaryColor).toBe('#ffffff');
    expect(fixture.componentInstance.collection()?.activeModelId).toBe('classique');
  });

  it('active gratuitement une possession et actualise le maillot de la session', () => {
    show(purchased);
    fixture.nativeElement.querySelector('.kit-activate-button').click();
    http.expectOne('/api/auth/csrf').flush(null);
    const activation = http.expectOne({ method: 'PUT', url: kitUrl + '/active' });
    expect(activation.request.body).toEqual({ modelId: 'diagonale' });
    activation.flush({ ...purchased, activeModelId: 'diagonale' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.kit-activate-button')).toBeNull();
    expect(TestBed.inject(CurrentClub).club()?.homeKitId).toBe('diagonale');
    expect(TestBed.inject(CurrentClub).club()?.primaryColor).toBe('#AABBCC');
    http.expectNone(kitUrl + '/purchases');
  });

  it('permet d’annuler et ignore un double clic sur la confirmation', () => {
    show();
    button().click();
    fixture.detectChanges();
    button().dispatchEvent(new MouseEvent('click', { detail: 2 }));
    expect(fixture.nativeElement.textContent).toContain('Confirmer l’achat du modèle Diagonale');
    fixture.nativeElement.querySelector('.kit-secondary-button').click();
    fixture.detectChanges();
    expect(button().textContent).toContain('Acheter');
    http.expectNone('/api/auth/csrf');
  });

  it('désactive un achat si le solde est insuffisant', () => {
    show({ ...initial, balance: 2499 });
    expect(button().disabled).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Solde de Moskitos insuffisant.');
  });

  it('bloque tout nouvel achat pendant la resynchronisation après une erreur réseau', () => {
    show();
    confirm().error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(button()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Le paiement n’a pas pu être confirmé');
    http.expectOne(clubUrl).flush({ ...club, balance: 0 });
    http.expectOne(kitUrl).flush(purchased);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Maillot possédé.');
    expect(button()).toBeNull();
  });

  it('relit la collection lors du retour dans la boutique et après réinitialisation du club', () => {
    show();
    confirm().flush(purchased);
    fixture.destroy();
    fixture = TestBed.createComponent(ClubShop);
    show(purchased);
    expect(button()).toBeNull();

    fixture.destroy();
    TestBed.inject(CurrentClub).invalidate();
    fixture = TestBed.createComponent(ClubShop);
    show(purchased);
    expect(fixture.nativeElement.textContent).toContain('Maillot possédé.');
  });

  it('garde le paiement indisponible si la relecture échoue et laisse relancer la consultation', () => {
    show();
    confirm().flush({ detail: 'Solde de Moskitos insuffisant.' }, { status: 409, statusText: 'Conflict' });
    http.expectOne(clubUrl).flush({ ...club, balance: 100 });
    http.expectOne(kitUrl).flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(button()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Solde de Moskitos insuffisant.');

    fixture.nativeElement.querySelector('.kit-secondary-button').click();
    http.expectOne(kitUrl).flush({ ...initial, balance: 100 });
    fixture.detectChanges();
    expect(button().disabled).toBe(true);
    http.expectNone(kitUrl + '/purchases');
  });

  it('affiche une erreur si le club est indisponible', () => {
    fixture.detectChanges();
    http.expectOne(clubUrl).flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Impossible de charger la boutique.');
  });

  it('gère une absence de club', () => {
    fixture.detectChanges();
    http.expectOne(clubUrl).flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Aucun club trouvé.');
  });
});
