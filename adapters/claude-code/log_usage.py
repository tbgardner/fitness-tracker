"""Claude Code adapter: turn the JSON result of a non-interactive run (`claude -p ... --output-format json`) into a
neutral usage entry and append it with sdlc/tools/usage_log.py (conventions: Usage rule 2).

Usage:
  claude -p "<instructions>" --output-format json > run.json
  python adapters/claude-code/log_usage.py run.json --subject PLAN-001/TASK-7 --phase implementation --role coder@1 \
      [--round 1] [--packet <hash>] [--runtime "Claude Code 2.x"] [--baseline earlier-run.json] [--duration 340]

Reads `modelUsage` (per-model tokens and cost, subagents included), `total_cost_usd` (the runtime's estimate),
`duration_ms` and the result's error state. The cost is logged as unit `usd_estimate`, because Claude Code computes it
client-side; on a subscription it is the API-price equivalent of the run, not a charge.

A resumed session (`claude -p --resume <id>`) reports `modelUsage` and `total_cost_usd` for the WHOLE session, every
earlier run of it included (L-049); `duration_ms` is this run's only, and only its last turn when a background task woke the agent again: pass the
measured seconds as --duration (L-094). Pass the last result of the session being
resumed as --baseline and the entry holds only what this run added (`run_delta`)."""
import argparse, json, os, subprocess, sys, tempfile

TOKENS = (('input', 'inputTokens'), ('output', 'outputTokens'), ('cache_read', 'cacheReadInputTokens'),
          ('cache_write', 'cacheCreationInputTokens'))


def load_result(path):
    r = json.load(open(path, encoding='utf-8'))
    if isinstance(r, list):                 # stream-json collected into a list: use the last result message
        r = next(m for m in reversed(r) if m.get('type') == 'result')
    return r


def run_delta(r, base):
    """`r` with modelUsage and total_cost_usd reduced to what this run added to the session `base` ended with.
    Returns (result, note). If any figure went down, the runtime already reported this run alone: `r` is returned
    unchanged, with a note saying so."""
    if not base:
        return r, None
    cur, old = r.get('modelUsage') or {}, base.get('modelUsage') or {}
    cost, old_cost = float(r.get('total_cost_usd') or 0), float(base.get('total_cost_usd') or 0)
    lower = [f'{m} {k}' for m, u in old.items() for _, k in TOKENS
             if int((cur.get(m) or {}).get(k, 0)) < int(u.get(k, 0))]
    if cost < old_cost - 1e-9:
        lower.append('total_cost_usd')
    if lower:
        return r, f'figures below the resumed session\'s ({", ".join(lower)}): logged as this run\'s own'
    mu = {}
    for m, u in cur.items():
        b = old.get(m) or {}
        d = dict(u)
        for _, k in TOKENS:
            d[k] = int(u.get(k, 0)) - int(b.get(k, 0))
        if 'costUSD' in u:
            d['costUSD'] = round(float(u['costUSD']) - float(b.get('costUSD') or 0), 9)
        if any(d[k] for _, k in TOKENS):
            mu[m] = d
    if not mu and cur:                      # nothing added (e.g. an error before the first call): keep one model at 0
        m = next(iter(cur))
        mu[m] = {**cur[m], **{k: 0 for _, k in TOKENS}}
    out = dict(r, modelUsage=mu, total_cost_usd=round(cost - old_cost, 9))
    return out, f'resumed session: logged this run only (session total {cost:.4f} USD, earlier runs {old_cost:.4f})'


def entry(r, a):
    models = {}
    for name, u in (r.get('modelUsage') or {}).items():
        models[name] = {k: int(u.get(src, 0)) for k, src in TOKENS}
    if not models:                          # older versions: fall back to the top-level usage (main loop only)
        u = r.get('usage') or {}
        models['unknown'] = {'input': int(u.get('input_tokens', 0)), 'output': int(u.get('output_tokens', 0)),
                             'cache_read': int(u.get('cache_read_input_tokens', 0)),
                             'cache_write': int(u.get('cache_creation_input_tokens', 0))}
    failed = r.get('is_error') or (r.get('subtype') not in (None, 'success'))
    return {'phase': a.phase, 'subject': a.subject, 'round': a.round, 'role': a.role, 'runtime': a.runtime,
            'packet': a.packet, 'duration_s': int((r.get('duration_ms') or 0) / 1000) if a.duration is None else a.duration, 'models': models,
            'cost': float(r.get('total_cost_usd') or 0), 'unit': 'usd_estimate',
            'outcome': 'failed' if failed else 'done'}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('result_json')
    for k in ('subject', 'phase', 'role'):
        ap.add_argument('--' + k, required=True)
    ap.add_argument('--round', type=int); ap.add_argument('--packet'); ap.add_argument('--runtime', default='Claude Code')
    ap.add_argument('--root', default='.')
    ap.add_argument('--duration', type=int, help='seconds the run took, measured by the caller (default: duration_ms)')
    ap.add_argument('--baseline', help="the resumed session's previous result: log only what this run added")
    a = ap.parse_args()

    r, note = run_delta(load_result(a.result_json), load_result(a.baseline) if a.baseline else None)
    if note:
        sys.stderr.write(f'log_usage: {note}\n')
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False) as f:
        json.dump(entry(r, a), f)
    tool = os.path.join(a.root, 'sdlc', 'tools', 'usage_log.py')
    res = subprocess.run([sys.executable, tool, 'agent', '--from-json', f.name, '--root', a.root])
    os.unlink(f.name)
    sys.exit(res.returncode)


if __name__ == '__main__':
    main()
