import {
  Component,
  computed,
  input,
} from '@angular/core';

import {
  LucideAngularModule,
  Users,
  Ticket,
} from 'lucide-angular';

import {
  STADIUM_CATALOG,
  type StadiumLevel,
} from '../../../core/club/stadium-catalog';

@Component({
  selector: 'app-stadium-card',
  imports: [LucideAngularModule],
  templateUrl: './stadium-card.html',
  styleUrl: './stadium-card.css',
})
export class StadiumCard {

  readonly stadiumName = input.required<string>();

  readonly level = input<StadiumLevel | null>(null);

  readonly supporters = input<number | null>(null);

  readonly preview = input(false);

  readonly Users = Users;
  readonly Ticket = Ticket;

  readonly stadium = computed(() => {

    const level = this.level();

    return level === null
      ? null
      : STADIUM_CATALOG[level];
  });

  private readonly numberFormatter =
    new Intl.NumberFormat('fr-FR');

  formatNumber(value: number | null): string {

    return value === null
      ? '—'
      : this.numberFormatter.format(value);
  }
}