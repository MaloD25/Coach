import {
    Component,
    DestroyRef,
    computed,
    inject,
    OnInit,
    signal,
    ElementRef,
    viewChild,
} from '@angular/core';

import {
    takeUntilDestroyed,
} from '@angular/core/rxjs-interop';

import { finalize, type Subscription } from 'rxjs';

import {
    ClubApi,
    type ClubResponse,
    type ClubHistoryResponse,
    type HistoricalScorer,
    type ClubNewsArticle,
} from '../../core/club/club-api';

import {
    PrivateNavbar,
} from '../../shared/components/private-navbar/private-navbar';

import {
    TrophyCabinet,
    type TrophySelection,
} from './trophy-cabinet/trophy-cabinet';

import {
    ClubHistory,
} from './club-history/club-history';

import { ClubJournal } from './club-journal/club-journal';
import { ClubJournalArchives } from './club-journal-archives/club-journal-archives';


import {
    StadiumCard,
} from './stadium-card/stadium-card';

import {
    type StadiumDefinition,
} from '../../core/club/stadium-catalog';

import {
    ShopPreview,
} from './shop-preview/shop-preview';

const NEWS_PAGE_SIZE = 20;

@Component({
    selector: 'app-club-life',
    imports: [
        PrivateNavbar,
        TrophyCabinet,
        ClubHistory,
        ClubJournal,
        ClubJournalArchives,
        StadiumCard,
        ShopPreview,
    ],
    templateUrl: './club-life.html',
    styleUrl: './club-life.css',
})
export class ClubLife implements OnInit {

    private readonly clubApi = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);

    readonly club = signal<ClubResponse | null>(null);

    readonly loading = signal(true);
    readonly errorMessage = signal('');

    // Historique réel du club.

    readonly history =
        signal<ClubHistoryResponse | null>(null);

    readonly historyLoading = signal(false);
    readonly historyError = signal('');
    private readonly historyDialog =
        viewChild.required<ElementRef<HTMLDialogElement>>(
            'historyDialog'
        );

    private scorersRequest?: Subscription;

    readonly activeDialog =
        signal<'trophy' | 'scorers' | 'archives' | null>(null);

    readonly selectedTrophy =
        signal<TrophySelection | null>(null);

    readonly selectedTrophySeasons = computed(() => {

        const trophy = this.selectedTrophy();

        if (!trophy) {
            return [];
        }

        return this.history()?.trophySeasons[trophy.key] ?? [];
    });

    readonly historicalScorers =
        signal<readonly HistoricalScorer[]>([]);

    readonly scorersLoading = signal(false);

    readonly scorersError = signal('');

    readonly trophyCounts = computed(
        () => this.history()?.trophies ?? null
    );

    readonly historyStats = computed(
        () => this.history()?.stats ?? null
    );

    readonly topScorer = computed(
        () => this.history()?.topScorer ?? null
    );

    private readonly stadiumCatalog = signal<readonly StadiumDefinition[]>([]);
    readonly stadiumLoading = signal(true);
    readonly stadium = computed(() =>
        this.stadiumCatalog().find(entry => entry.level === this.club()?.stadiumLevel) ?? null);
    readonly nextStadium = computed(() => {
        const current = this.stadium();
        return current
            ? this.stadiumCatalog().find(entry => entry.level === current.level + 1) ?? null
            : null;
    });

    readonly journalArticles = signal<readonly ClubNewsArticle[]>([]);
    readonly journalLoading = signal(false);
    readonly journalError = signal('');
    readonly journalHasMore = signal(true);
    private journalOffset = 0;
    private archivesTrigger?: HTMLButtonElement;

    private readonly logoImages: Record<string, string> = {
        lion: '/images/club-creation/logos/logo-01-lion.png',
        montagne: '/images/club-creation/logos/logo-02-montagne.png',
        tour: '/images/club-creation/logos/logo-03-tour.png',
    };

    readonly clubLogoUrl = computed(() => {

        const club = this.club();

        return club
            ? this.logoImages[club.logoId] ?? null
            : null;
    });

    ngOnInit(): void {
        this.loadClub();
    }

    private loadClub(): void {

        this.clubApi.getMyClub()
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.loading.set(false)),
            )
            .subscribe({

                next: club => {

                    this.club.set(club);

                    if (!club) {
                        this.errorMessage.set(
                            'Aucun club trouvé.'
                        );

                        return;
                    }

                    this.loadHistory();
                    this.loadNewsPage();
                    this.clubApi.getStadiumCatalog().pipe(
                        takeUntilDestroyed(this.destroyRef),
                        finalize(() => this.stadiumLoading.set(false)),
                    ).subscribe({
                        next: catalog => this.stadiumCatalog.set(catalog),
                        error: () => this.stadiumCatalog.set([]),
                    });
                },

                error: () => {

                    this.errorMessage.set(
                        'Impossible de charger les informations du club.'
                    );
                },
            });
    }

    private loadHistory(): void {

        this.historyLoading.set(true);
        this.historyError.set('');

        this.clubApi.getMyHistory()
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.historyLoading.set(false)),
            )
            .subscribe({

                next: history => {
                    this.history.set(history);
                },

                error: () => {

                    this.history.set(null);

                    this.historyError.set(
                        'Historique du club indisponible.'
                    );
                },
            });
    }
    loadNewsPage(): void {
        if (this.journalLoading() || !this.journalHasMore()) {
            return;
        }

        this.journalLoading.set(true);
        this.journalError.set('');

        this.clubApi.getMyNews(NEWS_PAGE_SIZE, this.journalOffset)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.journalLoading.set(false)),
            )
            .subscribe({
                next: page => {
                    this.journalArticles.update(articles => {
                        const seen = new Set(articles.map(article => article.id));
                        const additions: ClubNewsArticle[] = [];
                        for (const article of page) {
                            if (!seen.has(article.id)) {
                                additions.push(article);
                                seen.add(article.id);
                            }
                        }
                        return [...articles, ...additions];
                    });

                    // L’offset porte sur les lignes reçues, y compris les doublons.
                    this.journalOffset += page.length;
                    this.journalHasMore.set(page.length === NEWS_PAGE_SIZE);
                },
                error: () => {
                    this.journalError.set(this.journalOffset === 0
                        ? 'Impossible de charger le journal du club.'
                        : 'Impossible de charger les actualités plus anciennes.');
                },
            });
    }

    openArchives(trigger: HTMLButtonElement): void {
        const dialog = this.historyDialog().nativeElement;
        if (dialog.open) {
            return;
        }

        this.archivesTrigger = trigger;
        this.activeDialog.set('archives');
        dialog.showModal();
        dialog.querySelector<HTMLButtonElement>('.history-dialog-close')?.focus();
    }

    openTrophy(selection: TrophySelection): void {

        const dialog = this.historyDialog().nativeElement;

        if (!this.history() || dialog.open) {
            return;
        }

        this.selectedTrophy.set(selection);
        this.activeDialog.set('trophy');

        dialog.showModal();
    }

    openScorers(): void {

        const dialog = this.historyDialog().nativeElement;

        if (!this.history() || dialog.open) {
            return;
        }

        this.scorersRequest?.unsubscribe();

        this.activeDialog.set('scorers');

        this.historicalScorers.set([]);
        this.scorersLoading.set(true);
        this.scorersError.set('');

        dialog.showModal();

        this.scorersRequest =
            this.clubApi.getMyHistoricalScorers()
                .pipe(
                    takeUntilDestroyed(this.destroyRef),
                    finalize(() => this.scorersLoading.set(false)),
                )
                .subscribe({

                    next: scorers => {
                        this.historicalScorers.set(scorers);
                    },

                    error: () => {

                        this.scorersError.set(
                            'Impossible de charger le classement des buteurs.'
                        );
                    },
                });
    }

    closeHistoryDialog(): void {

        const dialog = this.historyDialog().nativeElement;

        if (dialog.open) {
            dialog.close();
        }
    }

    onHistoryDialogClosed(): void {

        if (!this.historyDialog().nativeElement.open) {

            this.scorersRequest?.unsubscribe();
            this.archivesTrigger?.focus();
            this.archivesTrigger = undefined;

            this.activeDialog.set(null);
            this.selectedTrophy.set(null);
        }
    }

    onArchivesCancel(event: Event): void {
        if (this.activeDialog() === 'archives') {
            event.preventDefault();
            this.closeHistoryDialog();
        }
    }

    onHistoryBackdropClick(event: MouseEvent): void {

        if (event.target === this.historyDialog().nativeElement) {
            this.closeHistoryDialog();
        }
    }

    formatSeason(startsOn: string): string {

        const startYear = Number(startsOn.slice(0, 4));

        return `${startYear} / ${startYear + 1}`;
    }
}
