
import { Component, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { CircleUserRound, LucideAngularModule } from 'lucide-angular';

import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize, switchMap } from 'rxjs';

import {
  ClubApi,
  CreateClubRequest
} from '../../core/club/club-api';

import { Auth } from '../../core/auth/auth';

@Component({
  selector: 'app-club-creation',
  imports: [FormsModule, KitPreview, LucideAngularModule],
  templateUrl: './club-creation.html',
  styleUrl: './club-creation.css',
})
export class ClubCreation {
  clubName = '';
  stadiumName = '';
  city = '';
  country = 'France';
  supportersName = '';

  primaryColor = '#006341';
  secondaryColor = '#f6f0dc';
  accentColor = '#f4bb36';


  private readonly clubApi = inject(ClubApi);
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  readonly loading = signal(false);
  readonly errorMessage = signal('');


  readonly CircleUserRound = CircleUserRound;

  get selectedLogoImage(): string {
    return this.logos.find(
      logo => logo.id === this.selectedLogo
    )?.image ?? '';
  }
  readonly logos = [
    {
      id: 'lion',
      label: 'Lion',
      image: '/images/club-creation/logos/logo-01-lion.png'
    },
    {
      id: 'montagne',
      label: 'Montagne',
      image: '/images/club-creation/logos/logo-02-montagne.png'
    },
    {
      id: 'tour',
      label: 'Tour',
      image: '/images/club-creation/logos/logo-03-tour.png'
    }
  ];

  selectedLogo = 'lion';


  readonly kits = [
    { id: 'classic', label: 'Classique' },
    { id: 'stripes', label: 'Rayures' },
    { id: 'diagonal', label: 'Diagonale' },
    { id: 'solid', label: 'Uni' },
  ];


  selectedKit = 'classic';

  previewConfirmed = signal(false);




  continue(): void {
    if (this.loading()) {
      return;
    }

    const data: CreateClubRequest = {
      name: this.clubName.trim(),
      stadiumName: this.stadiumName.trim(),
      city: this.city.trim(),
      country: this.country.trim(),
      supportersName: this.supportersName.trim() || null,
      logoId: this.selectedLogo,
      homeKitId: 'classique',
      primaryColor: this.primaryColor,
      secondaryColor: this.secondaryColor,
      detailColor: this.accentColor,
    };

    if (!data.name || !data.stadiumName || !data.city || !data.country) {
      this.errorMessage.set('Complète tous les champs obligatoires.');
      return;
    }

    this.errorMessage.set('');
    this.loading.set(true);

    this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.clubApi.createClub(data)),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: () => {
          void this.router.navigate(['/club']);
        },

        error: (error: HttpErrorResponse) => {
          if (error.status === 409) {
            this.errorMessage.set(
              'Tu possèdes déjà un club. Tu peux accéder à ton dashboard.'
            );
          } else if (error.status === 400) {
            this.errorMessage.set(
              typeof error.error?.error === 'string'
                ? error.error.error
                : 'Les informations du club sont invalides.'
            );
          } else if (error.status === 401) {
            this.errorMessage.set(
              'Ta session a expiré. Reconnecte-toi.'
            );
          } else if (error.status === 403) {
            this.errorMessage.set(
              'La vérification de sécurité a échoué. Réessaie.'
            );
          } else if (error.status === 0) {
            this.errorMessage.set(
              'Impossible de contacter le serveur Coach.'
            );
          } else {
            this.errorMessage.set(
              'Une erreur est survenue lors de la création du club.'
            );
          }
        },
      });
  }

}
