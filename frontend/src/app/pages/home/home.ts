import { Component, DestroyRef, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { stadiumImage } from '../../core/club/stadium-catalog';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import type { PlayerCardData } from '../../shared/components/player-card/player-card';
import { isKitStyle, type KitStyle } from '../../shared/kit/kit-renderer';
import { FORMATION_LAYOUTS } from '../club-squad/formation-layouts';

@Component({
  selector: 'app-home',
  imports: [RouterLink, KitPreview],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  private readonly destroyRef = inject(DestroyRef);
  private stopScroll?: () => void;

  constructor() {
    this.destroyRef.onDestroy(() => this.stopScroll?.());
  }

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

  // Notes et postes du catalogue Coach. Les logos sont servis avec les ressources de l'accueil.
  protected readonly pack: readonly (PlayerCardData & { readonly image: string })[] = [
    { name: 'Sacha Boey', position: 'DD', overallRating: 77, cardTier: 'ROOKIE', image: 'boey' },
    { name: 'Ferran Torres', position: 'BU', overallRating: 86, cardTier: 'STAR', image: 'torres' },
    { name: 'Mbappé', position: 'BU', overallRating: 94, cardTier: 'GOAT', image: 'mbappe' },
    { name: 'Dembélé', position: 'BU', overallRating: 90, cardTier: 'STAR', image: 'dembele' },
    { name: 'Jérémy Jacquet', position: 'DC', overallRating: 80, cardTier: 'TITULAIRE', image: 'jacquet' },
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

  protected openPack(event: MouseEvent, destination: HTMLElement): void {
    if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;

    event.preventDefault();
    this.goToPacks(destination);
  }

  private prefersReducedMotion(): boolean {
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  private goToPacks(destination: HTMLElement): void {
    this.stopScroll?.();
    const hash = '#' + destination.id;
    if (window.location.hash !== hash) {
      window.history.pushState(null, '', hash);
    }
    destination.focus({ preventScroll: true });
    const distance = destination.getBoundingClientRect().top;
    if (this.prefersReducedMotion() || !distance) {
      destination.scrollIntoView({ behavior: 'instant' });
      return;
    }

    const origin = window.scrollY;
    const start = performance.now();
    const events = new AbortController();
    let frame: number;
    const stop = () => {
      cancelAnimationFrame(frame);
      events.abort();
      this.stopScroll = undefined;
    };
    this.stopScroll = stop;
    for (const type of ['wheel', 'touchstart', 'keydown', 'pointerdown']) {
      window.addEventListener(type, stop, { passive: true, signal: events.signal });
    }
    const advance = (now: number) => {
      const progress = Math.min(1, Math.max(0, now - start) / 450);
      const eased = 1 - (1 - progress) ** 2;
      window.scrollTo({ top: origin + distance * eased, behavior: 'instant' });
      if (progress === 1) stop();
      else frame = requestAnimationFrame(advance);
    };
    frame = requestAnimationFrame(advance);
  }

  protected chooseKit(value: string): void {
    if (isKitStyle(value)) {
      this.kitStyle.set(value);
    }
  }
}
