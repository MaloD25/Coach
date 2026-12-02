export type StadiumLevel = 1 | 2 | 3 | 4 | 5;

export interface StadiumDefinition {
  readonly level: StadiumLevel;
  readonly name: string;
  readonly capacity: number;
  readonly price: number;
}

export interface ClubStadium {
  readonly stadiumName: string;
  readonly current: StadiumDefinition;
  readonly nextUpgrade: StadiumDefinition | null;
  readonly balance: number;
}

export function stadiumImage(level: StadiumLevel): string {
  return `/images/club-life/stadiums/stadium-level-${level}.webp`;
}
