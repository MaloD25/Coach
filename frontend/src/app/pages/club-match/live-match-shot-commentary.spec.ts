
import { describe, expect, it } from 'vitest';

import {
  describeAttempt,
} from './live-match-shot-commentary';

describe('Commentaires radio des tirs', () => {

  it('utilise le vrai nom du tireur', () => {

    const text = describeAttempt(
      'SHOT',
      'Erling Haaland',
      42,
      28,
      5
    );

    expect(text).toContain('Erling Haaland');
    expect(text).not.toContain('{player}');
  });

  it('utilise le vrai nom du gardien', () => {

    const text = describeAttempt(
      'SAVE',
      'Thibaut Courtois',
      42,
      35,
      8
    );

    expect(text).toContain('Thibaut Courtois');
    expect(text).not.toContain('{player}');
  });

  it('conserve la même formulation après actualisation', () => {

    const first = describeAttempt(
      'SHOT', 'Michael Olise', 42, 55, 10
    );

    const second = describeAttempt(
      'SHOT', 'Michael Olise', 42, 55, 10
    );

    expect(first).toBe(second);
  });

  it('varie les formulations entre les occasions', () => {

    const comments = Array.from(
      { length: 30 },
      (_, index) => describeAttempt(
        'SHOT',
        'Erling Haaland',
        42,
        index + 1,
        index
      )
    );

    expect(
      new Set(comments).size
    ).toBeGreaterThanOrEqual(6);
  });

  it('varie également les arrêts', () => {

    const comments = Array.from(
      { length: 30 },
      (_, index) => describeAttempt(
        'SAVE',
        'Thibaut Courtois',
        42,
        index + 1,
        index
      )
    );

    expect(
      new Set(comments).size
    ).toBeGreaterThanOrEqual(6);
  });
});
