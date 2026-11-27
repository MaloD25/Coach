
import type { TacticCode } from '../../core/club/club-api';
import type { LiveMatchEvent } from '../../core/calendar/live-match-api';

export interface AmbientComment {
  readonly id: string;
  readonly minute: number;
  readonly side: 'home' | 'away';
  readonly kind: 'ambient';
  readonly text: string;
}

export interface CommentaryContext {
  readonly matchId: number;
  readonly minute: number;
  readonly homeTeam: string;
  readonly awayTeam: string;
  readonly playerAtHome: boolean;
  readonly tacticCode: TacticCode;
  readonly events: readonly LiveMatchEvent[];
}

// Les textes décrivent des phases de jeu,
// sans créer d'événements statistiques.
const TACTICAL_LINES: Readonly<
  Record<TacticCode, readonly string[]>
> = {
  HIGH_PRESS: [
    'exerce une pression très haute sur la relance adverse.',
    'cherche à récupérer rapidement le ballon.',
    'empêche son adversaire de relancer sereinement.',
    'resserre son pressing dans le camp adverse.',
    'monte collectivement pour gêner la construction.',
  ],

  COMPACT_DEFENSE: [
    'reste regroupé dans sa moitié de terrain.',
    'maintient un bloc bas très compact.',
    'ferme les espaces entre ses lignes.',
    'défend avec discipline près de sa surface.',
    'privilégie la solidité et attend son opportunité.',
  ],

  WING_PLAY: [
    'cherche à écarter le jeu sur les côtés.',
    'utilise toute la largeur du terrain.',
    'fait monter ses joueurs de couloir.',
    'cherche une ouverture sur son aile droite.',
    'multiplie les mouvements sur les côtés.',
  ],

  PATIENT_POSSESSION: [
    'fait circuler le ballon avec patience.',
    'enchaîne les passes pour désorganiser le bloc adverse.',
    'conserve le ballon dans l’entrejeu.',
    'construit progressivement depuis sa défense.',
    'prend son temps pour trouver le bon décalage.',
  ],

  FAST_COUNTER: [
    'reste prêt à se projeter rapidement vers l’avant.',
    'cherche à exploiter les espaces laissés derrière.',
    'privilégie les transitions rapides.',
    'se prépare à partir en contre dès la récupération.',
    'défend avant de chercher une accélération soudaine.',
  ],

  BALANCED: [
    'organise tranquillement sa construction.',
    'alterne entre jeu court et jeu direct.',
    'cherche à conserver un bon équilibre.',
    'progresse progressivement vers le camp adverse.',
    'prend le temps de préparer son offensive.',
  ],
};

const NEUTRAL_LINES: readonly string[] = [
  'cherche une solution dans l’entrejeu.',
  'fait circuler le ballon.',
  'réorganise son placement sur le terrain.',
  'construit une nouvelle séquence de jeu.',
  'prend le temps de préparer son action.',
  'tente de trouver un espace entre les lignes.',
];

export function generateAmbientComments(
  context: CommentaryContext
): AmbientComment[] {

  const maxMinute = Math.min(
    87,
    Math.max(0, Math.trunc(context.minute))
  );

  // Éviter d'ajouter un commentaire d'ambiance
  // à la minute d'un véritable événement.
  const occupiedMinutes = new Set(
    context.events.map(event => event.minute)
  );

  const ownSide = context.playerAtHome
    ? 'home'
    : 'away';

  const comments: AmbientComment[] = [];

  // Une intervention potentielle toutes les 3 minutes.
  for (let minute = 3; minute <= maxMinute; minute += 3) {

    if (occupiedMinutes.has(minute)) {
      continue;
    }

    // Choix stable de l'équipe qui intervient.
    const side = (Math.floor(minute / 3) + context.matchId) % 2 === 0
      ? 'home'
      : 'away';

    const teamName = side === 'home'
      ? context.homeTeam
      : context.awayTeam;

    const lines = side === ownSide
      ? TACTICAL_LINES[context.tacticCode]
      : NEUTRAL_LINES;

    // Aucun Math.random : les textes restent stables
    // quelle que soit la vitesse ou la reprise du match.
    const index = (
      Math.floor(minute / 6) + context.matchId
    ) % lines.length;

    comments.push({
      id: `ambient-${minute}`,
      minute,
      side,
      kind: 'ambient',
      text: `${teamName} ${lines[index]}`,
    });
  }

  return comments;
}
