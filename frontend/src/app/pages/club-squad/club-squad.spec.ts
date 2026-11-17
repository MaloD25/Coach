import { provideHttpClient } from '@angular/common/http';
import {
    HttpTestingController,
    provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';

import { ClubResponse, SquadPlayerResponse } from '../../core/club/club-api';
import { CLUB_SQUAD_KIT_IMAGE_LOADER, ClubSquad } from './club-squad';



const CLUB: ClubResponse = {
    id: 1,
    name: 'Coach FC',
    stadiumName: 'Coach Arena',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les Coachois',
    logoId: 'montagne',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36',
    balance: 0,
};

const OLISE: SquadPlayerResponse = {
    id: 42,
    name: 'Michael Olise',
    position: 'AD',
    overallRating: 89,
    cardTier: 'STAR',
};

function makeSquad(): SquadPlayerResponse[] {
    const positions = [
        'AG', 'BU', 'AD',
        'MC', 'MDC', 'MOC',
        'DG', 'DC', 'DC', 'DD',
        'G',
    ];

    return [...positions, ...positions].map((position, index) => ({
        id: index + 1,
        name: `Joueur ${index + 1}`,
        position,
        overallRating: 80,
        cardTier: 'TITULAIRE',
    }));
}

describe('ClubSquad', () => {
    let fixture: ComponentFixture<ClubSquad>;
    let http: HttpTestingController;
    let page: HTMLElement;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [ClubSquad],
            providers: [
                provideRouter([]),
                provideHttpClient(),
                provideHttpClientTesting(),
                {
                    provide: CLUB_SQUAD_KIT_IMAGE_LOADER,
                    useValue: vi.fn().mockRejectedValue(new Error('Image indisponible dans le test')),
                },
            ],
        }).compileComponents();

        http = TestBed.inject(HttpTestingController);
        fixture = TestBed.createComponent(ClubSquad);
        page = fixture.nativeElement as HTMLElement;
        fixture.detectChanges();
    });

    afterEach(() => http.verify());

    function respondWithClub(): void {
        http.expectOne({ method: 'GET', url: '/api/clubs/me' }).flush(CLUB);
    }

    function respondWithSquad(players: SquadPlayerResponse[]): void {
        http.expectOne({ method: 'GET', url: '/api/clubs/me/squad' }).flush(players);
        fixture.detectChanges();
    }

    it('affiche le chargement puis les informations du joueur', () => {
        expect(page.querySelector('[role="status"]')?.textContent)
            .toContain('Chargement de l’effectif');

        respondWithClub();
        respondWithSquad([OLISE]);

        expect(page.querySelector('[role="status"]')).toBeNull();

        const card = page.querySelector('.player-card app-player-card');

        expect(card?.querySelector('.card-name')?.textContent?.trim()).toBe('Michael Olise');
        expect(card?.querySelector('.card-position')?.textContent?.trim()).toBe('AD');
        expect(card?.querySelector('.card-rating')?.textContent?.trim())
            .toMatch(/^Note générale\s+89$/);
        expect(card?.querySelector('.card-header > span')?.textContent?.trim().toUpperCase())
            .toBe('STAR');
    });

    it('affiche le blason du club connecté dans la navbar', () => {
        respondWithClub();
        respondWithSquad([]);

        const logo = page.querySelector('.navbar-club-logo');
        expect(logo?.getAttribute('src'))
            .toBe('/images/club-creation/logos/logo-02-montagne.png');
        expect(logo?.getAttribute('alt')).toBe('Blason de Coach FC');
    });

    it('ouvre la carte du remplaçant sélectionné sans modifier le onze', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const starters = page.querySelectorAll('section[aria-labelledby="starters-title"] .player-card');
        const substitutes = page.querySelectorAll<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card',
        );

        expect(starters).toHaveLength(11);
        expect(substitutes).toHaveLength(11);

        const pitchNames = () =>
            Array.from(page.querySelectorAll('.pitch-name'), node => node.textContent?.trim());

        const lineupBefore = pitchNames();
        expect(lineupBefore).toHaveLength(11);
        expect(new Set(lineupBefore).size).toBe(11);

        const substitute = substitutes[0];
        const selectedName = substitute.querySelector('.card-name')?.textContent?.trim();
        expect(selectedName).toBeTruthy();
        substitute.click();
        fixture.detectChanges();

        expect(page.querySelector('#selected-player-title')?.textContent?.trim())
            .toBe(selectedName);
        expect(pitchNames()).toEqual(lineupBefore);

        const dialog = page.querySelector<HTMLDialogElement>('.player-card-dialog')!;
        const showModal = vi.fn();
        Object.defineProperty(dialog, 'showModal', { value: showModal });

        page.querySelector<HTMLButtonElement>('.view-player-card')!.click();
        fixture.detectChanges();

        expect(showModal).toHaveBeenCalledTimes(1);
        expect(dialog.querySelector('app-player-card .card-name')?.textContent?.trim())
            .toBe(selectedName);
        expect(page.querySelector<HTMLButtonElement>('.remove-player')?.disabled)
            .toBe(true);
    });

    it('affiche un message pour un club sans effectif', () => {
        respondWithClub();
        respondWithSquad([]);

        expect(page.textContent).toContain('Ton club n’a pas encore d’effectif.');
        expect(page.querySelector('.locker-layout')).toBeNull();
    });

    it('distingue une absence de club d’un effectif vide', () => {
        http.expectOne('/api/clubs/me').flush(null, { status: 204, statusText: 'No Content' });
        http.expectOne('/api/clubs/me/squad').flush(null, { status: 204, statusText: 'No Content' });
        fixture.detectChanges();

        expect(page.textContent).toContain('Aucun club associé à ce compte.');
        expect(page.querySelector('.locker-layout')).toBeNull();
    });

    it('affiche une erreur si le chargement de l’effectif échoue', () => {
        respondWithClub();
        http.expectOne('/api/clubs/me/squad').flush(null, {
            status: 500,
            statusText: 'Internal Server Error',
        });
        fixture.detectChanges();

        expect(page.querySelector('[role="alert"]')?.textContent)
            .toContain('Impossible de charger ton effectif.');
        expect(page.querySelector('[role="status"]')).toBeNull();
    });
});