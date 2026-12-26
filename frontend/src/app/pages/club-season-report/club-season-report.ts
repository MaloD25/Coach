import { CurrentClub } from '../../core/club/current-club';
import { uncertainWrite } from '../../core/uncertain-write';
import type { Observable } from 'rxjs';
import { CompetitionDialog } from '../../shared/components/competition-dialog/competition-dialog';
import { competitionTheme } from '../../core/calendar/competition-theme';
import { SeasonCompetition, type SeasonCompetitionView } from './season-competition';
import {
    ClubLogo,
} from '../../shared/components/club-logo/club-logo';

import { HttpErrorResponse } from '@angular/common/http';

import {
    Component,
    viewChild,
    computed,
    DestroyRef,
    inject,
    OnInit,
    signal,
} from '@angular/core';

import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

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

import { LEAGUE_TROPHIES } from '../../core/calendar/league-trophies';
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

type EuropeanView = ChampionsLeagueView | EuropaLeagueView;
type EuropeanReportState =
    | { kind: 'loading' | 'absent' | 'error' }
    | { kind: 'ready'; view: EuropeanView; outcome: string; final: string | null };

@Component({
    selector: 'app-club-season-report',

    imports: [
        BallonOrCeremony,
        CompetitionDialog,
        SeasonCompetition,
        ClubLogo,
        RouterLink,
    ],

    templateUrl: './club-season-report.html',
    host: { 'data-coach-theme': 'master' },
    styleUrls: ['../club-interior.css', './club-season-report.css'],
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

    private readonly currentClub = inject(CurrentClub);
    readonly nextPhase = signal<'start' | 'verify' | 'calendar'>('start');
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

    protected readonly europe = [
        { code: 'EUROPA_LEAGUE', title: 'Ligue Europa', shortcut: 'Europa', image: EUROPA_LEAGUE_IMAGE,
            state: signal<EuropeanReportState>({ kind: 'loading' }) },
        { code: 'CHAMPIONS_LEAGUE', title: 'Ligue des champions', shortcut: 'Champions', image: CHAMPIONS_LEAGUE_IMAGE,
            state: signal<EuropeanReportState>({ kind: 'loading' }) },
    ] as const;
    protected readonly formation = [[1, 2, 3], [1, 2, 3], [1, 2, 3, 4], [1]] as const;
    protected readonly competitionTheme = competitionTheme;
    protected readonly active = signal<SeasonCompetitionView | null>(null);
    private readonly details = viewChild.required(CompetitionDialog);

    protected inspect(trigger: HTMLElement, competition: SeasonCompetitionView): void {
        this.active.set(competition);
        this.details().open(trigger);
    }

    // =====================================
    // INFORMATIONS DU CLUB
    // =====================================

    readonly clubName = computed(() =>
        this.club()?.name
        ?? this.report()?.clubName
        ?? 'Mon club'
    );

    readonly leagueImage = computed(() => {
        const image = LEAGUE_TROPHIES[this.club()?.country ?? ''];
        return image ? '/images/club-life/' + image : null;
    });
    readonly cupImage = '/images/club-life/trophy-national-cup.webp';

    protected trophyImage(name: string): string | null {
        switch (name) {
            case 'Ligue pilote': return this.leagueImage();
            case 'Coupe nationale': return this.cupImage;
            case 'Ligue des champions': return CHAMPIONS_LEAGUE_IMAGE;
            case 'Ligue Europa': return EUROPA_LEAGUE_IMAGE;
            default: return null;
        }
    }

    protected goTo(section: HTMLElement, index?: number): void {
        const target = index === undefined ? section : section.querySelectorAll<HTMLElement>('.european')[index];
        target.focus({ preventScroll: true });
        target.scrollIntoView({ block: 'start' });
    }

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
        for (const item of this.europe) {
            item.state.set({ kind: 'loading' });
            const request: Observable<EuropeanView | null> = item.code === 'EUROPA_LEAGUE'
                ? this.calendar.getEuropaLeague(seasonId)
                : this.calendar.getChampionsLeague(seasonId);
            request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
                next: view => {
                    if (!view) {
                        item.state.set({ kind: 'absent' });
                        return;
                    }
                    item.state.set({
                        kind: 'ready',
                        view,
                        outcome: view.teams.some(team => team.playerControlled)
                            ? this.europeanOutcome(view) : 'Club non participant',
                        final: this.finalScore(view),
                    });
                },
                error: () => item.state.set({ kind: 'error' }),
            });
        }
    }

    private finalScore(view: EuropeanView): string | null {
        const round = view.plan.matchdays.find(day => day.phase === 'FINAL')?.round;
        const game = view.results.find(match => match.round === round);
        if (!game || game.homeGoals == null || game.awayGoals == null) return null;
        const home = view.teams.find(team => team.id === game.home);
        const away = view.teams.find(team => team.id === game.away);
        if (!home || !away) return null;
        const penalties = game.homePenalties != null && game.awayPenalties != null
            ? ' (' + game.homePenalties + ' – ' + game.awayPenalties + ' t.a.b.)' : '';
        return home.name + '　' + game.homeGoals + ' – ' + game.awayGoals + '　' + away.name + penalties;
    }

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

        if (this.nextPhase() === 'calendar') {
            void this.openCalendar();
            return;
        }
        if (this.nextPhase() === 'verify') {
            this.verifySeason();
            return;
        }

        this.calendar.startNextSeason()
            .pipe(
                takeUntilDestroyed(this.destroyRef)
            )
            .subscribe({

                next: () => void this.openCalendar(),
                error: (error: HttpErrorResponse) => {
                    if (uncertainWrite(error)) {
                        this.verifySeason();
                        return;
                    }
                    this.startingNextSeason.set(false);

                    this.nextSeasonError.set(
                        error.status === 409
                            ? 'Impossible de démarrer la saison suivante pour le moment.'
                            : 'Une erreur est survenue. Réessaie.'
                    );
                },
            });
    }
    private verifySeason(): void {
        this.nextPhase.set('verify');
        const unavailable = () => {
            this.startingNextSeason.set(false);
            this.nextSeasonError.set('Saison active inconnue. Vérifie la saison avant de continuer.');
        };
        this.calendar.getSeasonOverview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: season => {
                if (!season?.seasonId) {
                    unavailable();
                } else if (season.seasonId !== this.report()?.seasonId) {
                    this.currentClub.invalidate();
                    void this.openCalendar();
                } else {
                    this.startingNextSeason.set(false);
                    this.nextPhase.set('start');
                    this.nextSeasonError.set('La saison précédente est toujours active. Vérifie avant de recommencer.');
                }
            },
            error: unavailable,
        });
    }

    private async openCalendar(): Promise<void> {
        this.nextPhase.set('calendar');
        try {
            if (await this.router.navigate(['/club/calendar'])) return;
        } catch {
            // Le POST est acquis même si le routeur rejette sa promesse.
        }
        this.nextSeasonError.set('La nouvelle saison est créée. Retourne au calendrier.');
        this.startingNextSeason.set(false);
    }
}
