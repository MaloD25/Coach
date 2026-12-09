import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { CurrentClub } from '../club/current-club';

export interface AuthUser {
  id: number;
  username: string;
  email: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

@Injectable({
  providedIn: 'root',
})
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly currentClub = inject(CurrentClub);
  private readonly apiUrl = '/api/auth';

  register(data: RegisterRequest): Observable<AuthUser> {
    return this.http.post<AuthUser>(`${this.apiUrl}/register`, data);
  }

  login(data: LoginRequest): Observable<AuthUser> {
    return this.http.post<AuthUser>(`${this.apiUrl}/login`, data).pipe(
      tap(user => this.currentClub.resetSession(user.email)),
    );
  }

  getCurrentUser(): Observable<string> {
    return this.http.get(`${this.apiUrl}/me`, {
      responseType: 'text',
    }).pipe(tap({
      next: email => this.currentClub.setUser(email),
      error: () => this.currentClub.resetSession(null),
    }));
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/logout`, {}).pipe(
      tap(() => this.clearLocalSession()),
    );
  }

  clearLocalSession(): void {
    this.currentClub.resetSession(null);
  }

  initializeCsrf(): Observable<void> {
    return this.http.get<void>(`${this.apiUrl}/csrf`);
  }
}
