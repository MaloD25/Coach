import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { interval, takeWhile } from 'rxjs';

import {
  CareerCalendarApi,
  type CareerNextMatch,
} from '../../core/calendar/career-calendar-api';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import {
  PlayerCard,
  type PlayerCardData,
} from '../../shared/components/player-card/player-card';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

type MatchPageState =
  | { kind: 'loading' }
  | { kind: 'ready'; match: CareerNextMatch }
  | { kind: 'unavailable' }
  | { kind: 'error' };

type MatchSpeed = 1 | 2 | 4;
type Side = 'home' | 'away';

interface DemoPlayer extends PlayerCardData {
  readonly id: string;
}

interface ScorerRow {
  readonly player: DemoPlayer;
  readonly minutes: number[];
}

const CLUB_LOGO_IMAGES: Readonly<Partial<Record<string, string>>> = {
  lion: '/images/club-creation/logos/logo-01-lion.png',
  montagne: '/images/club-creation/logos/logo-02-montagne.png',
  tour: '/images/club-creation/logos/logo-03-tour.png',
};

interface EventBase {
  readonly id: string;
  readonly minute: number;
  readonly side: Side;
  readonly text: string;
}

type PerformanceEvent = EventBase & {
  readonly kind: 'goal' | 'save';
  readonly player: DemoPlayer;
};

type SubstitutionEvent = EventBase & {
  readonly kind: 'substitution';
  readonly outgoing: DemoPlayer;
  readonly incoming: DemoPlayer;
};

type Highlight = PerformanceEvent | SubstitutionEvent;
type MatchEvent = (EventBase & { readonly kind: 'play' }) | Highlight;

const HOME_SCORER: DemoPlayer = {
  id: 'milo', name: 'Milo Laurent', position: 'AD', overallRating: 89, cardTier: 'STAR',
};

const AWAY_SCORER: DemoPlayer = {
  id: 'nolan', name: 'Nolan Rivière', position: 'BU', overallRating: 84, cardTier: 'TITULAIRE',
};

const AWAY_KEEPER: DemoPlayer = {
  id: 'jules', name: 'Jules Aubry', position: 'GB', overallRating: 86, cardTier: 'STAR',
};

const DEMO_LINEUPS = {
  home: {
    starters: [
      { id: 'adam', name: 'Adam Valois', position: 'MC', overallRating: 82, cardTier: 'TITULAIRE' },
      { id: 'samir', name: 'Samir Keita', position: 'AG', overallRating: 80, cardTier: 'TITULAIRE' },
    ],
    bench: [
      { id: 'sacha', name: 'Sacha Dubois', position: 'MC', overallRating: 77, cardTier: 'ROOKIE' },
      { id: 'ilyes', name: 'Ilyes Perrin', position: 'AG', overallRating: 75, cardTier: 'ROOKIE' },
    ],
  },
  away: {
    starters: [
      { id: 'theo', name: 'Théo Garnier', position: 'MC', overallRating: 81, cardTier: 'TITULAIRE' },
      { id: 'yanis', name: 'Yanis Mercier', position: 'AG', overallRating: 79, cardTier: 'TITULAIRE' },
    ],
    bench: [
      { id: 'noe', name: 'Noé Bertrand', position: 'MC', overallRating: 76, cardTier: 'ROOKIE' },
      { id: 'luca', name: 'Luca Fontaine', position: 'AG', overallRating: 74, cardTier: 'ROOKIE' },
    ],
  },
} satisfies Record<Side, { starters: DemoPlayer[]; bench: DemoPlayer[] }>;

const DEMO_EVENTS: readonly MatchEvent[] = [
  {
    id: 'play-4', minute: 4, side: 'home', kind: 'play',
    text: 'Première offensive côté droit.',
  },
  {
    id: 'goal-17', minute: 17, side: 'home', kind: 'goal', player: HOME_SCORER,
    text: 'But au premier poteau !',
  },
  {
    id: 'save-36', minute: 36, side: 'away', kind: 'save', player: AWAY_KEEPER,
    text: 'Le gardien repousse une frappe à bout portant.',
  },
  {
    id: 'goal-58', minute: 58, side: 'away', kind: 'goal', player: AWAY_SCORER,
    text: 'Égalisation sur une frappe croisée !',
  },
  {
    id: 'goal-73', minute: 73, side: 'home', kind: 'goal', player: HOME_SCORER,
    text: 'Le ballon finit au fond après un centre en retrait !',
  },
];

@Component({
  selector: 'app-club-match',
  imports: [PlayerCard, PrivateNavbar, RouterLink],
  templateUrl: './club-match.html',
  styleUrl: './club-match.css',
  host: {
    '[class.match-live]': "state().kind === 'ready' && !finished()",
  },
})
export class ClubMatch implements OnInit {
  private readonly calendarApi = inject(CareerCalendarApi);
  private readonly clubApi = inject(ClubApi);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly state = signal<MatchPageState>({ kind: 'loading' });
  readonly club = signal<ClubResponse | null>(null);
  readonly clubLogoUrl = computed(() => {
    const club = this.club();
    return club ? CLUB_LOGO_IMAGES[club.logoId] ?? null : null;
  });

  readonly replacementsOpen = signal(false);
  readonly minute = signal(0);
  readonly paused = signal(false);
  readonly speed = signal<MatchSpeed>(1);
  readonly speeds = [1, 2, 4] as const;
  readonly sides = ['home', 'away'] as const;
  readonly finished = computed(() => this.minute() >= 90);
  readonly substitution = signal<SubstitutionEvent | null>(null);

  readonly eventLabels: Record<MatchEvent['kind'], string> = {
    play: 'Action de jeu',
    goal: 'But',
    save: 'Arrêt décisif',
    substitution: 'Remplacement',
  };

  readonly myLineup = computed(() => {
    const view = this.state();
    return DEMO_LINEUPS[view.kind === 'ready' && !view.match.playerAtHome ? 'away' : 'home'];
  });

  readonly commentary = computed(() => {
    const visible = DEMO_EVENTS.filter((event) => event.minute <= this.minute());
    const substitution = this.substitution();

    return (substitution ? [substitution, ...visible] : visible)
      .sort((a, b) => b.minute - a.minute);
  });

  readonly homeGoals = computed(() => this.goalsFor('home'));
  readonly awayGoals = computed(() => this.goalsFor('away'));

  readonly scorers = computed(() => {
    const bySide = {
      home: new Map<string, ScorerRow>(),
      away: new Map<string, ScorerRow>(),
    };

    for (const event of [...this.commentary()].reverse()) {
      if (event.kind !== 'goal') continue;

      const team = bySide[event.side];
      const row = team.get(event.player.id) ?? { player: event.player, minutes: [] };
      row.minutes.push(event.minute);
      team.set(event.player.id, row);
    }

    return { home: [...bySide.home.values()], away: [...bySide.away.values()] };
  });

  readonly homeHighlight = computed(() => this.highlightFor('home'));
  readonly awayHighlight = computed(() => this.highlightFor('away'));

  readonly manOfTheMatch = computed(() => {
    if (!this.finished()) return null;

    const stats = new Map<string, {
      player: DemoPlayer; side: Side; goals: number; saves: number;
    }>();

    for (const event of this.commentary()) {
      if (event.kind !== 'goal' && event.kind !== 'save') continue;

      const entry = stats.get(event.player.id) ?? {
        player: event.player, side: event.side, goals: 0, saves: 0,
      };

      if (event.kind === 'goal') entry.goals += 1;
      else entry.saves += 1;

      stats.set(event.player.id, entry);
    }

    const value = (entry: { goals: number; saves: number }) => entry.goals * 3 + entry.saves * 2;
    const winner = [...stats.values()].sort((a, b) => value(b) - value(a) || b.goals - a.goals)[0];
    if (!winner) return null;

    const reason = [
      winner.goals === 1 ? '1 but' : winner.goals > 1 ? `${winner.goals} buts` : '',
      winner.saves === 1 ? '1 arrêt décisif' : winner.saves > 1 ? `${winner.saves} arrêts décisifs` : '',
    ].filter(Boolean).join(' · ');

    return { ...winner, reason };
  });

  ngOnInit(): void {
    const matchId = this.route.snapshot.paramMap.get('matchId');

    this.clubApi.getMyClub()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (club) => this.club.set(club),
        error: () => this.club.set(null),
      });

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

  togglePause(): void {
    this.paused.update((paused) => !paused);
  }

  setSpeed(speed: MatchSpeed): void {
    this.speed.set(speed);
  }

  skipToResult(): void {
    this.minute.set(90);
  }

  demoSubstitute(outgoingId: string, incomingId: string): void {
    const view = this.state();
    if (view.kind !== 'ready' || this.finished() || this.substitution()) return;

    const lineup = this.myLineup();
    const outgoing = lineup.starters.find((player) => player.id === outgoingId);
    const incoming = lineup.bench.find((player) => player.id === incomingId);
    if (!outgoing || !incoming) return;

    this.substitution.set({
      id: 'demo-substitution',
      kind: 'substitution',
      minute: this.minute(),
      side: view.match.playerAtHome ? 'home' : 'away',
      outgoing,
      incoming,
      text: `${outgoing.name} sort, ${incoming.name} entre.`,
    });
  }

  crestLetters(teamName: string): string {
    const words = teamName.trim().split(/\s+/).filter(Boolean);
    if (words.length === 0) return '?';

    const meaningful = words.filter((word) => !/^(FC|AS|AC|US|SC|RC)$/i.test(word));
    const parts = meaningful.length ? meaningful : words;

    return (parts.length === 1 ? parts[0].slice(0, 2) : parts.slice(0, 2).map((p) => p[0]).join(''))
      .toUpperCase();
  }

  private goalsFor(side: Side): number {
    return this.commentary().filter((event) => event.kind === 'goal' && event.side === side).length;
  }

  private highlightFor(side: Side): Highlight | undefined {
    if (this.finished()) return undefined;

    return this.commentary().find((event): event is Highlight =>
      event.side === side && event.kind !== 'play' &&
      this.minute() - event.minute < (event.kind === 'save' ? 4 : 6),
    );
  }

  private startClock(): void {
    interval(1000)
      .pipe(takeWhile(() => !this.finished()), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.paused()) {
          this.minute.update((minute) => Math.min(90, minute + this.speed()));
        }
      });
  }
}