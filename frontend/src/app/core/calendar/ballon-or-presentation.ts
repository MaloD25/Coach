import type { HistoricalPlayerCardData } from '../../shared/components/player-card/player-card';
import type { BallonOrPlace, BallonOrTrophy } from './ballon-or';

const numberFormat = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

export function formatBallonOrNumber(value: number): string {
    return numberFormat.format(value);
}

export function ballonOrCard(place: BallonOrPlace): HistoricalPlayerCardData {
    return {
        name: place.name,
        position: place.position,
        overallRating: place.card?.overallRating ?? null,
        cardTier: place.card?.cardTier ?? null,
        clubLogoId: place.card?.clubLogoId,
        customClubLogoId: place.card?.customClubLogoId,
        customClubLogoPalette: place.card?.customClubLogoPalette,
    };
}

export const BALLON_OR_TROPHIES: Record<BallonOrTrophy, { name: string; image?: string }> = {
    LEAGUE: { name: 'Championnat' },
    CUP: { name: 'Coupe nationale', image: 'trophy-national-cup.webp' },
    EUROPA: { name: 'Ligue Europa', image: 'trophy-europa-league.webp' },
    CHAMPIONS: { name: 'Ligue des champions', image: 'trophy-champions-league.webp' },
};
