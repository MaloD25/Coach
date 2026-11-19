import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ClubApi } from '../../core/club/club-api';
import {
    CareerCalendarApi,
    type CareerNextMatch,
} from '../../core/calendar/career-calendar-api';
import { ClubMatch } from './club-match';

const nextMatch: CareerNextMatch = {
    matchId: 137,
    competitionCode: 'PILOT_LEAGUE',
    competitionName: 'Ligue pilote',
    round: 7,
    scheduledOn: '2026-09-26',
    homeTeam: 'FC Martin',
    awayTeam: 'FC Montferrand',
    playerAtHome: true,
};

describe('ClubMatch', () => {
    let fixture: ComponentFixture<ClubMatch>;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [ClubMatch],
            providers: [
                provideRouter([]),
                {
                    provide: ClubApi,
                    useValue: {
                        getMyClub: () => of({ name: 'FC Martin', logoId: 'lion' }),
                    },
                },
                {
                    provide: CareerCalendarApi,
                    useValue: { getNextMatch: () => of(nextMatch) },
                },
            ],
        }).compileComponents();

        vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
    });

    afterEach(() => {
        fixture?.destroy();
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    function openMatch(matchId = nextMatch.matchId): void {
        const route = TestBed.inject(ActivatedRoute);
        vi.spyOn(route.snapshot, 'paramMap', 'get')
            .mockReturnValue(convertToParamMap({ matchId: String(matchId) }));

        fixture = TestBed.createComponent(ClubMatch);
        fixture.detectChanges();
    }

    function advance(seconds: number): void {
        vi.advanceTimersByTime(seconds * 1000);
        fixture.detectChanges();
    }

    function pageText(): string {
        const page = fixture.nativeElement as HTMLElement;
        return (page.textContent ?? '').replace(/\s+/g, ' ').trim();
    }

    function clickButton(label: string): void {
        const page = fixture.nativeElement as HTMLElement;
        const button = Array.from(page.querySelectorAll('button'))
            .find((candidate) => candidate.textContent?.trim() === label);

        if (!button) {
            throw new Error(`Bouton introuvable : ${label}`);
        }

        button.click();
        fixture.detectChanges();
    }

    function expectFinalResult(): void {
        expect(pageText()).toContain('Résultat final');
        expect(pageText()).toContain('FC Martin · 2 – 1 · FC Montferrand');
        expect(pageText()).toContain('73′');
        expect(pageText()).not.toContain('Passer au résultat');
    }

    it('affiche un but même si la vitesse ×4 saute par-dessus sa minute', () => {
        openMatch();
        clickButton('×4');

        advance(4);
        expect(pageText()).toContain('16′');
        expect(pageText()).toContain('FC Martin · 0 – 0 · FC Montferrand');
        expect(pageText()).not.toContain('But au premier poteau');

        advance(1);
        expect(pageText()).toContain('20′');
        expect(pageText()).toContain('17′ · FC Martin · But au premier poteau');
        expect(pageText()).toContain('FC Martin · 1 – 0 · FC Montferrand');

        advance(4);
        expect(pageText()).toContain('Le gardien repousse');
        expect(pageText()).toContain('FC Martin · 1 – 0 · FC Montferrand');
    });

    it('avance automatiquement, se met en pause et reprend à la vitesse choisie', () => {
        openMatch();
        advance(3);
        expect(pageText()).toContain('3′');

        clickButton('Pause');
        advance(5);
        expect(pageText()).toContain('3′');
        expect(pageText()).not.toContain('Première offensive');

        clickButton('×2');
        clickButton('Reprendre');
        advance(1);
        expect(pageText()).toContain('5′');
        expect(pageText()).toContain('Première offensive');
    });

    it('affiche le résultat final quand le direct se termine naturellement', () => {
        openMatch();
        clickButton('×4');
        advance(23);

        expectFinalResult();
    });

    it('affiche le même résultat en passant directement à la fin, même en pause', () => {
        openMatch();
        clickButton('Pause');
        clickButton('Passer au résultat');

        expectFinalResult();
    });

    it('ne démarre pas le direct si l’identifiant ne correspond pas au prochain match', () => {
        openMatch(999);
        advance(5);

        expect(pageText()).toContain('Ce match n’est plus le prochain match');
        expect(pageText()).not.toContain('Passer au résultat');
    });
});