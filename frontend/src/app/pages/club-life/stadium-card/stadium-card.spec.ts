import { provideRouter } from '@angular/router';
import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import {
  StadiumCard,
} from './stadium-card';

import {
  type StadiumLevel,
} from '../../../core/club/stadium-catalog';

describe('StadiumCard', () => {

  let fixture: ComponentFixture<StadiumCard>;
  let component: StadiumCard;

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [StadiumCard],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(StadiumCard);
    component = fixture.componentInstance;

    fixture.componentRef.setInput(
      'stadiumName',
      'Stade des Cimes'
    );

    fixture.componentRef.setInput('stadium', { level: 3, name: 'Stade régional', capacity: 15000, price: 5000 });

    fixture.componentRef.setInput(
      'supporters',
      18420
    );
  });

  it('distingue la visite du niveau acquis', () => {
    fixture.componentRef.setInput('catalog', [
      component.stadium(),
      { level: 4, name: 'Stade professionnel', capacity: 35000, price: 20000 },
    ]);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    page.querySelector<HTMLButtonElement>('.levels button:last-child')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.stadium-image')?.getAttribute('src')).toContain('level-4.webp');
    expect(page.textContent).toContain('Aperçu');
    expect(component.stadium()?.level).toBe(3);
  });

  it('crée le composant', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it('affiche le nom personnalisé du stade', () => {

    fixture.detectChanges();

    const name =
      fixture.nativeElement.querySelector(
        '.stadium-name'
      );

    expect(name.textContent.trim())
      .toBe('Stade des Cimes');
  });

  it('affiche le nombre de supporters avec les séparateurs français', () => {

    fixture.detectChanges();

    const supporters =
      fixture.nativeElement.querySelector(
        '.supporters-count'
      );

    expect(supporters.textContent.trim()).toBe('18\u202f420');
  });

  it.each([
    [1, 1000],
    [2, 5000],
    [3, 15000],
    [4, 35000],
    [5, 70000],
  ] as const)(
    'affiche correctement le stade de niveau %s',
    (level: StadiumLevel, capacity: number) => {

      fixture.componentRef.setInput(
        'stadium',
        { level, capacity, name: 'Stade officiel', price: 0 }
      );

      fixture.detectChanges();

      const image =
        fixture.nativeElement.querySelector(
          '.stadium-image'
        ) as HTMLImageElement;

      expect(image.getAttribute('src')).toBe(
        `/images/club-life/stadiums/stadium-level-${level}.webp`
      );

      expect(component.stadium()?.capacity)
        .toBe(capacity);
    }
  );

  it('actualise le stade sans changer son nom', () => {

    fixture.detectChanges();

    fixture.componentRef.setInput('stadium', { level: 4, name: 'Stade professionnel', capacity: 35000, price: 20000 });

    fixture.detectChanges();

    expect(component.stadium()?.capacity)
      .toBe(35000);

    expect(component.stadiumName())
      .toBe('Stade des Cimes');

    expect(component.supporters())
      .toBe(18420);
  });

  it('affiche un état indisponible sans inventer de données', () => {

    fixture.componentRef.setInput('stadium', null);

    fixture.componentRef.setInput(
      'supporters',
      null
    );

    fixture.detectChanges();

    expect(component.stadium()).toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '.stadium-image'
      )
    ).toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '.stadium-capacity'
      ).textContent.trim()
    ).toBe('—');

    expect(
      fixture.nativeElement.querySelector(
        '.supporters-count'
      ).textContent.trim()
    ).toBe('—');
  });
});
