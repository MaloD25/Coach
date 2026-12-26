import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize, switchMap, tap } from 'rxjs';

import { Auth } from '../../core/auth/auth';
import { AuthFormFocus } from '../auth-form-focus';

@Component({
  selector: 'app-register',
  hostDirectives: [AuthFormFocus],
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register.html',
  styleUrls: ['./register.css', '../auth-responsive.css'],
})
export class Register {
  private readonly formBuilder = inject(FormBuilder);
  private readonly auth = inject(Auth);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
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

    let accountCreated = false;

    this.auth.initializeCsrf()
      .pipe(
        // Enregistrer le compte en base de données.
        switchMap(() =>
          this.auth.register({ username, email, password })
        ),

        tap(() => {
          accountCreated = true;
        }),

        // Ouvrir une session avec les mêmes identifiants.
        switchMap(() =>
          this.auth.login({ email, password })
        ),

        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: () => {
          if (this.router.currentNavigation()) return;
          this.registerForm.reset();
          void this.router.navigate(['/create-club']);
        },

        error: (error: HttpErrorResponse) => {
          if (accountCreated) {
            this.successMessage.set(
              'Ton compte a bien été créé.'
            );

            this.errorMessage.set(
              'La connexion automatique a échoué. ' +
              'Connecte-toi avec tes identifiants pour continuer.'
            );

            return;
          }

          if (error.status === 400 || error.status === 409) {
            this.errorMessage.set(
              typeof error.error?.error === 'string'
                ? error.error.error
                : 'Les informations saisies sont invalides.'
            );

          } else if (error.status === 403) {
            this.errorMessage.set(
              'La vérification de sécurité a échoué.'
            );

          } else if (error.status === 0) {
            this.errorMessage.set(
              'Impossible de contacter le serveur Coach.'
            );

          } else {
            this.errorMessage.set(
              'Une erreur est survenue pendant l’inscription.'
            );
          }
        },
      });
  }

}
