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
    supportersCount: 0,
    stadiumLevel: 1,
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

    const starterKit = { modelId: 'classique', palette: {
        primaryColor: CLUB.primaryColor, secondaryColor: CLUB.secondaryColor, detailColor: CLUB.detailColor,
    } };
    const stripedKit = { modelId: 'rayures', palette: {
        primaryColor: '#112233', secondaryColor: '#123456', detailColor: '#DDEEFF',
    } };

    function respondWithClub(owned = [starterKit]): void {
        http.expectOne({ method: 'GET', url: '/api/clubs/me' }).flush(CLUB);
        http.expectOne({ method: 'GET', url: '/api/clubs/me/kits' }).flush({
            owned, activeModelId: 'classique', balance: CLUB.balance,
        });
    }

    it('affiche la sélection uniquement avec plusieurs maillots et confirme avec la palette du serveur', () => {
        respondWithClub([starterKit, stripedKit]);
        respondWithSquad(makeSquad());
        fixture.detectChanges();

        const dialog = page.querySelector<HTMLDialogElement>('.kit-selector')!;
        dialog.showModal = () => { dialog.open = true; };
        dialog.close = () => { dialog.open = false; };
        const trigger = page.querySelector<HTMLButtonElement>('.tactics-board-heading .kit-selector-trigger')!;
        expect(page.querySelector('.page-heading .kit-selector-trigger')).toBeNull();
        expect(trigger.getAttribute('aria-label')).toBe('Mes maillots');
        expect(trigger.title).toBe('Mes maillots');
        expect(trigger.querySelector('svg')).not.toBeNull();
        trigger.click();
        fixture.detectChanges();
        expect(dialog.querySelectorAll('app-kit-preview')).toHaveLength(2);
        expect(dialog.querySelector('strong')?.textContent).toBe('Équipé');
        const confirm = dialog.querySelector<HTMLButtonElement>('.kit-selector-actions button:last-child')!;
        expect(confirm.disabled).toBe(true);

        dialog.querySelectorAll<HTMLInputElement>('input')[1].click();
        fixture.detectChanges();
        confirm.click();
        fixture.detectChanges();
        expect(confirm.disabled).toBe(true);
        http.expectOne('/api/auth/csrf').flush(null);
        const request = http.expectOne({ method: 'PUT', url: '/api/clubs/me/kits/active' });
        expect(request.request.body).toEqual({ modelId: 'rayures' });
        request.flush({ owned: [starterKit, stripedKit], activeModelId: 'rayures', balance: CLUB.balance });
        fixture.detectChanges();
        expect(dialog.open).toBe(false);
        expect(fixture.componentInstance.club()).toMatchObject({
            homeKitId: 'rayures', ...stripedKit.palette, balance: CLUB.balance,
        });
        expect(TestBed.inject(CLUB_SQUAD_KIT_IMAGE_LOADER)).toHaveBeenCalledWith(
            '/images/club-creation/maillots/rayures/mask-primary.png',
        );
    });

    it('masque la sélection pour un club qui possède uniquement son maillot initial', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        fixture.detectChanges();
        expect(page.querySelector('.kit-selector-trigger')).toBeNull();
    });

    function respondToRecovery(slots = fixture.componentInstance.lineup()): void {
        http.expectOne('/api/clubs/me/squad').flush(fixture.componentInstance.players());
        http.expectOne({ method: 'GET', url: '/api/clubs/me/lineup' }).flush(slots);
        http.expectOne('/api/clubs/me/match-configuration').flush(fixture.componentInstance.matchConfiguration());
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
            http.expectOne({
                method: 'GET',
                url: '/api/clubs/me/match-configuration',
            }).flush({
                formationCode: 'F433',
                tacticCode: 'BALANCED',
            });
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

        expect(card?.getAttribute('data-coach-theme')).toBe('master');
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
        expect(logo?.querySelector('img')?.getAttribute('src'))
            .toBe('/images/club-creation/logos/logo-02-montagne.png');
        expect(logo?.getAttribute('aria-label')).toBe('Blason de Coach FC');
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
        expect(dialog.textContent).toContain('Chargement');
        const selectedId = fixture.componentInstance.selectedPlayer()!.id;
        http.expectOne({ method: 'GET', url: `/api/players/${selectedId}` }).flush({
            nationality: 'Norway',
            realClubName: 'Manchester City',
            leagueName: 'Premier League',
        });
        fixture.detectChanges();

        expect(dialog.querySelector('app-player-card .card-name')?.textContent?.trim())
            .toBe(selectedName);
        expect(dialog.textContent).toContain('Norvège');
        expect(dialog.textContent).toContain('Manchester City');
        expect(dialog.textContent).toContain('Premier League');
        expect(substitute.textContent).not.toContain('Manchester City');
        expect(pitchNames()).toEqual(lineupBefore);
        expect(page.querySelector<HTMLButtonElement>('.remove-player')?.disabled)
            .toBe(false);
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

        // Répondre également à la nouvelle requête de configuration.
        http.expectOne(
            '/api/clubs/me/match-configuration'
        ).flush({
            formationCode: 'F433',
            tacticCode: 'BALANCED',
        });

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

        expect(fixture.componentInstance.pendingPlayerId()).toBe(12);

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

    function tapCard(index: number): void {
        const event = new MouseEvent('click', { bubbles: true });
        Object.defineProperty(event, 'pointerType', { value: 'touch' });
        page.querySelectorAll('.roster-card-button')[index].dispatchEvent(event);
        fixture.detectChanges();
    }

    it('retrouve les actions du joueur sélectionné sur le terrain depuis les tactiques', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        fixture.componentInstance.selectTab('tactics');
        fixture.detectChanges();
        page.querySelector<HTMLButtonElement>('.pitch-player')!.click();
        fixture.detectChanges();
        expect(fixture.componentInstance.activeTab()).toBe('squad');
        expect(page.querySelector('.move-player')).not.toBeNull();
        http.expectNone('/api/auth/csrf');
    });

    it('échange deux titulaires au toucher une seule fois après validation du serveur', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        tapCard(0);
        expect(document.activeElement).toBe(page.querySelector('.pitch'));
        const target = page.querySelectorAll<HTMLButtonElement>('.pitch-player')[6];
        target.click();
        target.click();
        expect(fixture.componentInstance.lineup()[0].playerId).toBe(1);
        http.expectOne('/api/auth/csrf').flush(null);
        const put = http.expectOne({ method: 'PUT', url: '/api/clubs/me/lineup' });
        expect(put.request.body[0]).toEqual({ slotIndex: 0, playerId: 7 });
        expect(put.request.body[6]).toEqual({ slotIndex: 6, playerId: 1 });
        put.flush(null, { status: 204, statusText: 'No Content' });
        fixture.detectChanges();
        expect(fixture.componentInstance.lineup()[0].playerId).toBe(7);
        expect(fixture.componentInstance.pendingPlayerId()).toBeNull();
        expect(page.textContent).toContain('Onze mis à jour.');
    });

    it('refuse un gardien dans le champ et permet d’annuler au clavier sans écriture', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        tapCard(10);
        const target = page.querySelector<HTMLButtonElement>('.pitch-player')!;
        target.click();
        fixture.detectChanges();
        expect(page.querySelector('[role="alert"]')?.textContent).toContain('Échange impossible');
        target.dispatchEvent(new KeyboardEvent('keydown', { bubbles: true, key: 'Escape' }));
        expect(fixture.componentInstance.pendingPlayerId()).toBeNull();
        expect(fixture.componentInstance.lineupError()).toBe('');
    });

    it('complète un unique poste vide avec un remplaçant et conserve la composition sur erreur', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        fixture.componentInstance.lineup.update(slots => slots.slice(1));
        fixture.detectChanges();
        tapCard(11);
        page.querySelector<HTMLButtonElement>('.pitch-empty')!.click();
        http.expectOne('/api/auth/csrf').flush(null);
        const put = http.expectOne({ method: 'PUT', url: '/api/clubs/me/lineup' });
        expect(put.request.body).toHaveLength(11);
        expect(put.request.body).toContainEqual({ slotIndex: 0, playerId: 12 });
        put.flush(null, { status: 500, statusText: 'Server Error' });
        respondToRecovery();
        expect(fixture.componentInstance.lineup()).toHaveLength(10);
        expect(fixture.componentInstance.lineupError()).toContain('Impossible');

        fixture.detectChanges();
        page.querySelector<HTMLButtonElement>('.pitch-empty')!.click();
        http.expectOne('/api/auth/csrf').flush(null);
        http.expectOne({ method: 'PUT', url: '/api/clubs/me/lineup' })
            .flush(null, { status: 204, statusText: 'No Content' });
        expect(fixture.componentInstance.lineup()).toHaveLength(11);
        expect(fixture.componentInstance.lineup()).toContainEqual({ slotIndex: 0, playerId: 12 });
        expect(fixture.componentInstance.lineupError()).toBe('');
    });

    it('accepte uniquement un remplaçant compatible sur le poste vacant par glissement', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        const component = fixture.componentInstance;
        component.lineup.update(slots => slots.slice(1));
        fixture.detectChanges();
        const empty = page.querySelector('.pitch-empty')!;
        dragPlayer(page.querySelector('.pitch-player')!, empty);
        http.expectNone('/api/auth/csrf');
        expect(component.lineup()).toHaveLength(10);

        const reserve = page.querySelectorAll('section[aria-labelledby="substitutes-title"] .player-card');
        dragPlayer(reserve[1], empty);
        http.expectOne('/api/auth/csrf').flush(null);
        const put = http.expectOne({ method: 'PUT', url: '/api/clubs/me/lineup' });
        expect(put.request.body).toContainEqual({ slotIndex: 0, playerId: 12 });
        expect(component.lineup()).toHaveLength(10);
        put.flush(null, { status: 204, statusText: 'No Content' });
        expect(new Set(component.lineup().map(slot => slot.playerId)).size).toBe(11);
    });

    it('permet de glisser un remplaçant sur un titulaire', () => {
        respondWithClub();
        respondWithSquad(makeSquad().map(player => player.id === 12 ? { ...player, position: 'MG' } : player));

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

        respondToRecovery();
        fixture.detectChanges();

        // La composition initiale est conservée.
        expect(fixture.componentInstance.lineup()[0].playerId).toBe(1);

        expect(page.querySelector('[role="alert"]')?.textContent)
            .toContain('Impossible d’enregistrer le changement');
    });

    it('affiche le 3-5-2 sans modifier les titulaires', () => {

        respondWithClub();

        const players = makeSquad();

        http.expectOne('/api/clubs/me/squad').flush(players);

        const slots = players.slice(0, 11).map((player, index) => ({
            slotIndex: index,
            playerId: player.id,
        }));

        http.expectOne('/api/clubs/me/lineup').flush(slots);

        http.expectOne(
            '/api/clubs/me/match-configuration'
        ).flush({
            formationCode: 'F352',
            tacticCode: 'BALANCED',
        });

        fixture.detectChanges();

        // Le bon dispositif est affiché.
        expect(page.querySelector('.tactics-board h2')?.textContent)
            .toContain('3-5-2');

        // Deux attaquants, cinq milieux, trois défenseurs, un gardien.
        const lineSizes = Array.from(
            page.querySelectorAll('.pitch-line'),
            line => line.querySelectorAll('.pitch-player').length
        );

        expect(lineSizes).toEqual([2, 5, 3, 1]);

        // Les 11 titulaires et leurs emplacements sont inchangés.
        expect(fixture.componentInstance.lineup()).toEqual(slots);

        // Aucun enregistrement automatique du onze.
        http.expectNone({
            method: 'PUT',
            url: '/api/clubs/me/lineup',
        });
    });

    it('change de formation sans modifier le onze', () => {

        respondWithClub();
        respondWithSquad(makeSquad());

        const initialLineup = [
            ...fixture.componentInstance.lineup()
        ];

        // Ouvrir l'onglet Formation.
        const tabs = page.querySelectorAll<HTMLButtonElement>(
            '.locker-tabs button'
        );

        tabs[1].click();
        fixture.detectChanges();

        expect(page.querySelectorAll('.formation-choice'))
            .toHaveLength(8);

        // Sélectionner le 3-5-2.
        const formationButton = page.querySelector<HTMLButtonElement>(
            '.formation-choice:nth-child(6)'
        )!;

        formationButton.click();

        // Initialisation CSRF.
        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/match-configuration',
        });

        expect(request.request.body).toEqual({
            formationCode: 'F352',
            tacticCode: 'BALANCED',
        });

        // Le onze ne doit pas être sauvegardé à nouveau.
        http.expectNone('/api/clubs/me/lineup');

        request.flush({
            formationCode: 'F352',
            tacticCode: 'BALANCED',
        });

        fixture.detectChanges();

        expect(fixture.componentInstance.formation().label)
            .toBe('3-5-2');

        expect(fixture.componentInstance.lineup())
            .toEqual(initialLineup);

        expect(page.querySelector('.tactics-board h2')?.textContent)
            .toContain('3-5-2');
    });

    it('sauvegarde la tactique sans changer la formation ni le onze', () => {

        respondWithClub();
        respondWithSquad(makeSquad());

        const initialLineup = [
            ...fixture.componentInstance.lineup()
        ];

        // Ouvrir l'onglet Tactiques.
        const tabs = page.querySelectorAll<HTMLButtonElement>(
            '.locker-tabs button'
        );

        tabs[2].click();
        fixture.detectChanges();

        expect(page.querySelectorAll('.tactic-choice'))
            .toHaveLength(6);

        // Sélectionner Pressing intense.
        const tacticButton = page.querySelector<HTMLButtonElement>(
            '[data-tactic-code="HIGH_PRESS"]'
        )!;

        tacticButton.click();

        // Initialisation CSRF.
        http.expectOne('/api/auth/csrf').flush(null);

        const request = http.expectOne({
            method: 'PUT',
            url: '/api/clubs/me/match-configuration',
        });

        expect(request.request.body).toEqual({
            formationCode: 'F433',
            tacticCode: 'HIGH_PRESS',
        });

        request.flush({
            formationCode: 'F433',
            tacticCode: 'HIGH_PRESS',
        });

        fixture.detectChanges();

        // La tactique a changé.
        expect(fixture.componentInstance.matchConfiguration()?.tacticCode)
            .toBe('HIGH_PRESS');

        // La formation reste identique.
        expect(fixture.componentInstance.formation().label)
            .toBe('4-3-3');

        // Les titulaires sont conservés.
        expect(fixture.componentInstance.lineup())
            .toEqual(initialLineup);

        // Aucun changement de composition n'a été envoyé.
        http.expectNone('/api/clubs/me/lineup');
    });

    it('annule le retrait sans supprimer le joueur', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        page.querySelector<HTMLButtonElement>('.pitch-player')!.click();
        fixture.detectChanges();

        const dialog = page.querySelector<HTMLDialogElement>(
            '.remove-player-dialog'
        )!;

        const showModal = vi.fn();

        const close = vi.fn(() => {
            dialog.dispatchEvent(new Event('close'));
        });

        Object.defineProperty(dialog, 'showModal', {
            value: showModal,
        });

        Object.defineProperty(dialog, 'close', {
            value: close,
        });

        const info = page.querySelector<HTMLDialogElement>('.player-card-dialog')!;
        info.showModal = vi.fn();
        info.close = vi.fn();
        page.querySelector<HTMLButtonElement>('.view-player-card')!.click();
        fixture.detectChanges();
        http.expectOne('/api/players/' + fixture.componentInstance.selectedPlayer()!.id).flush({});
        expect(info.querySelector('app-player-card')?.getAttribute('data-coach-theme')).toBe('master');

        // Ouvrir la confirmation.
        page.querySelector<HTMLButtonElement>(
            '.remove-player'
        )!.click();

        fixture.detectChanges();

        expect(showModal).toHaveBeenCalledTimes(1);
        expect(dialog.textContent).toContain('Joueur 1');

        // Annuler le retrait.
        dialog.querySelector<HTMLButtonElement>(
            '.removal-cancel'
        )!.click();

        fixture.detectChanges();

        expect(close).toHaveBeenCalledTimes(1);

        // Aucun appel HTTP de suppression.
        http.expectNone('/api/clubs/me/squad/1');

        // Le joueur est toujours présent.
        expect(
            fixture.componentInstance.players()?.length
        ).toBe(22);
    });

    it.each([false, true])('retire un remplaçant et actualise l’effectif, réponse perdue = %s', lost => {
        const players = makeSquad();

        respondWithClub();
        respondWithSquad(players);

        // Sélectionner le premier remplaçant : joueur 12.
        const substitutes = page.querySelectorAll<HTMLButtonElement>(
            'section[aria-labelledby="substitutes-title"] .player-card'
        );

        substitutes[0].click();
        fixture.detectChanges();

        const dialog = page.querySelector<HTMLDialogElement>(
            '.remove-player-dialog'
        )!;

        const showModal = vi.fn();
        const close = vi.fn();

        Object.defineProperty(dialog, 'showModal', {
            value: showModal,
        });

        Object.defineProperty(dialog, 'close', {
            value: close,
        });

        const info = page.querySelector<HTMLDialogElement>('.player-card-dialog')!;
        info.showModal = vi.fn();
        info.close = vi.fn();
        page.querySelector<HTMLButtonElement>('.view-player-card')!.click();
        fixture.detectChanges();
        http.expectOne('/api/players/' + fixture.componentInstance.selectedPlayer()!.id).flush({});
        expect(info.querySelector('app-player-card')?.getAttribute('data-coach-theme')).toBe('master');

        // Ouvrir la confirmation.
        page.querySelector<HTMLButtonElement>(
            '.remove-player'
        )!.click();

        fixture.detectChanges();

        expect(showModal).toHaveBeenCalledTimes(1);
        expect(dialog.textContent).toContain('Joueur 12');

        // Confirmer.
        dialog.querySelector<HTMLButtonElement>(
            '.removal-confirm'
        )!.click();

        // Protection CSRF.
        http.expectOne('/api/auth/csrf').flush(null);

        // Suppression réelle via l'API.
        const request = http.expectOne(
            '/api/clubs/me/squad/12'
        );

        expect(request.request.method).toBe('DELETE');

        if (lost) {
            request.error(new ProgressEvent('error'));
        } else {
            request.flush(null, { status: 204, statusText: 'No Content' });
        }

        // Le composant recharge les données.
        http.expectOne('/api/clubs/me/squad')
            .flush(players.filter(player => player.id !== 12));

        http.expectOne('/api/clubs/me/lineup')
            .flush(players.slice(0, 11).map((player, index) => ({
                slotIndex: index,
                playerId: player.id,
            })));

        if (lost) {
            http.expectOne('/api/clubs/me/match-configuration').flush(fixture.componentInstance.matchConfiguration());
        }
        fixture.detectChanges();

        expect(
            fixture.componentInstance.players()?.length
        ).toBe(21);

        expect(
            fixture.componentInstance.players()?.some(
                player => player.id === 12
            )
        ).toBe(false);

        expect(
            fixture.componentInstance.lineup().length
        ).toBe(11);

        expect(close).toHaveBeenCalledTimes(1);
    });


    it('retrouve la formation sauvegardée après une réponse perdue', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        fixture.componentInstance.selectFormation('F352');
        http.expectOne('/api/auth/csrf').flush(null);
        const url = '/api/clubs/me/match-configuration';
        const put = http.expectOne({ method: 'PUT', url });
        put.error(new ProgressEvent('error'));
        http.expectOne('/api/clubs/me/squad').flush(makeSquad());
        http.expectOne('/api/clubs/me/lineup').flush(fixture.componentInstance.lineup());
        http.expectOne({ method: 'GET', url }).flush(put.request.body);
        expect(fixture.componentInstance.matchConfiguration()?.formationCode).toBe('F352');
        http.expectNone('/api/auth/csrf');
    });

    it('relit le onze officiel après perte du PUT sans réécrire', () => {
        respondWithClub();
        respondWithSquad(makeSquad());
        dragPlayer(page.querySelector('.pitch-player')!, page.querySelectorAll('.pitch-player')[1]);
        http.expectOne('/api/auth/csrf').flush(null);
        const put = http.expectOne({ method: 'PUT', url: '/api/clubs/me/lineup' });
        put.error(new ProgressEvent('error'));
        http.expectOne('/api/clubs/me/squad').error(new ProgressEvent('error'));
        fixture.detectChanges();
        fixture.componentInstance.selectFormation('F352');
        http.expectNone('/api/auth/csrf');
        fixture.componentInstance.loadSquad();
        respondToRecovery(put.request.body);
        expect(fixture.componentInstance.lineup()).toEqual(put.request.body);
        http.expectNone('/api/auth/csrf');
    });
});
