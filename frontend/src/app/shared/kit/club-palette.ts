export interface ClubPalette {
  primary: string;
  secondary: string;
  details: string;
}

export const paletteChannels = ['primary', 'secondary', 'details'] as const;

export function isClubColor(value: unknown): value is string {
  return typeof value === 'string' && value.length === 7 && /^#[0-9a-f]{6}$/i.test(value);
}
