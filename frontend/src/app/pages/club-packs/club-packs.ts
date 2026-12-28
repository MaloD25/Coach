import { uncertainWrite } from '../../core/uncertain-write';
import {
    afterNextRender, Component, computed, DestroyRef, effect, ElementRef,
    inject, Injector, OnInit, signal, viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, forkJoin, interval, map, Observable, switchMap, timer } from 'rxjs';

import { ClubApi, type ClubResponse, type SquadPlayerResponse } from '../../core/club/club-api';
import { PackApi, PackAvailability, PackConfirmation, PackOpening } from '../../core/pack/pack-api';
import { ProfileSettings } from '../../core/profile/profile-settings';
import { PlayerCard, type PlayerCardData } from '../../shared/components/player-card/player-card';
import { PlayerCardDialog } from '../../shared/components/player-card/player-card-dialog';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

@Component({
    selector: 'app-club-packs',
    host: {
        'data-coach-theme': 'master',
        '[class.reduced]': 'reducedMotion()',
        '(window:resize)': 'cancelFlights()',
    },
    imports: [PrivateNavbar, PlayerCard, PlayerCardDialog],
    templateUrl: './club-packs.html',
    styleUrl: './club-packs.css',
})
export class ClubPacks implements OnInit {
    // Illustration uniquement. Les résultats d’ouverture viennent de PackApi.
    protected readonly decoration: readonly PlayerCardData[] = [
        { name: 'Leny Yoro', overallRating: 75, position: 'DC', cardTier: 'ROOKIE', clubLogoId: 33 },
        { name: 'Nico Williams', overallRating: 83, position: 'AG', cardTier: 'TITULAIRE', clubLogoId: 531 },
        { name: 'Jude Bellingham', overallRating: 91, position: 'MOC', cardTier: 'STAR', clubLogoId: 541 },
    ];

    private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
    private readonly flights = new Set<Animation>();
    private readonly injector = inject(Injector);
    private readonly stageTitle = viewChild<ElementRef<HTMLElement>>('stageTitle');
    private readonly packApi = inject(PackApi);
    private readonly settings = inject(ProfileSettings);
    private readonly clubApi = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly now = signal(Date.now());
    protected readonly club = signal<ClubResponse | null>(null);
    private readonly finishedRevealId = signal<number | null>(null);
    protected readonly reducedMotion = this.settings.reducedMotion;
    protected readonly verifying = signal(false);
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

    readonly checkRequired = signal(false);
    readonly checkingPack = signal(false);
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

        return !!card && !this.reducedMotion() && this.finishedRevealId() !== card.id;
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

    constructor() {
        effect(onCleanup => {
            if (!this.reducedMotion()) onCleanup(() => this.cancelFlights());
        });
    }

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
                    !this.opening() && !this.packActionPending() &&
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

        if (!status?.available || this.errorMessage() || this.loading() || this.packActionPending() || this.opening()) {
            return;
        }

        const request = this.packApi.openPack(status.packNumber);
        if (this.reducedMotion()) {
            this.revealPack(request);
            return;
        }

        // Même séquence que les animations lift et tear, en parallèle de la requête.
        const openingDuration = 140 + 230 + 180 + 320;
        this.animatingPack.set(true);

        this.revealPack(
            forkJoin([request, timer(openingDuration)]).pipe(
                map(([pack]) => pack),
                finalize(() => this.animatingPack.set(false)),
            ),
        );
    }

    reviewLastPack(): void {
        const status = this.availability();

        if (
            !status || this.errorMessage() ||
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
            // Le retournement désactive temporairement le bouton qui avait le focus.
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
            this.checkRequired() || pack.confirmed ||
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
            this.checkRequired() || pack.confirmed ||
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

    protected verifyDepartures(visible: boolean): void {
        if (this.confirming() || !this.choosingReplacements()) return;
        this.verifying.set(visible);
        this.confirmationError.set('');
        this.focusStage();
    }

    confirmRecruitment(): void {
        const pack = this.opening();
        const required = this.replacementsNeeded();
        const departures = this.choosingReplacements() ? this.departureIds() : [];

        if (
            !pack ||
            this.checkRequired() || pack.confirmed ||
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
                    this.verifying.set(false);
                    this.confirmation.set(result);
                    this.squadSize.set(result.finalSquadSize);
                    this.opening.set({ ...pack, confirmed: true });
                    this.choosingReplacements.set(false);
                    this.focusStage();
                    this.departureIds.set([]);
                    if (result.recruitIds.length && !this.reducedMotion()) {
                        afterNextRender(() => this.flyRecruits(result), { injector: this.injector });
                    }
                },
                error: error => {
                    if (uncertainWrite(error)) {
                        this.checkRequired.set(true);
                        this.verifying.set(false);
                        this.choosingReplacements.set(false);
                        this.departureIds.set([]);
                        this.recheckPack();
                        this.focusStage();
                        return;
                    }
                    this.confirmationError.set(error.status === 409
                        ? 'Le pack ou ton effectif a changé. Reviens au bilan, puis retourne aux packs pour le rouvrir.'
                        : 'Impossible de confirmer tes choix. Réessaie.');
                },
            });
    }

    recheckPack(): void {
        const number = this.opening()?.packNumber;
        if (!number || !this.checkRequired() || this.checkingPack()) return;

        this.checkingPack.set(true);
        this.confirmationError.set('Vérification du recrutement…');
        this.packApi.getOpening(number).pipe(
            switchMap(pack => {
                if (pack?.packNumber !== number || typeof pack.confirmed !== 'boolean') {
                    throw new Error('Pack indisponible');
                }
                return this.clubApi.getMySquad().pipe(map(squad => ({ pack, squad })));
            }),
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.checkingPack.set(false)),
        ).subscribe({
            next: ({ pack, squad }) => {
                if (!squad) {
                    this.confirmationError.set('Effectif indisponible. Vérifie le recrutement.');
                    return;
                }
                this.opening.set(pack);
                this.squadPlayers.set(squad);
                this.squadSize.set(squad.length);
                this.selectedIds.update(ids => pack.confirmed ? [] : ids.filter(id => pack.cards.some(c => c.id === id)));
                this.checkRequired.set(false);
                this.confirmationError.set(pack.confirmed ? '' : 'Pack non confirmé. Vérifie tes choix.');
            },
            error: () => this.confirmationError.set('Résultat inconnu. Vérifie le recrutement.'),
        });
    }

    returnToPacks(): void {
        if (this.confirming() || this.checkingPack()) return;
        this.checkRequired.set(false);

        this.cancelFlights();
        this.confirmation.set(null);
        this.confirmationError.set('');
        this.reviewing.set(false);
        this.selectedIds.set([]);
        this.opening.set(null);
        this.focusStage();
        this.refreshAvailability();
    }

    private flyRecruits(result: PackConfirmation): void {
        if (this.destroyRef.destroyed || this.confirmation() !== result || this.reducedMotion()) return;
        const page = this.host.nativeElement;
        const tab = page.querySelector<HTMLElement>('app-private-navbar a[href$="/club/squad"]');
        if (!tab?.animate) return;

        const target = tab.getBoundingClientRect();
        const cards = page.querySelectorAll<HTMLElement>('.recruited app-player-card');
        cards.forEach((card, index) => {
            const start = card.getBoundingClientRect();
            const dx = target.left + target.width / 2 - start.left - start.width / 2;
            const dy = target.top + target.height / 2 - start.top - start.height / 2;
            const flight = card.animate([
                { transform: 'translate(0, 0) scale(1)', opacity: 1, zIndex: '21' },
                { transform: 'translateY(-10%) scale(1.04)', offset: 0.16 },
                { opacity: 1, offset: 0.8 },
                { transform: `translate(${dx}px, ${dy}px) scale(.05)`, opacity: 0, zIndex: '21' },
            ], { duration: 740, delay: index * 110, easing: 'cubic-bezier(.36,0,.32,1)' });
            this.flights.add(flight);
            flight.onfinish = () => {
                this.flights.delete(flight);
                if (this.reducedMotion()) return;
                const pulse = tab.animate([
                    { scale: '1' }, { scale: '1.07', filter: 'brightness(1.35)' }, { scale: '1' },
                ], { duration: 220, easing: 'ease-out' });
                this.flights.add(pulse);
                pulse.onfinish = () => this.flights.delete(pulse);
            };
        });
    }

    protected cancelFlights(): void {
        for (const animation of this.flights) {
            animation.onfinish = null;
            animation.cancel();
        }
        this.flights.clear();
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
