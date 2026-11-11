import { Component, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import {
  LucideAngularModule,
  House,
  UsersRound,
  Layers3,
  CalendarDays,
  Shield,
  Coins,
  CircleUserRound
} from 'lucide-angular';

@Component({
  selector: 'app-private-navbar',
  imports: [RouterLink, RouterLinkActive, LucideAngularModule],
  templateUrl: './private-navbar.html',
  styleUrl: './private-navbar.css',
})
export class PrivateNavbar {
  readonly House = House;
  readonly UsersRound = UsersRound;
  readonly Layers3 = Layers3;
  readonly CalendarDays = CalendarDays;
  readonly Shield = Shield;
  readonly Coins = Coins;
  readonly CircleUserRound = CircleUserRound;
  readonly clubLogoUrl = input<string | null>(null);
  readonly clubName = input<string>('Mon club');
}