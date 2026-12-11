export function decodeImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error('Ressource graphique indisponible.'));
    image.src = src;
  });
}

export function createGraphicImageLoader(decode = decodeImage): typeof decodeImage {
  const images = new Map<string, Promise<HTMLImageElement>>();

  return src => {
    const cached = images.get(src);
    if (cached) return cached;

    const request = decode(src).catch(error => {
      images.delete(src);
      throw error;
    });
    images.set(src, request);
    return request;
  };
}

export const loadGraphicImage = createGraphicImageLoader();
