import {
  Component,
  computed,
  input,
} from '@angular/core';

import {
  STADIUM_CATALOG,
  STADIUM_UPGRADE_PRICES,
  type StadiumLevel,
} from '../../../core/club/stadium-catalog';

@Component({
  selector: 'app-stadium-shop',
  imports: [],
  templateUrl: './stadium-shop.html',
  styleUrl: './stadium-shop.css',
})
export class StadiumShop {

  readonly level =
    input<StadiumLevel | null>(null);

  readonly currentStadium = computed(() => {

    const level = this.level();

    return level === null
      ? null
      : STADIUM_CATALOG[level];
  });

  readonly nextStadium = computed(() => {

    const level = this.level();

    if (level === null || level === 5) {
      return null;
    }

    return STADIUM_CATALOG[
      (level + 1) as StadiumLevel
    ];
  });

  readonly upgradePrice = computed(() => {

    const stadium = this.nextStadium();

    return stadium
      ? STADIUM_UPGRADE_PRICES[stadium.level]
      : null;
  });

  readonly displayedStadium = computed(() =>
    this.nextStadium() ?? this.currentStadium()
  );

  private readonly numberFormatter =
    new Intl.NumberFormat('fr-FR');

  formatNumber(value: number): string {
    return this.numberFormatter.format(value);
  }
}