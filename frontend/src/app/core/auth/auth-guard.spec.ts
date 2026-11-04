import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Observable, firstValueFrom } from 'rxjs';
import { vi } from 'vitest';

import { Auth } from './auth';
import { authGuard } from './auth-guard';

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
      throwError(() => new Error('401 Unauthorized'))
    );

    const result = TestBed.runInInjectionContext(
      () => authGuard({} as any, {} as any)
    );

    const urlTree = await firstValueFrom(result as Observable<UrlTree>);

    expect(router.serializeUrl(urlTree)).toBe('/login');
  });
});
