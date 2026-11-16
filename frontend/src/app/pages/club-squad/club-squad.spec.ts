import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { ClubSquad } from './club-squad';

describe('ClubSquad', () => {
  let fixture: ComponentFixture<ClubSquad>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ClubSquad],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ClubSquad);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('charge et affiche les joueurs du club connecté', () => {
    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('[role="status"]')?.textContent)
      .toContain('Chargement de l’effectif');

    const request = http.expectOne({
      method: 'GET',
      url: '/api/clubs/me/squad',
    });
    request.flush([
      { id: 42, name: 'Michael Olise', position: 'AD', overallRating: 89, cardTier: 'STAR' },
    ]);
    fixture.detectChanges();

    expect(page.querySelector('[role="status"]')).toBeNull();
    const cells = Array.from(page.querySelectorAll('tbody td'), cell =>
      cell.textContent?.trim(),
    );
    expect(cells).toEqual(['Michael Olise', 'AD', '89', 'STAR']);
  });

  it('affiche un message pour un club sans effectif', () => {
    http.expectOne('/api/clubs/me/squad').flush([]);
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.textContent).toContain('Ton club n’a pas encore d’effectif.');
    expect(page.querySelector('table')).toBeNull();
  });

  it('distingue une absence de club d’un effectif vide', () => {
    http.expectOne('/api/clubs/me/squad').flush(null, {
      status: 204,
      statusText: 'No Content',
    });
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.textContent).toContain('Aucun club associé à ce compte.');
  });

  it('affiche une erreur si le serveur ne répond pas correctement', () => {
    http.expectOne('/api/clubs/me/squad').flush(null, {
      status: 500,
      statusText: 'Internal Server Error',
    });
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('[role="alert"]')?.textContent)
      .toContain('Impossible de charger ton effectif.');
    expect(page.querySelector('[role="status"]')).toBeNull();
  });
});