import {
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import {
  StadiumShop,
} from './stadium-shop/stadium-shop';

import {
  DEMO_STADIUM_LEVEL,
} from '../../core/club/stadium-catalog';
import {
  takeUntilDestroyed,
  toSignal,
} from '@angular/core/rxjs-interop';

import {
  ActivatedRoute,
  RouterLink,
} from '@angular/router';

import { finalize } from 'rxjs';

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

interface ShopKit {
  readonly id: KitStyle;
  readonly name: string;
  readonly price: number;
}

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
  readonly stadiumLevel = DEMO_STADIUM_LEVEL;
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

  // Catalogue provisoire.

  readonly kits: readonly ShopKit[] = [
    {
      id: 'rayures',
      name: 'Rayures',
      price: 80,
    },
    {
      id: 'diagonale',
      name: 'Diagonale',
      price: 80,
    },
  ];

  readonly selectedKitId =
    signal<KitStyle>('diagonale');

  readonly selectedKit = computed(() =>
    this.kits.find(
      kit => kit.id === this.selectedKitId()
    ) ?? this.kits[0]
  );

  readonly palette = signal<KitPalette>({
    primary: '#f3ede0',
    secondary: '#07553b',
    details: '#07553b',
  });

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

          this.palette.set({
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

    if (this.kits.some(kit => kit.id === kitId)) {
      this.selectedKitId.set(kitId);
    }
  }

  updateColor(
    key: keyof KitPalette,
    event: Event,
  ): void {

    const value =
      (event.target as HTMLInputElement).value;

    this.palette.update(current => ({
      ...current,
      [key]: value,
    }));
  }
}