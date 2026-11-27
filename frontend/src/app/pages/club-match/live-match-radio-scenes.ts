import type { TacticCode } from '../../core/club/club-api';
import radioScenesData from './live-match-radio-scenes.json';

export interface RadioBeat {
  readonly label: string;
  readonly variants: readonly [string, string, string];
}

export interface RadioScene {
  readonly id: string;
  readonly tactics: 'ALL' | readonly TacticCode[];
  readonly beats: readonly [RadioBeat, RadioBeat, RadioBeat];
}

/**
 * Variables disponibles dans les commentaires :
 *
 * {team}       Nom de l'équipe qui joue l'action
 * {opponent}   Nom de l'équipe adverse
 * {defender}   Défenseur présent sur le terrain
 * {midfielder} Milieu présent sur le terrain
 * {attacker}   Attaquant présent sur le terrain
 *
 * Chaque scène raconte une action sur trois temps.
 * Chaque temps possède exactement trois variantes.
 *
 * Aucun but, carton ou corner n'est inventé ici.
 */

function asTriple<T>(
  values: readonly T[],
  context: string,
): readonly [T, T, T] {
  const [first, second, third] = values;

  if (
    values.length !== 3 ||
    first === undefined ||
    second === undefined ||
    third === undefined
  ) {
    throw new Error(
      `${context} doit contenir exactement trois éléments.`,
    );
  }

  return [first, second, third];
}

function parseTactic(value: string): TacticCode {
  switch (value) {
    case 'BALANCED':
    case 'HIGH_PRESS':
    case 'COMPACT_DEFENSE':
    case 'WING_PLAY':
    case 'PATIENT_POSSESSION':
    case 'FAST_COUNTER':
      return value;

    default:
      throw new Error(
        `Tactique radio inconnue : ${value}`,
      );
  }
}

function parseTactics(
  value: string | readonly string[],
): RadioScene['tactics'] {
  if (typeof value === 'string') {
    if (value === 'ALL') {
      return 'ALL';
    }

    throw new Error(
      `Configuration de tactique radio invalide : ${value}`,
    );
  }

  return value.map(parseTactic);
}

export const RADIO_SCENES: readonly RadioScene[] =
  radioScenesData.map(scene => {
    const beats = scene.beats.map(
      (beat): RadioBeat => ({
        label: beat.label,
        variants: asTriple(
          beat.variants,
          `${scene.id} / ${beat.label}`,
        ),
      }),
    );

    return {
      id: scene.id,
      tactics: parseTactics(scene.tactics),
      beats: asTriple(beats, scene.id),
    };
  });

export function radioScenesForTactic(
  tactic: TacticCode,
): readonly RadioScene[] {
  return RADIO_SCENES.filter(scene =>
    scene.tactics === 'ALL' ||
    scene.tactics.includes(tactic)
  );
}