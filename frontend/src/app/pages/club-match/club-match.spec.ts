import { HttpErrorResponse } from '@angular/common/http';
import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, Subject, throwError, type Observable } from 'rxjs';

import type { CareerMatchResult } from '../../core/calendar/career-calendar-api';
import {
  LiveMatchApi,
  type LiveMatchKickoff,
  type LiveMatchProgress,
} from '../../core/calendar/live-match-api';
import { ClubApi } from '../../core/club/club-api';
import { ClubMatch } from './club-match';

const kickoff: LiveMatchKickoff = {
  fixture: {
    matchId: 42,
    competitionCode: 'NATIONAL_CUP',
    competitionName: 'Coupe nationale',
    round: 1,
    scheduledOn: '2026-09-09',
    homeTeam: 'FC Martin',
    awayTeam: 'Union Nord',
    playerAtHome: true,
    homeGoals: null,
    awayGoals: null,
  },
  home: {
    starterIds: [3],
    squad: [
      { id: 3, name: 'Milo Laurent', position: 'BU', overallRating: 85, cardTier: 'TITULAIRE' },
      { id: 12, name: 'Sacha Dubois', position: 'BU', overallRating: 78, cardTier: 'ROOKIE' },
    ],
  },
  away: {
    starterIds: [101],
    squad: [
      { id: 101, name: 'Jules Aubry', position: 'G', overallRating: 80, cardTier: 'TITULAIRE' },
    ],
  },
  minute: 0,
  homeGoals: 0,
  awayGoals: 0,
};

function at(minute: number): LiveMatchProgress {
  const goal = minute >= 17;

  return {
    minute,
    homeGoals: goal ? 1 : 0,
    awayGoals: 0,
    finished: minute === 90,
    events: goal ? [{ minute: 17, type: 'GOAL', side: 'HOME', playerId: 3, incomingPlayerId: null }] : [],
    homeLineup: { starterIds: [3], benchIds: [12], substitutionsRemaining: 5 },
    awayLineup: { starterIds: [101], benchIds: [], substitutionsRemaining: 5 },
  };
}

describe('ClubMatch', () => {
  let fixture: ComponentFixture<ClubMatch>;

  const live = {
    start: vi.fn((_matchId: number) => of(kickoff)),
    getProgress: vi.fn((_matchId: number) => of(at(0))),
    advance: vi.fn((_matchId: number, minute: number) => of(at(minute))),
    substitute: vi.fn(),
    finish: vi.fn((_matchId: number): Observable<CareerMatchResult> => of({
      matchId: 42, round: 1, homeGoals: 1, awayGoals: 0, homePenalties: null, awayPenalties: null,
    })),
  };

  beforeEach(async () => {
    vi.clearAllMocks();

    await TestBed.configureTestingModule({
      imports: [ClubMatch],
      providers: [
        provideRouter([]),
        { provide: LiveMatchApi, useValue: live },
        { provide: ClubApi, useValue: { getMyClub: () => of({ name: 'FC Martin', logoId: 'lion' }) } },
      ],
    }).compileComponents();

    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
  });

  afterEach(() => {
    fixture?.destroy();
    vi.useRealTimers();
  });

  function open(): ClubMatch {
    const route = TestBed.inject(ActivatedRoute);

    vi.spyOn(route.snapshot, 'paramMap', 'get')
      .mockReturnValue(convertToParamMap({ matchId: '42' }));

    fixture = TestBed.createComponent(ClubMatch);
    fixture.detectChanges();

    return fixture.componentInstance;
  }

  it('reprend à la minute sauvegardée sans avancer le match', () => {
    live.getProgress.mockReturnValueOnce(of(at(25)));
    const component = open();

    expect(live.start).toHaveBeenCalledWith(42);
    expect(live.getProgress).toHaveBeenCalledWith(42);
    expect(component.minute()).toBe(25);
    expect(component.paused()).toBe(true);

    vi.advanceTimersByTime(3000);
    expect(live.advance).not.toHaveBeenCalled();
  });

  it('avance en ×4 et n’envoie qu’une requête tant que le serveur répond', () => {
    const component = open();
    component.setSpeed(4);

    const response = new Subject<LiveMatchProgress>();
    live.advance.mockReturnValueOnce(response);
    vi.advanceTimersByTime(3000);

    expect(live.advance).toHaveBeenCalledTimes(1);
    expect(live.advance).toHaveBeenCalledWith(42, 4);

    response.next(at(20));
    response.complete();
    fixture.detectChanges();

    expect(component.minute()).toBe(20);
    expect(component.homeGoals()).toBe(1);
    expect(component.homeHighlight()?.text).toBe('Milo Laurent marque !');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Milo Laurent marque !');
  });

  it('actualise le onze après un remplacement sans mettre le match en pause', () => {
    const component = open();

    live.substitute.mockReturnValueOnce(of({
      ...at(0),
      events: [{
        minute: 0,
        side: 'HOME',
        type: 'SUBSTITUTION',
        playerId: 3,
        incomingPlayerId: 12,
      }],
      homeLineup: {
        starterIds: [12],
        benchIds: [],
        substitutionsRemaining: 4,
      },
    } satisfies LiveMatchProgress));

    component.toggleReplacements();
    expect(component.paused()).toBe(false);

    component.substitute('3', '12');

    expect(live.substitute).toHaveBeenCalledWith(42, {
      expectedMinute: 0,
      outgoingPlayerId: 3,
      incomingPlayerId: 12,
    });
    expect(component.myLineup().starters[0].name).toBe('Sacha Dubois');
    expect(component.myLineup().bench).toHaveLength(0);
    expect(component.myLineup().substitutionsRemaining).toBe(4);
    expect(component.paused()).toBe(false);

    vi.advanceTimersByTime(1000);
    expect(live.advance).toHaveBeenCalledWith(42, 1);
  });

  it('n’affiche le résultat final qu’après confirmation du serveur', () => {
    const component = open();
    const publication = new Subject<CareerMatchResult>();

    live.advance.mockReturnValueOnce(of({ ...at(90), homeGoals: 1, awayGoals: 1 }));
    live.finish.mockReturnValueOnce(publication);

    component.skipToResult();

    expect(live.advance).toHaveBeenCalledWith(42, 90);
    expect(live.finish).toHaveBeenCalledWith(42);
    expect(component.finished()).toBe(false);

    publication.next({
      matchId: 42, round: 1, homeGoals: 1, awayGoals: 1, homePenalties: 4, awayPenalties: 3,
    });
    publication.complete();
    fixture.detectChanges();

    expect(component.finished()).toBe(true);
    expect(component.shootout()).toEqual({ home: 4, away: 3 });
    expect(component.cupOutcome()).toBe('Qualifié');
  });

  it('réessaie la publication sans resimuler les 90 minutes', () => {
    const component = open();

    live.finish.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));

    component.skipToResult();

    expect(component.minute()).toBe(90);
    expect(component.finished()).toBe(false);
    expect(component.actionError()).toContain('Réessaie');

    component.skipToResult();

    expect(component.finished()).toBe(true);
    expect(live.advance).toHaveBeenCalledTimes(1);
    expect(live.finish).toHaveBeenCalledTimes(2);
  });
});