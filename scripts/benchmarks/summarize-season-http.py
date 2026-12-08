"""Summarize committed HTTP timings from season-http.mjs without exposing accounts."""
import argparse
import codecs
import json
import math
import statistics
from collections import defaultdict
from pathlib import Path


def describe(data):
    groups = defaultdict(list)
    for row in data['samples']:
        groups[row['format'], row['phase'], row['operation']].append(row)
    return [{
        'format': format_name, 'phase': phase, 'operation': operation, 'n': len(group),
        'median_ms': round(statistics.median(times), 2), 'max_ms': round(times[-1], 2),
        'p95_ms': round(times[math.ceil(.95 * len(times)) - 1], 2) if len(times) >= 30 else None,
        'max_body_bytes': max(row['bytes'] for row in group),
        'errors': sum(row['status'] >= 400 for row in group),
    } for (format_name, phase, operation), group in sorted(groups.items())
        if (times := sorted(row['ms'] for row in group))]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input', type=Path)
    raw = parser.parse_args().input.read_bytes()
    encoding = 'utf-16' if raw.startswith((codecs.BOM_UTF16_LE, codecs.BOM_UTF16_BE)) else 'utf-8-sig'
    data = json.loads(raw.decode(encoding))
    print(json.dumps(describe(data), indent=2))
