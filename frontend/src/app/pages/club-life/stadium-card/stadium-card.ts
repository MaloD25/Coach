import {
  Component,
  input, computed, signal,
} from '@angular/core';

import { RouterLink } from '@angular/router';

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
  imports: [LucideAngularModule, RouterLink],
  templateUrl: './stadium-card.html',
  styleUrl: './stadium-card.css',
})
export class StadiumCard {

  readonly stadiumName = input.required<string>();

  readonly stadium = input<StadiumDefinition | null>(null);
  readonly catalog = input<readonly StadiumDefinition[]>([]);
  protected readonly previewLevel = signal<number | null>(null);
  protected readonly displayed = computed(() =>
    this.catalog().find(entry => entry.level === this.previewLevel()) ?? this.stadium());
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
