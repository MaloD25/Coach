import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { Component, DestroyRef, inject, signal } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { switchMap, finalize } from 'rxjs';

import { Auth } from '../../core/auth/auth';
import { ClubApi } from '../../core/club/club-api';
import { AuthFormFocus } from '../auth-form-focus';

@Component({
  selector: 'app-login',
  hostDirectives: [AuthFormFocus],
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrls: ['./login.css', '../auth-responsive.css'],
})
export class Login {
  private readonly formBuilder = inject(FormBuilder);
  private readonly auth = inject(Auth);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
  private readonly clubApi = inject(ClubApi);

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

  // ==========================================
  // CONNEXION
  // ==========================================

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

    let authenticated = false;

    this.auth.initializeCsrf()
      .pipe(
        // 1. Connecter l'utilisateur.
        switchMap(() => this.auth.login(credentials)),

        // 2. La connexion a réussi.
        switchMap(() => {
          authenticated = true;

          // 3. Chercher le club de l'utilisateur.
          return this.clubApi.getMyClub();
        }),

        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (club) => {
          if (this.router.currentNavigation()) return;
          this.loginForm.controls.password.reset();

          if (club) {
            // Le joueur possède déjà un club.
            void this.router.navigate(['/club']);
          } else {
            // Le joueur n'a pas encore créé son club.
            void this.router.navigate(['/create-club']);
          }
        },

        error: (error: HttpErrorResponse) => {
          if (error.status === 401 && !authenticated) {
            this.errorMessage.set(
              'Email ou mot de passe incorrect.'
            );
          } else if (error.status === 401 || error.status === 403) {
            this.errorMessage.set(
              authenticated
                ? 'Impossible de vérifier ton club ou ta session. Réessaie.'
                : 'La vérification de sécurité a échoué. Réessaie.'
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

  // ==========================================
  // DÉCONNEXION
  // ==========================================

  onLogout(): void {
    if (this.loading()) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');

    this.auth.initializeCsrf()
      .pipe(
        switchMap(() => this.auth.logout()),
        takeUntilDestroyed(this.destroyRef),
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
