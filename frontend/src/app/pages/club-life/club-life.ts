import {
  Component,
  DestroyRef,
  computed,
  inject,
  OnInit,
  signal,
} from '@angular/core';

import {
  takeUntilDestroyed,
} from '@angular/core/rxjs-interop';

import { finalize } from 'rxjs';

import {
  ClubApi,
  type ClubResponse,
  type ClubHistoryResponse,
} from '../../core/club/club-api';

import {
  PrivateNavbar,
} from '../../shared/components/private-navbar/private-navbar';

import {
  TrophyCabinet,
} from './trophy-cabinet/trophy-cabinet';

import {
  ClubHistory,
} from './club-history/club-history';

import {
  ClubJournal,
  type ClubNewsArticle,
} from './club-journal/club-journal';

import {
  StadiumCard,
} from './stadium-card/stadium-card';

import {
  DEMO_STADIUM_LEVEL,
  type StadiumLevel,
} from '../../core/club/stadium-catalog';

import {
  ShopPreview,
} from './shop-preview/shop-preview';

@Component({
  selector: 'app-club-life',
  imports: [
    PrivateNavbar,
    TrophyCabinet,
    ClubHistory,
    ClubJournal,
    StadiumCard,
    ShopPreview,
  ],
  templateUrl: './club-life.html',
  styleUrl: './club-life.css',
})
export class ClubLife implements OnInit {

  private readonly clubApi = inject(ClubApi);
  private readonly destroyRef = inject(DestroyRef);

  readonly club = signal<ClubResponse | null>(null);

  readonly loading = signal(true);
  readonly errorMessage = signal('');

  // Historique réel du club.

  readonly history =
    signal<ClubHistoryResponse | null>(null);

  readonly historyLoading = signal(false);
  readonly historyError = signal('');

  readonly trophyCounts = computed(
    () => this.history()?.trophies ?? null
  );

  readonly historyStats = computed(
    () => this.history()?.stats ?? null
  );

  readonly topScorer = computed(
    () => this.history()?.topScorer ?? null
  );

  // Fonctionnalités encore en attente du backend.

  readonly stadiumLevel =
    signal<StadiumLevel | null>(DEMO_STADIUM_LEVEL);

  readonly supportersCount =
    signal<number | null>(null);

  readonly journalArticles:
    readonly ClubNewsArticle[] = [];

  private readonly logoImages: Record<string, string> = {
    lion: '/images/club-creation/logos/logo-01-lion.png',
    montagne: '/images/club-creation/logos/logo-02-montagne.png',
    tour: '/images/club-creation/logos/logo-03-tour.png',
  };

  readonly clubLogoUrl = computed(() => {

    const club = this.club();

    return club
      ? this.logoImages[club.logoId] ?? null
      : null;
  });

  ngOnInit(): void {
    this.loadClub();
  }

  private loadClub(): void {

    this.clubApi.getMyClub()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false)),
      )
      .subscribe({

        next: club => {

          this.club.set(club);

          if (!club) {
            this.errorMessage.set(
              'Aucun club trouvé.'
            );

            return;
          }

          this.loadHistory();
        },

        error: () => {

          this.errorMessage.set(
            'Impossible de charger les informations du club.'
          );
        },
      });
  }

  private loadHistory(): void {

    this.historyLoading.set(true);
    this.historyError.set('');

    this.clubApi.getMyHistory()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.historyLoading.set(false)),
      )
      .subscribe({

        next: history => {
          this.history.set(history);
        },

        error: () => {

          this.history.set(null);

          this.historyError.set(
            'Historique du club indisponible.'
          );
        },
      });
  }
}