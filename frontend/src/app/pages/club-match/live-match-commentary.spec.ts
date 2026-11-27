
import { describe, expect, it } from 'vitest';

import {
  generateAmbientComments,
  type CommentaryContext,
} from './live-match-commentary';

const context: CommentaryContext = {
  matchId: 42,
  minute: 90,
  homeTeam: 'FC doudou',
  awayTeam: 'Union Nord',
  playerAtHome: true,
  tacticCode: 'COMPACT_DEFENSE',
  events: [],
};

describe('generateAmbientComments', () => {

  it('respecte la tactique bloc bas', () => {

    const comments = generateAmbientComments(context);

    const ownComments = comments.filter(
      comment => comment.side === 'home'
    );

    expect(ownComments.length).toBeGreaterThan(0);

    const text = ownComments
      .map(comment => comment.text)
      .join(' ')
      .toLowerCase();

    expect(text).not.toContain('pressing haut');
    expect(text).not.toContain('pression très haute');
    expect(text).not.toContain('camp adverse');
  });

  it('génère des commentaires reproductibles', () => {

    const first = generateAmbientComments(context);
    const second = generateAmbientComments(context);

    expect(first).toEqual(second);
    expect(first).toHaveLength(29);

    const partial = generateAmbientComments({
      ...context,
      minute: 45,
    });

    expect(partial).toEqual(
      first.filter(comment => comment.minute <= 45)
    );
  });

  it('évite les minutes des véritables événements', () => {

    const comments = generateAmbientComments({
      ...context,
      events: [
        {
          minute: 12,
          side: 'HOME',
          type: 'GOAL',
          playerId: 3,
          incomingPlayerId: null,
        },
        {
          minute: 18,
          side: 'AWAY',
          type: 'SAVE',
          playerId: 101,
          incomingPlayerId: null,
        },
      ],
    });

    expect(
      comments.some(comment => comment.minute === 12)
    ).toBe(false);

    expect(
      comments.some(comment => comment.minute === 18)
    ).toBe(false);

    expect(comments).toHaveLength(27);
  });

  it('utilise la tactique du club même à l’extérieur', () => {

    const comments = generateAmbientComments({
      ...context,
      playerAtHome: false,
      tacticCode: 'HIGH_PRESS',
    });

    const ownComments = comments.filter(
      comment => comment.side === 'away'
    );

    expect(ownComments.length).toBeGreaterThan(0);

    expect(
      ownComments.every(comment =>
        comment.text.startsWith('Union Nord ')
      )
    ).toBe(true);

    expect(
      ownComments.some(comment =>
        comment.text.includes('pressing')
        || comment.text.includes('pression')
        || comment.text.includes('récupérer')
      )
    ).toBe(true);
  });
});
