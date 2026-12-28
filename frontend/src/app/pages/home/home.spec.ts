import { ComponentFixture, DeferBlockBehavior, DeferBlockState, TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { By } from '@angular/platform-browser';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { Home } from './home';
import { provideRouter } from '@angular/router';

describe('Home', () => {
  let component: Home;
  let fixture: ComponentFixture<Home>;
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Home],
      deferBlockBehavior: DeferBlockBehavior.Manual,
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(Home);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('doit créer le composant Home', () => {
    expect(component).toBeTruthy();
  });

  it('donne accès aux sections et aux comptes puis rend le focus sur Échap', () => {
    const page: HTMLElement = fixture.nativeElement;
    const toggle = page.querySelector<HTMLButtonElement>('.menu-toggle')!;
    const menu = page.querySelector<HTMLElement>('#public-menu')!;
    expect(toggle.getAttribute('aria-controls')).toBe(menu.id);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(menu.classList.contains('is-open')).toBe(true);
    const links = [...menu.querySelectorAll('a')];
    expect(links.map(link => link.getAttribute('href'))).toEqual([
      '#accueil', '#fonctionnalites', '#effectif', '#club', '/login', '/register',
    ]);
    links[1].focus();
    links[1].dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();
    expect(menu.classList.contains('is-open')).toBe(false);
    expect(document.activeElement).toBe(toggle);
  });

  it('referme le menu quand le focus rejoint le contenu de la page', () => {
    const page: HTMLElement = fixture.nativeElement;
    const toggle = page.querySelector<HTMLButtonElement>('.menu-toggle')!;
    toggle.focus();
    toggle.click();
    fixture.detectChanges();
    page.querySelector<HTMLAnchorElement>('.hero-cta')!.focus();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('affiche le titre et conserve le slogan en pied de page', () => {
    const element: HTMLElement = fixture.nativeElement;
    const titre = element.querySelector('h1');

    expect(titre).not.toBeNull();
    expect(titre?.textContent?.replace(/\s+/g, ' ').trim())
      .toBe('Coach');
    expect(element.querySelector('footer')?.textContent).toContain('Ton prochain pack. Ta prochaine légende.');
  });

  it('doit afficher le logo Coach', () => {
    const element: HTMLElement = fixture.nativeElement;
    const logo = element.querySelector(
      'img[src="/images/coach/mark.svg"]'
    );

    expect(logo).not.toBeNull();
  });

  it('doit afficher les boutons de connexion et de création de club', () => {
    const element: HTMLElement = fixture.nativeElement;

    // Vérifier le lien de connexion
    const loginLink = element.querySelector<HTMLAnchorElement>(
      'a[routerLink="/login"]'
    );

    expect(loginLink).not.toBeNull();
    expect(loginLink?.textContent).toContain('Se connecter');

    // Vérifier les liens de création de club
    const registerLinks = Array.from(
      element.querySelectorAll<HTMLAnchorElement>(
        'a[routerLink="/register"]'
      )
    );

    expect(registerLinks.length).toBe(2);

    expect(registerLinks.map(link => link.textContent?.trim().replace(/\s+/g, ' '))).toEqual(['Créer mon club →', 'Jouer']);
  });

  it('relie les accès au jeu à la première section et conserve la confidentialité', () => {
    const element: HTMLElement = fixture.nativeElement;
    const anchors = [...element.querySelectorAll('a[href="#fonctionnalites"]')];

    expect(anchors.map(link => link.getAttribute('aria-label') ?? link.textContent?.trim()))
      .toEqual(['Jeu', 'Ouvrir le pack', 'Découvrir', 'Découvrir le jeu']);
    expect(element.querySelector('.hero-pack')?.textContent?.trim()).toBe('');
    expect(element.querySelector('#fonctionnalites')?.getAttribute('aria-labelledby')).toBe('packs-title');
    expect(element.querySelector('a[routerLink="/confidentialite"]')).not.toBeNull();
  });

  it('présente cinq cartes Coach, onze titulaires et deux niveaux de stade', async () => {
    const [pack] = await fixture.getDeferBlocks();
    await pack.render(DeferBlockState.Complete);

    const element: HTMLElement = fixture.nativeElement;
    const cards = [...element.querySelectorAll<HTMLImageElement>('.pack-fan button[type="button"] img')];
    const preview = cards[0].closest('button')!;
    preview.click();
    expect(document.activeElement).toBe(preview);
    expect(preview.tabIndex).toBe(0);
    expect(cards.map(card => [card.alt, card.getAttribute('src')])).toEqual([
      ['Sacha Boey · DD · 77 · ROOKIE', '/images/public-auth/boey.png'],
      ['Ferran Torres · BU · 86 · STAR', '/images/public-auth/torres.png'],
      ['Mbappé · BU · 94 · GOAT', '/images/public-auth/mbappe.png'],
      ['Dembélé · BU · 90 · STAR', '/images/public-auth/dembele.png'],
      ['Jérémy Jacquet · DC · 80 · TITULAIRE', '/images/public-auth/jacquet.png'],
    ]);
    expect(element.querySelectorAll('.demo-line .demo-shirt')).toHaveLength(11);
    expect(element.querySelectorAll('.demo-line img[src="/images/home/maillot-noir.webp"]')).toHaveLength(11);
    expect([...element.querySelectorAll('.stadium-demo img')].map(img => img.getAttribute('src')))
      .toEqual([
        '/images/club-life/stadiums/stadium-level-1.webp',
        '/images/club-life/stadiums/stadium-level-5.webp',
      ]);
  });

  it('anime les trois calques du pack sans timer ni séquence de frames', () => {
    const element: HTMLElement = fixture.nativeElement;
    const layers = [...element.querySelectorAll('.hero-pack img')];
    expect(layers.map(img => img.getAttribute('src'))).toEqual([
      '/images/public-auth/kane.png', '/images/public-auth/olise.png', '/images/public-auth/pack.png',
    ]);
    expect(element.querySelector('.hero-pack')?.getAttribute('href')).toBe('#fonctionnalites');
  });

  it.each([false, true])('ouvre le pack et rejoint les cartes (mouvement réduit = %s)', reduced => {
    const element: HTMLElement = fixture.nativeElement;
    const link = element.querySelector<HTMLAnchorElement>('.hero-pack')!;
    const destination = element.querySelector<HTMLElement>('#fonctionnalites')!;
    const originalUrl = window.location.href;
    const historyState = window.history.state;
    const scroll = vi.fn();
    destination.scrollIntoView = scroll;
    destination.getBoundingClientRect = () => new DOMRect(0, 800, 390, 728);
    const scrollTo = vi.fn();
    vi.useFakeTimers();
    vi.stubGlobal('scrollTo', scrollTo);

    vi.stubGlobal('matchMedia', () => ({ matches: reduced }));
    try {
      link.click();
      vi.advanceTimersByTime(224);
      if (reduced) {
        expect(scroll).toHaveBeenCalledExactlyOnceWith({ behavior: 'instant' });
        expect(scrollTo).not.toHaveBeenCalled();
      } else {
        const halfway = scrollTo.mock.lastCall?.[0].top;
        expect(halfway).toBeGreaterThan(550);
        expect(halfway).toBeLessThan(610);
        vi.advanceTimersByTime(250);
        expect(scrollTo).toHaveBeenLastCalledWith({ top: 800, behavior: 'instant' });
        const completed = scrollTo.mock.calls.length;
        vi.advanceTimersByTime(100);
        expect(scrollTo).toHaveBeenCalledTimes(completed);
      }
      expect(document.activeElement).toBe(destination);
      expect(window.location.hash).toBe('#fonctionnalites');
    } finally {
      window.history.replaceState(historyState, '', originalUrl);
      vi.useRealTimers();
      vi.unstubAllGlobals();
    }
  });

  it('applique le modèle et la palette choisis à l’aperçu local', async () => {
    const [, kit] = await fixture.getDeferBlocks();
    await kit.render(DeferBlockState.Complete);

    const element: HTMLElement = fixture.nativeElement;
    const model = element.querySelector<HTMLButtonElement>('#home-kit-model button:nth-child(2)')!;
    const primary = element.querySelector<HTMLInputElement>('input[type="color"]')!;
    model.click();
    primary.value = '#74233a';
    primary.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const kitFixture = fixture.debugElement.query(By.directive(KitPreview)).componentInstance as KitPreview;
    expect(kitFixture.kitStyle).toBe('rayures');
    expect(kitFixture.primary).toBe('#74233a');
  });
});
