import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Home } from './home';

describe('Home', () => {
  let component: Home;
  let fixture: ComponentFixture<Home>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Home]
    }).compileComponents();

    fixture = TestBed.createComponent(Home);
    component = fixture.componentInstance;
    await fixture.whenStable();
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
    const boutons = Array.from(element.querySelectorAll('button'));

    expect(
      boutons.some(bouton => bouton.textContent?.includes('Se connecter'))
    ).toBe(true);

    expect(
      boutons.some(bouton => bouton.textContent?.includes('Créer mon club'))
    ).toBe(true);
  });
});