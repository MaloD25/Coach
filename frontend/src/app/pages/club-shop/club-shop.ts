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
  styleUrl: './club-shop.css',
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

  readonly kits = signal<readonly KitOffer[] | null>(null);
  readonly collection = signal<ClubKitCollection | null>(null);
  readonly kitsLoading = signal(false);
  readonly kitsError = signal('');
  readonly confirming = signal(false);
  readonly purchasing = signal(false);
  readonly purchaseError = signal('');
  readonly purchaseMessage = signal('');
  private readonly formatter = new Intl.NumberFormat('fr-FR');
  private readonly selectedId = signal<KitStyle>('diagonale');
  private readonly draft = signal<KitPalette>({ primary: '', secondary: '', details: '' });

  readonly selectedKit = computed(() =>
    this.kits()?.find(kit => kit.id === this.selectedId()) ?? this.kits()?.[0] ?? null);
  readonly selectedKitId = computed(() => this.selectedKit()?.id);
  readonly ownedKits = computed(() =>
    new Map(this.collection()?.owned.map(kit => [kit.modelId, kit.palette])));
  readonly selectedOwned = computed(() => {
    const selected = this.selectedKitId();
    return selected !== undefined && this.ownedKits().has(selected);
  });
  readonly insufficientBalance = computed(() =>
    (this.collection()?.balance ?? 0) < (this.selectedKit()?.price ?? 0));
  readonly palette = computed(() => this.paletteFor(this.selectedKitId()));

  constructor() {
    effect(() => {
      if (this.activeSection() === 'maillots' && this.club()) {
        untracked(() => {
          if (!this.kitsLoading() && !this.purchasing()) {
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

          this.draft.set({
            primary: club.primaryColor,
            secondary: club.secondaryColor,
            details: club.detailColor,
          });
        },

        error: () => {
          this.errorMessage.set(
            'Impossible de charger la boutique.'
          );
        },
      });
  }

  selectKit(kitId: KitStyle): void {
    if (!this.purchasing() && this.kits()?.some(kit => kit.id === kitId)) {
      this.selectedId.set(kitId);
      this.confirming.set(false);
      this.purchaseError.set('');
      this.purchaseMessage.set('');
    }
  }

  paletteFor(kitId: KitStyle | undefined): KitPalette {
    const owned = kitId === undefined ? undefined : this.ownedKits().get(kitId);
    return owned
      ? { primary: owned.primaryColor, secondary: owned.secondaryColor, details: owned.detailColor }
      : this.draft();
  }

  updateColor(
    key: keyof KitPalette,
    event: Event,
  ): void {

    if (this.selectedOwned() || this.confirming() || this.purchasing()) {
      return;
    }

    const value = (event.target as HTMLInputElement).value;
    this.draft.update(current => ({
      ...current,
      [key]: value,
    }));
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
    if (!selected || !this.collection() || !this.confirming() || this.purchasing() ||
      this.selectedOwned() || this.insufficientBalance()) {
      return;
    }
    const palette = this.palette();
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

  formatPrice(price: number): string {
    return this.formatter.format(price) + ' Moskitos';
  }
}
