import {
  Component, computed, DestroyRef, inject, OnInit, signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { interval, takeWhile } from 'rxjs';

import {
  CareerCalendarApi,
  type CareerNextMatch,
} from '../../core/calendar/career-calendar-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

type MatchPageState =
  | { kind: 'loading' }
  | { kind: 'ready'; match: CareerNextMatch }
  | { kind: 'unavailable' }
  | { kind: 'error' };

type MatchSpeed = 1 | 2 | 4;

interface MatchEvent {
  readonly minute: number;
  readonly side: 'home' | 'away';
  readonly kind: 'play' | 'goal' | 'save';
  readonly text: string;
}

const DEMO_EVENTS: readonly MatchEvent[] = [
  { minute: 4, side: 'home', kind: 'play', text: 'Première offensive côté droit.' },
  { minute: 17, side: 'home', kind: 'goal', text: 'But au premier poteau !' },
  { minute: 36, side: 'away', kind: 'save', text: 'Le gardien repousse une frappe à bout portant.' },
  { minute: 58, side: 'away', kind: 'goal', text: 'Égalisation sur une frappe croisée !' },
  { minute: 73, side: 'home', kind: 'goal', text: 'Le ballon finit au fond après un centre en retrait !' },
];

@Component({
  selector: 'app-club-match',
  imports: [PrivateNavbar, RouterLink],
  templateUrl: './club-match.html',
})
export class ClubMatch implements OnInit {
  private readonly calendarApi = inject(CareerCalendarApi);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly state = signal<MatchPageState>({ kind: 'loading' });
  readonly minute = signal(0);
  readonly paused = signal(false);
  readonly speed = signal<MatchSpeed>(1);
  readonly speeds = [1, 2, 4] as const;
  readonly finished = computed(() => this.minute() >= 90);

  readonly commentary = computed(() =>
    DEMO_EVENTS.filter((event) => event.minute <= this.minute()).reverse(),
  );

  readonly homeGoals = computed(() =>
    this.commentary().filter((event) => event.kind === 'goal' && event.side === 'home').length,
  );

  readonly awayGoals = computed(() =>
    this.commentary().filter((event) => event.kind === 'goal' && event.side === 'away').length,
  );

  ngOnInit(): void {
    const matchId = this.route.snapshot.paramMap.get('matchId');

    this.calendarApi.getNextMatch()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (match) => {
          if (!match || String(match.matchId) !== matchId) {
            this.state.set({ kind: 'unavailable' });
            return;
          }

          this.state.set({ kind: 'ready', match });
          this.startClock();
        },
        error: () => this.state.set({ kind: 'error' }),
      });
  }

  private startClock(): void {
    interval(1000)
      .pipe(
        takeWhile(() => !this.finished()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => {
        if (!this.paused()) {
          this.minute.update((minute) => Math.min(90, minute + this.speed()));
        }
      });
  }

  togglePause(): void {
    this.paused.update((paused) => !paused);
  }

  setSpeed(speed: MatchSpeed): void {
    this.speed.set(speed);
  }

  skipToResult(): void {
    this.minute.set(90);
  }
}