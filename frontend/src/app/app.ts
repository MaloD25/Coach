import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ProfileSettings } from './core/profile/profile-settings';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.css',
  host: { '[class.profile-reduced-motion]': 'settings.reducedMotion()' },
})
export class App {
  protected readonly settings = inject(ProfileSettings);
}
