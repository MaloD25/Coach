import { afterNextRender, Component, DestroyRef, ElementRef, inject, Injector, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { ProfileMenu } from '../../shared/components/profile-menu/profile-menu';

import { ClubLogo } from '../../shared/components/club-logo/club-logo';
import { recolorableClubLogoIds, supportsClubLogoPalette } from '../../shared/kit/club-logo-renderer';
import { type ClubPalette, isClubColor } from '../../shared/kit/club-palette';
import type { KitStyle } from '../../shared/kit/kit-renderer';
import { Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize, switchMap } from 'rxjs';

import {
  ClubApi,
  CreateClubRequest
} from '../../core/club/club-api';

import { Auth } from '../../core/auth/auth';
import { CareerCalendarApi } from '../../core/calendar/career-calendar-api';

const LOGO_NAMES = {
  burger: 'Burger',
  dragon: 'Dragon',
  eagle: 'Aigle',
  'flip-flop': 'Tong',
  hk: 'HK',
  kingfisher: 'Martin-pêcheur',
  'lion-royal': 'Lion royal',
  v: 'Lettre V',
  wolf: 'Loup',
} satisfies Record<(typeof recolorableClubLogoIds)[number], string>;

@Component({
  selector: 'app-club-creation',
  host: { 'data-coach-theme': 'master' },
  imports: [FormsModule, KitPreview, ClubLogo, ProfileMenu],
  templateUrl: './club-creation.html',
  styleUrl: './club-creation.css',
})
export class ClubCreation implements OnInit {
  clubName = '';
  stadiumName = '';
  city = '';
  country = 'France';

  europeanChoice:
    | 'NONE'
    | 'CHAMPIONS_LEAGUE'
    | 'EUROPA_LEAGUE' = 'NONE';
  primaryColor = '#006341';
  secondaryColor = '#f6f0dc';
  accentColor = '#f4bb36';

  readonly steps = [
    { label: 'Identité', title: 'Donne vie à ton club' },
    { label: 'Blason', title: 'Choisis ton blason' },
    { label: 'Maillot', title: 'Crée ton maillot' },
  ] as const;
  readonly step = signal(0);
  readonly activeChannel = signal<keyof ClubPalette>('primary');
  private readonly injector = inject(Injector);
  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');

  private readonly clubApi = inject(ClubApi);
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);
  private readonly calendar = inject(CareerCalendarApi);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly championsLeagueEnabled = signal(false);
  readonly europaLeagueEnabled = signal(false);

  readonly featuresState = signal<'loading' | 'ready' | 'unavailable' | 'network'>('loading');

  ngOnInit(): void {
    this.loadFeatures();
  }

  loadFeatures(): void {
    this.featuresState.set('loading');
    this.calendar.getFeatures()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: features => {
          if (typeof features?.championsLeagueEnabled !== 'boolean'
            || typeof features.europaLeagueEnabled !== 'boolean') {
            this.featuresState.set('unavailable');
            return;
          }
          this.featuresState.set('ready');
          this.championsLeagueEnabled.set(
            features.championsLeagueEnabled
          );

          this.europaLeagueEnabled.set(
            features.europaLeagueEnabled === true
          );
        },
        error: (error: HttpErrorResponse) => this.featuresState.set(error.status === 0 ? 'network' : 'unavailable'),
      });
  }


  readonly logos = [
    { id: 'lion', label: 'Lion' },
    { id: 'montagne', label: 'Montagne' },
    { id: 'tour', label: 'Tour' },
    ...recolorableClubLogoIds.map(id => ({ id, label: LOGO_NAMES[id] })),
  ];

  readonly starterKits = [
    { id: 'classique', label: 'Classique' },
    { id: 'rayures', label: 'Rayures' },
    { id: 'diagonale', label: 'Diagonale' },
  ] as const satisfies readonly { id: KitStyle; label: string }[];

  readonly logoColors = [
    { channel: 'primary', label: 'Principale' },
    { channel: 'secondary', label: 'Secondaire' },
    { channel: 'details', label: 'Détails' },
  ] as const;

  readonly swatches = [
    { name: 'Vert profond', color: '#124b35' },
    { name: 'Crème', color: '#f2e7cb' },
    { name: 'Or', color: '#c9a24e' },
    { name: 'Bleu marine', color: '#243c67' },
    { name: 'Rouge bordeaux', color: '#922e36' },
    { name: 'Vert club', color: '#006341' },
    { name: 'Ivoire', color: '#f6f0dc' },
    { name: 'Jaune', color: '#f4bb36' },
    { name: 'Anthracite', color: '#181b23' },
  ];

  readonly logoPalette = signal<ClubPalette>({
    primary: '#124b35',
    secondary: '#f2e7cb',
    details: '#c9a24e',
  });

  selectedLogo = 'lion';
  selectedKit: KitStyle = 'classique';

  get selectedLogoPalette(): ClubPalette | undefined {
    return supportsClubLogoPalette(this.selectedLogo) ? this.logoPalette() : undefined;
  }

  get selectedLogoName(): string {
    return this.logos.find(logo => logo.id === this.selectedLogo)?.label ?? '';
  }

  get selectedKitName(): string {
    return this.starterKits.find(kit => kit.id === this.selectedKit)?.label ?? '';
  }

  setLogoColor(channel: keyof ClubPalette, value: string): void {
    if (isClubColor(value) && value !== this.logoPalette()[channel]) {
      this.logoPalette.update(palette => ({ ...palette, [channel]: value }));
    }
  }

  get channelLabel(): string {
    return this.logoColors.find(slot => slot.channel === this.activeChannel())?.label ?? '';
  }

  color(channel: keyof ClubPalette): string {
    if (this.step() === 1) return this.logoPalette()[channel];
    return { primary: this.primaryColor, secondary: this.secondaryColor, details: this.accentColor }[channel];
  }

  chooseColor(value: string): void {
    if (!isClubColor(value) || this.loading()) return;
    const channel = this.activeChannel();
    if (this.step() === 1) {
      this.setLogoColor(channel, value);
    } else if (channel === 'primary') {
      this.primaryColor = value;
    } else if (channel === 'secondary') {
      this.secondaryColor = value;
    } else {
      this.accentColor = value;
    }
  }

  previous(): void {
    if (!this.loading() && this.step() > 0) this.changeStep(this.step() - 1);
  }

  private changeStep(index: number): void {
    this.errorMessage.set('');
    this.step.set(index);
    afterNextRender(() => this.heading().nativeElement.focus(), { injector: this.injector });
  }

  continue(): void {
    if (this.loading()) {
      return;
    }
    if (
      (this.europeanChoice === 'CHAMPIONS_LEAGUE'
        && !this.championsLeagueEnabled())
      ||
      (this.europeanChoice === 'EUROPA_LEAGUE'
        && !this.europaLeagueEnabled())
    ) {
      this.errorMessage.set(
        'Cette compétition européenne est indisponible.'
      );
      return;
    }
    if (!this.clubName.trim() || !this.stadiumName.trim() || !this.city.trim() || !this.country.trim()) {
      this.errorMessage.set('Complète tous les champs obligatoires.');
      return;
    }

    if (this.featuresState() !== 'ready') return;

    if (this.step() < this.steps.length - 1) {
      this.changeStep(this.step() + 1);
      return;
    }
    const logoPalette = this.selectedLogoPalette;
    if (!this.logos.some(logo => logo.id === this.selectedLogo)
      || !this.starterKits.some(kit => kit.id === this.selectedKit)
      || ![this.primaryColor, this.secondaryColor, this.accentColor].every(isClubColor)
      || (logoPalette && !Object.values(logoPalette).every(isClubColor))) {
      this.errorMessage.set('Vérifie le blason, le modèle de maillot et les couleurs.');
      return;
    }

    const data: CreateClubRequest = {
      name: this.clubName.trim(),
      stadiumName: this.stadiumName.trim(),
      city: this.city.trim(),
      country: this.country.trim(),
      supportersName: null,
      logoId: this.selectedLogo,
      homeKitId: this.selectedKit,
      ...(logoPalette ? { logoPalette: {
        primaryColor: logoPalette.primary,
        secondaryColor: logoPalette.secondary,
        detailColor: logoPalette.details,
      } } : {}),
      primaryColor: this.primaryColor,
      secondaryColor: this.secondaryColor,
      detailColor: this.accentColor,
      ...(this.championsLeagueEnabled() || this.europaLeagueEnabled()
        ? { europeanChoice: this.europeanChoice }
        : {}),
    };

    this.errorMessage.set('');
    this.loading.set(true);

    this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.clubApi.createClub(data)),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: () => {
          if (!this.router.currentNavigation()) void this.router.navigate(['/club']);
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
