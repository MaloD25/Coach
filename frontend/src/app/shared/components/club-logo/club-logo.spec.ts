import { signal } from '@angular/core';
import { vi } from 'vitest';
import { CurrentClub } from '../../../core/club/current-club';
import { TestBed } from '@angular/core/testing';
import { ClubLogo } from './club-logo';

describe('ClubLogo', () => {
  const generic = '/images/club-generic.svg';

  function render() {
    const fixture = TestBed.createComponent(ClubLogo);
    const image = (): HTMLImageElement => fixture.nativeElement.querySelector('img');
    const src = () => image().getAttribute('src');
    fixture.detectChanges();
    return { fixture, image, src };
  }

  it('utilise le proxy pour une référence réelle et conserve la priorité au blason personnalisé', () => {
    const { fixture, src } = render();
    fixture.componentRef.setInput('clubLogoId', 541);
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/541.png?size=64');
    fixture.componentRef.setInput('customLogoId', 'lion');
    fixture.detectChanges();
    expect(src()).toBe('/images/club-creation/logos/logo-01-lion.png');
  });

  it('affiche le blason générique sans référence ou avec un identifiant invalide', () => {
    const { fixture, src } = render();
    expect(src()).toBe(generic);
    fixture.componentRef.setInput('clubLogoId', -2);
    fixture.detectChanges();
    expect(src()).toBe(generic);
  });

  it('bascule sur le générique après une erreur et recharge uniquement quand le club change', () => {
    const { fixture, image, src } = render();
    fixture.componentRef.setInput('clubLogoId', 541);
    fixture.detectChanges();
    image().dispatchEvent(new Event('error'));
    fixture.detectChanges();
    const fallback = image();
    expect(src()).toBe(generic);
    fallback.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(image()).toBe(fallback);

    fixture.componentRef.setInput('clubLogoId', 157);
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/157.png?size=64');
    fallback.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/157.png?size=64');
  });
  it('utilise la palette du club courant pour son identifiant et donne la priorité à celle du podium', async () => {
    const club = signal({
      logoId: 'wolf',
      logoPalette: { primaryColor: '#123456', secondaryColor: '#ABCDEF', detailColor: '#F1F2F3' },
    });
    TestBed.configureTestingModule({ providers: [{ provide: CurrentClub, useValue: { club } }] });
    const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">'
      + ['primary', 'secondary', 'details'].map(id =>
        `<g id="${id}" fill="#124b35" transform="translate(0 0) scale(1)"><path fill-rule="evenodd" d="M0 0L10 10Z"/></g>`
      ).join('') + '</svg>';
    const fetchLogo = vi.fn(async () => new Response(svg));
    const decoded = vi.fn();
    class TestImage {
      onload?: () => void;
      private url = '';

      get src() { return this.url; }
      set src(url: string) {
        this.url = url;
        decoded(url);
        this.onload?.();
      }
    }

    vi.stubGlobal('fetch', fetchLogo);
    vi.stubGlobal('Image', TestImage);
    try {
      const { fixture, src } = render();
      fixture.componentRef.setInput('customLogoId', 'wolf');
      fixture.detectChanges();
      await vi.waitFor(() => {
        fixture.detectChanges();
        expect(src()).toContain('%23123456');
      });

      fixture.componentRef.setInput('storedPalette', {
        primaryColor: '#AA0000', secondaryColor: '#ABCDEF', detailColor: '#F1F2F3',
      });
      fixture.detectChanges();
      await vi.waitFor(() => {
        fixture.detectChanges();
        expect(src()).toContain('%23AA0000');
      });

      fixture.componentRef.setInput('storedPalette', null);
      fixture.componentRef.setInput('customLogoId', null);
      fixture.componentRef.setInput('clubLogoId', 541);
      fixture.detectChanges();
      expect(src()).toBe('/api/club-logos/541.png?size=64');
      expect(fetchLogo).toHaveBeenCalledExactlyOnceWith('/images/club-creation/logos/wolf/logo.svg');
      expect(decoded).toHaveBeenCalledTimes(2);
    } finally {
      vi.unstubAllGlobals();
    }
  });

});
