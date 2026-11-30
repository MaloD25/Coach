import {
    ComponentFixture,
    TestBed,
} from '@angular/core/testing';

import { provideRouter } from '@angular/router';

import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
    ClubApi,
    type ClubResponse,
    type ClubHistoryResponse,
} from '../../core/club/club-api';

import { ClubLife } from './club-life';

describe('ClubLife', () => {

    let fixture: ComponentFixture<ClubLife>;
    let component: ClubLife;

    const testClub: ClubResponse = {
        id: 1,
        name: 'FC Montpellier',
        stadiumName: 'Stade des Lions',
        city: 'Montpellier',
        country: 'France',
        supportersName: 'Les Lions',
        logoId: 'lion',
        homeKitId: 'classique',
        primaryColor: '#006341',
        secondaryColor: '#F6F0DC',
        detailColor: '#F4BB36',
        balance: 0,
    };

    const testHistory: ClubHistoryResponse = {
        stats: {
            seasons: 2,
            wins: 18,
            goalsFor: 54,
            goalsAgainst: 21,
        },
        trophies: {
            championsLeague: 0,
            europaLeague: 0,
            league: 2,
            nationalCup: 1,
        },
        topScorer: {
            player: {
                id: 42,
                name: 'Attaquant test',
                position: 'BU',
                overallRating: 91,
                cardTier: 'STAR',
            },
            goals: 23,
        },
        trophySeasons: {
            championsLeague: [],
            europaLeague: [],
            league: [
                {
                    seasonId: 2,
                    startsOn: '2027-08-15',
                },
                {
                    seasonId: 1,
                    startsOn: '2026-08-15',
                },
            ],
            nationalCup: [
                {
                    seasonId: 1,
                    startsOn: '2026-08-15',
                },
            ],
        },
    };

    const clubApiMock = {
        getMyClub: vi.fn(),
        getMyHistory: vi.fn(),
        getMyHistoricalScorers: vi.fn(),
    };

    beforeEach(async () => {

        clubApiMock.getMyClub.mockReset();
        clubApiMock.getMyHistory.mockReset();
        clubApiMock.getMyHistoricalScorers.mockReset();

        clubApiMock.getMyClub.mockReturnValue(
            of(testClub)
        );

        clubApiMock.getMyHistory.mockReturnValue(
            of(testHistory)
        );

        clubApiMock.getMyHistoricalScorers.mockReturnValue(
            of([])
        );

        await TestBed.configureTestingModule({
            imports: [ClubLife],

            providers: [
                provideRouter([]),

                {
                    provide: ClubApi,
                    useValue: clubApiMock,
                },
            ],
        }).compileComponents();

        fixture = TestBed.createComponent(ClubLife);
        component = fixture.componentInstance;
    });

    // =====================================
    // UTILITAIRE POUR LES FENÊTRES MODALES
    // =====================================

    function prepareDialog(): HTMLDialogElement {

        fixture.detectChanges();

        const dialog = (
            fixture.nativeElement as HTMLElement
        ).querySelector('dialog')!;

        Object.defineProperties(dialog, {

            showModal: {
                configurable: true,
                value: vi.fn(() => {
                    dialog.setAttribute('open', '');
                }),
            },

            close: {
                configurable: true,
                value: vi.fn(() => {
                    dialog.removeAttribute('open');

                    dialog.dispatchEvent(
                        new Event('close')
                    );
                }),
            },
        });

        return dialog;
    }

    // =====================================
    // CHARGEMENT DU CLUB
    // =====================================

    it('doit créer la page Vie du club', () => {

        fixture.detectChanges();

        expect(component).toBeTruthy();
    });

    it('charge et affiche les informations du club', () => {

        fixture.detectChanges();

        expect(clubApiMock.getMyClub)
            .toHaveBeenCalledOnce();

        expect(component.club()).toEqual(testClub);

        expect(component.loading()).toBe(false);

        expect(component.clubLogoUrl()).toBe(
            '/images/club-creation/logos/logo-01-lion.png'
        );

        const element =
            fixture.nativeElement as HTMLElement;

        expect(element.textContent)
            .toContain('FC Montpellier');

        expect(element.textContent)
            .toContain('Vie du club');
    });

    it('affiche un chargement avant la réponse', () => {

        const response =
            new Subject<ClubResponse | null>();

        clubApiMock.getMyClub.mockReturnValue(
            response
        );

        fixture.detectChanges();

        expect(component.loading()).toBe(true);

        expect(fixture.nativeElement.textContent)
            .toContain('Chargement du club');

        response.next(testClub);
        response.complete();

        fixture.detectChanges();

        expect(component.loading()).toBe(false);
    });

    it('affiche une erreur si le club est indisponible', () => {

        clubApiMock.getMyClub.mockReturnValue(
            throwError(() => new Error('Erreur serveur'))
        );

        fixture.detectChanges();

        expect(component.loading()).toBe(false);

        expect(fixture.nativeElement.textContent)
            .toContain(
                'Impossible de charger les informations du club.'
            );
    });

    it('gère une absence de club', () => {

        clubApiMock.getMyClub.mockReturnValue(
            of(null)
        );

        fixture.detectChanges();

        expect(component.club()).toBeNull();

        expect(fixture.nativeElement.textContent)
            .toContain('Aucun club trouvé.');
    });

    it('affiche toutes les sections de la vie du club', () => {

        fixture.detectChanges();

        const element =
            fixture.nativeElement as HTMLElement;

        const sections = [
            'app-private-navbar',
            'app-trophy-cabinet',
            'app-club-history',
            'app-club-journal',
            'app-stadium-card',
            'app-shop-preview',
        ];

        for (const section of sections) {

            expect(
                element.querySelector(section)
            ).not.toBeNull();
        }
    });

    // =====================================
    // HISTORIQUE DU CLUB
    // =====================================

    it('affiche les véritables statistiques et trophées', () => {

        fixture.detectChanges();

        expect(clubApiMock.getMyHistory)
            .toHaveBeenCalledOnce();

        expect(component.historyStats())
            .toEqual(testHistory.stats);

        expect(component.trophyCounts())
            .toEqual(testHistory.trophies);

        expect(component.topScorer())
            .toEqual(testHistory.topScorer);

        const element =
            fixture.nativeElement as HTMLElement;

        expect(
            element.querySelector(
                '[data-stat="wins"] .history-stat-value'
            )?.textContent?.trim()
        ).toBe('18');

        expect(
            element.querySelector(
                '[data-trophy="league"] .trophy-count'
            )?.textContent?.trim()
        ).toBe('×2');

        expect(element.textContent)
            .toContain('23 buts');

        expect(element.textContent)
            .toContain('Attaquant test');
    });

    it('garde le club visible pendant le chargement de l’historique', () => {

        const response =
            new Subject<ClubHistoryResponse>();

        clubApiMock.getMyHistory.mockReturnValue(
            response
        );

        fixture.detectChanges();

        expect(component.historyLoading()).toBe(true);

        expect(component.historyStats()).toBeNull();

        expect(fixture.nativeElement.textContent)
            .toContain('FC Montpellier');

        expect(fixture.nativeElement.textContent)
            .toContain("Chargement de l'historique");

        response.next(testHistory);
        response.complete();

        fixture.detectChanges();

        expect(component.historyLoading()).toBe(false);

        expect(component.historyStats())
            .toEqual(testHistory.stats);
    });

    it('isole une erreur de chargement de l’historique', () => {

        clubApiMock.getMyHistory.mockReturnValue(
            throwError(() => new Error('Erreur serveur'))
        );

        fixture.detectChanges();

        expect(component.historyLoading()).toBe(false);

        expect(component.historyStats()).toBeNull();

        expect(component.trophyCounts()).toBeNull();

        expect(component.topScorer()).toBeNull();

        expect(component.club()).toEqual(testClub);

        expect(component.errorMessage()).toBe('');

        expect(fixture.nativeElement.textContent)
            .toContain('Historique du club indisponible.');

        expect(fixture.nativeElement.textContent)
            .toContain('FC Montpellier');

        expect(
            fixture.nativeElement.querySelector(
                'app-stadium-card'
            )
        ).not.toBeNull();

        expect(
            fixture.nativeElement.querySelector(
                'app-shop-preview'
            )
        ).not.toBeNull();
    });

    it('ne charge pas l’historique en l’absence de club', () => {

        clubApiMock.getMyClub.mockReturnValue(
            of(null)
        );

        fixture.detectChanges();

        expect(clubApiMock.getMyHistory)
            .not.toHaveBeenCalled();
    });

    // =====================================
    // HISTORIQUE DES TROPHÉES
    // =====================================

    it('affiche les saisons remportées en cliquant sur un trophée', () => {

        const dialog = prepareDialog();

        const button = (
            fixture.nativeElement as HTMLElement
        ).querySelector<HTMLButtonElement>(
            '[data-trophy="league"]'
        )!;

        button.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);

        expect(component.activeDialog())
            .toBe('trophy');

        expect(dialog.textContent)
            .toContain('2027 / 2028');

        expect(dialog.textContent)
            .toContain('2026 / 2027');

        expect(
            dialog.querySelectorAll('.trophy-season-row')
        ).toHaveLength(2);

        expect(clubApiMock.getMyHistoricalScorers)
            .not.toHaveBeenCalled();
    });

    it('affiche un message pour une compétition sans trophée', () => {

        const dialog = prepareDialog();

        const button = (
            fixture.nativeElement as HTMLElement
        ).querySelector<HTMLButtonElement>(
            '[data-trophy="champions-league"]'
        )!;

        button.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);

        expect(dialog.textContent)
            .toContain(
                'Aucun trophée remporté dans cette compétition.'
            );
    });

    // =====================================
    // CLASSEMENT HISTORIQUE DES BUTEURS
    // =====================================

    it('charge le classement uniquement au clic sur les buts', () => {

        clubApiMock.getMyHistoricalScorers.mockReturnValue(
            of([
                testHistory.topScorer!,
                {
                    player: {
                        id: 43,
                        name: 'Second attaquant',
                        position: 'BU',
                        overallRating: 85,
                        cardTier: 'TITULAIRE',
                    },
                    goals: 12,
                },
            ])
        );

        const dialog = prepareDialog();

        expect(clubApiMock.getMyHistoricalScorers)
            .not.toHaveBeenCalled();

        const button = (
            fixture.nativeElement as HTMLElement
        ).querySelector<HTMLButtonElement>(
            '[data-stat="goals-for"] button'
        )!;

        button.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);

        expect(clubApiMock.getMyHistoricalScorers)
            .toHaveBeenCalledOnce();

        expect(component.activeDialog())
            .toBe('scorers');

        const rows = dialog.querySelectorAll(
            '.scorers-table tbody tr'
        );

        expect(rows).toHaveLength(2);

        expect(rows[0].textContent)
            .toContain('Attaquant test');

        expect(rows[0].textContent)
            .toContain('23');

        expect(rows[1].textContent)
            .toContain('Second attaquant');
    });

    it('ferme la fenêtre historique avec la croix', () => {

        const dialog = prepareDialog();

        component.openScorers();

        fixture.detectChanges();

        const closeButton =
            dialog.querySelector<HTMLButtonElement>(
                '.history-dialog-close'
            )!;

        closeButton.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(false);

        expect(component.activeDialog()).toBeNull();
    });

    it('affiche une erreur lorsque le classement est indisponible', () => {

        clubApiMock.getMyHistoricalScorers.mockReturnValue(
            throwError(() => new Error('Erreur serveur'))
        );

        const dialog = prepareDialog();

        component.openScorers();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);

        expect(component.scorersLoading()).toBe(false);

        expect(dialog.textContent)
            .toContain(
                'Impossible de charger le classement des buteurs.'
            );

        expect(component.club()).toEqual(testClub);
    });
});