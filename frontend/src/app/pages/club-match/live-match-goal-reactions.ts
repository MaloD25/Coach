
import type {
  LiveMatchKickoff,
  LiveMatchProgress,
} from '../../core/calendar/live-match-api';

export interface GoalReaction {
  readonly id: string;
  readonly minute: number;
  readonly side: 'home' | 'away';
  readonly kind: 'reaction';
  readonly text: string;
}

/**
 * Génère une réaction après chaque but officiel.
 *
 * Le score est reconstruit chronologiquement :
 * une réaction à la 30e minute ne connaît donc
 * pas les buts inscrits plus tard.
 *
 * Aucun événement ni statistique n'est modifié.
 */
export function generateGoalReactions(
  kickoff: LiveMatchKickoff,
  progress: LiveMatchProgress,
): GoalReaction[] {

  let homeGoals = 0;
  let awayGoals = 0;

  const reactions: GoalReaction[] = [];

  progress.events.forEach((event, index) => {

    if (
      event.type !== 'GOAL' ||
      event.minute > progress.minute
    ) {
      return;
    }

    const beforeHome = homeGoals;
    const beforeAway = awayGoals;

    const homeScored = event.side === 'HOME';

    if (homeScored) {
      homeGoals++;
    } else {
      awayGoals++;
    }

    const side = homeScored ? 'home' : 'away';

    const team = homeScored
      ? kickoff.fixture.homeTeam
      : kickoff.fixture.awayTeam;

    const opponent = homeScored
      ? kickoff.fixture.awayTeam
      : kickoff.fixture.homeTeam;

    const previousDifference = homeScored
      ? beforeHome - beforeAway
      : beforeAway - beforeHome;

    const newDifference = homeScored
      ? homeGoals - awayGoals
      : awayGoals - homeGoals;

    let variants: readonly string[];

    if (beforeHome === 0 && beforeAway === 0) {

      variants = [
        `Et voilà, le verrou a sauté ! ${team} ouvre le score !`,
        `Premier tournant de cette rencontre ! ${team} prend les devants.`,
        `Le match change de visage ! ${team} vient d'ouvrir le score.`,
      ];

    } else if (newDifference === 0) {

      variants = [
        `Tout est relancé ! ${team} revient à hauteur !`,
        `Quelle réaction de ${team} ! Les deux équipes sont à égalité.`,
        `L'écart est effacé ! ${team} recolle au score !`,
      ];

    } else if (previousDifference === 0) {

      variants = [
        `Quel coup porté par ${team} ! L'équipe passe devant !`,
        `${team} reprend l'avantage dans cette rencontre !`,
        `C'est ${team} qui prend les commandes du match !`,
      ];

    } else if (previousDifference > 0) {

      variants = [
        `Et l'écart se creuse encore en faveur de ${team} !`,
        `Ça devient compliqué pour ${opponent} : ${team} prend le large !`,
        `${team} accentue son avance ! Quel scénario pour ${opponent} !`,
      ];

    } else {

      variants = [
        `Rien n'est terminé ! ${team} réduit l'écart !`,
        `${team} revient dans la rencontre ! Il reste du chemin à parcourir.`,
        `Voilà ${team} qui se rapproche ! ${opponent} doit rester vigilant.`,
      ];
    }

    // Variation déterministe d'un match à l'autre.
    const variantIndex = (
      kickoff.fixture.matchId + index * 7
    ) % variants.length;

    const score = `${homeGoals}-${awayGoals}`;

    // Une précision supplémentaire pour les buts tardifs.
    const lateComment = event.minute >= 85
      ? ' Et cela arrive dans les toutes dernières minutes !'
      : '';

    reactions.push({
      id: `goal-reaction-${index}`,
      minute: event.minute,
      side,
      kind: 'reaction',
      text: `${variants[variantIndex]} Score : ${score}.${lateComment}`,
    });
  });

  return reactions;
}
