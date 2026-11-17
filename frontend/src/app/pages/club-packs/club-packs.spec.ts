import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';

import { ClubPacks } from './club-packs';

describe('ClubPacks', () => {
    const url = '/api/clubs/me/packs/availability';
    let httpMock: HttpTestingController;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [ClubPacks],
            providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
        }).compileComponents();

        httpMock = TestBed.inject(HttpTestingController);
    });

    afterEach(() => {
        httpMock.verify();
    });

    it('affiche un pack disponible lorsque le serveur le confirme', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        httpMock.expectOne({ method: 'GET', url }).flush({
            available: true,
            nextAvailableAt: null,
            packNumber: 1,
        });

        fixture.detectChanges();

        expect(fixture.nativeElement.textContent).toContain('Pack disponible');
    });

    it('reconsulte le serveur quand le compte à rebours atteint zéro', () => {
        vi.useFakeTimers();
        vi.setSystemTime(new Date('2026-11-17T16:00:00Z'));

        const fixture = TestBed.createComponent(ClubPacks);
        try {
            fixture.detectChanges();

            httpMock.expectOne({ method: 'GET', url }).flush({
                available: false,
                nextAvailableAt: '2026-11-17T16:00:02Z',
                packNumber: 2,
            });

            fixture.detectChanges();
            expect(fixture.nativeElement.textContent).toContain('00:02');

            vi.advanceTimersByTime(2000);
            fixture.detectChanges();
            expect(fixture.nativeElement.textContent).toContain('00:00');
            expect(fixture.nativeElement.textContent).not.toContain('Pack disponible');

            httpMock.expectOne({ method: 'GET', url }).flush({
                available: true,
                nextAvailableAt: '2026-11-17T16:00:02Z',
                packNumber: 2,
            });

            fixture.detectChanges();
            expect(fixture.nativeElement.textContent).toContain('Pack disponible');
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

    const openedPack = {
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

    it('ignore un double clic et révèle les cartes une par une', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        httpMock.expectOne(url).flush({
            available: true,
            nextAvailableAt: null,
            packNumber: 1,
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

        fixture.detectChanges();

        expect(page.textContent).toContain('Carte 1 sur 5');
        expect(page.querySelector('app-player-card')?.textContent).toContain('Carte une');
        expect(page.textContent).not.toContain('Carte deux');

        page.querySelector<HTMLButtonElement>('.open-pack-button')!.click();
        fixture.detectChanges();

        expect(page.textContent).toContain('Carte 2 sur 5');
        expect(page.querySelector('app-player-card')?.textContent).toContain('Carte deux');
        expect(page.textContent).not.toContain('Carte une');
    });

    it('relit le dernier pack par GET sans déclencher une nouvelle ouverture', () => {
        const fixture = TestBed.createComponent(ClubPacks);
        fixture.detectChanges();

        httpMock.expectOne(url).flush({
            available: false,
            nextAvailableAt: new Date(Date.now() + 20 * 60 * 1000).toISOString(),
            packNumber: 2,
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
        expect(page.querySelector('app-player-card')?.textContent).toContain('Carte une');
    });
});