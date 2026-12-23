import {
  Component,
  DestroyRef,
  OnInit,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import {
  StadiumShop,
} from './stadium-shop/stadium-shop';

import {
  takeUntilDestroyed,
  toSignal,
} from '@angular/core/rxjs-interop';

import {
  ActivatedRoute,
  RouterLink,
} from '@angular/router';

import { HttpErrorResponse } from '@angular/common/http';
import { finalize, forkJoin, of } from 'rxjs';
import { isClubColor, previewPalette } from '../../shared/kit/club-palette';
import type { ClubKitCollection, KitOffer } from '../../core/club/club-kits';

import {
  ClubApi,
  type ClubResponse,
} from '../../core/club/club-api';

import {
  PrivateNavbar,
} from '../../shared/components/private-navbar/private-navbar';

import {
  KitPreview,
} from '../../shared/components/kit-preview/kit-preview';

import {
  type KitStyle,
  type KitPalette,
} from '../../shared/kit/kit-renderer';

@Component({
  selector: 'app-club-shop',
  imports: [
    RouterLink,
    PrivateNavbar,
    KitPreview,
    StadiumShop,
  ],
  templateUrl: './club-shop.html',
  host: { 'data-coach-theme': 'master' },
  styleUrls: ['../club-interior.css', './club-shop.css'],
})
export class ClubShop implements OnInit {

  private readonly clubApi = inject(ClubApi);

  private readonly destroyRef = inject(DestroyRef);

  private readonly route = inject(ActivatedRoute);

  readonly club = signal<ClubResponse | null>(null);

  readonly loading = signal(true);

  readonly errorMessage = signal('');
  private readonly fragment = toSignal(
    this.route.fragment,
    {
      initialValue: this.route.snapshot.fragment,
    },
  );

  readonly activeSection = computed(() =>
    this.fragment() === 'stades'
      ? 'stades'
      : 'maillots'
  );

  readonly kits = signal<readonly KitOffer[] | null>(null);
  readonly collection = signal<ClubKitCollection | null>(null);
  readonly kitsLoading = signal(false);
  readonly kitsError = signal('');
  readonly confirming = signal(false);
  readonly purchasing = signal(false);
  readonly activating = signal(false);
  readonly busy = computed(() => this.purchasing() || this.activating());
  readonly purchaseError = signal('');
  readonly purchaseMessage = signal('');
  private readonly formatter = new Intl.NumberFormat('fr-FR');
  private readonly selectedId = signal<KitStyle>('diagonale');
  private readonly basePalette = computed(() => previewPalette(this.club()));
  private readonly drafts = signal<Partial<Record<KitStyle, KitPalette>>>({});

  readonly selectedKit = computed(() =>
    this.kits()?.find(kit => kit.id === this.selectedId()) ?? this.kits()?.[0] ?? null);
  readonly selectedKitId = computed(() => this.selectedKit()?.id);
  readonly ownedKits = computed(() =>
    new Map(this.collection()?.owned.map(kit => [kit.modelId, kit.palette])));
  readonly gallery = computed(() => (this.kits() ?? []).map(kit => {
    const owned = this.ownedKits().get(kit.id);
    return {
      ...kit,
      colors: previewPalette(owned) ?? this.basePalette(),
      owned: !!owned,
      equipped: this.collection()?.activeModelId === kit.id,
    };
  }));
  readonly selectedOwned = computed(() => {
    const selected = this.selectedKitId();
    return selected !== undefined && this.ownedKits().has(selected);
  });
  readonly insufficientBalance = computed(() =>
    (this.collection()?.balance ?? 0) < (this.selectedKit()?.price ?? 0));
  readonly selectedActive = computed(() => this.collection()?.activeModelId === this.selectedKitId());
  readonly palette = computed(() => {
    const id = this.selectedKitId();
    if (!id) return undefined;
    const owned = this.ownedKits().get(id);
    return owned ? previewPalette(owned) : this.drafts()[id] ?? this.basePalette();
  });

  constructor() {
    effect(() => {
      if (this.activeSection() === 'maillots' && this.club()) {
        untracked(() => {
          if (!this.kitsLoading() && !this.busy()) {
            this.loadKits();
          }
        });
      } else {
        untracked(() => this.confirming.set(false));
      }
    });
  }

  ngOnInit(): void {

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
        },
        error: () => {
          this.errorMessage.set(
            'Impossible de charger la boutique.'
          );
        },
      });
  }

  selectKit(kitId: KitStyle): void {
    if (!this.busy() && this.kits()?.some(kit => kit.id === kitId)) {
      this.selectedId.set(kitId);
      this.confirming.set(false);
      this.purchaseError.set('');
      this.purchaseMessage.set('');
    }
  }

  updateColor(
    key: keyof KitPalette,
    event: Event,
  ): void {

    const id = this.selectedKitId();
    const palette = this.palette();
    const value = (event.target as HTMLInputElement).value;
    if (!id || !palette || this.selectedOwned() || this.confirming() || this.busy()
      || !isClubColor(value) || palette[key] === value) return;

    this.drafts.update(drafts => ({ ...drafts, [id]: { ...palette, [key]: value } }));
  }

  loadKits(): void {
    if (this.kitsLoading()) {
      return;
    }
    this.kitsLoading.set(true);
    this.kitsError.set('');
    const catalogue = this.kits();
    forkJoin({
      catalogue: catalogue ? of(catalogue) : this.clubApi.getKitCatalog(),
      collection: this.clubApi.getMyKits(),
    }).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.kitsLoading.set(false)),
    ).subscribe({
      next: result => {
        this.kits.set(result.catalogue);
        this.collection.set(result.collection);
      },
      error: () => this.kitsError.set('Impossible de charger les maillots du club.'),
    });
  }

  buyKit(): void {
    const selected = this.selectedKit();
    if (!selected || !this.collection() || !this.confirming() || this.busy() ||
      this.selectedOwned() || this.insufficientBalance()) {
      return;
    }
    const palette = this.palette();
    if (!palette) return;
    this.confirming.set(false);
    this.purchasing.set(true);
    this.purchaseError.set('');
    this.purchaseMessage.set('');
    this.clubApi.buyKit(selected.id, {
      primaryColor: palette.primary,
      secondaryColor: palette.secondary,
      detailColor: palette.details,
    }).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.purchasing.set(false)),
    ).subscribe({
      next: collection => {
        this.collection.set(collection);
        this.purchaseMessage.set('Maillot acheté.');
      },
      error: (error: unknown) => {
        const detail = error instanceof HttpErrorResponse ? error.error?.detail : undefined;
        this.purchaseError.set(typeof detail === 'string'
          ? detail
          : 'Le paiement n’a pas pu être confirmé. Vérifiez la collection avant de réessayer.');
        this.collection.set(null);
        this.loadKits();
      },
    });
  }

  activateKit(): void {
    const id = this.selectedKitId();
    if (!id || !this.selectedOwned() || this.selectedActive() || this.busy()) return;

    this.activating.set(true);
    this.purchaseError.set('');
    this.purchaseMessage.set('');
    this.clubApi.activateKit(id).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.activating.set(false)),
    ).subscribe({
      next: collection => {
        this.collection.set(collection);
        this.purchaseMessage.set('Maillot équipé.');
      },
      error: () => this.purchaseError.set('Impossible d’activer le maillot. Réessayez.'),
    });
  }

  formatPrice(price: number): string {
    return this.formatter.format(price) + ' Moskitos';
  }
}
