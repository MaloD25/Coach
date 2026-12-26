import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, Injector, afterNextRender, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { CircleUserRound, LucideAngularModule, X } from 'lucide-angular';
import { CurrentClub } from '../../../core/club/current-club';
import { ClubLogo } from '../club-logo/club-logo';
import { Observable, finalize, switchMap } from 'rxjs';
import { Auth } from '../../../core/auth/auth';
import { ProfileAccount, ProfileApi, ProfilePreferences } from '../../../core/profile/profile-api';
import { ProfileSettings } from '../../../core/profile/profile-settings';
import { PrivacyNotice } from '../privacy-notice/privacy-notice';
import { PROFILE_CONTACT_EMAIL } from './profile-contact';

type AccountAction = 'rename' | 'password' | 'delete';

const TABS = ['Compte', 'Paramètres', 'Confidentialité', 'Aide'] as const;

@Component({
  selector: 'app-profile-menu',
  imports: [ClubLogo, DatePipe, FormsModule, LucideAngularModule, PrivacyNotice],
  templateUrl: './profile-menu.html',
  styleUrl: './profile-menu.css',
})
export class ProfileMenu {
  readonly opened = output<void>();
  readonly compact = input(false);
  protected readonly icon = CircleUserRound;
  protected readonly club = inject(CurrentClub).club;
  protected readonly closeIcon = X;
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
  protected readonly action = signal<AccountAction | null>(null);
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
    this.opened.emit();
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
    this.action.set(null);
    this.clearSensitiveFields();
    this.error.set('');
    this.message.set('');
    this.draft = null;
    this.trigger().nativeElement.focus();
  }

  protected selectTab(index: number): void {
    if (this.busy()) return;
    this.tab.set(index);
    this.action.set(null);
    this.error.set('');
    this.message.set('');
    this.clearSensitiveFields();
  }

  protected startEditing(action: AccountAction): void {
    if (this.busy()) return;
    this.username = this.account()?.username ?? '';
    this.error.set('');
    this.message.set('');
    this.action.set(action);
    afterNextRender(() => this.dialog().nativeElement.querySelector<HTMLInputElement>('#profile-panel-0 input')?.focus(),
      { injector: this.injector });
  }

  protected stopEditing(): void {
    const action = this.action();
    this.clearSensitiveFields();
    this.action.set(null);
    this.error.set('');
    afterNextRender(() => this.dialog().nativeElement.querySelector<HTMLButtonElement>('#profile-' + action)?.focus(),
      { injector: this.injector });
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
    const saved = this.settings.value();
    const next = { ...saved, ...this.draft, ...patch };
    const keys = Object.keys(saved) as (keyof ProfilePreferences)[];
    this.draft = keys.some(key => saved[key] !== next[key]) ? next : null;
    this.message.set('');
    this.error.set('');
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
