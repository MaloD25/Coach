
import { describe, expect, it } from 'vitest';

import type {
    LiveMatchKickoff,
    LiveMatchProgress,
    LiveMatchEvent,
} from '../../core/calendar/live-match-api';

import {
    generateRadioComments, interpolateRadioBeat,
} from './live-match-radio-narrator';

// ==========================================
// DONNÉES DE TEST : COUP D'ENVOI
// ==========================================

const kickoff: LiveMatchKickoff = {
    fixture: {
        matchId: 42,
        competitionCode: 'NATIONAL_CUP',
        competitionName: 'Coupe nationale',
        round: 1,
        scheduledOn: '2026-09-09',
        homeTeam: 'FC doudou',
        awayTeam: 'Union Nord',
        playerAtHome: true,
        homeGoals: null,
        awayGoals: null,
    },

    tacticCode: 'COMPACT_DEFENSE',

    minute: 0,
    homeGoals: 0,
    awayGoals: 0,

    home: {
        starterIds: [1, 2, 3],

        squad: [
            {
                id: 1,
                name: 'Rüdiger',
                position: 'DC',
                overallRating: 88,
                cardTier: 'STAR',
            },
            {
                id: 2,
                name: 'Vitinha',
                position: 'MC',
                overallRating: 87,
                cardTier: 'STAR',
            },
            {
                id: 3,
                name: 'Barcola',
                position: 'AG',
                overallRating: 84,
                cardTier: 'TITULAIRE',
            },
            {
                id: 4,
                name: 'Doué',
                position: 'AG',
                overallRating: 83,
                cardTier: 'TITULAIRE',
            },
        ],
    },

    away: {
        starterIds: [101, 102, 103],

        squad: [
            {
                id: 101,
                name: 'Leclerc',
                position: 'DC',
                overallRating: 78,
                cardTier: 'ROOKIE',
            },
            {
                id: 102,
                name: 'Mercier',
                position: 'MC',
                overallRating: 77,
                cardTier: 'ROOKIE',
            },
            {
                id: 103,
                name: 'Perrin',
                position: 'BU',
                overallRating: 80,
                cardTier: 'TITULAIRE',
            },
        ],
    },
};

// ==========================================
// DONNÉES DE TEST : PROGRESSION DU MATCH
// ==========================================

function progressAt(
    minute: number,
    events: LiveMatchEvent[] = [],
): LiveMatchProgress {

    return {
        minute,
        homeGoals: 0,
        awayGoals: 0,
        finished: minute === 90,
        events,

        homeLineup: {
            starterIds: [1, 2, 3],
            benchIds: [4],
            substitutionsRemaining: 5,
        },

        awayLineup: {
            starterIds: [101, 102, 103],
            benchIds: [],
            substitutionsRemaining: 5,
        },
    };
}

// ==========================================
// TESTS DU NARRATEUR RADIO
// ==========================================

describe('Narrateur radio', () => {

    // ----------------------------------------
    // TEST 1 : QUANTITÉ ET VARIÉTÉ
    // ----------------------------------------


    it('génère des séquences riches et variées', () => {

        const comments = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        // On veut conserver un nombre raisonnable
        // de commentaires radio par match.
        expect(comments.length).toBeGreaterThanOrEqual(12);
        expect(comments.length).toBeLessThanOrEqual(24);

        // Au moins 60 % des formulations doivent être différentes.
        const uniqueTexts = new Set(
            comments.map(comment => comment.text)
        );

        expect(uniqueTexts.size).toBeGreaterThanOrEqual(
            Math.ceil(comments.length * 0.6)
        );

        // Aucun placeholder ne doit rester visible.
        expect(
            comments.every(comment =>
                !comment.text.includes('{')
            )
        ).toBe(true);
    });


    // ----------------------------------------
    // TEST 2 : STABILITÉ DES COMMENTAIRES
    // ----------------------------------------

    it('conserve les commentaires déjà diffusés', () => {

        const before = generateRadioComments(
            kickoff,
            progressAt(30)
        );

        const after = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        expect(
            after.filter(comment =>
                comment.minute <= 30
            )
        ).toEqual(before);
    });

    // ----------------------------------------
    // TEST 3 : ÉVÉNEMENTS RÉELS PRIORITAIRES
    // ----------------------------------------

    it('interrompt une scène après un événement réel', () => {

        const events: LiveMatchEvent[] = [
            {
                minute: 4,
                side: 'HOME',
                type: 'GOAL',
                playerId: 3,
                incomingPlayerId: null,
            },
        ];

        const before = generateRadioComments(
            kickoff,
            progressAt(3)
        );

        const after = generateRadioComments(
            kickoff,
            progressAt(12, events)
        );

        expect(
            after.find(comment =>
                comment.minute === 3
            )
        ).toEqual(before[0]);

        expect(
            after.some(comment =>
                comment.minute === 4 ||
                comment.minute === 5
            )
        ).toBe(false);
    });

    // ----------------------------------------
    // TEST 4 : RESPECT DES REMPLACEMENTS
    // ----------------------------------------

    it('ne cite plus un joueur après son remplacement', () => {

        const events: LiveMatchEvent[] = [
            {
                minute: 40,
                side: 'HOME',
                type: 'SUBSTITUTION',
                playerId: 3,
                incomingPlayerId: 4,
            },
        ];

        const comments = generateRadioComments(
            kickoff,
            progressAt(90, events)
        );

        const afterSubstitution = comments.filter(
            comment => comment.minute > 40
        );

        expect(
            afterSubstitution.some(comment =>
                comment.text.includes('Barcola')
            )
        ).toBe(false);
    });

    // ----------------------------------------
    // TEST 5 : COHÉRENCE TACTIQUE
    // ----------------------------------------


    it('respecte la défense compacte', () => {

        const comments = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        const ownComments = comments.filter(
            comment => comment.side === 'home'
        );

        // Le narrateur doit utiliser une scène
        // propre à la défense compacte.
        expect(
            ownComments.some(comment =>
                comment.label === 'Organisation'
            )
        ).toBe(true);

        // Il ne doit jamais raconter un pressing haut.
        expect(
            ownComments.some(comment =>
                /presse très haut|pressing haut|pression très haute/i
                    .test(comment.text)
            )
        ).toBe(false);

        // Les textes doivent rester variés.

        const uniqueTexts = new Set(
            ownComments.map(comment => comment.text)
        );

        // Nous voulons au minimum 75 % de formulations distinctes.
        // Ce seuil s'adapte au nombre de commentaires générés.
        expect(ownComments.length).toBeGreaterThanOrEqual(6);

        expect(uniqueTexts.size).toBeGreaterThanOrEqual(
            Math.ceil(ownComments.length * 0.75)
        );

    });


    // ----------------------------------------
    // TEST 6 : PROGRESSION TEMPORELLE
    // ----------------------------------------

    it('ne génère pas de commentaire après la minute actuelle', () => {

        const comments = generateRadioComments(
            kickoff,
            progressAt(25)
        );

        expect(
            comments.every(comment =>
                comment.minute <= 25
            )
        ).toBe(true);
    });

    // ----------------------------------------
    // TEST 7 : REPRODUCTIBILITÉ
    // ----------------------------------------

    it('génère les mêmes commentaires pour le même match', () => {

        const first = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        const second = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        expect(first).toEqual(second);
    });


    it('espace suffisamment les séquences pour laisser le temps de lire', () => {

        const comments = generateRadioComments(
            kickoff,
            progressAt(90)
        );

        const minutes = comments.map(comment => comment.minute);

        // La première scène commence à la 3e minute.
        expect(minutes[0]).toBe(3);

        // Les interventions d'une même scène sont espacées.
        const beatSpacing = minutes[1] - minutes[0];

        expect(beatSpacing).toBeGreaterThanOrEqual(2);

        expect(minutes[2] - minutes[1]).toBe(beatSpacing);

        // Une pause plus longue sépare les scènes.
        expect(minutes[3] - minutes[2])
            .toBeGreaterThan(beatSpacing);

        // Aucun commentaire après la fin du match.
        expect(
            minutes.every(minute => minute <= 90)
        ).toBe(true);

        // Les commentaires restent dans l'ordre chronologique.
        expect(minutes).toEqual(
            [...minutes].sort((a, b) => a - b)
        );
    });


});

describe('interpolateRadioBeat', () => {
    it('préserve les noms, accolades incomplètes et variables répétées', () => {
        const values = { team: 'FC $& {A}', defender: null };
        expect(interpolateRadioBeat('{team} / {team} {}', values)).toBe('FC $& {A} / FC $& {A} {}');
        const incomplete = '{'.repeat(100_000);
        expect(interpolateRadioBeat(incomplete, values)).toBe(incomplete);
        for (const invalid of ['{defender}', '{unknown}', '{{team}', '{constructor}']) {
            expect(interpolateRadioBeat(invalid, values)).toBeNull();
        }
    });
});
