import { Component, computed, effect, inject, input, linkedSignal, signal } from '@angular/core';
import { CurrentClub } from '../../../core/club/current-club';
import { type ClubPalette, type StoredClubPalette, previewPalette } from '../../kit/club-palette';
import {
  customClubLogoUrl,
  renderClubLogo,
  supportsClubLogoPalette,
} from '../../kit/club-logo-renderer';

export { customClubLogoUrl } from '../../kit/club-logo-renderer';

const GENERIC = '/images/club-generic.svg';

@Component({
  selector: 'app-club-logo',
  template: `
    @for (url of [source()]; track url) {
      <img [src]="url" alt="" decoding="async" (error)="showFallback(url)" />
    }
  `,
  styles: `
    :host {
      display: inline-block;
      flex: none;
      inline-size: var(--club-logo-size, 20px);
      aspect-ratio: 1;
      vertical-align: middle;
    }
    img {
      display: block;
      inline-size: 100%;
      block-size: 100%;
      object-fit: contain;
    }
  `,
})
export class ClubLogo {
  readonly localSrc = input<string>();
  readonly clubLogoId = input<number | null>();
  readonly customLogoId = input<string | null>();

  readonly customLogoPalette = input<ClubPalette>();

  readonly storedPalette = input<StoredClubPalette | null>();

  private readonly currentClub = inject(CurrentClub);
  private readonly sessionPalette = computed(() => {
    const club = this.currentClub.club();
    return club?.logoId === this.customLogoId() ? club?.logoPalette : undefined;
  });
  private readonly palette = computed(() =>
    this.customLogoPalette() ?? previewPalette(this.storedPalette() ?? this.sessionPalette()));

  private readonly recolored = signal<{ id: string; palette: ClubPalette; url: string } | null>(null);

  constructor() {
    effect(onCleanup => {
      const id = this.customLogoId();
      const palette = this.palette();
      if (this.localSrc() != null || !id || !palette || !supportsClubLogoPalette(id)) return;

      let current = true;
      onCleanup(() => { current = false; });
      void renderClubLogo(id, palette).then(image => {
        if (current) this.recolored.set({ id, palette, url: image.src });
      }).catch(() => {
        if (current) this.recolored.set({ id, palette, url: GENERIC });
      });
    });
  }

  private readonly preferred = computed(() => {
    const id = this.clubLogoId();
    const customId = this.customLogoId();
    const palette = this.palette();
    const recolored = this.recolored();
    const customUrl = palette && supportsClubLogoPalette(customId)
      ? (recolored?.id === customId && recolored?.palette === palette ? recolored.url : GENERIC)
      : customClubLogoUrl(customId);
    return this.localSrc() ?? customUrl
      ?? (id != null && Number.isInteger(id) && id > 0 && id <= 9_999_999_999
        ? `/api/club-logos/${id}.png?size=64`
        : GENERIC);
  });

  protected readonly source = linkedSignal(() => this.preferred());

  protected showFallback(failedUrl: string): void {
    if (failedUrl !== GENERIC && failedUrl === this.source()) this.source.set(GENERIC);
  }
}
