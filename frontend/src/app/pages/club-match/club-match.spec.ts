import { RouterTestingHarness } from '@angular/router/testing';
import { By } from '@angular/platform-browser';
import { routes } from '../../app.routes';
import { HttpErrorResponse } from '@angular/common/http';
import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, Subject, throwError, type Observable } from 'rxjs';

import { CareerCalendarApi, type CareerMatchResult } from '../../core/calendar/career-calendar-api';
import {
  LiveMatchApi,
  type KickDirection,
  type LiveMatchKickoff,
  type LiveMatchProgress,
  type ShootoutKick,
} from '../../core/calendar/live-match-api';
import { ClubApi } from '../../core/club/club-api';
import { ProfileSettings } from '../../core/profile/profile-settings';
import { ClubMatch } from './club-match';

import type {
  EuropaLeagueView,
} from '../../core/calendar/champions-league';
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
  const calendar = {
    getChampionsLeague:
      vi.fn<CareerCalendarApi['getChampionsLeague']>(),

    getEuropaLeague:
      vi.fn<CareerCalendarApi['getEuropaLeague']>(),
  };
  const live = {
    start: vi.fn((_matchId: number) => of(kickoff)),
    getProgress: vi.fn((_matchId: number) => of(at(0))),
    advance: vi.fn((_matchId: number, minute: number) => of(at(minute))),
    playKick: vi.fn<LiveMatchApi['playKick']>(),
    substitute: vi.fn(),
    finish: vi.fn((_matchId: number): Observable<CareerMatchResult> => of({
      matchId: 42, round: 1, homeGoals: 1, awayGoals: 0, homePenalties: null, awayPenalties: null,
    })),
  };

  beforeEach(async () => {
    for (const request of Object.values(live)) request.mockReset();
    calendar.getChampionsLeague.mockReset();
    calendar.getChampionsLeague.mockReturnValue(of(null));

    calendar.getEuropaLeague.mockReset();
    calendar.getEuropaLeague.mockReturnValue(of(null));
    await TestBed.configureTestingModule({
      imports: [ClubMatch],
      providers: [
        provideRouter([{
          path: 'club/match/:matchId',
          loadComponent: routes.find(route => route.path === 'club/match/:matchId')!.loadComponent,
        }]),
        { provide: LiveMatchApi, useValue: live },
        {
          provide: CareerCalendarApi,
          useValue: calendar,
        },
        { provide: ClubApi, useValue: { getMyMatchConfiguration: () => of({ formationCode: 'F433' }), getMyClub: () => of({ name: 'FC Martin', logoId: 'lion' }) } },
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

  it('détruit le direct précédent et ignore sa réponse lors du changement de match', async () => {
    const pending = new Subject<LiveMatchProgress>();
    live.advance.mockReturnValueOnce(pending);
    live.start.mockImplementation(id => of({ ...kickoff, fixture: { ...kickoff.fixture, matchId: id } }));
    const harness = await RouterTestingHarness.create('/club/match/42');
    vi.advanceTimersByTime(1000);
    expect(pending.observed).toBe(true);
    await harness.navigateByUrl('/club/match/43');
    expect(live.start).toHaveBeenLastCalledWith(43);
    expect(pending.observed).toBe(false);
    pending.next(at(90));
    vi.advanceTimersByTime(1000);
    expect(live.advance.mock.calls).toEqual([[42, 1], [43, 1]]);
    expect(live.finish).not.toHaveBeenCalled();
  });

  it('suspend le direct à l’ouverture du profil jusqu’à la reprise explicite', () => {
    const match = open();
    match.setSpeed(2);
    const navbar = fixture.debugElement.query(By.css('app-private-navbar'));
    navbar.triggerEventHandler('profileOpened');
    navbar.triggerEventHandler('profileOpened');
    vi.advanceTimersByTime(2000);
    expect(live.advance).not.toHaveBeenCalled();
    expect(match.paused()).toBe(true);
    match.togglePause();
    vi.advanceTimersByTime(1000);
    expect(live.advance).toHaveBeenCalledWith(42, 2);
  });

  it.each([17, 91])('conserve la pause après une réponse en vol à la minute %i', minute => {
    const pending = new Subject<LiveMatchProgress>();
    live.advance.mockReturnValueOnce(pending);
    const match = open();
    vi.advanceTimersByTime(1000);
    match.pauseForProfile();
    pending.next({ ...at(minute), endMinute: 120 });
    pending.complete();
    match.pauseForProfile();
    vi.advanceTimersByTime(2000);
    expect(match.minute()).toBe(minute);
    expect(match.paused()).toBe(true);
    expect(live.advance).toHaveBeenCalledTimes(1);
    expect(match.homeGoals()).toBe(1);
    expect(match.awayGoals()).toBe(0);
    expect(pending.observed).toBe(false);
  });

  it('conserve la pause du profil pendant les remplacements', () => {
    const match = open();
    match.toggleReplacements();
    match.pauseForProfile();
    match.toggleReplacements();
    vi.advanceTimersByTime(2000);
    expect(live.advance).not.toHaveBeenCalled();
    expect(match.paused()).toBe(true);
  });

  it.each(['tirs', 'publication'])('ne rejoue aucune commande pendant %s', phase => {
    live.getProgress.mockReturnValueOnce(of(phase === 'tirs' ? penalties() : at(90)));
    live.finish.mockReturnValueOnce(new Subject<CareerMatchResult>());
    const match = open();
    const paused = match.paused();
    match.pauseForProfile();
    vi.advanceTimersByTime(2000);
    expect(match.paused()).toBe(paused);
    expect(live.advance).not.toHaveBeenCalled();
    expect(live.playKick).not.toHaveBeenCalled();
    expect(live.finish).toHaveBeenCalledTimes(phase === 'tirs' ? 0 : 1);
  });

  function penalties(kicks: readonly ShootoutKick[] = [], complete = false): LiveMatchProgress {
    const home = kicks.length % 2 === 0;
    return {
      ...at(90), phase: complete ? 'READY_TO_FINISH' : 'SHOOTOUT', finished: complete,
      shootout: {
        home: kicks.filter(kick => kick.side === 'HOME' && kick.outcome === 'GOAL').length,
        away: kicks.filter(kick => kick.side === 'AWAY' && kick.outcome === 'GOAL').length,
        kicks,
        nextKick: complete ? null : {
          index: kicks.length, side: home ? 'HOME' : 'AWAY', choice: home ? 'SHOT' : 'DIVE',
          takerId: home ? 3 : 101, goalkeeperId: home ? 101 : 12,
        },
      },
    };
  }

  const kick = (index: number, shot: KickDirection = 'CENTER', outcome: ShootoutKick['outcome'] = 'GOAL'): ShootoutKick => ({
    index, side: index % 2 === 0 ? 'HOME' : 'AWAY', takerId: index % 2 === 0 ? 3 : 101,
    goalkeeperId: index % 2 === 0 ? 101 : 12, shot, dive: 'BOTTOM_RIGHT', outcome,
  });

  function aim(direction: KickDirection) {
    return (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(`[data-direction="${direction}"]`)!;
  }

  describe('Choix de la zone de tir', () => {
    let request: Subject<LiveMatchProgress>;

    // Le premier rendu charge les styles du match dans jsdom avant les interactions.
    beforeEach(() => {
      vi.spyOn(TestBed.inject(ProfileSettings), 'reducedMotion').mockReturnValue(true);
      live.getProgress.mockReturnValueOnce(of(penalties()));
      request = new Subject<LiveMatchProgress>();
      live.playKick.mockReturnValueOnce(request);
      open();
    });

    it.each<KickDirection>(['TOP_LEFT', 'TOP_RIGHT', 'BOTTOM_LEFT', 'BOTTOM_RIGHT', 'CENTER'])(
      'poste la zone %s, bloque le double clic et suit le prochain tour serveur', direction => {
        expect(fixture.nativeElement.querySelector('.skip-button')).toBeNull();
        expect(fixture.nativeElement.querySelector('.keeper app-player-card')).not.toBeNull();
        expect(fixture.nativeElement.querySelector('.shooter-card[data-coach-theme="master"]')).toBeTruthy();
        expect(fixture.nativeElement.querySelector('.shooter-card').textContent).toContain('Milo Laurent');
        expect(fixture.nativeElement.querySelector('.turn-status').textContent).toContain('À toi de tirer');
        aim(direction).click();
        aim(direction).click();
        expect(live.playKick).toHaveBeenCalledExactlyOnceWith(42, 0, direction);
        request.next(penalties([kick(0, direction)]));
        request.complete();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector('.turn-status').textContent).toContain('À toi de plonger');
        expect(fixture.nativeElement.querySelector('.in-motion')).toBeNull();
        expect(fixture.nativeElement.querySelector('.last-kick').textContent).toContain('But');
        expect(live.advance).not.toHaveBeenCalled();
        expect(live.finish).not.toHaveBeenCalled();
      },
    );
  });

  it('arrête le passage au résultat au début de la séance', () => {
    live.advance.mockReturnValueOnce(of(penalties()));
    const match = open();
    match.skipToResult();
    fixture.detectChanges();
    vi.advanceTimersByTime(3000);
    expect(live.advance).toHaveBeenCalledExactlyOnceWith(42, 90);
    expect(live.finish).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('app-live-shootout-scene')).not.toBeNull();
  });

  it('reprend en mort subite sans animation des tirs passés', () => {
    live.getProgress.mockReturnValueOnce(of(penalties(Array.from({ length: 10 }, (_, index) => kick(index)))));
    open();
    expect(fixture.nativeElement.querySelector('.shootout-header').textContent).toContain('Mort subite');
    expect(fixture.nativeElement.querySelectorAll('.attempt[data-outcome="GOAL"]')).toHaveLength(10);
    expect(fixture.nativeElement.querySelector('.in-motion')).toBeNull();
    expect(live.playKick).not.toHaveBeenCalled();
  });

  it('relit le serveur après une erreur et reprend sans rejouer le tir enregistré', () => {
    live.getProgress.mockReturnValueOnce(of(penalties()))
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })))
      .mockReturnValueOnce(of(penalties([kick(0)])));
    live.playKick.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })));
    open();
    aim('CENTER').click();
    fixture.detectChanges();
    aim('TOP_LEFT').click();
    expect(live.playKick).toHaveBeenCalledTimes(1);
    const retry = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
      .find(button => button.textContent.includes('Recharger la séance'))!;
    retry.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.turn-status').textContent).toContain('À toi de plonger');
    expect(fixture.nativeElement.querySelector('.in-motion')).toBeNull();
    expect(live.getProgress).toHaveBeenCalledTimes(3);
  });

  it('attend l’animation du dernier tir, puis peut reprendre une finalisation échouée', () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
    const previous = [kick(0), kick(1, 'CENTER', 'MISS'), kick(2), kick(3, 'CENTER', 'SAVED'), kick(4)];
    live.getProgress.mockReturnValueOnce(of(penalties(previous)));
    live.playKick.mockReturnValueOnce(of(penalties([...previous, kick(5, 'TOP_LEFT', 'SAVED')], true)));
    live.finish.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })));
    const match = open();
    aim('BOTTOM_RIGHT').click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.in-motion')?.getAttribute('data-outcome')).toBe('SAVED');
    expect(live.finish).not.toHaveBeenCalled();
    vi.advanceTimersByTime(620);
    fixture.detectChanges();
    expect(live.finish).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.querySelectorAll('.pending')).toHaveLength(0);
    const retry = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'))
      .find(button => button.textContent.includes('Réessayer l’enregistrement'))!;
    retry.click();
    fixture.detectChanges();
    expect(live.finish).toHaveBeenCalledTimes(2);
    expect(live.playKick).toHaveBeenCalledTimes(1);
    expect(match.finished()).toBe(true);
  });

  it('applique la vitesse du profil et confirme le passage au résultat avant toute commande', () => {
    const settings = TestBed.inject(ProfileSettings);
    vi.spyOn(settings, 'value').mockReturnValue({ ...settings.value(), matchSpeed: 4, confirmQuickSimulation: true });
    const match = open();
    expect(match.speed()).toBe(4);
    match.setSpeed(2);
    expect(match.speed()).toBe(2);
    const dialog = fixture.nativeElement.querySelector('dialog[aria-labelledby="quick-confirm-title"]') as HTMLDialogElement;
    const show = vi.fn();
    dialog.showModal = show;
    dialog.close = vi.fn();
    fixture.nativeElement.querySelector('.skip-button').click();
    expect(show).toHaveBeenCalledOnce();
    expect(live.advance).not.toHaveBeenCalled();
    dialog.querySelector<HTMLButtonElement>('button[type="button"]')!.click();
    expect(live.advance).toHaveBeenCalledWith(42, 90);
  });

  it.each([
    ['PILOT_LEAGUE', 'competition-league'],
    ['NATIONAL_CUP', 'competition-cup'],
    ['CHAMPIONS_LEAGUE', 'competition-c1'],
    ['EUROPA_LEAGUE', 'competition-c3'],
    ['UNKNOWN', 'competition-neutral'],
    ['', 'competition-neutral'],
  ])('habille le direct selon le code de la session %s', (competitionCode, theme) => {
    live.start.mockReturnValueOnce(of({
      ...kickoff,
      fixture: { ...kickoff.fixture, competitionCode, competitionName: 'Rencontre du club' },
    }));

    open();

    expect(fixture.nativeElement.matches(`.match-live.${theme}`)).toBe(true);
    expect(fixture.nativeElement.querySelector('.fixture-meta img')?.getAttribute('alt')).toBe('Rencontre du club');
  });

  it('applique le thème dès le démarrage de la session et repart du thème neutre au match suivant', () => {
    const firstKickoff = new Subject<LiveMatchKickoff>();
    const progress = new Subject<LiveMatchProgress>();
    live.start.mockReturnValueOnce(firstKickoff);
    live.getProgress.mockReturnValueOnce(progress);

    const firstMatch = open();
    expect(fixture.nativeElement.classList.contains('competition-neutral')).toBe(true);
    expect(live.getProgress).not.toHaveBeenCalled();

    firstKickoff.next({ ...kickoff, fixture: { ...kickoff.fixture, competitionCode: 'EUROPA_LEAGUE' } });
    fixture.detectChanges();
    expect(fixture.nativeElement.classList.contains('competition-c3')).toBe(true);
    expect(fixture.nativeElement.querySelector('.scoreboard')).toBeNull();
    expect(live.getProgress).toHaveBeenCalledExactlyOnceWith(42);
    expect(calendar.getEuropaLeague).not.toHaveBeenCalled();

    progress.next(at(17));
    fixture.detectChanges();
    expect(firstMatch.paused()).toBe(true);
    expect(fixture.nativeElement.matches('.match-live.competition-c3')).toBe(true);
    expect(fixture.nativeElement.querySelector('.score-numbers')?.textContent).toContain('1 – 0');
    fixture.destroy();

    const secondKickoff = new Subject<LiveMatchKickoff>();
    live.start.mockReturnValueOnce(secondKickoff);
    open();
    expect(fixture.nativeElement.classList.contains('competition-neutral')).toBe(true);
    expect(fixture.nativeElement.classList.contains('competition-c3')).toBe(false);

    secondKickoff.next(kickoff);
    fixture.detectChanges();
    expect(fixture.nativeElement.matches('.match-live.competition-cup')).toBe(true);
    expect(fixture.nativeElement.classList.contains('competition-c3')).toBe(false);
  });

  it.each([
    {
      competitionCode: 'CHAMPIONS_LEAGUE',
      competitionName: 'Ligue des champions',
      theme: 'competition-c1',
    },
    {
      competitionCode: 'EUROPA_LEAGUE',
      competitionName: 'Ligue Europa',
      theme: 'competition-c3',
    },
  ])(
    'reprend une prolongation et affiche les tirs au but en $competitionName',
    ({ competitionCode, competitionName, theme }) => {

      live.start.mockReturnValueOnce(of({
        ...kickoff,
        endMinute: 96,

        fixture: {
          ...kickoff.fixture,
          competitionCode,
          competitionName,
          round: 13,
        },
      }));

      live.getProgress.mockReturnValueOnce(of({
        ...at(114),
        endMinute: 126,
      }));

      live.advance.mockReturnValueOnce(of({
        ...at(126),
        endMinute: 126,
        finished: true,
      }));

      live.finish.mockReturnValueOnce(of({
        matchId: 42,
        round: 13,
        homeGoals: 1,
        awayGoals: 1,
        homePenalties: 4,
        awayPenalties: 3,
      }));

      const component = open();

      expect(component.paused()).toBe(true);
      expect(component.endMinute()).toBe(126);
      expect(fixture.nativeElement.matches(`.match-live.${theme}`)).toBe(true);

      expect(component.formatMatchMinute(114))
        .toBe('108′');

      const page: HTMLElement = fixture.nativeElement;
      const meta = page.querySelector('.fixture-meta')!;
      expect(meta.querySelector('img')?.alt).toBe(competitionName);
      expect(meta.querySelector('.fixture-title')?.textContent?.trim()).toBe('Finale');
      expect(page.querySelector('#live-commentary')?.textContent).toBe('Commentaires en direct');
      expect(page.textContent).not.toContain('Le fil de la rencontre');

      expect(fixture.nativeElement.textContent)
        .toContain('Prolongations');

      component.skipToResult();
      fixture.detectChanges();

      expect(live.advance)
        .toHaveBeenCalledWith(42, 126);

      expect(live.finish)
        .toHaveBeenCalledOnce();

      expect(fixture.nativeElement.textContent)
        .toContain('Tirs au but 4 – 3');
      expect(fixture.nativeElement.classList.contains(theme)).toBe(true);

      expect(calendar.getChampionsLeague)
        .toHaveBeenCalledTimes(
          competitionCode === 'CHAMPIONS_LEAGUE'
            ? 2 : 0
        );

      expect(calendar.getEuropaLeague)
        .toHaveBeenCalledTimes(
          competitionCode === 'EUROPA_LEAGUE'
            ? 2 : 0
        );
    }
  );

  it('affiche le cumul de Ligue Europa et la qualification officielle', () => {

    const player = {
      position: 0,
      teamId: 1,
      teamName: 'FC Martin',
      playerControlled: true,
      played: 0,
      wins: 0,
      draws: 0,
      losses: 0,
      goalsFor: 0,
      goalsAgainst: 0,
      goalDifference: 0,
      points: 0,
    };

    const opponent = {
      ...player,
      teamId: 2,
      teamName: 'Union Nord',
      playerControlled: false,
    };

    const firstLeg = {
      id: 41,
      round: 7,
      date: '2026-09-10',
      slot: 1,
      home: 2,
      away: 1,
      homeGoals: 2,
      awayGoals: 1,
      homeExtra: null,
      awayExtra: null,
      homePenalties: null,
      awayPenalties: null,
    };

    const returnLeg = {
      ...firstLeg,
      id: 42,
      round: 8,
      date: '2026-09-17',
      home: 1,
      away: 2,
      homeGoals: null,
      awayGoals: null,
    };

    const view: EuropaLeagueView = {
      plan: {
        competitionId: 2,
        participants: [],
        matchdays: [
          {
            round: 7,
            phase: 'ROUND_OF_16',
            leg: 1,
            date: firstLeg.date,
          },
          {
            round: 8,
            phase: 'ROUND_OF_16',
            leg: 2,
            date: returnLeg.date,
          },
        ],
      },

      extraLeagueId: 135,

      teams: [
        {
          id: 1,
          name: player.teamName,
          playerControlled: true,
          clubLogoId: null,
        },
        {
          id: 2,
          name: opponent.teamName,
          playerControlled: false,
          clubLogoId: null,
        },
      ],

      results: [firstLeg, returnLeg],
      nextMatch: returnLeg,

      knockout: {
        champion: null,
        ties: [{
          round: 'ROUND_OF_16',
          slot: 1,

          matches: [
            {
              key: {
                round: 'ROUND_OF_16',
                slot: 1,
                leg: 1,
              },
              home: opponent,
              away: player,
            },
            {
              key: {
                round: 'ROUND_OF_16',
                slot: 1,
                leg: 2,
              },
              home: player,
              away: opponent,
            },
          ],

          aggregate: null,
          winner: null,
        }],
      },
    };

    const completedView: EuropaLeagueView = {
      ...view,

      nextMatch: null,

      results: [
        firstLeg,
        {
          ...returnLeg,
          homeGoals: 2,
          awayGoals: 0,
        },
      ],

      knockout: {
        champion: null,
        ties: [{
          ...view.knockout.ties[0],
          aggregate: {
            homeGoals: 3,
            awayGoals: 2,
          },
          winner: player,
        }],
      },
    };

    calendar.getEuropaLeague
      .mockReturnValueOnce(of(view))
      .mockReturnValueOnce(of(completedView));

    live.start.mockReturnValueOnce(of({
      ...kickoff,

      fixture: {
        ...kickoff.fixture,
        competitionCode: 'EUROPA_LEAGUE',
        competitionName: 'Ligue Europa',
        round: 8,
        scheduledOn: returnLeg.date,
      },
    }));

    live.getProgress.mockReturnValueOnce(of(at(0)));

    live.advance.mockReturnValueOnce(of({
      ...at(90),
      homeGoals: 2,
      awayGoals: 0,
      finished: true,
    }));

    live.finish.mockReturnValueOnce(of({
      matchId: 42,
      round: 8,
      homeGoals: 2,
      awayGoals: 0,
      homePenalties: null,
      awayPenalties: null,
    }));

    const component = open();

    expect(fixture.nativeElement.textContent)
      .toContain('Cumul en direct · 1 – 2');

    expect(component.cupOutcome()).toBe('');

    component.skipToResult();
    fixture.detectChanges();

    expect(component.finished()).toBe(true);

    expect(component.cupOutcome())
      .toBe('Qualifié');

    expect(fixture.nativeElement.textContent)
      .toContain('Cumul · 3 – 2');

    expect(fixture.nativeElement.textContent)
      .toContain('Résultat final · Qualifié');

    expect(calendar.getEuropaLeague)
      .toHaveBeenCalledTimes(2);

    expect(calendar.getChampionsLeague)
      .not.toHaveBeenCalled();
  });

  it('termine les prolongations lorsqu’elles sont déclenchées par le serveur pendant le saut au résultat', () => {
    live.start.mockReturnValueOnce(of({
      ...kickoff, endMinute: 96, fixture: {
        ...kickoff.fixture, competitionCode: 'CHAMPIONS_LEAGUE', competitionName: 'Ligue des champions', round: 8,
      },
    }));
    live.advance.mockReturnValueOnce(of({ ...at(96), endMinute: 126, finished: false }))
      .mockReturnValueOnce(of({ ...at(126), endMinute: 126, finished: true }));

    open().skipToResult();

    expect(live.advance.mock.calls).toEqual([[42, 96], [42, 126]]);
    expect(live.finish).toHaveBeenCalledOnce();
  });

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

  it('rend le focus au bouton de remplacement au retour au direct', () => {
    open();
    const page = fixture.nativeElement as HTMLElement;
    const trigger = page.querySelector<HTMLButtonElement>('.substitutions button')!;
    trigger.click();
    fixture.detectChanges();
    const drawer = page.querySelector<HTMLElement>('#match-replacements')!;
    expect(document.activeElement).toBe(drawer);
    drawer.querySelector<HTMLButtonElement>('.compact-return')!.click();
    fixture.detectChanges();
    expect(drawer.hidden).toBe(true);
    expect(document.activeElement).toBe(trigger);
    expect(live.substitute).not.toHaveBeenCalled();
  });

  it('sélectionne le titulaire par son maillot sans valider le changement', () => {
    const component = open();
    component.toggleReplacements();
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    page.querySelector<HTMLElement>('.pitch-choice .shirt')!.click();
    fixture.detectChanges();
    expect(page.querySelector<HTMLInputElement>('[name="outgoing"]:checked')?.value).toBe('3');
    expect(live.substitute).not.toHaveBeenCalled();
  });

  it('conserve le titulaire confirmé à la reprise sans événement de changement', () => {
    const reserve = { ...kickoff.home.squad[1], id: 13, name: 'Paul Martin' };
    live.start.mockReturnValueOnce(of({
      ...kickoff, home: { ...kickoff.home, squad: [...kickoff.home.squad, reserve] },
    }));
    live.getProgress.mockReturnValueOnce(of({
      ...at(12),
      homeLineup: { starterIds: [12], benchIds: [13], substitutionsRemaining: 4 },
    }));
    const component = open();
    component.toggleReplacements();
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector<HTMLInputElement>('.pitch-choice input')?.value).toBe('12');
    expect(page.querySelector('[name="outgoing"][value="3"]')).toBeNull();
    expect(live.substitute).not.toHaveBeenCalled();
  });

  it('ferme le sélecteur après un choix de vitesse sans avancer la simulation', () => {
    const component = open();
    const page = fixture.nativeElement as HTMLElement;
    const toggle = page.querySelector<HTMLButtonElement>('.speed-toggle')!;
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    page.querySelector<HTMLButtonElement>('.speed-button:last-child')!.click();
    fixture.detectChanges();
    expect(component.speed()).toBe(4);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(live.advance).not.toHaveBeenCalled();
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

    fixture.detectChanges();
    const panel = (fixture.nativeElement as HTMLElement).querySelector('#match-replacements')!;
    const confirm = panel.querySelector<HTMLButtonElement>('.replacement-submit')!;
    expect(confirm.disabled).toBe(true);
    panel.querySelector<HTMLInputElement>('input[name="outgoing"][value="3"]')!.click();
    fixture.detectChanges();
    expect(confirm.disabled).toBe(true);
    panel.querySelector<HTMLInputElement>('input[name="incoming"][value="12"]')!.click();
    fixture.detectChanges();
    expect(live.substitute).not.toHaveBeenCalled();
    expect(panel.querySelector('.replacement-comparison')?.textContent).toContain('Milo Laurent 85');
    expect(panel.querySelector('.replacement-comparison')?.textContent).toContain('Sacha Dubois 78');
    expect(confirm.disabled).toBe(false);
    confirm.click();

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

  it('resynchronise un remplacement concurrent et retire les joueurs devenus indisponibles', () => {
    const initial = at(0);
    live.getProgress.mockReturnValueOnce(of({
      ...initial,
      events: [{ minute: 0, side: 'HOME', type: 'YELLOW_CARD', playerId: 3, incomingPlayerId: null }],
    }));
    live.getProgress.mockReturnValueOnce(of({
      ...at(1), homeLineup: { starterIds: [], benchIds: [12], substitutionsRemaining: 0 },
    }));
    const response = new Subject<LiveMatchProgress>();
    live.substitute.mockReturnValueOnce(response);
    const component = open();
    component.toggleReplacements();
    fixture.detectChanges();
    const panel = (fixture.nativeElement as HTMLElement).querySelector('#match-replacements')!;
    expect(panel.querySelector('.replacement-booking')?.textContent).toContain('Carton jaune');
    panel.querySelector<HTMLInputElement>('input[name="outgoing"]')!.click();
    panel.querySelector<HTMLInputElement>('input[name="incoming"]')!.click();
    fixture.detectChanges();
    const confirm = panel.querySelector<HTMLButtonElement>('.replacement-submit')!;
    confirm.click();
    component.substitute();
    expect(live.substitute).toHaveBeenCalledTimes(1);
    response.error(new HttpErrorResponse({ status: 409 }));
    fixture.detectChanges();
    expect(component.minute()).toBe(1);
    expect(panel.querySelector('[role="alert"]')?.textContent).toContain('Composition actualisée');
    expect(panel.textContent).toContain('Les cinq remplacements ont été utilisés.');
    expect(panel.querySelector('input')).toBeNull();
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

  it('conserve la carte et la note générale après un remplacement hors poste', () => {
    const incoming = { id: 102, name: 'Ailier entrant', position: 'BU', overallRating: 88, cardTier: 'STAR', clubLogoId: 40 } as const;
    live.start.mockReturnValueOnce(of({
      ...kickoff, away: { ...kickoff.away, squad: [...kickoff.away.squad, incoming] },
    }));
    const progress = at(0);
    const resumedProgress = {
      ...progress,
      events: [{ minute: 0, side: 'AWAY', type: 'SUBSTITUTION', playerId: 101, incomingPlayerId: 102 }] as const,
      awayLineup: { ...progress.awayLineup, starterIds: [102], effectiveRatings: { 102: 85 } },
    };
    live.getProgress.mockReturnValueOnce(of(resumedProgress));
    const component = open();
    expect(component.opponentTeam()?.averageRating).toBe(88);
    expect(component.opponentTeam()?.starters).toEqual([incoming]);
    expect(component.commentary()).toContainEqual(expect.objectContaining({
      side: 'away', kind: 'substitution', text: 'Jules Aubry sort, Ailier entrant entre.',
    }));
    expect(component.substitution()).toBeUndefined();
    expect(component.awayHighlight()).toEqual(expect.objectContaining({
      kind: 'substitution', outgoing: kickoff.away.squad[0], incoming,
    }));
    const card = fixture.nativeElement.querySelector('.opponent-player app-player-card') as HTMLElement;
    expect(card.querySelector('[data-tier]')?.getAttribute('data-tier')).toBe('STAR');
    expect(card.querySelector('.card-position')?.textContent?.trim()).toBe('AG');
    expect(card.querySelector('.card-rating')?.textContent).toContain('88');
    expect(card.querySelector('.card-rating')?.textContent).not.toContain('85');
    expect(card.querySelector('.card-name')?.textContent).toContain('Ailier entrant');
    expect(card.querySelector('app-club-logo img')?.getAttribute('src')).toBe('/api/club-logos/40.png?size=64');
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

  it('sépare les buts et les arrêts lorsque deux participants ont le même numéro', () => {
    const keeper = { ...kickoff.away.squad[0], id: 3 };
    live.start.mockReturnValueOnce(of({ ...kickoff, away: { squad: [keeper], starterIds: [3] } }));
    const component = open();
    live.advance.mockReturnValueOnce(of({
      ...at(90),
      awayLineup: { starterIds: [3], benchIds: [], substitutionsRemaining: 5 },
      events: [
        { minute: 17, type: 'GOAL', side: 'HOME', playerId: 3, incomingPlayerId: null },
        ...[20, 25, 30, 35, 40, 45, 50, 55, 60].map(minute => ({
          minute, type: 'SAVE' as const, side: 'AWAY' as const, playerId: 3, incomingPlayerId: null,
        })),
      ],
    }));

    component.skipToResult();

    expect(component.manOfTheMatch()).toEqual({ player: keeper, side: 'away', goals: 0, saves: 9, reason: '9 arrêts' });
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

  it.each([
    ['YELLOW_CARD', 'yellow-card'],
    ['SECOND_YELLOW_CARD', 'second-yellow-card'],
    ['RED_CARD', 'red-card'],
  ] as const)(
    'affiche une animation pour %s',
    (type, kind) => {

      live.getProgress.mockReturnValueOnce(of({
        ...at(15),
        events: [{
          minute: 15,
          side: 'HOME',
          type,
          playerId: 3,
          incomingPlayerId: null,
        }],
        homeLineup: {
          starterIds: type === 'YELLOW_CARD' ? [3] : [],
          benchIds: [12],
          substitutionsRemaining: 5,
        },
      }));

      const component = open();

      expect(component.homeHighlight()?.kind).toBe(kind);

      expect(component.awayHighlight()).toBeUndefined();

      const element = fixture.nativeElement as HTMLElement;

      const highlight = element.querySelector(
        `.highlight[data-kind="${kind}"]`
      );

      expect(highlight).not.toBeNull();

      expect(
        highlight?.querySelector('app-player-card')
      ).not.toBeNull();

      expect(
        highlight?.querySelector('.disciplinary-symbol')
      ).not.toBeNull();
    }
  );
  it('affiche un carton adverse du côté extérieur', () => {

    live.getProgress.mockReturnValueOnce(of({
      ...at(15),
      events: [{
        minute: 15,
        side: 'AWAY',
        type: 'YELLOW_CARD',
        playerId: 101,
        incomingPlayerId: null,
      }],
    }));

    const component = open();

    expect(component.homeHighlight()).toBeUndefined();

    expect(component.awayHighlight()?.kind)
      .toBe('yellow-card');
    expect(fixture.nativeElement.querySelector('.team-stage--away .highlight')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.highlight-stage.fresh')).toBeNull();
  });
  it('retire le temps fort disciplinaire après six minutes', () => {

    live.getProgress.mockReturnValueOnce(of({
      ...at(16),
      events: [{
        minute: 10,
        side: 'HOME',
        type: 'YELLOW_CARD',
        playerId: 3,
        incomingPlayerId: null,
      }],
    }));

    const component = open();

    expect(component.homeHighlight()).toBeUndefined();

    // Le commentaire reste néanmoins dans l'historique.
    expect(
      component.commentary().some(
        event => event.kind === 'yellow-card'
      )
    ).toBe(true);
  });
  it('affiche un commentaire mais aucune carte pour un tir seul', () => {

    live.getProgress.mockReturnValueOnce(of({
      ...at(15),
      events: [{
        minute: 15,
        side: 'HOME',
        type: 'SHOT',
        playerId: 3,
        incomingPlayerId: null,
      }],
    }));

    const component = open();

    expect(
      component.commentary().some(
        event => event.kind === 'play'
      )
    ).toBe(true);

    expect(component.homeHighlight()).toBeUndefined();

    expect(component.awayHighlight()).toBeUndefined();

    const element = fixture.nativeElement as HTMLElement;

    expect(
      element.querySelector('.highlight-card')
    ).toBeNull();
  });
  function fullOpponentKickoff(): LiveMatchKickoff {

    const positions = [
      'AG', 'BU', 'AD',
      'MC', 'MDC', 'MOC',
      'DG', 'DC', 'DC', 'DD',
      'G',
    ];

    const squad = positions.map((position, index) => ({
      ...kickoff.away.squad[0],
      id: 101 + index,
      name: `Adversaire ${index + 1}`,
      position,
    }));

    return {
      ...kickoff,
      away: {
        starterIds: squad.map(player => player.id),
        squad,
      },
    };
  }
  it.each([
    'RED_CARD',
    'SECOND_YELLOW_CARD',
  ] as const)(
    'conserve les emplacements après %s',
    type => {

      const standard = fullOpponentKickoff();
      const matchKickoff = {
        ...standard,
        away: {
          ...standard.away,
          squad: standard.away.squad.map(player => player.id === 102 ? { ...player, overallRating: 99 } : player),
        },
      };

      live.start.mockReturnValueOnce(of(matchKickoff));

      live.getProgress.mockReturnValueOnce(of({
        ...at(15),

        events: [{
          minute: 10, side: 'AWAY', type: 'YELLOW_CARD', playerId: 101, incomingPlayerId: null,
        }, {
          minute: 15,
          side: 'AWAY',
          type,
          playerId: 102,
          incomingPlayerId: null,
        }],

        awayLineup: {
          starterIds: matchKickoff.away.starterIds
            .filter(id => id !== 102),

          benchIds: [],
          substitutionsRemaining: 5,
          goalkeeperId: 111,
        },
      }));

      const component = open();

      const lines = component.opponentLines();

      expect(component.opponentTeam()?.starters)
        .toHaveLength(10);

      expect(lines.map(line => line.length))
        .toEqual([3, 3, 4, 1]);

      expect(component.opponentTeam()?.averageRating).toBe(80);
      expect(lines[0][1]).toMatchObject({ dismissed: true, player: { id: 102, position: 'BU' } });

      // Le premier milieu reste au milieu.
      expect(lines[1][0].player?.id).toBe(104);

      // Le gardien conserve son emplacement.
      expect(lines[3][0].player?.id).toBe(111);

      const dialog: HTMLElement = fixture.nativeElement.querySelector('.opponent-dialog');
      expect(dialog.querySelectorAll('app-player-card')).toHaveLength(11);
      expect(dialog.querySelector('.opponent-player--dismissed .card-name')?.textContent).toContain('Adversaire 2');
      expect(dialog.querySelector('.opponent-player-booking--red')?.getAttribute('aria-label')).toBe('Carton rouge');
      expect(dialog.querySelector('.opponent-player-booking:not(.opponent-player-booking--red)')
        ?.getAttribute('aria-label')).toBe('Carton jaune');
    }
  );
  it('affiche le gardien de secours après une expulsion', () => {

    const matchKickoff = fullOpponentKickoff();

    live.start.mockReturnValueOnce(of(matchKickoff));

    live.getProgress.mockReturnValueOnce(of({
      ...at(15),

      events: [{
        minute: 15,
        side: 'AWAY',
        type: 'RED_CARD',
        playerId: 111,
        incomingPlayerId: null,
      }],

      awayLineup: {
        starterIds: matchKickoff.away.starterIds
          .filter(id => id !== 111),

        benchIds: [],
        substitutionsRemaining: 5,
        goalkeeperId: 108,
      },
    }));

    const component = open();

    const lines = component.opponentLines();

    // Le défenseur 108 devient gardien.
    expect(lines[3][0].player?.id).toBe(108);

    expect(lines[3][0].position).toBe('G');

    expect(lines[2][1]).toMatchObject({ dismissed: true, player: { id: 111, position: 'G' } });
    expect(lines[3][0].dismissed).toBe(false);

    expect(component.opponentTeam()?.starters)
      .toHaveLength(10);
  });
  it('identifie les cartons jaunes sans retirer les joueurs avertis', () => {

    live.getProgress.mockReturnValueOnce(of({
      ...at(15),

      events: [{
        minute: 15,
        side: 'HOME',
        type: 'YELLOW_CARD',
        playerId: 3,
        incomingPlayerId: null,
      }],
    }));

    const component = open();

    expect(component.cardFor('home', 3))
      .toBe('yellow-card');

    expect(component.cardFor('away', 3))
      .toBeNull();

    expect(component.myLineup().starters)
      .toHaveLength(1);

    component.toggleReplacements();

    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;

    expect(
      element.querySelector('#match-replacements .replacement-booking')
        ?.textContent
    ).toContain('Carton jaune');
  });
});
