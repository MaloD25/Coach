import { HttpClient } from '@angular/common/http';
import { Injectable, Injector, inject } from '@angular/core';
import { Observable, switchMap } from 'rxjs';

export type MatchSpeed = 1 | 2 | 4;

export interface ProfileAccount {
  username: string;
  email: string;
  createdAt: string;
}

export interface ProfilePreferences {
  matchSpeed: MatchSpeed;
  ballonOrAnimation: boolean;
  reducedMotion: boolean;
  confirmQuickSimulation: boolean;
  packNotifications: boolean;
}

@Injectable({ providedIn: 'root' })
export class ProfileApi {
  private readonly injector = inject(Injector);
  private readonly url = '/api/profile';

  private get http(): HttpClient {
    return this.injector.get(HttpClient);
  }

  account() {
    return this.http.get<ProfileAccount>(this.url);
  }

  preferences() {
    return this.http.get<ProfilePreferences>(this.url + '/preferences');
  }

  rename(username: string) {
    return this.withCsrf(() => this.http.put<ProfileAccount>(this.url + '/username', { username }));
  }

  changePassword(currentPassword: string, newPassword: string) {
    return this.withCsrf(() => this.http.put<void>(this.url + '/password', { currentPassword, newPassword }));
  }

  deleteAccount(currentPassword: string) {
    return this.withCsrf(() => this.http.delete<void>(this.url, { body: { currentPassword, confirmed: true } }));
  }

  savePreferences(preferences: ProfilePreferences) {
    return this.withCsrf(() => this.http.put<ProfilePreferences>(this.url + '/preferences', preferences));
  }

  private withCsrf<T>(command: () => Observable<T>) {
    return this.http.get<void>('/api/auth/csrf').pipe(switchMap(command));
  }
}
