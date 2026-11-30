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
    };
    const clubApiMock = {
        getMyClub: vi.fn(),
        getMyHistory: vi.fn(),
    };
    clubApiMock.getMyHistory.mockReset();

    clubApiMock.getMyHistory.mockReturnValue(
        of(testHistory)
    );
    beforeEach(async () => {

        clubApiMock.getMyClub.mockReset();
        clubApiMock.getMyHistory.mockReset();

        clubApiMock.getMyClub.mockReturnValue(
            of(testClub)
        );

        clubApiMock.getMyHistory.mockReturnValue(
            of(testHistory)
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
});