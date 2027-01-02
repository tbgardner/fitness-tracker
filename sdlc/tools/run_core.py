"""Shared by every sdlc/run command (sdlc/tools/run.py): the product's settings and active Plan, read once on import,
and the helpers the steps share: git, the platform and agent adapters, task state, reports, timings, bookkeeping
change requests, usage entries, and the autonomous run mode's settings and digest file."""
import contextlib, datetime, glob, importlib.util, json, os, re, subprocess, sys, tempfile, threading, time, yaml
from sdlc_lib import (brief_pace, REVERT_RE, brief_of, case_owners, case_ref_in_name, find_root, first_design, map_task_id, renumbering_commits,
    renumberings, resolve_case, retired_cases, task_from_title)


# sdlc/tools/run.py, for the steps that start another sdlc/run command (absolute: os.chdir below)
RUN_PY = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'run.py')
ROOT = find_root(os.getcwd())
os.chdir(ROOT)
CFG = yaml.safe_load(open(os.path.join(ROOT, 'sdlc', 'run.yaml'), encoding='utf-8'))
USE_FILE = os.path.join(ROOT, '.sdlc', 'plan')   # `sdlc/run use PLAN-nnn`: this checkout's Plan (.sdlc/ is gitignored)


def resolve_plan(ref):
    """A Plan given by id (PLAN-002, found as sdlc/artifacts/*/PLAN-002.yaml or sdlc/archive/*/PLAN-002.yaml) or by its
    path; returns the path from ROOT. A path that no longer exists because `sdlc/run archive` (framework 0.4–0.6) moved
    the Plan (run.yaml's plan, .sdlc/plan) is found again by its id (L-057). A retired Plan has no file (L-063)."""
    ref = (ref or '').strip()
    if re.fullmatch(r'PLAN-\d{3}', ref):
        hits = sorted(p for d in ('artifacts', 'archive') for p in glob.glob(os.path.join(ROOT, 'sdlc', d, '*', f'{ref}.yaml')))
        if len(hits) != 1:
            raise SystemExit(f"error: {ref}: {'no' if not hits else 'more than one'} Plan file "
                             f"sdlc/artifacts/*/{ref}.yaml or sdlc/archive/*/{ref}.yaml")
        return os.path.relpath(hits[0], ROOT)
    if not os.path.isfile(os.path.join(ROOT, ref)):
        moved = re.fullmatch(r'(PLAN-\d{3})\.yaml', os.path.basename(ref))
        if moved:
            return resolve_plan(moved.group(1))
        raise SystemExit(f'error: {ref}: no such Plan file (give PLAN-nnn or a path from the repository root)')
    return os.path.relpath(os.path.join(ROOT, ref), ROOT)


def _plan_flag():
    """Takes `--plan PLAN-nnn` (or `--plan=…`) out of the command line, wherever it stands."""
    for i, arg in enumerate(sys.argv[1:], 1):
        if arg == '--plan' and i + 1 < len(sys.argv):
            ref = sys.argv[i + 1]
            del sys.argv[i:i + 2]
            return ref
        if arg.startswith('--plan='):
            del sys.argv[i]
            return arg.split('=', 1)[1]
    return None


def _active_plan():
    """(path, where it came from): --plan, then SDLC_PLAN, then .sdlc/plan, then run.yaml."""
    flag = _plan_flag()
    if flag:
        return resolve_plan(flag), '--plan'
    if os.environ.get('SDLC_PLAN'):
        return resolve_plan(os.environ['SDLC_PLAN']), 'SDLC_PLAN'
    if os.path.isfile(USE_FILE):
        used = open(USE_FILE, encoding='utf-8').read().strip()
        if used:
            return resolve_plan(used), '`sdlc/run use`'
    return resolve_plan(CFG['plan']), 'run.yaml'


PLAN_REL, PLAN_SOURCE = _active_plan()
os.environ['SDLC_PLAN'] = PLAN_REL   # the tools and sdlc/run commands this one starts work on the same Plan
PLAN_PATH = os.path.join(ROOT, PLAN_REL)
PLAN = yaml.safe_load(open(PLAN_PATH, encoding='utf-8'))
PLAN_ID = PLAN['id']
TASKS = {t['id']: t for t in PLAN['tasks']}
REMOTE = CFG.get('remote', 'origin')

# Briefs built side by side (run.yaml → parallel_briefs; orchestrator card: Parallel Briefs; L-095). Each has a folder of its own,
# made by `sdlc/run parallel start`, whose .sdlc/brief (not committed) names the Brief: its commands work on the Brief's branch
# until `parallel land` has merged that into MAIN ("BRF-nnn landed"). A folder without it works on MAIN, as ever.
BRIEF_FILE = os.path.join(ROOT, '.sdlc', 'brief')
PARALLEL = CFG.get('parallel_briefs') or {}
MAIN = CFG.get('base', 'main')


def brief_branch(brief):
    return f'epic/{brief}'


def flc_block(brief):
    """The fast-lane numbers of a parallel Brief (`flc: 100-149`) as a range, or None."""
    m = re.fullmatch(r'\s*(\d{1,3})\s*-\s*(\d{1,3})\s*', str((PARALLEL.get(brief) or {}).get('flc') or ''))
    return range(int(m.group(1)), int(m.group(2)) + 1) if m else None


def _own_brief():
    """(this folder's parallel Brief or None, whether it has landed)."""
    said = os.environ.get('SDLC_BRIEF') or (open(BRIEF_FILE, encoding='utf-8').read() if os.path.isfile(BRIEF_FILE) else '')
    words = said.split()
    return (words[0] if words else None), 'landed' in words[1:]


BRIEF, LANDED = _own_brief()
if BRIEF and not LANDED and not PARALLEL.get(BRIEF):
    raise SystemExit(f'error: this folder is for {BRIEF} (.sdlc/brief), but sdlc/run.yaml → parallel_briefs has no entry for it')
BASE = brief_branch(BRIEF) if BRIEF and not LANDED else MAIN
os.environ['SDLC_BASE'] = BASE       # for the tools this command starts (check_change.py)
if BRIEF:
    os.environ['SDLC_BRIEF'] = f"{BRIEF}{' landed' if LANDED else ''}"
    CFG['autonomy'] = {**(CFG.get('autonomy') or {}), 'briefs': [BRIEF],
                       **{k: v for k, v in (PARALLEL.get(BRIEF) or {}).items() if k == 'max_cost_usd'}}
STATE_DIR = os.path.join(ROOT, '.sdlc', 'tasks')
TITLE_RE = re.compile(r'^(PLAN-\d{3})/(TASK-\d+):')


# ---------------------------------------------------------------- helpers
GIT_AUTH_RE = re.compile(r'Authentication failed|could not read Username|No anonymous write access|-25308|'
                         r'terminal prompts disabled|Permission to .* denied|The requested URL returned error: 40[13]')


def git_hint(cmd, out):
    """A plain reason for a git failure that isn't about the change itself: sign-in (PLAN-001/TASK-18's push failed
    with macOS keychain error -25308 while the screen was locked)."""
    words = cmd if isinstance(cmd, list) else str(cmd).split()
    if words[:1] == ['git'] and GIT_AUTH_RE.search(out or ''):
        return (f"\nhint: git could not sign in to {REMOTE}. Nothing is wrong with the change. "
                f"On macOS, -25308 means the keychain refused (the screen or the keychain is locked): unlock it and "
                f"run the same command again. Otherwise check `gh auth status` and the remote's credentials.")
    return ''


# Two git commands at once in one checkout (two sdlc/run commands, an editor that fetches): the second finds the first
# one's lock and fails, though nothing is wrong. A moment later it works (PLAN-003/TASK-28 stopped on `git fetch`).
GIT_BUSY_RE = re.compile(r"cannot lock ref|Unable to create '[^']*\.lock'|could not lock config file|"
                         r'Another git process seems to be running')
GIT_BUSY_TRIES, GIT_BUSY_WAIT_S = 5, 2


def sh(cmd, cwd=ROOT, check=True, capture=True):
    for i in range(GIT_BUSY_TRIES):
        p = subprocess.run(cmd, cwd=cwd, shell=isinstance(cmd, str), capture_output=capture, text=True)
        if p.returncode == 0 or list(cmd[:1]) != ['git'] or not GIT_BUSY_RE.search(p.stderr or '') or i == GIT_BUSY_TRIES - 1:
            break
        time.sleep(GIT_BUSY_WAIT_S)
    if check and p.returncode != 0:
        out = (p.stderr or p.stdout or '').strip()
        raise SystemExit(f"error: {cmd if isinstance(cmd, str) else ' '.join(cmd)}\n{out}{git_hint(cmd, out)}")
    return p


def report(done, found=None, nxt=None, waiting=None, ok=True, code=None, plan=True):
    """The last words of a command. `plan=False`: it isn't about this checkout's Plan, so that isn't named."""
    print('\n' + '=' * 72)
    if plan and PLAN_REL != CFG['plan']:   # not run.yaml's Plan: say so, since the same TASK-n exists in every Plan
        print(f"Plan:        {PLAN_ID} ({PLAN_REL}, from {PLAN_SOURCE})")
    print(f"Done:        {done}")
    for f in (found or []):
        print(f"Found:       {f}")
    if nxt:
        print(f"Next:        {nxt}")
    if waiting:
        print(f"Waiting for: {waiting}")
    print('=' * 72)
    sys.exit(code if code is not None else 0 if ok else 1)


BROKE = 3   # exit code of a command that broke (an exception, a failed git call), not one that decided to stop (1)
# Hands-off run mode: `task` set its task aside (the run goes on), or found something the whole run has to stop for.
ASIDE, HALT = 4, 5


def progress(msg):
    """One line that says what just happened or starts now, with the time. Whoever watches a run in the terminal reads
    these. A single write, so lines of parallel threads don't mix."""
    sys.stdout.write(f'━━ [{datetime.datetime.now():%H:%M:%S}] {msg}\n')
    sys.stdout.flush()


ALIVE_S = 120   # seconds between two "still running" lines


@contextlib.contextmanager
def still_running(what):
    """While the block runs, a line every ALIVE_S seconds: `what` still runs, and for how long. It says that the command
    is waiting, not that the agent or the pipeline makes progress."""
    done, t0 = threading.Event(), time.monotonic()

    def beat():
        while not done.wait(ALIVE_S):
            progress(f'… still running: {what} ({_fmt_s(time.monotonic() - t0)} so far)')
    t = threading.Thread(target=beat, daemon=True)
    t.start()
    try:
        yield
    finally:
        done.set()
        t.join()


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


def merged_tasks(plan=None, path=None):
    """Tasks whose change request is merged into the protected branch (title PLAN-NNN/TASK-n: ...), plus tasks
    that a merged task depends on (human tasks leave no change request; their dependents prove they're done).
    For this checkout's Plan, or for `plan`, read from `path` (`sdlc/run auto` follows its Brief's Plan; L-065)."""
    plan, path = (plan, path) if plan else (PLAN, PLAN_PATH)
    tasks = {t['id']: t for t in plan['tasks']} if plan is not PLAN else TASKS
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    log = sh(['git', 'log', f'{REMOTE}/{BASE}', '--format=%H %s']).stdout.splitlines()
    done, undone = set(), set()
    for sha, s in (l.split(' ', 1) for l in log if ' ' in l):   # newest first: a merge undone since doesn't count
        back = REVERT_RE.match(s)
        m = TITLE_RE.match(back.group(1) if back else s)
        if m and m.group(1) == plan['id']:
            tid = merged_id(sha, m.group(2), plan, path)
            if back:
                undone.add(tid)
            elif tid not in undone:
                done.add(tid)
    todo = list(done)
    while todo:
        for d in tasks.get(todo.pop(), {}).get('depends_on') or []:
            if d not in done:
                done.add(d); todo.append(d)
    return done


_BEFORE = {}   # (Plan id, version) -> {renumbering's plan version: the commits before it}


def merged_id(sha, tid, plan=None, path=None):
    """Current id of a task merged in commit `sha` under title number `tid` (Plan rule 13). A renumbering applies
    to commits that are ancestors of the commit that brought it to the protected branch, and to all commits if it
    isn't there yet; renumberings apply in order, so they chain. Commit ancestry, not title text, decides,
    so a task whose title changed in the same plan version still maps."""
    plan, path = (plan, path) if plan else (PLAN, PLAN_PATH)
    key = (plan['id'], plan.get('version'))
    if key not in _BEFORE:
        _BEFORE[key] = {}
        for v, (b, _) in renumbering_commits(ROOT, path, plan, f'{REMOTE}/{BASE}').items():
            _BEFORE[key][v] = set(sh(['git', 'rev-list', f'{b}^@'], check=False).stdout.split())
    before = _BEFORE[key]
    return map_task_id(plan, tid, {r['plan_version'] for r in renumberings(plan)
                                   if r['plan_version'] not in before or sha in before[r['plan_version']]})


def main_news():
    """What the protected branch holds that this parallel Brief's branch doesn't: 'code', 'records' (only files under sdlc/),
    or None. Also None in a folder that works on the protected branch itself."""
    if BASE == MAIN:
        return None
    sh(['git', 'fetch', '--quiet', REMOTE, MAIN, BASE])
    ours, theirs = f'{REMOTE}/{BASE}', f'{REMOTE}/{MAIN}'
    if sh(['git', 'merge-base', '--is-ancestor', theirs, ours], check=False).returncode == 0:
        return None
    files = sh(['git', 'diff', '--name-only', f'{ours}...{theirs}']).stdout.splitlines()
    return 'code' if any(not f.startswith('sdlc/') for f in files) else 'records'


def open_tasks(merged):
    """Tasks started with sdlc/run, or with an open change request on the platform (also ones opened by hand)."""
    out = set()
    for p in glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-TASK-*.yaml')):
        tid = os.path.basename(p)[len(PLAN_ID) + 1:-5]
        st = load_state(tid) or {}
        # Plan rule 13: a task still in progress whose number a later renumbering changed. Finished tasks (records
        # committed) and tasks whose number no later renumbering touched are fine (PLAN-001 v20 warned for all 14).
        moved = [r['plan_version'] for r in renumberings(PLAN)
                 if r['plan_version'] > st.get('plan_version', 0) and tid in (r.get('map') or {})]
        if moved and 'S7' not in (st.get('steps') or []):
            print(f'warning: .sdlc/tasks/{PLAN_ID}-{tid}.yaml was started before {PLAN_ID} v{moved[-1]} renumbered '
                  f'{tid} (to {map_task_id(PLAN, tid, set(moved))}); finish it (merge + records) or remove its state.',
                  file=sys.stderr)
        out.add(tid)
    for cr in platform().list_change_requests():
        tid, note = task_from_title(PLAN, cr['title'])
        if tid:
            out.add(tid)
            if note:
                print(f"warning: change request {cr['title']!r}: {note}", file=sys.stderr)
    aside = tasks_aside(hands_off_for(PLAN_ID))   # nobody works on them until the end: they hold no slot
    return sorted((t for t in out if t not in merged and t not in aside), key=lambda x: int(x[5:]))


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


def test_order(task=None):
    """order(test name) for the failing tests of a pipeline: 0 a case of `task`, 1 any other test that has to pass now, 2 a case of
    a task that isn't merged yet, or a retired one. Those may fail (test-first) and are often the most (L-099)."""
    tst = next((str(p['id']) for p in PLAN.get('parents') or [] if str(p.get('id')).startswith('TST-')), None)
    impl, done, first, retired = case_owners(PLAN)[0], merged_tasks() | {task}, first_design(ROOT), retired_cases(ROOT)

    def order(name):
        ref = case_ref_in_name(name)
        design, case = resolve_case(ref, first) if ref else (None, None)
        if not design:   # no case, or one that no Test design has
            return 1
        if f'{design}/{case}' in retired or (design == tst and impl.get(case) not in done):
            return 2
        return 0 if design == tst and task and impl.get(case) == task else 1
    return order


def failure_logs(plat, number, task=None):
    """The failed pipeline of a change request for an agent, with the tests that matter to it first."""
    return plat.failed_check_logs(number, order=test_order(task))


def note_failure(plat, st, task, sha):
    """Keep which tests that have to pass failed in this pipeline, and why, in the task's state: the next failure is compared
    with it (repeated_failures). Never stops the step."""
    from failing_cases import reason, title
    try:
        order = test_order(task)
        tests = {title(t): reason(t, 300) for t in plat.failed_tests(st['change_request']['number']) if order(t.get('name') or '') < 2}
    except Exception as e:
        print(f'(the failed tests could not be read: {e})', flush=True)
        tests = {}
    st.setdefault('failures', []).append({'sha': sha, 'tests': tests})


def repeated_failures(st):
    """The tests of the newest failed pipeline that failed in an earlier one too, since the last that passed."""
    *earlier, last = st.get('failures') or [{}]
    return [t for t in last.get('tests') or {} if any(t in f['tests'] for f in earlier)]


def changed_paths(worktree):
    sh(['git', 'fetch', '--quiet', REMOTE, BASE], cwd=worktree)
    # a moved file at both its paths; -z: a path with accents as it is, not quoted
    out = sh(['git', 'diff', '--name-only', '--no-renames', '-z', f'{REMOTE}/{BASE}...HEAD'], cwd=worktree).stdout
    return [p for p in out.split('\0') if p]

# Repeated in every fix message: a resumed agent session keeps the role cards it started with, so a rule added to
# _shared.md later (v6 §7a) doesn't reach it otherwise. PLAN-001/TASK-21 rebased twice to pick up new main commits.
BRANCH_RULE = ("\n\nYour branch: add commits on top of it. Don't rebase, amend or squash commits you already handed over; "
               "sdlc/run has pushed them, and rewritten history can't be pushed. If you need something merged to "
               f"the protected branch since your branch started, run `git merge {REMOTE}/{BASE}` (a new commit) "
               "and say so in your reply.")



# ---------------------------------------------------------------- timings (L-030)
TIMINGS = os.path.join(ROOT, '.sdlc', 'timings.jsonl')


def _fmt_s(sec):
    m, s = divmod(int(round(sec)), 60)
    return f'{m}m{s:02d}s'


_BRIEFS = {}   # artifact or task → its Brief: following its parents reads whole Plans


def _timing_owner(subject):
    """(Brief, task) a measurement belongs to, either None. The task is the one this command works for (SDLC_TASK, set by
    run.py and passed on to the commands it starts: a task's fast-lane change is its time too), else the subject itself;
    the Brief is the task's, or that of the first artifact the subject names that has one (a title: "Draft CP-004 … for BRF-004")."""
    task = f'{PLAN_ID}/{subject}' if re.fullmatch(r'TASK-\d+', str(subject)) else os.environ.get('SDLC_TASK')
    for ref in [task] if task else re.findall(r'\b[A-Z]{3,4}-\d{3}\b', str(subject)):
        try:
            brief = _BRIEFS[ref] if ref in _BRIEFS else _BRIEFS.setdefault(ref, brief_of(ROOT, ref))
        except Exception:   # not in this checkout yet (a draft), or not an artifact: measurement only, never stop the step
            continue
        if brief:
            return brief, task
    return None, task


def _timing(subject, phase, name, seconds, **extra):
    """Append one measurement to .sdlc/timings.jsonl; `at` is when it ended. `_usage_entries` takes a Brief's rows to the
    protected branch, `tools/timings_report.py` sums them up. phase: agent | local_check | push | pipeline_wait |
    pipeline_job | branch_wait (the protected branch after a merge) | dev_tests. Never stops a step: a measurement that
    can't be written is lost."""
    brief, task = _timing_owner(subject)
    row = {'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'), 'subject': subject,
           'phase': phase, 'name': name, 'seconds': round(seconds, 1), **({'brief': brief} if brief else {}),
           **({'task': task} if task else {}), **extra}
    try:
        os.makedirs(os.path.dirname(TIMINGS), exist_ok=True)
        with open(TIMINGS, 'a', encoding='utf-8') as f:
            f.write(json.dumps(row) + '\n')
    except OSError:
        pass


LOCKS_DIR = os.path.join(os.path.expanduser('~'), '.sdlc', 'locks')


@contextlib.contextmanager
def machine_lock(name, what):
    """One at a time on this machine, over all its checkouts: what uses fixed ports or the one emulator. The system lets go of
    the lock when the process ends, however it ends."""
    import fcntl
    os.makedirs(LOCKS_DIR, exist_ok=True)
    with open(os.path.join(LOCKS_DIR, name), 'w') as f:
        try:
            fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError:
            progress(f'{what}: another checkout on this machine runs them now; waiting for it.')
            with still_running(f'waiting for {what} of another checkout'):
                fcntl.flock(f, fcntl.LOCK_EX)
        yield


def lock_holder(path):
    """What the lock file `path` says of the `sdlc/run` process that holds it, or None when no such process runs: one that was
    killed leaves its file behind (L-097)."""
    try:
        text = open(path, encoding='utf-8').read().strip()
    except FileNotFoundError:
        return None
    m = re.match(r'pid (\d+)\b', text)
    cmd = subprocess.run(['ps', '-ww', '-o', 'command=', '-p', m.group(1)], capture_output=True, text=True).stdout if m else ''
    return text if int(m.group(1) if m else 0) == os.getpid() or os.path.basename(RUN_PY) in cmd else None


def take_lock(path, what):
    """Make this process the holder of the lock file `path`. Returns None, or what the file says when another running process
    holds it."""
    import fcntl
    os.makedirs(os.path.dirname(path), exist_ok=True)
    folder = os.open(os.path.dirname(path), os.O_RDONLY)
    try:
        fcntl.flock(folder, fcntl.LOCK_EX)   # two that find the same dead holder: one of them takes over
        holder = lock_holder(path)
        if holder and not holder.startswith(f'pid {os.getpid()},'):
            return holder
        with open(path, 'w', encoding='utf-8') as f:
            f.write(f'pid {os.getpid()}, {what}, since {datetime.datetime.now():%H:%M}\n')
    finally:
        os.close(folder)


def drop_lock(path):
    if os.path.isfile(path) and open(path, encoding='utf-8').read().startswith(f'pid {os.getpid()},'):
        os.unlink(path)


def _local_check(subject, name, cmd, cwd):
    """Run one local check, timed. Returns the CompletedProcess."""
    print(f"Local check: {name} …", flush=True)
    t0 = time.monotonic()
    with still_running(f'local check {name}, {subject}'):
        p = subprocess.run(cmd, shell=True, cwd=cwd, capture_output=True, text=True)
    took = time.monotonic() - t0
    _timing(subject, 'local_check', name, took, result='pass' if p.returncode == 0 else 'fail')
    print(f"Local check: {name}: {'pass' if p.returncode == 0 else 'FAIL'} in {_fmt_s(took)}", flush=True)
    return p


def _wait_pipeline(plat, number, subject, **kw):
    """plat.wait_for_checks, timed: the wall-clock wait, and, where the adapter reports them, each job's queue and run
    time. Prints one Timings line (so it reaches the task log) and returns what wait_for_checks returns."""
    t0, wall0 = time.monotonic(), datetime.datetime.now(datetime.timezone.utc)
    with still_running(f'the pipeline of #{number}'):
        passed, checks = plat.wait_for_checks(number, **kw)
    waited = time.monotonic() - t0
    progress(f"Pipeline of #{number} {'passed' if passed else 'FAILED'} after {_fmt_s(waited)}")
    _timing(subject, 'pipeline_wait', f'#{number}', waited, result='pass' if passed else 'fail')
    jobs = []
    if hasattr(plat, 'check_timings'):
        try:
            jobs = plat.check_timings(number)
        except Exception as e:   # measurement only: never stop the step
            print(f'(job timings not available: {e})', flush=True)
    aggregate = set(CFG.get('aggregate_checks') or [])
    for j in jobs:   # a skipped job took no time (and a skipped matrix job's name has ${{ matrix.… }} unresolved)
        if j['run_s'] is not None and j['run_s'] >= 0 and j.get('result') not in ('skipped', 'neutral'):
            _timing(subject, 'pipeline_job', j['name'], j['run_s'], result=j['result'], number=number,
                    aggregate=j['name'] in aggregate)
    real = [j for j in jobs if j['run_s'] is not None and j['run_s'] >= 0 and j['name'] not in aggregate
            and j.get('result') not in ('skipped', 'neutral')]
    line = f'Timings: pipeline wait {_fmt_s(waited)}'
    if real:
        slow = max(real, key=lambda j: j['run_s'])
        starts = [j['started'] for j in real if j['started']]
        first = (min(starts) - wall0).total_seconds() if starts else None
        line += f"; slowest job {slow['name']} {_fmt_s(slow['run_s'])}"
        if first is not None and first >= 0:   # negative: the run started before this wait (a resumed step)
            line += f'; first job started {_fmt_s(first)} after the wait began'
    print(line, flush=True)
    return passed, checks


# ---------------------------------------------------------------- shared by adopt / review / fix
def role_for(t):
    """Every `type: test` task is the test agent's, harness tasks (no cases of their own) included (L-040)."""
    return 'implementation-test' if t.get('type') == 'test' else 'coder'


def stop_on_agent_error(s, task, step, summary, rerun):
    """An agent run that ended in an error (a usage limit such as "You've hit your 5-hour limit", max turns, an API error)
    is not an answer: stop before the step records anything (no step, round, hand-over or change request comment), so the
    same command can simply be run again. The adapter has already logged the run's usage."""
    if not s or not s.get('is_error'):
        return
    report(f"{step} — {task}: the agent ended with an error; nothing was recorded.\n"
           f"             agent: {(s.get('result') or '').strip()[:500] or '(no message)'}\n"
           f"             cost {s.get('cost_usd')} USD (estimate); raw result {os.path.relpath(summary, ROOT)}",
           found=[] if s.get('usage_logged') else ['usage was NOT logged'] ,
           nxt=f'once the cause is gone (for a usage limit: after the reset time above), run `{rerun}` again, '
               f'or `sdlc/run task {task}`; commits the agent made before the error stay on the branch',
           waiting='the limit to reset, or your decision', ok=False)


def run_agent(st, task, phase, role_at, out_name, packet=None, packet_hash=None, extra=None, resume=None,
              message=None, round_=None, step=None, rerun=None, subject=None, work=None):
    """Run one agent through the agent adapter; returns its summary dict (or None if the adapter gave none). `work`: what
    the run is for in the time report, when the phase doesn't say it (fix | answers)."""
    role = role_at.split('@')[0]
    summary = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.{out_name}.json')
    cmd = [sys.executable, os.path.join(ROOT, CFG['adapters']['agent']), '--worktree', st['worktree'],
           '--subject', subject or f'{PLAN_ID}/{task}', '--phase', phase, '--role', role_at, '--summary-out', summary]
    if resume:
        cmd += ['--resume', resume, '--message', message]
    else:
        cmd += ['--packet', packet, '--packet-hash', packet_hash]
        if extra:
            cmd += ['--extra', extra]
    if round_:
        cmd += ['--round', str(round_)]
    models = CFG.get('models') or {}
    model = models.get(role)
    if role == 'decider' and not model:   # never the model of the agent that asked
        model = models.get('gate-reviewer') or models.get('reviewer')
    if model:
        cmd += ['--model', model]
    if os.path.exists(summary):
        os.unlink(summary)
    progress(f'Running the {role} agent for {task} (this can take a while)…')
    t0 = time.monotonic()
    with still_running(f'the {role} agent, {task}'):
        p = subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True)
    s = json.load(open(summary, encoding='utf-8')) if os.path.isfile(summary) else None
    _timing(task, 'agent', role, time.monotonic() - t0, work=work or phase, **({'round': round_} if round_ else {}),
            result='fail' if not s or s.get('is_error') else 'pass')
    sys.stderr.write(p.stderr)
    stop_on_agent_error(s, task, step or f'{phase} ({role})', summary, rerun or f'sdlc/run task {task}')
    return s


def write_tmp(text, suffix='.md'):
    with tempfile.NamedTemporaryFile('w', suffix=suffix, delete=False, encoding='utf-8') as f:
        f.write(text)
        return f.name


# ---------------------------------------------------------------- bookkeeping change requests (records, approve)
def _await_head(plat, number, sha, timeout_s=180):
    """The change request once the platform reports `sha` as its head. Right after a push GitHub can still report the
    old head for a while: the pipeline wait then reads the old commit's finished checks and the merge, pinned to that
    sha, fails with 409 "Head branch was modified" (PLAN-001/TASK-54, revise --approve of #244)."""
    import time
    start = time.time()
    while True:
        cr = plat.get_change_request(number)
        if cr['sha'] == sha or time.time() - start > timeout_s:
            return cr
        time.sleep(5)


def _finish_bookkeeping(plat, cr, title, wt, what, cmd):
    """Wait for a bookkeeping change request's pipeline and merge it. Always removes the worktree `wt`.
    On a failed pipeline: report how to resume (the change request stays open)."""
    progress(f"{what}: {cr['url']} — waiting for the pipeline…")
    passed, checks = _wait_pipeline(plat, cr['number'], title)
    if wt:
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    if conflicted(checks):
        report(f"{what}: {cr['url']} is open, but it conflicts with {BASE}, so its pipeline did not run.",
               nxt=f"merge {REMOTE}/{BASE} into {cr['branch']}, resolve the conflict and push; then `{cmd}` again: it resumes and merges",
               waiting='the conflict to be resolved', ok=False)
    if not passed:
        report(f"{what}: {cr['url']} is open, but its pipeline failed:\n" +
               '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
               found=['a cancelled or abandoned job is usually a runner problem: re-run it',
                      'a failing check means the change itself is wrong: report it (this is framework bookkeeping)'],
               nxt=f"`sdlc/run rerun {cr['number']}`, then `{cmd}` again: it resumes and merges",
               waiting='your decision', ok=False)
    return plat.merge_change_request(cr['number'], title, cr['sha'])


def _entry_key(e):
    return (e.get('kind'), e.get('at'), e.get('subject'), e.get('phase'), e.get('role'), e.get('round'))


def _usage_entries(wt):
    """Copy the usage entries of the local ledgers that the protected branch doesn't have yet into worktree `wt`.
    Returns (changed files relative to wt, number of entries)."""
    files, moved = [], 0
    for local in glob.glob(os.path.join(ROOT, 'sdlc', 'usage', '*.yaml')):
        target = os.path.join(wt, 'sdlc', 'usage', os.path.basename(local))
        mine = yaml.safe_load(open(local, encoding='utf-8')) or {}
        theirs = yaml.safe_load(open(target, encoding='utf-8')) if os.path.isfile(target) else None
        have = {_entry_key(e) for e in (theirs or {}).get('entries') or []}
        new = [e for e in mine.get('entries') or [] if _entry_key(e) not in have]
        if not new:
            continue
        merged = theirs or {**mine, 'entries': []}
        merged['entries'] = (merged.get('entries') or []) + new
        header = ''.join(l for l in open(local, encoding='utf-8') if l.startswith('#'))
        os.makedirs(os.path.dirname(target), exist_ok=True)   # the product's first entries
        with open(target, 'w', encoding='utf-8') as f:
            f.write(header + yaml.safe_dump(merged, sort_keys=False, allow_unicode=True))
        files.append(os.path.relpath(target, wt)); moved += len(new)
    return files + (_timing_rows(wt) if files else []), moved   # waiting times alone don't open a change request


def _timing_rows(wt):
    """Copy the measurements of .sdlc/timings.jsonl that belong to a Brief into worktree `wt`, as
    sdlc/usage/BRF-NNN.timings.jsonl, where they aren't there yet (L-094). A pipeline's single jobs stay local: they are
    three rows in four, and no part of a task's time. Returns the changed files, relative to wt."""
    by = {}
    for line in open(TIMINGS, encoding='utf-8') if os.path.isfile(TIMINGS) else []:
        try:
            row = json.loads(line)
        except ValueError:   # cut off by a crash
            continue
        if row.get('brief') and row.get('phase') != 'pipeline_job':
            by.setdefault(row['brief'], []).append(line.strip())
    files = []
    for brief, lines in by.items():
        rel = os.path.join('sdlc', 'usage', f'{brief}.timings.jsonl')
        target = os.path.join(wt, rel)
        have = set(open(target, encoding='utf-8').read().splitlines()) if os.path.isfile(target) else set()
        new = [l for l in dict.fromkeys(lines) if l not in have]
        if new:
            with open(target, 'a', encoding='utf-8') as f:
                f.write('\n'.join(new) + '\n')
            files.append(rel)
    return files


def _reset_usage():
    """The usage entries now live on the protected branch: drop the local copies so `git pull` brings them back cleanly."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)


RUNNER_RESULTS = ('cancelled', 'timed_out', 'startup_failure', 'stale', 'missing')
def runner_only(checks):
    """True when a failed pipeline failed only for runner reasons: every check that didn't pass, leaving out the
    aggregate checks (sdlc/run.yaml → aggregate_checks, which fail whenever any job does), was cancelled, timed out,
    never started or went missing. That is a re-run, not a fix: an agent sent there gets no failing test to work from
    (FLC-032, #329: only Kotlin (iOS) was cancelled, and `sdlc/run flc` offered the agent). `checks`: (name, result)
    pairs or {'name', 'result'} dicts."""
    aggregate = set(CFG.get('aggregate_checks') or ['pr-pipeline'])
    pairs = [(c['name'], c['result']) if isinstance(c, dict) else (c[0], c[1]) for c in checks]
    real = [r for n, r in pairs if n not in aggregate and r not in ('success', 'skipped', 'neutral')]
    return bool(real) and all(r in RUNNER_RESULTS for r in real)


def conflicted(checks):
    """True when the pipeline never ran because the change request conflicts with the protected branch (PLAN-004/TASK-14, #759).
    There is nothing to run again and no log to read: the protected branch has to be merged into the change. `checks` as in
    runner_only."""
    return any((c['result'] if isinstance(c, dict) else c[1]) == 'conflict' for c in checks or [])


def merge_base_message(subject):
    """What the agent gets for a change request that conflicts with the protected branch."""
    return (f"{subject} conflicts with {BASE}, so its pipeline did not run. Nothing is known to be wrong with the change itself.\n\n"
            f"Merge {REMOTE}/{BASE} into this branch (`git merge {REMOTE}/{BASE}`; don't rebase). "
            f"Resolve every conflict so that both sides keep working: what {BASE} changed meanwhile stays, and so does your change. "
            f"Then run your checks.")


QID = r'Q-[A-Z]*-?\d+(?:-\d+)?'


ART_ID = r'\b(?:PLAN|CP|ARCH|TST|BRF|FLC)-\d{3}\b'


# ---------------------------------------------------------------- autonomous run mode (sdlc/design/autonomy.md)
AUTO = CFG.get('autonomy') or {}
AI_GATE_TYPES = ('ARCH', 'TST', 'PLAN', 'FLC')   # BRF, CP, UXD, CON and PI gates are always human
AUTO_DIR = os.path.join(ROOT, '.sdlc', 'auto')
GATE_DIR = os.path.join(ROOT, '.sdlc', 'gates')
GATE_ROLE = 'gate-reviewer'
# artifact type → (author's card, template, usage phase, the human the gate stands in for)
GATE_FOR = {'ARCH': ('architecture', 'architecture.md', 'architecture', 'tech_lead'), 'TST': ('test-design', 'test.yaml', 'test_design', 'tech_lead'),
            'PLAN': ('planning', 'plan.yaml', 'planning', 'tech_lead'), 'FLC': ('fastlane', 'fastlane.yaml', 'fastlane', 'tech_lead')}


def autonomy_for(subject):
    """The Brief `subject` belongs to when the autonomous or the hands-off run mode is on for it (run.yaml → autonomy),
    else None."""
    if str(AUTO.get('mode') or 'supervised') not in ('autonomous', 'hands_off'):
        return None
    try:
        b = brief_of(ROOT, subject)
    except LookupError:
        return None
    return b if b in (AUTO.get('briefs') or []) else None


def hands_off_for(subject):
    """The Brief `subject` belongs to when the hands-off run mode is on for it, else None (orchestrator card: Hands-off mode)."""
    return autonomy_for(subject) if str(AUTO.get('mode') or '') == 'hands_off' else None


def fast(subject):
    """Whether the PM chose the fast pace for the Brief of `subject` (Brief rule 9): with it come a second try for tasks set aside, one
    round of tests on dev at the end, and production without a human where autonomy.auto_release names how."""
    return bool(hands_off_for(subject)) and brief_pace(ROOT, subject) == 'fast'


def ai_gate_allowed(aid, subject=None):
    """The Brief whose autonomous run lets the AI gate approve `aid`, or None (a human gate)."""
    kind = aid.split('-')[0]
    if kind not in AI_GATE_TYPES or kind in (AUTO.get('human_gates') or []):
        return None
    return autonomy_for(subject or aid)


def _flc_brief(meta):
    """The autonomous Brief of a fast-lane record: of the task whose question it resolves, else its own."""
    for ref in meta.get('resolves_questions') or []:
        m = re.search(r'Q-(TASK-\d+)-\d+$', str(ref))
        if m and autonomy_for(f'{PLAN_ID}/{m.group(1)}'):
            return autonomy_for(f'{PLAN_ID}/{m.group(1)}')
    return autonomy_for(str(meta.get('id') or ''))


# ---- the digest: what the human didn't decide
DIGEST_HEADER = """# Autonomous run digest (sdlc/design/autonomy.md; orchestrator card: Autonomous mode). Written by sdlc/run, one entry
# per thing no human decided: an agent's decision on a question, an AI gate approval, a relaxed review mode, a fast-lane
# record marked done. `sdlc/run digest <Brief>` lists the entries to confirm; --confirm / --overturn record your call.
"""


def _digest_add(root, brief, entries):
    """Append entries ({kind, subject, text, link}, and in the hands-off mode `risk` and `task`) to the Brief's digest in checkout `root`. Returns the file's path
    relative to `root`, or None when there is nothing to add."""
    if not entries:
        return None
    rel = os.path.join('sdlc', 'autonomy', f'{brief}.yaml')
    path = os.path.join(root, rel)
    d = (yaml.safe_load(open(path, encoding='utf-8')) if os.path.isfile(path) else None) or \
        {'id': f'DIG-{brief}', 'type': 'autonomy_digest', 'brief': brief, 'entries': []}
    n = max([int(str(e.get('id', 'D-0'))[2:]) for e in d.get('entries') or []] or [0])
    now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
    for e in entries:
        n += 1
        d.setdefault('entries', []).append({'id': f'D-{n}', 'at': now, 'kind': e['kind'], 'subject': e['subject'],
                                            'text': re.sub(r'\s+', ' ', str(e.get('text') or '')).strip(),
                                            'link': e.get('link'), 'status': e.get('status') or 'to_confirm',
                                            **{k: e[k] for k in ('risk', 'task') if e.get(k)}})
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(DIGEST_HEADER + yaml.safe_dump(d, sort_keys=False, allow_unicode=True, width=120))
    return rel


def _digest_count(brief):
    p = os.path.join(ROOT, 'sdlc', 'autonomy', f'{brief}.yaml')
    d = yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None
    return len([e for e in (d or {}).get('entries') or [] if e.get('status') == 'to_confirm'])


def _decided_items(body):
    """The bullets under the "Decided by the agent (to confirm)" and "Decided by standing answer (to confirm)" headings
    of a change request description: one item per decision, with the bullets under it. "None." is no decision (the digest
    asked the PM to confirm it twice, L-083)."""
    out, inside, label, depth = [], False, '', 0
    for line in body.splitlines():
        h = re.match(r'^\s*(?:#+\s*|\*\*)(.*?)(?:\*\*)?\s*:?\s*$', line)
        if h and line.strip() and (line.lstrip().startswith('#') or line.strip().startswith('**')):
            inside = bool(re.search(r'decided by', h.group(1), re.I))
            label = 'standing answer' if re.search(r'standing answer', h.group(1), re.I) else 'agent'
            continue
        b = inside and re.match(r'^(\s*)(?:[-*]|\d+\.)\s+\S', line)
        if b and out and len(b.group(1)) > depth:   # a sub-bullet belongs to the decision above it
            out[-1] += ('' if re.search(r'[:;.,?!]$', out[-1]) else ';') + ' ' + re.sub(r'^\s*(?:[-*]|\d+\.)\s+', '', line).strip()
        elif b:
            depth = len(b.group(1))
            out.append(f"({label}) " + re.sub(r'^\s*(?:[-*]|\d+\.)\s+', '', line).strip())
        elif inside and out and line.startswith('  ') and line.strip():
            out[-1] += ' ' + line.strip()
    none = re.compile(r'\([a-z ]+\) [*_`]*(?:none|nothing|n/a)[*_`]*\s*(?:$|[.;(—–-])', re.I)
    return [x for x in out if not none.match(x)]


def tasks_aside(brief):
    """{task: what it was set aside for} of the active Plan's tasks that a hands-off run set aside and nobody took up since."""
    return {k.split('/')[1]: v for k, v in (_auto_state(brief).get('aside') or {}).items() if k.startswith(f'{PLAN_ID}/')} \
        if brief else {}


def set_aside(brief, task, reason, found=None, url=None, plan_id=None, yours=False):
    """Hands-off run mode: leave this task for the end of the run, with what it waits for (`sdlc/run aside`).
    `yours`: only the human may decide it, so autonomy.second_try doesn't start it again."""
    st = _auto_state(brief)
    st.setdefault('aside', {})[f'{plan_id or PLAN_ID}/{task}'] = {
        'reason': reason, 'found': [str(x) for x in found or []], 'url': url, **({'yours': True} if yours else {}),
        'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')}
    _auto_save(brief, st)
    progress(f'{task} is set aside for the end of the run: {reason}')


def second_notes(task):
    """What an agent gets to read when the run starts a task once more that it had set aside (autonomy.second_try)."""
    return os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{task}.second-try.md')


def pend_digest(brief, entries):
    """Keep digest entries in the run's local state until the next bookkeeping change request takes them along
    (take_pending), so that what happened between two of them isn't lost."""
    st = _auto_state(brief)
    st['pending_digest'] = (st.get('pending_digest') or []) + list(entries)
    _auto_save(brief, st)


def pending_digest(brief):
    return list(_auto_state(brief).get('pending_digest') or []) if brief else []


def drop_pending(brief, entries):
    """After the merge that brought `entries` to the protected branch."""
    if brief and entries:
        st = _auto_state(brief)
        st['pending_digest'] = [e for e in st.get('pending_digest') or [] if e not in entries]
        _auto_save(brief, st)


AGENT_ERROR_RE = re.compile(r'the agent ended with an error; nothing was recorded\.\n\s*agent: ([\s\S]*?)(?=\n\s*cost |\n={20,}|\Z)')
LIMIT_RE = re.compile(r'(usage|rate|session|weekly|hour) limit|hit your [^\n]{0,40}limit|limit (reached|will reset)|limit[^\n]{0,40}\bresets?\b', re.I)


def agent_error(text):
    """What the agent said when its run ended in an error (stop_on_agent_error's report), or None. Only its own words:
    the report around them mentions usage limits whatever the error was (L-079)."""
    said = AGENT_ERROR_RE.findall(text)
    return re.sub(r'\s+', ' ', said[-1]).strip() if said else None


def brief_cost(brief):
    """USD (estimate) of the Brief's agent runs so far, from this checkout's ledger. Read as text: the file is long, and this
    is asked before every step."""
    p = os.path.join(ROOT, 'sdlc', 'usage', f'{brief}.yaml')
    text = open(p, encoding='utf-8').read() if os.path.isfile(p) else ''
    return sum(float(x) for x in re.findall(r'^\s+cost: ([\d.]+(?:e-?\d+)?)\s*$', text, re.M))


def over_cost(brief):
    """What to say when a hands-off Brief has used up its cost limit (autonomy.max_cost_usd), else None."""
    limit = float(AUTO.get('max_cost_usd') or 150)
    spent = brief_cost(brief)
    return f'the cost limit is reached: {spent:.2f} of {limit:.0f} USD of agent usage (estimate) for {brief}' \
        if spent >= limit else None


def _auto_state(brief):
    p = os.path.join(AUTO_DIR, f'{brief}.yaml')
    return (yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}
def _auto_save(brief, st):
    os.makedirs(AUTO_DIR, exist_ok=True)
    with open(os.path.join(AUTO_DIR, f'{brief}.yaml'), 'w', encoding='utf-8') as f:
        yaml.safe_dump(st, f, sort_keys=False)
