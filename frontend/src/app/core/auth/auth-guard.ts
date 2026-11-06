
import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';

import { Auth } from './auth';

export const authGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  const router = inject(Router);

  return auth.getCurrentUser().pipe(
    map(() => true),

    catchError((error: HttpErrorResponse) => {

      // Utilisateur non authentifié.
      if (error.status === 401 || error.status === 403) {
        return of(router.createUrlTree(['/login']));
      }

      // Erreur réseau ou problème du serveur.
      return of(
        router.createUrlTree(['/service-unavailable'])
      );
    })
  );
};
