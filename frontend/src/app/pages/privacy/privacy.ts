import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PrivacyNotice } from '../../shared/components/privacy-notice/privacy-notice';

@Component({
  imports: [RouterLink, PrivacyNotice],
  template: `
    <main>
      <a routerLink="/">← Retour à l’accueil</a>
      <h1>Confidentialité</h1>
      <app-privacy-notice />
    </main>
  `,
  styles: `
    :host { display: block; min-height: 100dvh; background: #f0f5ef; color: #12392d; font-family: 'Inter', Arial, sans-serif; }
    main { max-width: 46rem; margin: auto; padding: 1.5rem; line-height: 1.55; }
    a { color: #075438; }
    a:focus-visible { outline: 2px solid #075438; outline-offset: 3px; }
  `,
})
export class Privacy {}
