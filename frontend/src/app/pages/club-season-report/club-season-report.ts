
import { HttpErrorResponse } from '@angular/common/http';
import {
    Component, computed, DestroyRef,
    inject, OnInit, signal
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

import {
    CareerCalendarApi,
    type CareerSeasonReport,
    type CareerPlayerGoals,
} from '../../core/calendar/career-calendar-api';
import { ClubApi, type ClubResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

type ReportState = 'loading' | 'ready' | 'unfinished' | 'error';
type ScorersState = 'idle' | 'loading' | 'ready' | 'error';

@Component({
    selector: 'app-club-season-report',
    imports: [PrivateNavbar, RouterLink],
    templateUrl: './club-season-report.html',
    styleUrl: './club-season-report.css',
})
export class ClubSeasonReport implements OnInit {

    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);

    private readonly club = signal<ClubResponse | null>(null);
    private readonly router = inject(Router);

    readonly startingNextSeason = signal(false);
    readonly nextSeasonError = signal('');
    readonly state = signal<ReportState>('loading');
    readonly report = signal<CareerSeasonReport | null>(null);
    readonly scorers = signal<CareerPlayerGoals[]>([]);
    readonly scorersState = signal<ScorersState>('idle');
    private readonly clubLogos: Readonly<Record<string, string>> = {
        lion: '/images/club-creation/logos/logo-01-lion.png',
        montagne: '/images/club-creation/logos/logo-02-montagne.png',
        tour: '/images/club-creation/logos/logo-03-tour.png',
    };

    readonly clubName = computed(() =>
        this.club()?.name ?? this.report()?.clubName ?? 'Mon club'
    );

    readonly clubLogoUrl = computed(() => {
        const logoId = this.club()?.logoId;
        return logoId ? this.clubLogos[logoId] ?? null : null;
    });

    readonly seasonLabel = computed(() => {
        const startsOn = this.report()?.startsOn;
        if (!startsOn) return '';

        const year = Number(startsOn.slice(0, 4));
        return `${year}/${String(year + 1).slice(-2)}`;
    });

    readonly cupResultLabel = computed(() => {
        switch (this.report()?.cup.result) {
            case 'VAINQUEUR': return 'Vainqueur';
            case 'FINALISTE': return 'Finaliste';
            case 'DEMI_FINALISTE': return 'Demi-finaliste';
            case 'QUART_DE_FINALISTE': return 'Quart de finaliste';
            default: return 'Non qualifié';
        }
    });

    ngOnInit(): void {
        this.clubs.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => this.club.set(club),
                error: () => this.club.set(null),
            });

        this.loadReport();
    }

    loadReport(): void {
        if (this.state() === 'loading' && this.report()) return;

        this.state.set('loading');
        this.report.set(null);

        this.calendar.getCurrentSeasonReport()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: report => {
                    this.report.set(report);
                    this.state.set('ready');
                    this.loadScorers(report.seasonId);
                },
                error: (error: HttpErrorResponse) => {
                    this.state.set(
                        error.status === 409 ? 'unfinished' : 'error'
                    );
                },
            });
    }

    private loadScorers(seasonId: number): void {
        this.scorers.set([]);
        this.scorersState.set('loading');

        this.calendar.getSeasonScorers(seasonId)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: scorers => {
                    this.scorers.set(scorers);
                    this.scorersState.set('ready');
                },
                error: () => {
                    this.scorersState.set('error');
                },
            });
    }

    startNextSeason(): void {
        if (this.state() !== 'ready' || this.startingNextSeason()) {
            return;
        }

        this.startingNextSeason.set(true);
        this.nextSeasonError.set('');

        this.calendar.startNextSeason()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: () => {
                    void this.router.navigate(['/club/calendar'])
                        .then(opened => {
                            if (!opened) {
                                this.nextSeasonError.set(
                                    'La nouvelle saison est créée. Retourne au calendrier.'
                                );
                            }
                        })
                        .catch(() => {
                            this.nextSeasonError.set(
                                'La nouvelle saison est créée, mais la navigation a échoué.'
                            );
                        });
                },
                error: (error: HttpErrorResponse) => {
                    this.startingNextSeason.set(false);
                    this.nextSeasonError.set(
                        error.status === 409
                            ? 'Impossible de démarrer la saison suivante pour le moment.'
                            : 'Une erreur est survenue. Réessaie.'
                    );
                },
            });
    }

}
