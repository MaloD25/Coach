import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { CareerCalendarApi, type CompetitionScorers } from '../../core/calendar/career-calendar-api';
import { CompetitionScorersPanel } from './competition-scorers-panel';

describe('CompetitionScorersPanel', () => {
    const empty: CompetitionScorers = {
        seasonId: 12, competitionCode: 'CHAMPIONS_LEAGUE', playedMatches: 0,
        fullyCoveredMatches: 0, complete: true, scorers: [],
    };
    const getCompetitionScorers = vi.fn<CareerCalendarApi['getCompetitionScorers']>();

    beforeEach(() => {
        getCompetitionScorers.mockReset();
        TestBed.configureTestingModule({
            providers: [{ provide: CareerCalendarApi, useValue: { getCompetitionScorers } }],
        });
    });

    function open() {
        const fixture = TestBed.createComponent(CompetitionScorersPanel);
        fixture.componentRef.setInput('code', 'CHAMPIONS_LEAGUE');
        fixture.componentRef.setInput('detailsLabel', 'Classement');
        fixture.detectChanges();
        const page: HTMLElement = fixture.nativeElement;
        expect(getCompetitionScorers).not.toHaveBeenCalled();
        page.querySelector<HTMLButtonElement>('button[aria-controls="competition-scorers"]')!.click();
        fixture.detectChanges();
        return { fixture, page };
    }

    it.each([
        [empty, 'Aucun match n’a encore été joué.'],
        [{ ...empty, playedMatches: 1, fullyCoveredMatches: 1 }, 'Aucun but n’a encore été enregistré'],
        [{ ...empty, playedMatches: 2, complete: false }, 'Les données disponibles ne permettent pas'],
    ] as const)('distingue les classements vides', (response, message) => {
        getCompetitionScorers.mockReturnValue(of(response));
        expect(open().page.textContent).toContain(message);
    });

    it('affiche le chargement, les données partielles, les blasons et tous les ex æquo', () => {
        const request = new Subject<CompetitionScorers>();
        getCompetitionScorers.mockReturnValue(request);
        const { fixture, page } = open();
        expect(page.textContent).toContain('Chargement des buteurs');
        request.next({
            ...empty, playedMatches: 8, fullyCoveredMatches: 6, complete: false,
            scorers: Array.from({ length: 22 }, (_, i) => ({
                position: 1, playerNumber: i + 1, playerName: 'Alex Martin', catalogPlayerId: null,
                teamId: i % 2, teamName: 'Union Nord', goals: 5, appearances: 4,
                clubLogoId: i === 0 ? 541 : null, customClubLogoId: i === 1 ? 'lion' : null,
            })),
        });
        fixture.detectChanges();
        expect(page.textContent).toContain('6 matchs sur 8');
        const scrollRegion = page.querySelector<HTMLElement>('.scorers-scroll')!;
        expect(scrollRegion.getAttribute('tabindex')).toBe('0');
        expect(scrollRegion.getAttribute('role')).toBe('region');
        expect(scrollRegion.getAttribute('aria-label')).toBe('Classement des buteurs');
        const rows = scrollRegion.querySelectorAll('tbody tr');
        expect(rows).toHaveLength(22);
        expect(rows[21].querySelector('td')?.textContent).toBe('1');
        expect(rows[0].textContent).toMatch(/Alex Martin.*Union Nord.*4.*5/s);
        expect(rows[0].querySelector('img')?.getAttribute('src')).toBe('/api/club-logos/541.png?size=64');
        expect(rows[1].querySelector('img')?.getAttribute('src')).toContain('logo-01-lion.png');
        expect(rows[2].querySelector('img')?.getAttribute('src')).toBe('/images/club-generic.svg');
    });

    it('permet de réessayer après une erreur', () => {
        getCompetitionScorers.mockReturnValueOnce(throwError(() => new Error('Serveur indisponible')))
            .mockReturnValueOnce(of(empty));
        const { fixture, page } = open();
        expect(page.querySelector('[role="alert"]')?.textContent).toContain('Impossible');
        page.querySelector<HTMLButtonElement>('#competition-scorers button')!.click();
        fixture.detectChanges();
        expect(page.textContent).toContain('Aucun match n’a encore été joué.');
        expect(getCompetitionScorers).toHaveBeenCalledTimes(2);
    });
});
