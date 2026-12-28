import { type ClubPalette, isClubColor } from './club-palette';

export { loadGraphicImage as loadKitImage } from './graphic-image';
export type KitPalette = ClubPalette;

export const kitStyles = [
  'classique', 'rayures', 'diagonale', 'bande-laterale', 'bicolore',
  'bandes-horizontales', 'bande-centrale', 'chevron', 'damier', 'epaules-contrastees',
] as const;

export type KitStyle = (typeof kitStyles)[number];
const kitStyleIds: ReadonlySet<string> = new Set(kitStyles);

export function isKitStyle(value: string): value is KitStyle {
  return kitStyleIds.has(value);
}

export interface KitAssets {
  primaryMask: HTMLImageElement;
  secondaryMask: HTMLImageElement;
  detailsMask: HTMLImageElement;
  shadingOverlay: HTMLImageElement;
}
export interface LogoPosition { cx: number; cy: number; maxW: number; maxH: number; }

export type KitResolution = 256 | 1024;
const SIZE: KitResolution = 1024;
export const CLASSIC_LOGO: LogoPosition = { cx: 0.623, cy: 0.353, maxW: 0.102, maxH: 0.117 };

const fullMasks = new WeakMap<HTMLImageElement, Uint8ClampedArray>();
const thumbnailMasks = new WeakMap<HTMLImageElement, Uint8ClampedArray>();
function alphaOf(img: HTMLImageElement, size: KitResolution): Uint8ClampedArray {
  const alphaCache = size === SIZE ? fullMasks : thumbnailMasks;
  const old = alphaCache.get(img); if (old) return old;
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext('2d', { willReadFrequently: true })!;
  ctx.drawImage(img, 0, 0, size, size);
  const rgba = ctx.getImageData(0, 0, size, size).data;
  const a = new Uint8ClampedArray(size * size);
  for (let i = 0; i < a.length; i++) a[i] = rgba[i * 4 + 3];
  alphaCache.set(img, a);
  return a;
}

function hexRGB(value: string): [number, number, number] {
  if (!isClubColor(value)) throw new Error('Couleur de maillot invalide.');
  return [1, 3, 5].map(n => Number.parseInt(value.slice(n, n + 2), 16)) as [number, number, number];
}

interface ImageBounds { x: number; y: number; w: number; h: number; }
const boundsCache = new WeakMap<HTMLImageElement, ImageBounds | null>();

function visibleBounds(img: HTMLImageElement): ImageBounds | null {
  const cached = boundsCache.get(img);
  if (cached !== undefined) return cached;
  const tmp = document.createElement('canvas');
  tmp.width = img.naturalWidth; tmp.height = img.naturalHeight;
  const ctx = tmp.getContext('2d', { willReadFrequently: true })!;
  ctx.drawImage(img, 0, 0);
  const pixels = ctx.getImageData(0, 0, tmp.width, tmp.height).data;
  let x0 = tmp.width, y0 = tmp.height, x1 = -1, y1 = -1;
  for (let y = 0; y < tmp.height; y++) for (let x = 0; x < tmp.width; x++) {
    if (pixels[(y * tmp.width + x) * 4 + 3] > 8) {
      x0 = Math.min(x0, x); y0 = Math.min(y0, y);
      x1 = Math.max(x1, x); y1 = Math.max(y1, y);
    }
  }
  const bounds = x1 < 0 ? null : { x: x0, y: y0, w: x1 - x0 + 1, h: y1 - y0 + 1 };
  boundsCache.set(img, bounds);
  return bounds;
}

/**
 * Mélange EXACT : A_total = A_principale + A_secondaire + A_details.
 * Pour les bords antialiasés, les couleurs sont pondérées par leurs couvertures.
 * Pour une recoloration en direct, conserver assets et changer uniquement palette/logo.
 */
export function renderClassicKit(
  canvas: HTMLCanvasElement,
  assets: KitAssets,
  palette: KitPalette,
  logo: HTMLImageElement | null = null,
  logoPos: LogoPosition = CLASSIC_LOGO,
  size: KitResolution = SIZE,
): void {
  const colors = [hexRGB(palette.primary), hexRGB(palette.secondary), hexRGB(palette.details)];
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext('2d', { willReadFrequently: true })!;
  const masks = [alphaOf(assets.primaryMask, size), alphaOf(assets.secondaryMask, size), alphaOf(assets.detailsMask, size)];
  const out = ctx.createImageData(size, size);
  const alphaFinal = new Uint8ClampedArray(size * size);
  for (let i = 0; i < size * size; i++) {
    const a = masks[0][i], b = masks[1][i], c = masks[2][i];
    const coverage = a + b + c; // Thumbnail interpolation can round individual channels up.
    alphaFinal[i] = coverage;
    if (coverage === 0) continue;
    for (let k = 0; k < 3; k++) {
      out.data[i * 4 + k] = Math.round((colors[0][k] * a + colors[1][k] * b + colors[2][k] * c) / coverage);
    }
    out.data[i * 4 + 3] = coverage;
  }
  ctx.putImageData(out, 0, 0);
  if (logo) {
    const b = visibleBounds(logo);
    if (b) {
      const scale = Math.min(logoPos.maxW * size / b.w, logoPos.maxH * size / b.h);
      const w = b.w * scale, h = b.h * scale;
      ctx.drawImage(logo, b.x, b.y, b.w, b.h,
        logoPos.cx * size - w / 2, logoPos.cy * size - h / 2, w, h);
    }
  }
  // Lumière et plis aussi PAR-DESSUS le blason, pour un rendu cohérent.
  if (size === SIZE) ctx.drawImage(assets.shadingOverlay, 0, 0);
  else ctx.drawImage(assets.shadingOverlay, 0, 0, size, size);
  // Le contour alpha final ne dépend ni des logos ni de l'anti-aliasing des overlays.
  const finished = ctx.getImageData(0, 0, size, size);
  for (let i = 0; i < alphaFinal.length; i++) finished.data[i * 4 + 3] = alphaFinal[i];
  ctx.putImageData(finished, 0, 0);
}
