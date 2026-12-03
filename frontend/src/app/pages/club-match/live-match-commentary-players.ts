
import type {
  LiveMatchKickoff,
  LiveMatchEvent,
} from '../../core/calendar/live-match-api';

import type {
  SquadPlayerResponse,
} from '../../core/club/club-api';

export type CommentarySide = 'home' | 'away';

export type CommentaryRole =
  | 'goalkeeper'
  | 'defender'
  | 'midfielder'
  | 'attacker';

/**
 * Retrouve les joueurs présents sur le terrain
 * à une minute donnée, en rejouant les remplacements.
 *
 * Ne modifie jamais les données du coup d'envoi.
 */
export function playersOnPitchAt(
  kickoff: LiveMatchKickoff,
  events: readonly LiveMatchEvent[],
  side: CommentarySide,
  minute: number,
): SquadPlayerResponse[] {

  const team = side === 'home'
    ? kickoff.home
    : kickoff.away;

  const eventSide = side === 'home'
    ? 'HOME'
    : 'AWAY';

  // Partir des titulaires du coup d'envoi.
  const playerIds = [...team.starterIds];

  // Rejouer les changements jusqu'à la minute demandée.
  for (const event of events) {

    if (
      event.side !== eventSide ||
      event.minute > minute
    ) {
      continue;
    }

    const index = playerIds.indexOf(event.playerId);

    if (index === -1) {
      continue;
    }

    // Un joueur expulsé quitte définitivement le terrain.
    if (
      event.type === 'RED_CARD' ||
      event.type === 'SECOND_YELLOW_CARD'
    ) {
      playerIds.splice(index, 1);
      continue;
    }

    // Rejouer les remplacements.
    if (
      event.type === 'SUBSTITUTION' &&
      event.incomingPlayerId != null &&
      !playerIds.includes(event.incomingPlayerId)
    ) {
      playerIds[index] = event.incomingPlayerId;
    }
  }

  const playersById = new Map(
    team.squad.map(player => [player.id, player])
  );

  return playerIds.flatMap(id => {
    const player = playersById.get(id);

    return player ? [player] : [];
  });
}

/**
 * Regroupe les joueurs selon leur poste naturel.
 */
export function commentaryRole(
  position: string,
): CommentaryRole {

  switch (position) {
    case 'G':
    case 'GB':
      return 'goalkeeper';

    case 'DG':
    case 'DC':
    case 'DD':
      return 'defender';

    case 'MG':
    case 'MD':
    case 'MDC':
    case 'MC':
    case 'MOC':
      return 'midfielder';

    case 'AG':
    case 'BU':
    case 'AD':
      return 'attacker';

    default:
      throw new Error(
        `Poste inconnu : ${position}`
      );
  }
}

/**
 * Sélectionne un joueur éligible pour un commentaire.
 *
 * Le choix est déterministe : même sélection
 * pour une même liste et une même valeur de seed.
 */
export function selectCommentaryPlayer(
  players: readonly SquadPlayerResponse[],
  role: CommentaryRole,
  seed: number,
): SquadPlayerResponse | null {

  const candidates = players.filter(player =>
    commentaryRole(player.position) === role
  );

  if (candidates.length === 0) {
    return null;
  }

  const index = (
    (Math.trunc(seed) % candidates.length)
    + candidates.length
  ) % candidates.length;

  return candidates[index];
}
