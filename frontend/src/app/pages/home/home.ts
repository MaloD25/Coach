import { afterNextRender, Component, DestroyRef, ElementRef, inject, signal, viewChildren } from '@angular/core';
import { RouterLink } from '@angular/router';
import { stadiumImage } from '../../core/club/stadium-catalog';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { PlayerCard, type PlayerCardData } from '../../shared/components/player-card/player-card';
import { isKitStyle, type KitStyle } from '../../shared/kit/kit-renderer';
import { FORMATION_LAYOUTS } from '../club-squad/formation-layouts';

@Component({
  selector: 'app-home',
  imports: [RouterLink, PlayerCard, KitPreview],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  private readonly destroyRef = inject(DestroyRef);
  private readonly packFrameImages = viewChildren<ElementRef<HTMLImageElement>>('packFrameImage');

  protected readonly packFrames = [1, 2, 3, 4, 5].map(
    frame => `/images/home/pack-animation/coach-pack-0${frame}.webp`,
  );
  protected readonly packFrame = signal(0);

  protected readonly menuOpen = signal(false);

  protected closeMenu(toggle: HTMLButtonElement): void {
    if (!this.menuOpen()) return;
    this.menuOpen.set(false);
    toggle.focus();
  }

  protected onMenuFocusOut(event: FocusEvent): void {
    const header = event.currentTarget as HTMLElement;
    if (!(event.relatedTarget instanceof Node && header.contains(event.relatedTarget))) {
      this.menuOpen.set(false);
    }
  }

  private packFramesReady = false;
  private packTarget = 0;
  private packTimer: number | undefined;

  // Notes et postes du catalogue Coach. Les logos sont servis avec les ressources de l'accueil.
  protected readonly pack: readonly (PlayerCardData & { readonly club: string })[] = [
    { name: 'Sacha Boey', position: 'DD', overallRating: 77, cardTier: 'ROOKIE', club: 'bayern-munich' },
    { name: 'Ferran Torres', position: 'BU', overallRating: 86, cardTier: 'STAR', club: 'paris-saint-germain' },
    { name: 'Mbappé', position: 'BU', overallRating: 94, cardTier: 'GOAT', club: 'real-madrid' },
    { name: 'Dembélé', position: 'BU', overallRating: 90, cardTier: 'STAR', club: 'paris-saint-germain' },
    { name: 'Jérémy Jacquet', position: 'DC', overallRating: 80, cardTier: 'TITULAIRE', club: 'liverpool' },
  ];

  protected readonly formation = FORMATION_LAYOUTS.F433;
  protected readonly squad = [
    ['Luis Díaz', 'Kane', 'Olise'],
    ['Pavlovic', 'Kimmich', 'Musiala'],
    ['Davies', 'Tah', 'Kim', 'Laimer'],
    ['Neuer'],
  ];

  protected readonly stadiumImage = stadiumImage;
  protected readonly kitStyle = signal<KitStyle>('classique');
  protected readonly primary = signal('#07553b');
  protected readonly secondary = signal('#f3ede0');
  protected readonly details = signal('#d7ba79');

  constructor() {
    this.destroyRef.onDestroy(() => this.stopPackAnimation());
    afterNextRender(async () => {
      try {
        await Promise.all(this.packFrameImages().map(async ({ nativeElement }) => nativeElement.decode()));
      } catch {
        // Keep the resting frame and the link available if a frame fails to load.
        return;
      }

      if (this.destroyRef.destroyed) return;
      this.packFramesReady = true;
      this.updatePackAnimation();
    });
  }

  protected setPackHovered(event: PointerEvent, hovered: boolean): void {
    if (event.pointerType !== 'mouse') return;

    this.packTarget = hovered && !this.prefersReducedMotion() ? this.packFrames.length - 1 : 0;
    this.updatePackAnimation();
  }

  private updatePackAnimation(): void {
    if (this.packFrame() === this.packTarget) {
      this.stopPackAnimation();
    } else if (this.packFramesReady && this.packTimer === undefined) {
      this.packTimer = window.setInterval(() => {
        this.packFrame.update(frame => frame + Math.sign(this.packTarget - frame));
        if (this.packFrame() === this.packTarget) this.stopPackAnimation();
      }, 40);
    }
  }

  private stopPackAnimation(): void {
    window.clearInterval(this.packTimer);
    this.packTimer = undefined;
  }

  protected openPack(event: MouseEvent, destination: HTMLElement): void {
    if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;

    event.preventDefault();
    this.goToPacks(destination, this.prefersReducedMotion() ? 'instant' : 'smooth');
  }

  private prefersReducedMotion(): boolean {
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  private goToPacks(destination: HTMLElement, behavior: ScrollBehavior): void {
    const hash = '#' + destination.id;
    if (window.location.hash !== hash) {
      window.history.pushState(null, '', hash);
    }
    destination.focus({ preventScroll: true });
    destination.scrollIntoView({ behavior });
  }

  protected chooseKit(value: string): void {
    if (isKitStyle(value)) {
      this.kitStyle.set(value);
    }
  }
}
