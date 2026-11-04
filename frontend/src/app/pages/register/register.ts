import { Component, inject, signal } from '@angular/core';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize, switchMap } from 'rxjs';

import { Auth } from '../../core/auth/auth';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register.html',
  styleUrl: './register.css',
})
export class Register {
  private readonly formBuilder = inject(FormBuilder);
  private readonly auth = inject(Auth);

  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly successMessage = signal('');

  readonly registerForm = this.formBuilder.nonNullable.group({
    username: [
      '',
      [
        Validators.required,
        Validators.minLength(3),
        Validators.maxLength(50),
      ],
    ],

    email: [
      '',
      [
        Validators.required,
        Validators.email,
      ],
    ],

    password: [
      '',
      [
        Validators.required,
        Validators.minLength(8),
      ],
    ],

    confirmPassword: [
      '',
      [Validators.required],
    ],
  });

  get passwordsMatch(): boolean {
    const { password, confirmPassword } =
      this.registerForm.getRawValue();

    return password === confirmPassword;
  }

  get canSubmit(): boolean {
    return (
      this.registerForm.valid &&
      this.passwordsMatch &&
      !this.loading()
    );
  }

  onSubmit(): void {
    if (this.loading()) {
      return;
    }

    if (!this.canSubmit) {
      this.registerForm.markAllAsTouched();
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.loading.set(true);

    const { username, email, password } =
      this.registerForm.getRawValue();

    const registrationData = {
      username,
      email,
      password,
    };

        this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.auth.register(registrationData)),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (user) => {
          this.successMessage.set(
            `Bienvenue ${user.username} ! Ton compte Coach a été créé.`
          );

          this.registerForm.reset();
        },

        error: (error: HttpErrorResponse) => {
          if (error.status === 400 || error.status === 409) {
            const message = error.error?.error;

            this.errorMessage.set(
              typeof message === 'string' && message.length > 0
                ? message
                : 'Les informations saisies sont invalides.'
            );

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
}
