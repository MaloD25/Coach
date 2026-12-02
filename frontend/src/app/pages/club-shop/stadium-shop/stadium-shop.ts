import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { ClubApi } from '../../../core/club/club-api';
import { stadiumImage, type ClubStadium } from '../../../core/club/stadium-catalog';

@Component({
  selector: 'app-stadium-shop',
  imports: [],
  templateUrl: './stadium-shop.html',
  styleUrl: './stadium-shop.css',
})
export class StadiumShop implements OnInit {
  private readonly clubApi = inject(ClubApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly formatter = new Intl.NumberFormat('fr-FR');

  readonly stadium = signal<ClubStadium | null>(null);
  readonly loading = signal(true);
  readonly loadError = signal('');
  readonly purchaseError = signal('');
  readonly purchaseMessage = signal('');
  readonly confirming = signal(false);
  readonly purchasing = signal(false);
  readonly stadiumImage = stadiumImage;
  readonly insufficientBalance = computed(() => {
    const stadium = this.stadium();
    return !!stadium?.nextUpgrade && stadium.balance < stadium.nextUpgrade.price;
  });

  ngOnInit(): void {
    this.loadStadium();
  }

  loadStadium(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.clubApi.getMyStadium().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false)),
    ).subscribe({
      next: stadium => this.stadium.set(stadium),
      error: () => this.loadError.set('Impossible de charger le stade.'),
    });
  }

  buy(): void {
    const next = this.stadium()?.nextUpgrade;
    if (!next || !this.confirming() || this.purchasing() || this.loading() || this.insufficientBalance()) {
      return;
    }
    this.confirming.set(false);
    this.purchasing.set(true);
    this.purchaseError.set('');
    this.purchaseMessage.set('');
    this.clubApi.buyStadiumUpgrade(next.level).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.purchasing.set(false)),
    ).subscribe({
      next: stadium => {
        this.stadium.set(stadium);
        this.purchaseMessage.set('Amélioration confirmée.');
      },
      error: (error: unknown) => {
        const detail = error instanceof HttpErrorResponse ? error.error?.detail : undefined;
        this.purchaseError.set(typeof detail === 'string'
          ? detail
          : 'Le paiement n’a pas pu être confirmé. Vérification du stade auprès du serveur.');
        this.stadium.set(null);
        this.loadStadium();
      },
    });
  }

  formatNumber(value: number): string {
    return this.formatter.format(value);
  }
}
