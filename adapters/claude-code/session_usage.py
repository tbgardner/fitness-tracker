"""Usage of an interactive Claude Code session, per framework step (conventions: Usage), for products that run the steps
with Claude Code itself (the `sdlc` skill, .claude/skills/sdlc/SKILL.md) instead of `sdlc/run`.

  session_usage.py begin --subject "CP-001 v1" --phase proposal --role proposal@3
  session_usage.py end [--outcome done|blocked|failed]
  session_usage.py status
  session_usage.py hook            # SessionStart / SessionEnd hook (adapters/claude-code/settings.example.json)

`begin` marks the start of a step in this checkout (.sdlc/claude-step.json, not committed). `end` reads the session's
own log (the JSONL transcript Claude Code writes, and its subagents' logs), adds up the tokens of every model response
since `begin`, prices them with prices.yaml (plus sdlc/run.yaml → prices) and appends one agent entry through
sdlc/tools/usage_log.py, so the ledger gets the runtime's own figures, as with log_usage.py for `claude -p` runs.

Which log: SDLC_CLAUDE_TRANSCRIPT, which the SessionStart hook puts in the session's environment (CLAUDE_ENV_FILE);
otherwise the newest log of this folder under ~/.claude/projects (or $CLAUDE_CONFIG_DIR/projects). The SessionEnd hook
logs a step still open when its session ends, with outcome `blocked`; commit that ledger change by hand.
Plain Python 3.9+ and PyYAML."""
import argparse, datetime, glob, json, os, re, subprocess, sys, tempfile
import yaml

HERE = os.path.dirname(os.path.abspath(__file__))
OUTCOMES = ('done', 'blocked', 'failed')


def utc_now():
    return datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0)


def iso(t):
    return t.isoformat().replace('+00:00', 'Z')


def parse_ts(s):
    return datetime.datetime.fromisoformat(s.replace('Z', '+00:00')) if s else None


def repo_root(start):
    p = subprocess.run(['git', 'rev-parse', '--show-toplevel'], cwd=start, capture_output=True, text=True)
    return p.stdout.strip() if p.returncode == 0 else os.path.abspath(start)


def state_path(root):
    return os.path.join(root, '.sdlc', 'claude-step.json')


def load_state(root):
    p = state_path(root)
    return json.load(open(p, encoding='utf-8')) if os.path.isfile(p) else None


def save_state(root, st):
    p = state_path(root)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(st, f, indent=2)


def projects_dir():
    base = os.environ.get('CLAUDE_CONFIG_DIR') or os.path.join(os.path.expanduser('~'), '.claude')
    return os.path.join(base, 'projects')


def find_transcript(cwd):
    """The session's JSONL log: from the SessionStart hook's variable, else the newest log of this folder."""
    t = os.environ.get('SDLC_CLAUDE_TRANSCRIPT')
    if t and os.path.isfile(t):
        return t
    slug = re.sub(r'[^A-Za-z0-9]', '-', os.path.abspath(cwd))
    logs = glob.glob(os.path.join(projects_dir(), slug, '*.jsonl'))
    return max(logs, key=os.path.getmtime) if logs else None


def session_logs(transcript):
    """The session's log and its subagents' logs (<session>/subagents/*.jsonl in current Claude Code versions)."""
    out = [transcript]
    out += sorted(glob.glob(os.path.join(transcript[:-len('.jsonl')], 'subagents', '*.jsonl')))
    return out


def norm_model(m):
    m = re.sub(r'\[.*\]$', '', m or '')            # claude-opus-5-5[1m]
    return re.sub(r'-\d{8}$', '', m)                 # dated ids of older models


def tokens_since(logs, since):
    """{model: {input, output, cache_read, cache_write, cache_write_1h}} of the responses logged at or after `since`.
    A response is logged once per content block with the same usage, so each message id counts once."""
    seen = {}
    for path in logs:
        for line in open(path, encoding='utf-8', errors='replace'):
            try:
                d = json.loads(line)
            except ValueError:
                continue
            if d.get('type') != 'assistant' or not isinstance(d.get('message'), dict):
                continue
            m = d['message']
            u, model = m.get('usage'), norm_model(m.get('model'))
            ts = parse_ts(d.get('timestamp'))
            if not u or not model or model.startswith('<') or (ts and ts < since):
                continue
            seen[(path, m.get('id') or d.get('requestId') or d.get('uuid'))] = (model, u)
    models = {}
    for model, u in seen.values():
        t = models.setdefault(model, {'input': 0, 'output': 0, 'cache_read': 0, 'cache_write': 0, 'cache_write_1h': 0})
        t['input'] += int(u.get('input_tokens') or 0)
        t['output'] += int(u.get('output_tokens') or 0)
        t['cache_read'] += int(u.get('cache_read_input_tokens') or 0)
        cw = int(u.get('cache_creation_input_tokens') or 0)
        one_h = int((u.get('cache_creation') or {}).get('ephemeral_1h_input_tokens') or 0)
        t['cache_write'] += cw - one_h
        t['cache_write_1h'] += one_h
    return models


def prices(root):
    p = yaml.safe_load(open(os.path.join(HERE, 'prices.yaml'), encoding='utf-8'))['models']
    run = os.path.join(root, 'sdlc', 'run.yaml')
    if os.path.isfile(run):
        p.update((yaml.safe_load(open(run, encoding='utf-8')) or {}).get('prices') or {})
    return p


def cost(models, table):
    missing = sorted(m for m in models if m not in table)
    if missing:
        raise SystemExit(f"error: no price for {', '.join(missing)}: add it to sdlc/run.yaml → prices "
                         f"(same shape as adapters/claude-code/prices.yaml); nothing was logged")
    total = 0.0
    for m, t in models.items():
        p = table[m]
        total += sum(t[k] * float(p.get(k, p['cache_write'] * 1.6 if k == 'cache_write_1h' else 0))
                     for k in ('input', 'output', 'cache_read', 'cache_write', 'cache_write_1h')) / 1e6
    return round(total, 6)


def claude_version():
    try:
        return 'Claude Code ' + subprocess.run(['claude', '--version'], capture_output=True, text=True,
                                               timeout=5).stdout.split()[0]
    except Exception:
        return 'Claude Code'


def log_step(root, st, outcome):
    """Append the open step's entry to its ledger; returns usage_log.py's exit code."""
    transcript = st.get('transcript') or find_transcript(root)
    if not transcript or not os.path.isfile(transcript):
        print('No Claude Code session log found (a cloud or web session keeps none here): nothing logged. '
              'Say in the change request that this step is not measured; never type figures in.')
        return 2
    since = parse_ts(st['at'])
    models = tokens_since(session_logs(transcript), since)
    if not models:
        print(f'No model responses in {transcript} since {st["at"]}: nothing logged.')
        return 2
    entry = {'at': st['at'], 'phase': st['phase'], 'subject': st['subject'], 'round': st.get('round'),
             'role': st['role'], 'runtime': st.get('runtime') or claude_version(), 'packet': st.get('packet'),
             'duration_s': int((utc_now() - since).total_seconds()),
             'models': {m: {k: v for k, v in t.items() if k != 'cache_write_1h'} | {'cache_write': t['cache_write'] +
                            t['cache_write_1h']} for m, t in models.items()},
             'cost': cost(models, prices(root)), 'unit': 'usd_estimate', 'outcome': outcome}
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False) as f:
        json.dump(entry, f)
    try:
        res = subprocess.run([sys.executable, os.path.join(root, 'sdlc', 'tools', 'usage_log.py'), 'agent',
                              '--from-json', f.name, '--root', root])
    finally:
        os.unlink(f.name)
    if res.returncode == 0:
        tok = sum(t['input'] + t['output'] + t['cache_read'] + t['cache_write'] + t['cache_write_1h']
                  for t in models.values())
        print(f"Logged {st['subject']} ({st['phase']}, {st['role']}): {tok:,} tokens, "
              f"{entry['cost']} usd_estimate, {entry['duration_s']}s, outcome {outcome}.")
    return res.returncode


def hook(root):
    """SessionStart: give the session's commands its log's path. SessionEnd: log a step left open in this session."""
    data = json.load(sys.stdin)
    transcript = data.get('transcript_path')
    if data.get('hook_event_name') == 'SessionStart':
        env = os.environ.get('CLAUDE_ENV_FILE')
        if env and transcript:
            with open(env, 'a', encoding='utf-8') as f:
                f.write(f"export SDLC_CLAUDE_TRANSCRIPT='{transcript}'\n")
        return 0
    if data.get('hook_event_name') == 'SessionEnd':
        st = load_state(root)
        if st and (not st.get('transcript') or st['transcript'] == transcript):
            st['transcript'] = transcript
            log_step(root, st, 'blocked')
            os.unlink(state_path(root))
    return 0


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    ap.add_argument('--root', help='repository root (default: the git checkout of the current folder)')
    sub = ap.add_subparsers(dest='cmd', required=True)
    b = sub.add_parser('begin')
    for k in ('subject', 'phase', 'role'):
        b.add_argument('--' + k, required=True)
    b.add_argument('--round', type=int); b.add_argument('--packet')
    e = sub.add_parser('end')
    e.add_argument('--outcome', choices=OUTCOMES, default='done')
    sub.add_parser('status'); sub.add_parser('hook')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else repo_root(os.environ.get('CLAUDE_PROJECT_DIR') or os.getcwd())

    if a.cmd == 'hook':
        return hook(root)
    st = load_state(root)
    if a.cmd == 'status':
        print(json.dumps(st, indent=2) if st else 'No step open.')
        return 0
    if a.cmd == 'begin':
        if st:
            raise SystemExit(f"error: {st['subject']} ({st['phase']}) is still open since {st['at']}: "
                             f"run `session_usage.py end` first")
        st = {'at': iso(utc_now()), 'subject': a.subject, 'phase': a.phase, 'role': a.role, 'round': a.round,
              'packet': a.packet, 'transcript': find_transcript(root)}
        save_state(root, st)
        print(f"Step open: {a.subject} ({a.phase}, {a.role}) since {st['at']}; "
              f"session log: {st['transcript'] or 'not found (usage will not be measured)'}")
        return 0
    if not st:
        raise SystemExit('error: no step open: run `session_usage.py begin …` when the step starts')
    rc = log_step(root, st, a.outcome)
    if rc in (0, 2):
        os.unlink(state_path(root))
    return 0 if rc == 2 else rc


if __name__ == '__main__':
    sys.exit(main())
