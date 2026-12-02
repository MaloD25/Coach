import {
  Component,
  input,
} from '@angular/core';

import {
  LucideAngularModule,
  Users,
  Ticket,
} from 'lucide-angular';

import {
  stadiumImage,
  type StadiumDefinition,
} from '../../../core/club/stadium-catalog';

@Component({
  selector: 'app-stadium-card',
  imports: [LucideAngularModule],
  templateUrl: './stadium-card.html',
  styleUrl: './stadium-card.css',
})
export class StadiumCard {

  readonly stadiumName = input.required<string>();

  readonly stadium = input<StadiumDefinition | null>(null);
  readonly loading = input(false);

  readonly supporters = input<number | null>(null);

  readonly preview = input(false);

  readonly Users = Users;
  readonly Ticket = Ticket;

  readonly stadiumImage = stadiumImage;

  private readonly numberFormatter =
    new Intl.NumberFormat('fr-FR');

  formatNumber(value: number | null): string {

    return value === null
      ? '—'
      : this.numberFormatter.format(value);
  }
}
