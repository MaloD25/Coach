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
  isKitStyle,
  loadKitImage,
  renderClassicKit,
} from '../../kit/kit-renderer';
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

  private readonly imageCache =
    new Map<string, Promise<HTMLImageElement>>();

  private readonly logoPaths: Record<string, string> = {
    lion: '/images/club-creation/logos/logo-01-lion.png',
    montagne: '/images/club-creation/logos/logo-02-montagne.png',
    tour: '/images/club-creation/logos/logo-03-tour.png',
  };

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

  private getImage(
    path: string
  ): Promise<HTMLImageElement> {

    const cached = this.imageCache.get(path);

    if (cached) {
      return cached;
    }

    const request = this.imageLoader(path).catch(error => {

      this.imageCache.delete(path);

      throw error;
    });

    this.imageCache.set(path, request);

    return request;
  }

  private async refresh(): Promise<void> {

    if (!this.canvas || this.destroyed) {
      return;
    }

    const version = ++this.renderVersion;

    this.error.set('');

    if (!isKitStyle(this.kitStyle)) {
      this.error.set('Aperçu du maillot indisponible.');
      return;
    }

    const base =
      `/images/club-creation/maillots/${this.kitStyle}/`;

    const logoPath = this.logoPaths[this.logoId];

    try {

      const [
        primaryMask,
        secondaryMask,
        detailsMask,
        shadingOverlay,
        logo,
      ] = await Promise.all([

        this.getImage(base + 'mask-primary.png'),

        this.getImage(base + 'mask-secondary.png'),

        this.getImage(base + 'mask-details.png'),

        this.getImage(base + 'shading-overlay.png'),

        logoPath
          ? this.getImage(logoPath)
          : Promise.resolve(null),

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
