
import type {
  LiveMatchEvent,
} from '../../core/calendar/live-match-api';

type AttemptType = Extract<
  LiveMatchEvent['type'],
  'SHOT' | 'SAVE'
>;

/**
 * SHOT : tentative non cadrée dans le moteur actuel.
 * SAVE : véritable arrêt du gardien.
 *
 * Ces textes ne créent aucun nouvel événement.
 */

const MISSED_SHOTS: readonly string[] = [
  '{player} prend sa chance... ça passe à côté !',
  '{player} arme sa frappe, mais le cadre se dérobe.',
  'Oh, {player} ! Cette tentative ne trouve pas le cadre.',
  '{player} déclenche une frappe, mais ça manque de précision.',
  'La tentative de {player} passe hors du cadre !',
  '{player} tente sa chance... le gardien ne sera pas inquiété.',
  'Ça part du pied de {player}, mais ce n’est pas cadré !',
  '{player} essaie de surprendre la défense, sans trouver le cadre.',
  'Une frappe de {player} ! Malheureusement, elle est manquée.',
  '{player} cherche la faille, mais sa tentative termine à côté.',
  'Pas assez de précision sur cette frappe de {player}.',
  '{player} accélère le jeu et tente sa chance, sans cadrer.',
  'Oh, la tentative de {player} ! Le ballon fuit le cadre.',
  '{player} se décide à frapper, mais le ballon passe à côté.',
  'La frappe de {player} ne prend pas la direction du but.',
];

const SAVES: readonly string[] = [
  'Quelle intervention de {player} ! Le danger est écarté.',
  '{player} s’interpose parfaitement sur cette tentative !',
  'Le tir est repoussé par {player} !',
  '{player} répond présent et arrête cette frappe.',
  'Belle vigilance de {player} sur cette tentative.',
  'Il fallait intervenir, et {player} l’a fait !',
  '{player} avait bien lu la trajectoire du ballon.',
  'Cette tentative ne passe pas ! {player} s’interpose.',
  'Le ballon est arrêté par {player} !',
  '{player} se montre solide sur cette frappe.',
  'Oh, le bel arrêt de {player} !',
  '{player} ne se laisse pas surprendre.',
  'Le dernier rempart, {player}, fait son travail !',
  'Bonne intervention de {player} pour écarter le danger.',
  '{player} stoppe cette tentative adverse.',
];

/**
 * Produit une formulation stable pour un événement.
 *
 * Le choix dépend du match, de la minute et de
 * l'ordre de l'événement, jamais de Math.random().
 */
export function describeAttempt(
  type: AttemptType,
  playerName: string,
  matchId: number,
  minute: number,
  eventIndex: number,
): string {

  const variants = type === 'SHOT'
    ? MISSED_SHOTS
    : SAVES;

  // Mélange déterministe des valeurs.
  const hash =
    Math.imul(matchId, 31) ^
    Math.imul(minute, 131) ^
    Math.imul(eventIndex + 1, 17);

  const index = (hash >>> 0) % variants.length;

  return variants[index].replaceAll(
    '{player}',
    playerName
  );
}
