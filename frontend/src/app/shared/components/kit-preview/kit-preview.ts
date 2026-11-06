
import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  OnChanges,
  OnDestroy,
  signal,
  ViewChild
} from '@angular/core';

import {
  KitAssets,
  loadKitImage,
  renderClassicKit
} from '../../kit/kit-renderer';

@Component({
  selector: 'app-kit-preview',
  templateUrl: './kit-preview.html',
  styleUrl: './kit-preview.css',
})
export class KitPreview implements AfterViewInit, OnChanges, OnDestroy {

  @Input() primary = '#07553b';
  @Input() secondary = '#f3ede0';
  @Input() details = '#d7ba79';
  @Input() logoId = 'lion';

  @ViewChild('kitCanvas')
  private canvas?: ElementRef<HTMLCanvasElement>;

  readonly error = signal('');

  private assets?: KitAssets;
  private logos = new Map<string, HTMLImageElement>();
  private destroyed = false;

  async ngAfterViewInit(): Promise<void> {
    const base = '/images/club-creation/maillots/classique/';
    const logosPath = '/images/club-creation/logos/';

    try {
      const [
        primaryMask,
        secondaryMask,
        detailsMask,
        shadingOverlay,
        lion,
        montagne,
        tour
      ] = await Promise.all([
        loadKitImage(base + 'mask-primary.png'),
        loadKitImage(base + 'mask-secondary.png'),
        loadKitImage(base + 'mask-details.png'),
        loadKitImage(base + 'shading-overlay.png'),
        loadKitImage(logosPath + 'logo-01-lion.png'),
        loadKitImage(logosPath + 'logo-02-montagne.png'),
        loadKitImage(logosPath + 'logo-03-tour.png')
      ]);

      if (this.destroyed) return;

      this.assets = {
        primaryMask,
        secondaryMask,
        detailsMask,
        shadingOverlay
      };

      this.logos.set('lion', lion);
      this.logos.set('montagne', montagne);
      this.logos.set('tour', tour);

      this.draw();

    } catch {
      if (!this.destroyed) {
        this.error.set('Impossible de charger le maillot.');
      }
    }
  }

  ngOnChanges(): void {
    this.draw();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
  }

  private draw(): void {
    if (!this.assets || !this.canvas) return;

    const logo = this.logos.get(this.logoId) ?? null;

    renderClassicKit(
      this.canvas.nativeElement,
      this.assets,
      {
        primary: this.primary,
        secondary: this.secondary,
        details: this.details
      },
      logo
    );
  }
}
