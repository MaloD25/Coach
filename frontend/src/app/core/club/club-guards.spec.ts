
import { TestBed } from '@angular/core/testing';
import {
  CanActivateFn,
  Router,
  UrlTree,
  provideRouter
} from '@angular/router';

import { HttpErrorResponse } from '@angular/common/http';
import { EMPTY, firstValueFrom, Observable, of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { ClubApi, ClubResponse } from './club-api';
import {
  clubRequiredGuard,
  clubCreationGuard
} from './club-guards';

describe('Club guards', () => {
  let router: Router;
  let clubApi: { getMyClub: ReturnType<typeof vi.fn> };

  const existingClub: ClubResponse = {
    id: 1,
    name: 'Coach FC',
    stadiumName: 'Coach Arena',
    city: 'Montpellier',
    country: 'France',
    supportersName: null,
    logoId: 'lion',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36',
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1
  };

  beforeEach(() => {
    clubApi = {
      getMyClub: vi.fn(),
    };

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: ClubApi, useValue: clubApi }
      ]
    });

    router = TestBed.inject(Router);
  });

  async function executeGuard(
    guard: CanActivateFn
  ): Promise<boolean | UrlTree> {

    const result = TestBed.runInInjectionContext(
      () => guard({} as any, {} as any)
    );

    return firstValueFrom(
      result as Observable<boolean | UrlTree>
    );
  }

  it('autorise le dashboard si le club existe', async () => {
    clubApi.getMyClub.mockReturnValue(of(existingClub));

    expect(await executeGuard(clubRequiredGuard)).toBe(true);
  });

  it('annule la navigation si la lecture du club a été invalidée', async () => {
    clubApi.getMyClub.mockReturnValue(EMPTY);

    expect(await executeGuard(clubRequiredGuard)).toBe(false);
  });

  it('redirige vers la création si aucun club', async () => {
    clubApi.getMyClub.mockReturnValue(of(null));

    const result = await executeGuard(clubRequiredGuard);

    expect(router.serializeUrl(result as UrlTree))
      .toBe('/create-club');
  });

  it('autorise la création si aucun club', async () => {
    clubApi.getMyClub.mockReturnValue(of(null));

    expect(await executeGuard(clubCreationGuard)).toBe(true);
  });

  it('redirige vers le dashboard si le club existe', async () => {
    clubApi.getMyClub.mockReturnValue(of(existingClub));

    const result = await executeGuard(clubCreationGuard);

    expect(router.serializeUrl(result as UrlTree))
      .toBe('/club');
  });

  it('redirige vers login si la session est expirée', async () => {
    clubApi.getMyClub.mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 401
      }))
    );

    const result = await executeGuard(clubRequiredGuard);

    expect(router.serializeUrl(result as UrlTree))
      .toBe('/login');
  });

  it('affiche une erreur si le backend est indisponible', async () => {
    clubApi.getMyClub.mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 500
      }))
    );

    const result = await executeGuard(clubRequiredGuard);

    expect(router.serializeUrl(result as UrlTree))
      .toBe('/service-unavailable');
  });
});
