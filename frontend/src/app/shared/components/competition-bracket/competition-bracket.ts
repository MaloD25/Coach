import { OverflowFocus } from '../../overflow-focus';
import { Component, input } from '@angular/core';
import { ClubLogo } from '../club-logo/club-logo';

export type BracketScore = readonly [number, number];

export interface BracketTeam {
    readonly name: string;
    readonly clubLogoId?: number | null;
    readonly playerControlled?: boolean;
}

export interface BracketTie {
    readonly teams: readonly [BracketTeam, BracketTeam];
    readonly score: BracketScore | null;
    readonly penalties: BracketScore | null;
    readonly winner: 0 | 1 | null;
    readonly provisional?: boolean;
}

export interface BracketRound {
    readonly label: string;
    readonly ties: readonly (BracketTie | null)[];
}

@Component({
    selector: 'app-competition-bracket',
    imports: [OverflowFocus, ClubLogo],
    hostDirectives: [OverflowFocus],
    host: { role: 'region', '[attr.aria-label]': 'label()' },
    templateUrl: './competition-bracket.html',
    styleUrl: './competition-bracket.css',
})
export class CompetitionBracket {
    readonly rounds = input.required<readonly BracketRound[]>();
    readonly label = input.required<string>();
    readonly playerLogoId = input<string | null>(null);

    protected readonly unknownTeams = [null, null] as const;
}
