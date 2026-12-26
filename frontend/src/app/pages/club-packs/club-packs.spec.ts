import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';

import type { PackAvailability, PackOpening } from '../../core/pack/pack-api';
import { ClubPacks } from './club-packs';
import { CurrentClub } from '../../core/club/current-club';

describe('ClubPacks', () => {
    const url = '/api/clubs/me/packs/availability';
    let httpMock: HttpTestingController;

    const openedPack: PackOpening = {
        confirmed: false,
        packNumber: 1,
        openedAt: '2026-11-17T16:00:00Z',
        cards: [
            { id: 1, name: 'Carte une', position: 'DC', overallRating: 68, cardTier: 'TKT' },
            { id: 2, name: 'Carte deux', position: 'MC', overallRating: 75, cardTier: 'ROOKIE' },
            { id: 3, name: 'Carte trois', position: 'MDC', overallRating: 83, cardTier: 'TITULAIRE' },
            { id: 4, name: 'Carte quatre', position: 'AD', overallRating: 89, cardTier: 'STAR' },
            { id: 5, name: 'Carte cinq', position: 'BU', overallRating: 94, cardTier: 'GOAT' },
        ],
    };

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [ClubPacks],
            providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
        }).compileComponents();

        httpMock = TestBed.inject(HttpTestingController);

        TestBed.inject(CurrentClub).load().subscribe();

        httpMock.expectOne({
            method: 'GET',
            url: '/api/clubs/me',
        }).flush({
            id: 1,
            name: 'Coach FC',
            stadiumName: 'Coach Arena',
            city: 'Montpellier',
            country: 'France',
            supportersName: null,
            logoId: 'lion',
            homeKitId: 'classique',
            primaryColor: '#006341',
            secondaryColor: '#F6F0DC',
            detailColor: '#F4BB36',
            balance: 0,
            supportersCount: 0,
            stadiumLevel: 1,
        });
    });

    afterEach(() => {
        httpMock.verify();
    });

    function flushAvailability(status: PackAvailability): void {
        httpMock.expectOne({ method: 'GET', url }).flush(status);
    }

    it('consulte une carte révélée et un pack confirmé sans changer les choix de recrutement', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.componentInstance.opening.set(openedPack);
        fixture.detectChanges();
        httpMock.expectOne(url).flush(null, { status: 204, statusText: 'No Content' });
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const dialog = page.querySelector<HTMLDialogElement>('.player-card-dialog')!;
        dialog.showModal = () => { dialog.open = true; };
        dialog.close = () => {
            dialog.open = false;
            dialog.dispatchEvent(new Event('close'));
        };
        httpMock.expectNone('/api/players/1');
        page.querySelector('.reveal-stack app-player-card')!.dispatchEvent(new Event('animationend'));
        fixture.detectChanges();
        page.querySelector<HTMLButtonElement>('.reveal-actions .pack-card-details')!.click();
        httpMock.expectOne({ method: 'GET', url: '/api/players/1' }).flush({
            nationality: null,
            realClubName: 'Racing',
            leagueName: 'La Liga',
        });
        fixture.detectChanges();

        expect(dialog.open).toBe(true);
        expect(dialog.textContent).toContain('Non renseignée');
        expect(dialog.textContent).toContain('Racing');
        expect(dialog.textContent).toContain('Liga');
        expect(dialog.textContent).not.toContain('La Liga');
        expect(fixture.componentInstance.cardIndex()).toBe(0);

        dialog.close();
        fixture.componentInstance.opening.set({ ...openedPack, confirmed: true });
        fixture.componentInstance.reviewing.set(true);
        fixture.detectChanges();
        page.querySelector<HTMLButtonElement>('.review-cards [aria-label="Voir la carte de Carte deux"]')!.click();
        httpMock.expectOne({ method: 'GET', url: '/api/players/2' }).flush({
            nationality: null,
            realClubName: null,
            leagueName: null,
        });
        fixture.detectChanges();

        expect(dialog.querySelector('.card-name')?.textContent?.trim()).toBe('Carte deux');
        expect(Array.from(dialog.querySelectorAll('dd'), element => element.textContent?.trim()))
            .toEqual(['Non renseignée', 'Non renseigné', 'Non renseigné']);
        expect(fixture.componentInstance.selectedIds()).toEqual([]);
    });

    it('classe MG et MD parmi les milieux lors du choix des départs', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.componentInstance.squadPlayers.set([
            { ...openedPack.cards[0], position: 'MG' },
            { ...openedPack.cards[1], position: 'MD' },
        ]);
        expect(fixture.componentInstance.departureGroups().find(group => group.label === 'Milieux')
            ?.players.map(player => player.position)).toEqual(['MG', 'MD']);
    });

    it('affiche un pack en réserve et active le bouton d’ouverture', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        flushAvailability({
            available: true,
            nextAvailableAt: null,
            packNumber: 1,
            availablePacks: 1,
            nextRefillAt: new Date(Date.now() + 20 * 60 * 1000).toISOString(),
        });

        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const logo = page.querySelector<HTMLElement>(
            'app-club-logo.navbar-club-logo'
        );

        expect(logo).not.toBeNull();
        expect(logo?.getAttribute('role')).toBe('img');
        expect(logo?.getAttribute('aria-label')).toBe('Blason de Coach FC');

        expect(page.textContent).toContain('1/3');
        expect(page.querySelector<HTMLButtonElement>('.open-pack-button')?.disabled).toBe(false);
    });

    it('reconsulte le serveur quand une réserve vide atteint la fin du chrono', () => {
        vi.useFakeTimers();
        vi.setSystemTime(new Date('2026-11-17T16:00:00Z'));

        const fixture = TestBed.createComponent(ClubPacks);
        try {
            fixture.detectChanges();

            flushAvailability({
                available: false,
                nextAvailableAt: '2026-11-17T16:00:02Z',
                packNumber: 2,
                availablePacks: 0,
                nextRefillAt: '2026-11-17T16:00:02Z',
            });

            fixture.detectChanges();

            const page = fixture.nativeElement as HTMLElement;
            const button = page.querySelector<HTMLButtonElement>('.open-pack-button')!;

            expect(page.textContent).toContain('0/3');
            expect(page.textContent).toContain('00:02');
            expect(button.disabled).toBe(true);

            vi.advanceTimersByTime(2000);
            fixture.detectChanges();

            expect(page.textContent).toContain('00:00');
            expect(page.textContent).toContain('0/3');
            expect(button.disabled).toBe(true);

            flushAvailability({
                available: true,
                nextAvailableAt: null,
                packNumber: 2,
                availablePacks: 1,
                nextRefillAt: '2026-11-17T16:20:02Z',
            });

            fixture.detectChanges();

            expect(page.textContent).toContain('1/3');
            expect(button.disabled).toBe(false);
        } finally {
            fixture.destroy();
            vi.useRealTimers();
        }
    });

    it('continue le chrono avec des packs en réserve et l’arrête à 3/3', () => {
        vi.useFakeTimers();
        vi.setSystemTime(new Date('2026-11-17T16:00:00Z'));

        const fixture = TestBed.createComponent(ClubPacks);
        try {
            fixture.detectChanges();

            flushAvailability({
                available: true,
                nextAvailableAt: null,
                packNumber: 2,
                availablePacks: 2,
                nextRefillAt: '2026-11-17T16:00:02Z',
            });

            fixture.detectChanges();

            const page = fixture.nativeElement as HTMLElement;
            const button = page.querySelector<HTMLButtonElement>('.open-pack-button')!;

            expect(page.textContent).toContain('2/3');
            expect(page.textContent).toContain('00:02');
            expect(button.disabled).toBe(false);

            vi.advanceTimersByTime(2000);
            fixture.detectChanges();

            expect(page.textContent).toContain('2/3');
            expect(page.textContent).toContain('00:00');

            flushAvailability({
                available: true,
                nextAvailableAt: null,
                packNumber: 2,
                availablePacks: 3,
                nextRefillAt: null,
            });

            fixture.detectChanges();

            expect(page.textContent).toContain('3/3');
            expect(page.textContent).toContain('Réserve pleine');
            expect(page.querySelector('progress')).toBeNull();
            expect(button.disabled).toBe(false);

            vi.advanceTimersByTime(10_000);
            httpMock.expectNone(url);
        } finally {
            fixture.destroy();
            vi.useRealTimers();
        }
    });

    it('affiche une erreur si le serveur ne répond pas correctement', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        httpMock.expectOne({ method: 'GET', url }).flush(null, {
            status: 500,
            statusText: 'Internal Server Error',
        });

        fixture.detectChanges();

        const alert = fixture.nativeElement.querySelector('[role="alert"]');
        expect(alert?.textContent).toContain('Impossible de vérifier la disponibilité du pack.');
    });

    it('abandonne une réponse lente au départ et arrête le contrôle de recharge', () => {
        vi.useFakeTimers();
        const fixture = TestBed.createComponent(ClubPacks);
        try {
            fixture.detectChanges();
            flushAvailability({
                available: true, availablePacks: 1, packNumber: 1,
                nextAvailableAt: null, nextRefillAt: new Date(Date.now() + 1000).toISOString(),
            });
            const page = fixture.nativeElement as HTMLElement;
            fixture.detectChanges();
            page.querySelector<HTMLButtonElement>('.pack-art-button')!.click();
            httpMock.expectOne('/api/auth/csrf').flush(null);
            const pending = httpMock.expectOne({ method: 'POST', url: '/api/clubs/me/packs/1/open' });
            vi.advanceTimersByTime(2000);
            fixture.componentInstance.openPack();
            expect(fixture.componentInstance.packActionPending()).toBe(true);
            expect(fixture.componentInstance.opening()).toBeNull();
            fixture.destroy();
            expect(pending.cancelled).toBe(true);
            vi.advanceTimersByTime(6000);
            httpMock.expectNone(url);
        } finally {
            if (!fixture.componentRef.hostView.destroyed) fixture.destroy();
            vi.useRealTimers();
        }
    });

    it('libère le verrou après échec sans rejouer automatiquement une ouverture', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();
        flushAvailability({
            available: true, availablePacks: 3, packNumber: 1, nextAvailableAt: null, nextRefillAt: null,
        });
        fixture.componentInstance.openPack();
        httpMock.expectOne('/api/auth/csrf').flush(null);
        httpMock.expectOne('/api/clubs/me/packs/1/open').flush(null, { status: 500, statusText: 'Error' });
        fixture.detectChanges();
        expect(fixture.componentInstance.packActionPending()).toBe(false);
        expect(fixture.componentInstance.animatingPack()).toBe(false);
        expect(fixture.componentInstance.opening()).toBeNull();
        expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Impossible');
    });

    it('attend le retournement de chaque carte MASTER sans raccourci ni nouvelle ouverture', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.componentInstance.opening.set(openedPack);
        fixture.detectChanges();
        flushAvailability({
            available: false, availablePacks: 0, packNumber: 2, nextAvailableAt: null, nextRefillAt: null,
        });
        const page = fixture.nativeElement as HTMLElement;
        expect(page.textContent).not.toContain('Accélérer');
        expect(page.querySelectorAll('.fan app-player-card')).toHaveLength(3);
        for (const card of openedPack.cards) {
            fixture.componentInstance.advanceReveal();
            expect(fixture.componentInstance.currentCard()?.id).toBe(card.id);
            expect(fixture.componentInstance.reviewing()).toBe(false);
            page.querySelector('.reveal-stack app-player-card')!.dispatchEvent(new Event('animationend'));
            fixture.componentInstance.advanceReveal();
            fixture.detectChanges();
        }
        httpMock.expectOne('/api/clubs/me/squad').flush([]);
        fixture.detectChanges();
        const cards = page.querySelectorAll('.review-cards app-player-card[data-coach-theme="master"] .card');
        expect(Array.from(cards, card => card.getAttribute('data-tier'))).toEqual(openedPack.cards.map(c => c.cardTier));
        expect(fixture.componentInstance.selectedIds()).toEqual([]);
        httpMock.expectNone('/api/auth/csrf');
    });

    it('ignore un double clic et révèle les cartes une par une', () => {
        vi.useFakeTimers();

        const fixture = TestBed.createComponent(ClubPacks);

        try {
            fixture.detectChanges();

            flushAvailability({
                available: true,
                nextAvailableAt: null,
                packNumber: 1,
                availablePacks: 1,
                nextRefillAt: new Date(Date.now() + 20 * 60 * 1000).toISOString(),
            });

            fixture.detectChanges();

            const page = fixture.nativeElement as HTMLElement;
            const openButton = page.querySelector<HTMLButtonElement>('.open-pack-button')!;

            openButton.click();
            openButton.click();

            httpMock.expectOne({ method: 'GET', url: '/api/auth/csrf' }).flush(null);
            httpMock.expectOne({
                method: 'POST',
                url: '/api/clubs/me/packs/1/open',
            }).flush(openedPack);

            vi.advanceTimersByTime(869);
            expect(fixture.componentInstance.opening()).toBeNull();
            vi.advanceTimersByTime(1);
            fixture.detectChanges();

            expect(page.textContent).toContain('Carte 1 sur 5');
            expect(document.activeElement).toBe(page.querySelector('.reveal-counter'));
            expect(page.querySelector('.reveal-stack app-player-card')?.textContent).toContain('Carte une');
            expect(page.textContent).not.toContain('Carte deux');

            page.querySelector('.reveal-stack app-player-card')!.dispatchEvent(new Event('animationend'));
            fixture.detectChanges();
            page.querySelector<HTMLButtonElement>('.open-pack-button')!.click();
            fixture.detectChanges();

            expect(page.textContent).toContain('Carte 2 sur 5');
            expect(page.querySelector('.reveal-stack app-player-card')?.textContent).toContain('Carte deux');
            expect(page.textContent).not.toContain('Carte une');

            for (let index = 0; index < 4; index++) {
                const button = page.querySelector<HTMLButtonElement>('.open-pack-button')!;
                const stack = page.querySelector<HTMLElement>('.reveal-stack');
                expect(button.disabled).toBe(true);
                stack!.querySelector('app-player-card')!.dispatchEvent(new Event('animationend'));
                fixture.detectChanges();
                expect(button.disabled).toBe(false);

                button.click();
                fixture.detectChanges();
            }

            httpMock.expectOne({
                method: 'GET',
                url: '/api/clubs/me/squad',
            }).flush(Array.from({ length: 28 }, (_, index) => ({
                id: 100 + index,
                name: `Joueur ${index + 1}`,
                position: 'MC',
                overallRating: 75,
                cardTier: 'ROOKIE',
            })));

            fixture.detectChanges();

            expect(page.textContent).toContain('Bilan du pack');
            expect(document.activeElement).toBe(page.querySelector('#pack-review-title'));
            expect(page.textContent).toContain('28/30');
            expect(page.querySelectorAll('.review-cards app-player-card')).toHaveLength(5);

            const choices = page.querySelectorAll<HTMLButtonElement>('.review-card-button');

            choices[0].click();
            choices[1].click();
            fixture.detectChanges();

            expect(page.textContent).toContain('2/5 cartes sélectionnées');
            expect(page.textContent).toContain('Tu as assez de places pour ces recrues.');

            choices[2].click();
            fixture.detectChanges();

            expect(page.textContent).toContain('3/5 cartes sélectionnées');
            expect(page.textContent).toContain('Places à libérer dans ton effectif : 1');

            choices[2].click();
            fixture.detectChanges();

            expect(page.textContent).toContain('2/5 cartes sélectionnées');
            expect(page.textContent).not.toContain('Places à libérer');

            const confirmButton =
                page.querySelector<HTMLButtonElement>('.confirm-recruits-button')!;

            confirmButton.click();
            confirmButton.click();

            httpMock.expectOne({ method: 'GET', url: '/api/auth/csrf' }).flush(null);

            const confirmationRequest = httpMock.expectOne({
                method: 'POST',
                url: '/api/clubs/me/packs/1/confirm',
            });

            expect(confirmationRequest.request.body).toEqual({
                recruitIds: [1, 2],
                departureIds: [],
            });

            confirmationRequest.flush({
                packNumber: 1,
                confirmedAt: '2026-11-17T16:01:00Z',
                recruitIds: [1, 2],
                departureIds: [],
                finalSquadSize: 30,
            });

            fixture.detectChanges();

            expect(page.textContent).toContain('Recrues confirmées.');
            expect(page.textContent).toContain('30/30');
            expect(page.querySelector('.confirm-recruits-button')).toBeNull();
            expect(
                Array.from(page.querySelectorAll<HTMLButtonElement>('.review-card-button'))
                    .every(button => button.disabled),
            ).toBe(true);
        } finally {
            fixture.destroy();
            vi.useRealTimers();
        }
    });

    it('relit le dernier pack par GET sans déclencher une nouvelle ouverture', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        const nextRefillAt = new Date(Date.now() + 20 * 60 * 1000).toISOString();

        flushAvailability({
            available: false,
            nextAvailableAt: nextRefillAt,
            packNumber: 2,
            availablePacks: 0,
            nextRefillAt,
        });

        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        page.querySelector<HTMLButtonElement>('.review-pack-button')!.click();

        httpMock.expectOne({
            method: 'GET',
            url: '/api/clubs/me/packs/1',
        }).flush(openedPack);

        fixture.detectChanges();

        expect(page.textContent).toContain('Carte 1 sur 5');
        expect(page.querySelector('.reveal-stack app-player-card')?.textContent).toContain('Carte une');
        httpMock.expectNone({ method: 'POST', url: '/api/clubs/me/packs/1/open' });
    });

    it('garde deux recrues à 29/30 en demandant exactement un départ', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        const nextRefillAt = new Date(Date.now() + 1200000).toISOString();

        flushAvailability({
            available: false,
            nextAvailableAt: nextRefillAt,
            packNumber: 2,
            availablePacks: 0,
            nextRefillAt,
        });

        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        page.querySelector<HTMLButtonElement>('.review-pack-button')!.click();

        httpMock.expectOne({
            method: 'GET',
            url: '/api/clubs/me/packs/1',
        }).flush({ ...openedPack, confirmed: false });

        fixture.detectChanges();

        for (let index = 0; index < 5; index++) {
            const button = page.querySelector<HTMLButtonElement>('.open-pack-button')!;
            const stack = page.querySelector<HTMLElement>('.reveal-stack');
            expect(button.disabled).toBe(true);
            stack!.querySelector('app-player-card')!.dispatchEvent(new Event('animationend'));
            fixture.detectChanges();
            expect(button.disabled).toBe(false);

            button.click();
            fixture.detectChanges();
        }

        httpMock.expectOne({
            method: 'GET',
            url: '/api/clubs/me/squad',
        }).flush(Array.from({ length: 29 }, (_, index) => ({
            id: 100 + index,
            name: `Joueur ${index + 1}`,
            position: 'MC',
            overallRating: 75,
            cardTier: 'ROOKIE',
        })));

        fixture.detectChanges();

        const cards = page.querySelectorAll<HTMLButtonElement>('.review-card-button');
        cards[0].click();
        cards[1].click();
        fixture.detectChanges();

        page.querySelector<HTMLButtonElement>('.choose-replacements-button')!.click();
        fixture.detectChanges();

        expect(page.textContent).toContain('0/1 départs sélectionnés');
        expect(page.querySelector<HTMLButtonElement>('.confirm-replacements-button')!.disabled)
            .toBe(true);

        page.querySelector<HTMLButtonElement>('.back-to-review-button')!.click();
        fixture.detectChanges();
        expect(page.textContent).toContain('2/5 cartes sélectionnées');

        page.querySelector<HTMLButtonElement>('.choose-replacements-button')!.click();
        fixture.detectChanges();

        page.querySelector<HTMLInputElement>('.departure-option input')!.click();
        fixture.detectChanges();

        expect(page.textContent).toContain('1/1 départs sélectionnés');

        const confirmButton =
            page.querySelector<HTMLButtonElement>('.confirm-replacements-button')!;

        expect(confirmButton.disabled).toBe(false);
        confirmButton.click();
        fixture.detectChanges();
        httpMock.expectNone('/api/auth/csrf');
        expect(page.textContent).toContain('Départs définitifs');
        page.querySelector<HTMLButtonElement>('.confirm-exchanges')!.click();

        httpMock.expectOne({ method: 'GET', url: '/api/auth/csrf' }).flush(null);

        const request = httpMock.expectOne({
            method: 'POST',
            url: '/api/clubs/me/packs/1/confirm',
        });

        expect(request.request.body).toEqual({
            recruitIds: [1, 2],
            departureIds: [100],
        });

        request.flush({
            packNumber: 1,
            confirmedAt: '2026-11-17T16:01:00Z',
            recruitIds: [1, 2],
            departureIds: [100],
            finalSquadSize: 30,
        });

        fixture.detectChanges();

        expect(page.textContent).toContain('Recrues confirmées.');
        expect(page.textContent).toContain('30/30');
        expect(page.querySelector('.confirm-replacements-button')).toBeNull();
    });

    it('réconcilie le pack et l’effectif après perte de la confirmation', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();
        httpMock.expectOne(url).flush(null);
        const packs = fixture.componentInstance;
        packs.opening.set(openedPack);
        packs.reviewing.set(true);
        packs.squadSize.set(12);
        packs.toggleCard(1);
        packs.confirmRecruitment();
        httpMock.expectOne('/api/auth/csrf').flush(null);
        httpMock.expectOne('/api/clubs/me/packs/1/confirm').error(new ProgressEvent('error'));
        packs.confirmRecruitment();
        httpMock.expectOne('/api/clubs/me/packs/1').error(new ProgressEvent('error'));
        packs.confirmRecruitment();
        httpMock.expectNone('/api/auth/csrf');
        packs.recheckPack();
        packs.recheckPack();
        httpMock.expectOne('/api/clubs/me/packs/1').flush({ ...openedPack, confirmed: true });
        httpMock.expectOne('/api/clubs/me/squad').flush([openedPack.cards[0]]);
        expect(packs.opening()?.confirmed).toBe(true);
        expect(packs.squadSize()).toBe(1);
        packs.confirmRecruitment();
        httpMock.expectNone('/api/auth/csrf');
    });
});
