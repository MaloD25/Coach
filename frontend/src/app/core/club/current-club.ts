import { HttpClient } from '@angular/common/http';
import { inject, Injectable, Injector, signal } from '@angular/core';
import { defer, finalize, Observable, of, shareReplay, Subject, takeUntil, tap } from 'rxjs';
import type { ClubResponse } from './club-api';
import type { ClubStadium } from './stadium-catalog';

@Injectable({ providedIn: 'root' })
export class CurrentClub {
  private readonly injector = inject(Injector);
  private readonly value = signal<ClubResponse | null | undefined>(undefined);
  private readonly invalidated = new Subject<void>();
  private request?: Observable<ClubResponse | null>;
  private email: string | null | undefined;

  readonly club = this.value.asReadonly();

  load(): Observable<ClubResponse | null> {
    return defer(() => {
      const current = this.value();
      if (current !== undefined) {
        return of(current);
      }

      this.request ??= this.injector.get(HttpClient).get<ClubResponse | null>('/api/clubs/me').pipe(
        takeUntil(this.invalidated),
        tap(club => this.value.set(club)),
        finalize(() => { this.request = undefined; }),
        shareReplay(1),
      );
      return this.request;
    });
  }

  invalidate(): void {
    this.value.set(undefined);
    this.invalidated.next();
  }

  applyStadium(before: ClubResponse | null | undefined, stadium: ClubStadium): void {
    if (before && this.value() === before &&
      (before.balance !== stadium.balance || before.stadiumLevel !== stadium.current.level)) {
      this.value.set({ ...before, balance: stadium.balance, stadiumLevel: stadium.current.level });
    }
  }

  refresh(): void {
    this.invalidate();
    // The sporting operation has already succeeded. A later navigation can retry this read.
    this.load().subscribe({ error: () => {} });
  }

  setUser(email: string | null): void {
    if (this.email === undefined) {
      // On a fresh page the auth and club guards can read the same session in parallel.
      this.email = email;
    } else if (this.email !== email) {
      this.resetSession(email);
    }
  }

  resetSession(email: string | null): void {
    this.email = email;
    this.invalidate();
  }
}
