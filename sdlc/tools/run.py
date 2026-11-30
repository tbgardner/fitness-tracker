"""sdlc/run — the orchestrator's steps as commands (orchestrator card v3). Each command does ONE step, prints
Done / Found / Next / Waiting for, and stops. Nothing runs in the background and nothing starts on its own.

  sdlc/run status                 ready, open, merged and blocked tasks of the plan; run settings
  sdlc/run start TASK-n           S1: branch + worktree from the protected branch, context packet
  sdlc/run implement TASK-n       S2: the coding or test agent, headless, through the agent adapter (usage logged)
  sdlc/run pr TASK-n              S3: local checks, push, change request, pipeline result

Settings: sdlc/run.yaml. Local state (gitignored): .sdlc/tasks/, .sdlc/packets/, .sdlc/worktrees/.
Exit code 1 when the step failed or isn't allowed now."""
import argparse, datetime, glob, importlib.util, json, os, re, shlex, subprocess, sys, tempfile, yaml
from sdlc_lib import find_root, matches

ROOT = find_root(os.getcwd())
os.chdir(ROOT)
CFG = yaml.safe_load(open(os.path.join(ROOT, 'sdlc', 'run.yaml'), encoding='utf-8'))
PLAN_PATH = os.path.join(ROOT, CFG['plan'])
PLAN = yaml.safe_load(open(PLAN_PATH, encoding='utf-8'))
PLAN_ID = PLAN['id']
TASKS = {t['id']: t for t in PLAN['tasks']}
BASE, REMOTE = CFG.get('base', 'main'), CFG.get('remote', 'origin')
STATE_DIR = os.path.join(ROOT, '.sdlc', 'tasks')
TITLE_RE = re.compile(r'^(PLAN-\d{3})/(TASK-\d+):')


# ---------------------------------------------------------------- helpers
def sh(cmd, cwd=ROOT, check=True, capture=True):
    p = subprocess.run(cmd, cwd=cwd, shell=isinstance(cmd, str), capture_output=capture, text=True)
    if check and p.returncode != 0:
        raise SystemExit(f"error: {cmd if isinstance(cmd, str) else ' '.join(cmd)}\n{(p.stderr or p.stdout or '').strip()}")
    return p


def report(done, found=None, nxt=None, waiting=None, ok=True):
    print('\n' + '=' * 72)
    print(f"Done:        {done}")
    for f in (found or []):
        print(f"Found:       {f}")
    if nxt:
        print(f"Next:        {nxt}")
    if waiting:
        print(f"Waiting for: {waiting}")
    print('=' * 72)
    sys.exit(0 if ok else 1)


def state_path(task):
    return os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.yaml')


def load_state(task):
    p = state_path(task)
    return yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None


def save_state(task, st):
    os.makedirs(STATE_DIR, exist_ok=True)
    st['updated'] = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
    with open(state_path(task), 'w', encoding='utf-8') as f:
        yaml.safe_dump(st, f, sort_keys=False, allow_unicode=True)


def merged_tasks():
    """Tasks whose change request is merged into the protected branch (title PLAN-NNN/TASK-n: ...), plus tasks
    that a merged task depends on (human tasks leave no change request; their dependents prove they're done)."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    subjects = sh(['git', 'log', f'{REMOTE}/{BASE}', '--format=%s']).stdout.splitlines()
    done = {m.group(2) for s in subjects if (m := TITLE_RE.match(s)) and m.group(1) == PLAN_ID}
    todo = list(done)
    while todo:
        for d in TASKS.get(todo.pop(), {}).get('depends_on') or []:
            if d not in done:
                done.add(d); todo.append(d)
    return done


def open_tasks(merged):
    """Tasks started with sdlc/run, or with an open change request on the platform (also ones opened by hand)."""
    out = set()
    for p in glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-TASK-*.yaml')):
        out.add(os.path.basename(p)[len(PLAN_ID) + 1:-5])
    for cr in platform().list_change_requests():
        m = TITLE_RE.match(cr['title'])
        if m and m.group(1) == PLAN_ID:
            out.add(m.group(2))
    return sorted((t for t in out if t not in merged), key=lambda x: int(x[5:]))


def card_version(role):
    text = open(os.path.join(ROOT, 'sdlc', 'agents', f'{role}.md'), encoding='utf-8').read()
    m = re.search(r'^version:\s*(\S+)', text, re.M)
    return m.group(1) if m else '?'


def need_task(task):
    if task not in TASKS:
        raise SystemExit(f'error: {task} is not in {PLAN_ID}')
    return TASKS[task]


def need_state(task, step):
    st = load_state(task)
    if not st:
        report(f'nothing: {task} has not been started.', nxt=f'sdlc/run start {task}', waiting='your start signal', ok=False)
    if step not in st['steps']:
        report(f'nothing: {task} has not done {step} yet.', ok=False)
    return st


def platform():
    path = os.path.join(ROOT, CFG['adapters']['platform'])
    spec = importlib.util.spec_from_file_location('platform_adapter', path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def changed_paths(worktree):
    sh(['git', 'fetch', '--quiet', REMOTE, BASE], cwd=worktree)
    out = sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=worktree).stdout
    return [l for l in out.splitlines() if l]


# ---------------------------------------------------------------- status
def cmd_status(_):
    merged = merged_tasks()
    opened = open_tasks(merged)
    ready, waiting = [], []
    for tid, t in TASKS.items():
        if tid in merged or tid in opened:
            continue
        deps = t.get('depends_on') or []
        (ready if all(d in merged for d in deps) else waiting).append(tid)
    print(f"{PLAN_ID} v{PLAN.get('version')} ({PLAN.get('status')}) — {len(TASKS)} tasks")
    print(f"Run settings: {CFG['settings']}")
    print(f"Merged ({len(merged)}): {', '.join(sorted(merged, key=lambda x: int(x[5:]))) or '-'}")
    for tid in opened:
        st = load_state(tid)
        if st:
            cr = st.get('change_request') or {}
            print(f"Open:   {tid} — last step {st['steps'][-1]}" + (f", change request {cr.get('url')}" if cr else ''))
        else:
            print(f"Open:   {tid} — change request open on the platform (not started with sdlc/run)")
    print('Ready:')
    for tid in ready:
        t = TASKS[tid]
        print(f"  {tid:8} {t.get('executor', 'agent'):5} {t.get('type', ''):6} {t['title']}")
    print(f"Waiting for dependencies: {len(waiting)} tasks")
    if PLAN.get('status') != 'approved':
        print(f"Note: {PLAN_ID} is {PLAN.get('status')}; tasks can't start until it is approved.")


# ---------------------------------------------------------------- S1 start
def cmd_start(a):
    t = need_task(a.task)
    merged = merged_tasks()
    if a.task in merged:
        report(f'nothing: {a.task} is already merged.', ok=False)
    if load_state(a.task):
        report(f'nothing: {a.task} is already started (see sdlc/run status).', ok=False)
    opened = open_tasks(merged)
    if len(opened) >= int(CFG['settings'].get('max_parallel', 1)):
        report(f"nothing: {', '.join(opened)} is still open and max_parallel is {CFG['settings'].get('max_parallel', 1)}.",
               waiting=f'{opened[0]} to be merged, or a change to max_parallel in sdlc/run.yaml', ok=False)
    missing = [d for d in t.get('depends_on') or [] if d not in merged]
    if missing:
        report(f"nothing: {a.task} depends on {', '.join(missing)}, not merged yet.", ok=False)

    if t.get('executor') == 'human':
        runbook = glob.glob(os.path.join(os.path.dirname(PLAN_PATH), 'runbooks', f'{a.task}.md'))
        save_state(a.task, {'task': a.task, 'executor': 'human', 'steps': ['S1']})
        dod = '\n'.join(f'             - {d}' for d in t.get('definition_of_done') or [])
        report(f"S1 Start — {a.task} is a human task: {t['title']}.\n"
               f"             Runbook: {os.path.relpath(runbook[0], ROOT) if runbook else 'none'}\n"
               f"             Definition of done:\n{dod}",
               waiting='you to do the task and confirm each item')

    branch = f'task/{PLAN_ID}-{a.task}'
    worktree = os.path.join(ROOT, '.sdlc', 'worktrees', a.task)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-b', branch, worktree, f'{REMOTE}/{BASE}'])
    role = 'implementation-test' if t.get('type') == 'test' and t.get('writes_tests') else 'coder'
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    plan_in_wt = os.path.join(worktree, CFG['plan'])
    out = sh([sys.executable, os.path.join(worktree, 'sdlc', 'tools', 'build_context.py'), plan_in_wt, a.task,
              '--role', role, '-o', packet], cwd=worktree, check=False)
    if out.returncode != 0:
        sh(['git', 'worktree', 'remove', '--force', worktree]); sh(['git', 'branch', '-D', branch])
        report(f'S1 Start failed — build_context.py could not build the packet for {a.task}.',
               found=[l for l in (out.stderr + out.stdout).splitlines() if l.strip()][-10:], ok=False)
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    review = re.search(r'review_mode: (\w+)', open(packet, encoding='utf-8').read())
    save_state(a.task, {'task': a.task, 'executor': 'agent', 'branch': branch, 'worktree': worktree,
                        'role': f'{role}@{card_version(role)}', 'packet': packet, 'packet_hash': phash,
                        'review_mode': review.group(1) if review else None, 'agent_session': None,
                        'change_request': None, 'steps': ['S1']})
    report(f"S1 Start — {a.task}: {t['title']}\n"
           f"             branch {branch} from {REMOTE}/{BASE}, worktree {os.path.relpath(worktree, ROOT)}\n"
           f"             packet {os.path.relpath(packet, ROOT)} (role {role}, hash {phash[:12]}…), "
           f"review mode {review.group(1) if review else '?'}",
           nxt=f'sdlc/run implement {a.task} — runs the {role} agent headless; its usage is logged',
           waiting='your go')


# ---------------------------------------------------------------- S2 implement
def cmd_implement(a):
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    if st.get('executor') == 'human':
        report(f'nothing: {a.task} is a human task.', ok=False)
    if 'S2' in st['steps']:
        report(f'nothing: the agent already ran for {a.task}. Fixes go through `sdlc/run fix` (not built yet).', ok=False)
    role = st['role'].split('@')[0]
    summary = os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.implement.json')
    cmd = [sys.executable, os.path.join(ROOT, CFG['adapters']['agent']), '--packet', st['packet'],
           '--packet-hash', st['packet_hash'], '--worktree', st['worktree'], '--subject', f'{PLAN_ID}/{a.task}',
           '--phase', 'implementation', '--role', st['role'], '--summary-out', summary]
    model = (CFG.get('models') or {}).get(role)
    if model:
        cmd += ['--model', model]
    print(f'Running the {role} agent for {a.task} (this can take a while)…', flush=True)
    p = subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True)
    sys.stderr.write(p.stderr)
    if not os.path.isfile(summary):
        report(f'S2 Implementation failed — the agent adapter gave no result for {a.task}.',
               found=(p.stderr.strip().splitlines() or ['no output'])[-5:], ok=False)
    s = json.load(open(summary, encoding='utf-8'))
    handover = os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.handover-1.md')
    with open(handover, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    st['agent_session'] = s['session_id']
    st['steps'].append('S2')
    save_state(a.task, st)
    commits = sh(['git', 'log', '--oneline', f'{REMOTE}/{BASE}..HEAD'], cwd=st['worktree']).stdout.strip()
    status = re.search(r'^\s*status:\s*(done|partial|blocked)', s['result'], re.M)
    questions = re.findall(r'\bQ-TASK-\d+-\d+\b', s['result'])
    found = []
    if questions:
        found.append(f"open questions raised: {', '.join(sorted(set(questions)))} — see the hand-over")
    if not s['usage_logged']:
        found.append('usage was NOT logged: the step counts as failed (orchestrator card v4)')
    print('\n----- agent hand-over -----\n' + s['result'] + '\n---------------------------')
    ok = not s['is_error'] and s['usage_logged']
    report(f"S2 Implementation — {a.task}: agent finished, hand-over status "
           f"{status.group(1) if status else 'not stated'}; cost {s['cost_usd']} USD (estimate), {s['duration_s']}s\n"
           f"             commits:\n" + '\n'.join(f'               {c}' for c in (commits.splitlines() or ['(none)'])) +
           f"\n             hand-over saved to {os.path.relpath(handover, ROOT)}",
           found=found,
           nxt=(f'sdlc/run pr {a.task} — local checks, push, change request, pipeline' if commits and ok
                else 'answer the open questions or decide how to continue'),
           waiting='your go' if commits and ok else 'your decision', ok=ok)


# ---------------------------------------------------------------- S3 change request
def cmd_pr(a):
    t = need_task(a.task)
    st = need_state(a.task, 'S2')
    wt = st['worktree']
    changed = changed_paths(wt)
    if not changed:
        report(f'nothing: {a.task} has no commits to push.', ok=False)
    with tempfile.NamedTemporaryFile('w', suffix='.txt', delete=False) as f:
        f.write('\n'.join(changed) + '\n')
        changed_file = f.name
    results = []
    for c in CFG.get('local_checks') or []:
        if c.get('when') and not any(matches(p, c['when']) for p in changed):
            results.append((c['name'], 'skipped', ''))
            continue
        cmd = c['cmd'].format(plan=shlex.quote(CFG['plan']), task=a.task, changed=shlex.quote(changed_file))
        print(f"Local check: {c['name']} …", flush=True)
        p = subprocess.run(cmd, shell=True, cwd=wt, capture_output=True, text=True)
        results.append((c['name'], 'pass' if p.returncode == 0 else 'fail', (p.stdout + p.stderr).strip()[-3000:]))
        if p.returncode != 0:
            break
    os.unlink(changed_file)
    failed = [r for r in results if r[1] == 'fail']
    if failed:
        print(f"\n----- {failed[0][0]} output (last lines) -----\n{failed[0][2]}\n-----")
        report(f"S3 Change request — {a.task}: a local check failed, nothing was pushed.",
               found=[f"{n}: {r}" for n, r, _ in results],
               nxt=f'sdlc/run fix {a.task} (not built yet) — the same agent gets this output',
               waiting='your decision', ok=False)

    sh(['git', 'push', '--quiet', '-u', REMOTE, st['branch']], cwd=wt)
    plat = platform()
    cr = plat.find_change_request(st['branch'])
    if not cr:
        body = open(os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.handover-1.md'), encoding='utf-8').read()
        with tempfile.NamedTemporaryFile('w', suffix='.md', delete=False) as f:
            f.write(f"{body[:60000]}\n\n---\nPacket: {st['packet_hash']} · role {st['role']} · "
                    f"review mode {st['review_mode']} · opened by sdlc/run\n")
            body_file = f.name
        cr = plat.open_change_request(st['branch'], BASE, f"{PLAN_ID}/{a.task}: {t['title']}", body_file)
        os.unlink(body_file)
    st['change_request'] = cr
    save_state(a.task, st)
    print(f"Change request {cr['url']} — waiting for the pipeline…", flush=True)
    passed, checks = plat.wait_for_checks(cr['number'])
    st['steps'].append('S3')
    st['pipeline'] = {'passed': passed, 'checks': [{'name': n, 'result': r, 'link': l} for n, r, l in checks]}
    save_state(a.task, st)
    report(f"S3 Change request — {a.task}: local checks passed, pushed, {cr['url']}\n"
           f"             pipeline {'PASSED' if passed else 'FAILED'}:\n" +
           '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
           found=[f"local: {n}: {r}" for n, r, _ in results],
           nxt=(f'sdlc/run review {a.task} (not built yet) — a fresh reviewer' if passed
                else f'sdlc/run fix {a.task} (not built yet) — the same agent gets the failure'),
           waiting='your go', ok=passed)


def main():
    ap = argparse.ArgumentParser(prog='sdlc/run', description=__doc__.split('\n\n')[0], formatter_class=argparse.RawDescriptionHelpFormatter, epilog=__doc__.split('\n\n', 1)[1])
    sub = ap.add_subparsers(dest='cmd', required=True)
    sub.add_parser('status').set_defaults(fn=cmd_status)
    for name, fn in (('start', cmd_start), ('implement', cmd_implement), ('pr', cmd_pr)):
        p = sub.add_parser(name)
        p.add_argument('task')
        p.set_defaults(fn=fn)
    a = ap.parse_args()
    a.fn(a)


if __name__ == '__main__':
    main()
