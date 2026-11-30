import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { vi } from 'vitest';

import {
  KitPreview,
  KIT_IMAGE_LOADER,
  KIT_RENDERER,
} from './kit-preview';

import type {
  renderClassicKit,
} from '../../kit/kit-renderer';

describe('KitPreview', () => {

  let fixture: ComponentFixture<KitPreview>;
  let component: KitPreview;

  const imageLoaderMock =
    vi.fn<(src: string) => Promise<HTMLImageElement>>();

  const rendererMock =
    vi.fn<typeof renderClassicKit>();

  beforeEach(async () => {

    imageLoaderMock.mockReset();
    rendererMock.mockReset();

    imageLoaderMock.mockImplementation(
      async (src: string) =>
        ({ src }) as HTMLImageElement
    );

    await TestBed.configureTestingModule({

      imports: [KitPreview],

      providers: [
        {
          provide: KIT_IMAGE_LOADER,
          useValue: imageLoaderMock,
        },
        {
          provide: KIT_RENDERER,
          useValue: rendererMock,
        },
      ],

    }).compileComponents();

    fixture = TestBed.createComponent(KitPreview);
    component = fixture.componentInstance;
  });

  it('crée le composant', () => {

    expect(component).toBeTruthy();
  });

  it('utilise le modèle classique par défaut', async () => {

    fixture.detectChanges();

    await vi.waitFor(() => {
      expect(rendererMock).toHaveBeenCalled();
    });

    expect(imageLoaderMock).toHaveBeenCalledWith(
      '/images/club-creation/maillots/classique/mask-primary.png'
    );
  });

  it('charge les masques du modèle rayures', async () => {

    fixture.componentRef.setInput(
      'kitStyle',
      'rayures'
    );

    fixture.detectChanges();

    await vi.waitFor(() => {
      expect(rendererMock).toHaveBeenCalled();
    });

    expect(imageLoaderMock).toHaveBeenCalledWith(
      '/images/club-creation/maillots/rayures/mask-secondary.png'
    );

    expect(imageLoaderMock).toHaveBeenCalledWith(
      '/images/club-creation/maillots/rayures/mask-details.png'
    );
  });

  it('charge les masques du modèle diagonale', async () => {

    fixture.componentRef.setInput(
      'kitStyle',
      'diagonale'
    );

    fixture.detectChanges();

    await vi.waitFor(() => {
      expect(rendererMock).toHaveBeenCalled();
    });

    expect(imageLoaderMock).toHaveBeenCalledWith(
      '/images/club-creation/maillots/diagonale/mask-secondary.png'
    );
  });

  it('utilise les nouveaux masques lors du changement de style', async () => {

    fixture.detectChanges();

    await vi.waitFor(() => {
      expect(rendererMock).toHaveBeenCalled();
    });

    fixture.componentRef.setInput(
      'kitStyle',
      'diagonale'
    );

    fixture.detectChanges();

    await vi.waitFor(() => {

      const calls = rendererMock.mock.calls;

      const assets =
        calls[calls.length - 1][1];

      expect(assets.primaryMask.src)
        .toContain('/diagonale/');
    });
  });

  it('change les couleurs sans recharger les images', async () => {

    fixture.detectChanges();

    await vi.waitFor(() => {
      expect(rendererMock).toHaveBeenCalled();
    });

    const imageCount =
      imageLoaderMock.mock.calls.length;

    fixture.componentRef.setInput(
      'primary',
      '#ff0000'
    );

    fixture.detectChanges();

    await vi.waitFor(() => {

      const calls = rendererMock.mock.calls;

      const palette =
        calls[calls.length - 1][2];

      expect(palette.primary)
        .toBe('#ff0000');
    });

    expect(imageLoaderMock)
      .toHaveBeenCalledTimes(imageCount);
  });

  it('affiche une erreur si un masque est indisponible', async () => {

    imageLoaderMock.mockRejectedValueOnce(
      new Error('Image introuvable')
    );

    fixture.detectChanges();

    await vi.waitFor(() => {

      expect(component.error())
        .toBe('Impossible de charger le maillot.');
    });

    expect(rendererMock)
      .not.toHaveBeenCalled();
  });
});