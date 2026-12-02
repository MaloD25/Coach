import {
  Component,
  input,
} from '@angular/core';

import { RouterLink } from '@angular/router';

import {
  KitPreview,
} from '../../../shared/components/kit-preview/kit-preview';

import {
  type ClubResponse,
} from '../../../core/club/club-api';

import {
  type StadiumDefinition,
} from '../../../core/club/stadium-catalog';

@Component({
  selector: 'app-shop-preview',
  imports: [
    RouterLink,
    KitPreview,
  ],
  templateUrl: './shop-preview.html',
  styleUrl: './shop-preview.css',
})
export class ShopPreview {

  readonly club = input.required<ClubResponse>();

  readonly nextStadium = input<StadiumDefinition | null>(null);
  readonly maxLevelReached = input(false);

  private readonly numberFormatter =
    new Intl.NumberFormat('fr-FR');

  formatNumber(value: number): string {
    return this.numberFormatter.format(value);
  }
}
