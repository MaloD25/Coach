import { Component, ElementRef, afterNextRender, computed, input, output, viewChild } from '@angular/core';
import type { KickDirection, KickOutcome, LiveMatchKickoff, LiveShootout, ShootoutKick } from '../../core/calendar/live-match-api';
import { PlayerCard } from '../../shared/components/player-card/player-card';

export const SHOOTOUT_REVEAL_MS = 620;
const INITIAL_ATTEMPTS = 5;

const ZONES = [
  { direction: 'TOP_LEFT', label: 'Haut gauche', x: 13, y: 22 },
  { direction: 'TOP_RIGHT', label: 'Haut droite', x: 87, y: 22 },
  { direction: 'BOTTOM_LEFT', label: 'Bas gauche', x: 13, y: 75 },
  { direction: 'BOTTOM_RIGHT', label: 'Bas droite', x: 87, y: 75 },
  { direction: 'CENTER', label: 'Centre', x: 50, y: 48 },
] as const satisfies readonly { direction: KickDirection; label: string; x: number; y: number }[];

const OUTCOMES: Record<KickOutcome, { label: string; mark: string }> = {
  GOAL: { label: 'But', mark: '✓' },
  SAVED: { label: 'Arrêt', mark: '×' },
  MISS: { label: 'Hors cadre', mark: '×' },
};

@Component({
  selector: 'app-live-shootout-scene',
  imports: [PlayerCard],
  templateUrl: './live-shootout-scene.html',
  styleUrl: './live-shootout-scene.css',
})
export class LiveShootoutScene {
  readonly match = input.required<LiveMatchKickoff>();
  readonly session = input.required<LiveShootout>();
  readonly animation = input<ShootoutKick | null>(null);
  readonly lastKick = input<ShootoutKick | null>(null);
  readonly locked = input(false);
  readonly reducedMotion = input(false);
  readonly directionChosen = output<KickDirection>();

  protected readonly zones = ZONES;
  protected readonly outcomes = OUTCOMES;
  protected readonly next = computed(() => this.session().nextKick);
  protected readonly suddenDeath = computed(() => this.session().kicks.length >= INITIAL_ATTEMPTS * 2);
  protected readonly players = computed(() => {
    const turn = this.animation() ?? this.next() ?? this.lastKick() ?? this.session().kicks.at(-1);
    if (!turn) return null;
    const match = this.match();
    const homeShoots = turn.side === 'HOME';
    const takers = homeShoots ? match.home.squad : match.away.squad;
    const keepers = homeShoots ? match.away.squad : match.home.squad;
    return {
      shooter: takers.find(player => player.id === turn.takerId),
      keeper: keepers.find(player => player.id === turn.goalkeeperId),
      shootingTeam: homeShoots ? match.fixture.homeTeam : match.fixture.awayTeam,
    };
  });
  protected readonly attemptRows = computed(() => {
    const session = this.session();
    const fixture = this.match().fixture;
    return [
      { side: 'HOME' as const, label: fixture.homeTeam, score: session.home },
      { side: 'AWAY' as const, label: fixture.awayTeam, score: session.away },
    ].map(team => {
      const attempts = session.kicks.filter(kick => kick.side === team.side);
      const remaining = this.remaining(attempts.length);
      return { ...team, attempts, remaining, slots: Array.from({ length: remaining }, (_, index) => index) };
    });
  });
  protected readonly trajectory = computed(() => {
    const kick = this.animation();
    if (!kick) return null;
    const shot = ZONES.find(zone => zone.direction === kick.shot)!;
    const dive = ZONES.find(zone => zone.direction === kick.dive)!;
    const x = kick.outcome === 'MISS' && shot.x !== 50 ? (shot.x < 50 ? -7 : 107) : shot.x;
    const y = kick.outcome === 'MISS' && shot.x === 50 ? -12 : shot.y;
    return {
      x, y,
      diveOffset: dive.y - 50,
      catchOffset: shot.y - 50,
      diveX: dive.x - 50,
      diveY: (dive.y - 50) * 0.46,
      catchX: shot.x - 50,
      catchY: (shot.y - 50) * 0.46,
    };
  });
  protected readonly announcement = computed(() => {
    const kick = this.lastKick();
    if (!kick) return '';
    const shot = ZONES.find(zone => zone.direction === kick.shot)!;
    return `${OUTCOMES[kick.outcome].label} · tir ${shot.label.toLowerCase()}`;
  });

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    afterNextRender(() => this.heading().nativeElement.focus());
  }

  protected choose(direction: KickDirection): void {
    if (!this.locked() && this.next()) this.directionChosen.emit(direction);
  }

  private remaining(attempts: number): number {
    if (!this.next()) return 0;
    if (!this.suddenDeath()) return Math.max(0, INITIAL_ATTEMPTS - attempts);
    return Math.max(0, Math.ceil((this.session().kicks.length + 1) / 2) - attempts);
  }
}
