import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PackApi } from './pack-api';

describe('PackApi', () => {
  const packs = '/api/clubs/me/packs';
  let api: PackApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(PackApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('ne consomme aucun pack si la préparation CSRF échoue', () => {
    const error = vi.fn();
    api.openPack(7).subscribe({ error });
    http.expectOne('/api/auth/csrf').flush(null, { status: 403, statusText: 'Forbidden' });
    expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 403 }));
    http.expectNone(request => request.method === 'POST');
  });

  it('sépare les recrues des départs et permet une relecture après conflit sans double confirmation', () => {
    const error = vi.fn();
    api.confirmPack(7, [19, 20], [5]).subscribe({ error });
    http.expectNone(request => request.method === 'POST');
    http.expectOne('/api/auth/csrf').flush(null);
    const confirmation = http.expectOne({ method: 'POST', url: packs + '/7/confirm' });
    expect(confirmation.request.body).toEqual({ recruitIds: [19, 20], departureIds: [5] });
    confirmation.flush(null, { status: 409, statusText: 'Conflict' });
    expect(error).toHaveBeenCalledWith(expect.objectContaining({ status: 409 }));

    const received = vi.fn();
    api.getOpening(7).subscribe(received);
    const opening = { packNumber: 7, confirmed: true, cards: [] };
    http.expectOne({ method: 'GET', url: packs + '/7' }).flush(opening);
    expect(received).toHaveBeenCalledWith(opening);
    http.expectNone(request => request.method === 'POST');
  });
});
