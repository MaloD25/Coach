import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { PlayerCardDialog } from './player-card-dialog';

describe('PlayerCardDialog', () => {
  const player = { id: 21, name: 'Joueur', position: 'MC', overallRating: 80, cardTier: 'TITULAIRE' } as const;
  const playerUrl = '/api/players/21';

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PlayerCardDialog],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
  });

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  function showCard() {
    const fixture = TestBed.createComponent(PlayerCardDialog);
    fixture.detectChanges();
    const dialog = (fixture.nativeElement as HTMLElement).querySelector('dialog')!;
    dialog.showModal = () => { dialog.open = true; };
    dialog.close = vi.fn(() => {
      dialog.open = false;
      dialog.dispatchEvent(new Event('close'));
    });
    vi.spyOn(dialog, 'getBoundingClientRect').mockReturnValue(new DOMRect(100, 100, 450, 300));
    fixture.componentInstance.open(player);
    fixture.detectChanges();
    const request = TestBed.inject(HttpTestingController).expectOne(playerUrl);
    return { fixture, dialog, request };
  }

  it('ferme au clic extérieur et laisse les clics intérieurs intacts', () => {
    const { fixture, dialog, request } = showCard();
    request.flush({ nationality: 'Brazil', realClubName: 'Barcelona', leagueName: 'La Liga', clubLogoId: 529 });
    fixture.detectChanges();

    expect(Array.from(dialog.querySelectorAll('dt'), term => term.textContent?.trim()))
      .toEqual(['Nationalité', 'Club', 'Championnat']);
    expect(Array.from(dialog.querySelectorAll('dd'), value => value.textContent?.trim()))
      .toEqual(['Brésil', 'FC Barcelone', 'Liga']);
    expect(dialog.querySelector('button')).toBeNull();
    expect(dialog.querySelector('dd app-club-logo img')?.getAttribute('src')).toBe('/api/club-logos/529.png?size=64');
    expect(dialog.querySelector('.card-club-logo img')?.getAttribute('src')).toBe('/api/club-logos/529.png?size=64');

    dialog.querySelector('.catalog-panel')!.dispatchEvent(new MouseEvent('click', {
      bubbles: true, clientX: 220, clientY: 210,
    }));
    dialog.dispatchEvent(new MouseEvent('click', { clientX: 103, clientY: 103 }));
    expect(dialog.open).toBe(true);

    dialog.dispatchEvent(new MouseEvent('click', { clientX: 30, clientY: 100 }));
    expect(dialog.open).toBe(false);
    expect(dialog.close).toHaveBeenCalledTimes(1);
  });

  it('traite l’événement natif Échap et annule le chargement à la fermeture', () => {
    const { dialog, request } = showCard();
    const cancel = new Event('cancel', { cancelable: true });

    dialog.dispatchEvent(cancel);

    expect(cancel.defaultPrevented).toBe(true);
    expect(dialog.open).toBe(false);
    expect(request.cancelled).toBe(true);
  });
});
