
import type { TacticCode } from '../../core/club/club-api';

export interface TacticOption {
    readonly code: TacticCode;
    readonly label: string;
    readonly description: string;
    readonly symbol: string;
}

export const TACTIC_OPTIONS: readonly TacticOption[] = [
    {
        code: 'HIGH_PRESS',
        label: 'Pressing intense',
        symbol: '⚡',
        description:
            'Récupère le ballon haut et met une forte pression sur la relance adverse.',
    },
    {
        code: 'COMPACT_DEFENSE',
        label: 'Défense compacte',
        symbol: '⬡',
        description:
            'Un bloc bas et resserré pour limiter les espaces et contrer efficacement.',
    },
    {
        code: 'WING_PLAY',
        label: 'Jeu sur les ailes',
        symbol: '↗',
        description:
            'Exploite la largeur du terrain avec des ailiers très actifs et des centres fréquents.',
    },
    {
        code: 'PATIENT_POSSESSION',
        label: 'Possession patiente',
        symbol: '≋',
        description:
            'Garde le contrôle du ballon, construit des actions longues et ouvre progressivement les espaces.',
    },
    {
        code: 'FAST_COUNTER',
        label: 'Contre-attaque rapide',
        symbol: '➤',
        description:
            'Absorbe la pression, récupère et se projette très vite vers l’avant.',
    },
    {
        code: 'BALANCED',
        label: 'Équilibrée',
        symbol: '◎',
        description:
            'Une approche polyvalente qui maintient un bon équilibre entre attaque et défense.',
    },
];
