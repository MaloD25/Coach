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
} from '../../core/club/club-api';

import {
  PrivateNavbar,
} from '../../shared/components/private-navbar/private-navbar';

import {
  TrophyCabinet,
  type TrophyCounts,
} from './trophy-cabinet/trophy-cabinet';

import {
  ClubHistory,
  type ClubHistoryStats,
  type ClubTopScorer,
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

import {
  DEMO_SUPPORTERS_COUNT,
  DEMO_TROPHY_COUNTS,
  DEMO_HISTORY_STATS,
  DEMO_TOP_SCORER,
  DEMO_JOURNAL_ARTICLES,
} from './club-life-demo';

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

  // Données de démonstration en attente des API métier.

  readonly stadiumLevel =
    signal<StadiumLevel | null>(DEMO_STADIUM_LEVEL);

  readonly supportersCount =
    signal<number | null>(DEMO_SUPPORTERS_COUNT);

  readonly trophyCounts =
    signal<TrophyCounts>({ ...DEMO_TROPHY_COUNTS });

  readonly historyStats =
    signal<ClubHistoryStats | null>({
      ...DEMO_HISTORY_STATS,
    });

  readonly topScorer =
    signal<ClubTopScorer | null>(DEMO_TOP_SCORER);

  readonly journalArticles:
    readonly ClubNewsArticle[] = DEMO_JOURNAL_ARTICLES;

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
          }
        },

        error: () => {
          this.errorMessage.set(
            'Impossible de charger les informations du club.'
          );
        },
      });
  }
}