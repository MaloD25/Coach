import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderClassicKit } from './kit-renderer';

describe('renderClassicKit', () => {
  const palette = { primary: '#ff0000', secondary: '#00ff00', details: '#0000ff' };

  afterEach(() => vi.restoreAllMocks());

  function setup() {
    const canvas = document.createElement('canvas');
    const image = () => new Image();
    const assets = {
      primaryMask: image(), secondaryMask: image(), detailsMask: image(), shadingOverlay: image(),
    };
    const pixels = (size: number) => ({ data: new Uint8ClampedArray(size * size * 4) });
    const drawImage = vi.fn();
    const putImageData = vi.fn();
    const getImageData = vi.fn((_x: number, _y: number, size: number) => {
      const result = pixels(size);
      const source = drawImage.mock.lastCall?.[0];
      if (source === assets.primaryMask) result.data[3] = 128;
      if (source === assets.secondaryMask) result.data[3] = 64;
      if (source === assets.detailsMask) result.data[7] = 255;
      if (source === assets.shadingOverlay) result.data.fill(255);
      if (size === 3) result.data[19] = 255;
      return result;
    });
    const context = { createImageData: pixels, getImageData, drawImage, putImageData };
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext')
      .mockReturnValue(context as unknown as CanvasRenderingContext2D);
    return { canvas, assets, drawImage, putImageData };
  }

  it('refuse une couleur invalide avant de peindre', () => {
    const { canvas, assets, drawImage } = setup();
    expect(() => renderClassicKit(canvas, assets, { ...palette, primary: '#123' }))
      .toThrow('Couleur de maillot invalide');
    expect(drawImage).not.toHaveBeenCalled();
  });

  it('pondère les masques et rétablit la transparence après les ombres', () => {
    const { canvas, assets, putImageData, drawImage } = setup();
    renderClassicKit(canvas, assets, palette, null, undefined, 256);
    const [colors, finished] = putImageData.mock.calls.map(([frame]) => frame.data);
    expect([...colors.slice(0, 8)]).toEqual([170, 85, 0, 192, 0, 0, 255, 255]);
    expect([finished[3], finished[7], finished[11]]).toEqual([192, 255, 0]);
    expect(drawImage).toHaveBeenLastCalledWith(assets.shadingOverlay, 0, 0, 256, 256);
    drawImage.mockClear();
    renderClassicKit(canvas, assets, palette, null, undefined, 256);
    expect(drawImage).toHaveBeenCalledTimes(1);
    renderClassicKit(canvas, assets, palette);
    expect(drawImage).toHaveBeenCalledWith(assets.primaryMask, 0, 0, 1024, 1024);
    expect(drawImage).toHaveBeenLastCalledWith(assets.shadingOverlay, 0, 0);
  });

  it.each([2, 3])('ignore un blason vide ou centre sa partie visible (%i px)', size => {
    const { canvas, assets, drawImage } = setup();
    const logo = new Image();
    Object.defineProperties(logo, { naturalWidth: { value: size }, naturalHeight: { value: size } });
    const position = { cx: 0.5, cy: 0.5, maxW: 0.25, maxH: 0.5 };
    renderClassicKit(canvas, assets, palette, logo, position, 256);
    drawImage.mockClear();
    renderClassicKit(canvas, assets, palette, logo, position, 256);
    if (size === 2) expect(drawImage).toHaveBeenCalledTimes(1);
    else expect(drawImage).toHaveBeenCalledWith(logo, 1, 1, 1, 1, 96, 96, 64, 64);
  });
});
