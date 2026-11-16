import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';

import { ClubApi, SquadPlayerResponse } from '../../core/club/club-api';
import { PrivateNavbar } from '../../shared/components/private-navbar/private-navbar';

@Component({
  selector: 'app-club-squad',
  imports: [PrivateNavbar],
  template: `
    <app-private-navbar />

    <main>
      <h1>Mon effectif</h1>

      @if (loading()) {
        <p role="status">Chargement de l’effectif…</p>
      } @else if (errorMessage()) {
        <p role="alert">{{ errorMessage() }}</p>
      } @else if (players(); as squad) {
        <p>{{ squad.length }} joueurs</p>

        @if (squad.length === 0) {
          <p>Ton club n’a pas encore d’effectif.</p>
        } @else {
          <table aria-label="Joueurs de mon effectif">
            <thead>
              <tr>
                <th scope="col">Joueur</th>
                <th scope="col">Poste</th>
                <th scope="col">Note</th>
                <th scope="col">Rareté</th>
              </tr>
            </thead>
            <tbody>
              @for (player of squad; track player.id) {
                <tr>
                  <td>{{ player.name }}</td>
                  <td>{{ player.position }}</td>
                  <td>{{ player.overallRating }}</td>
                  <td>{{ player.cardTier }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      } @else {
        <p>Aucun club associé à ce compte.</p>
      }
    </main>
  `,
})
export class ClubSquad implements OnInit {
  private readonly clubApi = inject(ClubApi);
  private readonly destroyRef = inject(DestroyRef);

  readonly players = signal<SquadPlayerResponse[] | null>(null);
  readonly loading = signal(true);
  readonly errorMessage = signal('');

  ngOnInit(): void {
    this.clubApi.getMySquad()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false)),
      )
      .subscribe({
        next: (players) => this.players.set(players),
        error: () => this.errorMessage.set('Impossible de charger ton effectif.'),
      });
  }
}