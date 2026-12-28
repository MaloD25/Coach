import { Component, computed, ElementRef, inject, Injectable, input, output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationStart, Router, RouterLink, RouterLinkActive } from '@angular/router';

import type { ClubResponse } from '../../../core/club/club-api';
import { CurrentClub } from '../../../core/club/current-club';
import { ClubLogo } from '../club-logo/club-logo';
import { ProfileMenu } from '../profile-menu/profile-menu';

// Les pages recréent la barre. Seule la géométrie du biseau traverse la navigation.
@Injectable({ providedIn: 'root' })
class MarkerOrigin {
  position?: { navigationId: number; left: number; width: number };
}

@Component({
  selector: 'app-private-navbar',
  host: { 'data-coach-theme': 'master' },
  imports: [RouterLink, RouterLinkActive, ProfileMenu, ClubLogo],
  templateUrl: './private-navbar.html',
  styleUrl: './private-navbar.css',
})
export class PrivateNavbar {
  readonly profileOpened = output<void>();
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly origin = inject(MarkerOrigin);
  private readonly router = inject(Router);

  constructor() {
    this.router.events.pipe(takeUntilDestroyed()).subscribe(event => {
      if (!(event instanceof NavigationStart)) return;
      const rect = this.marker()?.getBoundingClientRect();
      this.origin.position = rect?.width
        ? { navigationId: event.id, left: rect.left, width: rect.width }
        : undefined;
    });
  }

  protected moveMarker(active: boolean): void {
    if (!active) return;
    const start = this.origin.position;
    this.origin.position = undefined;
    if (!start || start.navigationId !== this.router.lastSuccessfulNavigation()?.id) return;
    const marker = this.marker();
    if (!marker) return;
    const end = marker.getBoundingClientRect();
    if (!end.width) return;
    marker.style.setProperty('--from-x', (start.left - end.left) + 'px');
    marker.style.setProperty('--from-scale', String(start.width / end.width));
    marker.classList.add('moving');
  }

  private marker() {
    return this.element.querySelector<HTMLElement>('.nav-item.active .nav-marker');
  }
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
