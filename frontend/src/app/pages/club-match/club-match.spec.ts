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

  it('identifie les titulaires adverses avec leurs notes', () => {
    const component = open();

    const opponent = component.opponentTeam();

    expect(opponent).not.toBeNull();
    expect(opponent?.name).toBe('Union Nord');

    expect(opponent?.starters).toHaveLength(1);

    expect(opponent?.starters[0]).toEqual(
      expect.objectContaining({
        id: 101,
        name: 'Jules Aubry',
        position: 'G',
        overallRating: 80,
      })
    );

    expect(opponent?.averageRating).toBe(80);
  });

  it('ouvre la composition adverse et restaure la pause', () => {
    const component = open();

    const dialog = (fixture.nativeElement as HTMLElement)
      .querySelector('.opponent-dialog') as HTMLDialogElement;

    // Simuler le comportement natif du dialogue dans jsdom.
    dialog.showModal = vi.fn(() => {
      dialog.setAttribute('open', '');
    });

    dialog.close = vi.fn(() => {
      dialog.removeAttribute('open');
      dialog.dispatchEvent(new Event('close'));
    });

    const button = (fixture.nativeElement as HTMLElement)
      .querySelector('.opponent-button') as HTMLButtonElement;

    expect(component.paused()).toBe(false);

    button.click();
    fixture.detectChanges();

    expect(dialog.showModal).toHaveBeenCalledOnce();
    expect(component.paused()).toBe(true);

    expect(dialog.textContent).toContain('Union Nord');
    expect(dialog.textContent).toContain('Jules Aubry');
    expect(dialog.textContent).toContain('80');

    dialog.close();
    fixture.detectChanges();

    expect(component.paused()).toBe(false);
  });

  it('privilégie un buteur face à un gardien avec quatre arrêts', () => {
    const component = open();

    live.advance.mockReturnValueOnce(of({
      ...at(90),
      events: [
        {
          minute: 17,
          type: 'GOAL',
          side: 'HOME',
          playerId: 3,
          incomingPlayerId: null,
        },
        ...[8, 24, 50, 78].map(minute => ({
          minute,
          type: 'SAVE' as const,
          side: 'AWAY' as const,
          playerId: 101,
          incomingPlayerId: null,
        })),
      ],
    }));

    component.skipToResult();

    expect(component.finished()).toBe(true);
    expect(component.manOfTheMatch()?.player.id).toBe(3);
    expect(component.manOfTheMatch()?.player.name)
      .toBe('Milo Laurent');
  });


  it('affiche les séquences radio sans créer de faux temps forts', () => {

    live.start.mockReturnValueOnce(of({
      ...kickoff,
      tacticCode: 'COMPACT_DEFENSE',

      home: {
        ...kickoff.home,
        starterIds: [3, 10, 11],
        squad: [
          ...kickoff.home.squad,
          {
            id: 10,
            name: 'Rüdiger',
            position: 'DC',
            overallRating: 88,
            cardTier: 'STAR',
          },
          {
            id: 11,
            name: 'Vitinha',
            position: 'MC',
            overallRating: 87,
            cardTier: 'STAR',
          },
        ],
      },
    }));


    live.advance.mockReturnValueOnce(of({
      ...at(30),
      homeGoals: 0,
      events: [],
    }));


    const component = open();

    vi.advanceTimersByTime(1000);
    fixture.detectChanges();

    const radioComments = component.commentary()
      .filter(event => event.kind === 'radio');

    expect(radioComments.length).toBeGreaterThan(0);

    // Les commentaires radio ne déclenchent pas de carte.
    expect(component.homeHighlight()).toBeUndefined();
    expect(component.awayHighlight()).toBeUndefined();

    // Le nouveau récit apparaît dans l'interface.
    const element = fixture.nativeElement as HTMLElement;

    expect(
      element.querySelectorAll('.feed-item[data-kind="radio"]').length
    ).toBeGreaterThan(0);
  });

  it('continue le match pendant le temps additionnel', () => {

    live.start.mockReturnValueOnce(of({
      ...kickoff,
      endMinute: 96,
    }));

    live.getProgress.mockReturnValueOnce(of({
      ...at(90),
      finished: false,
    }));

    live.advance.mockReturnValueOnce(of({
      ...at(91),
      finished: false,
    }));

    const component = open();

    expect(component.endMinute()).toBe(96);
    expect(component.paused()).toBe(true);

    component.togglePause();

    vi.advanceTimersByTime(1000);
    fixture.detectChanges();

    expect(live.advance).toHaveBeenCalledWith(42, 91);
    expect(component.minute()).toBe(91);
    expect(component.formatMatchMinute(91)).toBe('90+1′');

    // Aucun résultat officiel avant la vraie fin.
    expect(live.finish).not.toHaveBeenCalled();
  });

  it('passe au résultat après le temps additionnel', () => {

    live.start.mockReturnValueOnce(of({
      ...kickoff,
      endMinute: 96,
    }));

    live.getProgress.mockReturnValueOnce(of({
      ...at(90),
      finished: false,
    }));

    live.advance.mockReturnValueOnce(of({
      ...at(96),
      finished: true,
    }));

    const component = open();

    component.skipToResult();

    expect(live.advance).toHaveBeenCalledWith(42, 96);
    expect(live.finish).toHaveBeenCalledWith(42);
    expect(component.finished()).toBe(true);
  });


});