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

@Component({
  selector: 'app-player-card',
  imports: [ClubLogo],
  templateUrl: './player-card.html',
  styleUrl: './player-card.css',
})
export class PlayerCard {
  readonly player = input.required<PlayerCardData>();
}
