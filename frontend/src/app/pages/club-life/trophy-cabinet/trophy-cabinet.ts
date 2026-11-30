import {
  Component,
  computed,
  input,
} from '@angular/core';

export interface TrophyCounts {
  readonly championsLeague: number;
  readonly europaLeague: number;
  readonly league: number;
  readonly nationalCup: number;
}

interface TrophySlot {
  readonly id: string;
  readonly name: string;
  readonly image: string | null;
  readonly count: number | null;
}

const IMAGE_DIRECTORY = '/images/club-life/';

const LEAGUE_TROPHIES: Readonly<
  Partial<Record<string, string>>
> = {
  France: 'trophy-france.webp',
  Angleterre: 'trophy-england.webp',
  Espagne: 'trophy-spain.webp',
  Allemagne: 'trophy-germany.webp',
  Italie: 'trophy-italy.webp',
};

@Component({
  selector: 'app-trophy-cabinet',
  imports: [],
  templateUrl: './trophy-cabinet.html',
  styleUrl: './trophy-cabinet.css',
})
export class TrophyCabinet {

  readonly country = input.required<string>();

  readonly logoUrl = input<string | null>(null);

  readonly counts = input.required<TrophyCounts | null>();
  readonly leagueTrophyImage = computed(() => {

    const filename =
      LEAGUE_TROPHIES[this.country()];

    return filename
      ? IMAGE_DIRECTORY + filename
      : null;
  });

  readonly trophies = computed<readonly TrophySlot[]>(() => {

    const counts = this.counts();

    return [
      {
        id: 'champions-league',
        name: 'Ligue des champions',
        image: IMAGE_DIRECTORY + 'trophy-champions-league.webp',
        count: counts?.championsLeague ?? null,
      },
      {
        id: 'league',
        name: 'Ligue pilote',
        image: this.leagueTrophyImage(),
        count: counts?.league ?? null,
      },
      {
        id: 'europa-league',
        name: 'Ligue Europa',
        image: IMAGE_DIRECTORY + 'trophy-europa-league.webp',
        count: counts?.europaLeague ?? null,
      },
      {
        id: 'national-cup',
        name: 'Coupe nationale',
        image: IMAGE_DIRECTORY + 'trophy-national-cup.webp',
        count: counts?.nationalCup ?? null,
      },
    ];
  });
}