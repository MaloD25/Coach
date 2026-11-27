
import type { TacticCode } from '../../core/club/club-api';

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
 * Les variantes changent la formulation, pas son sens.
 *
 * Aucun but, carton ou corner n'est inventé ici.
 */
export const RADIO_SCENES: readonly RadioScene[] = [

  // ==========================================
  // SCÈNES COMMUNES À TOUTES LES TACTIQUES
  // ==========================================

  {
    id: 'defensive-recovery',
    tactics: 'ALL',
    beats: [
      {
        label: 'Interception',
        variants: [
          '{defender} intervient parfaitement et récupère le ballon !',
          'Quelle lecture du jeu de {defender} ! Le ballon est récupéré.',
          '{defender} coupe la trajectoire de la passe adverse.',
        ],
      },
      {
        label: 'Relance',
        variants: [
          '{midfielder} vient proposer une solution au milieu.',
          'La première passe trouve {midfielder}, qui se retourne.',
          '{midfielder} prend le relais et lance la construction.',
        ],
      },
      {
        label: 'Progression',
        variants: [
          '{team} repart vers l’avant avec davantage d’espace.',
          'Le ballon remonte rapidement dans les pieds de {attacker}.',
          '{attacker} décroche pour accompagner la remontée du ballon.',
        ],
      },
    ],
  },

  {
    id: 'midfield-battle',
    tactics: 'ALL',
    beats: [
      {
        label: 'Duel',
        variants: [
          'Gros duel au milieu entre {midfielder} et son adversaire !',
          '{midfielder} doit batailler pour conserver le ballon.',
          'Le combat s’intensifie dans l’entrejeu.',
        ],
      },
      {
        label: 'Récupération',
        variants: [
          '{midfielder} parvient finalement à conserver le ballon.',
          'Belle résistance de {midfielder} dans ce duel.',
          '{team} sort gagnant de cette bataille au milieu.',
        ],
      },
      {
        label: 'Construction',
        variants: [
          'Le jeu peut repartir, mais {opponent} ne laisse aucun espace.',
          '{team} cherche maintenant à construire une nouvelle attaque.',
          'Les joueurs de {team} se replacent pour offrir des solutions.',
        ],
      },
    ],
  },

  {
    id: 'wing-breakthrough',
    tactics: 'ALL',
    beats: [
      {
        label: 'Accélération',
        variants: [
          '{attacker} prend de la vitesse sur son côté !',
          'Attention à {attacker}, qui accélère dans son couloir !',
          '{attacker} tente de prendre son défenseur de vitesse.',
        ],
      },
      {
        label: 'Débordement',
        variants: [
          'Le défenseur adverse est obligé de reculer !',
          'Le duel se poursuit le long de la ligne de touche.',
          '{attacker} insiste, il cherche à créer un décalage.',
        ],
      },
      {
        label: 'Intervention',
        variants: [
          'La défense de {opponent} finit par ralentir cette offensive.',
          'Le repli défensif est efficace, {team} doit patienter.',
          '{attacker} est contraint de revenir en arrière.',
        ],
      },
    ],
  },

  {
    id: 'defensive-resistance',
    tactics: 'ALL',
    beats: [
      {
        label: 'Défense',
        variants: [
          '{opponent} progresse, mais {defender} reste vigilant.',
          'Attention à cette offensive de {opponent} !',
          'La défense de {team} doit rester concentrée.',
        ],
      },
      {
        label: 'Intervention',
        variants: [
          '{defender} coupe parfaitement la progression adverse.',
          'Superbe intervention défensive de {defender} !',
          '{defender} remporte un duel important.',
        ],
      },
      {
        label: 'Réorganisation',
        variants: [
          '{team} peut maintenant se réorganiser.',
          'La défense a tenu bon, il faut désormais ressortir proprement.',
          '{midfielder} vient offrir une première solution de relance.',
        ],
      },
    ],
  },

  {
    id: 'collective-movement',
    tactics: 'ALL',
    beats: [
      {
        label: 'Circulation',
        variants: [
          '{midfielder} fait vivre le ballon au milieu du terrain.',
          '{team} cherche à faire bouger le bloc adverse.',
          'Le ballon circule bien dans les pieds des joueurs de {team}.',
        ],
      },
      {
        label: 'Combinaison',
        variants: [
          '{attacker} décroche pour participer à la combinaison.',
          '{midfielder} accélère la circulation avec une passe verticale.',
          'Un mouvement collectif se dessine autour de {attacker}.',
        ],
      },
      {
        label: 'Défense adverse',
        variants: [
          '{opponent} reste bien organisé et ferme les espaces.',
          'La défense adverse anticipe et oblige {team} à patienter.',
          '{team} cherche encore le bon décalage.',
        ],
      },
    ],
  },

  // ==========================================
  // PRESSING INTENSE
  // ==========================================

  {
    id: 'high-press',
    tactics: ['HIGH_PRESS'],
    beats: [
      {
        label: 'Pressing',
        variants: [
          '{team} presse très haut dès la relance adverse !',
          'La pression est énorme sur les défenseurs de {opponent}.',
          '{attacker} déclenche le pressing dans le camp adverse.',
        ],
      },
      {
        label: 'Pression collective',
        variants: [
          '{midfielder} monte à son tour pour fermer les solutions.',
          'Les joueurs de {team} réduisent les espaces.',
          '{opponent} peine à ressortir proprement.',
        ],
      },
      {
        label: 'Récupération',
        variants: [
          '{team} récupère le ballon dans une zone intéressante !',
          'Le pressing porte ses fruits, {midfielder} récupère.',
          'Belle séquence de pression collective de {team} !',
        ],
      },
    ],
  },

  // ==========================================
  // DÉFENSE COMPACTE / BLOC BAS
  // ==========================================

  {
    id: 'compact-block',
    tactics: ['COMPACT_DEFENSE'],
    beats: [
      {
        label: 'Organisation',
        variants: [
          '{team} reste regroupé devant sa surface.',
          'Le bloc défensif de {team} est très resserré.',
          'Les espaces sont réduits dans la moitié de terrain de {team}.',
        ],
      },
      {
        label: 'Résistance',
        variants: [
          '{defender} surveille attentivement les mouvements adverses.',
          '{opponent} cherche une ouverture, mais le bloc tient.',
          'Les défenseurs de {team} restent parfaitement disciplinés.',
        ],
      },
      {
        label: 'Intervention',
        variants: [
          '{defender} intervient et éloigne le danger.',
          '{team} oblige son adversaire à repartir en arrière.',
          'Le dispositif défensif de {team} reste solide.',
        ],
      },
    ],
  },

  // ==========================================
  // JEU SUR LES AILES
  // ==========================================

  {
    id: 'wing-focused-play',
    tactics: ['WING_PLAY'],
    beats: [
      {
        label: 'Jeu sur les ailes',
        variants: [
          '{team} cherche à étirer la défense adverse.',
          '{attacker} se positionne très large sur son côté.',
          'Le jeu bascule rapidement vers le couloir.',
        ],
      },
      {
        label: 'Combinaison',
        variants: [
          '{midfielder} trouve {attacker} le long de la ligne.',
          '{attacker} tente de profiter de l’espace devant lui.',
          'Une combinaison se prépare sur le côté.',
        ],
      },
      {
        label: 'Débordement',
        variants: [
          '{attacker} progresse, la défense adverse doit coulisser.',
          '{opponent} est contraint de renforcer son côté.',
          'Les mouvements sur les ailes perturbent le placement adverse.',
        ],
      },
    ],
  },

  // ==========================================
  // POSSESSION PATIENTE
  // ==========================================

  {
    id: 'patient-possession',
    tactics: ['PATIENT_POSSESSION'],
    beats: [
      {
        label: 'Possession',
        variants: [
          '{team} multiplie les passes pour garder le contrôle.',
          '{midfielder} temporise et attend une solution.',
          'Longue séquence de possession pour {team}.',
        ],
      },
      {
        label: 'Construction',
        variants: [
          '{midfielder} oriente le jeu vers un nouvel espace.',
          'Le ballon circule d’un côté à l’autre du terrain.',
          '{team} fait courir ses adversaires sans se précipiter.',
        ],
      },
      {
        label: 'Patience',
        variants: [
          'Toujours pas d’ouverture, {team} poursuit sa construction.',
          '{attacker} vient proposer une solution entre les lignes.',
          '{opponent} reste organisé, il faudra encore patienter.',
        ],
      },
    ],
  },

  // ==========================================
  // CONTRE-ATTAQUE RAPIDE
  // ==========================================

  {
    id: 'fast-counter',
    tactics: ['FAST_COUNTER'],
    beats: [
      {
        label: 'Interception',
        variants: [
          '{defender} récupère le ballon et lève immédiatement la tête !',
          'Belle récupération de {defender} dans son propre camp.',
          '{team} intercepte et peut partir très vite vers l’avant.',
        ],
      },
      {
        label: 'Transition',
        variants: [
          '{midfielder} transmet immédiatement vers l’avant !',
          'La transition est rapide, {midfielder} cherche la profondeur.',
          '{team} accélère pour profiter du déséquilibre adverse.',
        ],
      },
      {
        label: 'Contre-attaque',
        variants: [
          '{attacker} est lancé, la défense de {opponent} recule !',
          '{attacker} prend de la vitesse dans l’espace.',
          '{opponent} doit réagir rapidement face à cette contre-attaque.',
        ],
      },
    ],
  },

  // ==========================================
  // TACTIQUE ÉQUILIBRÉE
  // ==========================================

  {
    id: 'balanced-approach',
    tactics: ['BALANCED'],
    beats: [
      {
        label: 'Construction',
        variants: [
          '{team} cherche à avancer sans se découvrir.',
          '{midfielder} organise la progression de son équipe.',
          '{team} construit une nouvelle séquence offensive.',
        ],
      },
      {
        label: 'Mouvement',
        variants: [
          '{attacker} propose une solution devant.',
          '{midfielder} cherche à accélérer le jeu au bon moment.',
          'Les joueurs de {team} multiplient les déplacements.',
        ],
      },
      {
        label: 'Organisation',
        variants: [
          '{team} conserve un bon équilibre derrière le ballon.',
          '{opponent} oblige {team} à réorganiser son attaque.',
          'L’action se poursuit, les deux équipes restent bien en place.',
        ],
      },
    ],
  },
];

export function radioScenesForTactic(
  tactic: TacticCode,
): readonly RadioScene[] {

  return RADIO_SCENES.filter(scene =>
    scene.tactics === 'ALL'
    || scene.tactics.includes(tactic)
  );
}
