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

    const clubApiMock = {
        getMyClub: vi.fn(),
    };

    beforeEach(async () => {

        clubApiMock.getMyClub.mockReset();

        clubApiMock.getMyClub.mockReturnValue(
            of(testClub)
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
});