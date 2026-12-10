import { ClubLogo, customClubLogoUrl } from '../../shared/components/club-logo/club-logo';

import {
  Component,
  DestroyRef,
  computed,
  inject,
  OnInit,
  signal,
} from '@angular/core';

import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, interval, map, of, switchMap } from 'rxjs';

import {
  ClubApi,
  ClubResponse,
  ClubMatchConfiguration,
  ClubNewsArticle,
  SquadPlayerResponse,
} from '../../core/club/club-api';

import {
  CareerCalendarApi,
  CareerNextMatch,
  matchRoundLabel,
  matchVenueLabel,
} from '../../core/calendar/career-calendar-api';
import {
  europeanCompetitionImage,
} from '../../core/calendar/champions-league';
import {
  PackApi,
  PackAvailability,
} from '../../core/pack/pack-api';

import { FORMATION_LAYOUTS } from '../club-squad/formation-layouts';

import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { ProfileSettings } from '../../core/profile/profile-settings';

const NEWS_DATE_FORMAT = new Intl.DateTimeFormat('fr-FR', {
  dateStyle: 'long',
  timeZone: 'UTC',
});

interface PitchMarker {
  readonly left: number;
  readonly top: number;
}

@Component({
  selector: 'app-club-dashboard',
  imports: [ClubLogo,
    PrivateNavbar,
    DatePipe,
    RouterLink,
    PlayerCard,
    KitPreview,
  ],
  templateUrl: './club-dashboard.html',
  styleUrl: './club-dashboard.css',
})
export class ClubDashboard implements OnInit {
  protected readonly matchRoundLabel = matchRoundLabel;
  protected readonly matchVenueLabel = matchVenueLabel;
  protected readonly competitionImage =
    europeanCompetitionImage;

  // =====================================
  // SERVICES
  // =====================================

  private readonly clubApi = inject(ClubApi);
  private readonly careerCalendarApi = inject(CareerCalendarApi);
  private readonly packApi = inject(PackApi);
  private readonly settings = inject(ProfileSettings);
  private readonly destroyRef = inject(DestroyRef);

  // =====================================
  // INFORMATIONS DU CLUB
  // =====================================

  readonly club = signal<ClubResponse | null>(null);

  readonly loading = signal(true);
  readonly errorMessage = signal('');

  protected readonly latestNews = signal<ClubNewsArticle | null>(null);
  protected readonly latestNewsDate = computed(() => {
    const article = this.latestNews();
    return article ? NEWS_DATE_FORMAT.format(new Date(article.date + 'T00:00:00Z')) : '';
  });
  protected readonly newsLoading = signal(true);
  protected readonly newsError = signal(false);

  readonly clubLogoUrl = computed(() => customClubLogoUrl(this.club()?.logoId));

  // =====================================
  // PROCHAIN MATCH
  // =====================================

  readonly nextMatch = signal<CareerNextMatch | null>(null);

  readonly matchLoading = signal(true);
  readonly matchError = signal('');
  protected readonly seasonCompleted = signal(false);
  protected readonly neutralRoundsPending = signal(false);
  protected readonly playerMatchScheduled = signal(false);

  // =====================================
  // EFFECTIF
  // =====================================

  readonly squad = signal<readonly SquadPlayerResponse[]>([]);

  readonly squadLoading = signal(true);
  readonly squadError = signal('');

  // Joueur possédant la plus haute note générale.
  // En cas d'égalité, on conserve le premier joueur.

  readonly bestPlayer = computed<SquadPlayerResponse | null>(() => {

    const players = this.squad();

    if (players.length === 0) {
      return null;
    }

    return players.reduce((best, player) =>
      player.overallRating > best.overallRating
        ? player
        : best
    );
  });

  // =====================================
  // FORMATION
  // =====================================

  readonly matchConfiguration =
    signal<ClubMatchConfiguration | null>(null);

  readonly formationError = signal('');

  readonly formation = computed(() => {

    const code =
      this.matchConfiguration()?.formationCode ?? 'F433';

    return FORMATION_LAYOUTS[code];
  });

  // Positions des 11 points du terrain.
  // Les lignes sont ordonnées de l'attaque vers le gardien.

  readonly miniPitchMarkers = computed<readonly PitchMarker[]>(() => {

    const lines = this.formation().lines;

    const markers: PitchMarker[] = [];

    const lastLine = lines.length - 1;

    lines.forEach((line, lineIndex) => {

      const top = lastLine === 0
        ? 50
        : 18 + (72 * lineIndex) / lastLine;

      line.forEach((_, playerIndex) => {

        const left =
          (100 * (playerIndex + 1)) / (line.length + 1);

        markers.push({
          left,
          top,
        });
      });
    });

    return markers;
  });

  // =====================================
  // PACKS
  // =====================================

  readonly packAvailability =
    signal<PackAvailability | null>(null);

  readonly packLoading = signal(true);
  readonly packError = signal('');
  protected readonly showPackReminder = computed(() =>
    this.settings.value().packNotifications && this.packAvailability()?.available === true,
  );

  private readonly now = signal(Date.now());

  private nextPackRefreshAt = 0;

  readonly packCountdown = computed(() => {

    const status = this.packAvailability();

    if (!status) {
      return '--:--';
    }

    // Aucun nouveau pack à attendre :
    // la réserve contient déjà trois packs.

    if (status.availablePacks >= 3) {
      return '3/3';
    }

    // Le backend ne fournit pas de prochaine recharge.

    if (!status.nextRefillAt) {
      return status.available ? 'PRÊT' : '--:--';
    }

    const refillTime = Date.parse(status.nextRefillAt);

    if (Number.isNaN(refillTime)) {
      return '--:--';
    }

    // Temps restant avant la prochaine recharge.

    const remainingSeconds = Math.max(
      0,
      Math.ceil((refillTime - this.now()) / 1000)
    );

    const minutes = String(
      Math.floor(remainingSeconds / 60)
    ).padStart(2, '0');

    const seconds = String(
      remainingSeconds % 60
    ).padStart(2, '0');

    return `${minutes}:${seconds}`;
  });

  readonly packStatusText = computed(() => {

    const status = this.packAvailability();

    if (!status) {
      return 'Un pack toutes les 20 min';
    }

    if (status.availablePacks >= 3) {
      return 'Réserve pleine · 3 packs disponibles';
    }

    return 'Un pack toutes les 20 min';
  });

  // =====================================
  // INITIALISATION
  // =====================================

  ngOnInit(): void {

    this.loadClub();
    this.clubApi.getMyNews(1)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.newsLoading.set(false)),
      )
      .subscribe({
        next: articles => this.latestNews.set(articles[0] ?? null),
        error: () => this.newsError.set(true),
      });

    this.loadNextMatch();

    this.loadSquad();

    this.loadFormation();

    this.refreshPackAvailability();

    // Actualiser l'horloge toutes les secondes.
    // Aucun appel HTTP n'est effectué à chaque seconde.

    interval(1000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {

        const currentTime = Date.now();

        this.now.set(currentTime);

        const nextRefillAt =
          this.packAvailability()?.nextRefillAt;

        if (!nextRefillAt) {
          return;
        }

        const refillTime = Date.parse(nextRefillAt);

        if (
          !Number.isNaN(refillTime)
          && currentTime >= refillTime
          && currentTime >= this.nextPackRefreshAt
          && !this.packLoading()
        ) {

          // Éviter de multiplier les appels au backend
          // lorsque la recharge vient d'expirer.

          this.nextPackRefreshAt = currentTime + 5000;

          this.refreshPackAvailability();
        }
      });
  }

  // =====================================
  // CHARGEMENT DU CLUB
  // =====================================

  private loadClub(): void {

    this.clubApi.getMyClub()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({

        next: club => {

          this.club.set(club);

          if (!club) {
            this.errorMessage.set(
              'Aucun club associé à ce compte.'
            );
          }
        },

        error: (error: HttpErrorResponse) => {

          this.errorMessage.set(
            error.status === 0
              ? 'Impossible de contacter le serveur Coach.'
              : 'Impossible de charger les informations du club.'
          );
        },
      });
  }

  // =====================================
  // CHARGEMENT DU PROCHAIN MATCH
  // =====================================

  private loadNextMatch(): void {

    this.careerCalendarApi.getNextMatch()
      .pipe(
        switchMap(match => match
          ? of({ match, completed: false, pending: false, playerMatchScheduled: true })
          : this.careerCalendarApi.getSeasonOverview().pipe(map(season => ({
              match: season?.nextMatch ?? null,
              completed: season?.completed ?? false,
              pending: !!season && season.sportingFormat !== 'LEGACY' && !season.completed && !season.nextMatch,
              playerMatchScheduled: season?.playerMatchScheduled ?? false,
            })))),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.matchLoading.set(false))
      )
      .subscribe({

        next: ({ match, completed, pending, playerMatchScheduled }) => {
          this.nextMatch.set(match);
          this.seasonCompleted.set(completed);
          this.neutralRoundsPending.set(pending);
          this.playerMatchScheduled.set(playerMatchScheduled);
        },

        error: () => {
          this.matchError.set(
            'Impossible de charger le prochain match.'
          );
        },
      });
  }

  // =====================================
  // CHARGEMENT DE L'EFFECTIF
  // =====================================

  private loadSquad(): void {

    this.clubApi.getMySquad()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.squadLoading.set(false))
      )
      .subscribe({

        next: players => {
          this.squad.set(players ?? []);
        },

        error: () => {
          this.squadError.set(
            'Impossible de charger ton effectif.'
          );
        },
      });
  }

  // =====================================
  // CHARGEMENT DE LA FORMATION
  // =====================================

  private loadFormation(): void {

    this.clubApi.getMyMatchConfiguration()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({

        next: configuration => {
          this.matchConfiguration.set(configuration);
          this.formationError.set('');
        },

        error: () => {
          this.formationError.set(
            'Impossible de charger la formation.'
          );
        },
      });
  }

  // =====================================
  // CHARGEMENT DES PACKS
  // =====================================

  private refreshPackAvailability(): void {

    if (this.packLoading() && this.packAvailability()) {
      return;
    }

    this.packLoading.set(true);

    this.packApi.getAvailability()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.packLoading.set(false))
      )
      .subscribe({

        next: status => {

          this.packAvailability.set(status);
          this.packError.set('');
          this.now.set(Date.now());
        },

        error: () => {

          this.packError.set(
            'Impossible de charger les packs.'
          );
        },
      });
  }
}
