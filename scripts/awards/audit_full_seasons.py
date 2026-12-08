"""Compare paired sporting formats with the current A2 formula and the Java score bridge."""
import argparse
import json
import os
import random
import statistics
import subprocess
from collections import Counter, defaultdict
from tempfile import TemporaryDirectory

from calibrate import DIVISIONS, FAMILIES, ROOT, SIZES, Candidate, Season, POSITIONS
from calibrate_final import Parameters, prepare, ranking, wilson


PARAMETERS = Parameters((1, 6, 14, 26), (.627, .58, .50, .47))
LEVELS = (66, 75, 82, 90)
FIRST_SEED = 59001


class AuditSeason(Season):
    def __init__(self, seed, division, mode, bridge, level, full):
        super().__init__(seed, division, mode, bridge)
        self.full = full
        self.league_results = Counter()
        self.league_supporters = 0
        self.user_league_title = False
        # Generate the same roster for a given team in both formats.
        self.teams.clear()
        for country, size in enumerate(SIZES):
            league_size = size if full or country != division else 8
            for index in range(league_size):
                team = country, index
                rng = random.Random(seed * 1000 + country * 100 + index)
                strength = level if team == self.user else rng.randint(68, 84)
                self.teams[team] = [
                    Candidate(team, slot, position, strength + rng.randint(-5, 5))
                    for slot, position in enumerate(POSITIONS * 2)
                ]
        self.rng = random.Random(seed)

    def match(self, home, away, competition, neutral=False, final=False):
        score = super().match(home, away, competition, neutral and (competition != 'N' or self.full), final)
        if competition == 'L' and self.user in (home, away):
            side = int(self.user == away)
            goals, against = score[side], score[1 - side]
            outcome = 'win' if goals > against else 'loss' if against > goals else 'draw'
            self.league_results[outcome] += 1
            if outcome == 'win':
                opponent = (home, away)[1 - side]
                rating = statistics.mean(p.overall for p in self.teams[opponent][:11])
                self.league_supporters += 150 + (300 if rating > 83 else 0)
            elif outcome == 'loss':
                self.league_supporters -= 50
        return score

    def run(self):
        c1, c3 = [], []
        self.champions['L'] = set()
        for country in range(len(SIZES)):
            teams = [team for team in self.teams if team[0] == country]
            winner = self.league(teams, 'L')[0]
            self.champions['L'].add(winner)
            self.user_league_title |= winner == self.user
            assert self.official[f'L:{country}'] == len(teams) * (len(teams) - 1)
            quota = 4 if country == self.domestic else 5
            first = (teams[1:quota + 1] if country == self.domestic and self.mode != 'C1' else teams[:quota])
            c1.extend(first)
            remaining = [team for team in teams if team not in first]
            if country == self.domestic and self.mode != 'C3' and self.user in remaining:
                remaining.remove(self.user)
            c3.extend(remaining[:3 + int(country == (self.domestic + 1) % 5)])

        national = [team for team in self.teams if team[0] == self.domestic]
        if self.full:
            bye_count = 32 - len(national)
            preliminaries = national[bye_count + 1:] + national[:1]
            exempt = national[1:bye_count + 1]
            winners = []
            for home, away in zip(preliminaries[::2], preliminaries[1::2]):
                h, a = self.match(home, away, 'N')
                winners.append(home if h > a else away if a > h else self.rng.choice((home, away)))
            national = exempt + winners
        self.knockout(national, 'N')
        self.rng.shuffle(c1)
        self.rng.shuffle(c3)
        self.knockout(self.league(c1, 'C1', 6)[:16], 'C1')
        self.knockout(c3, 'C3')
        assert self.covered == self.official
        assert self.official['N'] == (SIZES[self.domestic] - 1 if self.full else 7)
        assert self.official['C1'] == 101 and self.official['C3'] == 29
        return self


def summary(rows):
    winners = [row['podium'][0] for row in rows]
    podium = [place for season in rows for place in season['podium']]
    distribution = Counter(winner['family'] for winner in winners)
    return {
        'seasons': len(rows), 'winners': distribution,
        'wilson95': {key: wilson(distribution[key], len(rows)) for key in FAMILIES},
        'podium': Counter(place['family'] for place in podium),
        'winner_divisions': Counter(winner['division'] for winner in winners),
        'winner_team_count': len({tuple(winner['team']) for winner in winners}),
        'user_wins': sum(winner['user'] for winner in winners),
        'eligible_median': statistics.median(row['eligible'] for row in rows),
        'winner_goals_median': statistics.median(winner['goals'] for winner in winners),
        'winner_minutes_median': statistics.median(winner['minutes'] for winner in winners),
        'winner_components_mean': list(map(statistics.mean, zip(*(winner['components'] for winner in winners)))),
        'winner_component_caps': [
            sum(winner['components'][index] >= cap for winner in winners) for index, cap in enumerate((55, 15, 10, 20))
        ],
        'goals_per_match': sum(row['goals'] for row in rows) / sum(row['matches'] for row in rows),
    }


def measure(season):
    entries = prepare(season)
    best = ranking(entries, PARAMETERS)[:3]
    assert len(best) == 3
    title = season.user_league_title
    return {
        'eligible': len(entries),
        'goals': sum(player.total().goals for team in season.teams.values() for player in team),
        'matches': sum(season.official.values()),
        'league': dict(season.league_results),
        'match_income': 25 * season.league_results['win'],
        'title_income': 1000 * title,
        'league_supporters_delta': season.league_supporters + 3000 * title,
        'podium': [
            dict(family=player.family, division=DIVISIONS[player.team[0]], team=player.team, user=player.team == season.user,
                 goals=stats.goals, minutes=stats.minutes, components=scores, titles=titles)
            for _, player, stats, scores, titles in best
        ],
    }


def campaign(pairs):
    rows = defaultdict(list)
    economy = defaultdict(list)
    classes = ROOT / 'backend/target/classes'
    source = ROOT / 'scripts/awards/AwardCalibrationMatch.java'
    with TemporaryDirectory() as temp:
        subprocess.run(['javac', '-cp', str(classes), '-d', temp, str(source)], check=True)
        with subprocess.Popen(['java', '-cp', os.pathsep.join((temp, str(classes))),
                               'com.malo.coach.calendar.AwardCalibrationMatch'],
                              stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as bridge:
            for index in range(pairs):
                division = index % len(SIZES)
                level = LEVELS[(index // len(SIZES)) % len(LEVELS)]
                mode = ('NONE', 'C1', 'C3')[index % 3]
                for full, label in ((False, 'LEGACY'), (True, f'FULL_{SIZES[division]}')):
                    row = measure(AuditSeason(FIRST_SEED + index, division, mode, bridge, level, full).run())
                    rows[label].append(row)
                    if full:
                        rows['FULL'].append(row)
                    economy[f'{label}/{level}'].append(row)
            bridge.stdin.close()
            if bridge.wait() != 0:
                raise RuntimeError('Le moteur Java a échoué')
    return {
        'first_seed': FIRST_SEED, 'paired_seasons': pairs,
        'awards': {key: summary(value) for key, value in rows.items()},
        'league_economy': {key: {
            'n': len(value),
            **{metric: statistics.mean(row[metric] for row in value)
               for metric in ('match_income', 'title_income', 'league_supporters_delta')},
            'win_rate': sum(row['league'].get('win', 0) for row in value)
                        / sum(sum(row['league'].values()) for row in value),
        } for key, value in economy.items()},
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--pairs', type=int, default=100, choices=range(5, 101))
    print(json.dumps(campaign(parser.parse_args().pairs), indent=2))
