import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Home } from './home';
import { provideRouter } from '@angular/router';

describe('Home', () => {
  let component: Home;
  let fixture: ComponentFixture<Home>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(Home);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('doit créer le composant Home', () => {
    expect(component).toBeTruthy();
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
});