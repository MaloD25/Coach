
import {
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
  computed
} from '@angular/core';

import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';

import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { ClubApi, ClubResponse } from '../../core/club/club-api';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  CareerCalendarApi,
  CareerNextMatch,
} from '../../core/calendar/career-calendar-api';

@Component({
  selector: 'app-club-dashboard',
  imports: [PrivateNavbar, DatePipe, RouterLink],
  templateUrl: './club-dashboard.html',
  styleUrl: './club-dashboard.css',
})
export class ClubDashboard implements OnInit {
  private readonly clubApi = inject(ClubApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly careerCalendarApi = inject(CareerCalendarApi);
  readonly club = signal<ClubResponse | null>(null);
  readonly loading = signal(true);
  readonly errorMessage = signal('');

  readonly nextMatch = signal<CareerNextMatch | null>(null);
  readonly matchLoading = signal(true);
  readonly matchError = signal('');
  readonly logoImages: Record<string, string> = {
    lion: '/images/club-creation/logos/logo-01-lion.png',
    montagne: '/images/club-creation/logos/logo-02-montagne.png',
    tour: '/images/club-creation/logos/logo-03-tour.png',
  };

  readonly clubLogoUrl = computed(() => {
    const currentClub = this.club();

    if (!currentClub) {
      return null;
    }

    return this.logoImages[currentClub.logoId] ?? null;
  });

  ngOnInit(): void {
    this.careerCalendarApi.getNextMatch()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.matchLoading.set(false)),
      )
      .subscribe({
        next: (match) => this.nextMatch.set(match),
        error: () => this.matchError.set('Impossible de charger le prochain match.'),
      });
    this.clubApi.getMyClub()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (club) => {
          this.club.set(club);

          if (!club) {
            this.errorMessage.set(
              'Aucun club associé à ce compte.'
            );
          }
        },

        error: (error: HttpErrorResponse) => {
          this.errorMessage.set(
            error.status === 0
              ? 'Impossible de contacter le serveur Coach.'
              : 'Impossible de charger les informations du club.'
          );
        }
      });
  }
}
