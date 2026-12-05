import { Component, ElementRef, input, output, viewChild } from '@angular/core';

@Component({
    selector: 'app-competition-dialog',
    template: `
        <dialog #dialog aria-labelledby="competition-dialog-title" (click)="dismissBackdrop($event)"
            (close)="restoreFocus()">
            <section>
                <header>
                    <h2 id="competition-dialog-title">
                        @if (logo(); as source) { <img [src]="source" alt="" width="17" height="23" /> }
                        {{ title() }}
                    </h2>
                    <button type="button" aria-label="Fermer" autofocus (click)="dialog.close()">×</button>
                </header>
                <div class="content"><ng-content /></div>
            </section>
        </dialog>
    `,
    styles: `
        dialog { inline-size: min(1120px, calc(100% - 24px)); max-inline-size: none;
            max-block-size: none; padding: 0; border: 1px solid #6c8669; border-radius: 12px;
            color: #203d2a; background: #fcfbf2; box-shadow: 0 16px 70px #12281c80; }
        dialog::backdrop { background: #13251bd0; }

        section { display: grid; grid-template-rows: auto minmax(0, 1fr); max-block-size: 88dvh; }
        header { display: flex; align-items: center; justify-content: space-between; gap: 12px;
            padding: 10px 16px; background: #e5ecdc; border-bottom: 1px solid #aebda7; }
        h2 { display: flex; align-items: center; gap: .45rem; margin: 0; font-size: clamp(1.05rem, 3vw, 1.5rem); }
        button { border: 1px solid #81977b; border-radius: 6px; background: #fcfbf2;
            color: inherit; font: inherit; font-size: 1.35rem; min-inline-size: 38px; cursor: pointer; }
        .content { overflow: auto; overscroll-behavior: contain; padding: 12px 16px 18px; }
    `,
})
export class CompetitionDialog {
    readonly title = input.required<string>();
    readonly logo = input<string | null>(null);
    private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
    readonly closed = output<void>();
    private trigger: HTMLElement | null = null;

    open(trigger: HTMLElement): void {
        const dialog = this.dialog().nativeElement;
        if (dialog.open) return;
        this.trigger = trigger;
        dialog.showModal();
    }

    protected restoreFocus(): void {
        if (this.dialog().nativeElement.open) return;
        this.trigger?.focus();
        this.trigger = null;
        this.closed.emit();
    }

    protected dismissBackdrop(event: MouseEvent): void {
        const dialog = this.dialog().nativeElement;
        if (event.target === dialog) dialog.close();
    }
}
