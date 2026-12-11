import {
  Component,
  Input,
} from '@angular/core';

import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { provideRouter } from '@angular/router';

import { ShopPreview } from './shop-preview';

import {
  KitPreview,
} from '../../../shared/components/kit-preview/kit-preview';

import {
  type ClubResponse,
} from '../../../core/club/club-api';

@Component({
  selector: 'app-kit-preview',
  template: '',
})
class KitPreviewStub {
  @Input() storedLogoPalette?: unknown;
  @Input() kitStyle = 'classique';
  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
}

describe('ShopPreview', () => {

  let fixture: ComponentFixture<ShopPreview>;
  let component: ShopPreview;

  const club: ClubResponse = {
    id: 1,
    name: 'FC Doudou',
    stadiumName: 'Stade de la Rivière',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les supporters',
    logoId: 'montagne',
    homeKitId: 'classique',
    primaryColor: '#006341',
    secondaryColor: '#F6F0DC',
    detailColor: '#F4BB36',
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1,
  };

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [ShopPreview],
      providers: [provideRouter([])],
    })
      .overrideComponent(ShopPreview, {
        remove: {
          imports: [KitPreview],
        },
        add: {
          imports: [KitPreviewStub],
        },
      })
      .compileComponents();

    fixture = TestBed.createComponent(ShopPreview);
    component = fixture.componentInstance;

    fixture.componentRef.setInput('club', club);

    fixture.componentRef.setInput(
      'nextStadium',
      { level: 4, name: 'Stade professionnel', capacity: 35000, price: 20000 }
    );
  });

  it('crée le composant', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it('affiche les deux catégories de produits', () => {

    fixture.detectChanges();

    const element =
      fixture.nativeElement as HTMLElement;

    expect(element.textContent)
      .toContain('Styles de maillots');

    expect(element.textContent)
      .toContain('Nouveaux stades');
  });

  it('affiche le stade supérieur transmis par la page', () => {

    fixture.detectChanges();

    expect(component.nextStadium()?.level)
      .toBe(4);

    expect(component.nextStadium()?.capacity)
      .toBe(35000);
  });

  it('actualise le stade proposé', () => {

    fixture.detectChanges();

    fixture.componentRef.setInput(
      'nextStadium',
      { level: 5, name: 'Stade international', capacity: 70000, price: 100000 }
    );

    fixture.detectChanges();

    expect(component.nextStadium()?.level)
      .toBe(5);
  });

  it('conserve l’illustration sans proposer de stade après le niveau maximal', () => {

    fixture.componentRef.setInput(
      'nextStadium',
      null
    );
    fixture.componentRef.setInput('maxLevelReached', true);

    fixture.detectChanges();

    expect(component.nextStadium())
      .toBeNull();

    expect(fixture.nativeElement.textContent)
      .toContain('Niveau maximal atteint');

    const image =
      fixture.nativeElement.querySelector(
        '.shop-stadium-image'
      ) as HTMLImageElement;

    expect(image.getAttribute('src')).toBe(
      '/images/club-life/stadium-shop-preview.webp'
    );

    expect(
      fixture.nativeElement.querySelector(
        '.shop-capacity'
      )
    ).toBeNull();
  });

  it('gère un niveau de stade indisponible', () => {

    fixture.componentRef.setInput(
      'nextStadium',
      null
    );

    fixture.detectChanges();

    expect(component.nextStadium())
      .toBeNull();

    expect(fixture.nativeElement.textContent)
      .not.toContain('Niveau maximal atteint');
  });

  it('propose des liens vers la boutique', () => {

    fixture.detectChanges();

    const links = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll<HTMLAnchorElement>(
          '.shop-button'
        )
    );

    expect(
      links.map(link => link.getAttribute('href'))
    ).toEqual([
      '/club/shop#maillots',
      '/club/shop#stades',
    ]);
  });
});
