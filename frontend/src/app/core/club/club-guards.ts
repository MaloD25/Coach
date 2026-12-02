
import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, defaultIfEmpty, map, of } from 'rxjs';

import { ClubApi } from './club-api';

// Fonction commune aux deux protections.
// requiresClub = true : il faut posséder un club.
// requiresClub = false : il ne faut pas encore posséder de club.

function checkClubAccess(requiresClub: boolean): CanActivateFn {
  return () => {
    const clubApi = inject(ClubApi);
    const router = inject(Router);

    return clubApi.getMyClub().pipe(
      map((club) => {
        const hasClub = club !== null;

        if (hasClub === requiresClub) {
          return true;
        }

        return router.createUrlTree([
          requiresClub ? '/create-club' : '/club'
        ]);
      }),

      catchError((error: HttpErrorResponse) => {
        // Session absente ou expirée.
        if (error.status === 401 || error.status === 403) {
          return of(router.createUrlTree(['/login']));
        }

        // Ne pas confondre une panne du serveur
        // avec l'absence d'un club.
        return of(
          router.createUrlTree(['/service-unavailable'])
        );
      }),
      defaultIfEmpty(false)
    );
  };
}

// Réservé aux utilisateurs ayant créé un club.
export const clubRequiredGuard = checkClubAccess(true);

// Réservé aux utilisateurs n'ayant pas encore de club.
export const clubCreationGuard = checkClubAccess(false);
