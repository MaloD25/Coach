import { Component, input } from '@angular/core';

export type CardTier = 'TKT' | 'ROOKIE' | 'TITULAIRE' | 'STAR' | 'GOAT';

export interface PlayerCardData {
  readonly name: string;
  readonly position: string;
  readonly overallRating: number;
  readonly cardTier: CardTier;
}

@Component({
  selector: 'app-player-card',
  templateUrl: './player-card.html',
  styleUrl: './player-card.css',
})
export class PlayerCard {
  readonly player = input.required<PlayerCardData>();
}