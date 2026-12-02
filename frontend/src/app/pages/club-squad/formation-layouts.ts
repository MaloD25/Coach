
import type { FormationCode } from '../../core/club/club-api';

interface FormationLayout {
    label: string;
    lines: readonly (readonly string[])[];
}

export const FORMATION_LAYOUTS: Record<FormationCode, FormationLayout> = {
    F433: {
        label: '4-3-3',
        lines: [
            ['AG', 'BU', 'AD'],
            ['MC', 'MDC', 'MOC'],
            ['DG', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
    F4231: {
        label: '4-2-3-1',
        lines: [
            ['BU'],
            ['AG', 'MOC', 'AD'],
            ['MDC', 'MDC'],
            ['DG', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
    F442: {
        label: '4-4-2',
        lines: [
            ['BU', 'BU'],
            ['MG', 'MC', 'MC', 'MD'],
            ['DG', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
    F451: {
        label: '4-5-1',
        lines: [
            ['BU'],
            ['MG', 'MC', 'MDC', 'MC', 'MD'],
            ['DG', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
    F343: {
        label: '3-4-3',
        lines: [
            ['AG', 'BU', 'AD'],
            ['MC', 'MDC', 'MDC', 'MC'],
            ['DC', 'DC', 'DC'],
            ['G'],
        ],
    },
    F352: {
        label: '3-5-2',
        lines: [
            ['BU', 'BU'],
            ['MG', 'MC', 'MDC', 'MC', 'MD'],
            ['DC', 'DC', 'DC'],
            ['G'],
        ],
    },
    F532: {
        label: '5-3-2',
        lines: [
            ['BU', 'BU'],
            ['MC', 'MDC', 'MC'],
            ['DG', 'DC', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
    F4141: {
        label: '4-1-4-1',
        lines: [
            ['BU'],
            ['MG', 'MC', 'MOC', 'MD'],
            ['MDC'],
            ['DG', 'DC', 'DC', 'DD'],
            ['G'],
        ],
    },
};
