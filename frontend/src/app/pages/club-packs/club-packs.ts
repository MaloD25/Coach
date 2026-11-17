import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, interval, Observable } from 'rxjs';
import { PackApi, PackAvailability, PackOpening } from '../../core/pack/pack-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { PlayerCard } from '../../shared/components/player-card/player-card';

@Component({
    selector: 'app-club-packs',
    imports: [PrivateNavbar, PlayerCard],
    templateUrl: './club-packs.html',
    styleUrl: './club-packs.css',
})
export class ClubPacks implements OnInit {
    private readonly packApi = inject(PackApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly now = signal(Date.now());
    private recheckAfter = 0;

    readonly availability = signal<PackAvailability | null>(null);
    readonly loading = signal(false);
    readonly errorMessage = signal('');
    readonly cooldownSeconds = 20 * 60;
    readonly opening = signal<PackOpening | null>(null);
    readonly cardIndex = signal(0);
    readonly packActionPending = signal(false);
    readonly packActionError = signal('');

    readonly currentCard = computed(() =>
        this.opening()?.cards[this.cardIndex()] ?? null,
    );
    readonly secondsRemaining = computed(() => {
        const status = this.availability();

        if (!status || status.available || !status.nextAvailableAt) {
            return 0;
        }

        return Math.max(0, Math.ceil((Date.parse(status.nextAvailableAt) - this.now()) / 1000));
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

    ngOnInit(): void {
        this.refreshAvailability();

        interval(1000)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe(() => {
                const now = Date.now();
                this.now.set(now);

                if (
                    this.availability()?.available === false &&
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

        this.revealPack(this.packApi.openPack(status.packNumber));
    }

    reviewLastPack(): void {
        const status = this.availability();

        if (!status || status.packNumber <= 1 || this.loading() ||
            this.packActionPending() || this.opening()) {
            return;
        }

        this.revealPack(this.packApi.getOpening(status.packNumber - 1));
    }

    advanceReveal(): void {
        const pack = this.opening();
        if (!pack) return;

        if (this.cardIndex() + 1 < pack.cards.length) {
            this.cardIndex.update(index => index + 1);
            return;
        }

        this.opening.set(null);
        this.refreshAvailability();
    }

    private revealPack(request: Observable<PackOpening>): void {
        this.packActionPending.set(true);
        this.packActionError.set('');

        request.pipe(
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.packActionPending.set(false)),
        ).subscribe({
            next: pack => {
                this.cardIndex.set(0);
                this.opening.set(pack);
            },
            error: () => {
                this.packActionError.set('Impossible de charger les cartes du pack. Réessaie.');
            },
        });
    }
}