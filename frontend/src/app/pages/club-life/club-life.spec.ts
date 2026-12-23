import { Component } from '@angular/core';
import {
    ComponentFixture,
    TestBed,
} from '@angular/core/testing';

import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';

import {
    ClubApi,
    type ClubResponse,
    type ClubHistoryResponse,
    type ClubNewsArticle,
} from '../../core/club/club-api';

import { ClubLife } from './club-life';

@Component({ template: '' })
class MatchPageStub { }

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
        supportersCount: 0,
        stadiumLevel: 1,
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
        getStadiumCatalog: vi.fn(),
        getMyHistory: vi.fn(),
        getMyHistoricalScorers: vi.fn(),
        getMyNews: vi.fn(),
    };

    beforeEach(async () => {

        clubApiMock.getMyClub.mockReset();
        clubApiMock.getStadiumCatalog.mockReset().mockReturnValue(of([
            { level: 1, name: 'Stade municipal', capacity: 1000, price: 0 },
            { level: 2, name: 'Stade local', capacity: 5000, price: 1000 },
        ]));
        clubApiMock.getMyHistory.mockReset();
        clubApiMock.getMyHistoricalScorers.mockReset();
        clubApiMock.getMyNews.mockReset().mockReturnValue(of([]));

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
                provideRouter([
                    { path: 'club/life', component: ClubLife },
                    { path: 'club/match/:matchId', component: MatchPageStub },
                ]),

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

    it('prépare les quatre aperçus à partir des données du club', () => {
        fixture.detectChanges();
        const previews = (fixture.nativeElement as HTMLElement).querySelectorAll('.club-actions .peek');
        expect(previews).toHaveLength(4);
        expect(previews[0].textContent).toContain(testClub.stadiumName);
        expect(previews[1].textContent).toContain('Aucune actualité');
        expect(previews[2].querySelector('app-kit-preview')).not.toBeNull();
        expect(previews[2].textContent).toContain('Maillot Classique');
        expect(Array.from(previews[3].querySelectorAll('strong'), el => el.textContent))
            .toEqual(['2', '18', '54', '21']);
    });

    it('ouvre le journal et revient aux quatre accès par Échap', () => {
        fixture.detectChanges();
        const page = fixture.nativeElement as HTMLElement;
        const actions = page.querySelector<HTMLElement>('.club-actions')!;
        expect(actions.querySelectorAll('button')).toHaveLength(4);
        expect(page.querySelector('.title-count')?.textContent).toContain('3 titres');
        const trigger = actions.querySelectorAll('button')[1];
        trigger.click();
        fixture.detectChanges();
        expect(actions.hidden).toBe(true);
        expect(page.querySelector<HTMLElement>('app-club-journal')?.hidden).toBe(false);
        expect(page.querySelector('.journal-empty')).not.toBeNull();
        page.querySelector('main')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
        fixture.detectChanges();
        expect(actions.hidden).toBe(false);
        expect(document.activeElement).toBe(trigger);
        expect(clubApiMock.getMyNews).toHaveBeenCalledTimes(1);
    });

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

        const element =
            fixture.nativeElement as HTMLElement;

        expect(element.querySelector('.cabinet-logo img')?.getAttribute('src'))
            .toBe('/images/club-creation/logos/logo-01-lion.png');
        expect(element.textContent)
            .toContain('FC Montpellier');

        expect(element.textContent)
            .toContain('Vie du club');

        expect(element.querySelector('.supporters-count')?.textContent?.trim()).toBe('0');
        expect(element.querySelector('.stadium-capacity')?.textContent?.trim()).toBe('1\u202f000');
        expect(element.querySelector('.shop-capacity')?.textContent?.trim()).toBe('5\u202f000 places');
    });

    it('recharge et affiche le nombre de supporters au retour du match', async () => {
        fixture.destroy();
        clubApiMock.getMyClub.mockReturnValue(of({ ...testClub, supportersCount: 150 }));

        const router = await RouterTestingHarness.create();
        await router.navigateByUrl('/club/life', ClubLife);
        expect(router.routeNativeElement?.querySelector('.supporters-count')?.textContent?.trim())
            .toBe('150');

        await router.navigateByUrl('/club/match/1', MatchPageStub);
        clubApiMock.getMyClub.mockReturnValue(of({ ...testClub, supportersCount: 1234567, stadiumLevel: 2 }));
        await router.navigateByUrl('/club/life', ClubLife);
        expect(clubApiMock.getMyClub).toHaveBeenCalledTimes(2);
        expect(router.routeNativeElement?.querySelector('.supporters-count')?.textContent?.trim())
            .toBe('1\u202f234\u202f567');
        expect(router.routeNativeElement?.querySelector('.stadium-capacity')?.textContent?.trim())
            .toBe('5\u202f000');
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
        expect(fixture.nativeElement.querySelector('.supporters-count')).toBeNull();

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
        expect(fixture.nativeElement.querySelector('.supporters-count')).toBeNull();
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

    it('regroupe le palmarès et l’historique avant le journal, le stade et la boutique', () => {
        fixture.detectChanges();

        const page = fixture.nativeElement as HTMLElement;
        const scene = page.querySelector('.club-life-scene')!;
        expect(Array.from(scene.children, child => child.localName)).toEqual([
            'header', 'div', 'app-club-journal', 'app-stadium-card', 'app-shop-preview',
        ]);
        const showcase = scene.querySelector('.club-showcase')!;
        expect(showcase.querySelectorAll('.trophy-slot')).toHaveLength(4);
        expect(showcase.querySelectorAll('.history-stat')).toHaveLength(4);
        expect(showcase.querySelector('.history-player app-player-card')).not.toBeNull();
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
    const fixtureNews: ClubNewsArticle[] = [
        {
            id: '7', date: '2030-08-18', category: 'TROPHY', title: 'La coupe',
            description: 'La finale entre au palmarès.'
        },
        {
            id: '19', date: '2030-08-18', category: 'RECORD', title: 'Le record',
            description: 'Un nouveau total de victoires.'
        },
        {
            id: '41', date: '2030-08-18', category: 'MATCH', title: 'Le résultat',
            description: 'Le score officiel du match.',
            score: { homeTeam: 'FC Montpellier', awayTeam: 'Union Nord', homeGoals: 2, awayGoals: 0 }
        },
    ];

    it('affiche le chargement du journal indépendamment des autres sections et permet de réessayer', () => {
        const response = new Subject<readonly ClubNewsArticle[]>();
        clubApiMock.getMyNews.mockReturnValueOnce(response).mockReturnValueOnce(of(fixtureNews));
        fixture.detectChanges();
        const page: HTMLElement = fixture.nativeElement;
        const journal = page.querySelector('app-club-journal')!;
        expect(journal.querySelector('[role="status"]')?.textContent).toContain('Chargement');
        expect(page.querySelector('app-stadium-card')).not.toBeNull();
        expect(page.querySelector('app-shop-preview')).not.toBeNull();

        response.error(new Error('indisponible'));
        fixture.detectChanges();
        expect(journal.querySelector('[role="alert"]')?.textContent).toContain('Impossible');
        expect(component.historyStats()).toEqual(testHistory.stats);
        expect(page.querySelector('app-trophy-cabinet')).not.toBeNull();

        journal.querySelector<HTMLButtonElement>('.journal-action')!.click();
        fixture.detectChanges();
        expect(clubApiMock.getMyNews.mock.calls).toEqual([[20, 0], [20, 0]]);
        expect(journal.querySelector('.journal-headline')?.textContent?.trim()).toBe('La coupe');
        expect([...journal.querySelectorAll('.journal-news-title')].map(title => title.textContent?.trim()))
            .toEqual(['Le record', 'Le résultat']);
    });

    it('charge de nouveau le journal lors de la recréation de la page', () => {
        clubApiMock.getMyNews.mockReturnValueOnce(of([])).mockReturnValueOnce(of(fixtureNews));
        fixture.detectChanges();
        expect((fixture.nativeElement as HTMLElement).querySelector('.journal-empty')?.textContent)
            .toContain('Les premières actualités apparaîtront ici');

        fixture.destroy();
        fixture = TestBed.createComponent(ClubLife);
        fixture.detectChanges();

        expect(clubApiMock.getMyNews.mock.calls).toEqual([[20, 0], [20, 0]]);
        expect((fixture.nativeElement as HTMLElement).querySelector('.journal-headline')?.textContent)
            .toContain('La coupe');
    });

    it('ouvre le détail des archives et rend le focus à la fermeture avec Échap', async () => {
        const fiction: ClubNewsArticle = {
            id: '42', date: '2030-08-18', category: 'FUN', title: 'La mascotte',
            description: 'Chronique fictive de Coach. La mascotte prend le micro.',
        };
        const award: ClubNewsArticle = {
            id: '39', date: '2030-08-17', category: 'AWARD', title: 'Ballon d’Or de Coach',
            description: 'Le jury récompense un joueur adverse.',
        };
        const [trophy, record, match] = fixtureNews;
        const awayMatch = { ...match, playerAtHome: false, homeClubLogoId: 91 };
        clubApiMock.getMyNews.mockReturnValue(of([trophy, record, awayMatch, fiction, award]));
        const dialog = prepareDialog();
        const trigger = (fixture.nativeElement as HTMLElement)
            .querySelector<HTMLButtonElement>('app-club-journal .journal-action')!;
        trigger.click();
        fixture.detectChanges();

        expect(dialog.open).toBe(true);
        expect(dialog.querySelector('h2')?.textContent).toContain('Archives du journal');
        expect(dialog.classList.contains('archives-dialog')).toBe(true);
        expect(document.activeElement).toBe(dialog.querySelector('.history-dialog-close'));
        const archive = dialog.querySelector('app-club-journal-archives')!;
        const rows = archive.querySelectorAll<HTMLButtonElement>('.archives-row');
        expect(rows).toHaveLength(5);
        expect(rows[0].textContent).toContain('18/08/2030');
        expect(rows[0].textContent).toContain('Trophée');
        expect(rows[3].textContent).toContain('Les dessous du vestiaire · Satire');
        expect(rows[4].textContent).toContain('Distinction');
        expect(rows[4].textContent).toContain('Ballon d’Or de Coach');
        rows[3].click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(archive.querySelector('.archives-description')?.textContent?.trim()).toBe(fiction.description);
        expect(archive.querySelector('.archives-score')).toBeNull();

        archive.querySelector<HTMLButtonElement>('.archives-detail .archives-action')!.click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(document.activeElement).toBe(rows[3]);
        rows[2].click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(document.activeElement).toBe(archive.querySelector('#archives-article-title'));
        expect(archive.querySelector('.archives-description')?.textContent).toContain('Le score officiel');
        expect(archive.querySelector('.archives-score')?.textContent).toContain('2 – 0');
        expect([...archive.querySelectorAll('.archives-score img')].map(img => img.getAttribute('src')))
            .toEqual(['/api/club-logos/91.png?size=64', '/images/club-creation/logos/logo-01-lion.png']);

        dialog.dispatchEvent(new Event('cancel', { cancelable: true }));
        fixture.detectChanges();
        expect(dialog.open).toBe(false);
        expect(document.activeElement).toBe(trigger);
        expect(dialog.classList.contains('archives-dialog')).toBe(false);
        expect(clubApiMock.getMyNews).toHaveBeenCalledTimes(1);
    });

    it('ouvre le Ballon d’Or publié dans le lecteur et rend le focus à son bouton', async () => {
        const award: ClubNewsArticle = {
            id: '39', date: '2030-08-17', category: 'AWARD', title: 'Ballon d’Or de Coach',
            description: 'Le jury récompense un gardien.',
            ballonOr: {
                seasonId: 7, startsOn: '2029-08-15', scope: 'PILOT', snapshot: null,
                historicalWinner: { name: 'Gardien officiel', team: 'Union Nord', position: 'G',
                    appearances: 11, goals: 0, cleanSheets: 5, points: 62 },
            },
        };
        clubApiMock.getMyNews.mockReturnValue(of([award, ...fixtureNews]));
        const dialog = prepareDialog();
        const trigger = (fixture.nativeElement as HTMLElement)
            .querySelector<HTMLButtonElement>('.journal-award-action')!;
        trigger.click();
        fixture.detectChanges();
        await fixture.whenStable();

        expect(dialog.open).toBe(true);
        expect(document.activeElement).toBe(dialog.querySelector('#archives-article-title'));
        expect(dialog.querySelector('app-club-journal-ballon-or')?.textContent).toContain('Saison 2029/2030');
        expect(dialog.querySelector('app-club-journal-ballon-or')?.textContent).toContain('Gardien officiel');
        dialog.querySelector<HTMLButtonElement>('.archives-detail .archives-action')!.click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(document.activeElement).toBe(dialog.querySelector('[data-article-id="39"]'));

        dialog.dispatchEvent(new Event('cancel', { cancelable: true }));
        fixture.detectChanges();
        expect(document.activeElement).toBe(trigger);
        expect(clubApiMock.getMyNews).toHaveBeenCalledTimes(1);
    });

    it('charge les pages à la demande, réessaie au même offset et déduplique sans décaler l’offset', () => {
        const page1 = Array.from({ length: 20 }, (_, i) => ({
            ...fixtureNews[0], id: String(i), title: 'Article ' + i,
        }));
        const page2 = Array.from({ length: 20 }, (_, i) => ({
            ...fixtureNews[2], id: String(19 + i), title: 'Article ' + (19 + i),
            date: i < 2 ? fixtureNews[2].date : '2030-08-17',
        }));
        const pending = new Subject<readonly ClubNewsArticle[]>();
        clubApiMock.getMyNews.mockReturnValueOnce(of(page1))
            .mockReturnValueOnce(pending)
            .mockReturnValueOnce(of(page2))
            .mockReturnValueOnce(of([{ ...fixtureNews[2], id: '39', date: '2030-08-17', title: 'Article 39' }]));
        const dialog = prepareDialog();
        (fixture.nativeElement as HTMLElement)
            .querySelector<HTMLButtonElement>('app-club-journal .journal-action')!.click();
        fixture.detectChanges();
        const action = () => dialog.querySelector<HTMLButtonElement>('.archives-action')!;
        const rows = () => dialog.querySelectorAll('.archives-row');
        expect(rows()).toHaveLength(20);

        action().click();
        action().click();
        fixture.detectChanges();
        expect(clubApiMock.getMyNews.mock.calls).toEqual([[20, 0], [20, 20]]);
        expect(action().getAttribute('aria-disabled')).toBe('true');
        expect(dialog.querySelector('[role="status"]')?.textContent).toContain('Chargement');

        pending.error(new Error('indisponible'));
        fixture.detectChanges();
        expect(dialog.querySelector('[role="alert"]')?.textContent).toContain('actualités plus anciennes');
        expect(rows()).toHaveLength(20);
        expect(action().textContent).toContain('Réessayer');
        action().click();
        fixture.detectChanges();
        expect(rows()).toHaveLength(39);
        expect([...rows()].filter(row => row.querySelector('strong')?.textContent === 'Article 19')).toHaveLength(1);
        expect(clubApiMock.getMyNews.mock.calls).toEqual([[20, 0], [20, 20], [20, 20]]);

        action().click();
        fixture.detectChanges();
        expect(rows()).toHaveLength(40);
        expect(rows()[39].textContent).toContain('Article 39');
        const editions = [...dialog.querySelectorAll('.archives-edition')];
        expect(editions.map(edition => edition.querySelector('h3 time')?.getAttribute('datetime')))
            .toEqual(['2030-08-18', '2030-08-17']);
        expect(editions.map(edition => edition.querySelectorAll('.archives-row').length)).toEqual([21, 19]);
        expect([...rows()].map(row => row.querySelector('strong')?.textContent?.trim()))
            .toEqual(Array.from({ length: 40 }, (_, i) => 'Article ' + i));
        expect(action().getAttribute('aria-disabled')).toBe('true');
        action().click();
        expect(clubApiMock.getMyNews.mock.calls).toEqual([[20, 0], [20, 20], [20, 20], [20, 40]]);
    });
    it('affiche les saisons remportées en Ligue Europa', () => {

        const europeanHistory: ClubHistoryResponse = {
            ...testHistory,

            trophies: {
                ...testHistory.trophies,
                europaLeague: 2,
            },

            trophySeasons: {
                ...testHistory.trophySeasons,

                europaLeague: [
                    {
                        seasonId: 3,
                        startsOn: '2028-08-15',
                    },
                    {
                        seasonId: 1,
                        startsOn: '2026-08-15',
                    },
                ],
            },
        };

        clubApiMock.getMyHistory.mockReturnValue(
            of(europeanHistory)
        );

        const dialog = prepareDialog();

        const element = fixture.nativeElement as HTMLElement;

        expect(
            element.querySelector(
                '[data-trophy="europa-league"] .trophy-count'
            )?.textContent?.trim()
        ).toBe('×2');

        const button = element.querySelector<HTMLButtonElement>(
            '[data-trophy="europa-league"]'
        )!;

        button.click();

        fixture.detectChanges();

        expect(dialog.open).toBe(true);

        expect(dialog.querySelector('h2')?.textContent)
            .toContain('Ligue Europa');

        expect(dialog.textContent)
            .toContain('2028 / 2029');

        expect(dialog.textContent)
            .toContain('2026 / 2027');

        expect(dialog.textContent)
            .not.toContain('2027 / 2028');

        expect(
            dialog.querySelectorAll('.trophy-season-row')
        ).toHaveLength(2);
    });
    it('affiche une victoire en Ligue Europa dans le journal', () => {

        const article: ClubNewsArticle = {
            id: '100',
            date: '2027-05-27',
            category: 'TROPHY',
            title: 'Le FC Montpellier remporte la Ligue Europa',
            description: 'Un premier titre européen pour le club.',
        };

        clubApiMock.getMyNews.mockReturnValue(
            of([article])
        );

        fixture.detectChanges();

        const element = fixture.nativeElement as HTMLElement;

        expect(
            element.querySelector('.journal-headline')
                ?.textContent?.trim()
        ).toBe(article.title);

        expect(component.journalArticles())
            .toEqual([article]);

        expect(clubApiMock.getMyNews)
            .toHaveBeenCalledExactlyOnceWith(20, 0);
    });
});
