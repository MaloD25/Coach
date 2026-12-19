import type { StoredClubPalette } from '../../kit/club-palette';
import { Component, input } from '@angular/core';
import { ClubLogo } from '../club-logo/club-logo';

export type CardTier = 'TKT' | 'ROOKIE' | 'TITULAIRE' | 'STAR' | 'GOAT';

export interface PlayerCardData {
  readonly name: string;
  readonly position: string;
  readonly overallRating: number;
  readonly cardTier: CardTier;
  readonly clubLogoId?: number | null;
}

export interface HistoricalPlayerCardData extends Omit<PlayerCardData, 'overallRating' | 'cardTier'> {
  readonly overallRating: number | null;
  readonly cardTier: CardTier | null;
  readonly customClubLogoId?: string | null;
  readonly customClubLogoPalette?: StoredClubPalette | null;
}

@Component({
  selector: 'app-player-card',
  imports: [ClubLogo],
  templateUrl: './player-card.html',
  styleUrls: ['./player-card.css', './master-card.css'],
  host: { '[attr.data-coach-theme]': "master() ? 'master' : null" },
})
export class PlayerCard {
  readonly master = input(false);
  readonly player = input.required<HistoricalPlayerCardData>();
  readonly clubLogoSrc = input<string>();
}
