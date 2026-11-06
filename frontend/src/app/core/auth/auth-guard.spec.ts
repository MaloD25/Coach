import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Observable, firstValueFrom } from 'rxjs';
import { vi } from 'vitest';

import { Auth } from './auth';
import { authGuard } from './auth-guard';
import { HttpErrorResponse } from '@angular/common/http';

describe('authGuard', () => {
  let router: Router;
  let auth: { getCurrentUser: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    auth = {
      getCurrentUser: vi.fn(),
    };

    TestBed.configureTestingModule({
      providers: [
        { provide: Auth, useValue: auth },
      ],
    });

    router = TestBed.inject(Router);
  });

  it('autorise un utilisateur connecté', async () => {
    auth.getCurrentUser.mockReturnValue(of('malo@test.fr'));

    const result = TestBed.runInInjectionContext(
      () => authGuard({} as any, {} as any)
    );

    expect(await firstValueFrom(result as Observable<boolean>)).toBe(true);
  });

  it('redirige un utilisateur non connecté vers /login', async () => {
    auth.getCurrentUser.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const result = TestBed.runInInjectionContext(
      () => authGuard({} as any, {} as any)
    );

    const urlTree = await firstValueFrom(result as Observable<UrlTree>);

    expect(router.serializeUrl(urlTree)).toBe('/login');
  });


  it('redirige vers la page erreur si le serveur ne répond pas', async () => {
    auth.getCurrentUser.mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 0
      }))
    );

    const result = TestBed.runInInjectionContext(
      () => authGuard({} as any, {} as any)
    );

    const urlTree = await firstValueFrom(
      result as Observable<UrlTree>
    );

    expect(router.serializeUrl(urlTree))
      .toBe('/service-unavailable');
  });

  it('redirige vers la page erreur si le serveur renvoie 500', async () => {
    auth.getCurrentUser.mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 500
      }))
    );

    const result = TestBed.runInInjectionContext(
      () => authGuard({} as any, {} as any)
    );

    const urlTree = await firstValueFrom(
      result as Observable<UrlTree>
    );

    expect(router.serializeUrl(urlTree))
      .toBe('/service-unavailable');
  });

});
