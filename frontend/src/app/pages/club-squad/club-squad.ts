import { NgTemplateOutlet } from '@angular/common';
import {
    Component,
    computed,
    DestroyRef,
    inject,
    OnInit,
    signal,
    InjectionToken,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, map, of, switchMap } from 'rxjs';

import { ClubApi, ClubResponse, LineupSlot, SquadPlayerResponse } from '../../core/club/club-api';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { loadKitImage, renderClassicKit } from '../../shared/kit/kit-renderer';

const FORMATION = [
    ['AG', 'BU', 'AD'],
    ['MC', 'MDC', 'MOC'],
    ['DG', 'DC', 'DC', 'DD'],
    ['G'],
] as const;

const CLUB_LOGOS: Readonly<Record<string, string>> = {
    lion: '/images/club-creation/logos/logo-01-lion.png',
    montagne: '/images/club-creation/logos/logo-02-montagne.png',
    tour: '/images/club-creation/logos/logo-03-tour.png',
};

const TIER_LABELS: Readonly<Record<SquadPlayerResponse['cardTier'], string>> = {
    TKT: 'TKT',
    ROOKIE: 'Rookie',
    TITULAIRE: 'Titulaire',
    STAR: 'Star',
    GOAT: 'Goat',
};

export const CLUB_SQUAD_KIT_IMAGE_LOADER = new InjectionToken<typeof loadKitImage>(
    'ClubSquad kit image loader',
    { providedIn: 'root', factory: () => loadKitImage },
);

@Component({
    selector: 'app-club-squad',
    imports: [PrivateNavbar, NgTemplateOutlet, PlayerCard],
    templateUrl: './club-squad.html',
    styleUrl: './club-squad.css',
})
export class ClubSquad implements OnInit {
    private readonly clubApi = inject(ClubApi);
    private readonly destroyRef = inject(DestroyRef);
    private readonly selectedId = signal<number | null>(null);
    private readonly loadKitImage = inject(CLUB_SQUAD_KIT_IMAGE_LOADER);
    readonly players = signal<SquadPlayerResponse[] | null>(null);
    readonly loading = signal(true);
    readonly errorMessage = signal('');
    readonly club = signal<ClubResponse | null>(null);
    readonly homeKitImage = signal<string | null>(null);
    readonly lineup = signal<LineupSlot[]>([]);
    readonly saving = signal(false);
    readonly pendingSubstituteId = signal<number | null>(null);
    readonly lineupMessage = signal('');
    readonly lineupError = signal('');
    readonly clubLogoUrl = computed(() => {
        const logoId = this.club()?.logoId;
        return logoId ? CLUB_LOGOS[logoId] ?? null : null;
    });

    readonly pitch = computed(() => {
        const playersById = new Map(
            (this.players() ?? []).map(player => [player.id, player])
        );

        const playersBySlot = new Map(
            this.lineup().map(slot => [slot.slotIndex, slot.playerId])
        );

        let slotIndex = 0;

        return FORMATION.map(line =>
            line.map(position => {
                const playerId = playersBySlot.get(slotIndex++);

                return {
                    position,
                    player: playerId === undefined
                        ? null
                        : playersById.get(playerId) ?? null,
                };
            })
        );
    });

    readonly starters = computed(() =>
        this.pitch().flatMap(line =>
            line.flatMap(slot => slot.player ? [slot.player] : []),
        ),
    );

    readonly substitutes = computed(() => {
        const starterIds = new Set(this.starters().map(player => player.id));
        return (this.players() ?? []).filter(player => !starterIds.has(player.id));
    });

    readonly selectedPlayer = computed<SquadPlayerResponse | null>(() =>
        this.players()?.find(player => player.id === this.selectedId())
        ?? this.starters().at(0)
        ?? this.players()?.at(0)
        ?? null,
    );

    ngOnInit(): void {
        this.clubApi.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => {
                    this.club.set(club);

                    if (club?.homeKitId === 'classique') {
                        void this.prepareHomeKit(club);
                    }
                },
                error: () => this.club.set(null),
            });

        this.clubApi.getMySquad()
            .pipe(
                switchMap(players => {
                    if (!players?.length) {
                        return of({
                            players,
                            slots: [] as LineupSlot[],
                        });
                    }

                    return this.clubApi.getMyLineup().pipe(
                        map(slots => ({ players, slots }))
                    );
                }),
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.loading.set(false)),
            )
            .subscribe({
                next: ({ players, slots }) => {
                    this.players.set(players);
                    this.lineup.set(slots);
                },
                error: () => {
                    this.errorMessage.set(
                        'Impossible de charger ton effectif ou ta composition.'
                    );
                },
            });
    }

    selectPlayer(id: number): void {
        this.selectedId.set(id);
    }


    isStarter(playerId: number): boolean {
        return this.lineup().some(slot => slot.playerId === playerId);
    }

    startTitularization(): void {
        const selected = this.selectedPlayer();

        if (!selected || this.isStarter(selected.id) || this.saving()) {
            return;
        }

        if (this.pendingSubstituteId() === selected.id) {
            this.pendingSubstituteId.set(null);
            this.lineupMessage.set('');
            return;
        }

        this.pendingSubstituteId.set(selected.id);
        this.lineupError.set('');
        this.lineupMessage.set(
            'Clique sur le titulaire à remplacer sur le terrain.'
        );
    }

    selectPitchPlayer(playerId: number): void {
        const substituteId = this.pendingSubstituteId();

        if (substituteId === null) {
            this.selectPlayer(playerId);
            return;
        }

        if (this.saving()) {
            return;
        }

        const squad = this.players() ?? [];

        const incoming = squad.find(player => player.id === substituteId);
        const outgoing = squad.find(player => player.id === playerId);

        const targetSlot = this.lineup().find(
            slot => slot.playerId === playerId
        );

        if (!incoming || !outgoing || !targetSlot) {
            this.lineupError.set('Changement impossible : joueur introuvable.');
            return;
        }

        // Un gardien ne peut remplacer qu'un autre gardien.
        if ((incoming.position === 'G') !== (outgoing.position === 'G')) {
            this.lineupError.set(
                'Un gardien ne peut être échangé qu’avec un autre gardien.'
            );
            return;
        }

        const updated = this.lineup().map(slot =>
            slot.slotIndex === targetSlot.slotIndex
                ? { ...slot, playerId: substituteId }
                : slot
        );

        this.saving.set(true);
        this.lineupError.set('');
        this.lineupMessage.set('Enregistrement de la composition…');

        this.clubApi.saveMyLineup(updated)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.saving.set(false)),
            )
            .subscribe({
                next: () => {
                    this.lineup.set(updated);
                    this.selectedId.set(substituteId);
                    this.pendingSubstituteId.set(null);
                    this.lineupMessage.set('Composition enregistrée.');
                },
                error: () => {
                    this.lineupError.set(
                        'Impossible d’enregistrer le changement. Réessaie.'
                    );
                    this.lineupMessage.set('');
                },
            });
    }


    getTierLabel(tier: SquadPlayerResponse['cardTier']): string {
        return TIER_LABELS[tier];
    }

    private async prepareHomeKit(club: ClubResponse): Promise<void> {
        const base = '/images/club-creation/maillots/classique/';
        const logoUrl = this.clubLogoUrl();

        try {
            const [primaryMask, secondaryMask, detailsMask, shadingOverlay, logo] =
                await Promise.all([
                    this.loadKitImage(base + 'mask-primary.png'),
                    this.loadKitImage(base + 'mask-secondary.png'),
                    this.loadKitImage(base + 'mask-details.png'),
                    this.loadKitImage(base + 'shading-overlay.png'),
                    logoUrl ? loadKitImage(logoUrl).catch(() => null) : Promise.resolve(null),
                ]);

            if (this.destroyRef.destroyed) return;

            const canvas = document.createElement('canvas');
            renderClassicKit(
                canvas,
                { primaryMask, secondaryMask, detailsMask, shadingOverlay },
                {
                    primary: club.primaryColor,
                    secondary: club.secondaryColor,
                    details: club.detailColor,
                },
                logo,
            );

            this.homeKitImage.set(this.createKitThumbnail(canvas));
        } catch {
            // Si les images ne chargent pas, le maillot de secours reste visible.
            if (!this.destroyRef.destroyed) {
                this.homeKitImage.set(null);
            }
        }
    }

    private createKitThumbnail(canvas: HTMLCanvasElement): string | null {
        const source = canvas.getContext('2d');
        if (!source) return null;

        const { width, height } = canvas;
        const pixels = source.getImageData(0, 0, width, height).data;

        let left = width;
        let top = height;
        let right = -1;
        let bottom = -1;

        // Repérer les limites du maillot pour retirer les marges transparentes.
        for (let y = 0; y < height; y++) {
            for (let x = 0; x < width; x++) {
                if (pixels[(y * width + x) * 4 + 3] <= 8) continue;

                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
                bottom = Math.max(bottom, y);
            }
        }

        if (right < left || bottom < top) return null;

        const contentWidth = right - left + 1;
        const contentHeight = bottom - top + 1;
        const size = 128;
        const padding = 3;
        const scale = (size - padding * 2) / Math.max(contentWidth, contentHeight);
        const drawWidth = contentWidth * scale;
        const drawHeight = contentHeight * scale;

        const thumbnail = document.createElement('canvas');
        thumbnail.width = size;
        thumbnail.height = size;

        const context = thumbnail.getContext('2d');
        if (!context) return null;

        context.drawImage(
            canvas,
            left, top, contentWidth, contentHeight,
            (size - drawWidth) / 2, (size - drawHeight) / 2, drawWidth, drawHeight,
        );

        return thumbnail.toDataURL('image/png');
    }
}