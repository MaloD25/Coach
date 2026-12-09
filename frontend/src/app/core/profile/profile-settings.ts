import { DestroyRef, Injectable, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { tap } from 'rxjs';
import { CurrentClub } from '../club/current-club';
import { ProfileApi, ProfilePreferences } from './profile-api';

const DEFAULTS: Readonly<ProfilePreferences> = {
  matchSpeed: 1,
  ballonOrAnimation: true,
  reducedMotion: false,
  confirmQuickSimulation: false,
  packNotifications: false,
};

@Injectable({ providedIn: 'root' })
export class ProfileSettings {
  private readonly api = inject(ProfileApi);
  private readonly session = inject(CurrentClub).profileSession;
  private readonly destroyRef = inject(DestroyRef);
  private readonly media = globalThis.matchMedia?.('(prefers-reduced-motion: reduce)');
  private readonly systemMotion = signal(this.media?.matches ?? false);
  private readonly state = signal<{ session: { email: string }; value?: ProfilePreferences; failed?: boolean } | null>(null);

  readonly saved = computed(() => this.state()?.session === this.session() ? this.state()?.value : undefined);
  readonly value = computed(() => this.saved() ?? DEFAULTS);
  readonly failed = computed(() => this.state()?.session === this.session() && this.state()?.failed === true);
  readonly reducedMotion = computed(() => this.systemMotion() || this.value().reducedMotion);

  constructor() {
    const update = (event: MediaQueryListEvent) => this.systemMotion.set(event.matches);
    this.media?.addEventListener?.('change', update);
    this.destroyRef.onDestroy(() => this.media?.removeEventListener?.('change', update));
    effect(onCleanup => {
      const session = this.session();
      if (!session) {
        this.state.set(null);
        return;
      }
      const request = this.fetch(session);
      onCleanup(() => request.unsubscribe());
    });
  }

  retry(): void {
    const session = this.session();
    if (session && this.failed()) this.fetch(session);
  }

  save(preferences: ProfilePreferences) {
    const session = this.session();
    return this.api.savePreferences(preferences).pipe(
      tap(value => {
        if (session && this.session() === session) this.state.set({ session, value });
      }),
    );
  }

  private fetch(session: { email: string }) {
    this.state.set({ session });
    return this.api.preferences().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => {
        if (this.session() === session) this.state.set({ session, value });
      },
      error: () => {
        if (this.session() === session) this.state.set({ session, failed: true });
      },
    });
  }
}
