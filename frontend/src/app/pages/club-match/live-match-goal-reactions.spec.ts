
import { describe, expect, it } from 'vitest';

import type {
  LiveMatchKickoff,
  LiveMatchProgress,
  LiveMatchEvent,
} from '../../core/calendar/live-match-api';

import { generateGoalReactions } from './live-match-goal-reactions';

const kickoff: LiveMatchKickoff = {
  fixture: {
    matchId: 42,
    competitionCode: 'PILOT_LEAGUE',
    competitionName: 'Championnat',
    round: 1,
    scheduledOn: '2026-09-09',
    homeTeam: 'FC doudou',
    awayTeam: 'FC Montferrand',
    playerAtHome: true,
    homeGoals: null,
    awayGoals: null,
  },
  home: { squad: [], starterIds: [] },
  away: { squad: [], starterIds: [] },
  minute: 0,
  homeGoals: 0,
  awayGoals: 0,
  tacticCode: 'HIGH_PRESS',
};

function goal(
  minute: number,
  side: 'HOME' | 'AWAY',
): LiveMatchEvent {
  return {
    minute,
    side,
    type: 'GOAL',
    playerId: side === 'HOME' ? 3 : 101,
    incomingPlayerId: null,
  };
}

function progressAt(
  minute: number,
  events: LiveMatchEvent[],
): LiveMatchProgress {
  return {
    minute,
    homeGoals: events.filter(
      event => event.type === 'GOAL'
        && event.side === 'HOME'
        && event.minute <= minute
    ).length,
    awayGoals: events.filter(
      event => event.type === 'GOAL'
        && event.side === 'AWAY'
        && event.minute <= minute
    ).length,
    finished: minute === 90,
    events,
    homeLineup: {
      starterIds: [],
      benchIds: [],
      substitutionsRemaining: 5,
    },
    awayLineup: {
      starterIds: [],
      benchIds: [],
      substitutionsRemaining: 5,
    },
  };
}

describe('Réactions contextuelles aux buts', () => {

  it('reconstruit le score à chaque but', () => {
    const events = [
      goal(33, 'HOME'),
      goal(41, 'HOME'),
      goal(89, 'HOME'),
    ];

    const reactions = generateGoalReactions(
      kickoff,
      progressAt(90, events)
    );

    expect(reactions).toHaveLength(3);
    expect(reactions[0].text).toContain('1-0');
    expect(reactions[1].text).toContain('2-0');
    expect(reactions[2].text).toContain('3-0');
    expect(reactions[2].text).toContain(
      'dernières minutes'
    );
  });

  it('reconnaît une égalisation', () => {
    const reactions = generateGoalReactions(
      kickoff,
      progressAt(50, [
        goal(12, 'HOME'),
        goal(45, 'AWAY'),
      ])
    );

    expect(reactions[1].text).toContain('1-1');
    expect(reactions[1].side).toBe('away');
    expect(
      /égalité|relancé|rec(o|olle)/i.test(reactions[1].text)
    ).toBe(true);
  });

  it('conserve les réactions après actualisation', () => {
    const events = [
      goal(17, 'HOME'),
      goal(60, 'AWAY'),
    ];

    const before = generateGoalReactions(
      kickoff,
      progressAt(30, events.slice(0, 1))
    );

    const after = generateGoalReactions(
      kickoff,
      progressAt(90, events)
    );

    expect(after[0]).toEqual(before[0]);
  });

  it('ignore les tirs et les arrêts', () => {
    const events: LiveMatchEvent[] = [
      {
        minute: 20,
        side: 'HOME',
        type: 'SHOT',
        playerId: 3,
        incomingPlayerId: null,
      },
      {
        minute: 24,
        side: 'AWAY',
        type: 'SAVE',
        playerId: 101,
        incomingPlayerId: null,
      },
    ];

    expect(
      generateGoalReactions(
        kickoff,
        progressAt(30, events)
      )
    ).toHaveLength(0);
  });
});
