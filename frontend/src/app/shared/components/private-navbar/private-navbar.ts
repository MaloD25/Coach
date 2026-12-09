import { Component, computed, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import {
  LucideAngularModule,
  House,
  UsersRound,
  Layers3,
  CalendarDays,
  Shield
} from 'lucide-angular';
import { CurrentClub } from '../../../core/club/current-club';
import { ProfileMenu } from '../profile-menu/profile-menu';

@Component({
  selector: 'app-private-navbar',
  imports: [RouterLink, RouterLinkActive, LucideAngularModule, ProfileMenu],
  templateUrl: './private-navbar.html',
  styleUrl: './private-navbar.css',
})
export class PrivateNavbar {
  readonly House = House;
  readonly UsersRound = UsersRound;
  readonly Layers3 = Layers3;
  readonly CalendarDays = CalendarDays;
  readonly Shield = Shield;
  readonly clubLogoUrl = input<string | null>(null);
  readonly clubName = input<string>('Mon club');

  private readonly currentClub = inject(CurrentClub);
  private readonly formatter = new Intl.NumberFormat('fr-FR');
  readonly formattedBalance = computed(() => {
    const balance = this.currentClub.club()?.balance;
    return typeof balance === 'number' && Number.isFinite(balance) ? this.formatter.format(balance) : null;
  });
}
