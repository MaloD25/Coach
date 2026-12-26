import { Component, Input } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';
import { By } from '@angular/platform-browser';
import { vi } from 'vitest';

import { ClubCreation } from './club-creation';
import type { ClubPalette } from '../../shared/kit/club-palette';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';

// Remplace le rendu Canvas pendant les tests.
// Nous testons ici le formulaire, pas le dessin du maillot.
@Component({
  selector: 'app-kit-preview',
  standalone: true,
  template: ''
})
class KitPreviewStub {
  @Input() resolution = 1024;
  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
  @Input() kitStyle = '';
  @Input() logoPalette?: ClubPalette;
}

describe('ClubCreation', () => {
  let component: ClubCreation;
  let fixture: ComponentFixture<ClubCreation>;
  let httpMock: HttpTestingController;
  let router: Router;
  let featuresRequest: ReturnType<HttpTestingController['expectOne']>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ClubCreation],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    })
      .overrideComponent(ClubCreation, {
        remove: { imports: [KitPreview] },
        add: { imports: [KitPreviewStub] }
      })
      .compileComponents();

    fixture = TestBed.createComponent(ClubCreation);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);

    fixture.detectChanges();
    featuresRequest = httpMock.expectOne('/api/clubs/me/calendar/features');
  });

  afterEach(() => {
    httpMock.verify();
    vi.restoreAllMocks();
  });

  // Prépare un formulaire valide pour nos tests.
  function fillValidForm(): void {
    component.clubName = 'FC Rivière';
    component.stadiumName = 'Stade de la Rivière';
    component.city = 'Montpellier';
    component.country = 'France';

    component.selectedLogo = 'montagne';
    component.primaryColor = '#123456';
    component.secondaryColor = '#FFFFFF';
    component.accentColor = '#D4AF37';

    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  }

  function advance(): void {
    component.continue();
    fixture.detectChanges();
    httpMock.expectNone('/api/auth/csrf');
    httpMock.expectNone('/api/clubs');
  }

  // Lance la création et simule le jeton CSRF.
  function startCreation() {
    if (component.step() === 0) advance();
    if (component.step() === 1) advance();
    component.continue();

    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    return httpMock.expectOne('/api/clubs');
  }

  it('conserve les choix au retour et attend la confirmation finale après un rejet', async () => {
    featuresRequest.flush({ championsLeagueEnabled: true, europaLeagueEnabled: false });
    const page: HTMLElement = fixture.nativeElement;
    expect(page.querySelector('#supportersName')).toBeNull();
    fillValidForm();
    advance();
    component.selectedLogo = 'wolf';
    component.chooseColor('#123456');
    advance();
    component.selectedKit = 'rayures';
    component.chooseColor('#bb4455');
    component.previous();
    fixture.detectChanges();
    expect(component.color('primary')).toBe('#123456');
    component.previous();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(page.querySelector<HTMLInputElement>('#clubName')?.value).toBe('FC Rivière');
    const request = startCreation();
    expect(request.request.body).toMatchObject({
      logoId: 'wolf', homeKitId: 'rayures', primaryColor: '#bb4455', supportersName: null
    });
    request.flush({ error: 'Réessaie' }, { status: 400, statusText: 'Bad Request' });
    expect(component.step()).toBe(2);
    expect(component.loading()).toBe(false);
    expect(component.errorMessage()).toBe('Réessaie');
    const retry = startCreation();
    expect(retry.request.body).toEqual(request.request.body);
    retry.error(new ProgressEvent('error'));
    expect(component.errorMessage()).toContain('Impossible de contacter');
  });

  it('doit créer le composant', () => {
    expect(component).toBeTruthy();
    featuresRequest.flush({
      championsLeagueEnabled: false,
      europaLeagueEnabled: false
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#europeanChoice')).toBeNull();
  });

  it('transmet le choix de Ligue des champions lorsque le backend l’autorise', async () => {
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    featuresRequest.flush({
      championsLeagueEnabled: true,
      europaLeagueEnabled: false
    }); fixture.detectChanges();
    await fixture.whenStable();
    const select: HTMLSelectElement = fixture.nativeElement.querySelector('#europeanChoice');
    expect(select.querySelector<HTMLOptionElement>('[value="EUROPA_LEAGUE"]')?.disabled).toBe(true);
    select.value = 'CHAMPIONS_LEAGUE';
    select.dispatchEvent(new Event('change'));
    fillValidForm();
    const request = startCreation();
    expect(request.request.body.europeanChoice).toBe('CHAMPIONS_LEAGUE');
    request.flush({ id: 1 });
  });
  it('transmet le choix de Ligue Europa lorsque le backend l’autorise', async () => {
    vi.spyOn(router, 'navigate').mockResolvedValue(true);

    featuresRequest.flush({
      championsLeagueEnabled: true,
      europaLeagueEnabled: true
    });

    fixture.detectChanges();
    await fixture.whenStable();

    const select: HTMLSelectElement =
      fixture.nativeElement.querySelector('#europeanChoice');

    expect(
      select.querySelector<HTMLOptionElement>(
        '[value="EUROPA_LEAGUE"]'
      )?.disabled
    ).toBe(false);

    select.value = 'EUROPA_LEAGUE';
    select.dispatchEvent(new Event('change'));

    fillValidForm();

    const request = startCreation();

    expect(request.request.body.europeanChoice)
      .toBe('EUROPA_LEAGUE');

    request.flush({ id: 1 });
  });
  it('autorise la Ligue Europa lorsque la Ligue des champions est désactivée', async () => {
    vi.spyOn(router, 'navigate').mockResolvedValue(true);

    featuresRequest.flush({
      championsLeagueEnabled: false,
      europaLeagueEnabled: true
    });

    fixture.detectChanges();
    await fixture.whenStable();

    const select: HTMLSelectElement =
      fixture.nativeElement.querySelector('#europeanChoice');

    expect(select).toBeTruthy();

    expect(
      select.querySelector<HTMLOptionElement>(
        '[value="CHAMPIONS_LEAGUE"]'
      )?.disabled
    ).toBe(true);

    expect(
      select.querySelector<HTMLOptionElement>(
        '[value="EUROPA_LEAGUE"]'
      )?.disabled
    ).toBe(false);

    select.value = 'EUROPA_LEAGUE';
    select.dispatchEvent(new Event('change'));

    fillValidForm();

    const request = startCreation();

    expect(request.request.body.europeanChoice)
      .toBe('EUROPA_LEAGUE');

    request.flush({ id: 1 });
  });
  it('refuse la Ligue Europa lorsque le backend la désactive', () => {
    featuresRequest.flush({
      championsLeagueEnabled: true,
      europaLeagueEnabled: false
    });

    fillValidForm();

    component.europeanChoice = 'EUROPA_LEAGUE';
    component.continue();

    expect(component.errorMessage()).toBe(
      'Cette compétition européenne est indisponible.'
    );

    httpMock.expectNone('/api/auth/csrf');
    httpMock.expectNone('/api/clubs');

    expect(component.loading()).toBe(false);
  });
  it('enregistre la personnalisation et redirige vers le dashboard', () => {
    featuresRequest.flush({
      championsLeagueEnabled: false,
      europaLeagueEnabled: false
    }); const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    fillValidForm();

    const request = startCreation();

    expect(request.request.method).toBe('POST');

    expect(request.request.body).toEqual({
      name: 'FC Rivière',
      stadiumName: 'Stade de la Rivière',
      city: 'Montpellier',
      country: 'France',
      supportersName: null,
      logoId: 'montagne',
      homeKitId: 'classique',
      primaryColor: '#123456',
      secondaryColor: '#FFFFFF',
      detailColor: '#D4AF37'
    });

    request.flush({
      ...request.request.body,
      id: 1,
      balance: 0,
      supportersCount: 0,
      stadiumLevel: 1
    }, {
      status: 201,
      statusText: 'Created'
    });

    expect(navigateSpy).toHaveBeenCalledWith(['/club']);
    expect(component.loading()).toBe(false);
    expect(component.errorMessage()).toBe('');
  });

  it('présente les douze blasons et les trois maillots de départ illustrés', async () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    fillValidForm();
    component.selectedLogo = 'lion';
    advance();
    expect(page.querySelectorAll('input[name="logoId"]')).toHaveLength(12);
    expect(page.querySelector<HTMLInputElement>('input[name="logoId"]:checked')?.value).toBe('lion');
    expect(page.querySelector('.color-row')).toBeNull();
    expect(page.querySelector('.selection-note')?.textContent).toContain('couleurs d’origine');

    advance();
    expect(page.querySelectorAll('input[name="homeKitId"]')).toHaveLength(3);
    const thumbnails = fixture.debugElement.queryAll(By.css('.kit-choice app-kit-preview'));
    expect(thumbnails.map(tile => (tile.componentInstance as KitPreviewStub).kitStyle))
      .toEqual(['classique', 'rayures', 'diagonale']);
  });

  it('met à jour les aperçus et transmet la palette du blason indépendamment du maillot', async () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fillValidForm();
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    advance();
    page.querySelector<HTMLInputElement>('input[name="logoId"][value="wolf"]')!.click();
    fixture.detectChanges();

    const dialog = page.querySelector('dialog')!;
    dialog.showModal = vi.fn();
    dialog.close = vi.fn();
    page.querySelector<HTMLButtonElement>('.color-row')!.click();
    expect(dialog.showModal).toHaveBeenCalledOnce();
    page.querySelector<HTMLButtonElement>('dialog button[aria-label="Bleu marine"]')!.click();
    component.activeChannel.set('secondary');
    fixture.detectChanges();
    const secondary = page.querySelector<HTMLInputElement>('input[type=color]')!;
    secondary.value = '#ee33aa';
    secondary.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    advance();
    page.querySelector<HTMLInputElement>('input[name="homeKitId"][value="rayures"]')!.click();
    fixture.detectChanges();
    const preview = fixture.debugElement.query(By.css('.preview-kit')).componentInstance as KitPreviewStub;
    expect(preview.kitStyle).toBe('rayures');
    expect(preview.logoId).toBe('wolf');
    expect(preview.primary).toBe('#123456');
    expect(preview.logoPalette).toEqual({ primary: '#243c67', secondary: '#ee33aa', details: '#c9a24e' });

    const request = startCreation();
    expect(request.request.body).toMatchObject({
      homeKitId: 'rayures',
      logoId: 'wolf',
      primaryColor: '#123456',
      secondaryColor: '#FFFFFF',
      detailColor: '#D4AF37',
      logoPalette: { primaryColor: '#243c67', secondaryColor: '#ee33aa', detailColor: '#c9a24e' },
    });
    request.flush({ id: 1 });
  });

  it('masque la palette et l’omet après le retour à un ancien blason', async () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fillValidForm();
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    advance();
    page.querySelector<HTMLInputElement>('input[name="logoId"][value="eagle"]')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.color-row')).toBeTruthy();
    const dialog = page.querySelector('dialog')!;
    dialog.showModal = vi.fn();
    dialog.close = vi.fn();
    page.querySelector<HTMLButtonElement>('.color-row')!.click();
    expect(dialog.showModal).toHaveBeenCalledOnce();
    page.querySelector<HTMLButtonElement>('dialog button[aria-label="Bleu marine"]')!.click();

    page.querySelector<HTMLInputElement>('input[name="logoId"][value="tour"]')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.color-row')).toBeNull();
    const request = startCreation();
    expect(request.request.body).not.toHaveProperty('logoPalette');
    request.flush({ id: 1 });
  });

  it('refuse un formulaire dont le nom est vide', () => {
    fillValidForm();

    component.clubName = '   ';
    component.continue();

    expect(component.errorMessage()).toBe(
      'Complète tous les champs obligatoires.'
    );

    httpMock.expectNone('/api/auth/csrf');
    httpMock.expectNone('/api/clubs');

    expect(component.loading()).toBe(false);
  });

  it('affiche une erreur si le club existe déjà', () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    fillValidForm();

    const request = startCreation();

    request.flush(
      { error: 'Un club existe déjà pour cet utilisateur.' },
      {
        status: 409,
        statusText: 'Conflict'
      }
    );

    expect(component.errorMessage()).toContain(
      'Tu possèdes déjà un club'
    );

    expect(navigateSpy).not.toHaveBeenCalled();
    expect(component.loading()).toBe(false);
  });

  it('affiche une erreur si les données sont invalides', () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    fillValidForm();

    const request = startCreation();

    request.flush(
      { error: 'Logo inconnu' },
      {
        status: 400,
        statusText: 'Bad Request'
      }
    );

    expect(component.errorMessage()).toBe('Logo inconnu');

    expect(navigateSpy).not.toHaveBeenCalled();
    expect(component.loading()).toBe(false);
  });

  it('empêche deux créations pendant le chargement', () => {
    featuresRequest.flush({ championsLeagueEnabled: false, europaLeagueEnabled: false });
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    fillValidForm();

    advance();
    advance();
    // L'utilisateur clique deux fois rapidement.
    component.continue();
    component.continue();

    expect(component.loading()).toBe(true);

    const csrfRequests = httpMock.match('/api/auth/csrf');
    expect(csrfRequests.length).toBe(1);

    csrfRequests[0].flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    const requests = httpMock.match('/api/clubs');

    expect(requests.length).toBe(1);

    requests[0].flush({
      ...requests[0].request.body,
      id: 1,
      balance: 0,
      supportersCount: 0,
      stadiumLevel: 1
    }, {
      status: 201,
      statusText: 'Created'
    });

    expect(navigateSpy).toHaveBeenCalledWith(['/club']);
    expect(component.loading()).toBe(false);
  });

  it('refuse une réponse partielle puis une indisponibilité HTTP sans valider le formulaire', () => {
    fillValidForm();
    featuresRequest.flush({ championsLeagueEnabled: false });
    fixture.detectChanges();
    expect(component.featuresState()).toBe('unavailable');
    fixture.nativeElement.querySelector('.retry-features').click();
    httpMock.expectOne('/api/clubs/me/calendar/features').flush(null, { status: 503, statusText: 'Unavailable' });
    advance();
    expect(component.featuresState()).toBe('unavailable');
    expect(component.step()).toBe(0);
  });

  it('attend les options européennes et conserve la saisie après une erreur réseau', () => {
    fillValidForm();
    advance();
    expect(component.step()).toBe(0);
    featuresRequest.error(new ProgressEvent('error'));
    fixture.detectChanges();
    advance();
    expect(component.step()).toBe(0);
    fixture.nativeElement.querySelector('.retry-features').click();
    httpMock.expectOne('/api/clubs/me/calendar/features').flush({ championsLeagueEnabled: true, europaLeagueEnabled: false });
    expect(component.clubName).toBe('FC Rivière');
    advance();
    expect(component.step()).toBe(1);
  });
});
