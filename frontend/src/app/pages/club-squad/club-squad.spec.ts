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
        http.expectOne({
            method: 'GET',
            url: '/api/clubs/me/squad',
        }).flush(players);

        if (players.length > 0) {
            const slots = players.slice(0, 11).map((player, index) => ({
                slotIndex: index,
                playerId: player.id,
            }));

            http.expectOne({
                method: 'GET',
                url: '/api/clubs/me/lineup',
            }).flush(slots);
        }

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
            .toContain('Impossible de charger ton effectif ou ta composition.');
        expect(page.querySelector('[role="status"]')).toBeNull();
    });


    it('affiche le onze réellement sauvegardé', () => {
        respondWithClub();

        http.expectOne('/api/clubs/me/squad').flush(makeSquad());

        const slots = Array.from({ length: 11 }, (_, index) => ({
            slotIndex: index,
            playerId: index === 0 ? 12 : index + 1,
        }));

        http.expectOne('/api/clubs/me/lineup').flush(slots);
        fixture.detectChanges();

        const pitchNames = Array.from(
            page.querySelectorAll('.pitch-name'),
            node => node.textContent?.trim()
        );

        expect(pitchNames[0]).toBe('Joueur 12');
        expect(pitchNames).not.toContain('Joueur 1');

        const substitutes = page.querySelector(
            'section[aria-labelledby="substitutes-title"]'
        );

        expect(substitutes?.textContent).toContain('Joueur 1');
    });

    it('titularise un remplaçant et sauvegarde le nouveau onze', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const substitutes = page.querySelectorAll<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        );

        // Le joueur 12 est sur le banc.
        substitutes[0].click();
        fixture.detectChanges();

        const promote = page.querySelector<HTMLButtonElement>(
            '.promote-player'
        );

        expect(promote).not.toBeNull();
        promote!.click();
        fixture.detectChanges();

        expect(fixture.componentInstance.pendingSubstituteId()).toBe(12);

        expect(page.textContent).toContain(
            'Clique sur le titulaire à remplacer'
        );

        // Remplacer le joueur 1 à l'emplacement 0.
        const firstStarter = page.querySelector<HTMLButtonElement>(
            '.pitch-player'
        );

        firstStarter!.click();
        fixture.detectChanges();

        expect(fixture.componentInstance.lineupError()).toBe('');
        expect(fixture.componentInstance.saving()).toBe(true);
        // Le service prépare le jeton CSRF.
        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/lineup',
        });

        expect(request.request.body).toHaveLength(11);
        expect(request.request.body[0]).toEqual({
            slotIndex: 0,
            playerId: 12,
        });

        request.flush(null, {
            status: 204,
            statusText: 'No Content',
        });

        fixture.detectChanges();

        const pitchNames = Array.from(
            page.querySelectorAll('.pitch-name'),
            node => node.textContent?.trim()
        );

        expect(pitchNames[0]).toBe('Joueur 12');
        expect(page.textContent).not.toContain('Composition enregistrée.');
    });



    it('affiche le bouton Titulariser uniquement pour un remplaçant', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        // Sélectionner un titulaire.
        const firstStarter =
            page.querySelector<HTMLButtonElement>('.pitch-player');

        firstStarter!.click();
        fixture.detectChanges();

        // Un titulaire ne peut pas se titulariser lui-même.
        expect(page.querySelector('.promote-player')).toBeNull();

        // Sélectionner un remplaçant.
        const firstSubstitute =
            page.querySelector<HTMLButtonElement>(
                'section[aria-labelledby="substitutes-title"] .player-card'
            );

        firstSubstitute!.click();
        fixture.detectChanges();

        // Le bouton est disponible pour un remplaçant.
        expect(page.querySelector('.promote-player')).not.toBeNull();

        // Les anciens badges ont volontairement été retirés.
        expect(page.querySelector('.lineup-role')).toBeNull();
    });


    it('indique visuellement le choix du titulaire à remplacer', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const firstSubstitute =
            page.querySelector<HTMLButtonElement>(
                'section[aria-labelledby="substitutes-title"] .player-card'
            );

        firstSubstitute!.click();
        fixture.detectChanges();

        page.querySelector<HTMLButtonElement>(
            '.promote-player'
        )!.click();

        fixture.detectChanges();

        expect(
            page.querySelector('.pitch')?.classList.contains(
                'is-choosing-replacement'
            )
        ).toBe(true);

        expect(
            page.querySelector('.promote-player')?.textContent
        ).toContain('ANNULER');
    });


    function dragPlayer(source: Element, target: Element): void {
        source.dispatchEvent(
            new Event('dragstart', { bubbles: true, cancelable: true })
        );

        fixture.detectChanges();

        target.dispatchEvent(
            new Event('dragover', { bubbles: true, cancelable: true })
        );

        target.dispatchEvent(
            new Event('drop', { bubbles: true, cancelable: true })
        );

        fixture.detectChanges();
    }

    it('permet de glisser un remplaçant sur un titulaire', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const substitute = page.querySelector<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        )!;

        const starter = page.querySelector<HTMLButtonElement>(
            '.pitch-player'
        )!;

        dragPlayer(substitute, starter);

        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/lineup',
        });

        expect(request.request.body).toHaveLength(11);
        expect(request.request.body[0]).toEqual({
            slotIndex: 0,
            playerId: 12,
        });

        request.flush(null, {
            status: 204,
            statusText: 'No Content',
        });

        fixture.detectChanges();

        expect(fixture.componentInstance.lineup()[0].playerId).toBe(12);
        expect(page.querySelector('.pitch-name')?.textContent)
            .toContain('Joueur 12');
    });

    it('permet de glisser un titulaire sur un remplaçant', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const starter = page.querySelector<HTMLButtonElement>(
            '.pitch-player'
        )!;

        const substitute = page.querySelector<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        )!;

        dragPlayer(starter, substitute);

        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/lineup',
        });

        expect(request.request.body[0]).toEqual({
            slotIndex: 0,
            playerId: 12,
        });

        request.flush(null, {
            status: 204,
            statusText: 'No Content',
        });

        fixture.detectChanges();

        expect(fixture.componentInstance.lineup()[0].playerId).toBe(12);
    });

    it('refuse le glisser-déposer d’un gardien sur un joueur de champ', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const substitutes = page.querySelectorAll<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        );

        // Le joueur 22 est le deuxième gardien.
        const goalkeeper = substitutes[10];

        // Le joueur 1 est ailier gauche.
        const outfieldPlayer = page.querySelector<HTMLButtonElement>(
            '.pitch-player'
        )!;

        dragPlayer(goalkeeper, outfieldPlayer);

        // Aucun enregistrement ne doit être déclenché.
        http.expectNone('/api/auth/csrf');
        http.expectNone('/api/clubs/me/lineup');

        expect(fixture.componentInstance.lineup()[0].playerId).toBe(1);
    });

    it('conserve le onze en cas d’erreur pendant le glisser-déposer', () => {
        respondWithClub();
        respondWithSquad(makeSquad());

        const substitute = page.querySelector<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        )!;

        const starter = page.querySelector<HTMLButtonElement>(
            '.pitch-player'
        )!;

        dragPlayer(substitute, starter);

        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/lineup',
        });

        request.flush(
            { error: 'Erreur serveur' },
            {
                status: 500,
                statusText: 'Internal Server Error',
            }
        );

        fixture.detectChanges();

        // La composition initiale est conservée.
        expect(fixture.componentInstance.lineup()[0].playerId).toBe(1);

        expect(page.querySelector('[role="alert"]')?.textContent)
            .toContain('Impossible d’enregistrer le changement');
    });

});