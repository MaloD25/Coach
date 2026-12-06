
import { Component, Input } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';
import { vi } from 'vitest';

import { ClubCreation } from './club-creation';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';

// Remplace le rendu Canvas pendant les tests.
// Nous testons ici le formulaire, pas le dessin du maillot.
@Component({
  selector: 'app-kit-preview',
  standalone: true,
  template: ''
})
class KitPreviewStub {
  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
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
    component.supportersName = 'Les Riviérois';

    component.selectedLogo = 'montagne';
    component.primaryColor = '#123456';
    component.secondaryColor = '#FFFFFF';
    component.accentColor = '#D4AF37';

    fixture.detectChanges();
  }

  // Lance la création et simule le jeton CSRF.
  function startCreation() {
    component.continue();

    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    return httpMock.expectOne('/api/clubs');
  }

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
      supportersName: 'Les Riviérois',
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
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    fillValidForm();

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
});
