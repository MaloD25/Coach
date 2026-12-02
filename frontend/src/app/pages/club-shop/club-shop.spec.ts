import {
  Component,
  Input,
} from '@angular/core';

import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { provideRouter } from '@angular/router';

import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { ClubShop } from './club-shop';

import {
  ClubApi,
  type ClubResponse,
} from '../../core/club/club-api';

import {
  KitPreview,
} from '../../shared/components/kit-preview/kit-preview';

@Component({
  selector: 'app-kit-preview',
  template: '',
})
class KitPreviewStub {

  @Input() primary = '';
  @Input() secondary = '';
  @Input() details = '';
  @Input() logoId = '';
  @Input() kitStyle = 'classique';
}

describe('ClubShop', () => {

  let fixture: ComponentFixture<ClubShop>;
  let component: ClubShop;

  const club: ClubResponse = {
    id: 1,
    name: 'FC Doudou',
    stadiumName: 'Stade de la Rivière',
    city: 'Montpellier',
    country: 'France',
    supportersName: 'Les supporters',
    logoId: 'montagne',
    homeKitId: 'classique',
    primaryColor: '#ffffff',
    secondaryColor: '#006341',
    detailColor: '#003322',
    balance: 0,
    supportersCount: 0,
    stadiumLevel: 1,
  };

  const clubApiMock = {
    getMyClub: vi.fn(),
  };

  beforeEach(async () => {

    clubApiMock.getMyClub.mockReset();

    clubApiMock.getMyClub.mockReturnValue(
      of(club)
    );

    await TestBed.configureTestingModule({

      imports: [ClubShop],

      providers: [
        provideRouter([]),
        {
          provide: ClubApi,
          useValue: clubApiMock,
        },
      ],

    })
      .overrideComponent(ClubShop, {
        remove: {
          imports: [KitPreview],
        },
        add: {
          imports: [KitPreviewStub],
        },
      })
      .compileComponents();

    fixture = TestBed.createComponent(ClubShop);
    component = fixture.componentInstance;
  });

  it('crée la boutique', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it('affiche les deux catégories', () => {

    fixture.detectChanges();

    const element =
      fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.shop-tabs')
      ?.textContent).toContain('Maillots');

    expect(element.querySelector('.shop-tabs')
      ?.textContent).toContain('Stades');
  });

  it('charge les couleurs du club', () => {

    fixture.detectChanges();

    expect(component.palette()).toEqual({
      primary: '#ffffff',
      secondary: '#006341',
      details: '#003322',
    });
  });

  it('affiche les deux styles de maillots', () => {

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll(
        '.kit-option'
      )
    ).toHaveLength(2);
  });

  it('change le modèle sélectionné au clic', () => {

    fixture.detectChanges();

    const button =
      fixture.nativeElement.querySelector(
        '.kit-option'
      ) as HTMLButtonElement;

    button.click();

    fixture.detectChanges();

    expect(component.selectedKitId())
      .toBe('rayures');

    expect(
      fixture.nativeElement.querySelector(
        '.kit-customization h2'
      ).textContent.trim()
    ).toBe('Rayures');
  });

  it('actualise la couleur sans modifier le club', () => {

    fixture.detectChanges();

    const input =
      fixture.nativeElement.querySelector(
        'input[type="color"]'
      ) as HTMLInputElement;

    input.value = '#ff0000';

    input.dispatchEvent(new Event('input'));

    fixture.detectChanges();

    expect(component.palette().primary)
      .toBe('#ff0000');

    expect(component.club()?.primaryColor)
      .toBe('#ffffff');
  });

  it('désactive les achats provisoires', () => {

    fixture.detectChanges();

    const button =
      fixture.nativeElement.querySelector(
        '.kit-buy-button'
      ) as HTMLButtonElement;

    expect(button.disabled).toBe(true);
  });

  it('gère une erreur de chargement', () => {

    clubApiMock.getMyClub.mockReturnValue(
      throwError(() => new Error('Erreur serveur'))
    );

    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain(
        'Impossible de charger la boutique.'
      );
  });

  it('gère une absence de club', () => {

    clubApiMock.getMyClub.mockReturnValue(
      of(null)
    );

    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('Aucun club trouvé.');
  });
});