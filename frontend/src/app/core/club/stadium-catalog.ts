export type StadiumLevel = 1 | 2 | 3 | 4 | 5;

export interface StadiumDefinition {
  readonly level: StadiumLevel;
  readonly name: string;
  readonly capacity: number;
  readonly image: string;
}

const IMAGE_DIRECTORY =
  '/images/club-life/stadiums/';

export const STADIUM_CATALOG: Readonly<
  Record<StadiumLevel, StadiumDefinition>
> = {
  1: {
    level: 1,
    name: 'Stade municipal',
    capacity: 1000,
    image: IMAGE_DIRECTORY + 'stadium-level-1.webp',
  },
  2: {
    level: 2,
    name: 'Stade local',
    capacity: 5000,
    image: IMAGE_DIRECTORY + 'stadium-level-2.webp',
  },
  3: {
    level: 3,
    name: 'Stade régional',
    capacity: 15000,
    image: IMAGE_DIRECTORY + 'stadium-level-3.webp',
  },
  4: {
    level: 4,
    name: 'Stade professionnel',
    capacity: 35000,
    image: IMAGE_DIRECTORY + 'stadium-level-4.webp',
  },
  5: {
    level: 5,
    name: 'Stade international',
    capacity: 70000,
    image: IMAGE_DIRECTORY + 'stadium-level-5.webp',
  },
};

// Prix provisoires des améliorations de stade.
export const STADIUM_UPGRADE_PRICES: Readonly<
  Record<StadiumLevel, number>
> = {
  1: 0,
  2: 2000,
  3: 4000,
  4: 8000,
  5: 16000,
};

// Niveau temporaire pour la validation visuelle.
export const DEMO_STADIUM_LEVEL: StadiumLevel = 4;