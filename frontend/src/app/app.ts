import { Component, inject, OnInit, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App implements OnInit {
  private readonly http = inject(HttpClient);

  readonly message = signal('Connexion au backend...');

  ngOnInit(): void {
    this.http.get<{ message: string }>('/api/hello').subscribe({
      next: (response) => {
        this.message.set(response.message);
      },
      error: () => {
        this.message.set('Impossible de joindre le backend.');
      }
    });
  }
}