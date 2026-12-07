"""Write calibration results to a new private directory for each run."""

import csv
import json
import re
import stat
from pathlib import Path
from tempfile import mkdtemp


def campaign_name(value: str) -> str:
    if not isinstance(value, str) or not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9_-]{0,63}', value):
        raise ValueError('Utiliser un nom de campagne de 1 à 64 caractères (lettres, chiffres, _ ou -).')
    return value


def new_campaign_directory(name: str) -> Path:
    name = campaign_name(name)
    root = Path(mkdtemp(prefix='coach-awards-')).resolve(strict=True)
    # Prefix the validated name so even Windows device names (e.g. CON) are ordinary names.
    output = root / f'campaign-{name}'
    output.mkdir(mode=0o700)
    attributes = getattr(output.lstat(), 'st_file_attributes', 0)
    if (output.is_symlink() or attributes & stat.FILE_ATTRIBUTE_REPARSE_POINT
            or output.resolve(strict=True).parent != root):
        raise ValueError('Le répertoire de campagne doit appartenir à la racine privée.')
    return output


def write_results(name, metrics, rows, *, final=False) -> Path:
    output = new_campaign_directory(name)
    filename = 'top5.csv' if final else 'podiums.csv'
    with (output / filename).open('x', encoding='utf-8', newline='') as file:
        writer = csv.DictWriter(file, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    with (output / 'metrics.json').open('x', encoding='utf-8') as file:
        file.write(json.dumps(metrics, ensure_ascii=final, indent=2, sort_keys=final))
    return output
