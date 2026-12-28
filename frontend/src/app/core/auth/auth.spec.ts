import { vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';

import { Auth } from './auth';
import { CurrentClub } from '../club/current-club';

describe('Auth', () => {
  let service: Auth;
  let httpMock: HttpTestingController;
  it('efface le club en mémoire à expiration de session', () => {
    const club = TestBed.inject(CurrentClub);
    club.load().subscribe();
    httpMock.expectOne('/api/clubs/me').flush({ balance: 240 });
    expect(club.club()?.balance).toBe(240);
    const error = vi.fn();
    service.getCurrentUser().subscribe({ error });
    httpMock.expectOne('/api/auth/me').flush('Expired', { status: 401, statusText: 'Unauthorized' });
    expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 401 }));
    expect(club.club()).toBeUndefined();
  });

  it('transmet le jeton XSRF actualisé uniquement pour la mutation', () => {
    try {
      for (const token of ['initial', 'renewed']) {
        document.cookie = `XSRF-TOKEN=${token}; path=/`;
        service.initializeCsrf().subscribe();
        const get = httpMock.expectOne('/api/auth/csrf');
        expect(get.request.headers.has('X-XSRF-TOKEN')).toBe(false);
        get.flush(null);
        service.logout().subscribe();
        const post = httpMock.expectOne('/api/auth/logout');
        expect(post.request.headers.get('X-XSRF-TOKEN')).toBe(token);
        post.flush(null);
      }
    } finally {
      document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/';
    }
  });

  it('should login a user', () => {
    const credentials = {
      email: 'coachtest@example.com',
      password: 'TestCoach123!',
    };

    const expectedUser = {
      id: 1,
      username: 'CoachTest',
      email: 'coachtest@example.com',
    };

    service.login(credentials).subscribe((user) => {
      expect(user).toEqual(expectedUser);
    });

    const request = httpMock.expectOne('/api/auth/login');

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(credentials);

    request.flush(expectedUser);
  });
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        Auth,
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });

    service = TestBed.inject(Auth);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should request a CSRF token', () => {
    service.initializeCsrf().subscribe();

    const request = httpMock.expectOne('/api/auth/csrf');

    expect(request.request.method).toBe('GET');

    request.flush(null);
  });
  it('should register a new user', () => {
    const registrationData = {
      username: 'NouveauCoach',
      email: 'nouveau@example.com',
      password: 'Coach123!',
    };

    const expectedUser = {
      id: 2,
      username: 'NouveauCoach',
      email: 'nouveau@example.com',
    };

    service.register(registrationData).subscribe((user) => {
      expect(user).toEqual(expectedUser);
    });

    const request = httpMock.expectOne('/api/auth/register');

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(registrationData);

    request.flush(expectedUser);
  });
  it('should logout the current user', () => {
    const club = TestBed.inject(CurrentClub);
    club.load().subscribe();
    httpMock.expectOne('/api/clubs/me').flush({ balance: 100 });
    expect(club.club()?.balance).toBe(100);

    let logoutCompleted = false;

    service.logout().subscribe(() => {
      logoutCompleted = true;
    });

    const request = httpMock.expectOne('/api/auth/logout');

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({});

    // Spring Boot répond 204 No Content
    request.flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    expect(logoutCompleted).toBe(true);
    expect(club.club()).toBeUndefined();
  });
  it('should retrieve the current authenticated user', () => {
    const expectedEmail = 'coachtest@example.com';

    service.getCurrentUser().subscribe((email) => {
      expect(email).toBe(expectedEmail);
    });

    const request = httpMock.expectOne('/api/auth/me');

    expect(request.request.method).toBe('GET');
    expect(request.request.responseType).toBe('text');

    request.flush(expectedEmail);
  });

  it('annule la lecture du club précédent lors d’un changement de compte', () => {
    const club = TestBed.inject(CurrentClub);
    service.getCurrentUser().subscribe();
    httpMock.expectOne('/api/auth/me').flush('first@example.test');
    club.load().subscribe();
    const oldRequest = httpMock.expectOne('/api/clubs/me');

    service.getCurrentUser().subscribe();
    httpMock.expectOne('/api/auth/me').flush('second@example.test');
    expect(oldRequest.cancelled).toBe(true);
    expect(club.club()).toBeUndefined();

    club.load().subscribe();
    httpMock.expectOne('/api/clubs/me').flush({ id: 2, balance: 0 });
    expect(club.club()?.balance).toBe(0);
  });

  it('conserve la première lecture du club lorsque le garde confirme la session en parallèle', () => {
    const club = TestBed.inject(CurrentClub);
    service.getCurrentUser().subscribe();
    club.load().subscribe();
    const currentRequest = httpMock.expectOne('/api/clubs/me');

    httpMock.expectOne('/api/auth/me').flush('coach@example.test');
    expect(currentRequest.cancelled).toBe(false);
    currentRequest.flush({ id: 1, balance: 25 });
    expect(club.club()?.balance).toBe(25);
  });
});
