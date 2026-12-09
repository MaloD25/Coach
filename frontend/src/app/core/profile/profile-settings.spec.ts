import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CurrentClub } from '../club/current-club';
import { ProfileSettings } from './profile-settings';

describe('ProfileSettings', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('combine la préférence système et le réglage serveur et oublie le profil à la révocation', () => {
    const media = new EventTarget();
    vi.stubGlobal('matchMedia', () => Object.assign(media, { matches: false }));
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const settings = TestBed.inject(ProfileSettings);
    const session = TestBed.inject(CurrentClub);
    const http = TestBed.inject(HttpTestingController);

    expect(settings.value().matchSpeed).toBe(1);
    expect(settings.reducedMotion()).toBe(false);
    session.setUser('coach@example.test');
    TestBed.tick();
    http.expectOne('/api/profile/preferences').flush({
      matchSpeed: 4, ballonOrAnimation: false, reducedMotion: true,
      confirmQuickSimulation: true, packNotifications: true,
    });
    expect(settings.value().matchSpeed).toBe(4);
    expect(settings.reducedMotion()).toBe(true);

    session.resetSession(null);
    expect(settings.value().matchSpeed).toBe(1);
    expect(settings.reducedMotion()).toBe(false);
    media.dispatchEvent(Object.assign(new Event('change'), { matches: true }));
    expect(settings.reducedMotion()).toBe(true);
    TestBed.tick();
    http.verify();
  });
});
