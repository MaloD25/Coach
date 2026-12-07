"""Offline validation of positional thresholds, with a fixed held-out sample."""
import argparse
import math
import os
import statistics
import subprocess
from collections import Counter, defaultdict
from dataclasses import dataclass
from itertools import product
from tempfile import TemporaryDirectory

from campaign_output import campaign_name, write_results
from calibrate import (ATTACK, FAMILIES, ROOT, SEEDS, TITLES, WEIGHTS,
                       Season, Stats, cap, controlled, covered, eligibility, podium_row, profile, trophies)

VALIDATION = tuple(range(50401, 50461))
CONFIRMATION = tuple(range(50501, 50529))
CONFIRMED_CANDIDATE = 'A2-26-14-0.57'
ADJUSTMENT_VALIDATION = tuple(range(50601, 50649))
TARGET = dict(zip(FAMILIES, (.05, .10, .25, .60)))


@dataclass(frozen=True)
class Parameters:
    goals: tuple = (1, 8, 17, 34)
    defense: tuple = (.47, .47, .47, .47)
    power: tuple = (1., 1., 1., 1.)
    rate_share: float = 0


def variants():
    variants = {'A0': Parameters()}
    for percent in (10, 20, 30, 40):
        threshold = .47 * (1 + percent / 100)
        variants[f'A1+{percent}'] = Parameters(defense=(threshold, threshold, .47, .47))
    for attack, midfield, keeper in product((22, 26, 30), (11, 14), (.57, .70, .83)):
        variants[f'A2-{attack}-{midfield}-{keeper}'] = Parameters(
            (1, 6, midfield, attack), (keeper, .58, .50, .47))
    for attack, midfield, keeper_power in product((22, 26, 30), (11, 14), (1.3, 1.65)):
        variants[f'A3-{attack}-{midfield}-{keeper_power}'] = Parameters(
            (1, 6, midfield, attack), (.54, .54, .50, .47), (keeper_power, 1.20, 1., 1.), .15)
    return variants


@dataclass
class Entry:
    player: object
    stats: Stats
    index: int
    titles: tuple
    participation: float
    plain_collective: float


def prepare(season):
    if not covered(season.expected, season.official, season.covered):
        return []
    entries = []
    for roster in season.teams.values():
        for player in roster:
            stats = player.total()
            if eligibility(stats):
                entries.append(Entry(player, stats, FAMILIES.index(player.family), trophies(season, player),
                                     stats.minutes / max(1, sum(season.available[player.team].values())),
                                     sum(value.weighted_points / WEIGHTS[key] for key, value in player.stats.items())))
    return entries


def calculate(entry, parameters, *, flat=False, raw=False, linear=False, no_titles=False):
    stats = entry.stats
    target = parameters.goals[entry.index]
    goals = stats.goals if flat else stats.weighted_goals
    individual_offense = cap(goals / target)
    if parameters.rate_share:
        efficiency = cap(2880 * goals / (target * max(1, stats.minutes)))
        individual_offense = (1 - parameters.rate_share) * individual_offense + parameters.rate_share * efficiency
    defense = stats.defense
    if flat:
        defense = .6 * (stats.clean - .30 * stats.meaningful) + .4 * (1.35 * stats.meaningful - stats.conceded) / 2
    individual_defense = cap(.30 + defense / (max(18, stats.meaningful) * parameters.defense[entry.index]))
    attack = ATTACK[entry.player.family]
    individual = attack * individual_offense + (55 - attack) * individual_defense ** parameters.power[entry.index]
    collective = 15 * cap((entry.plain_collective if flat else stats.weighted_points) / max(1, 3.75 * stats.meaningful))
    regularity = 10 * cap(entry.participation / (1. if linear else .8))
    titles = 0 if no_titles else min(20, sum(TITLES[key] for key in entry.titles) * (1 if raw else 20 / 14))
    return individual, collective, regularity, titles


def ranking(entries, parameters, **options):
    rows = []
    for entry in entries:
        scores = calculate(entry, parameters, **options)
        rows.append((sum(scores), entry.player, entry.stats, scores, entry.titles))
    return sorted(rows, key=lambda row: (-row[0], -row[2].minutes, -row[2].apps, row[1].team, row[1].slot))


def business_cases(parameters):
    season = Season(0, 0, 'NONE', None)
    season.teams = defaultdict(list)
    season.expected = {f'L:{division}' for division in range(5)}
    season.official = Counter({key: 1 for key in season.expected})
    season.covered = Counter(season.official)
    for position, goals, clean in (('BU', 43, 9), ('MC', 23, 18), ('DC', 12, 27), ('G', 0, 32)):
        season.teams.clear()
        season.champions.clear()
        candidate = profile(season, (1, 0), 0, position, wins=27, draws=6, clean=clean, goals=goals)
        profile(season, (2, 0), 0, 'BU', wins=18, goals=18)
        keeper = profile(season, (0, 0), 0, 'G', wins=25, clean=15)
        season.champions['L'] = {keeper.team}
        rows = ranking(prepare(season), parameters)
        assert rows[0][1] == candidate, (position, [row[0] for row in rows])
        for _, _, _, components, _ in rows:
            assert all(math.isfinite(value) and 0 <= value <= bound + 1e-10
                       for value, bound in zip(components, (55, 15, 10, 20)))
    season.covered.pop('L:4')
    assert not prepare(season)
    assert calculate(Entry(keeper, Stats(), 0, (), 0., 0.), parameters)[1:] == (0., 0., 0.)
    domestic, european = Stats(), Stats()
    for index in range(24):
        domestic.add(int(index < 14), 90, 2, 1, 'L')
        european.add(int(index < 14), 90, 2, 1, 'C1' if index < 8 else 'L')
    striker = season.teams[(2, 0)][0]
    assert calculate(Entry(striker, european, 3, (), 1., 0.), parameters)[0] > calculate(
        Entry(striker, domestic, 3, (), 1., 0.), parameters)[0]


def wilson(success, total):
    proportion = success / total
    z = 1.96
    denominator = 1 + z*z/total
    center = (proportion + z*z/(2*total)) / denominator
    width = z * math.sqrt(proportion*(1-proportion)/total + z*z/(4*total*total)) / denominator
    return [max(0., center-width), min(1., center+width)]


class Metrics:
    def __init__(self):
        self.seasons = 0
        self.positions = [Counter() for _ in range(5)]
        self.top10 = Counter()
        self.candidates = Counter()
        self.sums = Counter()
        self.maximums = Counter()
        self.capped = Counter()
        self.team = Counter()
        self.best = defaultdict(list)
        self.top5_scores = [0.] * 5
        self.gaps = []

    def record(self, season, rows):
        self.seasons += 1
        by_family = set()
        for final_score, player, _, score, _ in rows:
            family = player.family
            self.candidates[family] += 1
            self.sums[family] += score[0]
            self.maximums[family] = max(self.maximums[family], score[0])
            self.capped[family] += score[0] >= 55 - 1e-10
            if family not in by_family:
                by_family.add(family)
                self.best[family].append(final_score)
        for index, row in enumerate(rows[:5]):
            self.positions[index][row[1].family] += 1
            self.top5_scores[index] += row[0]
        self.top10.update(row[1].family for row in rows[:10])
        self.gaps.append(rows[0][0] - rows[1][0])
        winner = rows[0]
        self.team['user'] += winner[1].team == season.user
        self.team['c1'] += 'C1' in winner[4]
        self.team['no_title'] += not winner[4]

    def report(self):
        count = self.seasons
        shares = {family: self.candidates[family] / sum(self.candidates.values()) for family in FAMILIES}
        podium = sum(self.positions[:3], Counter())
        return dict(seasons=count, eligible=self.candidates, eligible_share=shares, winners=self.positions[0],
                    winner_share={key: self.positions[0][key]/count for key in FAMILIES},
                    wilson95={key: wilson(self.positions[0][key], count) for key in FAMILIES},
                    wins_vs_representation={key: self.positions[0][key]/count/shares[key] for key in FAMILIES},
                    podium=podium, top10=self.top10, capped=self.capped, individual_max=self.maximums,
                    individual_mean={key: self.sums[key]/self.candidates[key] for key in FAMILIES},
                    best_final_by_family={key: [min(values), statistics.median(values), max(values)]
                                          for key, values in self.best.items()},
                    top5=[dict(mean_score=score/count, positions=counts) for score, counts in
                          zip(self.top5_scores, self.positions)],
                    mean_gap=statistics.mean(self.gaps), winner_flags=self.team,
                    winner_flag_share={key: value/count for key, value in self.team.items()})


def new_season(index, seed, bridge):
    return Season(seed, index % 5, ('C1', 'C3', 'NONE')[index % 3], bridge).run()


def keeps_defender_thresholds(goals: float, defense: float) -> bool:
    return (math.isclose(goals, 6, rel_tol=0.0, abs_tol=1e-9)
            and math.isclose(defense, .58, rel_tol=0.0, abs_tol=1e-9))


def defense_variants():
    settings = {'reference': variants()[CONFIRMED_CANDIDATE]}
    for increase, attack, defense in product((0, 5, 10, 15, 20), (6, 5.5, 5), (.58, .56, .54)):
        if increase == 0 and keeps_defender_thresholds(attack, defense):
            continue
        scale = round(.57 * (1 + increase / 100), 4)
        settings[f'G+{increase}_D{attack}-{defense}'] = Parameters(
            (1, attack, 14, 26), (scale, defense, .50, .47))
    return settings


def select_defense(settings, metrics):
    eligible = []
    for key, params in settings.items():
        try:
            business_cases(params)
        except AssertionError:
            continue
        eligible.append(key)

    def distribution(key):
        counts = metrics[key].positions[0]
        return {family: counts[family] / metrics[key].seasons for family in FAMILIES}

    def hierarchy(shares):
        return shares['A'] > .5 and shares['A'] > shares['M'] > shares['D'] > shares['G'] > 0

    def distance(key):
        shares = distribution(key)
        return (not hierarchy(shares), sum((shares[family] - TARGET[family]) ** 2 for family in FAMILIES), key)

    # Retain a keeper-only adjustment if it satisfies both hierarchy and indicative ranges.
    keeper_only = [
        key for key in eligible
        if keeps_defender_thresholds(settings[key].goals[1], settings[key].defense[1])
    ]
    for key in sorted(keeper_only, key=distance):
        shares = distribution(key)
        if hierarchy(shares) and .50 <= shares['A'] <= .70 and .20 <= shares['M'] <= .35 \
                and .05 <= shares['D'] <= .15 and .01 <= shares['G'] <= .10:
            return key
    return min(eligible, key=distance)


def campaign(name, confirmation=False, defense_adjustment=False):
    name = campaign_name(name)
    settings = variants()
    seeds_by_phase = {'calibration': SEEDS, 'validation': VALIDATION}
    if confirmation:
        settings = {key: settings[key] for key in ('A0', 'A2-22-14-0.57', CONFIRMED_CANDIDATE, 'A3-26-14-1.65')}
        seeds_by_phase = {'confirmation': CONFIRMATION}
        business_cases(settings[CONFIRMED_CANDIDATE])
    if defense_adjustment:
        settings = defense_variants()
        seeds_by_phase = {'calibration': SEEDS + VALIDATION + CONFIRMATION, 'validation': ADJUSTMENT_VALIDATION}
    metrics = {split: defaultdict(Metrics) for split in seeds_by_phase}
    detail = []
    counts = Counter()
    with TemporaryDirectory() as temp:
        classes = ROOT / 'backend/target/classes'
        source = ROOT / 'scripts/awards/AwardCalibrationMatch.java'
        subprocess.run(['javac', '-cp', str(classes), '-d', temp, str(source)], check=True)
        with subprocess.Popen(['java', '-cp', os.pathsep.join((temp, str(classes))),
                              'com.malo.coach.calendar.AwardCalibrationMatch'],
                              stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as bridge:
            phase = 'calibration'
            def record(season, label, rows):
                metrics[phase][label].record(season, rows)
                for place, row in enumerate(rows[:5], 1):
                    result = podium_row(season, label, place, row)
                    result['sample'] = phase
                    detail.append(result)

            for phase, seeds in seeds_by_phase.items():
                options = {}
                if phase == 'validation' and defense_adjustment:
                    selected = select_defense(settings, metrics['calibration'])
                elif phase == 'validation':
                    eligible_settings = []
                    for key in settings:
                        if key.startswith(('A2', 'A3')):
                            try:
                                business_cases(settings[key])
                            except AssertionError:
                                continue
                            eligible_settings.append(key)
                    assert eligible_settings
                    def distance(key):
                        observed = metrics['calibration'][key].positions[0]
                        return (sum((observed[family] / len(SEEDS) - TARGET[family]) ** 2 for family in FAMILIES),
                                key.startswith('A3'), key)
                    selected = min(eligible_settings, key=distance)
                if phase == 'confirmation':
                    selected = CONFIRMED_CANDIDATE
                if phase != 'calibration':
                    for suffix, option in (('sans-prestige', {'flat': True}), ('trophees-bruts', {'raw': True}),
                                           ('sans-trophees', {'no_titles': True}), ('linear', {'linear': True})):
                        options[f'{selected}-{suffix}'] = option
                    print('Paramètres figés avant validation:', selected, settings[selected], flush=True)
                for index, seed in enumerate(seeds):
                    original_index = next((batch.index(seed) for batch in (SEEDS, VALIDATION, CONFIRMATION)
                                           if seed in batch), index) if defense_adjustment else index
                    season = new_season(original_index, seed, bridge)
                    entries = prepare(season)
                    counts[phase] += sum(season.official.values())
                    for label, params in settings.items():
                        record(season, label, ranking(entries, params))
                    for label, option in options.items():
                        record(season, label, ranking(entries, settings[selected], **option))
                    if index % 10 == 0:
                        print(phase, seed, flush=True)
            bridge.stdin.close()
            if bridge.wait() != 0:
                raise RuntimeError('Le moteur Java a échoué')
    data = {phase: {label: item.report() for label, item in values.items()} for phase, values in metrics.items()}
    matches = [row for row in detail if row['sample'] == phase and row['rank'] == 1]
    baseline = {row['seed']: row['player'] for row in matches if row['formula'] == selected}
    for label in options:
        data[phase][label]['changed_winner'] = sum(
            baseline[row['seed']] != row['player'] for row in matches if row['formula'] == label)
    result = dict(selected=selected, parameters={key: vars(value) for key, value in settings.items()},
                  seeds=seeds_by_phase, fixtures=counts, **data)
    print(f'Résultats : {write_results(name, result, detail, final=True)}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--campaign', type=campaign_name)
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument('--self-test', action='store_true')
    modes.add_argument('--confirmation', action='store_true')
    modes.add_argument('--defense-adjustment', action='store_true')
    args = parser.parse_args()
    controlled()
    if args.self_test:
        business_cases(variants()[CONFIRMED_CANDIDATE])
    else:
        campaign(args.campaign or parser.error('--campaign est obligatoire pour la campagne'),
                 args.confirmation, args.defense_adjustment)
