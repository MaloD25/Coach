import { afterNextRender, Directive, inject, Injector } from '@angular/core';

/** Une erreur ajoutée à la sortie du champ peut décaler la cible de la tabulation. */
@Directive({
  host: { '(focusin)': 'keepVisible($event)' },
})
export class AuthFormFocus {
  private readonly injector = inject(Injector);

  protected keepVisible(event: FocusEvent): void {
    const target = event.target;
    if (!(event.relatedTarget instanceof HTMLInputElement) || !(target instanceof HTMLElement)) return;

    afterNextRender(() => {
      if (target !== document.activeElement) return;
      const { top, bottom } = target.getBoundingClientRect();
      if (top < 0 || bottom > window.innerHeight) {
        target.scrollIntoView({ block: 'nearest', behavior: 'instant' });
      }
    }, { injector: this.injector });
  }
}
