import { OverflowFocus } from '../../shared/overflow-focus';
import { FORMATION_LAYOUTS } from '../club-squad/formation-layouts';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import type { FormationCode } from '../../core/club/club-api';
import { ClubLogo } from '../../shared/components/club-logo/club-logo';
import { HttpErrorResponse } from '@angular/common/http';
import { afterNextRender, Component, computed, untracked, DestroyRef, ElementRef, inject, Injector, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, EMPTY, finalize, interval, map, of, Subject, switchMap, takeWhile, tap, throwError, timer, type Observable } from 'rxjs';
import {
  generateGoalReactions,
  type GoalReaction,
} from './live-match-goal-reactions';
import {
  cupOutcomeLabel,
  CareerCalendarApi,
  matchRoundLabel,
  isFullNationalCupFinal,
  type CareerMatchResult,
  type CareerNextMatch,
} from '../../core/calendar/career-calendar-api';
import {
  CHAMPIONS_LEAGUE,
  EUROPA_LEAGUE,
  europeanCompetitionImage,
  isEuropeanCompetition,
  europeanTieFor,
  type ChampionsLeagueView,
  type EuropaLeagueView,
} from '../../core/calendar/champions-league';
import { competitionTheme } from '../../core/calendar/competition-theme';
import { MatchSpeed } from '../../core/profile/profile-api';
import { ProfileSettings } from '../../core/profile/profile-settings';
import {
  LiveMatchApi,
  type KickDirection,
  type ShootoutKick,
  type LiveMatchKickoff,
  type LiveMatchProgress,
} from '../../core/calendar/live-match-api';
import { ClubApi, type ClubResponse, type SquadPlayerResponse } from '../../core/club/club-api';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import {
  generateRadioComments,
  type RadioComment,
} from './live-match-radio-narrator';
import { describeAttempt } from './live-match-shot-commentary';
import { LiveShootoutScene, SHOOTOUT_REVEAL_MS } from './live-shootout-scene';
type MatchPageState =
  | { kind: 'loading' }
  | { kind: 'ready'; match: CareerNextMatch }
  | { kind: 'unavailable' }
  | { kind: 'error' };

type Side = 'home' | 'away';

interface EventBase {
  readonly id: string;
  readonly minute: number;
  readonly side: Side;
  readonly text: string;
}

type SubstitutionEvent = EventBase & {
  readonly kind: 'substitution';
  readonly outgoing: SquadPlayerResponse;
  readonly incoming: SquadPlayerResponse;
};

type Highlight = SubstitutionEvent | CardEvent | (EventBase & {
  readonly kind: 'goal' | 'save';
  readonly player: SquadPlayerResponse;
});

type CardEvent = EventBase & {
  readonly kind:
  | 'yellow-card'
  | 'second-yellow-card'
  | 'red-card';

  readonly player: SquadPlayerResponse;
};

type MatchEvent =
  | (EventBase & { readonly kind: 'play' })
  | Highlight
  | RadioComment
  | GoalReaction;
const BENCH_POSITION_ORDER: Readonly<Partial<Record<string, number>>> = {
  AG: 0, BU: 1, AD: 2,
  MG: 3, MC: 3, MDC: 4, MOC: 5, MD: 5,
  DG: 6, DC: 7, DD: 8,
  G: 10, GB: 10,
};

@Component({
  selector: 'app-club-match',
  imports: [OverflowFocus, KitPreview, ClubLogo, PlayerCard, PrivateNavbar, RouterLink, LiveShootoutScene],
  templateUrl: './club-match.html',
  styleUrls: ['./club-match.css', './match-replacements.css', './match-compact.css'],
  host: {
    'data-coach-theme': 'master',
    '[class.motion-off]': 'reducedMotion()',
    '[class]': 'matchTheme()',
    '[class.match-live]': "state().kind === 'ready' && !finished() && !liveShootout()",
  },
})
export class ClubMatch implements OnInit {
  private readonly live = inject(LiveMatchApi);
  private readonly settings = inject(ProfileSettings);
  private readonly calendar = inject(CareerCalendarApi);
  private readonly clubApi = inject(ClubApi);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly injector = inject(Injector);
  private readonly finalStatus = viewChild<ElementRef<HTMLElement>>('finalStatus');
  private readonly replacementTrigger = viewChild<ElementRef<HTMLButtonElement>>('replacementTrigger');
  private readonly replacementDrawer =
    viewChild<ElementRef<HTMLElement>>('replacementDrawer');

  protected readonly kickoff = signal<LiveMatchKickoff | null>(null);
  protected readonly matchTheme = computed(() => competitionTheme(this.kickoff()?.fixture.competitionCode));
  private readonly progress = signal<LiveMatchProgress | null>(null);
  private readonly official = signal<CareerMatchResult | null>(null);
  private readonly europeanView = signal<
    ChampionsLeagueView | EuropaLeagueView | null
  >(null);

  private readonly europeanRequests = new Subject<
    typeof CHAMPIONS_LEAGUE | typeof EUROPA_LEAGUE
  >();

  protected competitionImage(code: string): string {
    return europeanCompetitionImage(code) ?? (code === 'NATIONAL_CUP'
      ? '/images/club-life/trophy-national-cup.webp' : '/images/logo-coach.png');
  }
  protected readonly matchRoundLabel = matchRoundLabel;
  protected readonly isFullNationalCupFinal = isFullNationalCupFinal;

  readonly state = signal<MatchPageState>({ kind: 'loading' });
  readonly club = signal<ClubResponse | null>(null);

  readonly replacementsOpen = signal(false);
  // Les événements déjà reçus à la reprise restent visibles sans rejouer leur entrée.
  protected initialEventCount = 0;
  readonly paused = signal(false);
  readonly busy = signal(false);
  readonly actionError = signal('');
  readonly substitutionError = signal('');
  protected readonly outgoingId = signal<number | null>(null);
  protected readonly incomingId = signal<number | null>(null);
  protected readonly outgoingPlayer = computed(() =>
    this.myLineup().starters.find(player => player.id === this.outgoingId()));
  protected readonly incomingPlayer = computed(() =>
    this.myLineup().bench.find(player => player.id === this.incomingId()));
  protected readonly ownSide = computed(() => this.kickoff()?.fixture.playerAtHome ? 'home' : 'away');
  private readonly selectedSpeed = signal<MatchSpeed | null>(null);
  readonly speed = computed(() => this.selectedSpeed() ?? this.settings.value().matchSpeed);
  protected readonly confirmResult = computed(() => this.settings.value().confirmQuickSimulation);
  protected readonly quickConfirm = viewChild<ElementRef<HTMLDialogElement>>('quickConfirmDialog');
  readonly speeds = [1, 2, 4] as const;
  readonly sides = ['home', 'away'] as const;

  readonly minute = computed(() => this.progress()?.minute ?? 0);

  private readonly regulationEnd = computed(() => this.kickoff()?.endMinute ?? 90);
  readonly endMinute = computed(() => this.progress()?.endMinute ?? this.regulationEnd());
  protected readonly extraTimePeriod = computed(() => {
    if (this.endMinute() <= this.regulationEnd() || this.minute() < this.regulationEnd()) return null;
    return this.minute() <= this.regulationEnd() + 15 ? 1 : 2;
  });

  readonly stoppageMinutes = computed(
    () => Math.max(0, this.regulationEnd() - 90)
  );

  readonly homeGoals = computed(() => this.official()?.homeGoals ?? this.progress()?.homeGoals ?? 0);
  readonly awayGoals = computed(() => this.official()?.awayGoals ?? this.progress()?.awayGoals ?? 0);
  protected readonly liveShootout = computed(() => this.progress()?.shootout ?? null);
  protected readonly animatedKick = signal<ShootoutKick | null>(null);
  protected readonly lastSubmittedKick = signal<ShootoutKick | null>(null);
  protected readonly shootoutRecovery = signal(false);
  protected readonly reducedMotion = this.settings.reducedMotion;
  private readonly inShootout = computed(() => this.progress()?.phase === 'SHOOTOUT');
  readonly regulationFinished = computed(() => this.inShootout() || (this.progress()?.finished ?? false));
  readonly finished = computed(() => this.official() !== null);

  readonly shootout = computed(() => {
    const live = this.liveShootout();
    if (live) return { home: live.home, away: live.away };
    const result = this.official();
    if (result?.homePenalties == null || result.awayPenalties == null) return null;
    return { home: result.homePenalties, away: result.awayPenalties };
  });

  readonly cupOutcome = computed(() => {
    const fixture = this.kickoff()?.fixture;
    const result = this.official();
    const view = this.europeanView();

    if (
      fixture
      && isEuropeanCompetition(fixture.competitionCode)
      && result
      && view
    ) {
      const tie = europeanTieFor(
        view,
        fixture.matchId
      );

      if (
        !tie?.winner
        || (
          fixture.round % 2 !== 0
          && fixture.round !== 13
        )
      ) {
        return '';
      }

      if (fixture.round === 13) {
        if (!tie.winner.playerControlled) {
          return 'Finaliste';
        }

        return fixture.competitionCode === EUROPA_LEAGUE
          ? 'Vainqueur de la Ligue Europa'
          : 'Vainqueur de la Ligue des champions';
      }

      return tie.winner.playerControlled
        ? 'Qualifié'
        : 'Éliminé';
    }

    return fixture && result
      ? cupOutcomeLabel(fixture, result)
      : '';
  });

  protected readonly europeanAggregate = computed(() => {
    const view = this.europeanView();
    const matchId = this.kickoff()?.fixture.matchId;
    if (!view || matchId == null) return null;
    const match = view.results.find(fixture => fixture.id === matchId);
    if (!match || match.round < 8 || match.round > 12 || match.round % 2 !== 0) return null;
    if (this.official()) {
      const aggregate = europeanTieFor(view, matchId)?.aggregate;
      if (view.results.some(fixture => fixture.id === matchId && fixture.homeGoals != null) && aggregate) {
        return { home: aggregate.homeGoals, away: aggregate.awayGoals };
      }
    }
    const first = view.results.find(fixture => fixture.round === match.round - 1 && fixture.slot === match.slot);
    if (first?.homeGoals == null || first.awayGoals == null) return null;
    return { home: first.awayGoals + this.homeGoals(), away: first.homeGoals + this.awayGoals() };
  });


  readonly eventLabels: Record<MatchEvent['kind'], string> = {
    play: 'Tir non cadré',
    goal: 'But',
    save: 'Arrêt',
    substitution: 'Remplacement',
    radio: 'Action de jeu',
    reaction: 'Réaction',
    'yellow-card': 'Carton jaune',
    'second-yellow-card': 'Deuxième carton jaune',
    'red-card': 'Carton rouge',
  };


  readonly myLineup = computed(() => {
    const kickoff = this.kickoff();
    const progress = this.progress();
    if (!kickoff || !progress) return { starters: [], bench: [], substitutionsRemaining: 0, goalkeeperId: null };

    const home = kickoff.fixture.playerAtHome;
    const lineup = home ? progress.homeLineup : progress.awayLineup;
    const squad = home ? kickoff.home.squad : kickoff.away.squad;
    const byId = new Map(squad.map(player => [player.id, player]));

    function select(ids: readonly number[]): SquadPlayerResponse[] {
      return ids.flatMap(id => {
        const player = byId.get(id);
        return player ? [player] : [];
      });
    }

    const starters = select(lineup.starterIds);
    return {
      starters,
      bench: select(lineup.benchIds).sort((a, b) =>
        (BENCH_POSITION_ORDER[a.position] ?? 9) - (BENCH_POSITION_ORDER[b.position] ?? 9)),
      substitutionsRemaining: lineup.substitutionsRemaining,
      goalkeeperId: lineup.goalkeeperId ?? starters.find(player => player.position === 'G')?.id ?? null,
    };
  });

  readonly opponentTeam = computed(() => {
    const kickoff = this.kickoff();
    const progress = this.progress();

    if (!kickoff || !progress) return null;

    // L'adversaire est du côté opposé à notre club.
    const opponentAtHome = !kickoff.fixture.playerAtHome;

    const team = opponentAtHome
      ? kickoff.home
      : kickoff.away;

    const lineup = opponentAtHome
      ? progress.homeLineup
      : progress.awayLineup;

    const playersById = new Map(
      team.squad.map(player => [player.id, player])
    );

    // Récupérer uniquement les 11 joueurs sur le terrain.
    const starters = lineup.starterIds.flatMap(id => {
      const player = playersById.get(id);
      return player ? [player] : [];
    });

    const averageRating = starters.length
      ? Math.round(
        starters.reduce(
          (sum, player) => sum + player.overallRating,
          0
        ) / starters.length
      )
      : null;

    return {
      name: opponentAtHome
        ? kickoff.fixture.homeTeam
        : kickoff.fixture.awayTeam,
      starters,
      averageRating,
    };
  });

  protected readonly speedMenu = signal(false);
  private readonly formation = signal<FormationCode | null>(null);
  readonly opponentLines = computed(() => this.pitchLines(false));
  protected readonly ownLines = computed(() => this.pitchLines(true));

  private pitchLines(own: boolean) {

    const kickoff = this.kickoff();
    const progress = this.progress();

    if (!kickoff || !progress) return [];

    // La session fournit les identifiants ordonnés, mais pas le code de formation.
    const formation = own ? this.formation() : null;
    const layout = FORMATION_LAYOUTS[formation ?? 'F433'].lines;
    const positions = layout.flat();
    const atHome = own === kickoff.fixture.playerAtHome;

    const team = atHome
      ? kickoff.home
      : kickoff.away;

    const lineup = atHome
      ? progress.homeLineup
      : progress.awayLineup;

    const eventSide = atHome
      ? 'HOME'
      : 'AWAY';

    const slotIds: (number | null)[] = [...team.starterIds];
    const dismissals = new Map<number, { id: number; position: string }>();

    // Rejouer les changements de composition.
    for (const event of progress.events) {

      if (event.side !== eventSide) {
        continue;
      }

      const index = slotIds.indexOf(event.playerId);

      if (index === -1) {
        continue;
      }

      if (
        event.type === 'RED_CARD' ||
        event.type === 'SECOND_YELLOW_CARD'
      ) {
        dismissals.set(index, { id: event.playerId, position: positions[index] });
        slotIds[index] = null;
      }

      if (
        event.type === 'SUBSTITUTION' &&
        event.incomingPlayerId != null
      ) {
        slotIds[index] = event.incomingPlayerId;
      }
    }

    // Le gardien de secours laisse libre son ancien emplacement.
    const goalkeeperSlot = positions.length - 1;
    const dismissedGoalkeeper = dismissals.get(goalkeeperSlot);
    if (dismissedGoalkeeper && lineup.goalkeeperId != null) {
      const keeperIndex = slotIds.indexOf(lineup.goalkeeperId);
      if (keeperIndex !== -1) {
        slotIds[goalkeeperSlot] = lineup.goalkeeperId;
        slotIds[keeperIndex] = null;
        dismissals.delete(goalkeeperSlot);
        dismissals.set(keeperIndex, dismissedGoalkeeper);
      }
    }

    const playersById = new Map(
      team.squad.map(player => [player.id, player])
    );

    const activeIds = new Set(lineup.starterIds);

    // Une reprise partielle peut déjà inclure un entrant sans son événement.
    // Ne jamais combler l'emplacement d'un joueur expulsé.
    const missing = lineup.starterIds.filter(id => !slotIds.includes(id));
    for (const [index, id] of slotIds.entries()) {
      if (id !== null && !activeIds.has(id)) slotIds[index] = missing.shift() ?? null;
    }

    const slots = slotIds.map((id, index) => {
      const position = positions[index];
      const dismissal = dismissals.get(index);
      const player = dismissal
        ? playersById.get(dismissal.id)
        : id != null && activeIds.has(id) ? playersById.get(id) : undefined;
      return {
        index,
        position,
        dismissed: dismissal !== undefined,
        player: player && !own ? { ...player, position: dismissal?.position ?? position } : player ?? null,
      };
    });

    let start = 0;
    return layout.map(line => {
      const row = slots.slice(start, start + line.length);
      start += line.length;
      return row;
    });
  }

  private wasPausedBeforeOpponentDialog = false;

  openOpponentDialog(dialog: HTMLDialogElement): void {
    if (!this.opponentTeam() || dialog.open) return;

    // Mémoriser l'état du match.
    this.wasPausedBeforeOpponentDialog = this.paused();

    // Le match ne doit pas avancer pendant la consultation.
    this.paused.set(true);

    dialog.showModal();
  }

  onOpponentDialogClosed(): void {
    // Retrouver l'état précédent.
    if (!this.regulationFinished()) {
      this.paused.set(this.wasPausedBeforeOpponentDialog);
    }
  }


  readonly commentary = computed(() => {
    const kickoff = this.kickoff();
    const progress = this.progress();
    if (!kickoff || !progress) return [];

    const teams = {
      home: new Map(kickoff.home.squad.map(player => [player.id, player])),
      away: new Map(kickoff.away.squad.map(player => [player.id, player])),
    };

    const realEvents = progress.events.flatMap((event, index): MatchEvent[] => {
      const side: Side = event.side === 'HOME' ? 'home' : 'away';
      const player = teams[side].get(event.playerId);
      if (!player) return [];

      const base = { id: String(index), minute: event.minute, side };

      switch (event.type) {
        case 'GOAL':
          return [{ ...base, kind: 'goal', player, text: `${player.name} marque !` }];

        case 'SAVE':
          return [{
            ...base,
            kind: 'save',
            player,
            text: describeAttempt(
              'SAVE',
              player.name,
              kickoff.fixture.matchId,
              event.minute,
              index
            ),
          }];


        case 'SHOT':
          return [{
            ...base,
            kind: 'play',
            text: describeAttempt(
              'SHOT',
              player.name,
              kickoff.fixture.matchId,
              event.minute,
              index
            ),
          }];
        case 'YELLOW_CARD':
          return [{
            ...base,
            kind: 'yellow-card',
            player,
            text: `${player.name} reçoit un carton jaune.`,
          }];

        case 'SECOND_YELLOW_CARD':
          return [{
            ...base,
            kind: 'second-yellow-card',
            player,
            text: `Deuxième carton jaune pour ${player.name} ! Il est expulsé.`,
          }];

        case 'RED_CARD':
          return [{
            ...base,
            kind: 'red-card',
            player,
            text: `Carton rouge direct pour ${player.name} ! Son équipe poursuit le match en infériorité numérique.`,
          }];
        case 'SUBSTITUTION': {
          const incoming = event.incomingPlayerId == null
            ? undefined
            : teams[side].get(event.incomingPlayerId);

          return incoming ? [{
            ...base,
            kind: 'substitution',
            outgoing: player,
            incoming,
            text: `${player.name} sort, ${incoming.name} entre.`,
          }] : [];
        }
      }

    }).reverse();

    const radioEvents = generateRadioComments(
      kickoff,
      progress
    );

    const goalReactions = generateGoalReactions(
      kickoff,
      progress
    );

    return [...goalReactions, ...realEvents, ...radioEvents]
      .sort((a, b) => b.minute - a.minute);

  });

  readonly substitution = computed(() => {
    return this.commentary().find((event): event is SubstitutionEvent =>
      event.kind === 'substitution' && event.side === this.ownSide());
  });

  readonly scorers = computed(() => {
    type ScorerRow = { player: SquadPlayerResponse; minutes: number[] };
    const bySide = { home: new Map<number, ScorerRow>(), away: new Map<number, ScorerRow>() };

    for (const event of [...this.commentary()].reverse()) {
      if (event.kind !== 'goal') continue;
      const team = bySide[event.side];
      const row = team.get(event.player.id) ?? { player: event.player, minutes: [] };
      row.minutes.push(event.minute);
      team.set(event.player.id, row);
    }

    return { home: [...bySide.home.values()], away: [...bySide.away.values()] };
  });

  // Capturer la vitesse à l'arrivée, sans relancer le but en cours à chaque minute.
  private goalPace(side: Side) {
    const id = computed(() => (side === 'home' ? this.homeHighlight() : this.awayHighlight())?.id);
    return computed(() => {
      id();
      return untracked(this.speed);
    });
  }

  protected readonly homePace = this.goalPace('home');
  protected readonly awayPace = this.goalPace('away');

  readonly homeHighlight = computed(() => this.highlightFor('home'));
  readonly awayHighlight = computed(() => this.highlightFor('away'));

  readonly manOfTheMatch = computed(() => {
    if (!this.finished()) return null;

    const stats = new Map<string, {
      player: SquadPlayerResponse; side: Side; goals: number; saves: number;
    }>();

    for (const event of this.commentary()) {
      if (event.kind !== 'goal' && event.kind !== 'save') continue;

      const participant = `${event.side}:${event.player.id}`;
      const row = stats.get(participant) ?? {
        player: event.player, side: event.side, goals: 0, saves: 0,
      };

      if (event.kind === 'goal') row.goals++;
      else row.saves++;
      stats.set(participant, row);
    }

    const points = (row: { goals: number; saves: number }) =>
      row.goals * 8 + row.saves; const winner = [...stats.values()].sort((a, b) => points(b) - points(a) || b.goals - a.goals)[0];
    if (!winner) return null;

    const reason = [
      winner.goals ? `${winner.goals} but${winner.goals > 1 ? 's' : ''}` : '',
      winner.saves ? `${winner.saves} arrêt${winner.saves > 1 ? 's' : ''}` : '',
    ].filter(Boolean).join(' · ');

    return { ...winner, reason };
  });

  ngOnInit(): void {
    const matchId = Number(this.route.snapshot.paramMap.get('matchId'));

    if (!Number.isSafeInteger(matchId) || matchId <= 0) {
      this.state.set({ kind: 'unavailable' });
      return;
    }

    this.europeanRequests.pipe(
      switchMap(competitionCode => {

        const request: Observable<
          ChampionsLeagueView | EuropaLeagueView | null
        > = competitionCode === EUROPA_LEAGUE
            ? this.calendar.getEuropaLeague()
            : this.calendar.getChampionsLeague();

        return request.pipe(
          catchError(() => of(null))
        );
      }),

      takeUntilDestroyed(this.destroyRef),

    ).subscribe(view => this.europeanView.set(view));

    // Seule la géométrie des lignes est lue ici. Les joueurs viennent du direct.
    this.clubApi.getMyMatchConfiguration()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: config => this.formation.set(config && Object.hasOwn(FORMATION_LAYOUTS, config.formationCode) ? config.formationCode : null),
        error: () => this.formation.set(null),
      });

    this.clubApi.getMyClub()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: club => this.club.set(club),
        error: () => this.club.set(null),
      });

    this.live.start(matchId).pipe(
      tap(kickoff => this.kickoff.set(kickoff)),
      switchMap(kickoff => this.live.getProgress(matchId)
        .pipe(map(progress => ({ kickoff, progress })))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: ({ kickoff, progress }) => {
        this.initialEventCount = progress.events.length;
        this.progress.set(progress);
        this.state.set({ kind: 'ready', match: kickoff.fixture });
        this.loadEuropeanView();

        // Une session reprise attend un clic sur Reprendre.
        if (progress.minute > 0) this.paused.set(true);

        if (progress.finished) this.skipToResult();
        else if (progress.phase !== 'SHOOTOUT') this.startClock();
      },
      error: (error: HttpErrorResponse) => this.state.set({
        kind: error.status === 404 || error.status === 409 ? 'unavailable' : 'error',
      }),
    });
  }

  pauseForProfile(): void {
    if (!this.finished() && !this.regulationFinished()) this.paused.set(true);
  }

  togglePause(): void {
    if (this.regulationFinished()) return;
    this.paused.update(paused => !paused);
  }

  toggleReplacements(): void {
    if (this.regulationFinished()) return;
    this.substitutionError.set('');
    this.replacementsOpen.update(open => !open);
    if (this.replacementsOpen()) {
      afterNextRender(() => {
        if (!this.replacementsOpen()) return;

        const drawer = this.replacementDrawer()?.nativeElement;
        drawer?.focus({ preventScroll: true });
        drawer?.scrollIntoView?.({
          behavior: this.settings.reducedMotion() ? 'instant' : 'smooth',
          block: 'start',
        });
      }, { injector: this.injector });
    } else {
      afterNextRender(() => this.replacementTrigger()?.nativeElement.focus(), { injector: this.injector });
    }
  }

  substitute(): void {
    const matchId = this.kickoff()?.fixture.matchId;
    const outgoingPlayerId = this.outgoingPlayer()?.id;
    const incomingPlayerId = this.incomingPlayer()?.id;

    if (!matchId || this.busy() || this.regulationFinished() ||
      this.myLineup().substitutionsRemaining === 0 ||
      !outgoingPlayerId || !incomingPlayerId) return;

    this.substitutionError.set('');
    this.runProgress(matchId, this.live.substitute(matchId, {
      expectedMinute: this.minute(), outgoingPlayerId, incomingPlayerId,
    }).pipe(
      tap(() => {
        this.outgoingId.set(null);
        this.incomingId.set(null);
      }),
      catchError((error: HttpErrorResponse) => {
        if (error.status !== 400 && error.status !== 409 && error.status !== 0) {
          return throwError(() => error);
        }
        return this.live.getProgress(matchId).pipe(
          catchError(() => throwError(() => error)),
          tap(progress => {
            this.progress.set(progress);
            if (!this.outgoingPlayer()) this.outgoingId.set(null);
            if (!this.incomingPlayer()) this.incomingId.set(null);
            this.substitutionError.set('Composition actualisée. Vérifie le changement avant de confirmer.');
          }),
        );
      }),
    ), true);
  }

  protected closeSpeedMenu(event: FocusEvent): void {
    if (!(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node | null)) {
      this.speedMenu.set(false);
    }
  }

  setSpeed(speed: MatchSpeed): void {
    this.selectedSpeed.set(speed);
  }

  protected requestResult(dialog: ElementRef<HTMLDialogElement> | undefined): void {
    if (dialog && !this.regulationFinished()) {
      dialog.nativeElement.showModal();
      return;
    }
    this.skipToResult();
  }

  skipToResult(): void {
    const matchId = this.kickoff()?.fixture.matchId;
    const progress = this.progress();
    if (!matchId || !progress || this.inShootout()) return;

    const target = this.endMinute();
    this.runProgress(matchId, progress.finished ? of(progress) : this.live.advance(matchId, target).pipe(
      tap(updated => this.progress.set(updated)),
      switchMap(updated => updated.phase !== 'SHOOTOUT' && !updated.finished && updated.endMinute != null && updated.endMinute > target
        ? this.live.advance(matchId, updated.endMinute) : of(updated)),
    ));
  }

  protected chooseKick(direction: KickDirection): void {
    const matchId = this.kickoff()?.fixture.matchId;
    const next = this.liveShootout()?.nextKick;
    if (!matchId || !next || !this.inShootout() || this.busy() || this.shootoutRecovery()) return;

    this.runProgress(matchId, this.live.playKick(matchId, next.index, direction).pipe(
      switchMap(progress => this.revealKick(progress, next.index)),
      catchError(() => this.readShootout(matchId, next.index)),
    ));
  }

  protected reloadShootout(): void {
    const matchId = this.kickoff()?.fixture.matchId;
    if (!matchId || this.busy()) return;
    this.runProgress(matchId, this.readShootout(matchId, this.liveShootout()?.nextKick?.index));
  }

  private readShootout(matchId: number, index?: number): Observable<LiveMatchProgress> {
    this.animatedKick.set(null);
    this.lastSubmittedKick.set(null);
    return this.live.getProgress(matchId).pipe(
      tap(progress => {
        this.shootoutRecovery.set(false);
        if (progress.shootout?.nextKick?.index === index && index !== undefined) {
          this.actionError.set('Le tir n’a pas été enregistré. Tu peux reprendre.');
        }
      }),
      catchError(() => {
        this.shootoutRecovery.set(true);
        this.actionError.set('Impossible de vérifier le dernier tir. Recharge la séance pour reprendre.');
        return EMPTY;
      }),
    );
  }

  private revealKick(progress: LiveMatchProgress, index: number): Observable<LiveMatchProgress> {
    const kick = progress.shootout?.kicks.at(-1);
    if (!kick || kick.index !== index) return of(progress);
    this.lastSubmittedKick.set(kick);
    if (this.reducedMotion()) return of(progress);

    this.progress.set(progress);
    this.animatedKick.set(kick);
    return timer(SHOOTOUT_REVEAL_MS).pipe(
      map(() => progress),
      finalize(() => this.animatedKick.set(null)),
    );
  }

  formatMatchMinute(minute: number): string {
    if (this.endMinute() > this.regulationEnd() && minute > this.regulationEnd()) {
      return `${90 + minute - this.regulationEnd()}′`;
    }
    if (minute <= 90) {
      return `${minute}′`;
    }

    return `90+${minute - 90}′`;
  }

  cardFor(
    side: Side,
    playerId: number
  ): CardEvent['kind'] | null {

    const eventSide = side === 'home'
      ? 'HOME'
      : 'AWAY';

    const events = this.progress()?.events ?? [];

    // Parcourir les événements du plus récent au plus ancien.
    for (let index = events.length - 1; index >= 0; index--) {

      const event = events[index];

      if (
        event.side !== eventSide ||
        event.playerId !== playerId
      ) {
        continue;
      }

      switch (event.type) {

        case 'YELLOW_CARD':
          return 'yellow-card';

        case 'SECOND_YELLOW_CARD':
          return 'second-yellow-card';

        case 'RED_CARD':
          return 'red-card';
      }
    }

    return null;
  }
  private highlightFor(side: Side): Highlight | undefined {

    if (this.finished()) return undefined;

    return this.commentary().find((event): event is Highlight =>
      event.side === side &&
      (
        event.kind === 'goal' ||
        event.kind === 'save' ||
        event.kind === 'substitution' ||
        event.kind === 'yellow-card' ||
        event.kind === 'second-yellow-card' ||
        event.kind === 'red-card'
      ) &&
      this.minute() - event.minute <
      (event.kind === 'save' ? 4 : 6)
    );
  }


  private startClock(): void {
    interval(1000).pipe(
      takeWhile(() => !this.regulationFinished()),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(() => {
      const matchId = this.kickoff()?.fixture.matchId;
      if (!matchId || this.paused() || this.busy()
        || this.quickConfirm()?.nativeElement.open) return;

      const targetMinute = Math.min(
        this.endMinute(),
        this.minute() + this.speed()
      ); this.runProgress(matchId, this.live.advance(matchId, targetMinute));
    });
  }

  private runProgress(
    matchId: number,
    request: Observable<LiveMatchProgress>,
    isSubstitution = false,
  ): void {
    if (this.busy() || this.finished()) return;

    this.busy.set(true);
    this.actionError.set('');

    request.pipe(
      tap(progress => this.progress.set(progress)),
      switchMap(progress => progress.finished
        ? this.live.finish(matchId).pipe(tap(result => {
          this.official.set(result);
          this.loadEuropeanView();
          if (progress.shootout) {
            afterNextRender(() => this.finalStatus()?.nativeElement.focus(), { injector: this.injector });
          }
        }))
        : of(null)),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.busy.set(false)),
    ).subscribe({
      error: (error: HttpErrorResponse) => {
        if (isSubstitution && !this.regulationFinished()) {
          this.substitutionError.set(error.status === 400
            ? 'Remplacement refusé. Vérifie les joueurs sélectionnés et le nombre de changements restants.'
            : error.status === 409
              ? 'Le match a avancé. Réessaie à la minute actuelle.'
              : 'Impossible de confirmer le remplacement. Réessaie.');
          return;
        }
        this.paused.set(true);
        this.actionError.set(this.regulationFinished()
          ? 'Le score du match est conservé. Réessaie de l’enregistrer.'
          : error.status === 409
            ? 'La session a changé. Actualise la page pour reprendre à la minute enregistrée.'
            : 'La demande n’a pas abouti. Vérifie la connexion, puis réessaie.');
      },
    });
  }

  private loadEuropeanView(): void {
    const competitionCode =
      this.kickoff()?.fixture.competitionCode;

    if (
      competitionCode !== CHAMPIONS_LEAGUE
      && competitionCode !== EUROPA_LEAGUE
    ) {
      return;
    }

    this.europeanRequests.next(competitionCode);
  }
}
