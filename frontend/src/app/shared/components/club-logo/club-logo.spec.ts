import { TestBed } from '@angular/core/testing';
import { ClubLogo } from './club-logo';

describe('ClubLogo', () => {
  const generic = '/images/club-generic.svg';

  function render() {
    const fixture = TestBed.createComponent(ClubLogo);
    const image = (): HTMLImageElement => fixture.nativeElement.querySelector('img');
    const src = () => image().getAttribute('src');
    fixture.detectChanges();
    return { fixture, image, src };
  }

  it('utilise le proxy pour une référence réelle et conserve la priorité au blason personnalisé', () => {
    const { fixture, src } = render();
    fixture.componentRef.setInput('clubLogoId', 541);
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/541.png?size=64');
    fixture.componentRef.setInput('customLogoId', 'lion');
    fixture.detectChanges();
    expect(src()).toBe('/images/club-creation/logos/logo-01-lion.png');
  });

  it('affiche le blason générique sans référence ou avec un identifiant invalide', () => {
    const { fixture, src } = render();
    expect(src()).toBe(generic);
    fixture.componentRef.setInput('clubLogoId', -2);
    fixture.detectChanges();
    expect(src()).toBe(generic);
  });

  it('bascule sur le générique après une erreur et recharge uniquement quand le club change', () => {
    const { fixture, image, src } = render();
    fixture.componentRef.setInput('clubLogoId', 541);
    fixture.detectChanges();
    image().dispatchEvent(new Event('error'));
    fixture.detectChanges();
    const fallback = image();
    expect(src()).toBe(generic);
    fallback.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(image()).toBe(fallback);

    fixture.componentRef.setInput('clubLogoId', 157);
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/157.png?size=64');
    fallback.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(src()).toBe('/api/club-logos/157.png?size=64');
  });
});
