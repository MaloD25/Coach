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
import type { ClubResponse } from '../../../core/club/club-api';
import { CurrentClub } from '../../../core/club/current-club';
import { ClubLogo } from '../club-logo/club-logo';
import { ProfileMenu } from '../profile-menu/profile-menu';

@Component({
  selector: 'app-private-navbar',
  imports: [RouterLink, RouterLinkActive, LucideAngularModule, ProfileMenu, ClubLogo],
  templateUrl: './private-navbar.html',
  styleUrl: './private-navbar.css',
})
export class PrivateNavbar {
  readonly House = House;
  readonly UsersRound = UsersRound;
  readonly Layers3 = Layers3;
  readonly CalendarDays = CalendarDays;
  readonly Shield = Shield;
  readonly clubIdentity = input<Pick<ClubResponse, 'logoId' | 'logoPalette'> | null>();
  readonly clubName = input<string>('Mon club');

  private readonly currentClub = inject(CurrentClub);
  readonly club = computed(() => this.clubIdentity() ?? this.currentClub.club());
  private readonly formatter = new Intl.NumberFormat('fr-FR');
  readonly formattedBalance = computed(() => {
    const balance = this.currentClub.club()?.balance;
    return typeof balance === 'number' && Number.isFinite(balance) ? this.formatter.format(balance) : null;
  });
}
