
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';

import {
  ClubApi,
  ClubResponse,
  CreateClubRequest,
  ClubMatchConfiguration,
  ClubHistoryResponse,
  HistoricalScorer,
} from './club-api';

describe('ClubApi', () => {
  let service: ClubApi;
  let httpMock: HttpTestingController;

  const clubData: CreateClubRequest = {
    name: 'FC Rivière',
    stadiumName: 'Stade de la Rivière',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les Riviérois',
    logoId: 'lion',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36'
  };

  const savedClub: ClubResponse = {
    ...clubData,
    id: 1,
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1
  };

  it('partage la lecture du club entre le garde et la page, puis réutilise la réponse', () => {
    const guard = vi.fn();
    const page = vi.fn();
    service.getMyClub().subscribe(guard);
    service.getMyClub().subscribe(page);
    httpMock.expectOne('/api/clubs/me').flush(savedClub);
    service.getMyClub().subscribe(page);

    expect(guard).toHaveBeenCalledWith(savedClub);
    expect(page.mock.calls).toEqual([[savedClub], [savedClub]]);
    httpMock.expectNone('/api/clubs/me');
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    service = TestBed.inject(ClubApi);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('envoie les informations de création au backend', () => {
    let response: ClubResponse | undefined;

    service.createClub(clubData).subscribe(club => {
      response = club;
    });

    const request = httpMock.expectOne('/api/clubs');

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(clubData);

    request.flush(savedClub, {
      status: 201,
      statusText: 'Created'
    });

    expect(response).toEqual(savedClub);
  });

  it('récupère le club de l’utilisateur connecté', () => {
    let response: ClubResponse | null | undefined;

    service.getMyClub().subscribe(club => {
      response = club;
    });

    const request = httpMock.expectOne('/api/clubs/me');

    expect(request.request.method).toBe('GET');

    const updatedClub = { ...savedClub, supportersCount: 1350 };
    request.flush(updatedClub);

    expect(response).toEqual(updatedClub);
  });

  it('récupère les actualités du club avec une limite et un offset', () => {
    const articles = [
      { id: '84', date: '2030-08-15', category: 'TROPHY', title: 'Une coupe', description: 'Le club gagne.' },
      { id: '90', date: '2030-08-15', category: 'RECORD', title: 'Un cap', description: 'Un nouveau record.' },
    ];
    service.getMyNews(20, 40).subscribe(page => expect(page).toEqual(articles));

    const request = httpMock.expectOne('/api/clubs/me/news?limit=20&offset=40');
    expect(request.request.method).toBe('GET');
    request.flush(articles);

    service.getMyNews().subscribe(page => expect(page).toEqual([]));
    httpMock.expectOne('/api/clubs/me/news?limit=20&offset=0').flush([]);
  });

  it('renvoie null si aucun club n’existe', () => {
    let response: ClubResponse | null | undefined;

    service.getMyClub().subscribe(club => {
      response = club;
    });

    const request = httpMock.expectOne('/api/clubs/me');

    request.flush(null, {
      status: 204,
      statusText: 'No Content'
    });

    expect(response).toBeNull();
  });

  it('transmet les erreurs serveur sans les transformer en absence de club', () => {
    let receivedError: HttpErrorResponse | undefined;

    service.getMyClub().subscribe({
      error: (error: HttpErrorResponse) => {
        receivedError = error;
      }
    });

    const request = httpMock.expectOne('/api/clubs/me');

    request.flush(
      { error: 'Erreur serveur' },
      {
        status: 500,
        statusText: 'Internal Server Error'
      }
    );

    expect(receivedError?.status).toBe(500);
  });

  it('récupère la formation et la tactique du club', () => {

    const configuration: ClubMatchConfiguration = {
      formationCode: 'F433',
      tacticCode: 'BALANCED'
    };

    let response: ClubMatchConfiguration | undefined;

    service.getMyMatchConfiguration().subscribe(result => {
      response = result;
    });

    const request = httpMock.expectOne(
      '/api/clubs/me/match-configuration'
    );

    expect(request.request.method).toBe('GET');

    request.flush(configuration);

    expect(response).toEqual(configuration);
  });

  it('sauvegarde la formation et la tactique du club', () => {

    const configuration: ClubMatchConfiguration = {
      formationCode: 'F352',
      tacticCode: 'FAST_COUNTER'
    };

    let response: ClubMatchConfiguration | undefined;

    service.saveMyMatchConfiguration(configuration)
      .subscribe(result => {
        response = result;
      });

    // Initialisation de la protection CSRF.
    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');
    csrfRequest.flush(null);

    // Sauvegarde de la configuration.
    const request = httpMock.expectOne(
      '/api/clubs/me/match-configuration'
    );

    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(configuration);

    request.flush(configuration);

    expect(response).toEqual(configuration);
  });

  it('retire un joueur de l’effectif avec protection CSRF', () => {
    let completed = false;

    service.removePlayer(42).subscribe({
      next: () => {
        completed = true;
      },
    });

    // Vérifier que la protection CSRF est initialisée.
    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');
    csrfRequest.flush(null);

    // Vérifier la requête de suppression.
    const request = httpMock.expectOne(
      '/api/clubs/me/squad/42'
    );

    expect(request.request.method).toBe('DELETE');

    // Le backend confirme la suppression.
    request.flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    expect(completed).toBe(true);
  });
  it('récupère l’historique du club connecté', () => {

    const history: ClubHistoryResponse = {
      stats: {
        seasons: 2,
        wins: 18,
        goalsFor: 54,
        goalsAgainst: 21,
      },
      trophies: {
        championsLeague: 0,
        europaLeague: 0,
        league: 1,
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
            seasonId: 1,
            startsOn: '2026-08-15',
          },
        ],
        nationalCup: [
          {
            seasonId: 2,
            startsOn: '2027-08-15',
          },
        ],
      },
    };

    let response: ClubHistoryResponse | undefined;

    service.getMyHistory().subscribe(result => {
      response = result;
    });

    const request = httpMock.expectOne(
      '/api/clubs/me/history'
    );

    expect(request.request.method).toBe('GET');

    request.flush(history);

    expect(response).toEqual(history);

  });

});
