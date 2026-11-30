import {
  Component,
  computed,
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
  STADIUM_CATALOG,
  type StadiumLevel,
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

  readonly stadiumLevel =
    input<StadiumLevel | null>(null);

  readonly nextStadium = computed(() => {

    const level = this.stadiumLevel();

    if (level === null || level >= 5) {
      return null;
    }

    return STADIUM_CATALOG[
      (level + 1) as StadiumLevel
    ];
  });

  private readonly numberFormatter =
    new Intl.NumberFormat('fr-FR');

  formatNumber(value: number): string {
    return this.numberFormatter.format(value);
  }
}