import { Component, computed, input, linkedSignal } from '@angular/core';

const GENERIC = '/images/club-generic.svg';
const CUSTOM_LOGOS = new Map([
  ['lion', '/images/club-creation/logos/logo-01-lion.png'],
  ['montagne', '/images/club-creation/logos/logo-02-montagne.png'],
  ['tour', '/images/club-creation/logos/logo-03-tour.png'],
]);

export function customClubLogoUrl(id: string | null | undefined): string | null {
  return id ? CUSTOM_LOGOS.get(id) ?? null : null;
}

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

  private readonly preferred = computed(() => {
    const id = this.clubLogoId();
    return this.localSrc() ?? customClubLogoUrl(this.customLogoId())
      ?? (id != null && Number.isInteger(id) && id > 0 && id <= 9_999_999_999
        ? `/api/club-logos/${id}.png?size=64`
        : GENERIC);
  });

  protected readonly source = linkedSignal(() => this.preferred());

  protected showFallback(failedUrl: string): void {
    if (failedUrl !== GENERIC && failedUrl === this.source()) this.source.set(GENERIC);
  }
}
