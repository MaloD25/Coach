import { Component, computed, input } from '@angular/core';
import type { PublishedBallonOr } from '../../../core/calendar/ballon-or';
import { ballonOrCard, BALLON_OR_TROPHIES, formatBallonOrNumber } from '../../../core/calendar/ballon-or-presentation';
import { ClubLogo } from '../../../shared/components/club-logo/club-logo';
import { PlayerCard } from '../../../shared/components/player-card/player-card';

@Component({
  selector: 'app-club-journal-ballon-or',
  imports: [ClubLogo, PlayerCard],
  templateUrl: './club-journal-ballon-or.html',
  styleUrl: './club-journal-ballon-or.css',
})
export class ClubJournalBallonOr {
  readonly award = input.required<PublishedBallonOr>();

  protected readonly season = computed(() => {
    const year = Number(this.award().startsOn.slice(0, 4));
    return `${year}/${year + 1}`;
  });
  protected readonly podium = computed(() =>
    [...(this.award().snapshot?.podium ?? [])].sort((a, b) => a.rank - b.rank)
  );
  protected readonly winner = computed(() => this.podium().find(place => place.rank === 1));
  protected readonly winnerCard = computed(() => {
    const winner = this.winner();
    return winner ? ballonOrCard(winner) : null;
  });
  protected readonly competitions = computed(() => this.winner()?.byCompetition.flatMap(line =>
    line.appearances > 0 && line.competition ? [{ ...line, name: line.competition.name }] : []
  ) ?? []);
  protected readonly formatNumber = formatBallonOrNumber;
  protected readonly trophies = BALLON_OR_TROPHIES;
}
