import codecs
import json
import subprocess
import sys
import unittest
from pathlib import Path


SCRIPT = Path(__file__).with_name('summarize-season-http.py')


def run_summary(raw, *args):
    return subprocess.run([sys.executable, '-B', str(SCRIPT), *args], input=raw,
                          capture_output=True, check=False)


class SummarizeSeasonHttpTest(unittest.TestCase):
    def test_summary_from_stdin_preserves_metrics_and_bom_support(self):
        samples = [{'format': 'FULL_18', 'phase': 'normal', 'operation': 'season',
                    'ms': ms, 'bytes': size, 'status': status}
                   for ms, size, status in [(10, 100, 200), (30, 200, 409)]]
        document = json.dumps({'samples': samples})
        for raw in (document.encode(), codecs.BOM_UTF8 + document.encode(), document.encode('utf-16')):
            with self.subTest(prefix=raw[:4]):
                result = run_summary(raw)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(json.loads(result.stdout), [
                    {'format': 'FULL_18', 'phase': 'normal', 'operation': 'season', 'n': 2,
                     'median_ms': 20, 'max_ms': 30, 'p95_ms': None, 'max_body_bytes': 200, 'errors': 1},
                ])

    def test_refuses_path_arguments_and_invalid_json(self):
        for filename in ('../secret.json', str(SCRIPT.resolve())):
            with self.subTest(filename=filename):
                result = run_summary(b'{"samples":[]}', filename)
                self.assertEqual(result.returncode, 2)
                self.assertIn(b'unrecognized arguments', result.stderr)
                self.assertEqual(result.stdout, b'')
        result = run_summary(b'not JSON')
        self.assertEqual(result.returncode, 2)
        self.assertIn(b'stdin must contain a valid', result.stderr)


if __name__ == '__main__':
    unittest.main()
