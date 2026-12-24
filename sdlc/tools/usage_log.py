"""Append one usage entry to the right ledger (conventions: Usage). The ledger is chosen by following the
subject's parents up to its Brief: sdlc/usage/BRF-NNN.yaml, or sdlc/usage/product.yaml for product-level work.

Agent run (normally called by an adapter, with the runtime's own figures):
  usage_log.py agent --subject PLAN-001/TASK-7 --phase implementation --role coder@1 --runtime "<name version>" \
      --model <id> --input N --output N [--cache-read N] [--cache-write N] [--model ... repeated] \
      --cost 1.23 --unit usd_estimate [--duration-s 340] [--round 1] [--packet <hash>] [--outcome done] [--at <UTC>]
  usage_log.py agent --from-json run.json     # same fields as an entry, e.g. produced by an adapter
Human time at a gate:
  usage_log.py human --subject "ARCH-001 v6" --phase architecture --who "Tiberiu (tech lead)" --activity approval --minutes 10
Mark phases done before logging started (never estimate them):
  usage_log.py not-measured --brief BRF-001 --phases intake proposal test_design architecture planning
Options: --root <repository root> (default: found from the current folder). Exit code 1 on invalid input.

Agents can run in parallel (`sdlc/run wave`), so every read-append-write of a ledger holds an exclusive lock
(.sdlc/locks/usage-<ledger>.lock, outside git) and the file is replaced atomically: no entry is lost."""
import argparse, contextlib, datetime, json, os, sys, tempfile, yaml
from sdlc_lib import brief_of, find_root, PHASES

AGENT_KEYS = ('kind', 'at', 'phase', 'subject', 'round', 'role', 'runtime', 'packet', 'duration_s', 'models', 'cost',
              'unit', 'outcome')
HUMAN_KEYS = ('kind', 'at', 'phase', 'subject', 'who', 'activity', 'minutes')
ACTIVITIES = ('approval', 'answering_questions', 'review', 'acceptance_demo', 'human_task')
OUTCOMES = ('done', 'blocked', 'failed')


def ledger_path(root, brief):
    return os.path.join(root, 'sdlc', 'usage', f'{brief or "product"}.yaml')


@contextlib.contextmanager
def ledger_lock(root, brief):
    """Exclusive lock for one ledger, across processes (POSIX flock; msvcrt on Windows)."""
    d = os.path.join(root, '.sdlc', 'locks')
    os.makedirs(d, exist_ok=True)
    try:
        import fcntl
    except ImportError:
        fcntl = None
    with open(os.path.join(d, f'usage-{brief or "product"}.lock'), 'a+') as f:
        if fcntl:
            fcntl.flock(f.fileno(), fcntl.LOCK_EX)
        else:
            import msvcrt
            f.seek(0)
            msvcrt.locking(f.fileno(), msvcrt.LK_LOCK, 1)
        try:
            yield
        finally:
            if fcntl:
                fcntl.flock(f.fileno(), fcntl.LOCK_UN)
            else:
                f.seek(0)
                msvcrt.locking(f.fileno(), msvcrt.LK_UNLCK, 1)


def load_ledger(root, brief):
    p = ledger_path(root, brief)
    if os.path.isfile(p):
        return yaml.safe_load(open(p, encoding='utf-8')) or {}
    title = None
    if brief:
        from sdlc_lib import artifact_meta
        title = artifact_meta(root, brief).get('title')
    return {'brief': brief, 'title': title, 'not_measured': [], 'entries': []}


def save_ledger(root, brief, led):
    p = ledger_path(root, brief)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    head = ('# Usage ledger — generated and appended by sdlc/tools/usage_log.py; do not edit by hand.\n'
            '# Format: sdlc/templates/usage.yaml. Report: sdlc/tools/usage_report.py ' + (brief or 'product') + '\n')
    fd, tmp = tempfile.mkstemp(dir=os.path.dirname(p), prefix='.usage-', suffix='.tmp')
    with os.fdopen(fd, 'w', encoding='utf-8') as f:
        f.write(head + yaml.safe_dump(led, sort_keys=False, allow_unicode=True, width=120))
    os.replace(tmp, p)
    return p


def validate(e):
    err = []
    if e.get('phase') not in PHASES:
        err.append(f"phase must be one of {', '.join(PHASES)}")
    if not e.get('subject'):
        err.append('subject is required')
    if e['kind'] == 'agent':
        for k in ('role', 'runtime', 'unit'):
            if not e.get(k):
                err.append(f'{k} is required for agent runs')
        if not isinstance(e.get('models'), dict) or not e['models']:
            err.append('at least one model with token counts is required')
        else:
            for m, u in e['models'].items():
                u = u if isinstance(u, dict) else {}
                for k in ('input', 'output'):
                    if not isinstance(u.get(k), int) or u[k] < 0:
                        err.append(f'{m}: {k} must be a non-negative integer')
                for k in ('cache_read', 'cache_write'):
                    if not isinstance(u.get(k) or 0, int):
                        err.append(f'{m}: {k} must be an integer')
        if not isinstance(e.get('cost'), (int, float)) or e['cost'] < 0:
            err.append('cost must be a non-negative number')
        if not isinstance(e.get('duration_s') or 0, (int, float)):
            err.append('duration_s must be a number of seconds')
        if e.get('outcome') not in OUTCOMES:
            err.append(f"outcome must be one of {', '.join(OUTCOMES)}")
    else:
        if not e.get('who'):
            err.append('who is required')
        if e.get('activity') not in ACTIVITIES:
            err.append(f"activity must be one of {', '.join(ACTIVITIES)}")
        if not isinstance(e.get('minutes'), (int, float)) or e['minutes'] < 0:
            err.append('minutes must be a non-negative number')
    return err


def now():
    return datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0).isoformat().replace('+00:00', 'Z')


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest='cmd', required=True)
    a = sub.add_parser('agent')
    a.add_argument('--from-json')
    for k in ('subject', 'phase', 'role', 'runtime', 'unit', 'packet', 'at'):
        a.add_argument('--' + k)
    a.add_argument('--outcome', default='done'); a.add_argument('--round', type=int)
    a.add_argument('--duration-s', type=int); a.add_argument('--cost', type=float)
    a.add_argument('--model', action='append', default=[])
    for k in ('input', 'output', 'cache-read', 'cache-write'):
        a.add_argument('--' + k, type=int, action='append', default=[])
    h = sub.add_parser('human')
    for k in ('subject', 'phase', 'who', 'activity', 'at'):
        h.add_argument('--' + k)
    h.add_argument('--minutes', type=float)
    n = sub.add_parser('not-measured')
    n.add_argument('--brief', required=True); n.add_argument('--phases', nargs='+', required=True)
    for p in (a, h, n):
        p.add_argument('--root')
    o = ap.parse_args()
    root = os.path.abspath(o.root) if o.root else find_root(os.getcwd())

    if o.cmd == 'not-measured':
        bad = [p for p in o.phases if p not in PHASES]
        if bad:
            sys.exit(f'error: unknown phases {bad}')
        with ledger_lock(root, o.brief):
            led = load_ledger(root, o.brief)
            led['not_measured'] = sorted(set(led.get('not_measured') or []) | set(o.phases), key=PHASES.index)
            print(save_ledger(root, o.brief, led))
        return

    if o.cmd == 'agent':
        if o.from_json:
            e = json.load(open(o.from_json, encoding='utf-8'))
            e['kind'] = 'agent'
            e.setdefault('at', now()); e.setdefault('outcome', 'done')
        else:
            n_models = len(o.model)
            if not (len(o.input) == len(o.output) == n_models) or len(o.cache_read) not in (0, n_models) \
                    or len(o.cache_write) not in (0, n_models):
                sys.exit('error: give --input and --output (and optionally --cache-read/--cache-write) once per --model')
            models = {}
            for i, m in enumerate(o.model):
                models[m] = {'input': o.input[i], 'output': o.output[i],
                             'cache_read': o.cache_read[i] if o.cache_read else 0,
                             'cache_write': o.cache_write[i] if o.cache_write else 0}
            e = {'kind': 'agent', 'at': o.at or now(), 'phase': o.phase, 'subject': o.subject, 'round': o.round,
                 'role': o.role, 'runtime': o.runtime, 'packet': o.packet, 'duration_s': o.duration_s,
                 'models': models, 'cost': o.cost, 'unit': o.unit, 'outcome': o.outcome}
        e = {k: e.get(k) for k in AGENT_KEYS}
    else:
        e = {'kind': 'human', 'at': o.at or now(), 'phase': o.phase, 'subject': o.subject, 'who': o.who,
             'activity': o.activity, 'minutes': o.minutes}
        e = {k: e.get(k) for k in HUMAN_KEYS}

    errs = validate(e)
    if errs:
        sys.exit('error: ' + '; '.join(errs))
    try:
        brief = brief_of(root, e['subject'])
    except LookupError as ex:
        sys.exit(f'error: {ex}')
    with ledger_lock(root, brief):
        led = load_ledger(root, brief)
        led.setdefault('entries', []).append(e)
        p = save_ledger(root, brief, led)
    print(f"{os.path.relpath(p, root)}: +1 {e['kind']} entry ({e['phase']}, {e['subject']}); {len(led['entries'])} entries")


if __name__ == '__main__':
    main()
