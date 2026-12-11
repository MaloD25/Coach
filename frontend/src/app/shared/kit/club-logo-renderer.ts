import { type ClubPalette, isClubColor, paletteChannels } from './club-palette';
import { decodeImage, loadGraphicImage } from './graphic-image';

const ROOT = '/images/club-creation/logos';
const SVG_NS = 'http://www.w3.org/2000/svg';
const LEGACY = new Map([
  ['lion', 'logo-01-lion.png'],
  ['montagne', 'logo-02-montagne.png'],
  ['tour', 'logo-03-tour.png'],
]);

export const recolorableClubLogoIds = [
  'burger', 'dragon', 'eagle', 'flip-flop', 'hk', 'kingfisher', 'lion-royal', 'v', 'wolf',
] as const;

const vectorIds: ReadonlySet<string> = new Set(recolorableClubLogoIds);

export function customClubLogoUrl(id: string | null | undefined): string | null {
  if (!id) return null;
  const legacy = LEGACY.get(id);
  if (legacy) return `${ROOT}/${legacy}`;
  return vectorIds.has(id) ? `${ROOT}/${id}/logo.svg` : null;
}

function hasAttributes(element: Element, names: readonly string[]): boolean {
  return element.attributes.length === names.length && names.every(name => element.hasAttribute(name));
}

/** Accept only the three static paths used by the bundled artwork. */
export function recolorClubLogoSvg(source: string, palette: ClubPalette): string {
  const colors = paletteChannels.map(channel => palette[channel]);
  if (!colors.every(isClubColor)) throw new Error('Palette de blason invalide.');
  if (source.includes('<!')) throw new Error('Structure SVG non prise en charge.');

  const root = new DOMParser().parseFromString(source, 'image/svg+xml').documentElement;
  if (!root.matches('svg') || root.namespaceURI !== SVG_NS
    || !hasAttributes(root, ['xmlns', 'width', 'height', 'viewBox'])
    || root.getAttribute('width') !== '1024' || root.getAttribute('height') !== '1024'
    || root.getAttribute('viewBox') !== '0 0 1024 1024' || root.children.length !== 3) {
    throw new Error('Structure SVG non prise en charge.');
  }

  const layers = paletteChannels.map((channel, index) => {
    const group = root.children[index];
    const path = group.firstElementChild;
    const transform = group.getAttribute('transform') ?? '';
    const geometry = path?.getAttribute('d') ?? '';
    if (group.localName !== 'g' || group.namespaceURI !== SVG_NS || group.children.length !== 1
      || !hasAttributes(group, ['id', 'fill', 'transform']) || group.getAttribute('id') !== channel
      || !isClubColor(group.getAttribute('fill'))
      || !/^translate\(\d+(?:\.\d+)? \d+(?:\.\d+)?\) scale\(\d+(?:\.\d+)?\)$/.test(transform)
      || path?.localName !== 'path' || path.namespaceURI !== SVG_NS || path.children.length !== 0
      || !hasAttributes(path, ['fill-rule', 'd']) || path.getAttribute('fill-rule') !== 'evenodd'
      || !/^M[MLCQAZHVSTmlcqazhvst0-9., +\-\s]+$/.test(geometry)) {
      throw new Error('Calque SVG non pris en charge.');
    }
    return `<g fill="${colors[index]}" transform="${transform}"><path fill-rule="evenodd" d="${geometry}"/></g>`;
  });

  return `<svg xmlns="${SVG_NS}" width="1024" height="1024" viewBox="0 0 1024 1024">${layers.join('')}</svg>`;
}

const sources = new Map<string, Promise<string>>();
// Keep recent palettes shared across previews without retaining every color-picker change.
const MAX_RECOLORED_IMAGES = 18;
const recoloredImages = new Map<string, Promise<HTMLImageElement>>();

export function supportsClubLogoPalette(id: string | null | undefined): boolean {
  return id != null && vectorIds.has(id);
}

export async function renderClubLogo(id: string, palette: ClubPalette): Promise<HTMLImageElement> {
  const url = customClubLogoUrl(id);
  if (!url || !supportsClubLogoPalette(id)) throw new Error('Blason personnalisable inconnu.');

  const colors = paletteChannels.map(channel => palette[channel]);
  if (!colors.every(isClubColor)) throw new Error('Palette de blason invalide.');
  const key = id + colors.join('').toLowerCase();
  const cached = recoloredImages.get(key);
  if (cached) {
    recoloredImages.delete(key);
    recoloredImages.set(key, cached);
    return cached;
  }

  let source = sources.get(id);
  if (!source) {
    source = fetch(url).then(response => {
      if (!response.ok) throw new Error('Blason indisponible.');
      return response.text();
    }).catch(error => {
      sources.delete(id);
      throw error;
    });
    sources.set(id, source);
  }

  const snapshot = { primary: colors[0], secondary: colors[1], details: colors[2] };
  const image = source.then(svg => {
    const rendered = recolorClubLogoSvg(svg, snapshot);
    return decodeImage(`data:image/svg+xml,${encodeURIComponent(rendered)}`);
  }).catch(error => {
    if (recoloredImages.get(key) === image) recoloredImages.delete(key);
    throw error;
  });
  recoloredImages.set(key, image);
  if (recoloredImages.size > MAX_RECOLORED_IMAGES) {
    const oldest = recoloredImages.keys().next();
    if (!oldest.done) recoloredImages.delete(oldest.value);
  }
  return image;
}

export function loadClubLogoImage(
  id: string | null | undefined,
  palette: ClubPalette | undefined,
  loadImage = loadGraphicImage,
): Promise<HTMLImageElement | null> {
  const url = customClubLogoUrl(id);
  if (!id || !url) return Promise.resolve(null);
  return palette && supportsClubLogoPalette(id) ? renderClubLogo(id, palette) : loadImage(url);
}
