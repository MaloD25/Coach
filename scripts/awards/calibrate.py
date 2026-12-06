import argparse
import csv
import json
import os
import random
import statistics
import subprocess
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[2]
DIVISIONS = ('France', 'Angleterre', 'Espagne', 'Allemagne', 'Italie')
SIZES = (18, 20, 20, 18, 20)
POSITIONS = ('G', 'DG', 'DC', 'DC', 'DD', 'MC', 'MDC', 'MC', 'AG', 'BU', 'AD')
FAMILIES = ('G', 'D', 'M', 'A')
WEIGHTS = {'L': 1, 'N': .8, 'C3': 1.3, 'C1': 1.75}
TITLES = {'L': 4, 'N': 2, 'C3': 4, 'C1': 8}
LEGACY_TITLES = {'L': 4, 'N': 5}
ATTACK = dict(zip(FAMILIES, (0, 20, 35, 55)))
GOAL_TARGET = {'G': 1, 'D': 8, 'M': 17, 'A': 34}
SEEDS = tuple(range(50301, 50313))


def cap(value):
    return min(1., max(0., value))


@dataclass
class Stats:
    minutes: int = 0
    apps: int = 0
    goals: int = 0
    clean: int = 0
    conceded: int = 0
    meaningful: int = 0
    weighted_goals: float = 0
    defense: float = 0
    weighted_points: float = 0
    point_minutes: float = 0
    legacy: int = 0

    def add(self, goals, minutes, scored, conceded, competition):
        if minutes <= 0:
            return
        weight = WEIGHTS[competition]
        points = 3 if scored > conceded else int(scored == conceded)
        self.minutes += minutes
        self.apps += 1
        self.goals += goals
        self.weighted_goals += weight * goals
        self.point_minutes += weight * points * minutes
        if minutes >= 60:
            self.clean += conceded == 0
            self.conceded += conceded
            self.meaningful += 1
            self.defense += weight * (.6 * ((conceded == 0) - .30) + .4 * (1.35 - conceded) / 2)
            self.weighted_points += weight * points

    def add_legacy(self, goals, minutes, scored, conceded, family, final):
        attack = dict(zip(FAMILIES, (8, 6, 5, 4)))[family] * min(goals, 3)
        defense = dict(zip(FAMILIES, (5, 4, 2, 0)))[family] if conceded == 0 else 0
        result = 2 if scored > conceded else int(scored == conceded)
        self.legacy += (2 if final else 1) * (attack + ((defense + result) if minutes >= 60 else 0))


@dataclass
class Candidate:
    team: tuple
    slot: int
    position: str
    overall: int
    stats: dict = field(default_factory=lambda: defaultdict(Stats))

    @property
    def family(self):
        return ('G' if self.position == 'G' else
                'D' if self.position.startswith('D') else
                'M' if self.position.startswith('M') else 'A')

    def total(self):
        result = Stats()
        for stats in self.stats.values():
            for key, value in vars(stats).items():
                setattr(result, key, getattr(result, key) + value)
        return result


class Season:
    def __init__(self, seed, domestic, mode, bridge):
        self.seed, self.domestic, self.mode, self.bridge = seed, domestic, mode, bridge
        self.rng = random.Random(seed)
        self.teams = {}
        self.available = defaultdict(Counter)
        self.champions = {}
        self.expected = {'L:' + str(index) for index in range(5)} | {'N', 'C1', 'C3'}
        self.official = Counter()
        self.covered = Counter()
        self.user = (domestic, 0)
        for division, size in enumerate(SIZES):
            for index in range(8 if division == domestic else size):
                team = (division, index)
                strength = self.rng.randint(67, 87) if seed % 2 else self.rng.randint(73, 78)
                if seed % 2 and index == 0:
                    strength = 88
                self.teams[team] = [
                    Candidate(team, slot, position, max(50, min(98, strength + self.rng.randint(-6, 6))))
                    for slot, position in enumerate(POSITIONS * 2)
                ]

    def match(self, home, away, competition, neutral=False, final=False):
        groups = []
        for team in (home, away):
            roster = self.teams[team]
            groups.append([player if team != self.user or self.rng.random() < .72 else roster[index + 11]
                           for index, player in enumerate(roster[:11])])
        seed = self.rng.randrange(2**63)
        strengths = [statistics.mean(player.overall for player in group) for group in groups]
        lineups = [','.join(f'{player.position}:{player.overall}' for player in group) for group in groups]
        print(seed, *strengths, str(neutral).lower(), 90, *lineups, file=self.bridge.stdin, flush=True)
        scores = list(map(int, self.bridge.stdout.readline().split()))
        if len(scores) != 24:
            raise RuntimeError('Réponse incomplète du moteur Java')
        key = f'L:{home[0]}' if competition == 'L' else competition
        self.official[key] += 1
        self.covered[key] += 1
        for side, team in enumerate((home, away)):
            self.available[team][competition] += 90
            scored, conceded = scores[side], scores[1 - side]
            allocated = scores[2 + side * 11:13 + side * 11]
            assert sum(allocated) == scored
            for player, goals in zip(groups[side], allocated):
                stats = player.stats[competition]
                stats.add(goals, 90, scored, conceded, competition)
                stats.add_legacy(goals, 90, scored, conceded, player.family, final)
        return tuple(scores[:2])

    def league(self, teams, competition, rounds=None):
        table = {team: [0, 0, 0] for team in teams}
        wheel = list(teams)
        games = []
        for round_index in range(len(teams) - 1):
            pairs = list(zip(wheel[:len(wheel)//2], reversed(wheel[len(wheel)//2:])))
            games.append([pair if round_index % 2 == 0 else pair[::-1] for pair in pairs])
            wheel.insert(1, wheel.pop())
        calendar = games + [[(a, h) for h, a in round_] for round_ in games]
        for round_ in calendar[:rounds]:
            for home, away in round_:
                home_score, away_score = self.match(home, away, competition)
                for team, gf, ga in ((home, home_score, away_score), (away, away_score, home_score)):
                    row = table[team]
                    row[0] += 3 if gf > ga else int(gf == ga)
                    row[1] += gf - ga
                    row[2] += gf
        return sorted(teams, key=lambda team: tuple(-value for value in table[team]) + team)

    def knockout(self, teams, competition):
        while len(teams) > 1:
            winners = []
            for home, away in zip(teams[::2], teams[1::2]):
                final = len(teams) == 2
                h, a = self.match(home, away, competition, neutral=final, final=final and competition == 'N')
                if competition != 'N' and not final:
                    reverse_away, reverse_home = self.match(away, home, competition)
                    h, a = h + reverse_home, a + reverse_away
                winners.append(home if h > a else away if a > h else self.rng.choice((home, away)))
            teams = winners
        self.champions[competition] = set(teams)

    def run(self):
        self.champions['L'] = set()
        c1, c3 = [], []
        for division in range(5):
            teams = [team for team in self.teams if team[0] == division]
            self.champions['L'].add(self.league(teams, 'L')[0])
            quota = 4 if division == self.domestic else 5
            first = (teams[1:quota + 1] if division == self.domestic and self.mode != 'C1' else teams[:quota])
            c1.extend(first)
            remaining = [team for team in teams if team not in first]
            if division == self.domestic and self.mode != 'C3' and self.user in remaining:
                remaining.remove(self.user)
            extra = int(division == (self.domestic + 1) % 5)
            c3.extend(remaining[:3 + extra])
        self.knockout([team for team in self.teams if team[0] == self.domestic], 'N')
        self.rng.shuffle(c1)
        self.rng.shuffle(c3)
        self.knockout(self.league(c1, 'C1', 6)[:16], 'C1')
        self.knockout(c3, 'C3')
        expected_counts = {f'L:{division}': size * (size - 1)
                           for division, size in enumerate(SIZES) if division != self.domestic}
        expected_counts.update({f'L:{self.domestic}': 56, 'N': 7, 'C1': 101, 'C3': 29})
        assert self.official == expected_counts and self.covered == expected_counts
        return self


def covered(expected, official, coverage):
    return all(official.get(key, 0) > 0 and coverage.get(key, 0) == official[key] for key in expected)


def eligibility(stats):
    return stats.minutes >= 1800 and stats.apps >= 20


def trophies(season, player):
    return tuple(competition for competition, raw in TITLES.items()
                 if player.team in season.champions.get(competition, ())
                 and player.stats.get(competition, Stats()).minutes * 10
                 >= 3 * season.available[player.team][competition]
                 and season.available[player.team][competition] > 0)


def strengths(stats, family, multiplier=1):
    target = GOAL_TARGET[family] * multiplier
    volume = cap(stats.weighted_goals / target)
    rate = cap(stats.weighted_goals * 90 / max(1, stats.minutes) / (target / 32))
    defense = cap(.30 + stats.defense / max(18, stats.meaningful) / (.47 * multiplier))
    return volume, rate, defense


def scores(season, formula, *, linear=False, raw_trophies=False, flat_competitions=False,
           collective_minutes=False, multiplier=1, outlier=False):
    candidates = []
    is_legacy = formula.startswith('ref')
    for roster in season.teams.values():
        for player in roster:
            if formula == 'ref-local' and not (
                    player.team[0] == season.domestic or {'C1', 'C3'} & player.stats.keys()):
                continue
            stats = player.total()
            if formula == 'ref-local' and player.team[0] != season.domestic:
                stats = Candidate(player.team, player.slot, player.position, player.overall,
                                  {key: value for key, value in player.stats.items() if key != 'L'}).total()
            eligible = stats.minutes >= 120 and stats.apps >= 2 if is_legacy else eligibility(stats)
            if eligible:
                candidates.append((player, stats))
    if not is_legacy and not covered(season.expected, season.official, season.covered):
        return []
    groups = defaultdict(list)
    for player, stats in candidates:
        # Store raw, uncapped observations for the rank-based comparison.
        groups[player.family].append((stats.weighted_goals, stats.defense / max(18, stats.meaningful)))
    if outlier:
        for family in FAMILIES:
            groups[family].append((1000, 1000))
    ranked = []
    for player, stats in candidates:
        available = sum(season.available[player.team].values())
        participation = stats.minutes / max(1, available)
        titles = trophies(season, player)
        if is_legacy:
            bonus = sum(LEGACY_TITLES[key] for key in LEGACY_TITLES if player.team[0] == season.domestic
                        and player.team in season.champions.get(key, ()) and key in player.stats)
            ranked.append((stats.legacy + bonus, player, stats, (None, None, None, None), titles))
            continue
        if flat_competitions:
            stats.weighted_goals = stats.goals
            stats.defense = .6 * (stats.clean - .30 * stats.meaningful) + .4 * (1.35 * stats.meaningful - stats.conceded) / 2
            # Reconstruct the unweighted numerator without losing per-competition results.
            stats.weighted_points = sum(value.weighted_points / WEIGHTS[key] for key, value in player.stats.items())
            stats.point_minutes = sum(value.point_minutes / WEIGHTS[key] for key, value in player.stats.items())
        volume, rate, defense = strengths(stats, player.family, multiplier)
        offensive = volume if formula == 'A' else .6 * volume + .4 * rate
        if formula == 'B':
            group = groups[player.family]
            shrink = len(group) / (len(group) + 30)
            def percentile(index, value):
                return sum(1 if row[index] < value else .5 if row[index] == value else 0 for row in group) / len(group)
            offensive = (1 - shrink) * volume + shrink * percentile(0, stats.weighted_goals)
            defense = (1 - shrink) * defense + shrink * percentile(1, stats.defense / max(18, stats.meaningful))
        maximum = ATTACK[player.family]
        individual = maximum * offensive + (55 - maximum) * defense
        numerator, denominator = ((stats.point_minutes, stats.minutes) if collective_minutes
                                  else (stats.weighted_points, stats.meaningful))
        collective = 15 * cap(numerator / max(1, 3.75 * denominator))
        regularity = 10 * cap(participation / (1 if linear else .8))
        trophy = min(20, sum(TITLES[key] for key in titles) * (1 if raw_trophies else 20/14))
        components = (individual, collective, regularity, trophy)
        ranked.append((sum(components), player, stats, components, titles))
    return sorted(ranked, key=lambda row: (-row[0], -row[2].minutes, -row[2].apps, row[1].team, row[1].slot))


def profile(season, team, slot, position, wins=18, draws=6, clean=10, goals=0, minutes=90, apps=34,
            competition='L', available=34 * 90):
    player = Candidate(team, slot, position, 75)
    for index in range(apps):
        winning_games = min(wins, apps)
        individual = goals // winning_games + int(index < goals % winning_games) if index < winning_games else 0
        if index < wins:
            scored, conceded = max(2, individual), int(index >= clean)
        elif index < wins + draws:
            scored = conceded = int(index >= clean)
        else:
            scored, conceded = 0, 2
        player.stats[competition].add(individual, minutes, scored, conceded, competition)
    season.teams[team].append(player)
    season.available[team][competition] = available
    return player


def controlled():
    season = Season(0, 0, 'NONE', None)
    season.teams = defaultdict(list)
    season.expected = {'L:0', 'L:1', 'L:2', 'L:3', 'L:4'}
    season.official = Counter({key: 1 for key in season.expected})
    season.covered = Counter(season.official)
    for family, position, goals, clean in (('A', 'BU', 42, 8), ('G', 'G', 0, 27),
                                           ('D', 'DC', 11, 23), ('M', 'MC', 23, 18)):
        candidate = profile(season, (1, 0), 0, position, wins=24, clean=clean, goals=goals)
        profile(season, (0, 0), 0, 'BU', wins=18, clean=12, goals=20)
        profile(season, (0, 1), 0, 'BU', wins=6, draws=2, clean=1, goals=16, apps=19)
        for formula in ('A', 'B', 'C'):
            ranking = scores(season, formula)
            assert all(row[1].team != (0, 1) for row in ranking)
            assert ranking[0][1] == candidate, (family, formula, ranking[0])
            assert all(0 <= value <= bound for row in ranking for value, bound in zip(row[3], (55, 15, 10, 20)))
        season.teams.clear()

    qualified = profile(season, (0, 0), 0, 'BU', wins=14, clean=8, goals=16, apps=26, available=26 * 90)
    european = profile(season, (0, 0), 0, 'BU', wins=4, draws=0, clean=2, goals=6, apps=8,
                        competition='C1', available=8 * 90)
    qualified.stats['C1'] = european.stats['C1']
    season.teams[qualified.team].remove(european)
    season.expected.add('C1')
    season.official['C1'] = season.covered['C1'] = 1
    ordinary = profile(season, (1, 0), 0, 'BU', goals=22)
    assert scores(season, 'C')[0][1] == qualified
    season.champions['L'] = {ordinary.team}
    assert trophies(season, ordinary) == ('L',)
    season.available[ordinary.team]['L'] = ordinary.total().minutes * 10
    assert trophies(season, ordinary) == ()
    season.available[ordinary.team]['L'] = 10200
    assert trophies(season, ordinary) == ('L',)
    season.available[ordinary.team]['L'] += 1
    assert trophies(season, ordinary) == ()
    season.covered.pop('L:4')
    assert scores(season, 'C') == []
    season.covered['L:4'] = 1
    season.official.pop('L:4')
    assert scores(season, 'C') == []
    season.official['L:4'] = 1
    season.teams.clear()
    low_minutes = profile(season, (2, 0), 0, 'BU', apps=20, minutes=89)
    assert not eligibility(low_minutes.total())
    assert eligibility(profile(season, (3, 0), 0, 'BU', apps=20).total())
    assert not eligibility(Stats())
    assert scores(season, 'C') == scores(season, 'C')
    tied = profile(season, (4, 0), 0, 'BU', apps=20)
    assert scores(season, 'C')[0][1].team < tied.team
    season.champions['L'] = {tied.team}
    for raw in (False, True):
        decorated = scores(season, 'C', raw_trophies=raw)[0]
        assert decorated[1] == tied
        assert abs(decorated[3][3] - (4 if raw else 80 / 14)) < 1e-10
    cameo = Candidate((3, 0), 1, 'BU', 75)
    stats = cameo.stats['L']
    stats.add(0, 10, 4, 0, 'L')
    assert stats.clean == 0 and stats.weighted_points == 0 and stats.point_minutes > 0
    return '4 postes capables de gagner sur scénarios contrôlés; seuils, C1, couverture, entrées et bornes vérifiés.'


def podium_row(season, formula, place, row):
    score, player, stats, components, titles = row
    return dict(seed=season.seed, sample='calibration' if season.seed < 50307 else 'evaluation',
                domestic=DIVISIONS[season.domestic], participation=season.mode, formula=formula, rank=place,
                player=f'D{player.team[0]+1}-C{player.team[1]+1}-J{player.slot+1}',
                club=f'D{player.team[0]+1}-C{player.team[1]+1}', division=DIVISIONS[player.team[0]],
                position=player.position, family=player.family, apps=stats.apps, minutes=stats.minutes,
                goals=stats.goals, clean_sheets=stats.clean, titles='+'.join(titles),
                by_competition=json.dumps({key: [item.apps, item.minutes, item.goals, item.clean]
                                          for key, item in player.stats.items()}, sort_keys=True),
                individual=components[0], collective=components[1], regularity=components[2],
                trophy_score=components[3], total=score)


def summary(rows, pods):
    winners = [ranking[0] for _, ranking in rows]
    all_ranks = [row for _, ranking in rows for row in ranking]
    categories = {}
    for index, key in enumerate(('individual', 'collective', 'regularity', 'trophy')):
        values = [row[3][index] for row in all_ranks if row[3][index] is not None]
        categories[key] = [min(values), statistics.mean(values), max(values)] if values else None
    return dict(eligible=len(all_ranks),
                eligible_by_position=Counter(row[1].family for row in all_ranks),
                winners_by_position=Counter(row[1].family for row in winners),
                podium_by_position=Counter(row[1].family for row in pods),
                winners_by_division=Counter(DIVISIONS[row[1].team[0]] for row in winners),
                winners_user=sum(ranking[0][1].team == season.user for season, ranking in rows),
                winners_foreign=sum(ranking[0][1].team[0] != season.domestic for season, ranking in rows),
                winners_c1=sum('C1' in row[4] for row in winners),
                winners_without_trophy=sum(not row[4] for row in winners),
                winner_gap=statistics.mean(ranking[0][0] - ranking[1][0] for _, ranking in rows),
                category_min_mean_max=categories)


def run(output):
    print(controlled())
    cases = {'ref-local': ('ref-local', {}), 'ref-international': ('ref-international', {}),
             'A': ('A', {}), 'B': ('B', {}), 'C': ('C', {}),
             'C-linear': ('C', {'linear': True}), 'C-raw': ('C', {'raw_trophies': True}),
             'C-no-prestige': ('C', {'flat_competitions': True}), 'C-collective-minutes': ('C', {'collective_minutes': True}),
             'C-minus5pct': ('C', {'multiplier': .95}), 'C-plus5pct': ('C', {'multiplier': 1.05}),
             'B-extreme': ('B', {'outlier': True})}
    results = defaultdict(list)
    details = []
    exclusions = Counter()
    playing_time = defaultdict(list)
    defensive_comparisons = []
    no_cup = Counter()
    output.mkdir(parents=True, exist_ok=True)
    classes = ROOT / 'backend/target/classes'
    java = ROOT / 'scripts/awards/AwardCalibrationMatch.java'
    with TemporaryDirectory() as temp:
        subprocess.run(['javac', '-cp', str(classes), '-d', temp, str(java)], check=True)
        with subprocess.Popen(['java', '-cp', os.pathsep.join((temp, str(classes))),
                              'com.malo.coach.calendar.AwardCalibrationMatch'],
                              stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as bridge:
            for index, seed in enumerate(SEEDS):
                season = Season(seed, index % 5, ('C1', 'C3', 'NONE')[index % 3], bridge).run()
                counts = Counter()
                for roster in season.teams.values():
                    for player in roster:
                        stats = player.total()
                        if not eligibility(stats):
                            counts['absent' if stats.apps == 0 else
                                   'both' if stats.apps < 20 and stats.minutes < 1800 else
                                   'apps' if stats.apps < 20 else 'minutes'] += 1
                        else:
                            group = 'user' if player.team == season.user else 'foreign' if player.team[0] != season.domestic else 'domestic'
                            playing_time[group].append(stats.minutes / sum(season.available[player.team].values()))
                            if 'N' not in season.available[player.team]:
                                no_cup[group] += 1
                            if player.family in ('G', 'D') and stats.meaningful:
                                defensive_comparisons.append((stats.clean / stats.meaningful,
                                                              stats.weighted_points / stats.meaningful))
                exclusions.update(counts)
                print(seed, DIVISIONS[season.domestic], season.mode, sum(season.official.values()), flush=True)
                for label, (formula, options) in cases.items():
                    ranking = scores(season, formula, **options)
                    results[label].append((season, ranking))
                    details.extend(podium_row(season, label, rank, row) for rank, row in enumerate(ranking[:3], 1))
            bridge.stdin.close()
            if bridge.wait() != 0:
                raise RuntimeError('Le moteur Java a échoué')
    aggregates = {}
    for label, rows in results.items():
        aggregates[label] = summary(rows, [row for _, ranking in rows for row in ranking[:3]])
        aggregates[label]['evaluation'] = summary(rows[6:], [row for _, ranking in rows[6:] for row in ranking[:3]])
        reference = 'B' if label.startswith('B') else 'C'
        reference_rows = results[reference]
        def keys(ranking):
            return [(row[1].team, row[1].slot) for row in ranking]
        aggregates[label]['winner_changes_vs_base'] = sum(keys(ranking)[0] != keys(base)[0]
                                                          for (_, ranking), (_, base) in zip(rows, reference_rows))
        aggregates[label]['mean_top10_overlap_vs_base'] = statistics.mean(
            len(set(keys(ranking)[:10]) & set(keys(base)[:10])) for (_, ranking), (_, base) in zip(rows, reference_rows))
    with (output / 'podiums.csv').open('w', encoding='utf-8', newline='') as file:
        writer = csv.DictWriter(file, fieldnames=list(details[0]))
        writer.writeheader()
        writer.writerows(details)
    metrics = dict(exclusions=exclusions, means_playing_time={key: statistics.mean(values) for key, values in playing_time.items()},
                   eligible_without_domestic_cup=no_cup, seasons=len(SEEDS), formulas=aggregates,
                   correlation_clean_sheet_rate_and_weighted_points=statistics.correlation(
                       *zip(*defensive_comparisons)),
                   fixtures=sum(sum(season.official.values()) for season, _ in results['C']))
    (output / 'metrics.json').write_text(json.dumps(metrics, ensure_ascii=False, indent=2), encoding='utf-8')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='Campagne hors ligne de calibration du Ballon d’Or')
    parser.add_argument('--output', type=Path)
    parser.add_argument('--self-test', action='store_true')
    args = parser.parse_args()
    if args.self_test:
        print(controlled())
    else:
        run(args.output or parser.error('--output est obligatoire pour la campagne'))
