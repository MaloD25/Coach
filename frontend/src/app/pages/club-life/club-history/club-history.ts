import { ClubLogo } from '../../../shared/components/club-logo/club-logo';
import {
  Component,
  computed,
  input,
  output,
} from '@angular/core';

import {
  PlayerCard,
  type PlayerCardData,
} from '../../../shared/components/player-card/player-card';

export interface ClubHistoryStats {
  readonly seasons: number;
  readonly wins: number;
  readonly goalsFor: number;
  readonly goalsAgainst: number;
}

export interface ClubTopScorer {
  readonly player: PlayerCardData & { readonly clubLogoId?: number | null };
  readonly goals: number;
}

@Component({
  selector: 'app-club-history',
  imports: [
    ClubLogo,
    PlayerCard,
  ],
  templateUrl: './club-history.html',
  styleUrl: './club-history.css',
})
export class ClubHistory {

  readonly stats =
    input<ClubHistoryStats | null>(null);

  readonly topScorer =
    input<ClubTopScorer | null>(null);
  readonly scorersRequested = output<void>();
  readonly statRows = computed(() => {

    const stats = this.stats();

    return [
      {
        id: 'seasons',
        label: 'saisons',
        value: stats?.seasons ?? null,
      },
      {
        id: 'wins',
        label: 'victoires',
        value: stats?.wins ?? null,
      },
      {
        id: 'goals-for',
        label: 'buts marqués',
        value: stats?.goalsFor ?? null,
      },
      {
        id: 'goals-against',
        label: 'buts encaissés',
        value: stats?.goalsAgainst ?? null,
      },
    ];
  });
}
