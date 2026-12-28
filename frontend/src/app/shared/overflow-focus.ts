import { afterNextRender, DestroyRef, Directive, ElementRef, inject, input, signal } from '@angular/core';

// Laisser le défilement natif au clavier. Un nom tronqué ouvre son texte complet au focus.
@Directive({
    selector: '[coachOverflowFocus]',
    host: { '[attr.tabindex]': 'needsFocus() ? 0 : null' },
})
export class OverflowFocus {
    readonly coachOverflowFocus = input<HTMLElement | ''>('');
    protected readonly needsFocus = signal(true);

    constructor() {
        const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
        const destroy = inject(DestroyRef);
        afterNextRender(() => {
            if (typeof ResizeObserver === 'undefined') return;
            const target = this.coachOverflowFocus() || host;
            const measure = () => {
                if (!target.clientWidth) return;
                this.needsFocus.set(target.scrollWidth > target.clientWidth || target.scrollHeight > target.clientHeight);
            };
            const sizes = new ResizeObserver(measure);
            const observe = () => {
                sizes.disconnect();
                sizes.observe(target);
                for (const child of target.children) sizes.observe(child);
                measure();
            };
            const changes = new MutationObserver(observe);
            changes.observe(target, { childList: true, subtree: true, characterData: true });
            observe();
            destroy.onDestroy(() => {
                sizes.disconnect();
                changes.disconnect();
            });
        });
    }
}
