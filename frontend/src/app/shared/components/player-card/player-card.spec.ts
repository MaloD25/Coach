import { TestBed } from '@angular/core/testing';
import { PlayerCard, type CardTier } from './player-card';

describe('PlayerCard', () => {
  it('affiche le blason historique sans inventer une note ni un niveau manquants', () => {
    const fixture = TestBed.createComponent(PlayerCard);
    fixture.componentRef.setInput('player', {
      name: 'Joueur historique', position: 'G', overallRating: null, cardTier: null,
      customClubLogoId: 'lion',
    });
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.querySelector('.card-rating')).toBeNull();
    expect(page.querySelector('.card')?.hasAttribute('data-tier')).toBe(false);
    expect(page.querySelector('.card-club-logo img')?.getAttribute('src'))
      .toBe('/images/club-creation/logos/logo-01-lion.png');
  });

  const tiers: CardTier[] = ['TKT', 'ROOKIE', 'TITULAIRE', 'STAR', 'GOAT'];

  it.each(tiers)('affiche le logo du club réel pour %s sans changer le contenu de la carte', cardTier => {
    const fixture = TestBed.createComponent(PlayerCard);
    fixture.componentRef.setInput('player', {
      name: 'Joueur', position: 'MDC', overallRating: 80, cardTier, clubLogoId: 541,
    });
    fixture.detectChanges();

    const page: HTMLElement = fixture.nativeElement;
    expect(page.hasAttribute('data-coach-theme')).toBe(false);
    fixture.componentRef.setInput('master', true);
    fixture.detectChanges();
    expect(page.getAttribute('data-coach-theme')).toBe('master');
    expect(page.querySelector('.card')?.getAttribute('data-tier')).toBe(cardTier);
    expect(page.querySelector('.card-position')?.textContent?.trim()).toBe('MDC');
    expect(page.querySelector('.card-name')?.textContent?.trim()).toBe('Joueur');
    expect(page.querySelector('.card-club-logo img')?.getAttribute('src')).toBe('/api/club-logos/541.png?size=64');
  });

  it('utilise le blason générique si la référence manque', () => {
    const fixture = TestBed.createComponent(PlayerCard);
    fixture.componentRef.setInput('player', {
      name: 'Joueur', position: 'G', overallRating: 60, cardTier: 'TKT',
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.card-club-logo img').getAttribute('src'))
      .toBe('/images/club-generic.svg');
  });
});
