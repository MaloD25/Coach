import { ClubLogo } from '../club-logo/club-logo';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, computed, inject, input, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import type { Subscription } from 'rxjs';
import { clubLabel, leagueLabel, nationalityLabel } from '../../../core/catalog/catalog-labels';
import { PlayerCard, type PlayerCardData } from './player-card';

type SelectedCard = PlayerCardData & { readonly id: number };

interface PlayerCatalogDetails {
  readonly nationality: string | null;
  readonly clubLogoId?: number | null;
  readonly realClubName: string | null;
  readonly leagueName: string | null;
}

@Component({
  selector: 'app-player-card-dialog',
  imports: [PlayerCard, ClubLogo],
  templateUrl: './player-card-dialog.html',
  styleUrl: './player-card-dialog.css',
})
export class PlayerCardDialog {
  readonly master = input(false);
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private request?: Subscription;

  protected readonly card = signal<SelectedCard | null>(null);
  protected readonly details = signal<PlayerCatalogDetails | 'loading' | 'error'>('loading');
  protected readonly displayedCard = computed(() => {
    const card = this.card();
    const details = this.details();
    return card && typeof details !== 'string'
      ? { ...card, clubLogoId: details.clubLogoId ?? card.clubLogoId }
      : card;
  });

  open(card: SelectedCard): void {
    this.card.set(card);
    this.loadDetails();
    this.dialog().nativeElement.showModal();
  }
  close(): void {
    this.dialog().nativeElement.close();
  }

  protected loadDetails(): void {
    const card = this.card();
    if (!card) return;

    this.request?.unsubscribe();
    this.details.set('loading');
    this.request = this.http.get<PlayerCatalogDetails>(`/api/players/${card.id}`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: details => this.details.set({
          nationality: nationalityLabel(details.nationality),
          clubLogoId: details.clubLogoId,
          realClubName: clubLabel(details.realClubName),
          leagueName: leagueLabel(details.leagueName),
        }),
        error: () => this.details.set('error'),
      });
  }

  protected closeOnBackdrop(event: MouseEvent): void {
    const dialog = this.dialog().nativeElement;
    if (event.target !== dialog) return;

    const { left, right, top, bottom } = dialog.getBoundingClientRect();
    if (event.clientX < left || event.clientX >= right || event.clientY < top || event.clientY >= bottom) {
      dialog.close();
    }
  }

  protected closeOnCancel(event: Event): void {
    event.preventDefault();
    this.dialog().nativeElement.close();
  }

  protected reset(): void {
    if (this.dialog().nativeElement.open) return;

    this.request?.unsubscribe();
    this.card.set(null);
  }
}
