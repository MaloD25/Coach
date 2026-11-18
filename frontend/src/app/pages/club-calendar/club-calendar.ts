import { DatePipe } from '@angular/common';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { switchMap } from 'rxjs';

import { CareerCalendarApi, type CareerNextMatch } from '../../core/calendar/career-calendar-api';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

type CalendarState =
    | { kind: 'loading' }
    | { kind: 'no-season' }
    | { kind: 'starting' }
    | { kind: 'ready'; match: CareerNextMatch }
    | { kind: 'error'; message: string };

@Component({
    selector: 'app-club-calendar',
    imports: [DatePipe, PrivateNavbar],
    templateUrl: './club-calendar.html',
    styleUrl: './club-calendar.css',
})
export class ClubCalendar implements OnInit {
    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly club = signal<ClubResponse | null>(null);

    private readonly clubLogos: Readonly<Record<string, string>> = {
        lion: '/images/club-creation/logos/logo-01-lion.png',
        montagne: '/images/club-creation/logos/logo-02-montagne.png',
        tour: '/images/club-creation/logos/logo-03-tour.png',
    };

    readonly state = signal<CalendarState>({ kind: 'loading' });
    readonly clubName = computed(() => this.club()?.name ?? 'Mon club');

    readonly clubLogoUrl = computed(() => {
        const logoId = this.club()?.logoId;
        return logoId ? this.clubLogos[logoId] ?? null : null;
    });

    ngOnInit(): void {
        this.clubs.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => this.club.set(club),
                error: () => this.club.set(null),
            });

        this.loadNextMatch();
    }

    loadNextMatch(): void {
        if (this.state().kind === 'starting') return;

        this.state.set({ kind: 'loading' });

        this.calendar.getNextMatch()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: match => this.state.set(
                    match ? { kind: 'ready', match } : { kind: 'no-season' },
                ),
                error: () => this.state.set({
                    kind: 'error',
                    message: 'Impossible de charger le prochain match.',
                }),
            });
    }

    startSeason(): void {
        if (this.state().kind !== 'no-season') return;

        this.state.set({ kind: 'starting' });

        this.calendar.initializeSeason()
            .pipe(
                switchMap(() => this.calendar.getNextMatch()),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe({
                next: match => this.state.set(
                    match
                        ? { kind: 'ready', match }
                        : { kind: 'error', message: 'Aucun match n’a été trouvé après l’initialisation.' },
                ),
                error: () => this.state.set({
                    kind: 'error',
                    message: 'Impossible de terminer le démarrage de la saison.',
                }),
            });
    }
}