
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';
import { vi } from 'vitest';

import { Login } from './login';
import { ClubResponse } from '../../core/club/club-api';

describe('Login', () => {
  let component: Login;
  let fixture: ComponentFixture<Login>;
  let httpMock: HttpTestingController;
  let router: Router;

  const credentials = {
    email: 'coach@test.fr',
    password: 'Password123!'
  };

  const user = {
    id: 1,
    username: 'CoachTest',
    email: 'coach@test.fr'
  };

  const club: ClubResponse = {
    id: 1,
    name: 'Coach FC',
    stadiumName: 'Coach Arena',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les Coachois',
    logoId: 'lion',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36',
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(Login);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);

    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
    vi.restoreAllMocks();
  });

  // Prépare une connexion et simule une authentification réussie.
  function loginSuccessfully(): void {
    component.loginForm.patchValue(credentials);
    component.onSubmit();

    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    const loginRequest = httpMock.expectOne('/api/auth/login');

    expect(loginRequest.request.method).toBe('POST');
    expect(loginRequest.request.body).toEqual(credentials);

    loginRequest.flush(user);
  }

  it('garde le champ suivant visible après insertion d’une erreur', async () => {
    const page: HTMLElement = fixture.nativeElement;
    const email = page.querySelector<HTMLInputElement>('#email')!;
    const password = page.querySelector<HTMLInputElement>('#password')!;
    password.getBoundingClientRect = () => new DOMRect(0, window.innerHeight - 10, 200, 44);
    password.scrollIntoView = vi.fn();
    email.focus();
    password.focus();
    await fixture.whenStable();
    expect(page.querySelector('.error')).not.toBeNull();
    expect(document.activeElement).toBe(password);
    expect(password.scrollIntoView).toHaveBeenCalledWith({ block: 'nearest', behavior: 'instant' });
  });

  it('doit créer le composant', () => {
    expect(component).toBeTruthy();
  });

  it('redirige vers le dashboard si le club existe', () => {
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    loginSuccessfully();

    const clubRequest = httpMock.expectOne('/api/clubs/me');

    expect(clubRequest.request.method).toBe('GET');

    clubRequest.flush(club);

    expect(navigateSpy).toHaveBeenCalledWith(['/club']);
    expect(component.loading()).toBe(false);
    expect(component.errorMessage()).toBe('');
  });

  it('redirige vers la création si aucun club n’existe', () => {
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    loginSuccessfully();

    const clubRequest = httpMock.expectOne('/api/clubs/me');

    clubRequest.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    expect(navigateSpy).toHaveBeenCalledWith(['/create-club']);
    expect(component.loading()).toBe(false);
  });

  it('ne redirige pas si la vérification du club échoue', () => {
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    loginSuccessfully();

    const clubRequest = httpMock.expectOne('/api/clubs/me');

    clubRequest.flush(
      { error: 'Erreur serveur' },
      {
        status: 500,
        statusText: 'Internal Server Error'
      }
    );

    expect(navigateSpy).not.toHaveBeenCalled();
    expect(component.errorMessage()).not.toBe('');
    expect(component.loading()).toBe(false);
  });

  it('refuse les identifiants incorrects', () => {
    const navigateSpy = vi.spyOn(router, 'navigate')
      .mockResolvedValue(true);

    component.loginForm.patchValue(credentials);
    component.onSubmit();

    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    const loginRequest = httpMock.expectOne('/api/auth/login');

    loginRequest.flush(
      { error: 'Identifiants invalides' },
      {
        status: 401,
        statusText: 'Unauthorized'
      }
    );

    httpMock.expectNone('/api/clubs/me');

    expect(component.errorMessage()).toBe(
      'Email ou mot de passe incorrect.'
    );

    expect(navigateSpy).not.toHaveBeenCalled();
    expect(component.loading()).toBe(false);
  });

  it('ne redirige plus après destruction pendant la lecture du club', () => {
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    loginSuccessfully();
    const pending = httpMock.expectOne('/api/clubs/me');
    fixture.destroy();
    if (!pending.cancelled) pending.flush(club);
    expect(navigate).not.toHaveBeenCalled();
  });
});
