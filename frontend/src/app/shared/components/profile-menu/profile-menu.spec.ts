import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { CurrentClub } from '../../../core/club/current-club';
import { ProfileSettings } from '../../../core/profile/profile-settings';
import { ProfileMenu } from './profile-menu';

const account = { username: 'Coach', email: 'coach@example.test', createdAt: '2026-08-15T12:00:00Z' };
const preferences = {
  matchSpeed: 1, ballonOrAnimation: true, reducedMotion: false, confirmQuickSimulation: false, packNotifications: false,
};

describe('ProfileMenu', () => {
  let fixture: ComponentFixture<ProfileMenu>;
  let page: HTMLElement;
  let http: HttpTestingController;
  let currentClub: CurrentClub;
  const methods = Object.getOwnPropertyDescriptors(HTMLDialogElement.prototype);

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [ProfileMenu],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    currentClub = TestBed.inject(CurrentClub);
    currentClub.setUser(account.email);
    fixture = TestBed.createComponent(ProfileMenu);
    page = fixture.nativeElement;
    fixture.detectChanges();
    await fixture.whenStable();
    http.expectOne('/api/profile/preferences').flush(preferences);

    Object.defineProperties(HTMLDialogElement.prototype, {
      showModal: { configurable: true, value(this: HTMLDialogElement) { this.open = true; } },
      close: { configurable: true, value(this: HTMLDialogElement) {
        this.open = false;
        this.dispatchEvent(new Event('close'));
      } },
    });
  });

  afterEach(() => {
    for (const name of ['showModal', 'close']) {
      const original = methods[name as keyof typeof methods];
      if (original) Object.defineProperty(HTMLDialogElement.prototype, name, original);
      else Reflect.deleteProperty(HTMLDialogElement.prototype, name);
    }
    http.verify();
  });

  const click = (selector: string) => {
    page.querySelector<HTMLButtonElement>(selector)!.click();
    fixture.detectChanges();
  };

  async function open() {
    click('.profile-trigger');
    http.expectOne('/api/profile').flush(account);
    fixture.detectChanges();
    await fixture.whenStable();
  }

  async function fill(id: string, value: string) {
    const input = page.querySelector<HTMLInputElement>('#' + id)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  function submit(id: string) {
    page.querySelector<HTMLInputElement>('#' + id)!.form!.dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
  }

  it('affiche les données du compte, parcourt les onglets au clavier et restitue le focus', async () => {
    await open();
    expect(page.querySelector('dd')?.textContent).toBe(account.email);
    expect(page.querySelector('time')?.dateTime).toBe(account.createdAt);
    const first = page.querySelector<HTMLButtonElement>('#profile-tab-0')!;
    first.dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true }));
    fixture.detectChanges();
    expect(page.querySelector('#profile-tab-3')?.getAttribute('aria-selected')).toBe('true');
    expect(document.activeElement?.id).toBe('profile-tab-3');
    const trigger = page.querySelector<HTMLButtonElement>('.profile-trigger')!;
    const focus = vi.spyOn(trigger, 'focus');
    click('.profile-close');
    expect(focus).toHaveBeenCalledOnce();
    expect(page.querySelector('dialog')).toBeNull();
  });

  it('affiche le blason du club et annule une suppression sans conserver les champs', async () => {
    currentClub.load().subscribe();
    http.expectOne('/api/clubs/me').flush({ name: 'Racing', logoId: 'lion' });
    await open();
    expect(page.querySelector('.profile-header strong')?.textContent).toContain('Racing');
    expect(page.querySelector('app-club-logo')).toBeTruthy();
    click('#profile-delete');
    await fixture.whenStable();
    await fill('profile-deletion-password', 'test');
    click('[name="deletionConfirmed"]');
    click('#profile-panel-0 .button-secondary');
    await fixture.whenStable();
    expect(document.activeElement?.id).toBe('profile-delete');
    click('#profile-delete');
    await fixture.whenStable();
    expect(page.querySelector<HTMLInputElement>('#profile-deletion-password')!.value).toBe('');
    expect(page.querySelector<HTMLInputElement>('[name="deletionConfirmed"]')!.checked).toBe(false);
  });

  it('sans club, affiche Coach et désactive la sauvegarde après retour aux préférences initiales', async () => {
    await open();
    expect(page.querySelector('.profile-header strong')?.textContent).toContain('Coach');
    click('#profile-tab-1');
    const save = page.querySelector<HTMLButtonElement>('.preferences-form button')!;
    expect(save.disabled).toBe(true);
    click('#profile-motion');
    expect(save.disabled).toBe(false);
    click('#profile-motion');
    expect(save.disabled).toBe(true);
    expect(TestBed.inject(ProfileSettings).value()).toEqual(preferences);
  });

  it('gère un conflit de pseudo et enregistre les paramètres après initialisation CSRF', async () => {
    await open();
    expect(page.querySelector('#profile-username')).toBeNull();
    click('.account-identity button');
    await fixture.whenStable();
    expect(document.activeElement?.id).toBe('profile-username');
    await fill('profile-username', 'Autre coach');
    submit('profile-username');
    http.expectOne('/api/auth/csrf').flush(null);
    const rename = http.expectOne({ method: 'PUT', url: '/api/profile/username' });
    expect(rename.request.body).toEqual({ username: 'Autre coach' });
    rename.flush({}, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('déjà utilisé');
    click('#profile-tab-1');
    await fixture.whenStable();
    const box = page.querySelector<HTMLInputElement>('[name="packNotifications"]')!;
    expect(box.getAttribute('role')).toBe('switch');
    box.click();
    const speeds = Array.from(page.querySelectorAll<HTMLInputElement>('[name="matchSpeed"]'));
    expect(speeds).toHaveLength(3);
    speeds[2].click();
    await fixture.whenStable();
    speeds[2].form!.dispatchEvent(new Event('submit', { cancelable: true }));
    http.expectOne('/api/auth/csrf').flush(null);
    const save = http.expectOne({ method: 'PUT', url: '/api/profile/preferences' });
    expect(save.request.body).toEqual({ ...preferences, matchSpeed: 4, packNotifications: true });
    save.flush(save.request.body);
    expect(TestBed.inject(ProfileSettings).value().packNotifications).toBe(true);
  });

  it('protège le changement de mot de passe puis efface la session et retourne à la connexion', async () => {
    await open();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    click('#profile-password');
    await fixture.whenStable();
    await fill('profile-current-password', 'ancien-test');
    await fill('profile-new-password', 'nouveau-test');
    await fill('profile-confirm-password', 'autre-test');
    submit('profile-new-password');
    http.expectNone('/api/auth/csrf');
    await fill('profile-confirm-password', 'nouveau-test');
    submit('profile-new-password');
    http.expectOne('/api/auth/csrf').flush(null);
    http.expectOne({ method: 'PUT', url: '/api/profile/password' }).flush(null);
    expect(currentClub.profileSession()).toBeNull();
    expect(navigate).toHaveBeenCalledWith('/login');
    fixture.detectChanges();
    expect(page.querySelector('#profile-new-password')).toBeNull();
  });

  it('exige une confirmation explicite, conserve la session après un échec et redirige après suppression', async () => {
    await open();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    click('#profile-delete');
    await fixture.whenStable();
    await fill('profile-deletion-password', 'confirmation-test');
    submit('profile-deletion-password');
    http.expectNone('/api/auth/csrf');
    page.querySelector<HTMLInputElement>('[name="deletionConfirmed"]')!.click();
    await fixture.whenStable();
    submit('profile-deletion-password');
    http.expectOne('/api/auth/csrf').flush(null);
    const deletion = http.expectOne({ method: 'DELETE', url: '/api/profile' });
    expect(deletion.request.body).toEqual({ currentPassword: 'confirmation-test', confirmed: true });
    deletion.flush({}, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('mot de passe actuel est incorrect');
    expect(currentClub.profileSession()?.email).toBe(account.email);
    submit('profile-deletion-password');
    http.expectOne('/api/auth/csrf').flush(null);
    http.expectOne({ method: 'DELETE', url: '/api/profile' }).flush(null);
    expect(currentClub.profileSession()).toBeNull();
    expect(navigate).toHaveBeenCalledWith('/');
  });
});
