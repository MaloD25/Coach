
import type {
    LiveMatchKickoff,
    LiveMatchProgress,
} from '../../core/calendar/live-match-api';

import type { TacticCode } from '../../core/club/club-api';

import {
    playersOnPitchAt,
    selectCommentaryPlayer,
    type CommentarySide,
} from './live-match-commentary-players';

import {
    RADIO_SCENES,
    radioScenesForTactic,
    type RadioScene,
} from './live-match-radio-scenes';

export interface RadioComment {
    readonly id: string;
    readonly minute: number;
    readonly side: CommentarySide;
    readonly kind: 'radio';
    readonly label: string;
    readonly text: string;
}


const FIRST_SCENE_MINUTE = 3;
const SCENE_INTERVAL = 17;
const BEAT_MINUTE_STEP = 3;
const MATCH_DURATION = 90;


// Les scènes communes ne dépendent d'aucune tactique.
const COMMON_SCENES = RADIO_SCENES.filter(
    scene => scene.tactics === 'ALL'
);

function positiveModulo(value: number, length: number): number {
    return ((value % length) + length) % length;
}

/**
 * Choisit une scène selon l'équipe et sa tactique.
 *
 * Environ une scène sur trois pour le club du joueur
 * est spécifique à sa tactique.
 *
 * Les autres scènes sont des actions de football
 * communes à toutes les équipes.
 */
function selectScene(
    matchId: number,
    sceneNumber: number,
    ownSide: CommentarySide,
    actingSide: CommentarySide,
    tactic: TacticCode,
): RadioScene {

    const isOwnTeam = actingSide === ownSide;
    const ownSceneNumber = Math.floor(sceneNumber / 2);

    const specificScenes = radioScenesForTactic(tactic)
        .filter(scene => scene.tactics !== 'ALL');

    const useTacticalScene =
        isOwnTeam &&
        ownSceneNumber % 3 === 1 &&
        specificScenes.length > 0;

    const pool = useTacticalScene
        ? specificScenes
        : COMMON_SCENES;

    const index = positiveModulo(
        matchId + sceneNumber * 7,
        pool.length
    );

    return pool[index];
}

/**
 * Remplace les variables d'une phrase par les noms
 * des joueurs réellement présents sur la pelouse.
 *
 * Si un rôle manque, le commentaire est ignoré
 * plutôt que d'inventer un joueur.
 */
function renderBeat(
    template: string,
    kickoff: LiveMatchKickoff,
    progress: LiveMatchProgress,
    side: CommentarySide,
    minute: number,
    seed: number,
): string | null {

    const players = playersOnPitchAt(
        kickoff,
        progress.events,
        side,
        minute
    );

    const teamName = side === 'home'
        ? kickoff.fixture.homeTeam
        : kickoff.fixture.awayTeam;

    const opponentName = side === 'home'
        ? kickoff.fixture.awayTeam
        : kickoff.fixture.homeTeam;

    const defender = selectCommentaryPlayer(
        players, 'defender', seed
    );

    const midfielder = selectCommentaryPlayer(
        players, 'midfielder', seed + 7
    );

    const attacker = selectCommentaryPlayer(
        players, 'attacker', seed + 11
    );

    const values: Record<string, string | null> = {
        team: teamName,
        opponent: opponentName,
        defender: defender?.name ?? null,
        midfielder: midfielder?.name ?? null,
        attacker: attacker?.name ?? null,
    };

    return interpolateRadioBeat(template, values);
}

export function interpolateRadioBeat(template: string, values: Record<string, string | null>): string | null {
    const parts: string[] = [];
    let cursor = 0;
    while (cursor < template.length) {
        const start = template.indexOf('{', cursor);
        if (start === -1) break;
        const end = template.indexOf('}', start + 1);
        if (end === -1) break;
        const key = template.slice(start + 1, end);
        if (key && (!Object.hasOwn(values, key) || values[key] == null)) return null;
        parts.push(template.slice(cursor, start), key ? values[key]! : '{}');
        cursor = end + 1;
    }
    parts.push(template.slice(cursor));
    return parts.join('');
}

/**
 * Génère des commentaires radio reproductibles.
 *
 * Une scène comprend trois interventions successives.
 * Un véritable événement interrompt la scène.
 *
 * Le générateur ne modifie aucun événement officiel.
 */
export function generateRadioComments(
    kickoff: LiveMatchKickoff,
    progress: LiveMatchProgress,
): RadioComment[] {

    const currentMinute = Math.min(
        MATCH_DURATION,
        Math.max(0, Math.trunc(progress.minute))
    );

    const ownSide: CommentarySide =
        kickoff.fixture.playerAtHome ? 'home' : 'away';

    const tactic = kickoff.tacticCode ?? 'BALANCED';

    const comments: RadioComment[] = [];

    for (
        let sceneNumber = 0;
        FIRST_SCENE_MINUTE + sceneNumber * SCENE_INTERVAL
        <= currentMinute;
        sceneNumber++
    ) {

        const sceneStart =
            FIRST_SCENE_MINUTE +
            sceneNumber * SCENE_INTERVAL;

        const side: CommentarySide =
            (kickoff.fixture.matchId + sceneNumber) % 2 === 0
                ? 'home'
                : 'away';

        const scene = selectScene(
            kickoff.fixture.matchId,
            sceneNumber,
            ownSide,
            side,
            tactic
        );

        const seed =
            kickoff.fixture.matchId +
            sceneNumber * 13;


        for (
            let beatIndex = 0;
            beatIndex < scene.beats.length;
            beatIndex++
        ) {


            const minute = sceneStart + beatIndex * BEAT_MINUTE_STEP;

            if (minute > currentMinute || minute > MATCH_DURATION) {
                break;
            }


            const interrupted = progress.events.some(
                event =>
                    event.minute >= sceneStart &&
                    event.minute <= minute
            );

            if (interrupted) {
                break;
            }

            const beat = scene.beats[beatIndex];


            const variantIndex = positiveModulo(
                Math.floor(seed / 3) + beatIndex * 7,
                beat.variants.length
            );


            const text = renderBeat(
                beat.variants[variantIndex],
                kickoff,
                progress,
                side,
                minute,
                seed
            );

            if (!text) {
                continue;
            }

            comments.push({
                id: `radio-${sceneNumber}-${beatIndex}`,
                minute,
                side,
                kind: 'radio',
                label: beat.label,
                text,
            });
        }
    }

    return comments;
}
