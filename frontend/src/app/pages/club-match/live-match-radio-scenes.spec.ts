
import { describe, expect, it } from 'vitest';

import type { TacticCode } from '../../core/club/club-api';

import {
  RADIO_SCENES,
  radioScenesForTactic,
} from './live-match-radio-scenes';

const TACTICS: readonly TacticCode[] = [
  'HIGH_PRESS',
  'COMPACT_DEFENSE',
  'WING_PLAY',
  'PATIENT_POSSESSION',
  'FAST_COUNTER',
  'BALANCED',
];

describe('Bibliothèque de scènes radio', () => {

  it('possède des identifiants uniques', () => {
    const ids = RADIO_SCENES.map(scene => scene.id);

    expect(new Set(ids).size).toBe(ids.length);
  });

  it('propose trois interventions par scène', () => {
    for (const scene of RADIO_SCENES) {
      expect(scene.beats).toHaveLength(3);

      for (const beat of scene.beats) {
        expect(beat.variants).toHaveLength(3);

        expect(
          beat.variants.every(text => text.trim().length > 0)
        ).toBe(true);
      }
    }
  });

  it('référence uniquement les acteurs autorisés', () => {

    const allowed = new Set([
      'team',
      'opponent',
      'defender',
      'midfielder',
      'attacker',
    ]);

    for (const scene of RADIO_SCENES) {
      for (const beat of scene.beats) {
        for (const text of beat.variants) {

          const variables = [
            ...text.matchAll(/\{([^}]+)\}/g),
          ].map(match => match[1]);

          expect(
            variables.every(variable =>
              allowed.has(variable)
            )
          ).toBe(true);
        }
      }
    }
  });

  it('propose des scènes pour chaque tactique', () => {

    for (const tactic of TACTICS) {
      expect(
        radioScenesForTactic(tactic).length
      ).toBeGreaterThanOrEqual(5);
    }
  });

  it('ne propose pas de pressing haut en défense compacte', () => {

    const scenes = radioScenesForTactic(
      'COMPACT_DEFENSE'
    );

    expect(
      scenes.some(scene => scene.id === 'high-press')
    ).toBe(false);

    expect(
      scenes.some(scene => scene.id === 'compact-block')
    ).toBe(true);
  });

  it('ne propose pas le bloc bas en pressing intense', () => {

    const scenes = radioScenesForTactic(
      'HIGH_PRESS'
    );

    expect(
      scenes.some(scene => scene.id === 'compact-block')
    ).toBe(false);

    expect(
      scenes.some(scene => scene.id === 'high-press')
    ).toBe(true);
  });
});
