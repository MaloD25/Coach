import {
    ClubLogo,
    customClubLogoUrl,
} from '../../shared/components/club-logo/club-logo';

import { HttpErrorResponse } from '@angular/common/http';

import {
    Component,
    computed,
    DestroyRef,
    inject,
    OnInit,
    signal,
} from '@angular/core';

import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

import { catchError, forkJoin, of } from 'rxjs';

import {
    CareerCalendarApi,
    type CareerSeasonReport,
    type CareerPlayerGoals,
} from '../../core/calendar/career-calendar-api';

import {
    CHAMPIONS_LEAGUE_IMAGE,
    EUROPA_LEAGUE_IMAGE,
    type ChampionsLeagueView,
    type EuropaLeagueView,
} from '../../core/calendar/champions-league';

import {
    ClubApi,
    type ClubResponse,
} from '../../core/club/club-api';

import {
    PrivateNavbar,
} from '../../shared/components/private-navbar/private-navbar';
import { BallonOrCeremony } from './ballon-or-ceremony';

type ReportState =
    | 'loading'
    | 'ready'
    | 'unfinished'
    | 'error';

type ScorersState =
    | 'idle'
    | 'loading'
    | 'ready'
    | 'error';

type EuropeanReportState =
    | {
        kind: 'loading' | 'absent' | 'error';
    }
    | {
        kind: 'ready';
        name: string;
        image: string;
        outcome: string;
        winner: string | null;
        playerWon: boolean;
    };

@Component({
    selector: 'app-club-season-report',

    imports: [
        BallonOrCeremony,
        ClubLogo,
        PrivateNavbar,
        RouterLink,
    ],

    templateUrl: './club-season-report.html',
    styleUrl: './club-season-report.css',
})
export class ClubSeasonReport implements OnInit {

    // =====================================
    // SERVICES
    // =====================================

    private readonly calendar = inject(CareerCalendarApi);
    private readonly clubs = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly router = inject(Router);

    // =====================================
    // ÉTAT DU BILAN
    // =====================================

    protected readonly club = signal<ClubResponse | null>(null);

    readonly startingNextSeason = signal(false);
    protected readonly preparingBallonOr = signal(false);
    readonly nextSeasonError = signal('');

    readonly state = signal<ReportState>('loading');

    readonly report = signal<CareerSeasonReport | null>(null);

    // =====================================
    // STATISTIQUES INDIVIDUELLES
    // =====================================

    readonly scorers = signal<CareerPlayerGoals[]>([]);

    readonly scorersState = signal<ScorersState>('idle');

    // =====================================
    // BILAN EUROPÉEN
    // =====================================

    readonly europeanReport = signal<EuropeanReportState>({
        kind: 'loading',
    });

    // =====================================
    // INFORMATIONS DU CLUB
    // =====================================

    readonly clubName = computed(() =>
        this.club()?.name
        ?? this.report()?.clubName
        ?? 'Mon club'
    );

    readonly clubLogoUrl = computed(() =>
        customClubLogoUrl(this.club()?.logoId)
    );

    readonly seasonLabel = computed(() => {

        const startsOn = this.report()?.startsOn;

        if (!startsOn) {
            return '';
        }

        const year = Number(startsOn.slice(0, 4));

        return `${year}/${String(year + 1).slice(-2)}`;
    });

    // =====================================
    // RÉSULTAT DE LA COUPE NATIONALE
    // =====================================

    readonly cupResultLabel = computed(() => {

        switch (this.report()?.cup?.result) {

            case 'VAINQUEUR':
                return 'Vainqueur';

            case 'FINALISTE':
                return 'Finaliste';

            case 'DEMI_FINALISTE':
                return 'Demi-finaliste';

            case 'QUART_DE_FINALISTE':
                return 'Quart de finaliste';

            case 'HUITIEME_DE_FINALISTE':
                return 'Huitième de finaliste';

            case 'TOUR_PRELIMINAIRE':
                return 'Tour préliminaire';

            default:
                return 'Non qualifié';
        }
    });

    // =====================================
    // INITIALISATION
    // =====================================

    ngOnInit(): void {

        this.clubs.getMyClub()
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
            .subscribe({

                next: club => {
                    this.club.set(club);
                },

                error: () => {
                    this.club.set(null);
                },
            });

        this.loadReport();
    }

    // =====================================
    // CHARGEMENT DU BILAN DE SAISON
    // =====================================

    loadReport(): void {

        if (this.state() === 'loading' && this.report()) {
            return;
        }

        this.state.set('loading');
        this.report.set(null);

        this.calendar.getCurrentSeasonReport()
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
            .subscribe({

                next: report => {

                    this.report.set(report);
                    this.state.set('ready');

                    this.loadScorers(report.seasonId);

                    this.loadEuropeanReport(report.seasonId);
                },

                error: (error: HttpErrorResponse) => {

                    this.state.set(
                        error.status === 409
                            ? 'unfinished'
                            : 'error'
                    );
                },
            });
    }

    // =====================================
    // CHARGEMENT DU BILAN EUROPÉEN
    // =====================================

    private loadEuropeanReport(seasonId: number): void {

        this.europeanReport.set({
            kind: 'loading',
        });

        forkJoin({

            champions: this.calendar
                .getChampionsLeague(seasonId)
                .pipe(
                    catchError(() => of('error' as const))
                ),

            europa: this.calendar
                .getEuropaLeague(seasonId)
                .pipe(
                    catchError(() => of('error' as const))
                ),

        })
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
            .subscribe({

                next: ({ champions, europa }) => {

                    // Participation à la Ligue des champions.

                    if (
                        champions !== 'error'
                        && champions?.teams.some(
                            team => team.playerControlled
                        )
                    ) {

                        this.showEuropeanReport(
                            champions,
                            'Ligue des champions',
                            CHAMPIONS_LEAGUE_IMAGE
                        );

                        return;
                    }

                    // Participation à la Ligue Europa.

                    if (
                        europa !== 'error'
                        && europa?.teams.some(
                            team => team.playerControlled
                        )
                    ) {

                        this.showEuropeanReport(
                            europa,
                            'Ligue Europa',
                            EUROPA_LEAGUE_IMAGE
                        );

                        return;
                    }

                    // Distinguer une erreur serveur
                    // d'une absence de participation européenne.

                    this.europeanReport.set({
                        kind:
                            champions === 'error'
                            || europa === 'error'
                                ? 'error'
                                : 'absent',
                    });
                },

                error: () => {

                    this.europeanReport.set({
                        kind: 'error',
                    });
                },
            });
    }

    // =====================================
    // CONSTRUCTION DU BILAN EUROPÉEN
    // =====================================

    private showEuropeanReport(
        view: ChampionsLeagueView | EuropaLeagueView,
        name: string,
        image: string
    ): void {

        const champion = view.knockout?.champion;

        this.europeanReport.set({

            kind: 'ready',

            name,

            image,

            outcome: this.europeanOutcome(view),

            winner: champion?.teamName ?? null,

            playerWon: champion?.playerControlled ?? false,
        });
    }

    // =====================================
    // DÉTERMINATION DU PARCOURS EUROPÉEN
    // =====================================

    private europeanOutcome(
        view: ChampionsLeagueView | EuropaLeagueView
    ): string {

        // Le club utilisateur a remporté la compétition.

        if (view.knockout?.champion?.playerControlled) {
            return 'Vainqueur';
        }

        // Récupérer toutes les confrontations éliminatoires
        // auxquelles le club utilisateur a participé.

        const playerTies = view.knockout?.ties.filter(
            tie => tie.matches.some(
                match =>
                    match.home.playerControlled
                    || match.away.playerControlled
            )
        ) ?? [];

        // Identifier la confrontation perdue.
        // On utilise le vainqueur officiel fourni par le backend.

        const lostTie = playerTies.find(
            tie =>
                tie.winner != null
                && !tie.winner.playerControlled
        );

        if (lostTie) {

            switch (lostTie.round) {

                case 'FINAL':
                    return 'Finaliste';

                case 'SEMI_FINAL':
                    return 'Demi-finaliste';

                case 'QUARTER_FINAL':
                    return 'Quart de finaliste';

                case 'ROUND_OF_16':
                    return 'Huitième de finaliste';
            }
        }

        // Cas spécifique à la Ligue des champions :
        // élimination à l'issue de la phase de ligue.

        if ('table' in view && view.table.complete) {

            const player = view.table.standings.find(
                row => row.playerControlled
            );

            if (player && player.position > 16) {

                return 'Éliminé en phase de ligue';
            }
        }

        // Les données disponibles ne permettent pas
        // de déterminer un résultat définitif.

        return 'Parcours indisponible';
    }

    // =====================================
    // CHARGEMENT DES BUTEURS
    // =====================================

    private loadScorers(seasonId: number): void {

        this.scorers.set([]);
        this.scorersState.set('loading');

        this.calendar.getSeasonScorers(seasonId)
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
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

    // =====================================
    // DÉMARRAGE DE LA SAISON SUIVANTE
    // =====================================

    startNextSeason(): void {

        if (
            this.state() !== 'ready'
            || this.startingNextSeason()
            || this.preparingBallonOr()
        ) {

            return;
        }

        this.startingNextSeason.set(true);
        this.nextSeasonError.set('');

        this.calendar.startNextSeason()
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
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
