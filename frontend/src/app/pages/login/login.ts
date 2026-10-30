import { Component, inject, signal } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { switchMap, finalize } from 'rxjs';

import { Auth } from '../../core/auth/auth';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login {
  private readonly formBuilder = inject(FormBuilder);
  private readonly auth = inject(Auth);

  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly successMessage = signal('');

  readonly loginForm = this.formBuilder.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  get emailInvalid(): boolean {
    const control = this.loginForm.controls.email;
    return control.invalid && (control.touched || control.dirty);
  }

  get passwordInvalid(): boolean {
    const control = this.loginForm.controls.password;
    return control.invalid && (control.touched || control.dirty);
  }

  onSubmit(): void {
    if (this.loading()) {
      return;
    }

    if (this.loginForm.invalid) {
      this.loginForm.markAllAsTouched();
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.loading.set(true);

    const credentials = this.loginForm.getRawValue();

    this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.auth.login(credentials)),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (user) => {
          this.successMessage.set(
            `Bienvenue ${user.username} ! Tu es connecté à Coach.`
          );

          this.loginForm.controls.password.reset();
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 401) {
            this.errorMessage.set('Email ou mot de passe incorrect.');
          } else if (error.status === 403) {
            this.errorMessage.set(
              'La vérification de sécurité a échoué. Réessaie.'
            );
          } else if (error.status === 0) {
            this.errorMessage.set(
              'Impossible de contacter le serveur Coach.'
            );
          } else {
            this.errorMessage.set(
              'Une erreur est survenue. Réessaie plus tard.'
            );
          }
        },
      });
  }
  onLogout(): void {
    if (this.loading()) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');

    this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.auth.logout()),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: () => {
          this.successMessage.set('');
          this.loginForm.reset();
        },
        error: () => {
          this.errorMessage.set(
            'Impossible de se déconnecter. Réessaie.'
          );
        },
      });
  }
}