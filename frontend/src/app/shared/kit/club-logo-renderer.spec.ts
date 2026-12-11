import { vi } from 'vitest';
import { customClubLogoUrl, recolorClubLogoSvg, renderClubLogo } from './club-logo-renderer';
import { isKitStyle, kitStyles } from './kit-renderer';

const palette = { primary: '#123456', secondary: '#abcdef', details: '#ffff00' };
const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">'
  + ['primary', 'secondary', 'details'].map(id =>
    `<g id="${id}" fill="#124b35" transform="translate(0 0) scale(1)"><path fill-rule="evenodd" d="M0 0L10 10Z"/></g>`
  ).join('') + '</svg>';

describe('Rendu des blasons', () => {
  it('conserve les anciens identifiants et refuse les chemins arbitraires', () => {
    expect(customClubLogoUrl('lion')).toContain('logo-01-lion.png');
    expect(customClubLogoUrl('montagne')).toContain('logo-02-montagne.png');
    expect(customClubLogoUrl('tour')).toContain('logo-03-tour.png');
    expect(customClubLogoUrl('wolf')).toContain('/wolf/logo.svg');
    expect(customClubLogoUrl('../wolf')).toBeNull();
    expect(customClubLogoUrl('constructor')).toBeNull();
    expect(kitStyles).toHaveLength(10);
    expect(kitStyles.every(isKitStyle)).toBe(true);
    expect(isKitStyle('../classique')).toBe(false);
  });

  it('applique chaque couleur à son seul calque', () => {
    const result = recolorClubLogoSvg(svg, palette);
    expect(result.match(/fill="[^"]+"/g)).toEqual([
      'fill="#123456"', 'fill="#abcdef"', 'fill="#ffff00"',
    ]);
    const updated = recolorClubLogoSvg(svg, { ...palette, secondary: '#010203' });
    expect(updated).toBe(result.replace('#abcdef', '#010203'));
  });

  it('partage la source SVG et le d?codage pour une m?me palette', async () => {
    const fetchLogo = vi.fn(async () => new Response(svg));
    const decoded = vi.fn();
    class TestImage {
      onload?: () => void;

      set src(url: string) {
        decoded(url);
        this.onload?.();
      }
    }

    vi.stubGlobal('fetch', fetchLogo);
    vi.stubGlobal('Image', TestImage);
    try {
      const other = { ...palette, details: '#ffff01' };
      const [first, second, third] = await Promise.all([
        renderClubLogo('hk', palette),
        renderClubLogo('hk', other),
        renderClubLogo('hk', palette),
      ]);
      expect(first).toBe(third);
      expect(first).not.toBe(second);
      expect(fetchLogo).toHaveBeenCalledExactlyOnceWith(customClubLogoUrl('hk'));
      expect(decoded).toHaveBeenCalledTimes(2);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it.each(['red', '#123', '#123456\n', 'url(#layer)'])('refuse la couleur %j', color => {
    expect(() => recolorClubLogoSvg(svg, { ...palette, primary: color })).toThrow();
  });

  it.each([
    svg.replace('</svg>', '<script/></svg>'),
    svg.replace('<path ', '<path onload="handler()" '),
    svg.replace('<path ', '<path style="fill:red" '),
    svg.replace('<path ', '<path href="/image.svg" '),
    svg.replace('id="secondary"', 'id="primary"'),
    '<!DOCTYPE svg>' + svg,
  ])('refuse les structures hors contrat', invalid => {
    expect(() => recolorClubLogoSvg(invalid, palette)).toThrow();
  });
});
