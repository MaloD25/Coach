import csv
import json
import os
import subprocess
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory, mkdtemp
from unittest.mock import patch

from campaign_output import new_campaign_directory, write_results


class CampaignOutputTest(unittest.TestCase):
    def setUp(self):
        private = TemporaryDirectory()
        self.addCleanup(private.cleanup)
        self.root = Path(private.name).resolve()

    def test_refuses_paths_before_creating_a_directory(self):
        with patch('campaign_output.mkdtemp') as create:
            for name in ('..', '../outside', r'..\outside', 'nested/run', '/outside',
                         r'C:\outside', r'\\server\share', 'a:stream', '.', '', 'a' * 65):
                with self.subTest(name=name), self.assertRaises(ValueError):
                    new_campaign_directory(name)
            create.assert_not_called()

    def test_writes_the_existing_csv_and_json_formats_to_separate_new_runs(self):
        rows = [{'rank': 1, 'player': 'Élodie'}]
        metrics = {'matches': 1, 'label': 'Édition'}
        with patch('campaign_output.mkdtemp', side_effect=lambda **kwargs: mkdtemp(dir=self.root, **kwargs)):
            ordinary = write_results('reference', metrics, rows)
            final = write_results('reference', metrics, rows, final=True)
        self.assertNotEqual(ordinary, final)
        for output, csv_name in ((ordinary, 'podiums.csv'), (final, 'top5.csv')):
            self.assertEqual(self.root, output.resolve().parents[1])
            self.assertEqual({'metrics.json', csv_name}, {file.name for file in output.iterdir()})
            self.assertEqual(metrics, json.loads((output / 'metrics.json').read_text(encoding='utf-8')))
            with (output / csv_name).open(encoding='utf-8', newline='') as file:
                self.assertEqual([{'rank': '1', 'player': 'Élodie'}], list(csv.DictReader(file)))

    def test_rejects_an_existing_symlink_to_another_directory(self):
        destination = self.root / 'campaign-reference'
        with TemporaryDirectory() as external:
            try:
                destination.symlink_to(external, target_is_directory=True)
            except OSError as exc:
                self.skipTest(f'Création de lien symbolique indisponible : {exc}')
            with patch('campaign_output.mkdtemp', return_value=str(self.root)), self.assertRaises(FileExistsError):
                new_campaign_directory('reference')
            self.assertEqual([], list(Path(external).iterdir()))

    @unittest.skipUnless(os.name == 'nt', 'Jonctions propres à Windows')
    def test_rejects_an_existing_windows_junction(self):
        destination = self.root / 'campaign-reference'
        with TemporaryDirectory() as external:
            env = dict(os.environ, COACH_TEST_JUNCTION=str(destination), COACH_TEST_TARGET=external)
            result = subprocess.run(
                ['powershell.exe', '-NoProfile', '-NonInteractive', '-Command',
                 'New-Item -ItemType Junction -Path $env:COACH_TEST_JUNCTION -Target $env:COACH_TEST_TARGET'],
                env=env, capture_output=True,
            )
            if result.returncode:
                self.skipTest('Création de jonction indisponible sur ce système')
            with patch('campaign_output.mkdtemp', return_value=str(self.root)), self.assertRaises(FileExistsError):
                new_campaign_directory('reference')
            self.assertEqual([], list(Path(external).iterdir()))

    def test_does_not_overwrite_either_output(self):
        for filename in ('podiums.csv', 'metrics.json'):
            with self.subTest(filename=filename), TemporaryDirectory(dir=self.root) as campaign:
                output = Path(campaign)
                existing = output / filename
                existing.write_text('contenu antérieur', encoding='utf-8')
                with patch('campaign_output.new_campaign_directory', return_value=output), self.assertRaises(FileExistsError):
                    write_results('reference', {'matches': 1}, [{'rank': 1}])
                self.assertEqual('contenu antérieur', existing.read_text(encoding='utf-8'))
