import { uncertainWrite } from '../../core/uncertain-write';
import { NgTemplateOutlet } from '@angular/common';
import {
    Component,
    computed,
    DestroyRef,
    ElementRef,
    inject,
    OnInit,
    signal,
    viewChild,
    InjectionToken,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, forkJoin, map, of, switchMap, tap } from 'rxjs';
import {
    ClubApi,
    ClubResponse,
    ClubMatchConfiguration,
    FormationCode,
    TacticCode,
    LineupSlot,
    SquadPlayerResponse,
} from '../../core/club/club-api';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import type { ClubKitCollection } from '../../core/club/club-kits';
import { CurrentClub } from '../../core/club/current-club';
import { PlayerCard } from '../../shared/components/player-card/player-card';
import { PlayerCardDialog } from '../../shared/components/player-card/player-card-dialog';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';
import { loadClubLogoImage } from '../../shared/kit/club-logo-renderer';
import { previewPalette } from '../../shared/kit/club-palette';
import { isKitStyle, loadKitImage, renderClassicKit } from '../../shared/kit/kit-renderer';
import { FORMATION_LAYOUTS } from './formation-layouts';
import { TACTIC_OPTIONS } from './tactic-options';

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
    host: { 'data-coach-theme': 'master' },
    imports: [PrivateNavbar, NgTemplateOutlet, PlayerCard, PlayerCardDialog, KitPreview],
    templateUrl: './club-squad.html',
    styleUrl: './club-squad.css',
})
export class ClubSquad implements OnInit {
    private readonly clubApi = inject(ClubApi);
    private readonly currentClub = inject(CurrentClub);
    private readonly destroyRef = inject(DestroyRef);
    protected readonly selectedId = signal<number | null>(null);
    private readonly narrowScreen = globalThis.matchMedia?.('(max-width: 760px)');
    protected readonly stacked = signal(this.narrowScreen?.matches ?? false);
    private readonly pitchElement = viewChild<ElementRef<HTMLElement>>('pitchElement');
    private readonly loadKitImage = inject(CLUB_SQUAD_KIT_IMAGE_LOADER);
    readonly players = signal<SquadPlayerResponse[] | null>(null);
    readonly loading = signal(true);
    readonly errorMessage = signal('');
    readonly club = signal<ClubResponse | null>(null);
    readonly homeKitImage = signal<string | null>(null);
    private kitRenderVersion = 0;
    readonly kitCollection = signal<ClubKitCollection | null>(null);
    readonly selectedKitId = signal<string | null>(null);
    readonly activatingKit = signal(false);
    readonly kitError = signal('');
    readonly lineup = signal<LineupSlot[]>([]);
    readonly matchConfiguration = signal<ClubMatchConfiguration | null>(null);

    readonly formation = computed(() => {
        const code = this.matchConfiguration()?.formationCode ?? 'F433';
        return FORMATION_LAYOUTS[code];
    });
    readonly saving = signal(false);
    readonly playerToRemove = signal<SquadPlayerResponse | null>(null);
    readonly removingPlayer = signal(false);
    readonly removalError = signal('');
    readonly pendingPlayerId = signal<number | null>(null);
    readonly lineupMessage = signal('');
    readonly lineupError = signal('');
    readonly draggedPlayerId = signal<number | null>(null);
    readonly pitch = computed(() => {
        const playersById = new Map(
            (this.players() ?? []).map(player => [player.id, player])
        );

        const playersBySlot = new Map(
            this.lineup().map(slot => [slot.slotIndex, slot.playerId])
        );

        let slotIndex = 0;

        return this.formation().lines.map(line => line.map(position => {
            const index = slotIndex++;
            const playerId = playersBySlot.get(index);

            return {
                index,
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

    readonly activeTab = signal<'squad' | 'formation' | 'tactics'>('squad');
    readonly savingConfiguration = signal(false);
    readonly configurationError = signal('');
    readonly tacticOptions = [
        ...TACTIC_OPTIONS.filter(option => option.code === 'BALANCED'),
        ...TACTIC_OPTIONS.filter(option => option.code !== 'BALANCED'),
    ];
    readonly activeTactic = computed(() =>
        this.tacticOptions.find(option => option.code === this.matchConfiguration()?.tacticCode)
    );
    readonly formationOptions = (
        Object.keys(FORMATION_LAYOUTS) as FormationCode[]
    ).map(code => ({
        code,
        label: FORMATION_LAYOUTS[code].label,
        lines: FORMATION_LAYOUTS[code].lines,
    }));

    ngOnInit(): void {
        const resize = (event: MediaQueryListEvent) => this.stacked.set(event.matches);
        this.narrowScreen?.addEventListener('change', resize);
        this.destroyRef.onDestroy(() => this.narrowScreen?.removeEventListener('change', resize));

        this.clubApi.getMyClub()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: club => {
                    this.club.set(club);

                    if (club) {
                        void this.prepareHomeKit(club);
                        this.loadKits();
                    }
                },
                error: () => this.club.set(null),
            });

        this.loadSquad();
    }

    private writeBlocked(): boolean {
        return this.loading() || !!this.errorMessage() || this.saving()
            || this.savingConfiguration() || this.removingPlayer();
    }

    loadSquad(): void {
        this.loading.set(true);
        this.errorMessage.set('');
        this.clubApi.getMySquad()
            .pipe(

                switchMap(players => {

                    if (!players?.length) {
                        return of({
                            players,
                            slots: [] as LineupSlot[],
                            configuration: null as ClubMatchConfiguration | null,
                        });
                    }

                    return forkJoin({
                        slots: this.clubApi.getMyLineup(),
                        configuration: this.clubApi.getMyMatchConfiguration(),
                    }).pipe(
                        map(({ slots, configuration }) => ({
                            players,
                            slots,
                            configuration,
                        }))
                    );
                }),

                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.loading.set(false)),
            )
            .subscribe({
                next: ({ players, slots, configuration }) => {
                    if (slots.some(slot => slot.playerId === this.pendingPlayerId()
                        && !this.lineup().some(old => old.slotIndex === slot.slotIndex && old.playerId === slot.playerId))) {
                        this.cancelMove();
                    }
                    this.players.set(players);
                    this.lineup.set(slots);
                    this.matchConfiguration.set(configuration);
                },
                error: () => {
                    this.errorMessage.set(
                        'Impossible de charger ton effectif ou ta composition.'
                    );
                },
            });
    }


    selectFormation(code: FormationCode): void {

        const current = this.matchConfiguration();

        if (!current
            || this.writeBlocked()
            || current.formationCode === code) {
            return;
        }

        this.configurationError.set('');
        this.savingConfiguration.set(true);

        const updated: ClubMatchConfiguration = {
            ...current,
            formationCode: code,
        };

        this.clubApi.saveMyMatchConfiguration(updated)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.savingConfiguration.set(false)),
            )
            .subscribe({
                next: saved => {
                    // Le terrain change uniquement après
                    // confirmation de la sauvegarde.
                    this.matchConfiguration.set(saved);
                },
                error: error => {
                    if (uncertainWrite(error)) {
                        this.configurationError.set('Réponse perdue. Vérifie la configuration rechargée.');
                        this.loadSquad();
                        return;
                    }
                    this.configurationError.set(
                        'Impossible de sauvegarder la formation. Réessaie.'
                    );
                },
            });
    }

    selectTactic(code: TacticCode): void {

        const current = this.matchConfiguration();

        if (!current
            || this.writeBlocked()
            || current.tacticCode === code) {
            return;
        }

        this.configurationError.set('');
        this.savingConfiguration.set(true);

        const updated: ClubMatchConfiguration = {
            ...current,
            tacticCode: code,
        };

        this.clubApi.saveMyMatchConfiguration(updated)
            .pipe(
                takeUntilDestroyed(this.destroyRef),
                finalize(() => this.savingConfiguration.set(false)),
            )
            .subscribe({
                next: saved => {
                    this.matchConfiguration.set(saved);
                },
                error: error => {
                    if (uncertainWrite(error)) {
                        this.configurationError.set('Réponse perdue. Vérifie la configuration rechargée.');
                        this.loadSquad();
                        return;
                    }
                    this.configurationError.set(
                        'Impossible de sauvegarder la tactique. Réessaie.'
                    );
                },
            });
    }


    selectPlayer(id: number): void {
        if (this.saving()) return;
        this.cancelMove();
        this.selectedId.set(id);
    }

    selectRosterPlayer(id: number, event: MouseEvent): void {
        if (this.saving()) return;
        this.selectPlayer(id);
        if (this.stacked() || ('pointerType' in event && event.pointerType === 'touch')) {
            this.startMove();
        }
    }

    cancelMove(): void {
        if (this.saving()) return;
        this.draggedPlayerId.set(null);
        this.pendingPlayerId.set(null);
        this.lineupMessage.set('');
        this.lineupError.set('');
    }

    selectTab(tab: 'squad' | 'formation' | 'tactics'): void {
        this.cancelMove();
        this.activeTab.set(tab);
    }

    openRemovalConfirmation(
        player: SquadPlayerResponse,
        dialog: HTMLDialogElement
    ): void {
        if (this.saving() || this.savingConfiguration() || this.removingPlayer()) {
            return;
        }

        this.playerToRemove.set(player);
        this.removalError.set('');
        dialog.showModal();
    }

    confirmPlayerRemoval(dialog: HTMLDialogElement): void {
        const player = this.playerToRemove();

        if (!player || this.writeBlocked()) {
            return;
        }

        this.removingPlayer.set(true);
        this.removalError.set('');
        this.lineupError.set('');

        let removedOnServer = false;

        this.clubApi.removePlayer(player.id)
            .pipe(
                tap(() => {
                    removedOnServer = true;
                }),

                // Recharger l'effectif et le onze après suppression.
                switchMap(() => forkJoin({
                    players: this.clubApi.getMySquad(),
                    lineup: this.clubApi.getMyLineup(),
                })),

                takeUntilDestroyed(this.destroyRef),

                finalize(() => this.removingPlayer.set(false)),
            )
            .subscribe({
                next: ({ players, lineup }) => {
                    this.players.set(players ?? []);
                    this.lineup.set(lineup);

                    // Réinitialiser la sélection.
                    this.selectedId.set(null);
                    this.pendingPlayerId.set(null);
                    this.draggedPlayerId.set(null);

                    this.lineupMessage.set(
                        `${player.name} a été retiré de ton effectif.`
                    );

                    dialog.close();
                },

                error: error => {
                    if (!removedOnServer && uncertainWrite(error)) {
                        dialog.close();
                        this.selectedId.set(null);
                        this.lineupError.set('Retrait incertain. Vérifie l’effectif rechargé.');
                        this.loadSquad();
                    } else if (removedOnServer) {
                        dialog.close();
                        this.selectedId.set(null);
                        this.errorMessage.set('Le joueur a été retiré, mais le rechargement a échoué.');
                    } else {
                        // Le backend a refusé la suppression.
                        this.removalError.set(
                            'Impossible de retirer ce joueur. Vérifie que ton club conserve assez de joueurs et de gardiens.'
                        );
                    }
                },
            });
    }

    onRemovalDialogClosed(): void {
        this.playerToRemove.set(null);
        this.removalError.set('');
    }


    isStarter(playerId: number): boolean {
        return this.lineup().some(slot => slot.playerId === playerId);
    }

    startMove(): void {
        const selected = this.selectedPlayer();

        if (!selected || this.saving() || this.savingConfiguration()) {
            return;
        }

        if (this.pendingPlayerId() === selected.id) {
            this.cancelMove();
            return;
        }

        this.pendingPlayerId.set(selected.id);
        this.lineupError.set('');
        const prompt = this.isStarter(selected.id)
            ? 'Choisis un autre titulaire pour échanger leurs postes.'
            : 'Clique sur le titulaire à remplacer sur le terrain.';
        this.lineupMessage.set(this.lineup().length === 10 ? 'Choisis le poste vacant.' : prompt);
        const pitch = this.pitchElement()?.nativeElement;
        pitch?.focus({ preventScroll: true });
        pitch?.scrollIntoView?.({ block: 'center', behavior: 'instant' });
    }


    selectPitchPlayer(playerId: number): void {
        if (this.saving()) return;
        const sourceId = this.pendingPlayerId();
        if (sourceId === null || sourceId === playerId) {
            this.activeTab.set('squad');
            this.selectPlayer(playerId);
            return;
        }
        this.swapPlayers(sourceId, playerId);
    }

    fillVacancy(index: number): void {
        const id = this.pendingPlayerId();
        if (id !== null && this.selectedPlayer()?.id === id) this.completeLineup(index, id);
    }

    allowVacancyDrop(event: DragEvent, index: number): void {
        const id = this.draggedPlayerId();
        if (id !== null && this.canFill(index, id)) event.preventDefault();
    }

    dropOnVacancy(event: DragEvent, index: number): void {
        const id = this.draggedPlayerId();
        if (id === null) return;
        event.preventDefault();
        this.draggedPlayerId.set(null);
        this.completeLineup(index, id);
    }

    private canFill(index: number, id: number): boolean {
        const player = this.players()?.find(candidate => candidate.id === id);
        return !!player && !this.saving() && index >= 0 && index <= 10
            && !this.isStarter(id) && this.lineup().length === 10
            && !this.lineup().some(slot => slot.slotIndex === index) && this.canOccupy(player, index);
    }

    private completeLineup(index: number, id: number): void {
        if (!this.canFill(index, id)) {
            this.lineupError.set('Ce poste doit être complété par un remplaçant compatible.');
            return;
        }
        this.saveLineup([...this.lineup(), { slotIndex: index, playerId: id }], id);
    }

    // -------------------------------------------------------
    // GLISSER-DÉPOSER
    // -------------------------------------------------------

    onPlayerDragStart(event: DragEvent, playerId: number): void {
        if (this.saving()) {
            event.preventDefault();
            return;
        }

        this.cancelMove();
        this.draggedPlayerId.set(playerId);

        // Nécessaire pour activer le drag-and-drop natif.
        if (event.dataTransfer) {
            event.dataTransfer.setData('text/plain', String(playerId));
            event.dataTransfer.effectAllowed = 'move';
        }
    }

    onPlayerDragOver(event: DragEvent, targetId: number): void {
        const sourceId = this.draggedPlayerId();

        if (sourceId === null || !this.canSwap(sourceId, targetId)) {
            return;
        }

        // Autoriser le dépôt uniquement sur une cible valide.
        event.preventDefault();

        if (event.dataTransfer) {
            event.dataTransfer.dropEffect = 'move';
        }
    }

    onPlayerDrop(event: DragEvent, targetId: number): void {
        const sourceId = this.draggedPlayerId();

        if (sourceId === null || !this.canSwap(sourceId, targetId)) {
            return;
        }

        event.preventDefault();
        this.draggedPlayerId.set(null);

        this.swapPlayers(sourceId, targetId);
    }

    onPlayerDragEnd(): void {
        this.draggedPlayerId.set(null);
    }

    canDropOn(targetId: number): boolean {
        const sourceId = this.draggedPlayerId();

        return sourceId !== null && this.canSwap(sourceId, targetId);
    }

    canMoveTo(targetId: number): boolean {
        const sourceId = this.pendingPlayerId();
        return sourceId !== null && this.canSwap(sourceId, targetId);
    }

    // -------------------------------------------------------
    // VALIDATION DE L'ÉCHANGE
    // -------------------------------------------------------

    private canSwap(sourceId: number, targetId: number): boolean {
        if (this.saving() || this.lineup().length !== 11 || sourceId === targetId) {
            return false;
        }

        const players = this.players() ?? [];
        const source = players.find(player => player.id === sourceId);
        const target = players.find(player => player.id === targetId);

        if (!source || !target) {
            return false;
        }

        const sourceSlot = this.lineup().find(
            slot => slot.playerId === sourceId
        );

        const targetSlot = this.lineup().find(
            slot => slot.playerId === targetId
        );

        // Aucun intérêt à échanger deux remplaçants.
        if (!sourceSlot && !targetSlot) {
            return false;
        }

        return (!targetSlot || this.canOccupy(source, targetSlot.slotIndex))
            && (!sourceSlot || this.canOccupy(target, sourceSlot.slotIndex));
    }

    private canOccupy(player: SquadPlayerResponse, index: number): boolean {
        return (index === 10) === (player.position === 'G');
    }

    // -------------------------------------------------------
    // SAUVEGARDE : COMMUNE AU CLIC ET AU GLISSER-DÉPOSER
    // -------------------------------------------------------

    private swapPlayers(sourceId: number, targetId: number): void {
        if (!this.canSwap(sourceId, targetId)) {
            this.lineupError.set(
                'Échange impossible : vérifie les postes des joueurs.'
            );
            return;
        }

        const sourceSlot = this.lineup().find(
            slot => slot.playerId === sourceId
        );

        const targetSlot = this.lineup().find(
            slot => slot.playerId === targetId
        );

        // Construire le nouveau onze sans modifier l'ancien.
        const updated = this.lineup().map(slot => {
            if (sourceSlot && slot.slotIndex === sourceSlot.slotIndex) {
                return { ...slot, playerId: targetId };
            }

            if (targetSlot && slot.slotIndex === targetSlot.slotIndex) {
                return { ...slot, playerId: sourceId };
            }

            return slot;
        });

        this.saveLineup(updated, targetSlot ? sourceId : targetId);
    }

    private saveLineup(updated: LineupSlot[], selectedId: number): void {
        if (this.writeBlocked()) return;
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
                    // Modifier le terrain uniquement après validation serveur.
                    this.lineup.set(updated);

                    this.selectedId.set(selectedId);
                    this.pendingPlayerId.set(null);
                    this.lineupMessage.set('Onze mis à jour.');
                    this.lineupError.set('');
                },
                error: error => {
                    if (uncertainWrite(error)) {
                        this.lineupMessage.set('');
                        this.lineupError.set('Impossible d’enregistrer le changement avec certitude. Vérifie le onze rechargé.');
                        this.loadSquad();
                        return;
                    }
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

    private loadKits(): void {
        this.clubApi.getMyKits().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: collection => this.kitCollection.set(collection),
            error: () => this.kitCollection.set(null),
        });
    }

    openKitDialog(dialog: HTMLDialogElement): void {
        const collection = this.kitCollection();
        if (!collection || collection.owned.length < 2 || dialog.open) return;
        this.selectedKitId.set(collection.activeModelId);
        this.kitError.set('');
        dialog.showModal();
    }

    confirmKit(dialog: HTMLDialogElement): void {
        const collection = this.kitCollection();
        const selected = this.selectedKitId();
        if (!collection || !selected || selected === collection.activeModelId || this.activatingKit() ||
            !collection.owned.some(kit => kit.modelId === selected)) return;

        this.activatingKit.set(true);
        this.kitError.set('');
        this.clubApi.activateKit(selected).pipe(
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.activatingKit.set(false)),
        ).subscribe({
            next: result => {
                this.kitCollection.set(result);
                const club = this.currentClub.club();
                if (club && club.id === this.club()?.id) {
                    this.club.set(club);
                    void this.prepareHomeKit(club);
                }
                dialog.close();
            },
            error: () => this.kitError.set('Impossible de confirmer le maillot actif. Réessayez.'),
        });
    }

    kitLabel(modelId: string): string {
        const names: Record<string, string> = { classique: 'Classique', rayures: 'Rayures', diagonale: 'Diagonale' };
        return names[modelId] ?? modelId;
    }

    private async prepareHomeKit(club: ClubResponse): Promise<void> {
        const version = ++this.kitRenderVersion;
        this.homeKitImage.set(null);
        if (!isKitStyle(club.homeKitId)) return;
        const base = `/images/club-creation/maillots/${club.homeKitId}/`;

        try {
            const [primaryMask, secondaryMask, detailsMask, shadingOverlay, logo] =
                await Promise.all([
                    this.loadKitImage(base + 'mask-primary.png'),
                    this.loadKitImage(base + 'mask-secondary.png'),
                    this.loadKitImage(base + 'mask-details.png'),
                    this.loadKitImage(base + 'shading-overlay.png'),
                    loadClubLogoImage(club.logoId, previewPalette(club.logoPalette)).catch(() => null),
                ]);

            if (this.destroyRef.destroyed || version !== this.kitRenderVersion) return;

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
            if (!this.destroyRef.destroyed && version === this.kitRenderVersion) {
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
