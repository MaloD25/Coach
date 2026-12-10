
import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { defer, Observable } from 'rxjs';
import { catchError, shareReplay, switchMap, tap, throwError } from 'rxjs';
import { Auth } from '../auth/auth';
import type { PublishedBallonOr } from '../calendar/ballon-or';
import { CurrentClub } from './current-club';
import type { ClubStadium, StadiumDefinition, StadiumLevel } from './stadium-catalog';
import type { StoredClubPalette } from '../../shared/kit/club-palette';
import type { ClubKitCollection, KitOffer, StoredKitPalette } from './club-kits';

export interface CreateClubRequest {
  readonly europeanChoice?:
  | 'NONE'
  | 'CHAMPIONS_LEAGUE'
  | 'EUROPA_LEAGUE';
  name: string;
  stadiumName: string;
  city: string;
  country: string;
  supportersName: string | null;
  logoId: string;
  logoPalette?: StoredClubPalette | null;
  homeKitId: string;
  primaryColor: string;
  secondaryColor: string;
  detailColor: string;
}

export interface ClubResponse extends CreateClubRequest {
  id: number;
  balance: number;
  supportersCount: number;
  stadiumLevel: StadiumLevel;
}
export interface SquadPlayerResponse {
  id: number;
  name: string;
  position: string;
  overallRating: number;
  cardTier: 'TKT' | 'ROOKIE' | 'TITULAIRE' | 'STAR' | 'GOAT';
  clubLogoId?: number | null;
}

export interface TrophySeason {
  readonly seasonId: number;
  readonly startsOn: string;
}

export interface TrophySeasons {
  readonly championsLeague: readonly TrophySeason[];
  readonly europaLeague: readonly TrophySeason[];
  readonly league: readonly TrophySeason[];
  readonly nationalCup: readonly TrophySeason[];
}

export interface HistoricalScorer {
  readonly player: SquadPlayerResponse & { readonly clubLogoId?: number | null };
  readonly goals: number;
}

export interface ClubHistoryResponse {
  readonly stats: {
    readonly seasons: number;
    readonly wins: number;
    readonly goalsFor: number;
    readonly goalsAgainst: number;
  };

  readonly trophies: {
    readonly championsLeague: number;
    readonly europaLeague: number;
    readonly league: number;
    readonly nationalCup: number;
  };

  readonly topScorer: HistoricalScorer | null;

  readonly trophySeasons: TrophySeasons;
}

export type ClubNewsCategory =
  | 'MATCH'
  | 'PERFORMANCE'
  | 'RECORD'
  | 'TROPHY'
  | 'AWARD'
  | 'RECRUITMENT'
  | 'FUN';

export interface ClubNewsScore {
  readonly homeTeam: string;
  readonly awayTeam: string;
  readonly homeGoals: number;
  readonly awayGoals: number;
}

export interface ClubNewsArticle {
  readonly id: string;
  readonly date: string;
  readonly category: ClubNewsCategory;
  readonly title: string;
  readonly description: string;
  readonly score?: ClubNewsScore;
  readonly homeClubLogoId?: number | null;
  readonly awayClubLogoId?: number | null;
  readonly playerAtHome?: boolean | null;
  readonly ballonOr?: PublishedBallonOr;
}

export interface LineupSlot {
  readonly slotIndex: number;
  readonly playerId: number;
}

export type FormationCode =
  | 'F433'
  | 'F4231'
  | 'F442'
  | 'F451'
  | 'F343'
  | 'F352'
  | 'F532'
  | 'F4141';

export type TacticCode =
  | 'HIGH_PRESS'
  | 'COMPACT_DEFENSE'
  | 'WING_PLAY'
  | 'PATIENT_POSSESSION'
  | 'FAST_COUNTER'
  | 'BALANCED';

export interface ClubMatchConfiguration {
  readonly formationCode: FormationCode;
  readonly tacticCode: TacticCode;
}

@Injectable({
  providedIn: 'root',
})
export class ClubApi {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(Auth);
  private readonly currentClub = inject(CurrentClub);
  private readonly apiUrl = '/api/clubs';

  createClub(data: CreateClubRequest): Observable<ClubResponse> {
    return this.http.post<ClubResponse>(this.apiUrl, data).pipe(
      tap(() => this.currentClub.invalidate()),
    );
  }

  getMyClub(): Observable<ClubResponse | null> {
    return this.currentClub.load();
  }

  getStadiumCatalog(): Observable<readonly StadiumDefinition[]> {
    return this.http.get<readonly StadiumDefinition[]>(`${this.apiUrl}/me/stadium/catalog`);
  }

  getMyStadium(): Observable<ClubStadium> {
    return defer(() => {
      const before = this.currentClub.club();
      return this.http.get<ClubStadium>(`${this.apiUrl}/me/stadium`).pipe(
        tap(stadium => this.currentClub.applyShopUpdate(before, {
          balance: stadium.balance, stadiumLevel: stadium.current.level,
        })),
      );
    });
  }

  buyStadiumUpgrade(targetLevel: StadiumLevel): Observable<ClubStadium> {
    return this.purchase<ClubStadium>('stadium/upgrades', { targetLevel },
      stadium => ({ balance: stadium.balance, stadiumLevel: stadium.current.level }));
  }

  getKitCatalog(): Observable<readonly KitOffer[]> {
    return this.http.get<readonly KitOffer[]>(`${this.apiUrl}/me/kits/catalog`);
  }

  getMyKits(): Observable<ClubKitCollection> {
    return defer(() => {
      const before = this.currentClub.club();
      return this.http.get<ClubKitCollection>(`${this.apiUrl}/me/kits`).pipe(
        tap(collection => this.currentClub.applyShopUpdate(before, { balance: collection.balance })),
      );
    });
  }

  buyKit(modelId: KitOffer['id'], palette: StoredKitPalette): Observable<ClubKitCollection> {
    return this.purchase<ClubKitCollection>('kits/purchases', { modelId, palette },
      collection => ({ balance: collection.balance }));
  }

  activateKit(modelId: string): Observable<ClubKitCollection> {
    return defer(() => {
      const clubId = this.currentClub.club()?.id;
      return this.auth.initializeCsrf().pipe(
        switchMap(() => this.http.put<ClubKitCollection>(`${this.apiUrl}/me/kits/active`, { modelId })),
        tap(collection => this.currentClub.applyActiveKit(clubId, collection)),
      );
    }).pipe(shareReplay({ bufferSize: 1, refCount: false }));
  }

  private purchase<T>(path: string, body: object,
    update: (result: T) => { balance: number; stadiumLevel?: StadiumLevel }): Observable<T> {
    return defer(() => {
      const before = this.currentClub.club();
      return this.auth.initializeCsrf().pipe(
        switchMap(() => this.http.post<T>(`${this.apiUrl}/me/${path}`, body)),
        tap(result => {
          if (before && this.currentClub.club()?.id === before.id) {
            if (this.currentClub.club() === before) {
              this.currentClub.applyShopUpdate(before, update(result));
            } else {
              this.currentClub.refresh();
            }
          }
        }),
        catchError((error: unknown) => {
          if (before && this.currentClub.club()?.id === before.id &&
            (!(error instanceof HttpErrorResponse) || error.status === 0 || error.status === 409 ||
              error.status >= 500 || (error.status >= 200 && error.status < 300))) {
            this.currentClub.refresh();
          }
          return throwError(() => error);
        }),
      );
    }).pipe(shareReplay({ bufferSize: 1, refCount: false }));
  }

  getMyHistory(): Observable<ClubHistoryResponse> {
    return this.http.get<ClubHistoryResponse>(
      `${this.apiUrl}/me/history`
    );
  }
  getMyHistoricalScorers(): Observable<HistoricalScorer[]> {
    return this.http.get<HistoricalScorer[]>(
      `${this.apiUrl}/me/history/scorers`
    );
  }

  getMyNews(limit = 20, offset = 0): Observable<readonly ClubNewsArticle[]> {
    return this.http.get<readonly ClubNewsArticle[]>(`${this.apiUrl}/me/news`, {
      params: { limit, offset },
    });
  }

  getMySquad(): Observable<SquadPlayerResponse[] | null> {
    return this.http.get<SquadPlayerResponse[] | null>(`${this.apiUrl}/me/squad`);
  }

  removePlayer(playerId: number): Observable<void> {
    return this.auth.initializeCsrf().pipe(
      switchMap(() =>
        this.http.delete<void>(
          `${this.apiUrl}/me/squad/${playerId}`
        )
      )
    );
  }

  getMyLineup(): Observable<LineupSlot[]> {
    return this.http.get<LineupSlot[]>(`${this.apiUrl}/me/lineup`);
  }

  saveMyLineup(slots: LineupSlot[]): Observable<void> {
    return this.auth.initializeCsrf().pipe(
      switchMap(() =>
        this.http.put<void>(`${this.apiUrl}/me/lineup`, slots)
      )
    );
  }

  getMyMatchConfiguration(): Observable<ClubMatchConfiguration> {
    return this.http.get<ClubMatchConfiguration>(
      `${this.apiUrl}/me/match-configuration`
    );
  }

  saveMyMatchConfiguration(
    configuration: ClubMatchConfiguration
  ): Observable<ClubMatchConfiguration> {
    return this.auth.initializeCsrf().pipe(
      switchMap(() =>
        this.http.put<ClubMatchConfiguration>(
          `${this.apiUrl}/me/match-configuration`,
          configuration
        )
      )
    );
  }
}
