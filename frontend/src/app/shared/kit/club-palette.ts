export interface ClubPalette {
  primary: string;
  secondary: string;
  details: string;
}

export const paletteChannels = ['primary', 'secondary', 'details'] as const;

export function isClubColor(value: unknown): value is string {
  return typeof value === 'string' && value.length === 7 && /^#[0-9a-f]{6}$/i.test(value);
}

export interface StoredClubPalette {
  readonly primaryColor: string;
  readonly secondaryColor: string;
  readonly detailColor: string;
}

export function previewPalette(palette: StoredClubPalette): ClubPalette;
export function previewPalette(palette: StoredClubPalette | null | undefined): ClubPalette | undefined;
export function previewPalette(palette: StoredClubPalette | null | undefined): ClubPalette | undefined {
  return palette ? {
    primary: palette.primaryColor,
    secondary: palette.secondaryColor,
    details: palette.detailColor,
  } : undefined;
}
