import { ProfileSettings } from '../../core/profile/profile-settings';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import type { BallonOrPlace, BallonOrStatus, BallonOrView } from '../../core/calendar/ballon-or';
import { CareerCalendarApi } from '../../core/calendar/career-calendar-api';
import { BallonOrCeremony } from './ballon-or-ceremony';

describe('BallonOrCeremony', () => {
    const winnerName = 'Alexandre de la Côte Atlantique-Montagne Internationale';
    const place = (rank: number, name: string): BallonOrPlace => ({
        rank, name, teamId: rank, playerNumber: 10, team: 'Union Internationale de la Côte Atlantique',
        position: 'BU', family: 'ATTACK',
        card: rank === 1 ? {
            overallRating: 91, cardTier: 'GOAT', clubLogoId: 541,
            customClubLogoId: null, catalogPlayerId: 10, realClubId: 1,
        } : null,
        appearances: 36, minutes: 2980, goals: 16, cleanSheets: 8, cupGoals: 0, cupAppearances: 0,
        saves: null, trophies: ['CHAMPIONS'],
        score: { individual: 41, collective: 12, regularity: 9, trophies: 8, total: 70 },
        byCompetition: [
            { competitionId: 1, competition: { code: 'PILOT_LEAGUE', name: 'Ligue nationale', foreignLeagueId: null },
                appearances: 27, minutes: 2200, goals: 12, cleanSheets: 6 },
            { competitionId: 2, competition: { code: 'CHAMPIONS_LEAGUE', name: 'Ligue des champions', foreignLeagueId: null },
                appearances: 9, minutes: 780, goals: 4, cleanSheets: 2 },
            { competitionId: 3, competition: { code: 'EUROPA_LEAGUE', name: 'Ligue Europa', foreignLeagueId: null },
                appearances: 0, minutes: 0, goals: 0, cleanSheets: 0 },
        ],
    });
    const first = place(1, winnerName);
    const second = place(2, 'Deuxième Joueur');
    const third = place(3, 'Troisième Joueur');
    const unavailable = (status: BallonOrStatus): BallonOrView => ({
        status, snapshot: null, historicalWinner: null,
    });
    const available = (...podium: BallonOrPlace[]): BallonOrView => ({
        status: 'AVAILABLE', historicalWinner: null,
        snapshot: { schemaVersion: 1, scope: 'INTERNATIONAL', formulaVersion: 'A2-G0.627', podium },
        clubPaths: {
            1: [
                { code: 'PILOT_LEAGUE', name: 'Ligue nationale', position: 2, finish: null },
                { code: 'NATIONAL_CUP', name: 'Coupe nationale', position: null, finish: 'QUARTER_FINAL' },
                { code: 'CHAMPIONS_LEAGUE', name: 'Ligue des champions', position: null, finish: 'WINNER' },
            ],
            2: [{ code: 'FOREIGN_LEAGUE:1', name: 'Bundesliga', position: 1, finish: null }],
        },
    });
    const prepareBallonOr = vi.fn<CareerCalendarApi['prepareBallonOr']>();
    const getSeasonReport = vi.fn();
    let fixture: ComponentFixture<BallonOrCeremony>;
    let page: HTMLElement;

    beforeEach(() => {
        vi.useFakeTimers();
        vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: false })));
        prepareBallonOr.mockReset();
        getSeasonReport.mockReset();
        TestBed.configureTestingModule({
            imports: [BallonOrCeremony],
            providers: [{ provide: CareerCalendarApi, useValue: { prepareBallonOr, getSeasonReport } }],
        });
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
    });

    function render(award: BallonOrView) {
        fixture = TestBed.createComponent(BallonOrCeremony);
        fixture.componentRef.setInput('award', award);
        fixture.componentRef.setInput('seasonId', 42);
        fixture.componentRef.setInput('season', '2026/27');
        const stage = fixture.nativeElement.querySelector('dialog') as HTMLDialogElement;
        stage.showModal = () => { stage.open = true; };
        stage.close = () => { stage.open = false; };
        fixture.detectChanges();
        page = fixture.nativeElement;
    }

    it('ferme la cérémonie par Échap, annule les délais et restitue le focus', () => {
        render(available(first, second, third));
        click();
        const dialog = page.querySelector('dialog')!;
        expect(dialog.open).toBe(true);
        dialog.dispatchEvent(new Event('cancel', { cancelable: true }));
        fixture.detectChanges();
        expect(dialog.open).toBe(false);
        // Le retour du focus programme selectionchange dans le DOM de test.
        vi.advanceTimersByTime(0);
        expect(vi.getTimerCount()).toBe(0);
        expect(document.activeElement).toBe(page.querySelector('.ceremony-action'));
    });

    function click() {
        page.querySelector<HTMLButtonElement>('.ceremony-action')!.click();
        fixture.detectChanges();
    }

    function advance(ms: number) {
        vi.advanceTimersByTime(ms);
        fixture.detectChanges();
    }

    it('affiche immédiatement le podium si son animation est désactivée dans le profil', () => {
        const settings = TestBed.inject(ProfileSettings);
        vi.spyOn(settings, 'value').mockReturnValue({ ...settings.value(), ballonOrAnimation: false });
        render(available(first, second, third));
        click();
        expect(page.querySelector('h3')?.textContent).toBe(winnerName);
        expect(page.querySelectorAll('.card-back')).toHaveLength(0);
    });

    it('réutilise le snapshot et révèle le podium de la troisième à la première place', () => {
        render(available(first, second, third));
        expect(page.textContent).not.toContain(winnerName);
        click();
        expect([...page.querySelectorAll('.podium li')].map(li => li.getAttribute('data-rank')))
            .toEqual(['2', '1', '3']);
        expect(page.querySelectorAll('.card-back')).toHaveLength(3);
        expect(page.querySelectorAll('.podium-select')).toHaveLength(0);
        [first, second, third].forEach(player => expect(page.textContent).not.toContain(player.name));
        advance(1700);
        expect(page.textContent).toContain(third.name);
        expect(page.textContent).not.toContain(second.name);
        advance(2200);
        expect(page.textContent).toContain(second.name);
        expect(page.textContent).not.toContain(winnerName);
        expect(page.querySelectorAll('.podium-select')).toHaveLength(0);
        advance(2800);
        expect(page.querySelector('h3')?.textContent).toBe(winnerName);
        expect(page.querySelector('.stats')?.textContent).toContain('70 / 100');
        const rows = page.querySelectorAll('.competition-paths > div');
        expect(rows[0].querySelector('dt')?.textContent).toBe('Ligue nationale');
        expect(rows[0].querySelector('.goals')?.textContent).toBe('12 buts');
        expect(rows[1].querySelector('.goals')).toBeNull();
        expect(rows[2].querySelector('dt')?.textContent).toBe('Ligue des champions');
        expect(rows[2].querySelector('.goals')?.textContent).toBe('4 buts');
        expect(page.textContent).not.toContain('Ligue Europa');
        expect(page.querySelector('.competition-paths')?.textContent).toContain('Ligue nationale2e');
        expect(page.querySelector('.competition-paths')?.textContent).toContain('Coupe nationaleQuart de finale');
        expect(page.querySelector('.competition-paths')?.textContent).toContain('Ligue des championsVainqueur');
        expect(page.querySelector('.winner details')).toBeNull();
        expect(page.textContent).not.toContain('Trophées pris en compte');
        expect(prepareBallonOr).not.toHaveBeenCalled();
    });

    it('sélectionne chaque carte et affiche les statistiques et parcours de son club sans requête', () => {
        vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true })));
        render(available({ ...first, trophies: [] }, { ...second, family: 'KEEPER', position: 'G', cleanSheets: 14 },
            { ...third, family: 'DEFENSE', goals: 3 }));
        click();
        const button = (rank: number) => page.querySelector<HTMLButtonElement>(`[data-rank="${rank}"] .podium-select`)!;
        const select = (rank: number) => {
            button(rank).click();
            fixture.detectChanges();
            expect(button(rank).getAttribute('aria-pressed')).toBe('true');
            expect(page.querySelectorAll('.podium-select[aria-pressed="true"]')).toHaveLength(1);
        };
        expect(button(1).getAttribute('aria-pressed')).toBe('true');
        expect(page.querySelector('.competition-paths')?.textContent).toContain('Vainqueur');
        select(2);
        expect(button(2).getAttribute('aria-label')).toContain(second.name);
        expect(page.querySelector('#ballon-or-player h3')?.textContent).toBe(second.name);
        expect(page.querySelector('#ballon-or-player .season')?.textContent).toContain('2e du Ballon d’Or');
        expect(page.querySelector('.stats')?.textContent).toContain('Matchs sans encaisser14');
        expect(page.querySelector('.competition-paths')?.textContent).toContain('Bundesliga1er — Champion');
        expect(page.querySelector('.competition-paths')?.textContent).not.toContain('Coupe');
        select(3);
        expect(page.querySelector('#ballon-or-player h3')?.textContent).toBe(third.name);
        expect(page.querySelector('#ballon-or-player .season')?.textContent).toContain('3e du Ballon d’Or');
        expect(page.querySelector('.stats')?.textContent).toContain('Buts3');
        expect(page.textContent).toContain('Aucun parcours officiel disponible');
        select(1);
        expect(page.querySelector('#ballon-or-player h3')?.textContent).toBe(winnerName);
        select(2);
        click();
        click();
        expect(button(1).getAttribute('aria-pressed')).toBe('true');
        expect(prepareBallonOr).not.toHaveBeenCalled();
        expect(getSeasonReport).not.toHaveBeenCalled();
    });

    it('attend une seule préparation officielle et passe l’animation sur demande', () => {
        const response = new Subject<BallonOrView>();
        prepareBallonOr.mockReturnValue(response);
        render(unavailable('NOT_PREPARED'));
        expect(prepareBallonOr).not.toHaveBeenCalled();
        click();
        click();
        expect(prepareBallonOr).toHaveBeenCalledExactlyOnceWith(42);
        expect(page.querySelector('[role="status"]')?.textContent).toContain('calcul');
        expect(page.querySelector('.podium')).toBeNull();
        response.next(available(first, second, third));
        response.complete();
        fixture.detectChanges();
        click();
        expect(page.querySelectorAll('app-player-card')).toHaveLength(3);
        expect(page.querySelector('.reveal-animated')).toBeNull();
        expect(page.querySelector('.card-rating')?.textContent).toContain('91');
        expect(page.querySelector('.card-club-logo img[src="/api/club-logos/541.png?size=64"]')).not.toBeNull();
        expect(page.querySelector('[data-rank="2"] .card-rating')).toBeNull();
        expect(vi.getTimerCount()).toBe(0);
        click();
        expect(page.textContent).not.toContain(winnerName);
        click();
        expect(page.querySelector('h3')?.textContent).toBe(winnerName);
        expect(prepareBallonOr).toHaveBeenCalledTimes(1);
    });

    it('relit le résultat officiel avant de répéter une commande dont la réponse a échoué', () => {
        prepareBallonOr.mockReturnValue(throwError(() => new Error('offline')));
        getSeasonReport
            .mockReturnValueOnce(throwError(() => new Error('offline')))
            .mockReturnValueOnce(of({ ballonOr: available(first) }));
        render(unavailable('NOT_PREPARED'));
        click();
        expect(page.querySelector('[role="alert"]')?.textContent).toContain('Impossible');
        click();
        expect(getSeasonReport.mock.calls).toEqual([[42], [42]]);
        expect(prepareBallonOr).toHaveBeenCalledTimes(1);
        expect(page.querySelectorAll('.card-back')).toHaveLength(1);
    });

    it('relance la commande si la relecture confirme que le résultat reste à préparer', () => {
        const unprepared = unavailable('NOT_PREPARED');
        prepareBallonOr
            .mockReturnValueOnce(throwError(() => new Error('offline')))
            .mockReturnValueOnce(of(unavailable('INSUFFICIENT_COVERAGE')));
        getSeasonReport.mockReturnValue(of({ ballonOr: unprepared }));
        render(unprepared);
        click();
        click();
        expect(prepareBallonOr).toHaveBeenCalledTimes(2);
        expect(page.textContent).toContain('ne suffisent pas');
        expect(page.querySelector('button')).toBeNull();
    });

    it('révèle immédiatement un podium incomplet en mode mouvement réduit', () => {
        vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true })));
        render(available({ ...first, family: 'KEEPER', position: 'G', trophies: [] }, second));
        click();
        expect(page.querySelectorAll('app-player-card')).toHaveLength(2);
        expect(page.querySelector('.reveal-animated')).toBeNull();
        expect(page.textContent).toContain('Matchs sans encaisser');
        expect(page.querySelectorAll('.podium-select')).toHaveLength(2);
        expect(page.querySelector('.winner')?.textContent).not.toMatch(/Buts|Arrêts/);
        expect(vi.getTimerCount()).toBe(0);
    });

    it.each([
        ['NO_ELIGIBLE_CANDIDATE', 'Aucun joueur'],
        ['INSUFFICIENT_COVERAGE', 'ne suffisent pas'],
        ['PILOT', 'championnat pilote'],
        ['HISTORICAL_UNAVAILABLE', 'Aucune récompense'],
    ] as const)('explique le statut %s sans créer de podium', (status, message) => {
        render(unavailable(status));
        expect(page.textContent).toContain(message);
        expect(page.querySelector('button, .podium')).toBeNull();
        expect(prepareBallonOr).not.toHaveBeenCalled();
    });

    it('présente seulement les données conservées pour une récompense historique', () => {
        render({
            ...unavailable('HISTORICAL'),
            historicalWinner: { teamId: 1, playerNumber: 8, name: 'Joueur historique', team: 'Coach FC',
                position: 'MC', points: 133, appearances: 28, goals: 7, cleanSheets: 0 },
        });
        expect(page.textContent).not.toContain('Joueur historique');
        click();
        expect(page.querySelector('h3')?.textContent).toBe('Joueur historique');
        expect(page.textContent).toContain('Indice historique133');
        expect(page.textContent).not.toContain('/ 100');
        expect(page.querySelector('.podium')).toBeNull();
    });

    it('se désabonne de la préparation lors de la navigation et ignore une réponse tardive', () => {
        const response = new Subject<BallonOrView>();
        prepareBallonOr.mockReturnValue(response);
        render(unavailable('NOT_PREPARED'));
        click();
        expect(response.observed).toBe(true);
        fixture.destroy();
        expect(response.observed).toBe(false);
        render(available(second, first));
        response.next(available(first, second, third));
        expect(page.querySelector('.podium')).toBeNull();
        expect(vi.getTimerCount()).toBe(0);
    });

    it('annule les révélations programmées à la destruction', () => {
        render(available(first, second, third));
        click();
        expect(vi.getTimerCount()).toBe(3);
        fixture.destroy();
        expect(vi.getTimerCount()).toBe(0);
    });
});
