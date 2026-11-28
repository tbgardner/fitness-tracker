"""Claude Code adapter: turn the JSON result of a non-interactive run (`claude -p ... --output-format json`) into a
neutral usage entry and append it with sdlc/tools/usage_log.py (conventions: Usage rule 2).

Usage:
  claude -p "<instructions>" --output-format json > run.json
  python adapters/claude-code/log_usage.py run.json --subject PLAN-001/TASK-7 --phase implementation --role coder@1 \
      [--round 1] [--packet <hash>] [--runtime "Claude Code 2.x"]

Reads `modelUsage` (per-model tokens and cost, subagents included), `total_cost_usd` (the runtime's estimate),
`duration_ms` and the result's error state. The cost is logged as unit `usd_estimate`, because Claude Code computes it
client-side; on a subscription it is the API-price equivalent of the run, not a charge."""
import argparse, json, os, subprocess, sys, tempfile

ap = argparse.ArgumentParser()
ap.add_argument('result_json')
for k in ('subject', 'phase', 'role'):
    ap.add_argument('--' + k, required=True)
ap.add_argument('--round', type=int); ap.add_argument('--packet'); ap.add_argument('--runtime', default='Claude Code')
ap.add_argument('--root', default='.')
a = ap.parse_args()

r = json.load(open(a.result_json, encoding='utf-8'))
if isinstance(r, list):                     # stream-json collected into a list: use the last result message
    r = next(m for m in reversed(r) if m.get('type') == 'result')
models = {}
for name, u in (r.get('modelUsage') or {}).items():
    models[name] = {'input': int(u.get('inputTokens', 0)), 'output': int(u.get('outputTokens', 0)),
                    'cache_read': int(u.get('cacheReadInputTokens', 0)),
                    'cache_write': int(u.get('cacheCreationInputTokens', 0))}
if not models:                              # older versions: fall back to the top-level usage (main loop only)
    u = r.get('usage') or {}
    models['unknown'] = {'input': int(u.get('input_tokens', 0)), 'output': int(u.get('output_tokens', 0)),
                         'cache_read': int(u.get('cache_read_input_tokens', 0)),
                         'cache_write': int(u.get('cache_creation_input_tokens', 0))}
failed = r.get('is_error') or (r.get('subtype') not in (None, 'success'))
entry = {'phase': a.phase, 'subject': a.subject, 'round': a.round, 'role': a.role, 'runtime': a.runtime,
         'packet': a.packet, 'duration_s': int((r.get('duration_ms') or 0) / 1000), 'models': models,
         'cost': float(r.get('total_cost_usd') or 0), 'unit': 'usd_estimate',
         'outcome': 'failed' if failed else 'done'}
with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False) as f:
    json.dump(entry, f)
tool = os.path.join(a.root, 'sdlc', 'tools', 'usage_log.py')
res = subprocess.run([sys.executable, tool, 'agent', '--from-json', f.name, '--root', a.root])
os.unlink(f.name)
sys.exit(res.returncode)
