
import { describe, expect, it } from 'vitest';

import type {
  LiveMatchKickoff,
  LiveMatchEvent,
} from '../../core/calendar/live-match-api';

import {
  playersOnPitchAt,
  commentaryRole,
  selectCommentaryPlayer,
} from './live-match-commentary-players';

const kickoff = {
  home: {
    starterIds: [1, 2, 3],
    squad: [
      {
        id: 1,
        name: 'Rüdiger',
        position: 'DC',
        overallRating: 88,
        cardTier: 'STAR',
      },
      {
        id: 2,
        name: 'Barcola',
        position: 'AG',
        overallRating: 84,
        cardTier: 'TITULAIRE',
      },
      {
        id: 3,
        name: 'Vitinha',
        position: 'MC',
        overallRating: 87,
        cardTier: 'STAR',
      },
      {
        id: 4,
        name: 'Doué',
        position: 'AG',
        overallRating: 83,
        cardTier: 'TITULAIRE',
      },
    ],
  },
  away: {
    starterIds: [],
    squad: [],
  },
} as unknown as LiveMatchKickoff;

const events: LiveMatchEvent[] = [
  {
    minute: 65,
    side: 'HOME',
    type: 'SUBSTITUTION',
    playerId: 2,
    incomingPlayerId: 4,
  },
];

describe('Joueurs des commentaires radio', () => {

  it('retrouve les titulaires avant le remplacement', () => {

    const players = playersOnPitchAt(
      kickoff,
      events,
      'home',
      50,
    );

    expect(players.map(player => player.name)).toEqual([
      'Rüdiger',
      'Barcola',
      'Vitinha',
    ]);
  });

  it('ne cite plus le joueur remplacé après sa sortie', () => {

    const players = playersOnPitchAt(
      kickoff,
      events,
      'home',
      70,
    );

    expect(players.map(player => player.name)).toEqual([
      'Rüdiger',
      'Doué',
      'Vitinha',
    ]);

    expect(
      players.some(player => player.name === 'Barcola')
    ).toBe(false);
  });

  it('ne modifie pas la composition initiale', () => {

    playersOnPitchAt(kickoff, events, 'home', 80);

    expect(kickoff.home.starterIds).toEqual([1, 2, 3]);
  });

  it('identifie correctement les rôles', () => {

    expect(commentaryRole('DC')).toBe('defender');
    expect(commentaryRole('MC')).toBe('midfielder');
    expect(commentaryRole('AG')).toBe('attacker');
    expect(commentaryRole('G')).toBe('goalkeeper');
  });

  it('sélectionne uniquement un joueur adapté', () => {

    const players = playersOnPitchAt(
      kickoff,
      events,
      'home',
      70,
    );

    const attacker = selectCommentaryPlayer(
      players,
      'attacker',
      42,
    );

    expect(attacker?.name).toBe('Doué');
  });

  it('reste déterministe', () => {

    const players = playersOnPitchAt(
      kickoff,
      events,
      'home',
      50,
    );

    const first = selectCommentaryPlayer(
      players,
      'midfielder',
      99,
    );

    const second = selectCommentaryPlayer(
      players,
      'midfielder',
      99,
    );

    expect(first).toEqual(second);
  });

  it('ne choisit pas un rôle absent du terrain', () => {

    const players = playersOnPitchAt(
      kickoff,
      events,
      'home',
      50,
    );

    expect(
      selectCommentaryPlayer(players, 'goalkeeper', 42)
    ).toBeNull();
  });
  it('conserve un joueur ayant reçu un premier carton jaune', () => {

    const disciplinaryEvents: LiveMatchEvent[] = [
      {
        minute: 25,
        side: 'HOME',
        type: 'YELLOW_CARD',
        playerId: 2,
        incomingPlayerId: null,
      },
    ];

    const players = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      40,
    );

    expect(players.map(player => player.id))
      .toEqual([1, 2, 3]);
  });
  it('ne cite plus un joueur après un carton rouge', () => {

    const disciplinaryEvents: LiveMatchEvent[] = [
      {
        minute: 38,
        side: 'HOME',
        type: 'RED_CARD',
        playerId: 2,
        incomingPlayerId: null,
      },
    ];

    const before = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      37,
    );

    const after = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      38,
    );

    expect(before.map(player => player.id))
      .toEqual([1, 2, 3]);

    expect(after.map(player => player.id))
      .toEqual([1, 3]);
  });

  it('retire un joueur ayant reçu un deuxième carton jaune', () => {

    const disciplinaryEvents: LiveMatchEvent[] = [
      {
        minute: 20,
        side: 'HOME',
        type: 'YELLOW_CARD',
        playerId: 3,
        incomingPlayerId: null,
      },
      {
        minute: 65,
        side: 'HOME',
        type: 'SECOND_YELLOW_CARD',
        playerId: 3,
        incomingPlayerId: null,
      },
    ];

    const before = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      60,
    );

    const after = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      70,
    );

    expect(before.map(player => player.id))
      .toEqual([1, 2, 3]);

    expect(after.map(player => player.id))
      .toEqual([1, 2]);
  });
  it('gère une expulsion après un remplacement', () => {

    const disciplinaryEvents: LiveMatchEvent[] = [
      {
        minute: 45,
        side: 'HOME',
        type: 'SUBSTITUTION',
        playerId: 2,
        incomingPlayerId: 4,
      },
      {
        minute: 75,
        side: 'HOME',
        type: 'RED_CARD',
        playerId: 4,
        incomingPlayerId: null,
      },
    ];

    const before = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      60,
    );

    const after = playersOnPitchAt(
      kickoff,
      disciplinaryEvents,
      'home',
      80,
    );

    expect(before.map(player => player.id))
      .toEqual([1, 4, 3]);

    expect(after.map(player => player.id))
      .toEqual([1, 3]);

    // La composition du coup d'envoi reste intacte.
    expect(kickoff.home.starterIds)
      .toEqual([1, 2, 3]);
  });
});
