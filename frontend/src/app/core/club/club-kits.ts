import type { KitStyle } from '../../shared/kit/kit-renderer';

export interface KitOffer {
  readonly id: KitStyle;
  readonly name: string;
  readonly price: number;
}

export interface StoredKitPalette {
  readonly primaryColor: string;
  readonly secondaryColor: string;
  readonly detailColor: string;
}

export interface ClubKitCollection {
  readonly owned: readonly { readonly modelId: string; readonly palette: StoredKitPalette }[];
  readonly activeModelId: string;
  readonly balance: number;
}
