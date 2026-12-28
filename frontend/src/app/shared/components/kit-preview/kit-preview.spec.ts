import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import { vi } from 'vitest';
import { createGraphicImageLoader } from '../../kit/graphic-image';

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
          useValue: createGraphicImageLoader(imageLoaderMock),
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
    const preview = fixture.nativeElement.querySelector('[role="img"]');
    expect(preview.getAttribute('aria-label')).toBe('Aperçu du maillot personnalisé');
    expect(fixture.nativeElement.querySelectorAll('[role="img"]')).toHaveLength(1);
    const canvas = preview.querySelector('canvas');
    expect(canvas.hasAttribute('aria-hidden')).toBe(false);
    expect(canvas.tabIndex).toBe(-1);
    canvas.focus();
    expect(document.activeElement).not.toBe(canvas);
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

  it.each([
    'bande-laterale', 'bicolore', 'bandes-horizontales', 'bande-centrale',
    'chevron', 'damier', 'epaules-contrastees',
  ])('charge les quatre calques du modèle %s', async style => {
    fixture.componentRef.setInput('kitStyle', style);
    fixture.detectChanges();

    await vi.waitFor(() => expect(rendererMock).toHaveBeenCalledOnce());
    for (const layer of ['mask-primary', 'mask-secondary', 'mask-details', 'shading-overlay']) {
      expect(imageLoaderMock).toHaveBeenCalledWith(
        `/images/club-creation/maillots/${style}/${layer}.png`,
      );
    }
  });

  it('refuse un modèle ou une couleur hors catalogue avant le chargement', () => {
    fixture.componentRef.setInput('kitStyle', '../classique');
    fixture.detectChanges();
    fixture.componentRef.setInput('kitStyle', 'classique');
    fixture.componentRef.setInput('primary', '#123456\n');
    fixture.detectChanges();

    expect(component.error()).toBeTruthy();
    expect(imageLoaderMock).not.toHaveBeenCalled();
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
