"""Replay an original Case's exact inputs as a LOCAL preflight, not a new official Case."""
import json
import os
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parent
run_id = sys.argv[1] if len(sys.argv) > 1 else 'run_440503c609424e4aa039b9abdd744a1e'
case_path = root / 'results' / (run_id + '-case.json')
if not case_path.exists():
    case_path = root.parent / 'docs/stage3/evidence/official' / (run_id + '-case.json')
case = json.loads(case_path.read_text())
output = root / 'retest-results' / run_id
output.mkdir(parents=True, exist_ok=True)
env = dict(os.environ)
env['PREFLIGHT_INPUTS'] = json.dumps([step['prompt'] for step in case['case']['steps']])
command = [env.get('DOCKER', 'docker'), 'run', '--rm', '-e', 'PREFLIGHT_INPUTS']
for name in ['GEMINI_API_KEY', 'GEMINI_MODEL', 'FINNHUB_API_KEY', 'ALPHA_VANTAGE_API_KEY',
             'MARKETAUX_API_TOKEN', 'FMP_API_KEY', 'TWELVE_DATA_API_KEY', 'SENTISENSE_API_KEY']:
    command += ['-e', name]
command += ['--mount', f'type=bind,source={output},target=/results',
            'marketintel-kuma:retest', 'python', 'preflight.py']
subprocess.run(command, env=env, check=True)
