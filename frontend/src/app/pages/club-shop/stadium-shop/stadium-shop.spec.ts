import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { StadiumShop } from './stadium-shop';

describe('StadiumShop', () => {

  let fixture: ComponentFixture<StadiumShop>;
  let component: StadiumShop;

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [StadiumShop],
    }).compileComponents();

    fixture = TestBed.createComponent(StadiumShop);
    component = fixture.componentInstance;

    fixture.componentRef.setInput('level', 3);
  });

  it('crée le composant', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it('propose le stade du niveau supérieur', () => {

    fixture.detectChanges();

    expect(component.currentStadium()?.capacity)
      .toBe(15000);

    expect(component.nextStadium()?.level)
      .toBe(4);

    expect(component.nextStadium()?.capacity)
      .toBe(35000);

    expect(component.upgradePrice())
      .toBe(8000);
  });

  it('affiche la photo du prochain stade', () => {

    fixture.detectChanges();

    const image =
      fixture.nativeElement.querySelector(
        '.stadium-shop-image'
      ) as HTMLImageElement;

    expect(image.getAttribute('src')).toBe(
      '/images/club-life/stadiums/stadium-level-4.webp'
    );
  });

  it('affiche les deux capacités', () => {

    fixture.detectChanges();

    const current =
      fixture.nativeElement.querySelector(
        '.current-capacity strong'
      ) as HTMLElement;

    const next =
      fixture.nativeElement.querySelector(
        '.next-capacity strong'
      ) as HTMLElement;

    expect(
      current.textContent?.replace(/\s/g, '')
    ).toBe('15000');

    expect(
      next.textContent?.replace(/\s/g, '')
    ).toBe('35000');
  });

  it('actualise le stade proposé selon le niveau', () => {

    fixture.componentRef.setInput('level', 4);

    fixture.detectChanges();

    expect(component.nextStadium()?.level)
      .toBe(5);

    expect(component.nextStadium()?.capacity)
      .toBe(70000);

    expect(component.upgradePrice())
      .toBe(16000);
  });

  it('désactive les achats provisoires', () => {

    fixture.detectChanges();

    const button =
      fixture.nativeElement.querySelector(
        '.stadium-buy-button'
      ) as HTMLButtonElement;

    expect(button.disabled).toBe(true);
  });

  it('gère le niveau maximal sans proposer un achat', () => {

    fixture.componentRef.setInput('level', 5);

    fixture.detectChanges();

    expect(component.nextStadium())
      .toBeNull();

    expect(component.upgradePrice())
      .toBeNull();

    expect(component.displayedStadium()?.level)
      .toBe(5);

    expect(fixture.nativeElement.textContent)
      .toContain('Niveau maximal atteint');

    expect(
      fixture.nativeElement.querySelector(
        '.stadium-buy-button'
      )
    ).toBeNull();
  });

  it('gère un niveau de stade indisponible', () => {

    fixture.componentRef.setInput('level', null);

    fixture.detectChanges();

    expect(component.displayedStadium())
      .toBeNull();

    expect(component.upgradePrice())
      .toBeNull();

    expect(fixture.nativeElement.textContent)
      .toContain('Stade indisponible');

    expect(
      fixture.nativeElement.querySelector(
        '.stadium-shop-image'
      )
    ).toBeNull();
  });
});