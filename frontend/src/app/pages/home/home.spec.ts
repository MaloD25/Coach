import { ComponentFixture, DeferBlockBehavior, DeferBlockState, TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { By } from '@angular/platform-browser';
import { KitPreview } from '../../shared/components/kit-preview/kit-preview';
import { Home } from './home';
import { provideRouter } from '@angular/router';

describe('Home', () => {
  let component: Home;
  let fixture: ComponentFixture<Home>;
  const imagePrototype = HTMLImageElement.prototype;
  const originalDecode = Object.getOwnPropertyDescriptor(imagePrototype, 'decode');

  beforeEach(async () => {
    Object.defineProperty(imagePrototype, 'decode', {
      configurable: true,
      value: () => Promise.resolve(),
    });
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

  afterEach(() => {
    if (originalDecode) {
      Object.defineProperty(imagePrototype, 'decode', originalDecode);
    } else {
      Reflect.deleteProperty(imagePrototype, 'decode');
    }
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

  it('doit afficher le slogan Coach', () => {
    const element: HTMLElement = fixture.nativeElement;
    const titre = element.querySelector('h1');

    expect(titre).not.toBeNull();
    expect(titre?.textContent?.replace(/\s+/g, ' ').trim())
      .toContain('Ton prochain pack. Ta prochaine légende.');
  });

  it('doit afficher le logo Coach', () => {
    const element: HTMLElement = fixture.nativeElement;
    const logo = element.querySelector(
      'img[src="/images/logo-coach.png"]'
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

    expect(
      registerLinks.every(link =>
        link.textContent?.includes('Créer mon club')
      )
    ).toBe(true);
  });

  it('relie les accès au jeu à la première section et conserve la confidentialité', () => {
    const element: HTMLElement = fixture.nativeElement;
    const anchors = [...element.querySelectorAll('a[href="#fonctionnalites"]')];

    expect(anchors.map(link => link.getAttribute('aria-label') ?? link.textContent?.trim()))
      .toEqual(['Le jeu', 'Découvrir le jeu', 'Ouvrir le pack']);
    expect(element.querySelector('.hero-pack')?.textContent?.trim()).toBe('');
    expect(element.querySelector('#fonctionnalites')?.getAttribute('aria-labelledby')).toBe('packs-title');
    expect(element.querySelector('a[routerLink="/confidentialite"]')).not.toBeNull();
  });

  it('présente cinq cartes Coach, onze titulaires et deux niveaux de stade', async () => {
    const [pack] = await fixture.getDeferBlocks();
    await pack.render(DeferBlockState.Complete);

    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelectorAll('.pack-fan app-player-card[tabindex="0"]')).toHaveLength(5);
    const cards = [...element.querySelectorAll('.pack-fan app-player-card')];
    expect(cards.map(card => [
      card.querySelector('.card-name')?.textContent?.trim(),
      card.querySelector('.card-rating')?.lastChild?.textContent?.trim(),
      card.querySelector('app-club-logo img')?.getAttribute('src'),
    ])).toEqual([
      ['Sacha Boey', '77', '/images/home/clubs/bayern-munich.webp'],
      ['Ferran Torres', '86', '/images/home/clubs/paris-saint-germain.webp'],
      ['Mbappé', '94', '/images/home/clubs/real-madrid.webp'],
      ['Dembélé', '90', '/images/home/clubs/paris-saint-germain.webp'],
      ['Jérémy Jacquet', '80', '/images/home/clubs/liverpool.webp'],
    ]);
    expect(element.querySelectorAll('.demo-line .demo-shirt')).toHaveLength(11);
    expect(element.querySelectorAll('.demo-line img[src="/images/home/maillot-noir.webp"]')).toHaveLength(11);
    expect([...element.querySelectorAll('.stadium-demo img')].map(img => img.getAttribute('src')))
      .toEqual([
        '/images/club-life/stadiums/stadium-level-1.webp',
        '/images/club-life/stadiums/stadium-level-5.webp',
      ]);
  });

  it('inverse la lecture des frames depuis la position courante et arrête le timer', () => {
    try {
      const element: HTMLElement = fixture.nativeElement;
      const link = element.querySelector<HTMLAnchorElement>('.hero-pack')!;
      const currentFrame = () => element.querySelector('.hero-frame.is-current')?.getAttribute('src');
      const hover = (inside: boolean) => link.dispatchEvent(
        new PointerEvent(inside ? 'pointerenter' : 'pointerleave', { pointerType: 'mouse' }),
      );
      const advance = (ms: number) => {
        vi.advanceTimersByTime(ms);
        fixture.detectChanges();
      };

      vi.stubGlobal('matchMedia', () => ({ matches: false }));
      vi.stubGlobal('IntersectionObserver', class {
        observe(): void {}
        unobserve(): void {}
        disconnect(): void {}
      });
      vi.useFakeTimers();
      expect(element.querySelectorAll('.hero-frame')).toHaveLength(5);
      expect(currentFrame()).toContain('coach-pack-01.webp');
      hover(true);
      advance(80);
      expect(currentFrame()).toContain('coach-pack-03.webp');
      hover(false);
      expect(currentFrame()).toContain('coach-pack-03.webp');
      advance(40);
      expect(currentFrame()).toContain('coach-pack-02.webp');
      hover(true);
      advance(120);
      expect(currentFrame()).toContain('coach-pack-05.webp');
      advance(200);
      expect(currentFrame()).toContain('coach-pack-05.webp');
      hover(false);
      advance(160);
      expect(currentFrame()).toContain('coach-pack-01.webp');

      const setInterval = vi.spyOn(window, 'setInterval');
      const clearInterval = vi.spyOn(window, 'clearInterval');
      hover(true);
      expect(setInterval).toHaveBeenCalledTimes(1);
      const timer = setInterval.mock.results[0].value;
      fixture.destroy();
      expect(clearInterval).toHaveBeenCalledWith(timer);
    } finally {
      vi.restoreAllMocks();
      vi.unstubAllGlobals();
      vi.useRealTimers();
    }
  });

  it.each([false, true])('ouvre le pack et rejoint les cartes (mouvement réduit = %s)', reduced => {
    const element: HTMLElement = fixture.nativeElement;
    const link = element.querySelector<HTMLAnchorElement>('.hero-pack')!;
    const destination = element.querySelector<HTMLElement>('#fonctionnalites')!;
    const originalUrl = window.location.href;
    const historyState = window.history.state;
    const scroll = vi.fn();
    destination.scrollIntoView = scroll;

    vi.stubGlobal('matchMedia', () => ({ matches: reduced }));
    try {
      link.click();
      expect(scroll).toHaveBeenCalledExactlyOnceWith({ behavior: reduced ? 'instant' : 'smooth' });
      expect(document.activeElement).toBe(destination);
      expect(window.location.hash).toBe('#fonctionnalites');
    } finally {
      window.history.replaceState(historyState, '', originalUrl);
      vi.unstubAllGlobals();
    }
  });

  it('applique le modèle et la palette choisis à l’aperçu local', async () => {
    const [, kit] = await fixture.getDeferBlocks();
    await kit.render(DeferBlockState.Complete);

    const element: HTMLElement = fixture.nativeElement;
    const model = element.querySelector<HTMLSelectElement>('#home-kit-model')!;
    const primary = element.querySelector<HTMLInputElement>('input[type="color"]')!;
    model.value = 'rayures';
    model.dispatchEvent(new Event('change'));
    primary.value = '#74233a';
    primary.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const kitFixture = fixture.debugElement.query(By.directive(KitPreview)).componentInstance as KitPreview;
    expect(kitFixture.kitStyle).toBe('rayures');
    expect(kitFixture.primary).toBe('#74233a');
  });
});
