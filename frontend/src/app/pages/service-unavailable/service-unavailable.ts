
import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-service-unavailable',
  imports: [RouterLink],
  template: `
    <main class="error-page">
      <section class="error-card">
        <h1>Coach est momentanément indisponible.</h1>

        <p>
          Impossible de vérifier les informations de ton club.
          Tes données ne sont pas supprimées.
        </p>

        <a routerLink="/">
          Retour à l'accueil
        </a>
      </section>
    </main>
  `,
  styles: [`
    .error-page {
      min-height: 100vh;
      display: grid;
      place-items: center;
      padding: 24px;
      background: #f6f4ed;
      color: #073e2c;
      font-family: Arial, sans-serif;
    }

    .error-card {
      max-width: 520px;
      padding: 48px;
      border-radius: 20px;
      background: white;
      text-align: center;
      box-shadow: 0 8px 28px #073e2c15;
    }

    h1 {
      font-size: 28px;
    }

    p {
      line-height: 1.7;
      color: #657c6d;
    }

    a {
      display: inline-block;
      margin-top: 16px;
      padding: 12px 24px;
      background: #075438;
      color: white;
      border-radius: 10px;
      text-decoration: none;
      font-weight: 700;
    }
  `],
})
export class ServiceUnavailable {}
