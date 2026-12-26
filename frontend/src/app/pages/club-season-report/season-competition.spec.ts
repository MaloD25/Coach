import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { CareerCalendarApi } from '../../core/calendar/career-calendar-api';
import { SeasonCompetition } from './season-competition';

describe('SeasonCompetition', () => {
    function render(before: number, after: number) {
        const api = {
            getSeasonOverview: vi.fn().mockReturnValueOnce(of({ seasonId: before }))
                .mockReturnValueOnce(of({ seasonId: after })),
            getStandings: vi.fn().mockReturnValue(of([{ teamId: 1, teamName: 'Club de référence' }])),
            getCompetitionScorers: vi.fn().mockReturnValue(of({
                seasonId: 18, competitionCode: 'PILOT_LEAGUE', scorers: [],
            })),
        };
        TestBed.configureTestingModule({ providers: [{ provide: CareerCalendarApi, useValue: api }] });
        const fixture = TestBed.createComponent(SeasonCompetition);
        fixture.componentRef.setInput('seasonId', 17);
        fixture.componentRef.setInput('competition', { code: 'PILOT_LEAGUE', title: 'Championnat' });
        fixture.detectChanges();
        return { fixture, page: fixture.nativeElement as HTMLElement, api };
    }

    it('refuse la lecture nationale si la saison active est déjà différente', () => {
        const { page, api } = render(18, 18);
        expect(api.getStandings).not.toHaveBeenCalled();
        expect(page.textContent).toContain('indisponibles pour cette saison');
    });

    it('écarte les résultats si la saison change pendant la lecture', () => {
        const { page, api } = render(17, 18);
        expect(api.getStandings).toHaveBeenCalledTimes(1);
        expect(page.textContent).not.toContain('Club de référence');
        expect(page.textContent).toContain('indisponibles pour cette saison');
    });

    it('cible les buteurs de la saison du bilan et rejette une réponse étrangère', () => {
        const { fixture, page, api } = render(17, 17);
        expect(page.textContent).toContain('Club de référence');
        page.querySelector<HTMLButtonElement>('[aria-controls="competition-scorers"]')!.click();
        fixture.detectChanges();
        expect(api.getCompetitionScorers).toHaveBeenCalledWith('PILOT_LEAGUE', 17);
        expect(page.querySelector('[role=alert]')?.textContent).toContain('Impossible');
    });
});
