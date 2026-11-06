
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface CreateClubRequest {
  name: string;
  stadiumName: string;
  city: string;
  country: string;
  supportersName: string | null;
  logoId: string;
  homeKitId: string;
  primaryColor: string;
  secondaryColor: string;
  detailColor: string;
}

export interface ClubResponse extends CreateClubRequest {
  id: number;
  balance: number;
}

@Injectable({
  providedIn: 'root',
})
export class ClubApi {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/clubs';

  createClub(data: CreateClubRequest): Observable<ClubResponse> {
    return this.http.post<ClubResponse>(this.apiUrl, data);
  }

  getMyClub(): Observable<ClubResponse | null> {
    return this.http.get<ClubResponse | null>(`${this.apiUrl}/me`);
  }
}
