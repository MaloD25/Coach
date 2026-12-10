import type { StoredClubPalette } from '../../shared/kit/club-palette';
import type { KitStyle } from '../../shared/kit/kit-renderer';

export interface KitOffer {
  readonly id: KitStyle;
  readonly name: string;
  readonly price: number;
}

export type StoredKitPalette = StoredClubPalette;

export interface OwnedKit {
  readonly modelId: string;
  readonly palette: StoredKitPalette;
}

export interface ClubKitCollection {
  readonly owned: readonly OwnedKit[];
  readonly activeModelId: string;
  readonly balance: number;
}
