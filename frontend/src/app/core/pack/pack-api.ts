import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { switchMap } from 'rxjs';

import { Auth } from '../auth/auth';
import type { SquadPlayerResponse } from '../club/club-api';

export interface PackAvailability {
  readonly available: boolean;
  readonly nextAvailableAt: string | null;
  readonly packNumber: number;
  readonly availablePacks: number;
  readonly nextRefillAt: string | null;
}

export interface PackOpening {
  readonly packNumber: number;
  readonly openedAt: string;
  readonly cards: readonly SquadPlayerResponse[];
  readonly confirmed: boolean;
}

export interface PackConfirmation {
  readonly packNumber: number;
  readonly confirmedAt: string;
  readonly recruitIds: readonly number[];
  readonly departureIds: readonly number[];
  readonly finalSquadSize: number;
}

@Injectable({ providedIn: 'root' })
export class PackApi {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(Auth);
  private readonly url = '/api/clubs/me/packs';

  getAvailability() {
    return this.http.get<PackAvailability | null>(`${this.url}/availability`);
  }

  openPack(packNumber: number) {
    return this.auth.initializeCsrf().pipe(
      switchMap(() => this.http.post<PackOpening>(`${this.url}/${packNumber}/open`, {})),
    );
  }

  confirmPack(
    packNumber: number,
    recruitIds: readonly number[],
    departureIds: readonly number[],
  ) {
    return this.auth.initializeCsrf().pipe(
      switchMap(() =>
        this.http.post<PackConfirmation>(`${this.url}/${packNumber}/confirm`, {
          recruitIds,
          departureIds,
        }),
      ),
    );
  }

  getOpening(packNumber: number) {
    return this.http.get<PackOpening>(`${this.url}/${packNumber}`);
  }
}