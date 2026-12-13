import {
    afterNextRender, Component, computed, DestroyRef, ElementRef,
    inject, Injector, OnInit, signal, viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, forkJoin, interval, map, Observable, timer } from 'rxjs';

import { ClubApi, type ClubResponse, type SquadPlayerResponse } from '../../core/club/club-api';
import { PackApi, PackAvailability, PackConfirmation, PackOpening } from '../../core/pack/pack-api';
import { ProfileSettings } from '../../core/profile/profile-settings';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { PlayerCardDialog } from '../../shared/components/player-card/player-card-dialog';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

@Component({
    selector: 'app-club-packs',
    imports: [PrivateNavbar, PlayerCard, PlayerCardDialog],
    templateUrl: './club-packs.html',
    styleUrl: './club-packs.css',
})
export class ClubPacks implements OnInit {
    private readonly injector = inject(Injector);
    private readonly stageTitle = viewChild<ElementRef<HTMLElement>>('stageTitle');
    private readonly packApi = inject(PackApi);
    private readonly settings = inject(ProfileSettings);
    private readonly clubApi = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly now = signal(Date.now());
    private readonly club = signal<ClubResponse | null>(null);
    private readonly finishedRevealId = signal<number | null>(null);
    private recheckAfter = 0;

    readonly maxPacks = 3;
    readonly maxSquadSize = 30;
    readonly cooldownSeconds = 20 * 60;

    readonly availability = signal<PackAvailability | null>(null);
    readonly loading = signal(false);
    readonly errorMessage = signal('');

    readonly opening = signal<PackOpening | null>(null);
    readonly cardIndex = signal(0);
    readonly animatingPack = signal(false);
    readonly packActionPending = signal(false);
    readonly packActionError = signal('');

    readonly reviewing = signal(false);
    readonly selectedIds = signal<readonly number[]>([]);
    readonly squadSize = signal<number | null>(null);
    readonly squadPlayers = signal<readonly SquadPlayerResponse[]>([]);
    readonly squadLoading = signal(false);
    readonly squadError = signal('');

    readonly choosingReplacements = signal(false);
    readonly departureIds = signal<readonly number[]>([]);

    readonly confirming = signal(false);
    readonly confirmation = signal<PackConfirmation | null>(null);
    readonly confirmationError = signal('');

    readonly clubName = computed(() => this.club()?.name ?? 'Mon club');

    readonly currentCard = computed(() =>
        this.opening()?.cards[this.cardIndex()] ?? null,
    );

    readonly nextCardTier = computed(() =>
        this.opening()?.cards[this.cardIndex() + 1]?.cardTier ?? null,
    );

    readonly revealLocked = computed(() => {
        const card = this.currentCard();

        if (!card || (card.cardTier !== 'STAR' && card.cardTier !== 'GOAT')) {
            return false;
        }

        if (this.settings.reducedMotion()) {
            return false;
        }

        return this.finishedRevealId() !== card.id;
    });

    readonly secondsRemaining = computed(() => {
        const nextRefillAt = this.availability()?.nextRefillAt;

        if (!nextRefillAt) return 0;

        return Math.max(0, Math.ceil((Date.parse(nextRefillAt) - this.now()) / 1000));
    });

    readonly countdown = computed(() => {
        const remaining = this.secondsRemaining();
        const minutes = String(Math.floor(remaining / 60)).padStart(2, '0');
        const seconds = String(remaining % 60).padStart(2, '0');

        return `${minutes}:${seconds}`;
    });

    readonly progress = computed(() =>
        Math.max(0, this.cooldownSeconds - this.secondsRemaining()),
    );

    readonly selectedRecruits = computed(() =>
        this.opening()?.cards.filter(card => this.selectedIds().includes(card.id)) ?? [],
    );

    readonly selectedDepartures = computed(() =>
        this.squadPlayers().filter(player => this.departureIds().includes(player.id)),
    );

    readonly replacementsNeeded = computed(() => {
        const size = this.squadSize();
        if (size === null) return null;

        const freeSlots = Math.max(0, this.maxSquadSize - size);
        return Math.max(0, this.selectedIds().length - freeSlots);
    });

    readonly projectedSquadSize = computed(() => {
        const size = this.squadSize();
        const required = this.replacementsNeeded();

        if (size === null || required === null) return null;

        return size + this.selectedIds().length - required;
    });

    readonly departureGroups = computed(() => {
        const players = this.squadPlayers();
        const definitions = [
            { label: 'Gardiens & défense', positions: ['G', 'GB', 'DG', 'DC', 'DD'] },
            { label: 'Milieux', positions: ['MG', 'MDC', 'MC', 'MOC', 'MD'] },
            { label: 'Attaquants', positions: ['AG', 'BU', 'AD'] },
        ];

        const groups = definitions.map(group => ({
            label: group.label,
            players: players.filter(player => group.positions.includes(player.position)),
        }));

        const otherPlayers = players.filter(player =>
            !definitions.some(group => group.positions.includes(player.position)),
        );

        return [...groups, { label: 'Autres postes', players: otherPlayers }]
            .filter(group => group.players.length > 0);
    });

    ngOnInit(): void {
        this.clubApi.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => this.club.set(club),
                error: () => this.club.set(null),
            });

        this.refreshAvailability();

        interval(1000)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe(() => {
                const now = Date.now();
                this.now.set(now);

                if (
                    this.availability()?.nextRefillAt &&
                    this.secondsRemaining() === 0 &&
                    !this.loading() &&
                    !this.errorMessage() &&
                    now >= this.recheckAfter
                ) {
                    this.recheckAfter = now + 5000;
                    this.refreshAvailability();
                }
            });
    }

    refreshAvailability(): void {
        if (this.loading()) return;

        this.loading.set(true);
        this.errorMessage.set('');

        this.packApi.getAvailability()
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.loading.set(false)),
            )
            .subscribe({
                next: status => {
                    this.now.set(Date.now());
                    this.availability.set(status);

                    if (!status) {
                        this.errorMessage.set('Aucun club associé à ce compte.');
                    }
                },
                error: () => {
                    this.errorMessage.set('Impossible de vérifier la disponibilité du pack.');
                },
            });
    }

    openPack(): void {
        const status = this.availability();

        if (!status?.available || this.loading() || this.packActionPending() || this.opening()) {
            return;
        }

        const request = this.packApi.openPack(status.packNumber);
            const reduceMotion = this.settings.reducedMotion();

        if (reduceMotion) {
            this.revealPack(request);
            return;
        }

        this.animatingPack.set(true);

        this.revealPack(
            forkJoin([request, timer(260)]).pipe(
                map(([pack]) => pack),
                finalize(() => this.animatingPack.set(false)),
            ),
        );
    }

    reviewLastPack(): void {
        const status = this.availability();

        if (
            !status ||
            status.packNumber <= 1 ||
            this.loading() ||
            this.packActionPending() ||
            this.opening()
        ) {
            return;
        }

        this.revealPack(this.packApi.getOpening(status.packNumber - 1));
    }

    advanceReveal(): void {
        const pack = this.opening();

        if (!pack || this.reviewing() || this.revealLocked()) return;

        if (this.cardIndex() + 1 < pack.cards.length) {
            this.cardIndex.update(index => index + 1);
            // Une animation rare désactive temporairement le bouton qui avait le focus.
            if (this.revealLocked()) this.focusStage();
            return;
        }

        this.selectedIds.set([]);
        this.squadSize.set(null);
        this.squadPlayers.set([]);
        this.departureIds.set([]);
        this.choosingReplacements.set(false);
        this.reviewing.set(true);
        this.focusStage();
        this.loadSquadSize();
    }

    finishCardReveal(cardId: number, event: Event): void {
        if (event.target === event.currentTarget && this.currentCard()?.id === cardId) {
            this.finishedRevealId.set(cardId);
        }
    }

    loadSquadSize(): void {
        if (this.squadLoading()) return;

        this.squadLoading.set(true);
        this.squadError.set('');

        this.clubApi.getMySquad()
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.squadLoading.set(false)),
            )
            .subscribe({
                next: squad => {
                    if (squad === null) {
                        this.squadError.set('Aucun club associé à ce compte.');
                        return;
                    }

                    this.squadPlayers.set(squad);
                    this.squadSize.set(squad.length);
                },
                error: () => {
                    this.squadError.set('Impossible de charger ton effectif.');
                },
            });
    }

    toggleCard(playerId: number): void {
        const pack = this.opening();

        if (
            !this.reviewing() ||
            !pack ||
            pack.confirmed ||
            this.confirming() ||
            !pack.cards.some(card => card.id === playerId)
        ) {
            return;
        }

        this.selectedIds.update(ids =>
            ids.includes(playerId)
                ? ids.filter(id => id !== playerId)
                : [...ids, playerId],
        );
    }

    startReplacements(): void {
        const pack = this.opening();

        if (
            !pack ||
            pack.confirmed ||
            !this.reviewing() ||
            this.confirming() ||
            this.squadLoading() ||
            this.squadError() ||
            (this.replacementsNeeded() ?? 0) === 0
        ) {
            return;
        }

        this.departureIds.set([]);
        this.confirmationError.set('');
        this.choosingReplacements.set(true);
        this.focusStage();
    }

    backToReview(): void {
        if (this.confirming()) return;

        this.departureIds.set([]);
        this.confirmationError.set('');
        this.choosingReplacements.set(false);
        this.focusStage();
    }

    toggleDeparture(playerId: number): void {
        const required = this.replacementsNeeded();

        if (
            !this.choosingReplacements() ||
            this.confirming() ||
            required === null ||
            !this.squadPlayers().some(player => player.id === playerId)
        ) {
            return;
        }

        this.departureIds.update(ids => {
            if (ids.includes(playerId)) {
                return ids.filter(id => id !== playerId);
            }

            return ids.length < required ? [...ids, playerId] : ids;
        });
    }

    confirmRecruitment(): void {
        const pack = this.opening();
        const required = this.replacementsNeeded();
        const departures = this.choosingReplacements() ? this.departureIds() : [];

        if (
            !pack ||
            pack.confirmed ||
            !this.reviewing() ||
            this.confirming() ||
            this.squadLoading() ||
            this.squadError() ||
            required === null ||
            departures.length !== required
        ) {
            return;
        }

        this.confirming.set(true);
        this.confirmationError.set('');

        this.packApi.confirmPack(pack.packNumber, this.selectedIds(), departures)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.confirming.set(false)),
            )
            .subscribe({
                next: result => {
                    this.confirmation.set(result);
                    this.squadSize.set(result.finalSquadSize);
                    this.opening.set({ ...pack, confirmed: true });
                    this.choosingReplacements.set(false);
                    this.focusStage();
                    this.departureIds.set([]);
                },
                error: error => {
                    this.confirmationError.set(error.status === 409
                        ? 'Le pack ou ton effectif a changé. Reviens au bilan, puis retourne aux packs pour le rouvrir.'
                        : 'Impossible de confirmer tes choix. Réessaie.');
                },
            });
    }

    returnToPacks(): void {
        if (this.confirming()) return;

        this.confirmation.set(null);
        this.confirmationError.set('');
        this.reviewing.set(false);
        this.selectedIds.set([]);
        this.opening.set(null);
        this.focusStage();
        this.refreshAvailability();
    }

    private focusStage(): void {
        afterNextRender(() => {
            const title = this.stageTitle()?.nativeElement;
            title?.focus({ preventScroll: true });
            title?.scrollIntoView?.({ block: 'nearest', behavior: 'instant' });
        }, { injector: this.injector });
    }

    private revealPack(request: Observable<PackOpening>): void {
        this.packActionPending.set(true);
        this.packActionError.set('');

        request.pipe(
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.packActionPending.set(false)),
        ).subscribe({
            next: pack => {
                this.finishedRevealId.set(null);
                this.cardIndex.set(0);
                this.opening.set(pack);
                this.focusStage();
            },
            error: () => {
                this.packActionError.set('Impossible de charger les cartes du pack. Réessaie.');
            },
        });
    }
}
