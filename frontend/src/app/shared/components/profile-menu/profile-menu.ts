import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, Injector, afterNextRender, inject, input, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import {
  CircleHelp, CircleUserRound, KeyRound, LogOut, LucideAngularModule, Pencil, ShieldCheck, SlidersHorizontal, Trash2, X,
} from 'lucide-angular';
import { Observable, finalize, switchMap } from 'rxjs';
import { Auth } from '../../../core/auth/auth';
import { ProfileAccount, ProfileApi, ProfilePreferences } from '../../../core/profile/profile-api';
import { ProfileSettings } from '../../../core/profile/profile-settings';
import { PrivacyNotice } from '../privacy-notice/privacy-notice';
import { PROFILE_CONTACT_EMAIL } from './profile-contact';

const TABS = [
  { label: 'Mon compte', icon: CircleUserRound }, { label: 'Paramètres', icon: SlidersHorizontal },
  { label: 'Confidentialité', icon: ShieldCheck }, { label: 'Aide et informations', icon: CircleHelp },
] as const;

@Component({
  selector: 'app-profile-menu',
  imports: [DatePipe, FormsModule, LucideAngularModule, PrivacyNotice],
  templateUrl: './profile-menu.html',
  styleUrl: './profile-menu.css',
})
export class ProfileMenu {
  readonly compact = input(false);
  protected readonly icon = CircleUserRound;
  protected readonly pencil = Pencil;
  protected readonly closeIcon = X;
  protected readonly keyIcon = KeyRound;
  protected readonly deleteIcon = Trash2;
  protected readonly logoutIcon = LogOut;
  protected readonly speeds = [1, 2, 4] as const;
  protected readonly tabs = TABS;
  protected readonly contactEmail = PROFILE_CONTACT_EMAIL;
  protected readonly tab = signal(0);
  protected readonly visible = signal(false);
  protected readonly account = signal<ProfileAccount | null>(null);
  protected readonly loading = signal(false);
  protected readonly busy = signal(false);
  protected readonly loadError = signal(false);
  protected readonly error = signal('');
  protected readonly message = signal('');
  protected readonly editing = signal(false);
  protected readonly settings = inject(ProfileSettings);
  protected username = '';
  protected currentPassword = '';
  protected newPassword = '';
  protected passwordConfirmation = '';
  protected deletionPassword = '';
  protected deletionConfirmed = false;
  protected draft: ProfilePreferences | null = null;

  private readonly trigger = viewChild.required<ElementRef<HTMLButtonElement>>('trigger');
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly editButton = viewChild<ElementRef<HTMLButtonElement>>('editButton');
  private readonly usernameInput = viewChild<ElementRef<HTMLInputElement>>('usernameInput');
  private readonly api = inject(ProfileApi);
  private readonly injector = inject(Injector);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  private get auth(): Auth {
    return this.injector.get(Auth);
  }

  protected open(): void {
    if (this.visible()) return;
    this.tab.set(0);
    this.visible.set(true);
    afterNextRender(() => this.dialog().nativeElement.showModal(), { injector: this.injector });
    this.loadAccount();
  }

  protected loadAccount(): void {
    if (this.loading()) return;
    this.account.set(null);
    this.loadError.set(false);
    this.loading.set(true);
    this.api.account().pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.loading.set(false)))
      .subscribe({
        next: account => this.applyAccount(account),
        error: () => this.loadError.set(true),
      });
  }

  protected close(): void {
    if (!this.busy()) this.dialog().nativeElement.close();
  }

  protected onCancel(event: Event): void {
    if (this.busy()) event.preventDefault();
  }

  protected closed(): void {
    this.visible.set(false);
    this.editing.set(false);
    this.clearSensitiveFields();
    this.error.set('');
    this.message.set('');
    this.draft = null;
    this.trigger().nativeElement.focus();
  }

  protected selectTab(index: number): void {
    if (this.busy()) return;
    this.tab.set(index);
    this.editing.set(false);
    this.error.set('');
    this.message.set('');
    this.clearSensitiveFields();
  }

  protected startEditing(): void {
    this.username = this.account()?.username ?? '';
    this.error.set('');
    this.message.set('');
    this.editing.set(true);
    afterNextRender(() => this.usernameInput()?.nativeElement.focus(), { injector: this.injector });
  }

  protected stopEditing(): void {
    this.editing.set(false);
    this.error.set('');
    afterNextRender(() => this.editButton()?.nativeElement.focus(), { injector: this.injector });
  }

  protected navigateTabs(event: KeyboardEvent): void {
    const last = this.tabs.length - 1;
    const index = this.tab();
    const destination = this.tabDestination(event.key, index, last);
    if (destination === null || this.busy()) return;
    event.preventDefault();
    this.selectTab(destination);
    this.dialog().nativeElement.querySelector<HTMLButtonElement>('#profile-tab-' + destination)?.focus();
  }

  private tabDestination(key: string, index: number, last: number): number | null {
    switch (key) {
      case 'ArrowLeft': return index === 0 ? last : index - 1;
      case 'ArrowRight': return index === last ? 0 : index + 1;
      case 'Home': return 0;
      case 'End': return last;
      default: return null;
    }
  }

  protected rename(): void {
    const name = this.username.trim();
    if (name.length < 3 || name.length > 50) {
      this.error.set('Le pseudo doit contenir entre 3 et 50 caractères.');
      return;
    }
    this.run(this.api.rename(name), account => {
      this.applyAccount(account);
      this.stopEditing();
      this.message.set('Pseudo enregistré.');
    }, 'Impossible de modifier le pseudo.');
  }

  protected changePassword(): void {
    if (this.newPassword !== this.passwordConfirmation) {
      this.error.set('Les nouveaux mots de passe doivent correspondre.');
      return;
    }
    if (this.newPassword.length < 8 || new TextEncoder().encode(this.newPassword).length > 72) {
      this.error.set('Le nouveau mot de passe doit contenir au moins 8 caractères et au plus 72 octets.');
      return;
    }
    this.run(this.api.changePassword(this.currentPassword, this.newPassword),
      () => this.endSession('/login'), 'Impossible de changer le mot de passe.');
  }

  protected deleteAccount(): void {
    if (!this.deletionConfirmed || !this.deletionPassword) return;
    this.run(this.api.deleteAccount(this.deletionPassword),
      () => this.endSession('/'), 'Impossible de supprimer le compte.');
  }

  protected patchPreferences(patch: Partial<ProfilePreferences>): void {
    if (this.busy()) return;
    this.draft = { ...this.settings.value(), ...this.draft, ...patch };
  }

  protected savePreferences(): void {
    if (!this.draft) return;
    this.run(this.settings.save(this.draft), () => {
      this.draft = null;
      this.message.set('Paramètres enregistrés.');
    }, 'Impossible d’enregistrer les paramètres.');
  }

  protected logout(): void {
    this.run(this.auth.initializeCsrf().pipe(switchMap(() => this.auth.logout())),
      () => this.leave('/'), 'Impossible de se déconnecter.');
  }

  private endSession(destination: string): void {
    this.auth.clearLocalSession();
    this.leave(destination);
  }

  private leave(destination: string): void {
    this.dialog().nativeElement.close();
    void this.router.navigateByUrl(destination);
  }

  private applyAccount(account: ProfileAccount): void {
    this.account.set(account);
    this.username = account.username;
  }

  private clearSensitiveFields(): void {
    this.currentPassword = '';
    this.newPassword = '';
    this.passwordConfirmation = '';
    this.deletionPassword = '';
    this.deletionConfirmed = false;
  }

  private run<T>(request: Observable<T>, onSuccess: (value: T) => void, fallback: string): void {
    if (this.busy()) return;
    this.error.set('');
    this.message.set('');
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false)))
      .subscribe({
        next: onSuccess,
        error: (error: HttpErrorResponse) => this.error.set(this.commandError(error, fallback)),
      });
  }

  private commandError(error: HttpErrorResponse, fallback: string): string {
    switch (error.status) {
      case 401: return 'Le mot de passe actuel est incorrect.';
      case 403: return 'Session ou jeton expiré. Réessaie ou reconnecte-toi.';
      case 409: return 'Ce pseudo est déjà utilisé.';
      default: return fallback;
    }
  }
}
