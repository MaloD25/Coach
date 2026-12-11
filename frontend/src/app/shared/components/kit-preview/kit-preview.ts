import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  OnChanges,
  OnDestroy,
  signal,
  ViewChild,
  inject,
  InjectionToken,
} from '@angular/core';

import {
  type KitAssets,
  type KitResolution,
  isKitStyle,
  loadKitImage,
  renderClassicKit,
} from '../../kit/kit-renderer';
import { type ClubPalette, type StoredClubPalette, isClubColor, previewPalette } from '../../kit/club-palette';
import { loadClubLogoImage } from '../../kit/club-logo-renderer';

export const KIT_IMAGE_LOADER =
  new InjectionToken<typeof loadKitImage>(
    'KIT_IMAGE_LOADER',
    {
      providedIn: 'root',
      factory: () => loadKitImage,
    },
  );

export const KIT_RENDERER =
  new InjectionToken<typeof renderClassicKit>(
    'KIT_RENDERER',
    {
      providedIn: 'root',
      factory: () => renderClassicKit,
    },
  );
@Component({
  selector: 'app-kit-preview',
  templateUrl: './kit-preview.html',
  styleUrl: './kit-preview.css',
})
export class KitPreview
  implements AfterViewInit, OnChanges, OnDestroy {

  @Input() primary = '#07553b';
  @Input() secondary = '#f3ede0';
  @Input() details = '#d7ba79';
  @Input() logoId = 'lion';
  @Input() logoPalette?: ClubPalette;
  @Input() storedLogoPalette?: StoredClubPalette | null;
  @Input() resolution: KitResolution = 1024;

  @Input() kitStyle = 'classique';

  @ViewChild('kitCanvas')
  private canvas?: ElementRef<HTMLCanvasElement>;

  readonly error = signal('');
  private readonly imageLoader =
    inject(KIT_IMAGE_LOADER);

  private readonly renderer =
    inject(KIT_RENDERER);
  private viewReady = false;
  private destroyed = false;
  private renderVersion = 0;

  ngAfterViewInit(): void {

    this.viewReady = true;

    void this.refresh();
  }

  ngOnChanges(): void {

    if (this.viewReady) {
      void this.refresh();
    }
  }

  ngOnDestroy(): void {

    this.destroyed = true;
    this.renderVersion++;
  }

  private async refresh(): Promise<void> {

    if (!this.canvas || this.destroyed) {
      return;
    }

    const version = ++this.renderVersion;

    this.error.set('');

    if (!isKitStyle(this.kitStyle) || ![this.primary, this.secondary, this.details].every(isClubColor)) {
      this.error.set('Aperçu du maillot indisponible.');
      return;
    }

    const base =
      `/images/club-creation/maillots/${this.kitStyle}/`;

    try {

      const [
        primaryMask,
        secondaryMask,
        detailsMask,
        shadingOverlay,
        logo,
      ] = await Promise.all([

        this.imageLoader(base + 'mask-primary.png'),

        this.imageLoader(base + 'mask-secondary.png'),

        this.imageLoader(base + 'mask-details.png'),

        this.imageLoader(base + 'shading-overlay.png'),

        loadClubLogoImage(this.logoId, this.logoPalette ?? previewPalette(this.storedLogoPalette), this.imageLoader),

      ]);

      if (
        this.destroyed ||
        version !== this.renderVersion
      ) {
        return;
      }

      const assets: KitAssets = {
        primaryMask,
        secondaryMask,
        detailsMask,
        shadingOverlay,
      };

      this.renderer(this.canvas.nativeElement,
        assets,
        {
          primary: this.primary,
          secondary: this.secondary,
          details: this.details,
        },
        logo,
        undefined,
        this.resolution,
      );

    } catch {

      if (
        !this.destroyed &&
        version === this.renderVersion
      ) {

        this.error.set(
          'Impossible de charger le maillot.'
        );
      }
    }
  }
}
