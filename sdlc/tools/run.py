"""sdlc/run — the orchestrator's steps as commands (orchestrator card v3). Each command does ONE step, prints
Done / Found / Next / Waiting for, and stops. Nothing runs in the background and nothing starts on its own.

  sdlc/run use [PLAN-nnn|default] the Plan every later command of this checkout runs for (kept in .sdlc/plan,
                                  not committed); with no argument, shows which Plan is active and why
  sdlc/run --plan PLAN-nnn CMD …  one command for another Plan. Which Plan: --plan, then SDLC_PLAN (set by
                                  `sdlc/run auto` for its Brief's Plan), then `sdlc/run use`, then run.yaml's `plan`
  sdlc/run status                 ready, open, merged and blocked tasks of the plan; run settings
  sdlc/run task TASK-n            the whole task: start → implement → pr → review → merge → records, with fixes; it
                                  stops for blocking questions (after one round of the agent's own picks), your
                                  review or approval, escalation and repeated failures. Re-run it to continue.
  sdlc/run task TASK-n --answer "Q-TASK-n-1: option a" [--answer ...] [--message FILE]
                                  answers the agent's open questions (the fix step, S4), then goes on as above:
                                  pr → review → merge → records
  sdlc/run wave N|next [--dry-run] every ready agent task of Plan wave N on one start signal: test agents in parallel
                                  (sdlc/run.yaml → parallel), then `sdlc/run task` one task at a time; stops where
                                  `task` stops. Re-run it to continue.
  sdlc/run start TASK-n           S1: branch + worktree from the protected branch, context packet
  sdlc/run implement TASK-n       S2: the coding or test agent, headless, through the agent adapter (usage logged)
  sdlc/run pr TASK-n              S3: local checks, push, change request, pipeline result
  sdlc/run review TASK-n          S5: a fresh review agent (usage logged); posts the round's summary comment
  sdlc/run fix TASK-n             S4: the same coding agent gets the pipeline failure or the review findings
                                  (stops first when an open blocking question needs another component's
                                  change and no finished FLC resolves it; --force sends the agent anyway)
  sdlc/run fix TASK-n --answer "Q-TASK-n-1: option a" [--answer ...] [--revise]
                                  S4: answers to the agent's open questions, typed inline (repeat --answer, one
                                  per question; with --message FILE too, the file follows the answers). An answer
                                  to a question with `changes_artifact: [DES-nnn|TST-nnn|PLAN-nnn]` (or any answer,
                                  with --revise) also queues a revision: `sdlc/run revise TASK-n` drafts it
  sdlc/run revise TASK-n [--dry-run]
                                  the owning agents draft the new versions an answer needs, in order on one branch:
                                  Design (design agent: only the sections the answer needs), Test design (test-design
                                  agent: strategy and levels only), then the Plan (planning agent; it always moves to
                                  the new parents). One "Revise DES-nnn to vN and PLAN-nnn to vM" change request; the
                                  task waits for it (merge refuses). Spec and Brief changes stay with the PM's step
  sdlc/run revise TASK-n --approve [--as NAME]
                                  you reviewed the revision: confirms each artifact's approval checklist in that
                                  order, adds the approvals to the same change request, merges it, pulls; then
                                  `sdlc/run task TASK-n` goes on
  sdlc/run flc TASK-n [--dry-run]  the fast-lane agent drafts the fast-lane change an answer needs (a blocking
                                  question with `needs_change_in: [COMP-n]`): the FLC record and its change, as one
                                  "FLC-nnn/TASK-1: …" change request; the task waits until the record is done
  sdlc/run flc TASK-n --answer "Q-FLC-nnn-1: option a" [--answer ...]
                                  answers to the fast-lane agent's own questions (it stopped with "needs a
                                  decision first"): recorded on the pending change, sent with the next draft, and
                                  passed to the task's agent when the record is done
  sdlc/run flc FLC-nnn [--message FILE] [--dry-run]
                                  the task of an approved fast-lane record written by hand: the coding or test agent
                                  makes its change on branch flc/FLC-nnn and a "FLC-nnn/TASK-1: …" change request opens;
                                  run again to send the pipeline failure (or --message FILE, your review) to the same agent
  sdlc/run flc FLC-nnn --approve  merges it once the pipeline passes, after your review; then `sdlc/run done FLC-nnn`
  sdlc/run flc TASK-n --approve [--as NAME]
                                  you reviewed it: records your approval in the record, merges it once its pipeline
                                  passes, then runs `sdlc/run done FLC-nnn`
  sdlc/run merge TASK-n [--approve] [--minutes M]
                                  S6: merges if the merge rules allow (--approve = you reviewed and approve it)
  sdlc/run records TASK-n         S7: commits the closed review rounds and the usage entries to the protected branch
  sdlc/run close TASK-n --evidence RUN [--evidence RUN ...] [--approve] [--as NAME] [--minutes M]
                                  S6+S7 for a task that needs no code change (hand-over `no_change`, no commits):
                                  checks that the task's cases pass in those pipeline runs of the protected branch
                                  (RUN = run link or id, e.g. the post-deployment and nightly runs); with --approve,
                                  merges a "PLAN-nnn/TASK-n: … (no code change)" change request that holds the close
                                  record (sdlc/reviews/…/no-change.yaml) and the usage entries
  sdlc/run confirm TASK-n [--finding TEXT ...] [--as NAME] [--minutes M]
                                  S6+S7 for a human task: you confirm each item of its definition of done; merges a
                                  "PLAN-nnn/TASK-n: …" change request that holds the confirm record
                                  (sdlc/reviews/…/human.yaml, with your findings) and the usage entries, so the task
                                  counts as merged and the tasks that depend on it can start
  sdlc/run adopt TASK-n --round N take over a change request opened before sdlc/run (N = review rounds done)
  sdlc/run answer ARTIFACT-ID --answer "Q-1: …" [--answer …] | --accept-recommendations [--except Q-n,…] [--as NAME]
                                  your answers to a draft artifact's open questions (Brief, Spec, Design, Test design,
                                  Plan, UX design, CON): its authoring agent applies them, the checks run, it is merged
                                  again as a draft; then its gate
  sdlc/run approve ARTIFACT-ID [--as NAME] [--part cases|strategy]
                                  the human approves a draft artifact: checks, checklist, approval change request
  sdlc/run done FLC-nnn [--cr N]  marks an approved fast-lane record done once its code is merged: confirm its
                                  definition of done; tasks waiting on its `resolves_questions` can then go on
  sdlc/run rerun TASK-n | N       re-run the failed or cancelled pipeline jobs of a task's (or #N's) change request

Autonomous run mode (run.yaml → autonomy; orchestrator card: Autonomous mode; sdlc/design/autonomy.md):
  sdlc/run auto BRF-nnn [--dry-run]
                                  one Brief from its approved version to accepted milestones: drafts, AI gates, waves,
                                  acceptance reports; stops only at the Spec, UX design and milestone sign-off gates and
                                  the hard stops. Run it again to continue
  sdlc/run draft spec|design|test-design|plan BRF-nnn [--part cases|strategy] [--findings FILE] [--dry-run]
                                  steps 2–4: the step's agent drafts the Brief's next artifact (packet: step_context.py);
                                  its checker and the validators run; it is merged as `status: draft`
  sdlc/run approve ARTIFACT-ID --agent [--part cases|strategy]
                                  the AI gate: the gate-review agent approves a Design, Test design, Plan or fast-lane
                                  record in the human's place (also `revise TASK-n --approve --agent`, `flc TASK-n
                                  --approve --agent`, `done FLC-nnn --agent`); its record goes to sdlc/reviews/gates/
  sdlc/run digest BRF-nnn [--confirm D-1,D-2|all] [--overturn D-n --message FILE]
                                  what agents decided and AI gates approved (sdlc/autonomy/BRF-nnn.yaml), for you
`approve`, `done`, `records`, `close`, `confirm`, `draft`, `answer` and `digest` resume: run again after a failed pipeline and they wait for and merge the open change request.

Settings: sdlc/run.yaml. Local state (gitignored): .sdlc/tasks/, .sdlc/packets/, .sdlc/worktrees/, .sdlc/locks/.
Renumbered plans (Plan rule 13): merged titles map to current numbers by commit ancestry, open change requests by
title text. Local state keeps the number it was started with: finish started tasks before a renumbered plan merges.
Exit code 1 when the step failed or isn't allowed now."""
import argparse, datetime, glob, hashlib, importlib.util, json, os, re, shlex, subprocess, sys, tempfile, time, yaml
from concurrent.futures import ThreadPoolExecutor
from sdlc_lib import find_root, load_scope, matches, map_task_id, renumberings, renumbering_commits, task_from_title, sha256, brief_of

ROOT = find_root(os.getcwd())
os.chdir(ROOT)
CFG = yaml.safe_load(open(os.path.join(ROOT, 'sdlc', 'run.yaml'), encoding='utf-8'))
USE_FILE = os.path.join(ROOT, '.sdlc', 'plan')   # `sdlc/run use PLAN-nnn`: this checkout's Plan (.sdlc/ is gitignored)


def resolve_plan(ref):
    """A Plan given by id (PLAN-002, found as sdlc/artifacts/*/PLAN-002.yaml) or by its path; returns the path from ROOT."""
    ref = (ref or '').strip()
    if re.fullmatch(r'PLAN-\d{3}', ref):
        hits = sorted(glob.glob(os.path.join(ROOT, 'sdlc', 'artifacts', '*', f'{ref}.yaml')))
        if len(hits) != 1:
            raise SystemExit(f"error: {ref}: {'no' if not hits else 'more than one'} Plan file sdlc/artifacts/*/{ref}.yaml")
        return os.path.relpath(hits[0], ROOT)
    if not os.path.isfile(os.path.join(ROOT, ref)):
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
    return CFG['plan'], 'run.yaml'


PLAN_REL, PLAN_SOURCE = _active_plan()
os.environ['SDLC_PLAN'] = PLAN_REL   # the tools and sdlc/run commands this one starts work on the same Plan
PLAN_PATH = os.path.join(ROOT, PLAN_REL)
PLAN = yaml.safe_load(open(PLAN_PATH, encoding='utf-8'))
PLAN_ID = PLAN['id']
TASKS = {t['id']: t for t in PLAN['tasks']}
BASE, REMOTE = CFG.get('base', 'main'), CFG.get('remote', 'origin')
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


def sh(cmd, cwd=ROOT, check=True, capture=True):
    p = subprocess.run(cmd, cwd=cwd, shell=isinstance(cmd, str), capture_output=capture, text=True)
    if check and p.returncode != 0:
        out = (p.stderr or p.stdout or '').strip()
        raise SystemExit(f"error: {cmd if isinstance(cmd, str) else ' '.join(cmd)}\n{out}{git_hint(cmd, out)}")
    return p


def report(done, found=None, nxt=None, waiting=None, ok=True):
    print('\n' + '=' * 72)
    if PLAN_REL != CFG['plan']:   # not run.yaml's Plan: say so, since the same TASK-n exists in every Plan
        print(f"Plan:        {PLAN_ID} ({PLAN_REL}, from {PLAN_SOURCE})")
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
    log = sh(['git', 'log', f'{REMOTE}/{BASE}', '--format=%H %s']).stdout.splitlines()
    done = {merged_id(sha, m.group(2)) for sha, s in (l.split(' ', 1) for l in log if ' ' in l)
            if (m := TITLE_RE.match(s)) and m.group(1) == PLAN_ID}
    todo = list(done)
    while todo:
        for d in TASKS.get(todo.pop(), {}).get('depends_on') or []:
            if d not in done:
                done.add(d); todo.append(d)
    return done


_BEFORE = None


def merged_id(sha, tid):
    """Current id of a task merged in commit `sha` under title number `tid` (Plan rule 13). A renumbering applies
    to commits that are ancestors of the commit that brought it to the protected branch, and to all commits if it
    isn't there yet; renumberings apply in order, so they chain. Commit ancestry, not title text, decides,
    so a task whose title changed in the same plan version still maps."""
    global _BEFORE
    if _BEFORE is None:
        _BEFORE = {}
        for v, (b, _) in renumbering_commits(ROOT, PLAN_PATH, PLAN, f'{REMOTE}/{BASE}').items():
            _BEFORE[v] = set(sh(['git', 'rev-list', f'{b}^@'], check=False).stdout.split())
    return map_task_id(PLAN, tid, {r['plan_version'] for r in renumberings(PLAN)
                                   if r['plan_version'] not in _BEFORE or sha in _BEFORE[r['plan_version']]})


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
    if str(AUTO.get('mode') or 'supervised') == 'autonomous':
        for b in AUTO.get('briefs') or []:
            print(f"Autonomous: {b} — `sdlc/run auto {b}`; digest: {_digest_count(b)} to confirm (`sdlc/run digest {b}`)")
    print(f"Merged ({len(merged)}): {', '.join(sorted(merged, key=lambda x: int(x[5:]))) or '-'}")
    for tid in opened:
        st = load_state(tid)
        if st:
            cr = st.get('change_request') or {}
            print(f"Open:   {tid} — last step {st['steps'][-1]}" + (f", change request {cr.get('url')}" if cr else ''))
            for r in _flcs(st, 'pending', 'open', 'merged'):
                if r['status'] == 'merged' and _flc_status_on_disk(r['id']) == 'done':
                    continue
                print(f"        waits for a fast-lane change ({r['question']}): " +
                      {'pending': f'not drafted — `sdlc/run flc {tid}`',
                       'open': f"{r.get('id')} {(r.get('change_request') or {}).get('url')} — `sdlc/run flc {tid} --approve`",
                       'merged': f"{r.get('id')} merged — `sdlc/run done {r.get('id')}`"}[r['status']])
            for r in _revisions(st, 'pending', 'open'):
                print(f"        waits for {_rev_label(r)} ({r['question']}): " +
                      (f"{r['change_request']['url']} — `sdlc/run revise {tid} --approve`"
                       if r['status'] == 'open' else f'not drafted — `sdlc/run revise {tid}`'))
        else:
            print(f"Open:   {tid} — change request open on the platform (not started with sdlc/run)")
    print('Ready:')
    for tid in ready:
        t = TASKS[tid]
        print(f"  {tid:8} {t.get('executor', 'agent'):5} {t.get('type', ''):6} {t['title']}")
    print(f"Waiting for dependencies: {len(waiting)} tasks")
    if PLAN.get('status') != 'approved':
        print(f"Note: {PLAN_ID} is {PLAN.get('status')}; tasks can't start until it is approved.")
    try:   # readiness check (conventions: PI rule 5, Constitution rule 5); never blocks status
        from readiness import readiness
        print('\n'.join(readiness(ROOT)[0]))
    except Exception as e:
        print(f'Readiness check failed: {e}')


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
        save_state(a.task, {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'human', 'steps': ['S1']})
        dod = '\n'.join(f'             - {d}' for d in t.get('definition_of_done') or [])
        report(f"S1 Start — {a.task} is a human task: {t['title']}.\n"
               f"             Runbook: {os.path.relpath(runbook[0], ROOT) if runbook else 'none'}\n"
               f"             Definition of done:\n{dod}",
               nxt=f'when you are done: `sdlc/run confirm {a.task} [--finding "…" ...] [--minutes M]` — confirms each '
                   f'item and merges the confirm record',
               waiting='you to do the task and confirm each item')

    branch = f'task/{PLAN_ID}-{a.task}'
    worktree = os.path.join(ROOT, '.sdlc', 'worktrees', a.task)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-b', branch, worktree, f'{REMOTE}/{BASE}'])
    role = role_for(t)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    plan_in_wt = os.path.join(worktree, PLAN_REL)
    out = sh([sys.executable, os.path.join(worktree, 'sdlc', 'tools', 'build_context.py'), plan_in_wt, a.task,
              '--role', role, '-o', packet], cwd=worktree, check=False)
    if out.returncode != 0:
        sh(['git', 'worktree', 'remove', '--force', worktree]); sh(['git', 'branch', '-D', branch])
        report(f'S1 Start failed — build_context.py could not build the packet for {a.task}.',
               found=[l for l in (out.stderr + out.stdout).splitlines() if l.strip()][-10:], ok=False)
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    ptext = open(packet, encoding='utf-8').read()
    review = re.search(r'review_mode: (\w+)', ptext)
    mode, relaxed = (review.group(1) if review else None), None
    why = re.search(r'review_mode: human \((first implementing task of [^)]*)\)', ptext)
    if mode == 'human' and why and autonomy_for(f'{PLAN_ID}/{a.task}'):   # orchestrator card: Autonomous mode
        mode, relaxed = 'ai', why.group(1)
    save_state(a.task, {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'agent', 'branch': branch, 'worktree': worktree,
                        'role': f'{role}@{card_version(role)}', 'packet': packet, 'packet_hash': phash,
                        'review_mode': mode, 'review_relaxed': relaxed, 'agent_session': None,
                        'change_request': None, 'steps': ['S1']})
    report(f"S1 Start — {a.task}: {t['title']}\n"
           f"             branch {branch} from {REMOTE}/{BASE}, worktree {os.path.relpath(worktree, ROOT)}\n"
           f"             packet {os.path.relpath(packet, ROOT)} (role {role}, hash {phash[:12]}…), "
           f"review mode {mode or '?'}" + (f" (autonomous mode: AI review instead of the human one for the {relaxed})"
                                           if relaxed else ''),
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
    stop_on_agent_error(s, a.task, 'S2 Implementation', summary, f'sdlc/run implement {a.task}')
    handover = os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.handover-1.md')
    with open(handover, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    st['agent_session'] = s['session_id']
    st['last_agent_output'] = handover
    st['steps'].append('S2')
    save_state(a.task, st)
    commits = sh(['git', 'log', '--oneline', f'{REMOTE}/{BASE}..HEAD'], cwd=st['worktree']).stdout.strip()
    status = re.search(r'^\s*status:\s*(done|partial|blocked|no_change)\b', s['result'], re.M)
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
                else f'`sdlc/run task {a.task}`: it says what a hand-over without commits needs' if ok and not questions
                else 'answer the open questions or decide how to continue'),
           waiting='your go' if commits and ok else 'your decision', ok=ok)


# ---------------------------------------------------------------- S3 change request
DESCRIPTION_RE = re.compile(r'<!-- description -->(.*?)<!-- /description -->', re.S)
ANSWERS_MARK = '<!-- sdlc:answers -->'
DESCRIPTION_ASK = ("\n\nThe change request description is written by sdlc/run from your reports. If anything in it changed "
                   "(commits, case status, open questions and their answers, decisions to confirm), end your reply with the "
                   "complete new description between the lines <!-- description --> and <!-- /description -->: "
                   "sdlc/run replaces the description with it at the next `sdlc/run pr`.")

# Repeated in every fix message: a resumed agent session keeps the role cards it started with, so a rule added to
# _shared.md later (v6 §7a) doesn't reach it otherwise. PLAN-001/TASK-21 rebased twice to pick up new main commits.
BRANCH_RULE = ("\n\nYour branch: add commits on top of it. Don't rebase, amend or squash commits you already handed over; "
               "sdlc/run has pushed them, and rewritten history can't be pushed. If you need something merged to "
               f"the protected branch since your branch started, run `git merge {REMOTE}/{BASE}` (a new commit) "
               "and say so in your reply.")


def _description(st, task):
    """(text, source) of the change request description: the newest agent report that holds a full description
    between <!-- description --> markers, else the first hand-over."""
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    for f in reversed(outs + [first]):
        if os.path.isfile(f):
            m = DESCRIPTION_RE.search(open(f, encoding='utf-8').read())
            if m:
                return m.group(1).strip(), f
    return open(first, encoding='utf-8').read(), first



# ---------------------------------------------------------------- timings (L-030)
TIMINGS = os.path.join(ROOT, '.sdlc', 'timings.jsonl')


def _fmt_s(sec):
    m, s = divmod(int(round(sec)), 60)
    return f'{m}m{s:02d}s'


def _timing(subject, phase, name, seconds, **extra):
    """Append one measurement to .sdlc/timings.jsonl (local, not committed; `tools/timings_report.py` sums it up).
    phase: local_check | push | pipeline_wait | pipeline_job. Never stops a step: a measurement that can't be written is lost."""
    row = {'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'), 'subject': subject,
           'phase': phase, 'name': name, 'seconds': round(seconds, 1), **extra}
    try:
        os.makedirs(os.path.dirname(TIMINGS), exist_ok=True)
        with open(TIMINGS, 'a', encoding='utf-8') as f:
            f.write(json.dumps(row) + '\n')
    except OSError:
        pass


def _local_check(subject, name, cmd, cwd):
    """Run one local check, timed. Returns the CompletedProcess."""
    print(f"Local check: {name} …", flush=True)
    t0 = time.monotonic()
    p = subprocess.run(cmd, shell=True, cwd=cwd, capture_output=True, text=True)
    took = time.monotonic() - t0
    _timing(subject, 'local_check', name, took, result='pass' if p.returncode == 0 else 'fail')
    print(f"Local check: {name}: {'pass' if p.returncode == 0 else 'FAIL'} in {_fmt_s(took)}", flush=True)
    return p


def _wait_pipeline(plat, number, subject, **kw):
    """plat.wait_for_checks, timed: the wall-clock wait, and, where the adapter reports them, each job's queue and run
    time. Prints one Timings line (so it reaches the task log) and returns what wait_for_checks returns."""
    t0, wall0 = time.monotonic(), datetime.datetime.now(datetime.timezone.utc)
    passed, checks = plat.wait_for_checks(number, **kw)
    waited = time.monotonic() - t0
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
        cmd = c['cmd'].format(plan=shlex.quote(PLAN_REL), task=a.task, changed=shlex.quote(changed_file))
        p = _local_check(a.task, c['name'], cmd, wt)
        results.append((c['name'], 'pass' if p.returncode == 0 else 'fail', (p.stdout + p.stderr).strip()[-3000:]))
        if p.returncode != 0:
            break
    os.unlink(changed_file)
    failed = [r for r in results if r[1] == 'fail']
    if failed:
        st['last_failure'] = {'kind': 'local check', 'name': failed[0][0], 'output': failed[0][2]}
        st['steps'].append('S3-failed')
        save_state(a.task, st)
        print(f"\n----- {failed[0][0]} output (last lines) -----\n{failed[0][2]}\n-----")
        report(f"S3 Change request — {a.task}: a local check failed, nothing was pushed.",
               found=[f"{n}: {r}" for n, r, _ in results],
               nxt=f'sdlc/run fix {a.task} — the same agent gets this output',
               waiting='your decision', ok=False)

    t0 = time.monotonic()
    p = sh(['git', 'push', '--quiet', '-u', REMOTE, st['branch']], cwd=wt, check=False)
    _timing(a.task, 'push', 'git push', time.monotonic() - t0, result='pass' if p.returncode == 0 else 'fail')
    if p.returncode != 0:
        remote = sh(['git', 'rev-parse', '--verify', '--quiet', f"{REMOTE}/{st['branch']}"], cwd=wt, check=False).stdout.strip()
        if 'non-fast-forward' in (p.stderr or '') or 'fetch first' in (p.stderr or ''):
            report(f"S3 Change request — {a.task}: the push was refused because the branch's history changed (the agent "
                   f"rebased or amended commits it had handed over); nothing was pushed.",
                   found=[f"remote {st['branch']}: {remote[:7] or 'unknown'}; local: "
                          f"{sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()[:7]}",
                          'if the local branch is what should be reviewed (check `git log` in the worktree), replace '
                          'the remote branch with it'],
                   nxt=f"git -C {os.path.relpath(wt, ROOT)} push --force-with-lease={st['branch']}:{remote or '<remote sha>'} "
                       f"{REMOTE} {st['branch']}; then `sdlc/run pr {a.task}`",
                   waiting='your decision', ok=False)
        out = (p.stderr or p.stdout or '').strip()
        raise SystemExit(f"error: git push --quiet -u {REMOTE} {st['branch']}\n{out}{git_hint(['git', 'push'], out)}")
    plat = platform()
    cr = plat.find_change_request(st['branch'])
    body, source = _description(st, a.task)
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.handover-1.md')
    if not cr or (source != first and st.get('description_from') != source):   # never re-applies the first hand-over
        with tempfile.NamedTemporaryFile('w', suffix='.md', delete=False) as f:
            f.write(f"{body[:60000]}\n\n---\nPacket: {st['packet_hash']} · role {st['role']} · "
                    f"review mode {st['review_mode']} · written by sdlc/run from {os.path.basename(source)}\n")
            body_file = f.name
        if not cr:
            cr = plat.open_change_request(st['branch'], BASE, f"{PLAN_ID}/{a.task}: {t['title']}", body_file)
        else:   # a later round: the agent sent a new description
            plat.update_change_request(cr['number'], body_file)
            print(f"Change request description updated from {os.path.relpath(source, ROOT)}", flush=True)
        os.unlink(body_file)
        st['description_from'] = source
    st['change_request'] = cr
    save_state(a.task, st)
    if st.get('pending_answers'):   # answers given before the change request existed (cmd_fix): on record now
        for body in st['pending_answers']:
            _post_answers(plat, cr, body)
        st['pending_answers'] = []
        save_state(a.task, st)
    print(f"Change request {cr['url']} — waiting for the pipeline…", flush=True)
    passed, checks = _wait_pipeline(plat, cr['number'], a.task)
    st['steps'].append('S3' if passed else 'S3-failed')
    st['pipeline'] = {'passed': passed, 'sha': plat.get_change_request(cr['number'])['sha'],
                      'checks': [{'name': n, 'result': r, 'link': l} for n, r, l in checks]}
    st['last_failure'] = None if passed else {'kind': 'pipeline', 'checks': [n for n, r, _ in checks if r not in ('success', 'skipped', 'neutral')]}
    save_state(a.task, st)
    report(f"S3 Change request — {a.task}: local checks passed, pushed, {cr['url']}\n"
           f"             pipeline {'PASSED' if passed else 'FAILED'}:\n" +
           '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
           found=[f"local: {n}: {r}" for n, r, _ in results],
           nxt=(f'sdlc/run review {a.task} — a fresh reviewer, round {len(st.get("rounds") or []) + 1}' if passed
                else f'sdlc/run fix {a.task} — the same agent gets the failure'),
           waiting='your go', ok=passed)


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
              message=None, round_=None, step=None, rerun=None, subject=None):
    """Run one agent through the agent adapter; returns its summary dict (or None if the adapter gave none)."""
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
    model = (CFG.get('models') or {}).get(role)
    if model:
        cmd += ['--model', model]
    if os.path.exists(summary):
        os.unlink(summary)
    print(f'Running the {role} agent for {task} (this can take a while)…', flush=True)
    p = subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True)
    sys.stderr.write(p.stderr)
    s = json.load(open(summary, encoding='utf-8')) if os.path.isfile(summary) else None
    stop_on_agent_error(s, task, step or f'{phase} ({role})', summary, rerun or f'sdlc/run task {task}')
    return s


def write_tmp(text, suffix='.md'):
    with tempfile.NamedTemporaryFile('w', suffix=suffix, delete=False, encoding='utf-8') as f:
        f.write(text)
        return f.name


# ---------------------------------------------------------------- adopt
def cmd_adopt(a):
    t = need_task(a.task)
    if load_state(a.task):
        report(f'nothing: {a.task} is already known to sdlc/run.', ok=False)
    plat = platform()
    cr = next((c for c in plat.list_change_requests() if task_from_title(PLAN, c['title'])[0] == a.task), None)
    if not cr:
        report(f'nothing: no open change request titled {PLAN_ID}/{a.task}: …', ok=False)
    worktree = os.path.join(ROOT, '.sdlc', 'worktrees', a.task)
    sh(['git', 'fetch', '--quiet', REMOTE, cr['branch']])
    sh(['git', 'worktree', 'add', '-B', cr['branch'], worktree, f"{REMOTE}/{cr['branch']}"])
    role = role_for(t)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    out = sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'build_context.py'), PLAN_PATH, a.task,
              '--role', role, '-o', packet])
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    review = re.search(r'review_mode: (\w+)', open(packet, encoding='utf-8').read())
    rounds = [{'n': n, 'commit': None, 'outcome': 'changes_requested', 'file': None, 'adopted': True}
              for n in range(1, a.round + 1)]
    passed, checks = _wait_pipeline(plat, cr['number'], a.task, appear_timeout_s=10)
    st = {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'agent', 'branch': cr['branch'], 'worktree': worktree,
          'role': f'{role}@{card_version(role)}', 'packet': packet, 'packet_hash': phash,
          'review_mode': review.group(1) if review else None, 'agent_session': None, 'change_request': cr,
          'rounds': rounds, 'adopted': True, 'steps': ['S1', 'S2', 'S3' if passed else 'S3-failed'],
          'pipeline': {'passed': passed, 'sha': cr['sha'], 'checks': [{'name': n, 'result': r, 'link': l} for n, r, l in checks]}}
    save_state(a.task, st)
    report(f"adopted {a.task}: {cr['url']} (branch {cr['branch']}, head {cr['sha'][:7]}), {a.round} review round(s) done.\n"
           f"             pipeline on the head commit: {'PASSED' if passed else 'FAILED or not finished'}.\n"
           f"             The original coding agent's session is unknown: a fix starts a fresh {role} agent with the packet.",
           nxt=(f'sdlc/run review {a.task} — round {a.round + 1}' if passed else f'sdlc/run fix {a.task}'),
           waiting='your go')


# ---------------------------------------------------------------- S5 review
def _changes_since(wt, prev, head):
    """What the author changed since the round that reviewed `prev`. A plain diff prev..HEAD when the branch only got
    commits on top; when it was rebased or the protected branch was merged in, that diff would also hold everything new
    on the protected branch, so the diff is limited to the files the task itself changes."""
    p, n = prev['commit'], prev['n']
    linear = sh(['git', 'merge-base', '--is-ancestor', p, 'HEAD'], cwd=wt, check=False).returncode == 0 and \
        not sh(['git', 'rev-list', '--merges', f'{p}..HEAD'], cwd=wt, check=False).stdout.strip()
    note = "New findings in later rounds are limited to these changes (role card: Later rounds)."
    if linear:
        d = sh(['git', 'diff', f'{p}..HEAD'], cwd=wt, check=False).stdout
        return f"## Changes since round {n} ({p[:7]}..{head[:7]})\n\n{note}\n\n```diff\n{d}\n```\n\n"
    base_then = sh(['git', 'merge-base', p, f'{REMOTE}/{BASE}'], cwd=wt, check=False).stdout.strip()
    base_now = sh(['git', 'merge-base', 'HEAD', f'{REMOTE}/{BASE}'], cwd=wt, check=False).stdout.strip()
    files = sorted(set(sh(['git', 'diff', '--name-only', f'{base_then}..{p}'], cwd=wt, check=False).stdout.split()) |
                   set(sh(['git', 'diff', '--name-only', f'{base_now}..HEAD'], cwd=wt, check=False).stdout.split()))
    d = sh(['git', 'diff', p, 'HEAD', '--', *files], cwd=wt, check=False).stdout if files else ''
    return (f"## Changes since round {n} ({p[:7]} → {head[:7]}, branch rebased or updated from {BASE})\n\n{note} "
            f"Only the files this task changes are shown, so what came from {BASE} in other files is left out.\n\n"
            f"```diff\n{d}\n```\n\n")


def cmd_review(a):
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    if st['steps'][-1] != 'S3':
        report(f"nothing: {a.task}'s last step is {st['steps'][-1]}; a review needs a passing pipeline (S3) first.", ok=False)
    if _flcs(st, 'pending', 'open'):   # the pipeline can't pass without the other component's change
        report(f"nothing: {a.task} waits for a fast-lane change.",
               nxt=f'`sdlc/run flc {a.task}` (draft) or `sdlc/run flc {a.task} --approve`', waiting='the fast-lane change',
               ok=False)
    if _revisions(st, 'pending', 'open'):   # a review now would only wait on the new versions
        report(f"nothing: {a.task} waits for {_rev_label(_revisions(st, 'pending', 'open')[0])}; review it against the "
               f"new versions.",
               nxt=f'`sdlc/run revise {a.task}` (draft) or `sdlc/run revise {a.task} --approve`', waiting='the revision',
               ok=False)
    rounds = st.setdefault('rounds', [])
    n = len(rounds) + 1
    counted = _counted_rounds(rounds) + 1   # rounds that ended `waiting` (on a human answer) don't count toward 3
    if counted > 3 + int(st.get('extra_rounds') or 0):   # the human may grant one more round per message (L-012)
        report(f'nothing: {a.task} already had {counted - 1} review rounds; it is escalated to you.',
               nxt=f'`sdlc/run merge {a.task} --approve`, or one more round with your diagnosis: '
                   f'`sdlc/run task {a.task} --message <file>`', ok=False)
    plat = platform()
    cr = plat.get_change_request(st['change_request']['number'])
    wt = st['worktree']
    sh(['git', 'fetch', '--quiet', REMOTE, BASE, st['branch']], cwd=wt)
    head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    if head != cr['sha']:
        report(f"nothing: the worktree is at {head[:7]} but the change request's head is {cr['sha'][:7]}. "
               f"Run `sdlc/run pr {a.task}` first.", ok=False)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-reviewer.md')
    out = sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'build_context.py'), PLAN_PATH, a.task,
              '--role', 'reviewer', '-o', packet])
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    diff = sh(['git', 'diff', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout
    prev = next((r for r in reversed(rounds) if r.get('commit')), None)
    if prev and prev['commit'] == head:
        since = f"## Changes since round {prev['n']}\n\nNone: the head is the commit round {prev['n']} reviewed ({head[:7]}).\n\n"
    elif prev:
        since = _changes_since(wt, prev, head)
    else:
        since = ''
    earlier = []
    for r in rounds:
        if r.get('file') and os.path.isfile(r['file']):
            earlier.append(f"## Round {r['n']} ({r['outcome']})\n\n" + open(r['file'], encoding='utf-8').read())
    if any(r.get('adopted') for r in rounds):
        for c in plat.list_comments(cr['number']):
            if re.match(r'\**REV-', c['body'].lstrip()):
                earlier.append('## Earlier round (summary comment on the change request)\n\n' + c['body'])
    answers = [c for c in plat.list_comments(cr['number']) if c['body'].lstrip().startswith(ANSWERS_MARK)]
    answered = '\n\n'.join(f"### {c['author']}, {c['at']}\n\n{c['body'].replace(ANSWERS_MARK, '').strip()}"
                             for c in answers) or 'none'
    pipe = '\n'.join(f"- {c['name']}: {c['result']}" for c in st['pipeline']['checks'])
    inputs = (f"This is review round {n} of change request #{cr['number']} ({cr['url']}), head commit {cr['sha']}. "
              f"It is counted round {counted} of 3 (rounds that ended `waiting` don't count).\n"
              f"The branch is checked out read-only in the current directory: don't modify, commit or push anything.\n\n"
              f"## Pipeline results (head {cr['sha'][:7]})\n{pipe}\n\n"
              f"## Change request description\n\n{cr['body']}\n\n"
              f"## Answers recorded on the change request (by the human; they count as recorded answers)\n\n{answered}\n\n"
              f"## Earlier rounds\n\n" + ('\n\n'.join(earlier) or 'none (this is round 1)') + "\n\n"
              f"{since}"
              f"## Diff ({REMOTE}/{BASE}...{cr['sha'][:7]})\n\n```diff\n{diff}\n```\n\n"
              f"## Output\nReply with the review record REV-{a.task}-r{n} as your role card requires, including its outcome. "
              f"Put the summary comment for the change request between the lines <!-- summary --> and <!-- /summary -->.")
    extra = write_tmp(inputs)
    try:
        s = run_agent(st, a.task, 'review', f"reviewer@{card_version('reviewer')}", f'review-r{n}', packet=packet,
                      packet_hash=phash, extra=extra, round_=n, step=f'S5 Review round {n}',
                      rerun=f'sdlc/run review {a.task}')
    finally:
        os.unlink(extra)
    if not s:
        report(f'S5 Review failed — the agent adapter gave no result for {a.task} round {n}.', ok=False)
    record = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.REV-r{n}.md')
    with open(record, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    m = re.findall(r'^\s*outcome:\s*(approved|changes_requested|escalated|waiting)', s['result'], re.M)
    claimed = m[-1] if m else 'unknown'
    # Outcome check: the reviewer card's rule, applied to the record itself; the stricter outcome wins. A record that
    # can't be checked goes to the human (escalated), whatever the round.
    supported, reasons = check_outcome(s['result'], t)
    outcome, notes = claimed, []
    if claimed == 'escalated' and counted < 3:   # only the third counted round escalates (the check may, below)
        outcome, notes = 'changes_requested', [f'only counted round 3 escalates; this is counted round {counted}']
    if claimed not in STRICTNESS:
        outcome, notes = supported or 'escalated', ['the record states no outcome']
    elif supported is None:
        if outcome != 'changes_requested':   # an unchecked record never leads to a merge
            outcome = 'escalated'
    elif STRICTNESS.index(supported) > STRICTNESS.index(outcome):
        outcome = supported
    if outcome == 'changes_requested' and counted >= 3:   # the third counted round, and any extra round after it
        outcome = 'escalated'
    check = None
    if outcome != claimed:
        check = {'claimed': claimed, 'outcome': outcome, 'reasons': notes + reasons}
        with open(record, 'a', encoding='utf-8') as f:
            f.write(f"\n\n## Outcome check by sdlc/run\n\nThe record says `{claimed}`; the reviewer card's rule gives "
                    f"`{outcome}`:\n" + ''.join(f'- {x}\n' for x in check['reasons']))
    summ = re.search(r'<!-- summary -->(.*?)<!-- /summary -->', s['result'], re.S)
    body = (summ.group(1).strip() if summ else s['result']) + \
        (f"\n\n**Outcome check:** the record says `{check['claimed']}`; sdlc/run made it `{check['outcome']}`: "
         + '; '.join(check['reasons']) + '.' if check else '') + \
        f"\n\n---\nReview round {n} by sdlc/run · reviewer packet {phash[:12]}… · cost {s['cost_usd']} USD (estimate)"
    f = write_tmp(body)
    plat.comment(cr['number'], f)
    os.unlink(f)
    rounds.append({'n': n, 'commit': cr['sha'], 'outcome': outcome, 'file': record, 'plan_version': PLAN.get('version'),
                   'artifact_versions': _artifact_versions(),
                   **({'check': check} if check else {})})
    st['steps'].append('S5')
    save_state(a.task, st)
    print('\n----- review record -----\n' + s['result'] + '\n-------------------------')
    mode = st.get('review_mode')
    if outcome == 'approved':
        nxt = (f'sdlc/run merge {a.task} (piece 3b)' + (' — review mode is human: your review and approval on the change request first' if mode == 'human' else ''))
        waiting = 'your review and approval on the change request' if mode == 'human' else 'your go'
    elif outcome == 'escalated':
        nxt, waiting = ('you decide: the record could not be checked (see Found); read it, then `sdlc/run merge '
                        f'{a.task} --approve` or `sdlc/run fix {a.task}`' if supported is None else
                        f'you decide: `sdlc/run merge {a.task} --approve`, or one more round with your diagnosis: '
                        f'`sdlc/run task {a.task} --message <file>`'), 'your decision'
    elif outcome == 'waiting':
        waited, nxt, waiting = _waiting_report(a.task, record)
    else:
        nxt, waiting = f'sdlc/run fix {a.task} — the same agent gets these findings', 'your go'
    report(f"S5 Review — {a.task} round {n}: outcome {outcome.upper()}; summary posted on {cr['url']}\n"
           f"             record saved to {os.path.relpath(record, ROOT)}; cost {s['cost_usd']} USD (estimate)",
           found=([] if s['usage_logged'] else ['usage was NOT logged: the step counts as failed']) +
                 ([f"outcome check: the record says {check['claimed']}, sdlc/run made it {check['outcome']}: "
                   + '; '.join(check['reasons'])] if check else []) +
                 (waited[:-1] if outcome == 'waiting' else []),
           nxt=nxt, waiting=waiting, ok=s['usage_logged'] and outcome != 'unknown')


# ---------------------------------------------------------------- S4 fix
def _counted_rounds(rounds):
    """Review rounds that count toward the limit of 3: a round that ended `waiting` was blocked on a human answer or
    another component's change, which the author could not fix (reviewer card v4)."""
    return sum(1 for r in rounds if r.get('outcome') != 'waiting')


def _fix_rerun(a):
    """The `sdlc/run fix` command line to repeat this fix, with the same answers and message file."""
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    cmd = f'sdlc/run fix {a.task}' + ''.join(f' --answer {shlex.quote(x)}' for x in answers)
    return cmd + (f' --message {shlex.quote(a.message)}' if getattr(a, 'message', None) else '')


def _answers_comment(task, how, message):
    """The change request comment that records the human's answers (the reviewer counts only these)."""
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'the human')
    return (f"{ANSWERS_MARK}\n**Answers to {task}'s open questions**, sent to the agent with `sdlc/run fix {how}` by {who} "
            f"on {datetime.date.today().isoformat()}:\n\n{message}")


def _post_answers(plat, cr, body):
    f = write_tmp(body)
    plat.comment(cr['number'], f)
    os.unlink(f)
    print(f"Recorded the answers on {cr['url']}", flush=True)


def cmd_fix(a):
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    last = st['steps'][-1]
    rounds = st.get('rounds') or []
    plat = platform()
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    if not getattr(a, 'force', False):
        stop_on_outside_blockers(a.task, skip={m.group(1) for x in answers if (m := re.match(r'\s*(' + QID + r')', x))})
    review_wait = last == 'S5' and rounds and rounds[-1]['outcome'] in ('waiting', 'changes_requested')
    # Escalated: the human decides. With their message (a diagnosis, a direction) they may grant one more round instead
    # of merging as is; without one, nothing new would reach the agent (PLAN-001/TASK-58: 3 rounds, each a new guess).
    extra = last == 'S5' and rounds and rounds[-1]['outcome'] == 'escalated' and \
        bool(getattr(a, 'message', None) or answers)
    review_wait = review_wait or extra
    if extra:
        st['extra_rounds'] = int(st.get('extra_rounds') or 0) + 1
        save_state(a.task, st)
        print(f"{a.task} is escalated: your message starts one more round (extra round {st['extra_rounds']}); the next "
              f"review that isn't approved escalates again.", flush=True)
    if getattr(a, 'message', None) or answers:
        # S3: stopped before the review for open questions. S3-failed: the pipeline still fails after the automatic fixes
        # and the human sends what they found (PLAN-001/TASK-46: the failure's cause was in the harness, not in the log).
        if last not in ('S2', 'S3', 'S3-failed', 'S4') and not review_wait:
            report(f"nothing: a message to the agent fits after implement, a failed pipeline, fix or a review that waits on "
                   f"answers, but {a.task}'s last step is {last}.", ok=False)
        message = '\n'.join(f'- {x}' for x in answers)
        if getattr(a, 'message', None):
            message += ('\n\n' if message else '') + open(a.message, encoding='utf-8').read()
        kind, round_ = ('your message on the pipeline failure' if last == 'S3-failed' and not answers
                        else 'answers to open questions'), None
        flcq = _queue_flcs(st, a.task, answers)
        if flcq:
            save_state(a.task, st)
            print(f"The answer to {', '.join(r['question'] for r in flcq)} needs a change in "
                  f"{', '.join(sorted({c for r in flcq for c in r['components']}))}: `sdlc/run flc {a.task}` drafts the "
                  f"fast-lane change after this step.", flush=True)
        queued = [] if getattr(a, 'no_revise', False) else _queue_revisions(st, a.task, answers, getattr(a, 'revise', False))
        if queued:
            save_state(a.task, st)
            for r in queued:   # say which artifacts, and who drafts them (PLAN-001/TASK-54: a Design change was
                ours, other = _revise_targets(r['artifacts'])   # announced as a Plan revision, then refused)
                print(f"The answer to {r['question']} needs new versions of {', '.join(ours + other)}: " +
                      (f"`sdlc/run revise {a.task}` has the owning agents draft {' → '.join(ours)} after this step."
                       if not other else f"{', '.join(other)} comes from its owning step (the PM's), so `sdlc/run "
                       f"revise` will stop until that version is approved."), flush=True)
        if not getattr(a, 'no_post', False):   # on record where the reviewer looks
            how = ' and '.join(f for f, on in (('--answer', answers), ('--message', getattr(a, 'message', None))) if on)
            body = _answers_comment(a.task, how, message)
            if st.get('change_request'):
                _post_answers(plat, st['change_request'], body)
            else:   # no change request yet: `sdlc/run pr` posts it when it opens one (PLAN-001/TASK-39 lost Q-TASK-39-4)
                st.setdefault('pending_answers', []).append(body)
                save_state(a.task, st)
                print('No change request yet: the answers will be posted on it when `sdlc/run pr` opens it.', flush=True)
        if review_wait:   # the answers resolve findings of the last review round: send its record along
            r = rounds[-1]
            message += (f"\n\nReview round {r['n']} (REV-{a.task}-r{r['n']}, on {(r['commit'] or '')[:7]}) came back as "
                        f"{r['outcome']}" + (" and the human grants one more round: follow their message above first" if
                                             r['outcome'] == 'escalated' else '') +
                        f". Apply the answers above to its findings that wait on them, and address any other "
                        f"open finding. Commit on the same branch, don't push. Reply with the new commit(s) and a `resolves:` "
                        f"list mapping each finding to what you did.\n\n" + open(r['file'], encoding='utf-8').read())
            kind, round_ = f"answers to review round {r['n']}", r['n'] + 1
    elif last == 'S3-failed':
        lf = st.get('last_failure') or {}
        if lf.get('kind') == 'local check':
            what = f"A local check failed before pushing: {lf['name']}.\n\n```\n{lf['output']}\n```"
        else:
            logs = plat.failed_check_logs(st['change_request']['number'])
            if not logs.strip():   # the head has no failed check (a newer commit's pipeline is running or passed)
                report(f"nothing: no failed check on {a.task}'s change request head; its pipeline may still be running "
                       f"or have passed since. Nothing for the agent to fix.",
                       nxt=f'sdlc/run pr {a.task} (reads the pipeline again)', waiting='your go', ok=False)
            what = f"The pipeline failed on the change request: {', '.join(lf.get('checks') or [])}.\n\n```\n{logs}\n```"
        message = (f"{what}\n\nThis is a pipeline failure, not a review round. Fix it within your task's allowed paths "
                   f"(if the only fix is outside them, raise an open question with `needs_change_in: [COMP-n]`). Commit on the same branch, don't push. "
                   f"Reply with the new commit(s) and what you changed.")
        kind, round_ = 'pipeline fix', None
    elif last == 'S5' and rounds and rounds[-1]['outcome'] == 'changes_requested':
        r = rounds[-1]
        message = (f"Review round {r['n']} (REV-{a.task}-r{r['n']}, on {(r['commit'] or '')[:7]}) came back as "
                   f"changes_requested. The review record follows. Address its findings (findings marked as notes need no "
                   f"action unless you think they help). Commit on the same branch, don't push. Reply with the new "
                   f"commit(s), a `resolves:` list mapping each finding to what you did, and any update to the change "
                   f"request's open questions.\n\n" + open(r['file'], encoding='utf-8').read())
        kind, round_ = f"review round {r['n']} findings", r['n'] + 1
    else:
        report(f"nothing: {a.task}'s last step is {last}; there is no failure or changes_requested review to fix.", ok=False)
    message += DESCRIPTION_ASK + BRANCH_RULE
    msg_file = write_tmp(message)
    if st.get('agent_session'):
        s = run_agent(st, a.task, 'implementation', st['role'], 'fix', resume=st['agent_session'], message=msg_file, round_=round_,
                      step=f'S4 Fix ({kind})', rerun=_fix_rerun(a))
    else:   # adopted: the original session is unknown, start a fresh agent with the packet and the message
        s = run_agent(st, a.task, 'implementation', st['role'], 'fix', packet=st['packet'], packet_hash=st['packet_hash'],
                      extra=msg_file, round_=round_, step=f'S4 Fix ({kind})', rerun=_fix_rerun(a))
    os.unlink(msg_file)
    if not s:
        report(f'S4 Fix failed — the agent adapter gave no result for {a.task}.', ok=False)
    if not st.get('agent_session'):
        st['agent_session'] = s['session_id']
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.agent-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.agent-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    st['last_agent_output'] = out
    st['steps'].append('S4')
    save_state(a.task, st)
    sh(['git', 'fetch', '--quiet', REMOTE, st['branch']], cwd=st['worktree'], check=False)
    new = sh(['git', 'log', '--oneline', f"{REMOTE}/{st['branch']}..HEAD"], cwd=st['worktree'], check=False).stdout.strip()
    print('\n----- agent reply -----\n' + s['result'] + '\n-----------------------')
    pend = _revisions(st, 'pending')
    fpend = _flcs(st, 'pending')
    nxt = (f'sdlc/run pr {a.task} — local checks, push, pipeline; or `sdlc/run task {a.task}` to go on through '
           f'review and merge' if new else 'decide how to continue (no new commits)')
    if fpend:
        nxt = (f"sdlc/run flc {a.task} — the fast-lane agent drafts the change for "
               f"{', '.join(r['question'] for r in fpend)}; or `sdlc/run task {a.task}` (it does that, then waits for "
               f"your approval)")
    elif pend:   # the answer needs new versions first: the change request can't merge before them (merge refuses)
        nxt = (f"sdlc/run revise {a.task} — the owning agents draft {', '.join(_rev_label(r) for r in pend)} for "
               f"{', '.join(r['question'] for r in pend)}; or `sdlc/run task {a.task}` (it does that, then waits for "
               f"your approval of the revision)")
    report(f"S4 Fix — {a.task} ({kind}): agent finished; cost {s['cost_usd']} USD (estimate)\n"
           f"             new commits:\n" + '\n'.join(f'               {c}' for c in (new.splitlines() or ['(none)'])),
           found=([] if s['usage_logged'] else ['usage was NOT logged: the step counts as failed']) +
                 [f"{_rev_label(r)} is pending for {r['question']} ({r['answer']})" for r in pend] +
                 [f"a fast-lane change is pending for {r['question']} ({r['answer']})" for r in fpend],
           nxt=nxt, waiting='your go',
           ok=(bool(new) or bool(pend) or bool(fpend)) and s['usage_logged'] and not s['is_error'])


# ---------------------------------------------------------------- S6 merge
def _harness_fixes(st, t):
    """Acceptance-support paths an implementing task's change request changes: harness fixes (conventions: Task
    execution). Their review is human, whatever the task's review mode."""
    support = (load_scope(ROOT) or {}).get('acceptance_support') or []
    wt = st.get('worktree')
    if role_for(t) != 'coder' or not support or not wt or not os.path.isdir(wt):
        return []
    return [p for p in changed_paths(wt) if matches(p, support)]


def cmd_merge(a):
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    plat = platform()
    cr = plat.get_change_request(st['change_request']['number'])
    title = f"{PLAN_ID}/{a.task}: {t['title']} (#{cr['number']})"
    rounds = st.get('rounds') or []
    if cr['merged']:
        st['steps'].append('S6'); st['merged'] = {'by': 'human, on the platform', 'commit': None}
        save_state(a.task, st)
        report(f"S6 Merge — {a.task}: {cr['url']} was already merged on the platform.",
               nxt=f'sdlc/run records {a.task} — commits the review rounds and usage entries', waiting='your go')
    fl = _flcs(st, 'pending', 'open') + [r for r in _flcs(st, 'merged') if _flc_status_on_disk(r['id']) != 'done']
    if fl:
        r = fl[0]
        report(f"nothing: {a.task} waits for the fast-lane change that the answer to {r['question']} needs" +
               (f" ({r['id']}, {r['change_request']['url']})." if r.get('id') else ' (not drafted yet).'),
               nxt={'pending': f'`sdlc/run flc {a.task}`', 'open': f'`sdlc/run flc {a.task} --approve` after reviewing it',
                    'merged': f"`sdlc/run done {r.get('id')}`"}[r['status']] + f'; then `sdlc/run task {a.task}`',
               waiting='the fast-lane change', ok=False)
    revs = _revisions(st, 'pending', 'open')
    if revs:   # the task's tests and definition of done change with that version: merging first breaks main
        r = revs[0]
        report(f"nothing: {a.task} waits for {_rev_label(r)}, which the answer to {r['question']} needs" +
               (f" ({r['change_request']['url']})." if r['status'] == 'open' else ' (not drafted yet).'),
               nxt=(f"`sdlc/run revise {a.task} --approve` after reviewing it" if r['status'] == 'open'
                    else f'`sdlc/run revise {a.task}`') + f'; then `sdlc/run task {a.task}`',
               waiting='the revision', ok=False)
    last = rounds[-1] if rounds else None
    if not last or last['outcome'] not in ('approved', 'escalated'):
        report(f"nothing: {a.task} has no approved (or escalated) review round yet.", ok=False)
    if last['commit'] != cr['sha']:
        report(f"nothing: the last review round reviewed {(last['commit'] or '?')[:7]}, but the change request's head is "
               f"{cr['sha'][:7]}. A new commit needs a new review round.", ok=False)
    if not (st.get('pipeline') or {}).get('passed') or st['pipeline'].get('sha') != cr['sha']:
        report(f"nothing: the pipeline hasn't passed on {cr['sha'][:7]}. Run `sdlc/run pr {a.task}`.", ok=False)
    gate = CFG['settings'].get('gate', 'per_milestone')
    harness = _harness_fixes(st, t)
    human = (st.get('review_mode') == 'human' or gate == 'per_change_request' or last['outcome'] == 'escalated'
             or bool(harness))
    if human and not a.approve:
        why = ('the review mode is human' if st.get('review_mode') == 'human' else
               'the outcome is escalated' if last['outcome'] == 'escalated' else
               f"it changes acceptance-test support code (harness fixes: {', '.join(harness)})" if harness else
               'the gate is per_change_request')
        report(f"S6 Merge — {a.task}: waiting for you, because {why}.\n"
               f"             Review {cr['url']} (diff, pipeline, the review summaries), then run "
               f"`sdlc/run merge {a.task} --approve` (add `--minutes M` to log the minutes you spent).",
               waiting='your review and approval', ok=False)
    if a.approve:
        last['human'] = {'decision': 'approved', 'by': os.environ.get('USER', 'human'), 'commit': cr['sha'],
                         'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')}
        if a.minutes:
            sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
                f'{PLAN_ID}/{a.task}', '--phase', 'review', '--who', last['human']['by'], '--activity', 'review',
                '--minutes', str(a.minutes)])
    sha = plat.merge_change_request(cr['number'], title, cr['sha'])
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run', 'commit': sha}
    save_state(a.task, st)
    report(f"S6 Merge — {a.task}: {cr['url']} squash-merged as {sha[:7]} ({title}).",
           nxt=f'sdlc/run records {a.task} — commits the review rounds and usage entries', waiting='your go')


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
    print(f"{what}: {cr['url']} — waiting for the pipeline…", flush=True)
    passed, checks = _wait_pipeline(plat, cr['number'], title)
    if wt:
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    if not passed:
        report(f"{what}: {cr['url']} is open, but its pipeline failed:\n" +
               '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
               found=['a cancelled or abandoned job is usually a runner problem: re-run it',
                      'a failing check means the change itself is wrong: report it (this is framework bookkeeping)'],
               nxt=f"`sdlc/run rerun {cr['number']}`, then `{cmd}` again: it resumes and merges",
               waiting='your decision', ok=False)
    return plat.merge_change_request(cr['number'], title, cr['sha'])


# ---------------------------------------------------------------- ship (L-031)
OWNED_BRANCHES = (('task/', 'sdlc/run task TASK-n'), ('flc/', 'sdlc/run flc FLC-nnn'), ('records/PLAN-', 'sdlc/run records TASK-n'),
                  ('close/', 'sdlc/run close TASK-n'), ('approve/', 'sdlc/run approve ARTIFACT'),
                  ('done/', 'sdlc/run done FLC-nnn'), ('revise/', 'sdlc/run revise TASK-n'), ('accept/', 'sdlc/run accept MS-n'),
                  ('draft/', 'sdlc/run draft STEP BRF-nnn'), ('digest/', 'sdlc/run digest BRF-nnn'),
                  ('answer/', 'sdlc/run answer ARTIFACT'))


def cmd_ship(a):
    """Ship the current branch: push it, open its change request (or use the open one), wait for the pipeline,
    squash-merge it, switch to the protected branch and pull. For changes made by hand (framework fixes, records,
    runbooks); a branch an sdlc/run command made stays with that command, which also does its bookkeeping."""
    branch = sh(['git', 'branch', '--show-current']).stdout.strip()
    if not branch:
        report('nothing: HEAD is detached; check out the branch to ship.', ok=False)
    if branch == BASE:
        report(f'nothing: you are on {BASE}. Commit your change on a branch (`git switch -c <name>`), then ship it.', ok=False)
    owner = next((cmd for prefix, cmd in OWNED_BRANCHES if branch.startswith(prefix)), None)
    if owner and not a.force:
        report(f"nothing: {branch} belongs to an sdlc/run command; `{owner}` waits, merges and does its bookkeeping.",
               found=['--force ships it anyway, without that bookkeeping'], ok=False)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    ahead = int(sh(['git', 'rev-list', '--count', f'{REMOTE}/{BASE}..HEAD']).stdout.strip() or 0)
    if not ahead:
        report(f'nothing: {branch} has no commits that {BASE} lacks.', ok=False)
    dirty = [l[3:] for l in sh(['git', 'status', '--porcelain', '--untracked-files=no']).stdout.splitlines()]
    if dirty:
        print(f"Not shipped (uncommitted, stays in your checkout): {', '.join(dirty)}", flush=True)
    head = sh(['git', 'rev-parse', 'HEAD']).stdout.strip()

    t0 = time.monotonic()
    p = sh(['git', 'push', '--quiet', '-u', REMOTE, branch], check=False)
    _timing(branch, 'push', 'git push', time.monotonic() - t0, result='pass' if p.returncode == 0 else 'fail')
    if p.returncode != 0:
        out = (p.stderr or p.stdout or '').strip()
        report(f'ship — {branch}: the push was refused; nothing was opened or merged.',
               found=[out.splitlines()[-1] if out else 'no output'] + ([git_hint(['git', 'push'], out).strip()]
                                                                      if git_hint(['git', 'push'], out) else []),
               nxt='if the remote branch has commits you lack: `git pull --rebase`, then `sdlc/run ship` again',
               waiting='your decision', ok=False)

    plat = platform()
    cr = plat.find_change_request(branch)
    if not cr:
        subjects = sh(['git', 'log', '--reverse', '--format=%s', f'{REMOTE}/{BASE}..HEAD']).stdout.splitlines()
        title = a.title or (subjects[0] if len(subjects) == 1 else branch.replace('-', ' ').replace('/', ': ', 1))
        body = sh(['git', 'log', '--reverse', '--format=### %s%n%n%b', f'{REMOTE}/{BASE}..HEAD']).stdout.strip()
        with tempfile.NamedTemporaryFile('w', suffix='.md', delete=False) as f:
            f.write(f"{body[:60000]}\n\n---\nOpened by `sdlc/run ship` from {branch} ({ahead} commit(s)).\n")
            body_file = f.name
        cr = plat.open_change_request(branch, BASE, title, body_file)
        os.unlink(body_file)
        print(f"Opened {cr['url']}", flush=True)
    else:
        print(f"Using the open change request {cr['url']}", flush=True)
    cr = _await_head(plat, cr['number'], head)   # not the previous head's finished checks
    if cr['sha'] != head:
        report(f"ship — {branch}: {cr['url']} still shows an older head after 3 minutes; nothing was merged.",
               nxt='`sdlc/run ship` again in a minute', waiting='GitHub', ok=False)

    print(f"{cr['url']} — waiting for the pipeline…", flush=True)
    passed, checks = _wait_pipeline(plat, cr['number'], branch)
    lines = '\n'.join(f'               {r:8} {n}' for n, r, _ in checks)
    if not passed:
        report(f"ship — {branch}: {cr['url']} is open, but its pipeline FAILED:\n{lines}",
               found=['a cancelled job is usually a runner problem; a failing check means the change needs a fix'],
               nxt=f"runner problem: `sdlc/run rerun {cr['number']}`, then `sdlc/run ship`; a real failure: fix, commit, "
                   f"`sdlc/run ship` (it pushes and uses the same change request)",
               waiting='your decision', ok=False)
    if a.no_merge:
        report(f"ship — {branch}: pipeline passed on {cr['url']}; not merged (--no-merge).",
               nxt=f'`sdlc/run ship` to merge', waiting='your review')

    sha = plat.merge_change_request(cr['number'], f"{cr['title']} (#{cr['number']})", head)
    sw = sh(['git', 'switch', BASE], check=False)
    pull = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False) if sw.returncode == 0 else sw
    found = []
    if pull.returncode != 0:
        found.append(f"`git switch {BASE} && git pull` failed: {((pull.stderr or pull.stdout or '').strip().splitlines() or ['?'])[-1]}")
    elif not a.keep_branch:
        sh(['git', 'branch', '-D', branch], check=False)   # squash-merged: git can't tell it is merged, -d would refuse
        found.append(f'local branch {branch} deleted (its head {head[:7]} is what was merged)')
    report(f"ship — {branch}: merged {cr['url']} into {BASE} ({sha[:7]})" +
           (f'; on {BASE}, pulled' if pull.returncode == 0 else '') + f":\n{lines}",
           found=found, ok=pull.returncode == 0,
           nxt=None if pull.returncode == 0 else f'`git switch {BASE} && git pull` by hand',
           waiting=None if pull.returncode == 0 else 'your checkout')


# ---------------------------------------------------------------- S7 records
def _review_yaml(text):
    """The review record as YAML: the fenced block that holds `id: REV-`, else the whole text."""
    for block in re.findall(r'```ya?ml\n(.*?)```', text, re.S):
        if re.search(r'^id:\s*REV-', block, re.M):
            return block, 'yaml'
    return text, 'md'


STRICTNESS = ('approved', 'waiting', 'changes_requested', 'escalated')


def check_outcome(record_text, task):
    """Apply the reviewer card's outcome rule to a review record (reviewer card: Severity and outcome).
    Returns (outcome the record supports, [reasons]); the outcome is None when the record can't be checked
    (no REV YAML block, YAML that doesn't parse, a covered AC or an assigned case without a verdict).
    Not counted: findings with `waits_on` or listed in `resolves`, and negative verdicts whose evidence names a
    finding with `waits_on`."""
    body, ext = _review_yaml(record_text or '')
    if ext != 'yaml':
        return None, ['the record has no YAML block with `id: REV-…`']
    try:
        doc = yaml.safe_load(body) or {}
    except yaml.YAMLError as e:
        return None, [f"the record's YAML doesn't parse: {str(e).splitlines()[0]}"]
    if not isinstance(doc, dict):
        return None, ["the record's YAML is not a mapping"]
    ai = doc.get('ai_review') or {}
    findings = [f for f in ai.get('findings') or [] if isinstance(f, dict)]
    waiting = {str(f.get('id')) for f in findings if f.get('waits_on')}
    cites_waiting = lambda v: bool(waiting) and any(re.search(rf'\b{re.escape(w)}\b', json.dumps(v.get('evidence') or ''))
                                                    for w in waiting)
    why, unverifiable = [], []
    for name, result in (doc.get('checks') or {}).items():
        if str(result).strip().lower() == 'fail':
            why.append(f'check {name} failed')
    for key, required, good in (('acceptance_criteria', task.get('covers') or [], ('met',)),
                                ('test_cases', (task.get('tests') or []) + (task.get('writes_tests') or []), ('proven',)),
                                ('design_conformance', [], ('met',))):
        verdicts = {}
        for v in ai.get(key) or []:
            if isinstance(v, dict) and v.get('id'):
                verdicts[str(v['id'])] = v
        unverifiable += [f'{x} has no verdict' for x in required
                         if x not in verdicts and not any(k.endswith('/' + x) or x.endswith('/' + k) for k in verdicts)]
        for vid, v in verdicts.items():
            if str(v.get('verdict')) not in good and not cites_waiting(v):
                why.append(f"{vid}: {v.get('verdict')}")
    resolved = {str(x) for x in doc.get('resolves') or []}   # a finding listed again but resolved by this commit
    counted = [f for f in findings if str(f.get('severity')) in ('blocking', 'major') and not f.get('waits_on')
               and str(f.get('id')) not in resolved]
    why += [f"{f.get('id')} ({f.get('severity')}) is open" for f in counted]
    if unverifiable:
        return None, unverifiable
    if why:
        return 'changes_requested', why
    held = sorted(str(f.get('id')) for f in findings if str(f.get('severity')) in ('blocking', 'major')
                  and f.get('waits_on') and str(f.get('id')) not in resolved)
    if held:
        return 'waiting', [f"{', '.join(held)} wait{'s' if len(held) == 1 else ''} on an answer or another change"]
    return 'approved', []


def _entry_key(e):
    return (e.get('kind'), e.get('at'), e.get('subject'), e.get('phase'), e.get('role'), e.get('round'))


def cmd_records(a):
    need_task(a.task)
    st = need_state(a.task, 'S6')
    if 'S7' in st['steps']:
        report(f'nothing: the records of {a.task} are already committed.', ok=False)
    plat = platform()
    branch = f'records/{PLAN_ID}-{a.task}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', f'records-{a.task}')
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"Records: {PLAN_ID}/{a.task} (#{cr['number']})", None,
                                  f'S7 Records — {a.task} (resumed)', f'sdlc/run records {a.task}')
        _records_done(a.task, st, cr, sha, 'resumed: the records change request')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    files = []
    # review rounds
    rdir = os.path.join(wt, 'sdlc', 'reviews', PLAN_ID, a.task)
    os.makedirs(rdir, exist_ok=True)
    comments = None
    for r in st.get('rounds') or []:
        if r.get('file') and os.path.isfile(r['file']):
            body, ext = _review_yaml(open(r['file'], encoding='utf-8').read())
            if r.get('check') and ext == 'yaml':
                body = body.rstrip() + '\n# outcome check by sdlc/run (the reviewer card\'s rule, applied to this record)\n' + \
                    yaml.safe_dump({'outcome_check': r['check']}, sort_keys=False, allow_unicode=True)
            if r.get('human') and ext == 'yaml':
                body = body.rstrip() + '\n# human decision recorded by sdlc/run\n' + yaml.safe_dump(
                    {'human_decision': r['human']}, sort_keys=False)
        else:   # adopted round: only its summary comment exists
            if comments is None:
                comments = plat.list_comments(st['change_request']['number'])
            match = [c['body'] for c in comments if re.match(rf"\**REV-{a.task}-r{r['n']}\b", c['body'].lstrip())]
            if not match:
                continue
            body, ext = ('Summary comment only: this round ran before sdlc/run, its full record was not kept.\n\n'
                         + match[-1]), 'md'
        path = os.path.join(rdir, f"r{r['n']}.{ext}")
        with open(path, 'w', encoding='utf-8') as f:
            f.write(body if body.endswith('\n') else body + '\n')
        files.append(os.path.relpath(path, wt))
    # usage entries: the ones in the local ledgers that the protected branch doesn't have yet
    ufiles, moved = _usage_entries(wt)
    files += ufiles
    brief = autonomy_for(f'{PLAN_ID}/{a.task}')
    if brief:   # the digest: what the human didn't decide in this task (orchestrator card: Autonomous mode)
        url = st['change_request']['url']
        ents = [{'kind': 'review_mode', 'subject': f'{PLAN_ID}/{a.task}', 'link': url,
                 'text': f"AI review only: no human review for the {st['review_relaxed']} (autonomous mode)"}] \
            if st.get('review_relaxed') else []
        body = plat.get_change_request(st['change_request']['number']).get('body') or ''
        ents += [{'kind': 'decision', 'subject': f'{PLAN_ID}/{a.task}', 'text': d, 'link': url} for d in _decided_items(body)]
        dig = _digest_add(wt, brief, ents)
        if dig:
            files.append(dig)
    if not files:
        sh(['git', 'worktree', 'remove', '--force', wt])
        report(f'nothing: {a.task} has no review rounds or usage entries to record.', ok=False)
    sh(['git', 'add', *files], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Records: {PLAN_ID}/{a.task} review rounds and usage'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f"Closed review rounds and usage entries of {PLAN_ID}/{a.task} (Review rule 5; Usage), "
                     f"committed by `sdlc/run records`.\n\n" + '\n'.join(f'- `{f}`' for f in files) + '\n')
    cr = plat.open_change_request(branch, BASE, f'Records: {PLAN_ID}/{a.task}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Records: {PLAN_ID}/{a.task} (#{cr['number']})", wt,
                              f'S7 Records — {a.task}', f'sdlc/run records {a.task}')
    _records_done(a.task, st, cr, sha, f"{len([f for f in files if '/reviews/' in f])} review round(s) and {moved} "
                  f"usage entr{'y' if moved == 1 else 'ies'}")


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
        with open(target, 'w', encoding='utf-8') as f:
            f.write(header + yaml.safe_dump(merged, sort_keys=False, allow_unicode=True))
        files.append(os.path.relpath(target, wt)); moved += len(new)
    return files, moved


def _records_done(task, st, cr, sha, what):
    # the entries now live on the protected branch: drop the local copies so `git pull` brings them back cleanly
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)
    if st.get('worktree'):
        sh(['git', 'worktree', 'remove', '--force', st['worktree']], check=False)
    st['steps'].append('S7'); st['records'] = {'change_request': cr['url'], 'commit': sha}
    save_state(task, st)
    report(f"S7 Records — {task}: {what} merged to {BASE} via {cr['url']} ({sha[:7]}); task worktree removed.\n"
           f"             {task} is done.",
           nxt='run `git pull`, then `sdlc/run status` to see the next ready tasks',
           waiting='your start signal for the next task')


# ---------------------------------------------------------------- accept (step 7: milestone acceptance)
ACCEPT_WORKFLOWS = ('deploy.yml', 'nightly-ios-e2e.yml', 'pr-pipeline.yml')


def _accept_download(plat, rid, label):
    """Download a run's test results and evidence once to .sdlc/acceptance/<run id>/. Returns (folder, problem):
    problem when nothing could be downloaded or the download holds no test results (a run that tested nothing, such
    as the deploy run of a records-only merge, FLC-032); the empty folder is removed then."""
    import shutil
    d = os.path.join(ROOT, '.sdlc', 'acceptance', rid)
    if not (os.path.isdir(d) and os.listdir(d)):
        os.makedirs(d, exist_ok=True)
        print(f'Downloading the results of {label}…', flush=True)
        note = plat.download_test_results(rid, d)
        if note:
            shutil.rmtree(d, ignore_errors=True)
            return None, f'{label}: no test results to download ({note})'
    if not any(f.endswith('.xml') for _, _, fs in os.walk(d) for f in fs):
        shutil.rmtree(d, ignore_errors=True)
        return None, f'{label}: its download holds no test results'
    return d, None


def _accept_runs(plat, refs, ms):
    """Pipeline runs for an acceptance report, each finished, on a commit of the protected branch, with test results.
    Runs given with --evidence must all qualify. By default, per workflow in run.yaml's `acceptance.workflows`, the
    newest finished run on the protected branch that has test results: runs that tested nothing (the deploy run of a
    records-only merge, FLC-032) are skipped and named. Returns (runs, problems, notes)."""
    notes, runs, problems = [], [], []

    def entry(info, d):
        return {'id': info['id'], 'url': info.get('url'), 'workflow': info.get('name'),
                'commit': info.get('head_sha') or '', 'conclusion': info.get('conclusion'), 'dir': d}

    def on_base(info):
        return sh(['git', 'merge-base', '--is-ancestor', info.get('head_sha') or '', f'{REMOTE}/{BASE}'],
                  check=False).returncode == 0

    def label(info):
        return f"run {info['id']} ({info.get('name')}, {(info.get('head_sha') or '?')[:7]})"

    if refs:
        for ref in refs:
            rid = _run_id(ref)
            if not rid:
                problems.append(f'{ref}: not a pipeline run link or id'); continue
            info = plat.run_info(rid)
            if info.get('status') != 'completed':
                problems.append(f"{label(info)} is {info.get('status')}: wait for it to finish"); continue
            if not on_base(info):
                problems.append(f'{label(info)}: not a commit of {BASE} (a pull request run proves nothing on the test '
                                f'environment; start the workflow on {BASE} instead)'); continue
            d, why = _accept_download(plat, rid, label(info))
            if why:
                problems.append(why); continue
            runs.append(entry(info, d))
        return runs, problems, notes
    if not hasattr(plat, 'recent_runs'):
        return [], [f'the platform adapter has no recent_runs: give the runs with --evidence'], []
    for wf in (CFG.get('acceptance') or {}).get('workflows') or ACCEPT_WORKFLOWS:
        skipped, found = [], None
        for info in plat.recent_runs(wf, BASE, 10):
            if not on_base(info):
                continue
            d, why = _accept_download(plat, info['id'], label(info))
            if why:
                skipped.append(info['id']); continue
            found = entry(info, d); break
        if skipped:
            notes.append(f"{wf}: skipped {len(skipped)} newer run(s) without test results ({', '.join(skipped)}), "
                         f"e.g. merges that changed only records")
        if found:
            runs.append(found)
        else:
            notes.append(f'no recent run of {wf} on {BASE} has test results: its cases count as not run. Start it on '
                         f'{BASE} (a pull-request run doesn\'t count), then run this again')
    return runs, problems, notes


def _accept_local_done(rel):
    """After an acceptance report is merged (L-028): the local ledgers and the local copy of the report make way for the
    merged ones, so `git pull` doesn't refuse to overwrite them. The usage entries went with the change request
    (_usage_entries); the report on the protected branch is the one that was signed."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)
    local = os.path.join(ROOT, rel)
    if os.path.isfile(local) and sh(['git', 'ls-files', '--error-unmatch', rel], check=False).returncode != 0:
        os.remove(local)


def cmd_accept(a):
    """Step 7 (conventions: Acceptance): build the milestone's acceptance report from the Plan, the Test design, the
    test results and evidence of pipeline runs on the protected branch, and the review records; with --signoff, record
    the PM's decision and merge the report in an "Accept PLAN-NNN/MS-n" change request. Frozen once signed off."""
    import build_acceptance as ba
    ms = a.milestone
    if ms not in {m['id'] for m in PLAN.get('milestones') or []}:
        report(f'nothing: {ms} is not a milestone of {PLAN_ID}.', ok=False)
    acc_id = f"ACC-{PLAN_ID.split('-')[1]}-{ms}"
    rel = os.path.join('sdlc', 'releases', f'{acc_id}.yaml')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    on_main = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}'], check=False)
    main_doc = yaml.safe_load(on_main.stdout) if on_main.returncode == 0 else None
    if main_doc and (main_doc.get('pm_signoff') or {}).get('decision') == 'accepted':   # rejected: a new round (L-027)
        so = main_doc['pm_signoff']
        report(f"nothing: {acc_id} is accepted ({so.get('by')}, {so.get('at')}) and frozen.",
               nxt='a change after sign-off is a new issue: a fast-lane change or a new Spec version', ok=False)
    plat = platform()
    if not all(hasattr(plat, f) for f in ('run_info', 'download_test_results')):
        report(f'nothing: the platform adapter ({CFG["adapters"]["platform"]}) has no run_info / '
               f'download_test_results, which `accept` needs to read the runs.', ok=False)
    runs, problems, notes = _accept_runs(plat, a.evidence, ms)
    if problems or not runs:
        report(f'accept — {ms}: no report; these runs can\'t be used.', found=problems or ['no runs'],
               nxt=f'wait for a run to finish, or give the runs: `sdlc/run accept {ms} --evidence <run> …`',
               waiting='your decision', ok=False)
    local = os.path.join(ROOT, rel)
    previous = yaml.safe_load(open(local, encoding='utf-8')) if os.path.isfile(local) else main_doc
    if main_doc and (main_doc.get('pm_signoff') or {}).get('decision') == 'rejected' and \
            ((previous or {}).get('round') or 0) <= (main_doc.get('round') or 1):
        previous = main_doc   # the rejected round on the protected branch starts the next one; a later local round is kept
    q = {}
    qp = os.path.join(ROOT, 'tests', 'quarantine.yaml')
    if os.path.isfile(qp):
        q = {x['case']: x for x in yaml.safe_load(open(qp, encoding='utf-8')) or []}
    print('Reading the usage ledger (this takes a while on a long one)…', flush=True)
    usage = ba.usage_to_date(ROOT, PLAN_ID)
    doc = ba.build(PLAN_PATH, ms, merged_tasks(), runs, previous, q, ROOT, usage)
    os.makedirs(os.path.dirname(local), exist_ok=True)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(ba.dump(doc))
    s = doc['summary']
    ev = ' '.join(f"--evidence {r['id']}" for r in runs)
    lines = notes + [f"{r['workflow']}: {r['url']} ({r['commit'][:7]}, {r['conclusion']})" for r in runs]
    lines += [f"stories accepted {s['stories_accepted']}/{s['stories_total']}; cases " +
              ', '.join(f'{k} {v}' for k, v in s['cases'].items())]
    if s['inferred_acs']:
        lines.append(f"inferred ACs, seen working for the first time in the demo: {', '.join(s['inferred_acs'])}")
    lines += [f"{n['id']} ({n['task']}): {n['status']}" for n in s['nfr_checks'] if n['status'] != 'pass']
    lines += [f"issue {i['id']} ({i['about']}): {i['text'][:110]}" for i in doc['issues']][:25]
    if not a.signoff:
        demo = doc['demo']
        report(f"accept — {ms}: {rel} generated (not committed)" +
               (f", round {doc['round']} (round(s) {', '.join(str(r['round']) for r in doc['rounds'])} rejected)" if doc['rounds'] else '') + '.',
               found=lines + ([f"demo: {demo['runbook']}, sections: {'; '.join(demo['sections'])}"] if demo['runbook']
                              else ['no demo runbook (runbooks/acceptance-demo.md next to the Plan)']),
               nxt=(f"read the report and try the demo; classify your own objections in its `issues` (bug | "
                    f"spec_change | new_brief), then `sdlc/run accept {ms} {ev} --signoff --clients web,android,ios "
                    f"[--decision rejected] [--notes \"…\"] [--as NAME] [--minutes M]`"),
               waiting='your review')
    decision = a.decision
    blockers = ba.signoff_problems(doc, decision)
    if blockers:
        report(f'accept — {ms}: not signed off as {decision}.', found=blockers + lines,
               nxt=('a failing case is a bug (fast lane) or a wrong AC (new Spec version): classify it, fix it, then run '
                    f'`sdlc/run accept {ms}` again; or sign off with `--decision rejected`'),
               waiting='your decision', ok=False)
    if not a.clients:
        report(f'nothing: say where you tried the demo: `--clients web,android,ios` (any of them).', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    print('\n'.join(lines))
    if input(f"\nYou tried {doc['demo'].get('runbook') or 'the demo'} ({'; '.join(doc['demo']['sections'])}) on "
             f"{a.clients}? [y/N] ").strip().lower() != 'y':
        report(f'nothing: try the demo first. {acc_id} is not signed off.', ok=False)
    ux = doc.get('ux_review')
    if ux and decision == 'accepted' and input(
            f"The screens ({', '.join(ux['screens'])}) match the approved UX design {ux['ux_design']} "
            f"({'; '.join(m.get('link', '') for m in ux['mockups'])})? [y/N] ").strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off. A screen that doesn\'t match is an issue: add it to `issues` and '
               f'classify it (bug | spec_change | new_brief), or sign off with `--decision rejected`.', ok=False)
    if input(f'Sign off {ms} as {decision}, as {who}? [y/N] ').strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off.', ok=False)
    now = datetime.datetime.now(datetime.timezone.utc)
    doc['pm_signoff'] = {'decision': decision, 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ'),
                         'notes': a.notes or ''}
    doc['demo']['clients'] = [c.strip() for c in a.clients.split(',') if c.strip()]
    if a.minutes:
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject', acc_id,
            '--phase', 'acceptance', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
    text = ba.dump(doc)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(text)
    verb = 'Accept' if decision == 'accepted' else 'Reject'
    title = f'{verb} {PLAN_ID}/{ms} ({acc_id})'
    branch = f"accept/{acc_id}-r{doc['round']}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'accept — {acc_id} (resumed)',
                                  f'sdlc/run accept {ms} {ev} --signoff --clients {a.clients}')
        _accept_local_done(rel)
        report(f"accept — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt='run `git pull`')
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    os.makedirs(os.path.dirname(os.path.join(wt, rel)), exist_ok=True)
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(text)
    ufiles, moved = _usage_entries(wt)
    sh(['git', 'add', rel, *ufiles], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', title, '-m', f'Signed off by {who} with sdlc/run accept.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f"**{who}** signs off **{PLAN_ID}/{ms}** as **{decision}** ({now:%Y-%m-%d}), after trying the "
                     f"demo on {a.clients}.\n\n" + ''.join(f'- {l}\n' for l in lines) +
                     f"\nReport: `{rel}`. Opened by `sdlc/run accept`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'accept — {acc_id}',
                              f'sdlc/run accept {ms} {ev} --signoff --clients {a.clients}')
    _accept_local_done(rel)
    report(f"accept — {PLAN_ID}/{ms} signed off as {decision} by {who} and merged to {BASE} ({sha[:7]}, {cr['url']}), "
           f"with {moved} usage entr{'y' if moved == 1 else 'ies'}.",
           nxt='run `git pull`; then the next milestone, or `sdlc/run status`', waiting='your next command')


# ---------------------------------------------------------------- close (a task that needs no code change)
CLOSE_TITLE_TAIL = ' (no code change)'


def _run_id(ref):
    m = re.search(r'/actions/runs/(\d+)', ref) or re.fullmatch(r'\s*(\d+)\s*', ref)
    return m.group(1) if m else None


def _close_evidence(plat, task, t, base, refs):
    """Check the pipeline runs `refs` for task `t`: each finished, on a commit of the protected branch that contains
    `base`, and every case in the task's `tests` has test results there, all passing.
    Returns (runs, lines, problems)."""
    import shutil
    from check_cases import junit_results
    cases = t.get('tests') or []
    runs, problems, seen = [], [], {c: [] for c in cases}
    for ref in refs:
        rid = _run_id(ref)
        if not rid:
            problems.append(f'{ref}: not a pipeline run link or id'); continue
        info = plat.run_info(rid)
        label = f"run {rid} ({info.get('name')}, {(info.get('head_sha') or '?')[:7]})"
        if info.get('status') != 'completed':
            problems.append(f"{label} is {info.get('status')}: wait for it to finish"); continue
        sha = info.get('head_sha') or ''
        if sh(['git', 'merge-base', '--is-ancestor', sha, f'{REMOTE}/{BASE}'], check=False).returncode != 0:
            problems.append(f'{label}: not a commit of {BASE}'); continue
        if sh(['git', 'merge-base', '--is-ancestor', base, sha], check=False).returncode != 0:
            problems.append(f"{label}: older than {base[:7]}, where {task}'s branch started; it doesn't run what "
                            f"{task} depends on"); continue
        tmp = tempfile.mkdtemp(prefix=f'sdlc-close-{rid}-')
        try:
            note = plat.download_test_results(rid, tmp)
            got = junit_results([tmp])
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
        if note:
            problems.append(f'{label}: could not download its test results ({note})')
        mine = {c: [{'test': n, 'result': r} for n, r in got.get(c, [])] for c in cases}
        for c, v in mine.items():
            seen[c] += [(rid, x['test'], x['result']) for x in v]
        runs.append({'run': info.get('url'), 'workflow': info.get('name'), 'commit': sha,
                     'conclusion': info.get('conclusion'), 'cases': mine})
    lines = [f'{c}: {n} [{r}] (run {rid})' for c in cases for rid, n, r in seen[c]]
    lines += [f"run {r['run']}: {r['workflow']} on {r['commit'][:7]}, concluded {r['conclusion']}" for r in runs]
    for c in cases:
        if not seen[c]:
            problems.append(f'{c}: no test named after it in these runs')
        bad = [f'{n} [{r}] (run {rid})' for rid, n, r in seen[c] if r != 'pass']
        if bad:
            problems.append(f"{c}: not passing: {'; '.join(bad)}")
    if not cases:
        problems.append(f"{task} has no cases in `tests`: nothing a pipeline run can prove; it needs a Plan revision "
                        f"or a human decision, not `close`")
    return runs, lines, problems


def cmd_close(a):
    """S6 + S7 for an agent task that needs no code change: its cases pass in pipeline runs of the protected branch,
    and a human approves. The close record and the usage entries reach the protected branch in one change request
    titled "PLAN-nnn/TASK-n: <title> (no code change)", so the task counts as merged (titles, Plan rule 13) and its
    cases are required from then on (check_cases.py)."""
    t = need_task(a.task)
    st = need_state(a.task, 'S2')
    if st.get('executor') == 'human':
        report(f'nothing: {a.task} is a human task.', ok=False)
    if 'S6' in st['steps']:
        report(f'nothing: {a.task} is already merged or closed.', ok=False)
    plat = platform()
    branch = f'close/{PLAN_ID}-{a.task}'
    cwt = os.path.join(ROOT, '.sdlc', 'worktrees', f'close-{a.task}')
    title = f"{PLAN_ID}/{a.task}: {t['title']}{CLOSE_TITLE_TAIL}"
    rerun = f'sdlc/run close {a.task}'
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', cwt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", None, f'close — {a.task} (resumed)', rerun)
        _close_done(a.task, st, cr, sha, 'resumed: the close change request')
    if not all(hasattr(plat, f) for f in ('run_info', 'download_test_results')):
        report(f'nothing: the platform adapter ({CFG["adapters"]["platform"]}) has no run_info / download_test_results, '
               f'which `close` needs to read the runs.', ok=False)
    if st.get('change_request'):
        report(f"nothing: {a.task} has a change request ({st['change_request']['url']}); it goes through review and "
               f"`sdlc/run merge`.", ok=False)
    wt = st['worktree']
    if not os.path.isdir(wt):
        report(f'nothing: the worktree of {a.task} is gone ({os.path.relpath(wt, ROOT)}).', ok=False)
    if changed_paths(wt):
        report(f"nothing: {st['branch']} has commits; {a.task} goes through `sdlc/run task {a.task}` (pr, review, "
               f"merge).", ok=False)
    status, open_q, _ = _agent_status(st.get('last_agent_output'))
    if open_q:
        report(f"nothing: the agent's last report has open questions ({', '.join(open_q)}); answer them first.", ok=False)
    if not a.evidence:
        report(f'nothing: give the pipeline runs that prove {a.task}: `--evidence <run link or id>`, once per run.',
               ok=False)
    base = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    print(f"Reading {len(a.evidence)} pipeline run(s) for {', '.join(t.get('tests') or []) or a.task}…", flush=True)
    runs, lines, problems = _close_evidence(plat, a.task, t, base, a.evidence)
    ev = ' '.join(f'--evidence {e}' for e in a.evidence)
    if problems:
        report(f'close — {a.task}: not closed; these runs don\'t prove it.', found=problems + lines,
               nxt=f'a failing case: save the failure to a file and `sdlc/run task {a.task} --message <file>`; '
                   f'a run still going or missing: wait for it, then `{rerun} {ev}`', waiting='your decision', ok=False)
    note = [] if status == 'no_change' else [f"the hand-over says {status or 'no status'}, not no_change: check that "
                                              f"its evidence shows nothing needed to change"]
    if not a.approve:
        report(f"close — {a.task}: {', '.join(t.get('tests') or [])} pass in these runs; the branch has no commits.\n"
               f"             Check that every platform the cases run on is in the list (e.g. browser, Android, iOS), "
               f"then approve.", found=note + lines,
               nxt=f'`{rerun} {ev} --approve [--as NAME] [--minutes M]` — merges "{title}" with the close record',
               waiting='your approval')
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    now = datetime.datetime.now(datetime.timezone.utc)
    if a.minutes:   # before the usage entries are copied, so this entry goes with them
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
            f'{PLAN_ID}/{a.task}', '--phase', 'review', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
    sh(['git', 'worktree', 'add', '-B', branch, cwt, f'{REMOTE}/{BASE}'])
    rel = os.path.join('sdlc', 'reviews', PLAN_ID, a.task, 'no-change.yaml')
    os.makedirs(os.path.dirname(os.path.join(cwt, rel)), exist_ok=True)
    record = {'id': f'CLOSE-{a.task}', 'type': 'no_change_close', 'task': f'{PLAN_ID}/{a.task}',
              'date': now.strftime('%Y-%m-%d'), 'plan_version': PLAN.get('version'), 'base': base,
              'agent': {'role': st.get('role'), 'status': status,
                        'report': os.path.basename(st.get('last_agent_output') or '')},
              'definition_of_done': t.get('definition_of_done') or [], 'tests': t.get('tests') or [],
              'evidence': runs,
              'human_decision': {'decision': 'approved', 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ')}}
    with open(os.path.join(cwt, rel), 'w', encoding='utf-8') as f:
        f.write(f"# {PLAN_ID}/{a.task} closed without a code change by `sdlc/run close`: the branch had no commits, and "
                f"the task's cases passed\n# in these pipeline runs of {BASE}. The agent's report stays in the local "
                f"state (.sdlc/tasks/).\n" + yaml.safe_dump(record, sort_keys=False, allow_unicode=True))
    ufiles, moved = _usage_entries(cwt)
    files = [rel] + ufiles
    sh(['git', 'add', *files], cwd=cwt)
    sh(['git', 'commit', '--quiet', '-m', title], cwd=cwt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=cwt)
    body = write_tmp(f"{PLAN_ID}/{a.task} needs no code change: the agent found the behaviour already built, and "
                     f"its cases pass in pipeline runs of `{BASE}`. Approved by {who}; opened by `sdlc/run close`.\n\n" +
                     ''.join(f"- {r['workflow']}: {r['run']} ({r['commit'][:7]}, {r['conclusion']})\n" for r in runs) +
                     '\n' + ''.join(f'- `{l}`\n' for l in lines if not l.startswith('run ')) +
                     '\nFiles:\n' + ''.join(f'- `{f}`\n' for f in files))
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", cwt, f'close — {a.task}', rerun)
    _close_done(a.task, st, cr, sha, f"the close record and {moved} usage entr{'y' if moved == 1 else 'ies'}")


def _close_done(task, st, cr, sha, what):
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run close (no code change)', 'commit': sha}
    if st.get('branch'):
        sh(['git', 'worktree', 'remove', '--force', st['worktree']], check=False)
        sh(['git', 'branch', '-D', st['branch']], check=False)
    _records_done(task, st, cr, sha, what)


# ---------------------------------------------------------------- confirm (a human task is done)
def cmd_confirm(a):
    """S6 + S7 for a human task (executor: human). The human confirms each item of its definition of done and lists
    the findings; a change request titled "PLAN-nnn/TASK-n: <title>" merges the confirm record
    (sdlc/reviews/<plan>/<task>/human.yaml) with the usage entries. The title makes the task count as merged, so the
    tasks that depend on it can start. Before this, a human task counted as done only when a task depending on it had
    merged, so one whose dependents were all human tasks could never be done (PLAN-001/TASK-56 → TASK-57)."""
    t = need_task(a.task)
    if t.get('executor') != 'human':
        report(f'nothing: {a.task} is an agent task; it is merged through `sdlc/run task {a.task}`.', ok=False)
    plat = platform()
    branch = f'confirm/{PLAN_ID}-{a.task}'
    cwt = os.path.join(ROOT, '.sdlc', 'worktrees', f'confirm-{a.task}')
    title = f"{PLAN_ID}/{a.task}: {t['title']}"
    rerun = f'sdlc/run confirm {a.task}'
    st = load_state(a.task)
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', cwt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", None, f'confirm — {a.task} (resumed)', rerun)
        _confirm_done(a.task, st, cr, sha, 'resumed: the confirm change request')
    if st and 'S6' in st['steps'] or a.task in merged_tasks():
        report(f'nothing: {a.task} is already done.', ok=False)
    if not st:
        report(f'nothing: {a.task} has not been started.',
               nxt=f'`sdlc/run start {a.task}` — checks its dependencies and shows its runbook', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    dod = t.get('definition_of_done') or []
    findings = [f.strip() for f in a.finding or [] if f.strip()]
    print(f"Confirming {a.task}: {t['title']} as {who}.")
    print('Answer y to confirm each item of its definition of done; anything else stops.\n')
    for item in dod:
        if input(f'{item}\n  done? [y/N] ').strip().lower() != 'y':
            report(f'nothing: you did not confirm "{item[:80]}". {a.task} stays open.',
                   nxt=f'finish it, then `{rerun}` again (a finding you logged elsewhere: `--finding "FLC-nnn: …"`)',
                   ok=False)
    print('\nFindings:' + (''.join(f'\n  - {f}' for f in findings) if findings else ' none (add them with --finding "…")'))
    if input(f'\nConfirm {a.task} done? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not confirmed. {a.task} stays open.', ok=False)
    now = datetime.datetime.now(datetime.timezone.utc)
    if a.minutes:   # before the usage entries are copied, so this entry goes with them
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
            f'{PLAN_ID}/{a.task}', '--phase', 'implementation', '--who', who, '--activity', 'human_task',
            '--minutes', str(a.minutes)])
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, cwt, f'{REMOTE}/{BASE}'])
    rel = os.path.join('sdlc', 'reviews', PLAN_ID, a.task, 'human.yaml')
    os.makedirs(os.path.dirname(os.path.join(cwt, rel)), exist_ok=True)
    runbook = glob.glob(os.path.join(os.path.dirname(PLAN_PATH), 'runbooks', f'{a.task}.*'))
    record = {'id': f'CONFIRM-{a.task}', 'type': 'human_task_confirm', 'task': f'{PLAN_ID}/{a.task}',
              'date': now.strftime('%Y-%m-%d'), 'plan_version': PLAN.get('version'),
              'runbook': os.path.relpath(runbook[0], ROOT) if runbook else None,
              'definition_of_done': [{'item': i, 'confirmed': True} for i in dod],
              'findings': findings, 'minutes': a.minutes,
              'human_decision': {'decision': 'done', 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ')}}
    with open(os.path.join(cwt, rel), 'w', encoding='utf-8') as f:
        f.write(f"# {PLAN_ID}/{a.task}, a human task, confirmed done by `sdlc/run confirm`: each item of its definition of "
                f"done confirmed by the person who did it.\n" + yaml.safe_dump(record, sort_keys=False, allow_unicode=True))
    ufiles, moved = _usage_entries(cwt)
    files = [rel] + ufiles
    sh(['git', 'add', *files], cwd=cwt)
    sh(['git', 'commit', '--quiet', '-m', title, '-m', f'Human task confirmed by {who} with sdlc/run confirm.'], cwd=cwt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=cwt)
    body = write_tmp(f"**{who}** confirms {PLAN_ID}/{a.task}, a human task, done ({now:%Y-%m-%d}): every item of its "
                     f"definition of done is confirmed.\n\n" + ''.join(f'- [x] {i}\n' for i in dod) +
                     '\n**Findings:**' + (''.join(f'\n- {f}' for f in findings) if findings else ' none') +
                     '\n\nOpened by `sdlc/run confirm`.\n\nFiles:\n' + ''.join(f'- `{f}`\n' for f in files))
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", cwt, f'confirm — {a.task}', rerun)
    _confirm_done(a.task, st, cr, sha, f"the confirm record and {moved} usage entr{'y' if moved == 1 else 'ies'}")


def _confirm_done(task, st, cr, sha, what):
    st = st or {'task': task, 'plan_version': PLAN.get('version'), 'executor': 'human', 'steps': ['S1']}
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run confirm (human task)', 'commit': sha}
    _records_done(task, st, cr, sha, what)


# ---------------------------------------------------------------- approve (human gate for artifacts)
ART_DIR = os.path.dirname(PLAN_PATH)


def _artifact_file(aid, root=None):
    """The artifact's file in `root` (default: this checkout): the Plan's folder first, then any feature folder under
    sdlc/artifacts/ (a Brief of another feature, e.g. sdlc/artifacts/visual-refresh/BRF-003.md); `CON` is the product
    constitution, sdlc/constitution.md (L-022)."""
    root = root or ROOT
    if aid == 'CON':
        p = os.path.join(root, 'sdlc', 'constitution.md')
        return p if os.path.isfile(p) else None
    for ext in ('.md', '.yaml'):
        p = os.path.join(root, os.path.relpath(ART_DIR, ROOT), aid + ext)
        if os.path.isfile(p):
            return p
    hits = sorted(p for ext in ('.md', '.yaml')
                  for p in glob.glob(os.path.join(root, 'sdlc', 'artifacts', '**', aid + ext), recursive=True))
    return hits[0] if len(hits) == 1 else None


def _artifact_meta(path):
    text = open(path, encoding='utf-8').read()
    if path.endswith('.md'):
        m = re.match(r'---\n(.*?)\n---\n', text, re.S)
        return (yaml.safe_load(m.group(1)) if m else {}), text
    return yaml.safe_load(text), text


def _open_questions(meta, text, path):
    if path.endswith('.yaml'):
        return [q.get('id') for q in meta.get('open_questions') or [] if str(q.get('status', '')).strip() == 'open']
    return re.findall(r'^\|\s*<a id="(q-\d+)"></a>Q-\d+\s*\|.*\|\s*open\s*\|', text, re.M)


def _approval_problems(meta, text, path, root):
    """Why an artifact can't be approved yet: open questions, parents not approved (read from `root`'s copy), failing
    sdlc validators (run in `root`, a checkout or worktree). [] when it can be."""
    problems = []
    oq = _open_questions(meta, text, path)
    if oq:
        problems.append(f"open questions: {', '.join(oq)}")
    for par in meta.get('parents') or []:
        pp = _artifact_file(par['id'], root)
        if not pp:
            continue
        pm, _ = _artifact_meta(pp)
        if pm.get('version') != par['version'] or pm.get('status') != 'approved':
            problems.append(f"parent {par['id']} v{par['version']} is not approved "
                            f"(it is v{pm.get('version')}, {pm.get('status')}): approve it first")
    v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=root, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::')][-6:]
        problems.append('the sdlc validators fail (.github/scripts/sdlc-validate.sh):\n               ' +
                        '\n               '.join(tail))
    return problems


def _approved_text(aid, rel, meta, text, who, today, parts=None):
    """The human gate, interactive: asks the approver to confirm each approval-checklist item and the approval, then
    returns the artifact's text with the approval written in (status, approver, date; `parts` for a two-part
    approval such as a Test design). Stops the command if anything isn't confirmed."""
    version, status = meta.get('version'), meta.get('status')
    print(f"Approving {aid} v{version} ({rel}) as {who}." + (f" Part(s): {', '.join(parts)}." if parts else ''))
    print('Read it first. Every checklist item must be true; answer y to tick it, anything else stops.\n')
    new = text
    for n_item, line in enumerate(re.findall(r'^- \[ \] .*$', text, re.M), 1):
        ans = _ask(f'{line[6:]}\n  ticked? [y/N] ', n_item).strip().lower()
        if ans != 'y':
            report(f'nothing: you did not confirm "{line[6:][:80]}". {aid} stays {status}.', ok=False)
        new = new.replace(line, '- [x] ' + line[6:], 1)
    if _ask(f'\nApprove {aid} v{version} now? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not approved. {aid} stays {status}.', ok=False)
    if parts:
        for part in parts:
            new, n = re.subn(rf'^(\s*{part}:\s*)\{{\s*by:\s*null,\s*at:\s*null\s*\}}',
                             rf'\g<1>{{ by: "{who}", at: {today} }}', new, count=1, flags=re.M)
            if not n:
                report(f'nothing: could not find the approvals.{part} field in {rel}.', ok=False)
        approvals = yaml.safe_load(new)['approvals']
        if all((v or {}).get('by') for v in approvals.values()):
            new = re.sub(r'^status:\s*\S+', 'status: approved', new, count=1, flags=re.M)
    else:
        new = re.sub(r'^status:\s*\S+', 'status: approved', new, count=1, flags=re.M)
        new = re.sub(r'^approved_by:.*$', f'approved_by: "{who}"', new, count=1, flags=re.M)
        new = re.sub(r'^approved_at:.*$', f'approved_at: {today}', new, count=1, flags=re.M)
    return new


def cmd_approve(a):
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    version, status = meta.get('version'), meta.get('status')
    plat = platform()
    prefix = f"approve/{a.artifact}-v{version}"
    cr = next((c for c in plat.list_change_requests() if c['branch'] == prefix or c['branch'].startswith(prefix + '-')), None)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', os.path.join(ROOT, '.sdlc', 'worktrees', cr['branch'].replace('/', '-'))],
           check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'approve — {a.artifact} (resumed)',
                                  f'sdlc/run approve {a.artifact}')
        report(f"approve — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).",
               nxt='run `git pull`; then approve the next artifact, or `sdlc/run status`', waiting='your next command')
    two_part = isinstance(meta.get('approvals'), dict)
    if status == 'approved' and not two_part:
        report(f'nothing: {a.artifact} v{version} is already approved.', ok=False)
    if two_part:
        parts = [a.part] if a.part else [k for k, v in meta['approvals'].items() if not (v or {}).get('by')]
        if not parts:
            report(f'nothing: every part of {a.artifact} v{version} is already approved.', ok=False)
    if a.agent and not ai_gate_allowed(a.artifact):
        kind = a.artifact.split('-')[0]
        report(f'nothing: {a.artifact} has a human gate: ' +
               (f'{kind} gates are always human' if kind not in AI_GATE_TYPES else
                f'{kind} is in autonomy.human_gates' if kind in (AUTO.get('human_gates') or []) else
                f'the autonomous run mode is not on for its Brief (sdlc/run.yaml → autonomy)') + '.',
               nxt=f'`sdlc/run approve {a.artifact} --as "Name (role)"`', ok=False)
    problems = _approval_problems(meta, text, path, ROOT)
    if problems:
        report(f'nothing: {a.artifact} v{version} can\'t be approved yet.', found=problems, ok=False)

    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    today = datetime.date.today().isoformat()
    if not a.agent:
        new = _approved_text(a.artifact, rel, meta, text, who, today, parts if two_part else None)

    what = f"{a.artifact} v{version}" + (f" ({', '.join(parts)})" if two_part else '')
    branch = f"approve/{a.artifact}-v{version}" + (f"-{'-'.join(parts)}" if two_part else '')
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    target = os.path.join(wt, rel)
    if open(target, encoding='utf-8').read() != text:
        sh(['git', 'worktree', 'remove', '--force', wt])
        report(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy. Run `git pull` and try again.', ok=False)
    extra = []
    if a.agent:   # the AI gate (orchestrator card: Autonomous mode): the gate-review agent judges the copy on BASE
        try:
            new, extra, who = _gate_approve(a.artifact, rel, wt, meta, text, today, parts if two_part else None)
            extra += _usage_entries(wt)[0]   # the gate run's usage goes with its approval (L-018)
        except SystemExit:
            sh(['git', 'worktree', 'remove', '--force', wt], check=False)
            sh(['git', 'branch', '-D', branch], check=False)
            raise
    with open(target, 'w', encoding='utf-8') as f:
        f.write(new)
    if a.artifact.startswith('UXD-') and meta.get('theme'):   # UX design rule 6: the theme is approved with it (L-038)
        trel = os.path.join(os.path.dirname(rel), str(meta['theme']))
        tpath = os.path.join(wt, trel)
        if not os.path.isfile(tpath):
            sh(['git', 'worktree', 'remove', '--force', wt], check=False)
            report(f"nothing: {a.artifact}'s theme file {trel} is not on {BASE}.", ok=False)
        tt = open(tpath, encoding='utf-8').read()
        tt = re.sub(r'^status:[^\n]*$', 'status: approved', tt, count=1, flags=re.M)
        tt = re.sub(r'^approved_by:[^\n]*$', f'approved_by: "{who}"', tt, count=1, flags=re.M)
        with open(tpath, 'w', encoding='utf-8') as f:
            f.write(tt)
        extra.append(trel)
    sh(['git', 'add', rel, *extra], cwd=wt)
    view = target[:-len('.yaml')] + '.view.md' if target.endswith('.yaml') else None
    if view and os.path.isfile(view):   # a plan's readable view shows its status: regenerate it
        sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'render_plan.py'), target], cwd=wt)
        sh(['git', 'add', os.path.relpath(view, wt)], cwd=wt)
    how = 'sdlc/run approve --agent (AI gate, autonomous run mode)' if a.agent else 'sdlc/run approve'
    sh(['git', 'commit', '--quiet', '-m', f'Approve {what}', '-m', f'Approved by {who} on {today} with {how}.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp((f"**{who}** approves **{what}** ({today}) in the autonomous run mode: the gate-review agent's record "
                      f"is `{extra[0]}`, and the approval is listed in the Brief's digest for the human to confirm or "
                      f"overturn (`sdlc/run digest`).\n\n" if a.agent else
                      f"**{who}** approves **{what}** ({today}), with every approval-checklist item confirmed.\n\n") +
                     f"Opened by `sdlc/run approve`.\n")
    cr = plat.open_change_request(branch, BASE, f'Approve {what}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Approve {what} (#{cr['number']})", wt, f'approve — {what}',
                              f'sdlc/run approve {a.artifact}' + (' --agent' if a.agent else ''))
    if a.agent:
        _reset_usage()
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f"approve — {what} is approved by {who} and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           nxt='run `git pull`; then approve the next artifact, or `sdlc/run status`',
           waiting='your next command')


# ---------------------------------------------------------------- done (fast-lane records)
def cmd_done(a):
    """Mark an approved fast-lane record done once its code is on the protected branch: finds the merged change request(s)
    of its task (titles "FLC-nnn/TASK-1: …", or --cr N), asks you to confirm its definition of done, writes
    `status: done` with the merge reference, and merges a "Mark … done" change request. Tasks waiting on the questions in
    its `resolves_questions` can then go on (see _outside_blockers)."""
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    task = meta.get('task') if isinstance(meta.get('task'), dict) else None
    if not task:
        report(f'nothing: {a.artifact} is not a fast-lane record (it has no `task`). Other artifacts are approved, never done.',
               ok=False)
    plat = platform()
    branch = f'done/{a.artifact}-v{meta.get("version", 1)}'
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))],
           check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'done — {a.artifact} (resumed)',
                                  f'sdlc/run done {a.artifact}')
        _reset_usage()
        report(f"done — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).",
               nxt=_done_next(meta), waiting='your next command')
    status = meta.get('status')
    if status == 'done':
        report(f'nothing: {a.artifact} is already done.', ok=False)
    if status != 'approved':
        report(f'nothing: {a.artifact} is {status}, not approved: run `sdlc/run approve {a.artifact}` first, '
               f'then merge its code.', ok=False)

    task_id = task.get('id') or f'{a.artifact}/TASK-1'
    if a.cr:
        c = plat.get_change_request(int(str(a.cr).lstrip('#')))
        if not c['merged']:
            report(f"nothing: #{c['number']} ({c['url']}) is not merged yet: merge it first.", ok=False)
        merged = [c]
    else:
        prefix = f'{task_id}:'
        merged = [c for c in plat.list_merged_change_requests() if c['title'].startswith(prefix)]
        if not merged:
            still_open = [c for c in plat.list_change_requests() if c['title'].startswith(prefix)]
            report(f'nothing: no merged change request titled "{prefix} …" for {a.artifact}.',
                   found=[f"open, not merged yet: #{c['number']} {c['url']}" for c in still_open] or
                         ['none is open either (or it was merged long ago, or titled differently)'],
                   nxt=(f"merge #{still_open[0]['number']}, then `sdlc/run done {a.artifact}` again" if still_open else
                        f'`sdlc/run done {a.artifact} --cr N` with the number of the change request that holds its code'),
                   ok=False)
        merged.sort(key=lambda c: c['number'])
    refs = ', '.join(f"#{c['number']} merged ({(c.get('merge_sha') or c['sha'])[:7]})" for c in merged)

    print(f"Marking {a.artifact} v{meta.get('version', 1)} done ({rel}): {refs}.")
    print('Its definition of done. Items that can only follow this step (closing its questions on the waiting tasks, runs\n'
          'after those tasks merge) are checked later; every other item must be true now (anything but y stops).\n')
    for item in task.get('definition_of_done') or []:
        print(f'  - {item}')
    brief = _flc_brief(meta) if getattr(a, 'agent', False) else None
    if getattr(a, 'agent', False) and not brief:
        report(f'nothing: --agent needs the autonomous run mode for the Brief of the task {a.artifact} answers.', ok=False)
    if brief:
        print('Autonomous run mode: marked done without a human confirming it; the digest lists it for you.')
    elif input(f'\nIs every item that can be checked now true, and is {a.artifact} done? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not marked done. {a.artifact} stays {status}.',
               nxt='finish what is missing (a follow-up goes in a new record), then run this again', ok=False)

    today = datetime.date.today().isoformat()
    note = f'done {today}: {refs}'
    def mark(m):   # keeps the comment and its column: "status: done   # … — approved D; done D: #N merged (sha)"
        line = m.group(0)
        if '#' not in line:
            return f'status: done               # {note}'
        head, comment = line.split('#', 1)
        comment = comment.rstrip()
        return 'status: done'.ljust(max(len(head), len('status: done '))) + '#' + comment + \
            ('; ' if '—' in comment else ' — ') + note
    new, n = re.subn(r'^status:[^\n]*$', mark, text, count=1, flags=re.M)
    if not n:
        report(f'nothing: could not find the status field in {rel}.', ok=False)

    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    target = os.path.join(wt, rel)
    if open(target, encoding='utf-8').read() != text:
        sh(['git', 'worktree', 'remove', '--force', wt])
        report(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy. Run `git pull` and try again.', ok=False)
    with open(target, 'w', encoding='utf-8') as f:
        f.write(new)
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    # The usage entries the protected branch doesn't have go with it: this change request runs the validators only, so they
    # cost no build (L-018). Fast-lane runs are logged here, not in `sdlc/run flc FLC-nnn --approve`.
    ufiles, moved = _usage_entries(wt)
    if brief:
        dig = _digest_add(wt, brief, [{'kind': 'flc_done', 'subject': a.artifact, 'link': refs,
                                       'text': 'marked done by the autonomous run; nobody confirmed its definition of done: '
                                               + '; '.join(str(d) for d in task.get('definition_of_done') or [])}])
        ufiles.append(dig)
        who = 'the autonomous run (sdlc/run done --agent)'
    sh(['git', 'add', rel, *ufiles], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Mark {a.artifact} done', '-m', f'{refs}. Confirmed by {who} on {today} with '
        f'sdlc/run done.' + (f' Usage entries: {moved}.' if moved else '')], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    qs = meta.get('resolves_questions') or []
    body = write_tmp(f"**{who}** marks **{a.artifact}** done ({today}): its code is on `{BASE}` ({refs}), and every item "
                     f"of its definition of done is confirmed.\n\n" +
                     (f"Resolves: {', '.join(f'`{q}`' for q in qs)}.\n\n" if qs else '') +
                     "Opened by `sdlc/run done`.\n")
    cr = plat.open_change_request(branch, BASE, f'Mark {a.artifact} done', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Mark {a.artifact} done (#{cr['number']})", wt, f'done — {a.artifact}',
                              f'sdlc/run done {a.artifact}')
    _reset_usage()
    report(f"done — {a.artifact} is done and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           nxt=_done_next(meta), waiting='your next command')


def _reset_usage():
    """The usage entries now live on the protected branch: drop the local copies so `git pull` brings them back cleanly."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)


def _done_next(meta):
    """What to run after a fast-lane record is done: record the resolved questions on the tasks that wait on them."""
    by_task = {}
    for ref in meta.get('resolves_questions') or []:
        q = str(ref).split('/')[-1]
        m = re.match(r'Q-(TASK-\d+)-\d+$', q)
        if m:
            by_task.setdefault(m.group(1), []).append(q)
    if not by_task:
        return 'run `git pull`; then `sdlc/run status`'
    cmds = [f'sdlc/run task {t} ' + ' '.join(f'--answer "{q}: resolved by {meta.get("id")}"' for q in qs)
            for t, qs in by_task.items()]
    return 'run `git pull`; then, for the waiting task(s):\n' + '\n'.join(f'               {c}' for c in cmds)


# ---------------------------------------------------------------- rerun (runner problems)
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


def cmd_rerun(a):
    plat = platform()
    st = None
    if re.fullmatch(r'#?\d+', a.target):
        number = int(a.target.lstrip('#'))
    else:
        need_task(a.target)
        st = load_state(a.target)
        if not st or not st.get('change_request'):
            report(f'nothing: {a.target} has no change request yet.', ok=False)
        number = st['change_request']['number']
    n = plat.rerun_failed_jobs(number)
    if not n:
        report(f'nothing: no failed or cancelled jobs on change request #{number}.', ok=False)
    print(f're-running the failed jobs of {n} workflow run(s) on #{number} — waiting for the pipeline…', flush=True)
    import time; time.sleep(20)   # let GitHub queue the new attempts before polling
    passed, checks = _wait_pipeline(plat, number, a.target)
    if st is not None:
        cr = plat.get_change_request(number)
        st['pipeline'] = {'passed': passed, 'sha': cr['sha'],
                          'checks': [{'name': c, 'result': r, 'link': l} for c, r, l in checks]}
        if passed and st['steps'][-1] == 'S3-failed':
            st['steps'].append('S3'); st['last_failure'] = None
        save_state(a.target, st)
    nxt = (f'sdlc/run review {a.target}' if st is not None and passed else
           f'sdlc/run fix {a.target}' if st is not None else
           'run the command that opened it again (approve / records): it resumes and merges' if passed else None)
    report(f"rerun — #{number}: pipeline {'PASSED' if passed else 'FAILED again'}:\n" +
           '\n'.join(f'               {r:8} {c}' for c, r, _ in checks),
           nxt=nxt, waiting='your go' if passed else 'your decision', ok=passed)


# ---------------------------------------------------------------- task: the whole task in one command
PICKS = """No human is available to answer open questions right now. For every open question you raised:
- If a standing answer matches it (`sdlc/agents/_shared.md` §2a, or §8 of `sdlc/constitution.md`), apply it and record
  it as `status: answered`, `blocking: no`, `answer: "SA-n: …"`, under "Decided by standing answer (to confirm)".
- Otherwise, if it can be decided within your task (its allowed paths, its description, the approved artifacts), choose the
  option you recommend, apply it, and record it in the change request description under "Decided by the agent
  (to confirm)": the question, the options, your pick and why.
- If it can't be decided without changing an approved artifact (Spec, Design, Test design, Plan), without money,
  an account or a platform setting, or without guessing what the human wants, keep it open and mark it
  `blocking: yes`.
Then continue the task as far as you can. Commit on the same branch, don't push. End with your hand-over report;
list any question that is still open with `status: open` and `blocking: yes` or `blocking: no`."""


PICKS_AUTO = PICKS.replace('No human is available to answer open questions right now.',
                           'This task runs in the autonomous run mode: no human answers questions while it runs, and every '
                           'decision you record goes to a digest the human confirms later. Decide as much as you can.') + \
    """

Keep a question open and `blocking: yes` only when deciding it would change the approved Brief, Spec or UX design, or
needs money, an account, a secret or a platform setting, or a new version of the Design, the Test design or the Plan
(mark that one `changes_artifact: [...]` as usual, with the option you recommend first).

Never "decide" to make a failing check pass by changing what it checks against: sdlc/scope.yaml (what is support code,
what is protected), sdlc/tools, the pipeline's checks, or a test's assertions. A check that blocks work the task asks for
is a blocking question for the human, with the check's output quoted."""


QID = r'Q-[A-Z]*-?\d+(?:-\d+)?'


def _says_closed(line):
    """True when a line states that its question is answered or resolved (a status), not that it waits for that."""
    if re.search(r'status:\s*open', line, re.I) or \
            re.search(r'\b(until|once|when|if|after|before|waits?|wait for|needs?)\b[^.;]*\b(answered|resolved)\b', line, re.I):
        return False
    return bool(re.search(r'status:\s*(answered|resolved|closed)|\((answered|resolved)\b|'
                          r'\b(answered|resolved|closed)\s*(\.|:|\(|,|by\b|with\b|in\b|—)', line, re.I))


def _open_question_ids(text):
    """Open questions in an agent report. Agents list them in up to three forms, not always all: the hand-over's
    `open_questions: [Q-…]`, entries `- id: Q-…` with `status: open`, and an "Open questions" section of the change
    request description. A question is open unless a line says it is answered, resolved or closed. `status: open` alone
    missed questions written as "(blocking: no; …)" (PLAN-001/TASK-21), and the whole report's text matched old ones."""
    ids, closed = set(), set()
    blocks = [b for b in re.findall(r'```ya?ml\n(.*?)\n```', text, re.S) if 'handover:' in b]
    if blocks:
        m = re.search(r'^\s*open_questions:\s*\[([^\]]*)\]', blocks[-1], re.M)
        if m:
            ids |= set(re.findall(QID, m.group(1)))
    desc = re.findall(r'<!-- description -->(.*?)<!-- /description -->', text, re.S)
    body = desc[-1] if desc else text
    sec = re.search(r'^(?:#+\s*|\*\*)Open questions\b.*?$(.*?)(?=^#+\s|^\*\*[A-Z][^\n]*\*\*\s*$|\Z)', body, re.M | re.S)
    if sec:
        for line in sec.group(1).splitlines():
            m = re.match(r'\s*[-*]\s*(?:id:\s*)?\**(' + QID + r')', line)
            if m:
                ids.add(m.group(1))
    by_status = {}   # the entry's own `status:` decides, over prose lines that mention the id (latest entry counts)
    for m in re.finditer(r'id:\s*(' + QID + r')(.*?)(?=\n\s*-?\s*id:|\Z)', body, re.S):
        s = re.search(r'status:\s*(\w+)', m.group(2).split('```')[0])   # this entry only, not the hand-over below it
        if s:
            by_status[m.group(1)] = s.group(1).lower()
    # "- **Q-…**" bullets carry their status on a line of their own ("  - status: answered"), so neither the entry form
    # above nor a prose line closed them: TASK-41's answered Q-TASK-41-1 and Q-TASK-41-4 read as open.
    for qid, entry in _question_entries(body).items():
        s = re.search(r'^[ \t]*(?:-[ \t]*)?status:[ \t]*(\w+)', entry, re.M)
        if s:
            by_status.setdefault(qid, s.group(1).lower())
    for line in text.splitlines():
        if _says_closed(line):
            closed |= set(re.findall(QID, line))
    # A prose line can fail _says_closed when the question's own title has a "wait for" in it ("TC-1.5.1 didn't wait for
    # the verification): resolved by FLC-007", PLAN-001/TASK-29), so a resolved entry closes it too.
    ids |= {q for q, s in by_status.items() if s == 'open'}
    closed |= {q for q, s in by_status.items() if s in ('answered', 'resolved', 'closed')}
    return ids - closed


def _review_findings(record_text):
    """The findings of a review record (the last YAML block with `type: review`), as dicts; [] if it can't be read."""
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', record_text or '', re.S)):
        if re.search(r'^type:\s*review\b', b, re.M):
            try:
                doc = yaml.safe_load(b) or {}
            except yaml.YAMLError:
                break
            return [f for f in (doc.get('ai_review') or {}).get('findings') or [] if isinstance(f, dict)]
    return []


def _question_text(qid, texts, width=220):
    """The question asked under `qid`, shortened to `width` characters. Tried in order, each over all texts (newest
    first): an entry `- id: Q-…` with a `question:` field (plus its `needs_change_in`); an "Open questions" entry
    "**Q-…** (blocking: …; status: …)" with the question on the next indented line; a sentence that introduces the question
    ("**Q-…: where should …?**"). Lines that hold an `--answer` or an `sdlc/run` command are skipped: an agent that suggests
    `sdlc/run fix … --answer "Q-…: a"` doesn't ask anything (PLAN-001/TASK-39 showed `a" --answer "Q-…: a` as the question).
    None if no text states it."""
    def clean(t):
        t = re.sub(r'\s+', ' ', t.replace('**', '')).strip().strip('`"\'').strip()
        t = re.sub(r'^(?:[-*]\s*)?(?:question\s*:\s*)?', '', t, flags=re.I)   # "- Question: …" in some reports
        t = t[:1].upper() + t[1:]
        return t if len(t) <= width else t[:width - 1].rstrip() + '…'

    def in_command(text, m):
        line = text[text.rfind('\n', 0, m.start()) + 1:(text.find('\n', m.end()) + 1 or len(text) + 1) - 1]
        return '--answer' in line or bool(re.match(r'\s*[`$>]*\s*sdlc/run\b', line))
    q_at = re.escape(qid) + r'(?!\d)'
    for text in texts:
        for m in re.finditer(r'id:\s*' + q_at + r'(.*?)(?=\n\s*-\s*id:|\n```|\Z)', text or '', re.S):
            q = re.search(r'^\s*question:\s*(.+)$', m.group(1), re.M)
            if q:
                n = re.search(r'^\s*needs_change_in:\s*\[([^\]]*)\]', m.group(1), re.M)
                return clean(q.group(1)) + (f' · needs a change in {n.group(1).strip()}' if n and n.group(1).strip() else '')
    for text in texts:
        for m in re.finditer(q_at + r'\**[ \t]*\([^)\n]*\b(?:status|blocking):[^)\n]*\)[ \t]*\n[ \t]+(\S.*)', text or ''):
            if not in_command(text, m):
                return clean(m.group(1))
    for text in texts:
        for m in re.finditer(q_at, text or ''):
            if in_command(text, m):
                continue
            q = re.match(r'\**[ \t]*(?:\([^)\n]*\))?[^:\n]{0,40}?:[ \t]*(\S.*)', text[m.end():m.end() + 600])
            if q:
                return clean(q.group(1))
    return None


def _waited_questions(task, record_text):
    """[(question id, [finding ids], question text or None)] for the questions a `waiting` review waits on, in the
    order of the findings. The text comes from the task's agent reports (newest first), then from the review itself."""
    order, by_q, about = [], {}, {}
    for f in _review_findings(record_text):
        w = f.get('waits_on')
        for q in ([w] if isinstance(w, str) else w or []):
            for qid in re.findall(QID, str(q)):
                if qid not in by_q:
                    order.append(qid)
                    by_q[qid] = []
                by_q[qid].append(f"{f.get('id', '?')}" + (f" ({f['severity']})" if f.get('severity') else ''))
                about.setdefault(qid, f.get('text') or f.get('about'))
    if not order:   # a record without readable findings: fall back to the ids named after `waits_on:`
        for qid in re.findall(r'waits_on:\s*\[?\s*(' + QID + ')', record_text or ''):
            if qid not in by_q:
                order.append(qid)
                by_q[qid] = []
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: -int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    texts = [open(f, encoding='utf-8').read() for f in outs + ([first] if os.path.isfile(first) else [])] + [record_text or '']
    out = []
    for q in order:
        t = _question_text(q, texts)
        if not t and about.get(q):
            t = 'finding: ' + re.sub(r'\s+', ' ', str(about[q])).strip()
            t = t if len(t) <= 220 else t[:219].rstrip() + '…'
        out.append((q, by_q[q], t))
    return out


ART_ID = r'\b(?:PLAN|SPEC|DES|TST|BRF|FLC)-\d{3}\b'


def _waited_artifacts(record_text):
    """[(artifact id, [finding ids], suggestion or text)] for findings whose `waits_on` names an artifact (a new
    approved version of it) rather than a question, in the order of the findings."""
    order, by_a, what = [], {}, {}
    for f in _review_findings(record_text):
        w = f.get('waits_on')
        for x in ([w] if isinstance(w, str) else w or []):
            if re.search(QID, str(x)):
                continue
            for art in re.findall(ART_ID, str(x)):
                if art not in by_a:
                    order.append(art)
                    by_a[art] = []
                by_a[art].append(f"{f.get('id', '?')}" + (f" ({f['severity']})" if f.get('severity') else ''))
                what.setdefault(art, f.get('suggestion') or f.get('text') or f.get('about'))
    out = []
    for art in order:
        t = re.sub(r'\s+', ' ', str(what.get(art) or '')).strip()
        out.append((art, by_a[art], (t if len(t) <= 260 else t[:259].rstrip() + '…') or None))
    return out


def _artifact_versions():
    """{artifact id: version} of the artifacts in the Plan's folder, as they are now (what a review round saw)."""
    out = {}
    for f in sorted(glob.glob(os.path.join(os.path.dirname(PLAN_PATH), '*.md')) +
                    glob.glob(os.path.join(os.path.dirname(PLAN_PATH), '*.yaml'))):
        if f.endswith('.view.md'):
            continue
        try:
            meta, _ = _artifact_meta(f)
        except Exception:
            continue
        if isinstance(meta, dict) and meta.get('id') and meta.get('version') is not None:
            out[str(meta['id'])] = meta['version']
    return out


def _artifact_now(aid):
    """(version, status) of an artifact as it is on this checkout, or (None, None)."""
    if aid == PLAN_ID:
        return PLAN.get('version'), PLAN.get('status')
    path = _artifact_file(aid)
    if not path:
        return None, None
    meta, _ = _artifact_meta(path)
    return (meta or {}).get('version'), (meta or {}).get('status')


def _round_artifact_version(rnd, aid):
    """The version of `aid` a review round saw: recorded since rounds keep `artifact_versions`, else read from the review
    record ("DES-001 v14"); for the Plan, as _round_plan_version reads it."""
    if (rnd.get('artifact_versions') or {}).get(aid) is not None:
        return int(rnd['artifact_versions'][aid])
    if aid == PLAN_ID:
        return _round_plan_version(rnd)
    text = open(rnd['file'], encoding='utf-8').read() if rnd.get('file') and os.path.isfile(rnd['file']) else ''
    m = re.search(re.escape(aid) + r'\s+v(\d+)\b', text)
    return int(m.group(1)) if m else None


def _round_plan_version(rnd):
    """The Plan version a review round saw: recorded since this change, else read from the review record."""
    if rnd.get('plan_version'):
        return int(rnd['plan_version'])
    text = open(rnd['file'], encoding='utf-8').read() if rnd.get('file') and os.path.isfile(rnd['file']) else ''
    m = re.search(re.escape(PLAN_ID) + r'(?:\.yaml)?\s+(?:on main is |is )?v(?:ersion\s+)?(\d+)', text) or \
        re.search(r'version\s+(\d+)', text)
    return int(m.group(1)) if m else None


def _newer_version(art):
    """What a review waits on when it needs another version of `art`. For the Plan, names the current version, so it
    doesn't read as if that version were the one waited for ("a new approved version of PLAN-001 (now v23, approved)")."""
    if art == PLAN_ID and PLAN.get('version') is not None:
        return (f'an approved {art} version newer than v{PLAN.get("version")} '
                f'(v{PLAN.get("version")} is the current one, {PLAN.get("status")}, and doesn\'t do this yet)')
    return f'a new approved version of {art}'


def _waiting_report(task, record_path):
    """(found lines, next step, waiting for) for a review that ended `waiting`: names each question it waits on, the
    findings it blocks and the question itself, and gives the `fix` command with one --answer per question."""
    text = open(record_path, encoding='utf-8').read() if record_path and os.path.isfile(record_path) else ''
    qs = _waited_questions(task, text)
    arts = _waited_artifacts(text)
    pad = ' ' * 13
    art_lines, art_steps = [], []
    for art, fs, t in arts:
        art_lines.append(f'the review waits on {_newer_version(art)}' +
                         (f' — blocks {", ".join(fs)}' if fs else '') +
                         (f'\n{pad}    it needs: {t}' if t else ''))
        art_steps.append(f'get a new {art} version that does this approved (`sdlc/run approve {art}`) and onto {BASE}; '
                         f'then pull {BASE} and run `sdlc/run task {task}`: it sees the newer version and reviews again')
    if arts and not qs:
        found = art_lines + [f'review record: {os.path.relpath(record_path, ROOT)}']
        nxt = ('\n' + pad).join(art_steps) + f'\n{pad}No answer is needed. This round does not count toward the 3.'
        return found, nxt, ', '.join(_newer_version(a_) for a_, _, _ in arts)
    if not qs:
        return ([f'review record: {os.path.relpath(record_path or "", ROOT)}'],
                f'answer the questions the review waits on (its findings with `waits_on`): `sdlc/run task {task} '
                f'--answer "Q-…: …"` (it sends the answers, then goes on). This round does not count toward the 3.',
                'your answers')
    pad = ' ' * 13
    # a question already answered (by the human, in the agent's words) waits on the change its answer needs, not on you
    answered = {q for q, _, t in qs if t and re.search(r'(?<!not )\banswered\b', t, re.I)}
    head = f'the review waits on {len(qs)} question{"s" if len(qs) > 1 else ""}:'
    for q, fs, t in qs:
        head += (f'\n{pad}  {q}' + (f' — blocks {", ".join(fs)}' if fs else '') +
                 (' — already answered, waits on the change' if q in answered else '') +
                 f'\n{pad}    {t or "(text not found: see the review record and the agent report)"}')
    found = [head] + art_lines + [f'review record: {os.path.relpath(record_path, ROOT)}']
    ask = [q for q, _, _ in qs if q not in answered]
    steps = []
    if ask:
        steps.append('answer:\n' + pad + '  ' + f'sdlc/run task {task} ' + ' '.join(f'--answer "{q}: …"' for q in ask))
    if answered:
        steps.append('make the change ' + ', '.join(sorted(answered)) + ' needs (a fast-lane change with '
                     '`resolves_questions`, or a new artifact version), then record it with `sdlc/run task '
                     f'{task} --answer "<question>: resolved by …"`')
    steps += art_steps
    nxt = ('\n' + pad + '(one command: put every --answer in it)\n' + pad).join(steps) if len(steps) > 1 else steps[0]
    nxt += f'\n{pad}It sends the answers to the agent, then goes on: pr, review, merge. This round does not count toward the 3.'
    waiting = ', '.join(x for x in (('your answers to ' + ', '.join(ask)) if ask else '',
                                    ('the change for ' + ', '.join(sorted(answered))) if answered else '',
                                    ', '.join(_newer_version(a_) for a_, _, _ in arts)) if x)
    return found, nxt, waiting


def _agent_status(path):
    """(handover status, open question ids (sorted; empty when none), blocking question?) from an agent's last report."""
    text = open(path, encoding='utf-8').read() if path and os.path.isfile(path) else ''
    m = re.findall(r'^\s*status:\s*(done|partial|blocked|no_change)\b', text, re.M)
    return (m[-1] if m else None, sorted(_open_question_ids(text)),
            bool(re.search(r'blocking:\s*yes', text, re.I)))


def _outside_blockers(task):
    """Open, blocking questions of a task whose only fix lies in another component's paths, and that no finished
    fast-lane change (FLC) resolves yet. Another agent round can't fix those: the task's agent may only touch its own
    components' paths, so sending it back just spends a run on the same refusal.
    A question names the components it needs with `needs_change_in: [COMP-n]` (_shared.md §2); older reports put
    the component in the heading above the block ("**Open question for COMP-n**"). The latest block per id counts.
    An FLC resolves it when its `resolves_questions` lists `PLAN-NNN/Q-…` and its status is `done`.
    Returns [(question id, [components], FLC id or None, FLC status or None)]."""
    own = set(TASKS.get(task, {}).get('components') or [])
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    latest = {}
    for f in outs:
        text = open(f, encoding='utf-8').read()
        for m in re.finditer(r'(?:\*\*Open question for (COMP-\d+)\*\*\s*\n)?```ya?ml\n(.*?)\n```', text, re.S):
            try:
                data = yaml.safe_load(m.group(2))
            except yaml.YAMLError:
                continue
            if isinstance(data, dict) and isinstance(data.get('handover'), dict):   # the hand-over's own list
                data = data['handover'].get('open_questions') or []                  # (PLAN-001/TASK-54's Q-TASK-54-2)
            for q in (data if isinstance(data, list) else [data]):
                if isinstance(q, dict) and re.match(r'Q-TASK-\d+-\d+$', str(q.get('id', ''))):
                    comps = q.get('needs_change_in') or ([m.group(1)] if m.group(1) else [])
                    latest[q['id']] = (str(q.get('status', '')).strip(), str(q.get('blocking', '')).strip().lower(),
                                       [c for c in comps if c not in own])
        for qid, entry in _question_entries(text).items():   # "- **Q-…**" bullets (PLAN-001/TASK-41)
            n = re.search(r'needs_change_in:[ \t]*\[([^\]]*)\]', entry)
            if not n or not re.match(r'Q-TASK-\d+-\d+$', qid):
                continue
            # as its own line ("  status: open") or inline ("- Q-… (status: open, blocking: yes, …): …")
            st_ = re.search(r'(?:^[ \t]*(?:-[ \t]*)?|[(,;][ \t]*)status:[ \t]*(\w+)', entry, re.M)
            bl_ = re.search(r'(?:^[ \t]*(?:-[ \t]*)?|[(,;][ \t]*)blocking:[ \t]*(\w+)', entry, re.M)
            latest[qid] = (st_.group(1) if st_ else '', bl_.group(1).lower() if bl_ else '',
                           [c for c in re.findall(r'COMP-\d+', n.group(1)) if c not in own])
    flcs = {}
    for f in sorted(glob.glob(os.path.join(ART_DIR, 'FLC-*.yaml'))):
        try:
            r = yaml.safe_load(open(f, encoding='utf-8')) or {}
        except yaml.YAMLError:
            continue
        for ref in r.get('resolves_questions') or []:
            flcs.setdefault(str(ref).split('/')[-1] if str(ref).startswith(PLAN_ID + '/') else str(ref),
                            []).append((r.get('id'), r.get('status')))
    out = []
    for qid, (status, blocking, comps) in latest.items():
        # answered still blocks: the answer says what to change, and only the done record makes it (TASK-41's Q-4)
        if status not in ('open', 'answered') or blocking not in ('yes', 'true') or not comps:
            continue
        fl = flcs.get(qid) or []
        if any(s == 'done' for _, s in fl):
            continue
        fid, fst = fl[-1] if fl else (None, None)
        out.append((qid, comps, fid, fst))
    return out


def stop_on_outside_blockers(task, stop_fn=None, skip=()):
    """Stop before an agent round that can't help: see _outside_blockers. `skip`: questions being answered now (the
    answer queues their fast-lane change)."""
    bl = [b for b in _outside_blockers(task) if b[0] not in skip]
    if not bl:
        return
    found, nxt = [], []
    for qid, comps, fid, fst in bl:
        found.append(f"{PLAN_ID}/{qid} needs a change in {', '.join(comps)} (outside {task}'s paths)" +
                     (f"; {fid} resolves it, status {fst}" if fid else '; no fast-lane change resolves it yet'))
        nxt.append(f"finish {fid} (status `done`)" if fid else
                   f"answer it: `sdlc/run task {task} --answer \"{qid}: …\"` (the fast-lane agent then drafts the change; "
                   f"`sdlc/run flc {task}`), or write an FLC from sdlc/templates/fastlane.yaml with "
                   f"`resolves_questions: [{PLAN_ID}/{qid}]`")
    args = dict(found=found,
                nxt='; '.join(nxt) + f"; then `sdlc/run fix {task}` (or `--force` to send the agent anyway)",
                waiting='the other component\'s change', ok=False)
    done = f"nothing: {task} is blocked by an open question that only another component's change can answer."
    (stop_fn or report)(done, **args)


# ---------------------------------------------------------------- revise (the artifact versions an answer needs)
CHANGES_ART = 'changes_artifact'
# `revise` drafts new versions of the Plan and of the Design and Test design it pins, each by the agent that owns it,
# in this order and on one branch. The Plan pins their versions (build_context.py refuses a mismatch), so a new Design or
# Test-design version always comes with a new Plan version, and one approval approves them together (as one FLC record
# approves every version in its artifact_changes). Spec and Brief changes stay with their owning steps (the PM).
REVISE_ROLE = {'DES': ('design', 'design'), 'TST': ('test-design', 'test_design'), 'PLAN': ('planning', 'planning')}
DES_ALWAYS = ('Open questions', 'Approval checklist', 'Changelog')   # Design sections a revision may always touch
TST_CASE_FIXED = ('id', 'verifies', 'kind', 'given', 'when', 'then', 'examples')   # the PM's part of a case


def _task_reports(task):
    """The task's agent reports, oldest first: the first hand-over, then agent-1, agent-2, …"""
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    return ([first] if os.path.isfile(first) else []) + outs


def _question_entries(text):
    """{question id: entry text} for the question entries of one report: "- id: Q-…" (YAML) or "- **Q-…**" (the change
    request's Open questions list), each with the lines indented under it. The last entry per id counts."""
    out = {}
    entry = re.compile(r'^([ \t]*)-[ \t]*(?:id:[ \t]*)?\**(' + QID + r')\b.*$', re.M)
    for m in entry.finditer(text):
        ind, lines = len(m.group(1)), [m.group(0)]
        for line in text[m.end():].splitlines()[1:]:
            if line.strip() and (len(line) - len(line.lstrip()) <= ind or line.lstrip().startswith(('#', '```'))):
                break
            lines.append(line)
        out[m.group(2)] = '\n'.join(lines).rstrip()
    return out


def _artifact_questions(task):
    """{question id: ([artifact ids], entry text)} for the task's questions whose answer changes an approved artifact:
    entries with `changes_artifact: [PLAN-nnn]` (_shared.md §2). The latest report that has the entry counts."""
    out = {}
    for f in _task_reports(task):
        for qid, body in _question_entries(open(f, encoding='utf-8').read()).items():
            c = re.search(CHANGES_ART + r':[ \t]*\[?([^\]\n]*)', body)
            if c and re.findall(ART_ID, c.group(1)):
                out[qid] = (sorted(set(re.findall(ART_ID, c.group(1)))), body)
            elif qid in out:
                out[qid] = (out[qid][0], body)   # a later entry without the field still has the newest wording
    return out


def _queue_revisions(st, task, answers, forced):
    """Record a pending revision for each answer to a question that changes an approved artifact (or every answer, when
    the human said so with --revise). Returns the new entries."""
    marked = _artifact_questions(task)
    revs = st.setdefault('revisions', [])
    new = []
    for x in answers:
        m = re.match(r'\s*(' + QID + r')', x)
        qid = m.group(1) if m else '?'
        arts = (marked.get(qid) or ([], ''))[0] or ([PLAN_ID] if forced else [])
        if not arts or any(r['question'] == qid and r['status'] in ('pending', 'open') for r in revs + new):
            continue
        new.append({'question': qid, 'answer': x, 'artifacts': arts, 'status': 'pending',
                    'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')})
    revs.extend(new)
    return new


def _revisions(st, *statuses):
    return [r for r in (st or {}).get('revisions') or [] if r.get('status') in statuses]


def _parent_ids():
    """{'DES': 'DES-001', 'TST': 'TST-001'}: the Design and Test design the Plan pins."""
    return {p['id'].split('-')[0]: p['id'] for p in PLAN['parents']}


def _revise_targets(arts):
    """(the artifacts `revise` drafts for answers that change `arts`, in dependency order; the ones it can't draft).
    The Plan comes along whenever its Design or Test design changes, because it pins their versions."""
    par = _parent_ids()
    order = [par.get('DES'), par.get('TST'), PLAN_ID]
    want = {x for x in arts if x in order}
    if want:
        want.add(PLAN_ID)
    return [x for x in order if x in want], sorted(set(arts) - set(order))


def _rev_label(r):
    """'DES-001 v16 + PLAN-001 v17' for a drafted revision; before that, the artifacts it will change."""
    if r.get('versions'):
        return ' + '.join(f'{k} v{v}' for k, v in r['versions'].items())
    if r.get('version'):
        return f"{PLAN_ID} v{r['version']}"
    ours, other = _revise_targets(r.get('artifacts') or [PLAN_ID])
    return ' + '.join(ours + other) + ' revision'


def _revision_waits(task):
    """Lines for the revisions a task waits on (drafted, waiting for the human's approval)."""
    return [f"waits for your approval of {_rev_label(r)} ({(r.get('change_request') or {}).get('url')}): "
            f"`sdlc/run revise {task} --approve`" for r in _revisions(load_state(task), 'open')]


def _plan_files():
    """(plan path relative to the repository, its view, the check_plan.py arguments after the plan file)."""
    rel = os.path.relpath(PLAN_PATH, ROOT)
    des = next(p['id'] for p in PLAN['parents'] if p['id'].startswith('DES-'))
    tst = next(p['id'] for p in PLAN['parents'] if p['id'].startswith('TST-'))
    tmeta = yaml.safe_load(open(os.path.join(ART_DIR, tst + '.yaml'), encoding='utf-8'))
    spec = next(p['id'] for p in tmeta['parents'] if p['id'].startswith('SPEC-'))
    return rel, rel[:-len('.yaml')] + '.view.md', [f'{spec}.md', f'{des}.md', f'{des}.openapi.yaml', f'{tst}.yaml']


def _art_rel(aid):
    """An artifact's path relative to the repository: DES-001.md, TST-001.yaml, PLAN-001.yaml."""
    ext = '.md' if aid.split('-')[0] in ('DES', 'SPEC', 'BRF') else '.yaml'
    return os.path.relpath(os.path.join(ART_DIR, aid + ext), ROOT)


def _text_meta(rel, text):
    if rel.endswith('.md'):
        m = re.match(r'---\n(.*?)\n---\n', text, re.S)
        return yaml.safe_load(m.group(1)) if m else {}
    return yaml.safe_load(text) or {}


def _md_sections(text):
    """{key: (title, text)} of a Markdown artifact: key '' for the front matter and what precedes the first section, then
    one entry per `##` heading and per numbered `###` heading, keyed '§3', '§3.2', or by title when unnumbered
    ('Changelog'). Unnumbered `###` headings (decisions D-n, sub-parts) stay in their section."""
    out, key, title, buf = {}, '', '', []
    for line in text.splitlines():
        m = re.match(r'^(#{2,3})\s+(?:<a id="[^"]*"></a>)?(.*?)\s*$', line)
        n = re.match(r'(\d+(?:\.\d+)*)\.?\s+(.*)$', m.group(2)) if m else None
        if m and (m.group(1) == '##' or n):
            out[key] = (title, '\n'.join(buf))
            key, title = (f'§{n.group(1)}', n.group(2)) if n else (m.group(2), m.group(2))
            buf = []
        buf.append(line)
    out[key] = (title, '\n'.join(buf))
    return out


def _changed_sections(old, new):
    """Keys of the Markdown sections that differ between two texts (added and removed ones too)."""
    a, b = _md_sections(old), _md_sections(new)
    return sorted(k for k in set(a) | set(b) if (a.get(k) or ('', None))[1] != (b.get(k) or ('', None))[1])


def _in_sections(key, declared):
    """True when section `key` ('§3.2') is one of `declared` (['§3.2'], ['3'], ['§3.2 Screen labels']) or inside one."""
    k = key[1:] if key.startswith('§') else None
    for d in declared:
        m = re.match(r'\s*§?\s*(\d+(?:\.\d+)*)', str(d))
        if k and m and (k == m.group(1) or k.startswith(m.group(1) + '.')):
            return True
    return False


def _section_impact(des, old_text, new_text):
    """Tasks whose `context` names a Design section this revision changes: [(task, entry, 'merged'|'open'|'not started')]."""
    changed = [c[1:] for c in _changed_sections(old_text, new_text) if c.startswith('§')]
    if not changed:
        return []
    merged = merged_tasks()
    opened = set(open_tasks(merged))
    out = []
    for t in PLAN['tasks']:
        for e in t.get('context') or []:
            m = re.match(re.escape(des) + r'\s+§(\d+(?:\.\d+)*)', str(e))
            if m and any(c == m.group(1) or c.startswith(m.group(1) + '.') or m.group(1).startswith(c + '.')
                         for c in changed):
                out.append((t['id'], str(e), 'merged' if t['id'] in merged else 'open' if t['id'] in opened
                            else 'not started'))
                break
    return out


def _asked(task, pending):
    """The questions and the human's answers, for a revision packet."""
    qs = _artifact_questions(task)
    asked = []
    for r in pending:
        body = (qs.get(r['question']) or ([], ''))[1]
        if not body:
            for f in reversed(_task_reports(task)):
                body = _question_entries(open(f, encoding='utf-8').read()).get(r['question']) or ''
                if body:
                    break
        asked.append(f"### {r['question']}\n\nThe question, as {task}'s agent raised it (its latest report):\n\n"
                     f"```\n{body or '(entry not found: see the change request)'}\n```\n\n"
                     f"The human's answer: **{r['answer']}**\n")
    return '\n'.join(asked)


def _revise_packet(kind, aid, task, pending, meta, new_v, branch, drafted, moved, impact):
    """The packet of one revision stage: the owning agent's card in revision mode, the question(s) and answer(s), the
    steps for its artifact, and the hand-over block that `sdlc/run revise` reads."""
    role = REVISE_ROLE[kind][0]
    rel = _art_rel(aid)
    art_rel = os.path.dirname(rel)
    qids = ', '.join(r['question'] for r in pending)
    today = datetime.date.today().isoformat()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', f'{role}.md'), encoding='utf-8').read().rstrip()
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    author = f"Claude ({role.replace('-', ' ')} agent, sdlc/run revise), for the tech lead"
    if isinstance(meta.get('approvals'), dict):   # a Test design: one approval per part
        approved = f"v{meta.get('version')} was approved on " + '; '.join(
            f"{k}: {(v or {}).get('at')} by {(v or {}).get('by')}" for k, v in meta['approvals'].items())
    else:
        approved = f"v{meta.get('version')} was approved on {meta.get('approved_at')} by {meta.get('approved_by')}"
    head = f"""# Context packet — {aid} revision from {task}'s question(s)

## Instructions

{shared}

---

{card}

## This run: revision mode

You are in a git worktree of `{BASE}` on branch `{branch}`. `{rel}` is v{meta.get('version')} ({meta.get('status')}).
The human answered the question(s) below, and the answer needs a new version of the approved artifacts. Make
**{aid} v{new_v}**: the smallest change the answer needs, following your card's "Revision from a task question" section.
""" + (f"\nThis branch already holds: {', '.join(f'{d} v{v}' for d, v, _ in drafted)} (drafted by the step before you, "
       f"not approved yet). Build on it.\n" if drafted else '') + f"\n{_asked(task, pending)}\n### Steps\n"

    if kind == 'DES':
        des = aid
        steps = f"""1. Read `sdlc/conventions.md` (Design rules) and the sections of `{rel}` the question and its follow-up name.
2. Edit `{rel}` only, plus `{art_rel}/{des}.openapi.yaml` or a data file `{art_rel}/{des}-*.yaml` when the answer
   changes them. Change only the sections the answer needs. Front matter: `version: {new_v}`, `status: draft`,
   `updated: {today}`, `approved_by: null`, `approved_at: null`; nothing else in it. Untick every item of the approval
   checklist (`- [ ]`): the tech lead confirms them again. Add one Changelog row for v{new_v} with author '{author}',
   naming {task}'s {qids} and the answer, the sections you changed, what did not change (components, decisions, API,
   data), and ending "{approved}". When the answer settles something §14 should record, add a row there, answered.
3. Checks, all must pass: `bash .github/scripts/sdlc-validate.sh` (from the repository root).
4. Commit the files you changed in one commit titled "Revise {des} to v{new_v} (answer to {task}'s {qids})". Don't push.

**Amend, don't redesign.** If the answer needs a design decision rather than an amendment of the sections it names — a
new component, screen, flow, operation or decision (D-n), a data-model or contract change it doesn't spell out, or
anything users see that the Spec doesn't state — change nothing and hand over `status: needs_design_step` with the
reason. If it needs a Spec change, hand over `blocked` with an open question. If the Design needs no change after all,
change nothing and hand over `no_change` with the reason. The planning agent runs after you and moves the Plan to your
version: don't edit the Plan.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | needs_design_step | blocked
  artifact: {des}
  version: {new_v}
  sections: []            # every section you changed, e.g. ["§7"] (front matter, §14, §15 and the Changelog don't count)
  files: []               # every file you changed
  changes: []             # one line per change
  test_design: no         # yes when the Test design's strategy or levels must change with this version
  reason: null            # for no_change, needs_design_step or blocked
  open_questions: []
```
"""
    elif kind == 'TST':
        steps = f"""1. Read `sdlc/conventions.md` (Test design rules) and the cases and strategy the question names in `{rel}`.
2. Edit `{rel}` only, and only the strategy part: `strategy`, `nfr_approach`, a case's `level` and `manual_reason`.
   A case's {', '.join(f'`{k}`' for k in TST_CASE_FIXED)} are the PM's part: never change them. Header:
   `version: {new_v}`, `status: draft`, `updated: '{today}'`, `approvals.strategy: {{ by: null, at: null }}` written
   exactly so, `approvals.cases` unchanged; parents: {', '.join(f'{p} v{v}' for p, v in moved) or 'unchanged'}.
   Append one `changelog` entry for version {new_v} with author '{author}', naming {task}'s {qids} and the answer,
   saying the cases are unchanged, and ending "{approved}".
3. Checks, all must pass: `bash .github/scripts/sdlc-validate.sh` (from the repository root).
4. Commit `{rel}` in one commit titled "Revise {aid} to v{new_v} (answer to {task}'s {qids})". Don't push.

If the answer needs a change to a case's given, when, then or verifies, change nothing and hand over `blocked`: that
goes back to the PM through the Spec. If the Test design needs no change, change nothing and hand over `no_change`.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | blocked
  artifact: {aid}
  version: {new_v}
  changes: []             # one line per change
  reason: null
  open_questions: []
```
"""
    else:
        rel, view, check_args = _plan_files()
        must_move = [f'{p} v{v}' for p, v in moved]
        moving = (f"\n**Parents:** set `parents` to {', '.join(must_move)}. That change is required, so `no_change` is not "
                  f"possible in this run: when the answer needs nothing else, change only the parents, the header and the "
                  f"changelog (\"Parent … → …. No change to tasks, scope, coverage, dependencies or numbering.\").\n"
                  if moved else '')
        imp = ''
        if impact:
            imp = ("\n**Tasks whose context names a changed Design section:**\n" +
                   ''.join(f'- {t} ({e}): {s}\n' for t, e, s in impact) +
                   "Update the context, description or definition of done of tasks that are not merged when the new "
                   "version changes what they must do. Don't change merged tasks: list each one that may need a follow-up "
                   "under `follow_ups` with what it may need, for the human.\n")
        steps = f"""{moving}{imp}
1. Read `sdlc/conventions.md` (Plan rules) and the tasks the question names in `{rel}`.
2. Edit `{rel}` only. Header: `version: {new_v}`, `status: draft`, `updated: '{today}'`, `approved_by: null`,
   `approved_at: null`. Append one `changelog` entry for version {new_v} in the style of the last ones, with author
   '{author}', naming {task}'s {qids} and the answer, and ending "{approved}".
3. Regenerate the view: `python3 sdlc/tools/render_plan.py {rel}` (never edit `{view}` by hand).
4. Checks, all must pass:
   - `cd {art_rel} && python3 ../../tools/check_plan.py {os.path.basename(rel)} {' '.join(check_args)}`
   - for every task you changed and each role it has (coder and reviewer; implementation-test and reviewer for test
     tasks), and for {task}: `python3 sdlc/tools/build_context.py {rel} TASK-n --role <role> --allow-draft -o /tmp/packet.md`
5. Commit `{rel}` and `{view}` in one commit titled "Revise {PLAN_ID} to v{new_v} (answer to {task}'s {qids})",
   with one body line per change. Don't push.

If the answer needs a change to the Spec, or behaviour the Design doesn't contain, change nothing and hand over
`status: blocked` with an open question. If it needs no Plan change after all (and no parent moves), change nothing and
hand over `status: no_change` with the reason.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | blocked
  plan_version: {new_v}
  changed_tasks: []       # TASK-n
  changes: []             # one line per change, e.g. "TASK-41: TC-4.1.1 leaves tests and definition_of_done"
  follow_ups: []          # merged tasks the new versions may affect, e.g. "TASK-46: dots need the outline (§7)"
  checks: []              # {{name, result}}
  reason: null            # for no_change or blocked
  open_questions: []
```
"""
    return head + steps


def _revision_handover(text):
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text or '', re.S)):
        if re.search(r'^revision:', b, re.M):
            try:
                return (yaml.safe_load(b) or {}).get('revision') or {}
            except yaml.YAMLError:
                break
    return {}


def _validators(wt):
    v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode == 0:
        return []
    tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
    return ['sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail)]


def _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, task):
    """Deterministic checks of one drafted stage in worktree `wt` (its commits are base..HEAD): only the artifact's own
    files changed, the header, the part the stage may change, the sdlc validators; for the Plan, its parents and the
    context packets of the changed tasks. Returns (problems, changed tasks)."""
    problems = []
    rel = _art_rel(aid)
    files = set(sh(['git', 'diff', '--name-only', f'{base}..HEAD'], cwd=wt).stdout.split())
    if not files:
        return ['no commit with the revision'], []
    art_dir = os.path.dirname(rel)
    if kind == 'DES':
        allowed = {rel, f'{art_dir}/{aid}.openapi.yaml'} | {f for f in files if re.fullmatch(
            re.escape(f'{art_dir}/{aid}-') + r'[\w.-]+\.yaml', f)}
    elif kind == 'TST':
        allowed = {rel}
    else:
        allowed = {rel, rel[:-len('.yaml')] + '.view.md'}
    if files - allowed:
        problems.append(f"changes outside {aid}'s files: {', '.join(sorted(files - allowed))}")
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    text = open(os.path.join(wt, rel), encoding='utf-8').read()
    try:
        old, new = _text_meta(rel, old_text), _text_meta(rel, text)
    except yaml.YAMLError as e:
        return problems + [f'{rel} is not valid YAML: {e}'], []
    want = {'version': new_v, 'status': 'draft'}
    if kind != 'TST':
        want.update(approved_by=None, approved_at=None)
    for k, v in want.items():
        if new.get(k) != v:
            problems.append(f'{rel}: {k} is {new.get(k)!r}, expected {v!r}')
    changed = []
    if kind == 'DES':
        extra = sorted(k for k in set(old) | set(new) if old.get(k) != new.get(k)
                       and k not in ('version', 'status', 'updated', 'approved_by', 'approved_at'))
        if extra:
            problems.append(f"{rel}: front matter fields other than the header changed: {', '.join(extra)}")
        titles = {k: t for k, (t, _) in {**_md_sections(old_text), **_md_sections(text)}.items()}
        declared = [str(s) for s in h.get('sections') or []]
        outside = [k for k in _changed_sections(old_text, text) if k and not _in_sections(k, declared)
                   and not any(str(titles.get(k, '')).endswith(n) for n in DES_ALWAYS)]
        if outside:
            problems.append(f"{rel}: sections changed that the hand-over doesn't declare: {', '.join(outside)} "
                            f"(declared: {', '.join(declared) or 'none'}). Change only what the answer needs, and "
                            f"declare every section you changed")
        checklist = next((b for k, (t, b) in _md_sections(text).items() if t.endswith('Approval checklist')), '')
        if re.search(r'^- \[[xX]\]', checklist, re.M):
            problems.append(f'{rel}: the approval checklist still has ticked items; untick them for the tech lead')
    elif kind == 'TST':
        o = {c['id']: {k: c.get(k) for k in TST_CASE_FIXED} for c in old.get('test_cases') or []}
        n = {c['id']: {k: c.get(k) for k in TST_CASE_FIXED} for c in new.get('test_cases') or []}
        if o != n:
            diff = sorted(k for k in set(o) | set(n) if o.get(k) != n.get(k))
            problems.append(f"{rel}: the PM's part of cases changed ({', '.join(diff[:8])}): only levels and the strategy "
                            f"may change in a revision")
        if (new.get('approvals') or {}).get('cases') != (old.get('approvals') or {}).get('cases'):
            problems.append(f'{rel}: approvals.cases changed; it must stay as it was')
        if not re.search(r'^\s*strategy:\s*\{\s*by:\s*null,\s*at:\s*null\s*\}', text, re.M):
            problems.append(f'{rel}: approvals.strategy must read `strategy: {{ by: null, at: null }}`')
    if kind in ('TST', 'PLAN'):
        pins = {p['id']: p['version'] for p in new.get('parents') or []}
        for pid, v in moved:
            if pins.get(pid) != v:
                problems.append(f'{rel}: parent {pid} is v{pins.get(pid)}, expected v{v}')
    if kind == 'PLAN':
        olds = {t['id']: t for t in old.get('tasks') or []}
        changed = [t['id'] for t in new.get('tasks') or [] if olds.get(t['id']) != t]
    problems += _validators(wt)
    if kind == 'PLAN' and not problems:
        nt = {t['id']: t for t in new['tasks']}
        for tid in sorted(set(changed) | ({task} if task in nt else set()), key=lambda x: int(x[5:])):
            if nt[tid].get('executor') == 'human':
                continue
            roles = ['implementation-test', 'reviewer'] if role_for(nt[tid]) == 'implementation-test' else ['coder', 'reviewer']
            for role in roles:
                p = subprocess.run([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'build_context.py'),
                                    os.path.join(wt, rel), tid, '--role', role, '--allow-draft', '-o', os.devnull],
                                   cwd=wt, capture_output=True, text=True)
                if p.returncode != 0 or re.search(r'expects \S+ v\d+, found', p.stderr or ''):
                    problems.append(f'build_context.py {tid} --role {role}: ' +
                                    ' '.join((p.stderr or p.stdout).strip().splitlines()[-2:]))
    return problems, changed


def _revise_stage(a, kind, aid, wt, branch, pending, meta, old_text, new_v, drafted, moved, impact):
    """Run one stage: the owning agent drafts `aid` v`new_v` in `wt`, then the checks (one round to fix what they find).
    Returns ('done' | 'no_change', hand-over, report path). Stops the command when the agent can't make the revision or
    the checks still fail."""
    role, phase = REVISE_ROLE[kind]
    role_at = f'{role}@{card_version(role)}'
    rerun = f'sdlc/run revise {a.task}'
    qids = ', '.join(r['question'] for r in pending)
    packet = _revise_packet(kind, aid, a.task, pending, meta, new_v, branch, drafted, moved, impact)
    pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}-revise.md')
    os.makedirs(os.path.dirname(pfile), exist_ok=True)
    with open(pfile, 'w', encoding='utf-8') as f:
        f.write(packet)
    base = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    s = run_agent({'worktree': wt}, a.task, phase, role_at, f'revise-{kind.lower()}', packet=pfile,
                  packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step=f'Revise {aid}', rerun=rerun)
    if not s:
        report(f'revise — {a.task}: the agent adapter gave no result for {aid}.', ok=False)
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.revise-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.revise-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    print(f'\n----- {role} agent ({aid}) -----\n' + s['result'] + '\n' + '-' * 30)
    h = _revision_handover(s['result'])
    status = str(h.get('status') or '').strip()

    def give_up():
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)

    if status == 'no_change' and not (kind == 'PLAN' and moved):
        sh(['git', 'reset', '--hard', '--quiet', base], cwd=wt)
        return 'no_change', h, out
    if status == 'needs_design_step':
        give_up()
        report(f"revise — {a.task}: the design agent found that the answer to {qids} needs a design decision, not an "
               f"amendment of {aid}.",
               found=[f"reason: {h.get('reason')}", f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=f"run the design step yourself for {aid} (design agent, full mode) and approve the new version with "
                   f"`sdlc/run approve {aid}`; then `sdlc/run task {a.task}`: the revision finds the Design changed and "
                   f"has the planning agent move {PLAN_ID} to it",
               waiting='the design step', ok=False)
    if status in ('blocked', '') or status not in ('done', 'no_change'):
        give_up()
        report(f"revise — {a.task}: the {role} agent can't make the {aid} revision" +
               ('' if status else ' (no hand-over block)') + '.',
               found=[f"reason: {h.get('reason')}"] + [f'open question: {q}' for q in h.get('open_questions') or []] +
                     [f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=f"answer it (a Spec change goes to the PM's step first); then `{rerun}`",
               waiting='your decision', ok=False)
    if status == 'no_change':   # the Plan said no_change, but its parents must move
        problems = [f"`no_change` isn't possible: {PLAN_ID}'s parents must move to " +
                    ', '.join(f'{p} v{v}' for p, v in moved)]
    else:
        problems, _ = _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, a.task)
    if problems and s.get('session_id'):   # one round to fix what the checks found
        msg = write_tmp('The checks of your revision failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                        '\n\nFix them in new commits on the same branch (don\'t push), then end with the hand-over block again.')
        s2 = run_agent({'worktree': wt}, a.task, phase, role_at, f'revise-{kind.lower()}', resume=s['session_id'],
                       message=msg, step=f'Revise {aid} (checks)', rerun=rerun)
        os.unlink(msg)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
            h = _revision_handover(s2['result']) or h
        problems, _ = _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, a.task)
    if problems:
        report(f"revise — {a.task}: the drafted {aid} v{new_v} fails its checks; nothing was pushed.",
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'fix it in the worktree and push it yourself, or run `{rerun}` again (it starts over)',
               waiting='your decision', ok=False)
    return 'done', h, out


def cmd_revise(a):
    need_task(a.task)
    st = need_state(a.task, 'S1')
    if a.approve:
        return _revise_approve(a, st)
    plat = platform()
    waiting = _revisions(st, 'open')
    if waiting:
        r = waiting[0]
        report(f"nothing: {_rev_label(r)} is drafted and waits for your approval.",
               nxt=f"review {(r.get('change_request') or {}).get('url')}, then `sdlc/run revise {a.task} --approve`",
               waiting='your review and approval', ok=False)
    pending = _revisions(st, 'pending')
    if not pending:
        report(f"nothing: no answer of {a.task}'s waits for a revision.", ok=False)
    qids = ', '.join(r['question'] for r in pending)
    targets, other = _revise_targets(sorted({x for r in pending for x in r['artifacts']}))
    if other:
        report(f"nothing: the answer to {qids} changes {', '.join(other)}. sdlc/run drafts new Design, Test design and "
               f"Plan versions, not {', '.join(other)}: that is its owning step's (the Spec and the Brief are the PM's).",
               nxt=f"start the owning step for {', '.join(other)} and approve its new version; then `sdlc/run task "
                   f"{a.task}` drafts the rest", waiting='the other artifact', ok=False)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    texts, metas = {}, {}
    par = _parent_ids()
    for aid in dict.fromkeys(targets + [par.get('DES'), par.get('TST')]):
        if not aid:
            continue
        rel = _art_rel(aid)
        texts[aid] = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}']).stdout
        metas[aid] = _text_meta(rel, texts[aid])
    for aid in targets:
        if metas[aid].get('status') != 'approved':
            report(f"nothing: {aid} v{metas[aid].get('version')} on {REMOTE}/{BASE} is {metas[aid].get('status')}: approve "
                   f"or finish that version first, so this revision starts from an approved one.",
                   waiting=f'the open {aid} version', ok=False)
    other_cr = [c for c in plat.list_change_requests() if c['branch'].startswith(f'revise/{PLAN_ID}-')]
    if other_cr:
        report(f"nothing: another revision is open: {other_cr[0]['url']}. One at a time, so versions don't collide.",
               nxt='approve or close it; then run this again', waiting='the other revision', ok=False)
    new_v = {aid: int(metas[aid].get('version')) + 1 for aid in metas}
    branch = f'revise/{PLAN_ID}-v{new_v[PLAN_ID]}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    pins = {p['id']: p['version'] for p in metas[PLAN_ID].get('parents') or []}
    # a parent already ahead of the Plan's pin (a Design version approved by hand): the Plan must move to it too
    behind = [(p, int(metas[p]['version'])) for p in (par.get('DES'), par.get('TST'))
              if p and p in metas and pins.get(p) != metas[p].get('version')]
    if a.dry_run:
        first = targets[0]
        print(_revise_packet(first.split('-')[0], first, a.task, pending, metas[first], new_v[first], branch, [],
                             behind if first == PLAN_ID else [], []))
        report(f"revise — {a.task} (dry run): the packet for {first} v{new_v[first]} is above; nothing ran. The revision "
               f"drafts {' → '.join(targets)} in that order.", nxt=f'`sdlc/run revise {a.task}`', waiting='your go')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])

    drafted, follow, impact, outs = [], [], [], []
    stages = list(targets)
    i = 0
    while i < len(stages):
        aid = stages[i]
        kind = aid.split('-')[0]
        versions_so_far = {d: v for d, v, _ in drafted}
        moved = [(d, v) for d, v, _ in drafted] + [(p, v) for p, v in behind if p not in {d for d, _, _ in drafted}]
        if kind == 'PLAN' and par.get('DES') in {d for d, _, _ in drafted}:
            impact = _section_impact(par['DES'], texts[par['DES']],
                                     open(os.path.join(wt, _art_rel(par['DES'])), encoding='utf-8').read())
        if kind == 'TST':   # a Test design pins the Design too: always the current one (`approve` checks it)
            des = par.get('DES')
            moved = [(des, versions_so_far.get(des) or int(metas[des]['version']))] if des else []
        result, h, out = _revise_stage(a, kind, aid, wt, branch, pending, metas[aid], texts[aid], new_v[aid], drafted,
                                       moved if kind != 'DES' else [], impact if kind == 'PLAN' else [])
        outs.append(out)
        if result == 'done':
            drafted.append((aid, new_v[aid], h))
            follow += [str(x) for x in h.get('follow_ups') or []]
            tst = par.get('TST')
            if kind == 'DES' and str(h.get('test_design')).strip().lower() in ('yes', 'true') and tst not in stages:
                stages.insert(stages.index(PLAN_ID), tst)
        i += 1

    if not drafted:   # every owning agent found nothing to change
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        for r in pending:
            r['status'], r['reason'] = 'not_needed', 'no artifact needs a change (see the agents\' reports)'
        save_state(a.task, st)
        report(f"revise — {a.task}: the owning agents found that {' and '.join(targets)} need no change for this answer.",
               found=[f'their reports: {", ".join(os.path.relpath(o, ROOT) for o in outs)}'],
               nxt=f'`sdlc/run task {a.task}` goes on', waiting='your go')
    versions = {d: v for d, v, _ in drafted}
    label = ' + '.join(f'{d} v{v}' for d, v in versions.items())
    # --force: no change request is open on this branch (checked above), so a remote copy is a leftover of an earlier try
    sh(['git', 'push', '--quiet', '--force', '-u', REMOTE, branch], cwd=wt)
    title = f"Revise {' and '.join(f'{d} to v{v}' for d, v in versions.items())} (answer to {a.task}'s {qids})"
    task_cr = st.get('change_request') or {}
    body = write_tmp(
        f"**{label}**, drafted by the owning agents from the human's answer to {a.task}'s question(s):\n\n" +
        ''.join(f"- {r['answer']}\n" for r in pending) + '\n' +
        ''.join(f"**{d} v{v}** ({REVISE_ROLE[d.split('-')[0]][0]} agent)" +
                (f", sections {', '.join(map(str, h.get('sections') or []))}" if h.get('sections') else '') + '\n\n' +
                ''.join(f'- {c}\n' for c in h.get('changes') or ['(see the diff)']) + '\n' for d, v, h in drafted) +
        (('**Tasks whose context names a changed Design section**\n\n' +
          ''.join(f'- {t} ({e}): {s}\n' for t, e, s in impact) + '\n') if impact else '') +
        (('**Merged work that may need a follow-up** (for you to decide)\n\n' + ''.join(f'- {x}\n' for x in follow) + '\n')
         if follow else '') +
        f"**Checks** (run by `sdlc/run revise`): each artifact changed only its own files; headers draft at the new "
        f"versions; the Design changed only the sections it declares and its checklist is unticked; the Test design kept "
        f"every case's given, when and then; {PLAN_ID} pins the new versions; sdlc validators pass; context packets build.\n\n" +
        (f"{a.task}'s change request: {task_cr.get('url')}. It can't merge until this revision is approved and merged.\n\n"
         if task_cr.get('url') else '') +
        f"**Next:** review the diff, then `sdlc/run revise {a.task} --approve`: it approves {label} together (each "
        f"artifact's checklist, in that order), adds the approval to this change request and merges it. To change the "
        f"draft, push commits to `{branch}` first.\n\nOpened by `sdlc/run revise`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    for r in pending:
        r.update(status='open', versions=versions, version=versions.get(PLAN_ID), branch=branch, worktree=wt,
                 change_request={'number': cr['number'], 'url': cr['url']})
    save_state(a.task, st)
    if task_cr.get('number'):
        note = write_tmp(f"Waiting on **{label}** ({cr['url']}), drafted from the answer to {qids}. "
                         f"This change request can't merge until it is approved and merged.\n")
        plat.comment(task_cr['number'], note)
        os.unlink(note)
    report(f"revise — {a.task}: {label} drafted and opened as {cr['url']}; {a.task} waits for it.",
           found=[f'{d} v{v}: {c}' for d, v, h in drafted for c in h.get('changes') or []] +
                 [f'merged work to check: {x}' for x in follow],
           nxt=f"review {cr['url']}, then `sdlc/run revise {a.task} --approve`", waiting='your review and approval')


def _revise_approve(a, st):
    opened = _revisions(st, 'open')
    if not opened:
        pend = _revisions(st, 'pending')
        report(f"nothing: no drafted revision of {a.task}'s waits for approval." +
               (' Draft it first.' if pend else ''), nxt=f'`sdlc/run revise {a.task}`' if pend else None, ok=False)
    r0 = opened[0]
    agent = getattr(a, 'agent', False)
    if agent and not autonomy_for(f'{PLAN_ID}/{a.task}'):
        report(f'nothing: --agent needs the autonomous run mode for {a.task}\'s Brief (sdlc/run.yaml → autonomy).', ok=False)
    plat = platform()
    n = r0['change_request']['number']
    cr = plat.get_change_request(n)
    same = [r for r in opened if r.get('change_request', {}).get('number') == n]
    qids = ', '.join(r['question'] for r in same)
    versions = r0.get('versions') or {PLAN_ID: r0['version']}
    label = _rev_label(r0)
    title = f"Revise {label} and approve (answer to {a.task}'s {qids}) (#{n})"
    sha = None
    if not cr['merged']:
        wt, branch = r0.get('worktree') or os.path.join(ROOT, '.sdlc', 'worktrees', r0['branch'].replace('/', '-')), r0['branch']
        sh(['git', 'fetch', '--quiet', REMOTE, BASE, branch])
        if not os.path.isdir(wt):
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        else:   # drop a half-done approval of an earlier run, take commits the human pushed to the draft
            sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
            sh(['git', 'merge', '--ff-only', '--quiet', f'{REMOTE}/{branch}'], cwd=wt)
        head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
        if head != cr['sha']:
            report(f"nothing: the revision's worktree is at {head[:7]}, its change request at {cr['sha'][:7]}.",
                   found=[f'worktree: {os.path.relpath(wt, ROOT)}'], nxt='push or drop the local commits, then run this again',
                   ok=False)
        who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
        today = datetime.date.today().isoformat()
        done, files = [], []
        for aid in versions:   # dependency order: a parent is approved on disk before its child checks it
            rel = _art_rel(aid)
            path = os.path.join(wt, rel)
            meta, text = _artifact_meta(path)
            if meta.get('status') == 'approved':   # an earlier run approved it and then its pipeline failed
                continue
            problems = _approval_problems(meta, text, path, wt)
            if problems:
                sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
                report(f"nothing: {aid} v{meta.get('version')} can't be approved yet.", found=problems, ok=False)
            parts = ['strategy'] if isinstance(meta.get('approvals'), dict) else None
            if agent:   # the AI gate, one artifact at a time (orchestrator card: Autonomous mode)
                if not ai_gate_allowed(aid, f'{PLAN_ID}/{a.task}'):
                    sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
                    report(f'nothing: {aid} has a human gate (autonomy.human_gates).',
                           nxt=f'review it, then `sdlc/run revise {a.task} --approve`', ok=False)
                try:
                    new, extra, who = _gate_approve(aid, rel, wt, meta, text, today, parts, subject=f'{PLAN_ID}/{a.task}')
                except SystemExit:
                    sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
                    raise
                files += extra
            else:
                new = _approved_text(aid, rel, meta, text, who, today, parts)
            with open(path, 'w', encoding='utf-8') as f:
                f.write(new)
            files.append(rel)
            if aid == PLAN_ID:
                sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'render_plan.py'), path], cwd=wt)
                files.append(rel[:-len('.yaml')] + '.view.md')
            done.append(f"{aid} v{meta.get('version')}")
        if done:
            sh(['git', 'add', *files], cwd=wt)
            sh(['git', 'commit', '--quiet', '-m', f"Approve {' and '.join(done)}",
                '-m', f'Approved by {who} on {today} with sdlc/run revise --approve' + (' --agent.' if agent else '.')], cwd=wt)
            sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
            cr = _await_head(plat, n, sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())
        sha = _finish_bookkeeping(plat, cr, title, wt, f"revise — {label}",
                                  f'sdlc/run revise {a.task} --approve' + (' --agent' if agent else ''))
    for r in same:
        r.update(status='merged', merged_commit=sha)
        r.pop('worktree', None)
    save_state(a.task, st)
    sh(['git', 'branch', '-D', r0['branch']], check=False)
    pulled = f'not on {BASE}: pull it before going on'
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        pulled = 'pulled' if p.returncode == 0 else 'pull failed: ' + ((p.stderr or p.stdout).strip().splitlines() or ['?'])[0]
    report(f"revise — {label} is approved and merged to {BASE}" + (f' ({sha[:7]})' if sha else '') +
           f"; {a.task} can go on.",
           found=[f'your checkout: {pulled}'],
           nxt=f"`sdlc/run task {a.task}`: it merges {BASE} into the task branch, has the agent check the task against "
               f"{label}, then pr, review and merge", waiting='your go')


# ---------------------------------------------------------------- flc (a fast-lane change an answer needs)
def _flcs(st, *statuses):
    return [r for r in (st or {}).get('flcs') or [] if r.get('status') in statuses]


def _queue_flcs(st, task, answers):
    """Record a pending fast-lane change for each answer to an open or answered blocking question with `needs_change_in`
    that no fast-lane record resolves yet (_outside_blockers). Returns the new entries."""
    blockers = {q: (comps, fid) for q, comps, fid, _ in _outside_blockers(task)}
    flcs = st.setdefault('flcs', [])
    new = []
    for x in answers:
        m = re.match(r'\s*(' + QID + r')', x)
        qid = m.group(1) if m else None
        if qid not in blockers or blockers[qid][1] or re.search(r'\bresolved\b', x, re.I):
            continue   # not such a question, a record already resolves it, or the human is closing it
        if any(r['question'] == qid and r['status'] in ('pending', 'open', 'merged') for r in flcs + new):
            continue
        new.append({'question': qid, 'answer': x, 'components': blockers[qid][0], 'status': 'pending',
                    'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')})
    flcs.extend(new)
    return new


def _flc_waits(task):
    """Lines for the fast-lane changes a task waits on that only the human can move (drafted, or merged but not done)."""
    out = []
    for r in _flcs(load_state(task), 'open', 'merged'):
        out.append(f"waits for your approval of {r['id']} ({(r.get('change_request') or {}).get('url')}): "
                   f"`sdlc/run flc {task} --approve`" if r['status'] == 'open' else
                   f"{r['id']} is merged; mark it done: `sdlc/run done {r['id']}`")
    return out


def _flc_status_on_disk(fid):
    p = os.path.join(ART_DIR, f'{fid}.yaml')
    try:
        return (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('status') if os.path.isfile(p) else None
    except yaml.YAMLError:
        return None


def _next_flc_id(plat):
    rel_dir = os.path.relpath(ART_DIR, ROOT)
    names = sh(['git', 'ls-tree', '--name-only', f'{REMOTE}/{BASE}', rel_dir + '/']).stdout.split()
    nums = [int(m.group(1)) for n in names if (m := re.search(r'FLC-(\d{3})\.yaml$', n))]
    nums += [int(m.group(1)) for c in plat.list_change_requests() if (m := re.match(r'flc/FLC-(\d{3})$', c['branch']))]
    return f'FLC-{(max(nums) if nums else 0) + 1:03d}'


def _flc_packet(task, pending, fid, branch):
    scope = load_scope(ROOT) or {}
    comps = sorted({c for r in pending for c in r['components']})
    paths = '\n'.join(f"- {c}: {', '.join(((scope.get('components') or {}).get(c) or {}).get('paths') or ['(not in scope.yaml)'])}"
                      for c in comps)
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    examples = sorted(glob.glob(os.path.join(ART_DIR, 'FLC-*.yaml')))
    example = next((os.path.relpath(p, ROOT) for p in reversed(examples)
                    if (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('type') == 'maintenance'), None)
    asked = []
    for r in pending:
        body = ''
        for f in reversed(_task_reports(task)):
            body = _question_entries(open(f, encoding='utf-8').read()).get(r['question']) or ''
            if body:
                break
        asked.append(f"### {r['question']}\n\nThe question, as {task}'s agent raised it (its latest report):\n\n"
                     f"```\n{body or '(entry not found: see the change request)'}\n```\n\n"
                     f"The human's answer: **{r['answer']}**\n")
    decided = list(dict.fromkeys(d for r in pending for d in r.get('decisions') or []))
    if decided:   # answers to the fast-lane agent's own questions from an earlier draft (PLAN-001/TASK-55, Q-FLC-013-1)
        asked.append("### Your earlier questions, answered by the human\n\nAn earlier draft stopped with these questions "
                     "(its report is in .sdlc/tasks/). Apply the answers; don't ask them again.\n\n" +
                     ''.join(f'- **{d}**\n' for d in decided))
    qrefs = ', '.join(f"{PLAN_ID}/{r['question']}" for r in pending)
    task_cr = ((load_state(task) or {}).get('change_request') or {}).get('url') or '(none yet)'
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', 'fastlane.md'), encoding='utf-8').read().rstrip()
    return f"""# Context packet — {fid}, a fast-lane change for {task}'s question(s)

## Instructions

{shared}

---

{card}

## This run

You are in a git worktree of `{BASE}` on branch `{branch}`. {task}'s agent can't make the change below: it lies in
paths another component owns. The human answered, and the answer is the go-ahead for a fast-lane change. Draft **{fid}**
and make its change, in this worktree.

{chr(10).join(asked)}
{task}'s change request: {task_cr}

### The component(s) the change may touch (sdlc/scope.yaml)
{paths}

### Steps
1. Read `sdlc/conventions.md` (fast-lane rules), `sdlc/templates/fastlane.yaml`{f' and, as an example, `{example}`' if example else ''}.
2. Write `{rel}`: `id: {fid}`, `version: 1`, `status: draft`, `created: {datetime.date.today().isoformat()}`,
   `drafted_by: "Claude (fast-lane agent, sdlc/run flc), for the tech lead"`, `resolves_questions: [{qrefs}]`, an
   `origin` that names the question, the answer and the evidence from the entry, every `eligibility` check, and one
   `task` with `id: {fid}/TASK-1`, `executor: agent`, `review: human`, the component(s) above, the exact `change` and
   a `definition_of_done` that includes closing the question(s) on {task}'s change request. `approvals.tech_lead` stays
   `{{ by: null, at: null }}`; keep `pm` only when the type needs it (small_change, or a new test case).
3. Make the change the record describes, inside the component paths above (and nowhere else), and run the checks your
   card names. Commit the record first, then the change, each with a message in the style of `git log`. Don't push.

If the answer can't be done within those paths, or any eligibility check fails, write nothing and hand over
`status: not_eligible` with the reason (the full path applies). If you need a decision first, hand over
`status: blocked` with an open question.

### Hand-over
End your reply with this block:

```yaml
fastlane:
  status: done            # done | not_eligible | blocked
  id: {fid}
  type: maintenance       # bug | small_change | maintenance
  title: ""
  changed_files: []
  checks: []              # {{name, result, output}}
  reason: null            # for not_eligible or blocked
  open_questions: []
```
"""


def _flc_handover(text):
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text or '', re.S)):
        if re.search(r'^fastlane:', b, re.M):
            try:
                return (yaml.safe_load(b) or {}).get('fastlane') or {}
            except yaml.YAMLError:
                break
    return {}


def _flc_checks(wt, fid, pending, want_status='draft'):
    """Deterministic checks of a drafted fast-lane change in worktree `wt`. Returns (problems, record or {})."""
    problems = []
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    files = set(sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split())
    if rel not in files:
        return [f'no commit adds {rel}'], {}
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    try:
        rec = yaml.safe_load(open(os.path.join(wt, rel), encoding='utf-8')) or {}
    except yaml.YAMLError as e:
        return problems + [f'{rel} is not valid YAML: {e}'], {}
    t = rec.get('task') if isinstance(rec.get('task'), dict) else {}
    want = {f"{PLAN_ID}/{r['question']}" for r in pending}
    for cond, msg in ((rec.get('id') == fid, f'id is {rec.get("id")!r}, expected {fid}'),
                      (rec.get('status') == want_status, f'status is {rec.get("status")!r}, expected {want_status}'),
                      (rec.get('type') in ('bug', 'small_change', 'maintenance'), f'type {rec.get("type")!r}'),
                      (want <= set(rec.get('resolves_questions') or []), f"resolves_questions lacks {', '.join(sorted(want))}"),
                      (all(v is True for v in (rec.get('eligibility') or {}).values()) and rec.get('eligibility'),
                       'an eligibility check is not true (the full path applies)'),
                      (t.get('id') == f'{fid}/TASK-1', f"task id is {t.get('id')!r}, expected {fid}/TASK-1"),
                      (bool(t.get('definition_of_done')), 'the task has no definition_of_done'),
                      (bool(t.get('components')), 'the task names no component')):
        if not cond:
            problems.append(f'{rel}: {msg}')
    scope = load_scope(ROOT) or {}
    allowed = [p for c in t.get('components') or [] for p in ((scope.get('components') or {}).get(c) or {}).get('paths') or []]
    allowed_comps = {c for r in pending for c in r['components']}
    if set(t.get('components') or []) - allowed_comps:
        problems.append(f"the task names components the question didn't: {', '.join(sorted(set(t['components']) - allowed_comps))}")
    arts = [_artifact_file(x['artifact']) for x in rec.get('artifact_changes') or [] if isinstance(x, dict) and x.get('artifact')]
    arts = {os.path.relpath(p, ROOT) for p in arts if p}
    outside = sorted(f for f in files - {rel} - arts if not matches(f, allowed))
    if outside:
        problems.append(f"changes outside the record's component paths: {', '.join(outside)}")
    if not files - {rel}:
        problems.append('no change besides the record')
    v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
        problems.append('sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail))
    changed = sorted(files)
    for c in CFG.get('local_checks') or []:   # the repository's local checks that don't need a Plan task
        if '{task}' in c['cmd'] or (c.get('when') and not any(matches(p, c['when']) for p in changed)):
            continue
        p = _local_check(fid, c['name'], c['cmd'].format(plan=shlex.quote(PLAN_REL)), wt)
        if p.returncode != 0:
            problems.append(f"local check failed: {c['name']}\n    " + '\n    '.join((p.stdout + p.stderr).strip().splitlines()[-8:]))
    return problems, rec


def _flc_record_packet(fid, rel, text, t, role, branch, meta=None):
    """Packet for the agent that makes an approved, hand-written fast-lane record's change."""
    scope = load_scope(ROOT) or {}
    paths = '\n'.join(f"- {c}: {', '.join(((scope.get('components') or {}).get(c) or {}).get('paths') or ['(not in scope.yaml)'])}"
                      for c in t.get('components') or []) or '- (none)'
    extra = []
    if t.get('writes_tests'):
        extra.append(f"- acceptance tests: {scope.get('acceptance_tests', 'tests/acceptance/src/**')} (the tests of "
                     f"{', '.join(t['writes_tests'])} and their support code)")
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', f'{role}.md'), encoding='utf-8').read().rstrip()
    return f"""# Context packet — {fid}/TASK-1, the task of an approved fast-lane change

## Instructions

{shared}

---

{card}

## This run

You are in a git worktree of `{BASE}` on branch `{branch}`. Your task is the `task` of the fast-lane record **{fid}**
(`{rel}`), written by hand and **approved** by the human. The record is your task definition, in place of a Plan task:
its `change` says what to do, its `definition_of_done` what must hold, its `context` what to read. Don't edit the record.

```yaml
{text.rstrip()}
```

### The paths you may change
{paths}
{chr(10).join(extra)}

{_flc_artifact_steps(fid, meta)}### Steps
1. Read the record's `context` and the files its `change` names.
2. Make the change, inside those paths only. Run what you can locally (your card's step 7); a pipeline or release change
   follows "Pipeline and release changes are proven in the pipeline" (conventions: Task execution).
3. Commit with messages starting `{fid}/TASK-1:`. Don't push: `sdlc/run` pushes and opens the change request
   "{fid}/TASK-1: {t.get('title')}".
4. End with your hand-over block (`_shared.md`), with every definition-of-done item and its evidence, or why it can only be
   checked after merge (a post-deployment run, a release tag).
"""


def _flc_artifact_steps(fid, meta):
    """Packet section for the artifact versions a fast-lane record lists (Fast lane rule 3), or ''."""
    changes = [x for x in (meta or {}).get('artifact_changes') or [] if isinstance(x, dict)]
    if not changes:
        return ''
    who = (((meta or {}).get('approvals') or {}).get('tech_lead') or {}).get('by') or 'the tech lead'
    rows = ''.join(f"- `{x['artifact']}` v{x.get('from_version')} → v{x.get('to_version')}: {x.get('change')}\n" for x in changes)
    return (f"### The artifact versions this record approves (Fast lane rule 3)\n{rows}\n"
            f"Write each one in this change, exactly as described and nothing more: `version` → the new number, the parents "
            f"that move with it, a Changelog row naming {fid}, `status: approved`, `approved_by: \"{who}, through {fid}\"`, "
            f"`approved_at: {datetime.date.today().isoformat()}`. A Plan's view is regenerated with "
            f"`python3 sdlc/tools/render_plan.py <plan>`, never edited. Commit them before the code.\n\n")


def _flc_record_checks(wt, rel, t, meta=None):
    """Deterministic checks of an agent's change for a hand-written fast-lane record. Returns problems."""
    problems = []
    files = set(sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split())
    if not files:
        return ['no commits']
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    if rel in files and _read(os.path.join(wt, rel)) != _read(os.path.join(ROOT, rel)):
        problems.append(f'{rel} changed: the approved record is not the agent\'s to edit')
    scope = load_scope(ROOT) or {}
    allowed = [p for c in t.get('components') or [] for p in ((scope.get('components') or {}).get(c) or {}).get('paths') or []]
    if t.get('writes_tests'):
        allowed += [scope.get('acceptance_tests', 'tests/acceptance/src/**')] + list(scope.get('acceptance_support') or [])
    arts = set()   # Fast lane rule 3: the artifact versions the record lists come with its change (FLC-017: SPEC, DES, TST, PLAN)
    for x in (meta or {}).get('artifact_changes') or []:
        ap = _artifact_file(str(x.get('artifact'))) if isinstance(x, dict) else None
        if not ap:
            problems.append(f"artifact_changes: {x.get('artifact') if isinstance(x, dict) else x} not found"); continue
        arel = os.path.relpath(ap, ROOT)
        arts.add(arel)
        if arel.endswith('.yaml') and os.path.isfile(os.path.join(wt, arel[:-5] + '.view.md')):
            arts.add(arel[:-5] + '.view.md')
        if arel not in files:
            problems.append(f"{arel}: artifact_changes lists v{x.get('to_version')}, but the change doesn't touch it"); continue
        am, _ = _artifact_meta(os.path.join(wt, arel))
        if am.get('version') != x.get('to_version') or am.get('status') != 'approved':
            problems.append(f"{arel}: expected version {x.get('to_version')}, status approved (through {(meta or {}).get('id')}); "
                            f"found version {am.get('version')}, status {am.get('status')}")
    outside = sorted(f for f in files - {rel} - arts if not matches(f, allowed))
    if outside:
        problems.append(f"changes outside the record's paths: {', '.join(outside)}")
    v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
        problems.append('sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail))
    for c in CFG.get('local_checks') or []:   # the repository's local checks that don't need a Plan task
        if '{task}' in c['cmd'] or (c.get('when') and not any(matches(p, c['when']) for p in files)):
            continue
        p = _local_check(str(t.get('id') or os.path.basename(rel)).split('/')[0], c['name'], c['cmd'].format(plan=shlex.quote(PLAN_REL)), wt)
        if p.returncode != 0:
            problems.append(f"local check failed: {c['name']}\n    " + '\n    '.join((p.stdout + p.stderr).strip().splitlines()[-8:]))
    return problems


def _read(path):
    return open(path, encoding='utf-8').read() if os.path.isfile(path) else None


def _flc_approve_here(fid, path, rel, meta, text, a):
    """The human gate of a draft fast-lane record, inside `sdlc/run flc` (L-026): the checks of `sdlc/run approve`, then
    the approval asked for and written into the local file. The record reaches the protected branch with the change, as
    the first commit of its change request, so record and change are one change request and one pipeline."""
    problems = _approval_problems(meta, text, path, ROOT)
    if problems:
        report(f"nothing: {fid} v{meta.get('version')} can't be approved yet.", found=problems, ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    parts = ([k for k, v in meta['approvals'].items() if not (v or {}).get('by')]
             if isinstance(meta.get('approvals'), dict) else None)
    new = _approved_text(fid, rel, meta, text, who, datetime.date.today().isoformat(), parts)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(new)
    print(f'{fid} v{meta.get("version")} approved by {who}; it goes to {BASE} with its change, in one change request.',
          flush=True)
    return _artifact_meta(path)


def _flc_record_into_branch(wt, rel, path, meta):
    """Commit the approved record as the branch's first commit when the protected branch doesn't have this version
    (a draft approved by `sdlc/run flc`, L-026). A record approved on the protected branch adds nothing."""
    mine = _read(path)
    committed = sh(['git', 'show', f'HEAD:{rel}'], cwd=wt, check=False)   # what the branch has, not what a failed try left
    if mine is None or (committed.returncode == 0 and committed.stdout == mine):
        return
    os.makedirs(os.path.dirname(os.path.join(wt, rel)), exist_ok=True)
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(mine)
    who = ', '.join(sorted({str((v or {}).get('by')) for v in (meta.get('approvals') or {}).values() if (v or {}).get('by')}))
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f"{meta.get('id')} v{meta.get('version')}: {meta.get('title')}",
        '-m', f'Approved by {who or meta.get("approved_by")} with sdlc/run flc; the change follows in this change request.'],
       cwd=wt)


def _flc_local_record_done(path, rel):
    """After the merge: a local copy of the record that the protected branch now has (untracked, or with the approval
    written in) makes way, so `git pull` brings the merged one instead of refusing to overwrite it."""
    if not os.path.isfile(path):
        return
    if sh(['git', 'ls-files', '--error-unmatch', rel], check=False).returncode != 0:
        os.remove(path)
    elif sh(['git', 'diff', '--quiet', '--', rel], check=False).returncode != 0:
        sh(['git', 'checkout', '--', rel])


def cmd_flc_record(a):
    """The task of an approved fast-lane record written by hand (not drafted by `sdlc/run flc TASK-n`). Before this,
    such tasks had no command: FLC-015…FLC-017 were run outside sdlc/run, and FLC-018/019 waited (L-014).
    A draft record (on disk only, or on the protected branch) is approved here first: the checks of `sdlc/run approve`,
    then your approval, and the record goes with the change as the first commit of one change request (L-026).
    First call: the coding or test agent (by the task's type) makes the change on branch flc/FLC-nnn, sdlc/run checks it,
    pushes it and opens "FLC-nnn/TASK-1: …", and waits for the pipeline. Later calls: a failed pipeline, or your --message
    (your review), goes to the same agent, then push and pipeline again. --approve: you reviewed it; it merges."""
    fid = a.task
    path = _artifact_file(fid)
    if not path:
        report(f'nothing: no record {fid} in {os.path.relpath(ART_DIR, ROOT)}.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    t = meta.get('task') if isinstance(meta.get('task'), dict) else None
    if not t:
        report(f'nothing: {fid} has no task.', ok=False)
    if meta.get('status') == 'done':
        report(f'nothing: {fid} is done.', ok=False)
    if t.get('executor') == 'human':
        report(f'nothing: {fid}/TASK-1 is a human task: do it, then `sdlc/run done {fid}`.', ok=False)
    plat = platform()
    title = f"{fid}/TASK-1: {t.get('title') or meta.get('title')}"
    if any(c['title'].startswith(f'{fid}/TASK-1:') for c in plat.list_merged_change_requests()):
        report(f'nothing: {title} is merged.',
               nxt=f'once the runs its definition of done names have passed: `sdlc/run done {fid}`', ok=False)
    branch = f'flc/{fid}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    stp = os.path.join(STATE_DIR, f'{fid}.yaml')
    os.makedirs(STATE_DIR, exist_ok=True)
    st = (yaml.safe_load(open(stp, encoding='utf-8')) if os.path.isfile(stp) else None) or {}
    st.update(worktree=wt, branch=branch)

    def save():
        os.makedirs(STATE_DIR, exist_ok=True)
        with open(stp, 'w', encoding='utf-8') as f:
            yaml.safe_dump(st, f, sort_keys=False, allow_unicode=True)
    role = 'implementation-test' if t.get('type') == 'test' else 'coder'
    role_at = f'{role}@{card_version(role)}'
    rerun = f'sdlc/run flc {fid}'
    try:   # every agent run must be logged (Usage rule 2): find the ledger before the agent runs, not after (L-016)
        brief_of(ROOT, fid)
    except LookupError as e:
        report(f'nothing: the usage of {fid} can\'t be attributed to a Brief, so its agent runs would not be logged.',
               found=[str(e)], nxt=f'fix {rel} (`affects`) in a new version, or the attribution rule', ok=False)
    cr = plat.find_change_request(branch)
    if meta.get('status') != 'approved':   # one change request for record and change (L-026): approve the draft here
        if cr or meta.get('status') not in ('draft', 'in_review') or a.approve:
            report(f"nothing: {fid} is {meta.get('status')}" + (f" and has a change request ({cr['url']})" if cr else '') +
                   '; its task starts once it is approved.', nxt=f'`{rerun}` approves a draft and runs the task', ok=False)
        if a.dry_run:
            report(f'flc — {fid} (dry run): {fid} is {meta.get("status")}; `{rerun}` would ask you to approve it first.')
        meta, text = _flc_approve_here(fid, path, rel, meta, text, a)
        t = meta['task']

    if a.approve:
        if not cr:
            report(f'nothing: {fid} has no open change request.', nxt=f'`{rerun}`', ok=False)
        passed, checks = _wait_pipeline(plat, cr['number'], fid)
        if not passed:
            report(f"nothing: the pipeline of {cr['url']} doesn't pass.",
                   nxt=(f'`{rerun}` re-runs the cancelled jobs (a runner problem, nothing for the agent)'
                        if runner_only(checks) else f'`{rerun}` sends the failure to the agent'),
                   ok=False)
        if input(f"You reviewed {cr['url']} ({title}). Merge it? [y/N] ").strip().lower() != 'y':
            report('nothing: not merged.', ok=False)
        who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
        if a.minutes:
            sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject', fid,
                '--phase', 'fastlane', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
        # The usage entries are not added here: a commit of usage only would run the whole pipeline again (7–22 min per
        # record, L-018). They stay in the local ledgers and reach the protected branch with `sdlc/run done FLC-nnn`, whose
        # records-only change request runs the validators only (Usage rule 6; L-017 put them here before).
        sha = plat.merge_change_request(cr['number'], f"{title} (#{cr['number']})", cr['sha'])
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        _flc_local_record_done(path, rel)
        st['merged'] = {'change_request': cr['url'], 'commit': sha, 'by': who}
        save()
        dod = [d for d in t.get('definition_of_done') or []]
        report(f"flc — {title} merged ({sha[:7]}, {cr['url']}).",
               found=[f'definition of done: {d}' for d in dod],
               nxt=f"`git pull`; once every item above holds (the post-deployment run of {sha[:7]}, a release tag, …): "
                   f"`sdlc/run done {fid}`", waiting='those runs')

    if cr and not a.message:   # no message: a failed pipeline goes to the agent; otherwise it waits for the human
        passed, checks = _wait_pipeline(plat, cr['number'], fid)
        if passed:
            report(f"flc — {fid}: {cr['url']} passes its pipeline and waits for your review.",
                   nxt=f'`{rerun} --approve [--minutes M]`, or changes: `{rerun} --message <file>`',
                   waiting='your review')
        if runner_only(checks):   # cancelled or timed-out jobs only: re-run them once, spend no agent run (L-019)
            if not plat.rerun_failed_jobs(cr['number']):
                report(f"nothing: {cr['url']} has no failed or cancelled job to re-run.", nxt=f'`{rerun}` again', ok=False)
            print(f"re-running the cancelled jobs of {cr['url']} (a runner problem) — waiting for the pipeline…", flush=True)
            import time; time.sleep(20)   # let GitHub queue the new attempts before polling
            passed, checks = _wait_pipeline(plat, cr['number'], fid)
            again = runner_only(checks)
            report(f"flc — {fid}: re-ran the cancelled jobs of {cr['url']}; pipeline {'PASSED' if passed else 'FAILED again'}:\n" +
                   '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
                   found=(['cancelled again: look at the runner (a timeout, a newer push, a concurrency group) before '
                           'sending anything to the agent'] if not passed and again else []),
                   nxt=(f'review {cr["url"]}, then `{rerun} --approve [--minutes M]` (or `{rerun} --message <file>` for changes)'
                        if passed else f'`{rerun}` re-runs them once more' if again
                        else f'`{rerun}` sends the failure to the agent'),
                   waiting='your review' if passed else 'your decision', ok=passed)
        logs = plat.failed_check_logs(cr['number'])
        message = (f"The pipeline failed on the change request: "
                   f"{', '.join(n for n, r, _ in checks if r not in ('success', 'skipped', 'neutral'))}.\n\n```\n{logs}\n```\n\n"
                   f"Fix it within the record's paths, in new commits on the same branch; don't push. Reply with the new "
                   f"commit(s) and what you changed." + BRANCH_RULE)
    elif cr:
        message = open(a.message, encoding='utf-8').read() + '\n\nMake the changes in new commits on the same branch; ' \
            "don't push. Reply with the new commit(s) and what you changed." + BRANCH_RULE
    packet = _flc_record_packet(fid, rel, text, t, role, branch, meta) if not cr else None
    if a.dry_run:
        print(packet or message)
        report(f'flc — {fid} (dry run): the {"packet" if packet else "message"} is above; nothing ran.', ok=True)

    if not cr:
        sh(['git', 'fetch', '--quiet', REMOTE, BASE])
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])
        _flc_record_into_branch(wt, rel, path, meta)
        pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{fid}-{role}.md')
        os.makedirs(os.path.dirname(pfile), exist_ok=True)
        with open(pfile, 'w', encoding='utf-8') as f:
            f.write(packet)
        s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', packet=pfile,
                      packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step=f'{fid}/TASK-1', rerun=rerun,
                      subject=fid)
    else:
        if not os.path.isdir(wt):
            sh(['git', 'fetch', '--quiet', REMOTE, branch])
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        mfile = write_tmp(message)
        if st.get('agent_session'):
            s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', resume=st['agent_session'], message=mfile,
                          step=f'{fid}/TASK-1 (fix)', rerun=rerun, subject=fid)
        else:
            pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{fid}-{role}.md')
            s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', packet=pfile,
                          packet_hash=sha256(pfile), extra=mfile, step=f'{fid}/TASK-1 (fix)', rerun=rerun, subject=fid)
        os.unlink(mfile)
    if not s:
        report(f'flc — {fid}: the agent adapter gave no result.', ok=False)
    st['agent_session'] = st.get('agent_session') or s.get('session_id')
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{fid}.agent-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{fid}.agent-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    save()
    print('\n----- agent -----\n' + s['result'] + '\n-----------------')
    problems = _flc_record_checks(wt, rel, t, meta)
    if problems and st.get('agent_session'):   # one round to fix what the checks found
        mfile = write_tmp('The checks of your change failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                          '\n\nFix them in new commits on the same branch (don\'t push), then hand over again.')
        s2 = run_agent(st, fid, 'fastlane', role_at, 'flc-task', resume=st['agent_session'], message=mfile,
                       step=f'{fid}/TASK-1 (checks)', rerun=rerun, subject=fid)
        os.unlink(mfile)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
        problems = _flc_record_checks(wt, rel, t, meta)
    if problems:
        report(f'flc — {fid}: the change fails its checks; nothing was pushed.',
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'`{rerun} --message <file>` with what to fix, or fix it in the worktree yourself',
               waiting='your decision', ok=False)
    _, open_q, _ = _agent_status(out)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    if not cr:
        change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
        body = write_tmp(f"**{fid}** ({meta.get('type')}, approved): {meta.get('title')}\n\n**Change** "
                         f"({', '.join(t.get('components') or [])}): {change_txt}\n\n**Definition of done**\n\n" +
                         ''.join(f'- [ ] {d}\n' for d in t.get('definition_of_done') or []) +
                         f"\nMade by the {role} agent with `sdlc/run flc {fid}`; its report is in .sdlc/tasks/. Review: "
                         f"human. **Next:** review the diff, then `sdlc/run flc {fid} --approve`.\n")
        cr = plat.open_change_request(branch, BASE, title, body)
        os.unlink(body)
    st['change_request'] = {'number': cr['number'], 'url': cr['url']}
    save()
    print(f"{cr['url']} — waiting for the pipeline…", flush=True)
    _await_head(plat, cr['number'], sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())   # not the old head's checks
    passed, checks = _wait_pipeline(plat, cr['number'], fid)
    report(f"flc — {fid}: pushed to {cr['url']}; pipeline {'PASSED' if passed else 'FAILED'}:\n" +
           '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
           found=([f"open questions: {', '.join(open_q)} — see {os.path.relpath(out, ROOT)}"] if open_q else []) +
                 [f'cost {s.get("cost_usd")} USD (estimate)'],
           nxt=(f'review {cr["url"]}, then `{rerun} --approve [--minutes M]` (or `{rerun} --message <file>` for changes)'
                if passed else f'`{rerun}` re-runs the cancelled jobs (a runner problem, nothing for the agent)'
                if runner_only(checks) else f'`{rerun}` sends the failure to the agent'),
           waiting='your review' if passed else 'your go', ok=passed)


def cmd_flc(a):
    if re.fullmatch(r'FLC-\d+', a.task):   # an approved fast-lane record written by hand (L-014)
        return cmd_flc_record(a)
    need_task(a.task)
    st = need_state(a.task, 'S1')
    if a.approve:
        return _flc_approve(a, st)
    opened = _flcs(st, 'open')
    if opened:
        r = opened[0]
        report(f"nothing: {r['id']} is drafted and waits for your approval.",
               nxt=f"review {r['change_request']['url']}, then `sdlc/run flc {a.task} --approve`",
               waiting='your review and approval', ok=False)
    pending = _flcs(st, 'pending')
    if not pending:
        report(f"nothing: no answer of {a.task}'s waits for a fast-lane change.", ok=False)
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    if answers:   # the human's decisions on the fast-lane agent's own questions: kept on every pending change
        for r in pending:
            r['decisions'] = list(dict.fromkeys((r.get('decisions') or []) + answers))
        save_state(a.task, st)
        print(f"Recorded for the fast-lane agent: {'; '.join(answers)}", flush=True)
    plat = platform()
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    fid = _next_flc_id(plat)
    branch = f'flc/{fid}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    packet = _flc_packet(a.task, pending, fid, branch)
    if a.dry_run:
        print(packet)
        report(f"flc — {a.task} (dry run): the packet for {fid} is above; nothing ran.", nxt=f'`sdlc/run flc {a.task}`',
               waiting='your go')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-fastlane.md')
    os.makedirs(os.path.dirname(pfile), exist_ok=True)
    with open(pfile, 'w', encoding='utf-8') as f:
        f.write(packet)
    rerun = f'sdlc/run flc {a.task}'
    role_at = f"fastlane@{card_version('fastlane')}"
    s = run_agent({'worktree': wt}, a.task, 'fastlane', role_at, 'flc', packet=pfile,
                  packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step='Fast-lane change', rerun=rerun)
    if not s:
        report(f'flc — {a.task}: the agent adapter gave no result.', ok=False)
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.flc-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.flc-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    print('\n----- fast-lane agent -----\n' + s['result'] + '\n---------------------------')
    h = _flc_handover(s['result'])
    status = str(h.get('status') or '').strip()
    if status in ('not_eligible', 'blocked'):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(f"flc — {a.task}: the fast-lane agent " +
               ("found the change not eligible for the fast lane." if status == 'not_eligible' else "needs a decision first."),
               found=[f"reason: {h.get('reason')}"] + [f'open question: {q}' for q in h.get('open_questions') or []] +
                     [f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=('the full path applies: a new Spec, Design or Plan version for the other component\'s change' if
                    status == 'not_eligible' else
                    f'answer it: `{rerun} --answer "Q-…: …"` (one per question), then `sdlc/run task {a.task}`'),
               waiting='your decision', ok=False)
    problems, rec = _flc_checks(wt, fid, pending)
    if problems and s.get('session_id'):   # one round to fix what the checks found
        msg = write_tmp('The checks of your fast-lane change failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                        '\n\nFix them in new commits on the same branch (don\'t push), then end with the hand-over block again.')
        s2 = run_agent({'worktree': wt}, a.task, 'fastlane', role_at, 'flc', resume=s['session_id'], message=msg,
                       step='Fast-lane change (checks)', rerun=rerun)
        os.unlink(msg)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
        problems, rec = _flc_checks(wt, fid, pending)
    if problems:
        report(f"flc — {a.task}: the drafted {fid} fails its checks; nothing was pushed.",
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'fix it in the worktree and push it yourself, or run `{rerun}` again (it starts over)',
               waiting='your decision', ok=False)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    t = rec.get('task') or {}
    title = f"{fid}/TASK-1: {t.get('title') or rec.get('title')}"
    task_cr = st.get('change_request') or {}
    qids = ', '.join(r['question'] for r in pending)
    change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
    body = write_tmp(
        f"**{fid}** ({rec.get('type')}): {rec.get('title')}\n\nDrafted by the fast-lane agent from the human's answer to "
        f"{a.task}'s question(s):\n\n" + ''.join(f"- {r['answer']}\n" for r in pending) +
        f"\n**Change** ({', '.join(t.get('components') or [])}): {change_txt}\n\n"
        "**Definition of done**\n\n" + ''.join(f'- [ ] {d}\n' for d in t.get('definition_of_done') or []) +
        "\n**Checks** (run by `sdlc/run flc`): the record's fields and eligibility, changes only in its component paths, "
        "sdlc validators, the repository's local checks.\n\n" +
        (f"{a.task}'s change request: {task_cr.get('url')}. It waits until {fid} is done.\n\n" if task_cr.get('url') else '') +
        f"**Next:** review the record and the diff, then `sdlc/run flc {a.task} --approve` (records your approval in the "
        f"record, merges this change request once its pipeline passes, then marks {fid} done).\n\nOpened by `sdlc/run flc`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    for r in pending:
        r.update(status='open', id=fid, branch=branch, worktree=wt, change_request={'number': cr['number'], 'url': cr['url']})
    save_state(a.task, st)
    if task_cr.get('number'):
        note = write_tmp(f"Waiting on **{fid}** ({cr['url']}), drafted from the answer to {qids}.\n")
        plat.comment(task_cr['number'], note)
        os.unlink(note)
    report(f"flc — {a.task}: {fid} drafted and opened as {cr['url']}; {a.task} waits for it.",
           found=[f"change: {change_txt[:300]}",
                  f'cost {s.get("cost_usd")} USD (estimate)'],
           nxt=f"review {cr['url']}, then `sdlc/run flc {a.task} --approve`", waiting='your review and approval')


def _flc_approve(a, st):
    opened = _flcs(st, 'open')
    if not opened:
        merged = _flcs(st, 'merged')
        if merged and _flc_status_on_disk(merged[0]['id']) != 'done':
            report(f"nothing to approve: {merged[0]['id']} is merged.", nxt=f"`sdlc/run done {merged[0]['id']}`", ok=False)
        report(f"nothing: no drafted fast-lane change of {a.task}'s waits for approval." +
               (' Draft it first.' if _flcs(st, 'pending') else ''),
               nxt=f'`sdlc/run flc {a.task}`' if _flcs(st, 'pending') else None, ok=False)
    r0 = opened[0]
    agent = getattr(a, 'agent', False)
    if agent and not autonomy_for(f'{PLAN_ID}/{a.task}'):
        report(f'nothing: --agent needs the autonomous run mode for {a.task}\'s Brief (sdlc/run.yaml → autonomy).', ok=False)
    fid, branch, n = r0['id'], r0['branch'], r0['change_request']['number']
    plat = platform()
    cr = plat.get_change_request(n)
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    if not cr['merged']:
        wt = r0.get('worktree') or os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
        sh(['git', 'fetch', '--quiet', REMOTE, BASE, branch])
        if not os.path.isdir(wt):
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        else:
            sh(['git', 'merge', '--ff-only', '--quiet', f'{REMOTE}/{branch}'], cwd=wt)
        head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
        if head != cr['sha']:
            report(f"nothing: {fid}'s worktree is at {head[:7]}, its change request at {cr['sha'][:7]}.",
                   nxt='push or drop the local commits, then run this again', ok=False)
        path = os.path.join(wt, rel)
        text = open(path, encoding='utf-8').read()
        rec = yaml.safe_load(text) or {}
        if rec.get('status') != 'approved':
            who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
            today = datetime.date.today().isoformat()
            t = rec.get('task') or {}
            needs_pm = rec.get('type') == 'small_change' or bool(rec.get('artifact_changes'))
            change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
            extra = []
            if agent:   # the AI gate (orchestrator card: Autonomous mode): record and change together
                if re.search(r'\b(BRF|SPEC|UXD)-\d+', ' '.join(str(x) for x in rec.get('artifact_changes') or [])):
                    report(f'nothing: {fid} changes an approved Brief, Spec or UX design: its gate is the human\'s.',
                           nxt=f'review {cr["url"]}, then `sdlc/run flc {a.task} --approve`', ok=False)
                _, extra, who = _gate_approve(fid, rel, wt, rec, text, today, None, subject=f'{PLAN_ID}/{a.task}',
                                              write=False)
            else:
                print(f"Approving {fid} ({rec.get('type')}): {rec.get('title')}\n  change: {change_txt}\n  definition of done:")
                for d in t.get('definition_of_done') or []:
                    print(f'    - {d}')
                print(f"  eligibility: {', '.join(k for k, v in (rec.get('eligibility') or {}).items() if v is True)}")
                if input(f'\nYou reviewed {cr["url"]}. Approve {fid} as tech lead? [y/N] ').strip().lower() != 'y':
                    report(f'nothing: not approved. {fid} stays {rec.get("status")}.', ok=False)
            parts = ['tech_lead']
            if needs_pm:
                if not agent and input(f'{fid} is a {rec.get("type")}: it needs the PM\'s approval too. Approve as PM as '
                                       f'well? [y/N] ').strip().lower() != 'y':
                    report(f'nothing: {fid} needs the PM\'s approval; not approved.', ok=False)
                parts.append('pm')
            new = text
            for part in parts:
                new, k = re.subn(rf'^(\s*{part}:\s*)\{{\s*by:\s*null,\s*at:\s*null\s*\}}', rf'\g<1>{{ by: "{who}", at: {today} }}',
                                 new, count=1, flags=re.M)
                if not k:
                    report(f'nothing: could not find approvals.{part} in {rel}.', ok=False)
            new = re.sub(r'^status:[ \t]*\S+', 'status: approved', new, count=1, flags=re.M)
            with open(path, 'w', encoding='utf-8') as f:
                f.write(new)
            sh(['git', 'add', rel, *extra], cwd=wt)
            sh(['git', 'commit', '--quiet', '-m', f"Approve {fid} v{rec.get('version', 1)} ({', '.join(parts)})",
                '-m', f'Approved by {who} on {today} with sdlc/run flc --approve' + (' --agent.' if agent else '.')], cwd=wt)
            sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
            cr = _await_head(plat, n, sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())
        _finish_bookkeeping(plat, cr, f"{cr['title']} (#{n})", wt, f'flc — {fid}',
                            f'sdlc/run flc {a.task} --approve' + (' --agent' if agent else ''))
    for r in opened:
        if r.get('id') == fid:
            r['status'] = 'merged'
            r.pop('worktree', None)
    save_state(a.task, st)
    sh(['git', 'branch', '-D', branch], check=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() != BASE or \
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False).returncode != 0:
        report(f"flc — {fid} is approved and merged to {BASE}; your checkout couldn't be pulled.",
               nxt=f'`git pull` on {BASE}, then `sdlc/run done {fid}` and `sdlc/run task {a.task}`', waiting='your pull')
    print(f'{fid} is approved and merged. Marking it done:', flush=True)
    os.execv(sys.executable, [sys.executable, os.path.abspath(__file__), 'done', fid, '--cr', str(n)] +
             (['--agent'] if agent else []))


def _step(task, label, args, log):
    """Run one sdlc/run step as its own process, log its start and finish, stream its output. Returns the exit code."""
    t0 = datetime.datetime.now()
    head = f"━━ [{t0:%H:%M:%S}] ▶ {label} — {task} — started"
    print('\n' + head, flush=True); log.write(head + '\n'); log.flush()
    p = subprocess.Popen([sys.executable, os.path.abspath(__file__), *args], cwd=ROOT, text=True,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    for line in p.stdout:
        sys.stdout.write(line); log.write(line)
    p.wait()
    t1 = datetime.datetime.now()
    mins, secs = divmod(int((t1 - t0).total_seconds()), 60)
    tail = f"━━ [{t1:%H:%M:%S}] {'✓' if p.returncode == 0 else '✗'} {label} — {task} — finished in {mins}m{secs:02d}s" \
           f"{'' if p.returncode == 0 else ' (step reported a problem)'}"
    print(tail, flush=True); log.write(tail + '\n'); log.flush()
    return p.returncode


def cmd_task(a):
    """Drive one task from wherever it is to done: start, implement, pr, review, merge, records, with fixes.
    Stops for: open questions still blocking after one round of the agent's own picks, human review or approval,
    escalation, repeated pipeline failures, and anything a step refuses."""
    t = need_task(a.task)
    if t.get('executor') == 'human':
        report(f'nothing: {a.task} is a human task; `sdlc/run start {a.task}` shows its runbook.', ok=False)
    os.makedirs(STATE_DIR, exist_ok=True)
    log_path = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.task.log')
    log = open(log_path, 'a', encoding='utf-8')
    log.write(f"\n=== sdlc/run task {a.task} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
    brief = autonomy_for(f'{PLAN_ID}/{a.task}')   # orchestrator card: Autonomous mode
    limits = {'picks': 2 if brief else 1, 'pipeline_fixes': 2, 'reruns': 1}
    if brief:
        print(f'{a.task}: autonomous run mode ({brief}): agents decide their questions, AI gates approve revisions and '
              f'fast-lane records; every decision goes to the digest.', flush=True)

    def run(label, args, refund=None):
        before = len((load_state(a.task) or {}).get('steps') or [])
        rc = _step(a.task, label, args, log)
        after = len((load_state(a.task) or {}).get('steps') or [])
        if rc != 0 and after == before and refund:   # the step recorded nothing (e.g. an agent error): give the try back
            st_r = load_state(a.task)
            st_r['auto'][refund] = max(0, st_r['auto'].get(refund, 0) - 1)
            save_state(a.task, st_r)
        if rc != 0 and after == before and args[0] not in ('rerun', 'merge', 'pr', 'review'):
            stop(f'task — {a.task}: {label} failed and changed nothing (see above).',
                 nxt=f'once the cause is gone, `sdlc/run task {a.task}` again: it resumes from the same step')
        return rc

    def stop(done, found=None, nxt=None, waiting='your decision', ok=False):
        # The same stop again, with nothing new since (PLAN-001/TASK-20 stopped 7 times on one report): say so, so
        # the next command is the answer, not another `sdlc/run task`.
        s = load_state(a.task) or {}
        out = s.get('last_agent_output')
        sig = [done, out, os.path.getmtime(out) if out and os.path.isfile(out) else None, len(s.get('steps') or [])]
        prev = s.get('last_stop') or {}
        if s and prev.get('sig') == sig:
            found = [f"the same stop as at {prev.get('at')}: nothing changed since. Running `sdlc/run task {a.task}` "
                     f"again won't move it; do what Next says first"] + (found or [])
        elif s:
            s['last_stop'] = {'sig': sig, 'at': datetime.datetime.now().strftime('%H:%M')}
            save_state(a.task, s)
        log.write(f'STOP: {done}\n'); log.close()
        report(done, found=found, nxt=nxt, waiting=waiting, ok=ok)

    answers = [x.strip() for x in a.answer or [] if x.strip()]
    if answers or a.message:   # the human's answers first (the fix step, S4), then the task goes on from there
        args = ['fix', a.task] + [y for x in answers for y in ('--answer', x)]
        args += (['--message', a.message] if a.message else []) + (['--no-post'] if a.no_post else []) + \
            (['--force'] if a.force else []) + (['--revise'] if a.revise else []) + \
            (['--no-revise'] if getattr(a, 'no_revise', False) else [])
        if run('S4 Fix — your answers (agent)', args) != 0 and (load_state(a.task) or {}).get('steps', [''])[-1] != 'S4':
            stop(f'task — {a.task}: the fix with your answers did not run (see above).')

    for _ in range(40):   # a safety bound on the number of steps, not a product limit
        st = load_state(a.task)
        if not st:
            if run('S1 Start', ['start', a.task]) != 0:
                stop(f'task — {a.task}: S1 Start was refused (see above).')
            continue
        auto = st.setdefault('auto', {'picks': 0, 'pipeline_fixes': 0, 'reruns': 0})
        last = st['steps'][-1]

        if last not in ('S1', 'S6', 'S7') and (_revisions(st, 'pending', 'open', 'merged') or
                                               _flcs(st, 'pending', 'open', 'merged')):
            if _flcs(st, 'pending'):   # an answer needs another component's change: the fast-lane agent drafts it
                run('Fast-lane change (fast-lane agent)', ['flc', a.task])
                continue
            if _flcs(st, 'open') and brief:
                r = _flcs(st, 'open')[0]
                if run(f"Fast-lane change {r['id']} — AI gate, merge, done", ['flc', a.task, '--approve', '--agent']) != 0:
                    stop(f"task — {a.task}: the AI gate did not approve {r['id']} (see above); it is yours to decide.",
                         found=[f"fast-lane change: {r['change_request']['url']}"],
                         nxt=f"review it, then `sdlc/run flc {a.task} --approve`; then `sdlc/run task {a.task}`",
                         waiting='your review and approval of the fast-lane change')
                continue
            if _flcs(st, 'open'):
                r = _flcs(st, 'open')[0]
                stop(f"task — {a.task}: waits for your approval of {r['id']}, drafted from the answer to {r['question']}.",
                     found=[f"fast-lane change: {r['change_request']['url']}"],
                     nxt=f"review it, then `sdlc/run flc {a.task} --approve` (merges it and marks it done); then "
                         f"`sdlc/run task {a.task}`", waiting='your review and approval of the fast-lane change')
            undone = [r for r in _flcs(st, 'merged') if _flc_status_on_disk(r['id']) != 'done']
            if undone and brief and not st.get('auto_done_tried', {}).get(undone[0]['id']):
                st.setdefault('auto_done_tried', {})[undone[0]['id']] = True
                save_state(a.task, st)
                sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
                run(f"Mark {undone[0]['id']} done (autonomous)", ['done', undone[0]['id'], '--agent'])
                continue
            if undone:
                stop(f"task — {a.task}: {undone[0]['id']} is merged but not marked done (or your checkout is behind).",
                     nxt=f"`git pull`, `sdlc/run done {undone[0]['id']}`, then `sdlc/run task {a.task}`",
                     waiting='the fast-lane record to be done')
            if _revisions(st, 'pending'):   # an answer needs new versions: the owning agents draft them
                run('Revision (design / test-design / planning agents)', ['revise', a.task])
                continue
            opened = _revisions(st, 'open')
            if opened and brief:
                r = opened[0]
                if run(f'Revision {_rev_label(r)} — AI gate', ['revise', a.task, '--approve', '--agent']) != 0:
                    stop(f"task — {a.task}: the AI gate did not approve {_rev_label(r)} (see above); it is yours to decide.",
                         found=[f"revision: {r['change_request']['url']}"],
                         nxt=f"review it, then `sdlc/run revise {a.task} --approve`; then `sdlc/run task {a.task}`",
                         waiting='your review and approval of the revision')
                continue
            if opened:
                r = opened[0]
                stop(f"task — {a.task}: waits for your approval of {_rev_label(r)}, drafted from the answer to "
                     f"{r['question']}.", found=[f"revision: {r['change_request']['url']}"],
                     nxt=f"review it, then `sdlc/run revise {a.task} --approve`; then `sdlc/run task {a.task}`",
                     waiting='your review and approval of the revision')
            todo = [r for r in _revisions(st, 'merged') if not r.get('applied')]
            ftodo = [r for r in _flcs(st, 'merged') if not r.get('applied')]
            if (todo or ftodo) and last in ('S2', 'S3', 'S4'):   # after a failed pipeline, its fix comes first
                parts = []
                if todo:
                    v = max(int(r['version']) for r in todo)
                    fresh = yaml.safe_load(open(PLAN_PATH, encoding='utf-8'))
                    if int(fresh.get('version') or 0) < v or fresh.get('status') != 'approved':
                        stop(f"task — {a.task}: {PLAN_ID} v{v} is merged, but your checkout has v{fresh.get('version')} "
                             f"({fresh.get('status')}).", nxt=f'`git pull` on {BASE}, then `sdlc/run task {a.task}`',
                             waiting='your pull')
                    others = sorted({f'{k} v{x}' for r in todo for k, x in (r.get('versions') or {}).items()
                                     if k != PLAN_ID})
                    parts.append(f"{', '.join(others + [f'{PLAN_ID} v{v}'])} {'are' if others else 'is'} approved and on "
                                 f"{BASE}, made from the answer to {', '.join(r['question'] for r in todo)}. Check this "
                                 f"task against {'them' if others else 'it'}: its tests, definition_of_done and depends_on" +
                                 (", and the changed Design sections it builds" if others else '') +
                                 "; change code or tests only where the new versions ask for it, and close the "
                                 "questions they answer.")
                if ftodo:
                    parts.append(f"{', '.join(sorted({r['id'] for r in ftodo}))} is done and on {BASE}: it resolves "
                                 f"{', '.join(r['question'] for r in ftodo)}. Close those questions in your report "
                                 f"(\"resolved by FLC-…\") and rerun what they blocked." +
                                 ''.join(f" The human decided, for that change: {d}." for d in
                                         dict.fromkeys(d for r in ftodo for d in r.get('decisions') or [])))
                label = ' and '.join(([f'{PLAN_ID} v{v}'] if todo else []) + sorted({r['id'] for r in ftodo}))
                msg = write_tmp(f"Merge {REMOTE}/{BASE} into this branch.\n\n" + '\n\n'.join(parts) +
                                "\n\nCommit, don't push, and end with your hand-over report (with the complete change "
                                "request description if it changed: the definition of done, the cases, the questions).")
                before = len(st['steps'])
                run(f'S4 Fix — bring {a.task} up to {label} (agent)', ['fix', a.task, '--message', msg, '--no-post', '--force'])
                os.unlink(msg)
                st2 = load_state(a.task)
                if len(st2['steps']) > before:
                    for r in (st2.get('revisions') or []) + (st2.get('flcs') or []):
                        if r.get('status') == 'merged':
                            r['applied'] = True
                    save_state(a.task, st2)
                continue

        if last == 'S1':
            run('S2 Implementation (agent)', ['implement', a.task])
            continue

        if last in ('S2', 'S4', 'S3-failed'):   # each of these leads to another agent round: is one any use?
            stop_on_outside_blockers(a.task, stop_fn=lambda done, **kw: stop(done.replace('nothing: ', 'task — '), **kw))

        if last in ('S2', 'S4'):
            status, open_q, blocking = _agent_status(st.get('last_agent_output'))
            # A question the agent may still decide itself gets one picks round. `partial` with no open question is
            # not one: agents reported it for checks they can't run locally (no Android SDK, tests against dev), and
            # the pipeline and the review judge the rest (PLAN-001/TASK-19, TASK-20).
            needs = status == 'blocked' or open_q
            if needs and auto['picks'] < limits['picks']:
                auto['picks'] += 1
                save_state(a.task, st)
                msg = write_tmp(PICKS_AUTO if brief else PICKS)
                run(f"S4 Fix — the agent decides its open questions (round {auto['picks']})",
                      ['fix', a.task, '--message', msg, '--no-post'], refund='picks')
                os.unlink(msg)
                continue
            if status == 'blocked' or (open_q and (blocking or status == 'partial')):
                stop(f'task — {a.task}: the agent still has blocking open questions after its own picks.',
                     found=[f"open: {', '.join(open_q)}" if open_q else 'no open question listed (hand-over blocked)',
                            f"its last report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}",
                            f'hand-over status: {status or "not stated"}'],
                     nxt=f'answer them: `sdlc/run task {a.task} --answer "Q-…: option …"` (one --answer per question, '
                         f'or --message <file>); it sends the answers, then goes on')
            if not st.get('change_request') and not changed_paths(st['worktree']):
                # Nothing to push (PLAN-001/TASK-48: the controls existed; only e2e runs against dev could prove the
                # case). S3 would only refuse; the proof is in the protected branch's pipeline runs.
                cases = ', '.join(t.get('tests') or []) or 'its cases'
                stop(f"task — {a.task}: the agent changed nothing (hand-over {status or 'without a status'}).",
                     found=([] if status == 'no_change' else
                            [f"the hand-over says {status or 'nothing'}, but the branch has no commits: treat it as "
                             f"no_change (nothing to change) only if its evidence shows that"]) +
                           [f"its report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}",
                            f"proof needed: {cases} passing in pipeline runs of {BASE} (post-deployment, nightly) "
                            f"that contain {sh(['git', 'rev-parse', '--short', 'HEAD'], cwd=st['worktree']).stdout.strip()}"],
                     nxt=f"when those runs have finished: if {cases} pass, `sdlc/run close {a.task} --evidence <run link> "
                         f"[--evidence …]`; if not, save the failure to a file and `sdlc/run task {a.task} --message <file>`",
                     waiting='the pipeline runs, then your decision')
            if status == 'partial':
                print(f'{a.task}: the hand-over says partial with no open question; the pipeline and the review '
                      f'decide whether anything is missing.', flush=True)
            if run('S3 Change request (local checks, push, pipeline)', ['pr', a.task]) != 0:
                st2 = load_state(a.task)
                if st2['steps'][-1] not in ('S3', 'S3-failed'):
                    stop(f'task — {a.task}: S3 could not run (see above).')
            continue

        if last == 'S3-failed':
            checks = (st.get('pipeline') or {}).get('checks') or []
            local = (st.get('last_failure') or {}).get('kind') == 'local check'
            runner = (not local) and runner_only(checks)
            if runner and auto['reruns'] < limits['reruns']:
                auto['reruns'] += 1
                save_state(a.task, st)
                run('Re-run of cancelled pipeline jobs', ['rerun', a.task])
                continue
            if auto['pipeline_fixes'] < limits['pipeline_fixes']:
                auto['pipeline_fixes'] += 1
                save_state(a.task, st)
                run(f"S4 Fix — {'local check' if local else 'pipeline'} failure (agent)", ['fix', a.task],
                    refund='pipeline_fixes')
                continue
            stop(f"task — {a.task}: the {'local checks' if local else 'pipeline'} still fail after "
                 f"{limits['pipeline_fixes']} fixes.", nxt=f'look at the failure; `sdlc/run fix {a.task}` or decide')

        if last == 'S3':
            auto['pipeline_fixes'] = 0
            save_state(a.task, st)
            # Questions first: a review of work that waits on an answer only repeats the question as a finding until
            # round 3 escalates (PLAN-001/TASK-14, TASK-16, TASK-20).
            _, open_q, blocking_q = _agent_status(st.get('last_agent_output'))
            if open_q and brief and not blocking_q:
                print(f"{a.task}: open, not blocking: {', '.join(open_q)}; the autonomous run reviews anyway (they are in "
                      f"the change request for the digest).", flush=True)
            elif open_q:
                stop(f'task — {a.task}: the agent\'s last report has open questions; answer them before the review.',
                     found=[f"open: {', '.join(open_q)}",
                            f"its last report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}"],
                     nxt=f'`sdlc/run task {a.task} --answer "Q-…: option …"` (one per question; it sends the answers, '
                         f'then goes on), or `sdlc/run review {a.task}` to review anyway')
            n = len(st.get('rounds') or []) + 1
            if run(f'S5 Review — round {n} (fresh agent)', ['review', a.task]) != 0 and \
                    load_state(a.task)['steps'][-1] != 'S5':
                stop(f'task — {a.task}: the review could not run (see above).')
            continue

        if last == 'S5':
            outcome = (st.get('rounds') or [{}])[-1].get('outcome')
            if outcome == 'changes_requested':
                run('S4 Fix — review findings (agent)', ['fix', a.task])
                continue
            if outcome == 'waiting':
                last_round = (st.get('rounds') or [{}])[-1]
                rtext = open(last_round['file'], encoding='utf-8').read() \
                    if last_round.get('file') and os.path.isfile(last_round['file']) else ''
                waited_arts = _waited_artifacts(rtext)
                newer = []   # (artifact, version seen, version now) for each artifact the review waits on
                for art, _, _ in waited_arts:
                    seen = _round_artifact_version(last_round, art)
                    v, status = _artifact_now(art)
                    if seen is not None and v is not None and status == 'approved' and int(v) > seen:
                        newer.append((art, seen, int(v)))
                if waited_arts and len(newer) == len(waited_arts) and not _waited_questions(a.task, rtext):
                    what = ', '.join(f'{art} v{v} (the review saw v{seen})' for art, seen, v in newer)
                    blocks = ', '.join(f for _, fs, _ in waited_arts for f in fs)
                    msg = write_tmp(
                        f"Approved and on {BASE} since the last review (round {last_round.get('n')}): {what}. That review "
                        f"waited on them ({blocks}).\n\n"
                        f"Merge {REMOTE}/{BASE} into this branch. Then check this task against the new versions: for the "
                        f"Plan, its tests, definition_of_done and depends_on; for another artifact, what the findings "
                        f"name. Change the code or tests only where the new versions ask for it, and address the "
                        f"review's other open findings. Commit, don't push, and end with your hand-over report.")
                    rc = run(f"S4 Fix — {', '.join(f'{art} v{v}' for art, _, v in newer)} approved (agent)",
                             ['fix', a.task, '--message', msg, '--no-post'])
                    os.unlink(msg)
                    if rc != 0 and load_state(a.task)['steps'][-1] == 'S5':
                        stop(f'task — {a.task}: the fix step for the new artifact versions did not run (see above).')
                    continue
                waited, nxt, waiting = _waiting_report(a.task, (st.get('rounds') or [{}])[-1].get('file'))
                if brief and auto['picks'] < limits['picks']:   # no human to ask: the agent decides what the review waits on
                    auto['picks'] += 1
                    save_state(a.task, st)
                    msg = write_tmp(PICKS_AUTO + '\n\nThe last review waits on these (its findings with `waits_on`):\n' +
                                    '\n'.join(f'- {w}' for w in waited))
                    run(f"S4 Fix — the agent decides what the review waits on (round {auto['picks']})",
                        ['fix', a.task, '--message', msg, '--no-post'], refund='picks')
                    os.unlink(msg)
                    continue
                stop(f'task — {a.task}: the review waits on answers only a human can give (findings with `waits_on`).',
                     found=waited, nxt=nxt, waiting=waiting)
            if outcome == 'escalated':
                stop(f'task — {a.task}: escalated after {_counted_rounds(st.get("rounds") or [])} review rounds.',
                     nxt=f'review {st["change_request"]["url"]}; then `sdlc/run merge {a.task} --approve`, or one more '
                         f'round with your diagnosis: `sdlc/run task {a.task} --message <file>`')
            if outcome != 'approved':
                stop(f'task — {a.task}: the review outcome is {outcome!r}.')
            if run('S6 Merge', ['merge', a.task]) != 0:
                if 'S6' not in load_state(a.task)['steps']:
                    stop(f'task — {a.task}: approved by the AI review; it waits for YOUR review and approval.',
                         found=[f"change request: {st['change_request']['url']}",
                                f"review mode: {st.get('review_mode')}"],
                         nxt=f'review it, then `sdlc/run merge {a.task} --approve [--minutes M]` and '
                             f'`sdlc/run task {a.task}` to finish (records)',
                         waiting='your review and approval')
            continue

        if last == 'S6':
            if run('S7 Records (review rounds + usage)', ['records', a.task]) != 0:
                stop(f'task — {a.task}: records did not finish (see above).',
                     nxt=f'`sdlc/run task {a.task}` again: records resumes')
            continue

        if last == 'S7':
            stop(f"task — {a.task} is done: merged, review rounds and usage on {BASE}.",
                 found=[f'full log: {os.path.relpath(log_path, ROOT)}',
                        'usage per task: `python3 sdlc/tools/usage_report.py <Brief>`'],
                 nxt='`git pull`, then `sdlc/run status`', waiting='your start signal for the next task', ok=True)
        stop(f'task — {a.task}: unexpected state {last}.')
    stop(f'task — {a.task}: too many steps; stopped as a safety measure.')


# ---------------------------------------------------------------- wave (one start signal for a Plan wave)
def _waves():
    """Task -> wave: 1 + the highest wave among its dependencies (as in the Plan view; render_plan.py)."""
    w = {}

    def f(n):
        if n not in w:
            w[n] = 1 + max((f(d) for d in TASKS[n].get('depends_on') or []), default=0)
        return w[n]
    for n in TASKS:
        f(n)
    return w


def cmd_wave(a):
    """Every ready agent task of one Plan wave, on one start signal. Test tasks go in groups of up to `parallel.max`:
    `start` one after another, `implement` for the whole group at once, then `sdlc/run task` finishes each one, one at
    a time (pr, review, merge and records never overlap). Other tasks run with `sdlc/run task`, one at a time.
    Stops where `sdlc/run task` stops; run it again to continue."""
    if PLAN.get('status') != 'approved':
        report(f'nothing: {PLAN_ID} is {PLAN.get("status")}; tasks start only from an approved Plan.', ok=False)
    waves = _waves()
    merged = merged_tasks()
    opened = open_tasks(merged)
    if a.wave == 'next':
        left = [waves[t] for t, d in TASKS.items() if d.get('executor') != 'human' and t not in merged]
        if not left:
            report(f'nothing: every agent task of {PLAN_ID} is merged.', ok=True)
        n = min(left)
    elif a.wave.isdigit():
        n = int(a.wave)
    else:
        report(f'nothing: the wave is a number or `next`, not {a.wave!r}.', ok=False)
    in_wave = [t for t in TASKS if waves[t] == n]
    if a.tasks:
        want = [x.strip() for x in a.tasks.split(',') if x.strip()]
        bad = [x for x in want if x not in in_wave]
        if bad:
            report(f"nothing: {', '.join(bad)} not in wave {n} (wave {n}: {', '.join(in_wave)}).", ok=False)
        in_wave = want
    order = {t: i for i, t in enumerate(TASKS)}
    done_ = [t for t in in_wave if t in merged]
    human = [t for t in in_wave if t not in merged and TASKS[t].get('executor') == 'human']
    blocked = [(t, [d for d in TASKS[t].get('depends_on') or [] if d not in merged]) for t in in_wave
               if t not in merged and t not in human and any(d not in merged for d in TASKS[t].get('depends_on') or [])]
    ready = [t for t in in_wave if t not in merged and t not in human and t not in dict(blocked)]
    # open tasks first (they hold max_parallel), then test tasks, then plan order
    ready.sort(key=lambda t: (t not in opened, role_for(TASKS[t]) != 'implementation-test', order[t]))

    par = CFG.get('parallel') or {}
    roles = set(par.get('roles') or ['implementation-test'])
    others = [t for t in opened if t not in in_wave]
    # parked: open tasks of this wave waiting for another component's change (an FLC); they hold a slot, nothing more
    parked = {t: _outside_blockers(t) for t in ready if t in opened}
    parked = {t: b for t, b in parked.items() if b}
    ready = [t for t in ready if t not in parked]
    max_open = int(CFG['settings'].get('max_parallel', 1))
    want = 1 if a.no_parallel else int(par.get('max', 1))
    pmax = min(want, max_open - len(others) - len(parked))
    par_cfg = {'roles': roles, 'max': pmax, 'want': want, 'max_open': max_open, 'held': len(others),
               'allow_overlap': bool(par.get('allow_overlap'))}
    groups = _wave_groups([t for t in ready if t not in opened], par_cfg)

    print(f"{PLAN_ID} v{PLAN.get('version')} — wave {n}")
    print(f"  merged:  {', '.join(done_) or '-'}")
    print(f"  ready:   {', '.join(ready) or '-'}")
    for t, deps in blocked:
        print(f"  blocked: {t} (waits for {', '.join(deps)})")
    if human:
        print(f"  human:   {', '.join(human)} — not started by wave; `sdlc/run start <task>` shows the runbook")
    if others:
        print(f"  open outside this wave: {', '.join(others)} (they count against max_parallel)")
    for t, bl in parked.items():
        print(f"  parked:  {t} — " + '; '.join(_blocker_text(q, c, f, st) for q, c, f, st in bl) +
              " (skipped; it still holds a max_parallel slot)")
    if [t for t in ready if t in opened]:
        print(f"  already open, continued first: {', '.join(t for t in ready if t in opened)}")
    if want > 1 and pmax < want:
        print(f"  note: only {max(pmax, 1)} agent(s) at once: max_parallel {max_open} minus {len(others) + len(parked)} "
              f"open task(s). For {want} at once, set settings.max_parallel to {want + len(others) + len(parked)}.")
    print(f"  test agents in parallel, up to {pmax} at once: " +
          ('; '.join(', '.join(g) for g in groups) if groups else '- (none)'))
    print(f"  then each task with `sdlc/run task`, one at a time (pr, review, merge, records never overlap)")
    if a.dry_run:
        report(f'dry run of wave {n}: nothing started.', nxt=f'`sdlc/run wave {n}` to run it', ok=True)
    if not ready:
        report(f'nothing ready in wave {n}.', waiting=('the parked tasks\' blockers' if parked else
                                                       'the blocked tasks\' dependencies' if blocked else
                                                       'the human tasks' if human else None),
               ok=not (blocked or parked))

    lock = os.path.join(ROOT, '.sdlc', 'wave.lock')
    os.makedirs(os.path.dirname(lock), exist_ok=True)
    try:
        fd = os.open(lock, os.O_CREAT | os.O_EXCL | os.O_WRONLY)
    except FileExistsError:
        report(f'nothing: another wave is running ({open(lock).read().strip()}).',
               found=[f'if it is not, delete {os.path.relpath(lock, ROOT)}'], ok=False)
    os.write(fd, f'pid {os.getpid()}, wave {n}, since {datetime.datetime.now():%H:%M}\n'.encode()); os.close(fd)
    os.makedirs(STATE_DIR, exist_ok=True)
    log_path = os.path.join(STATE_DIR, f'{PLAN_ID}-wave-{n}.log')
    log = open(log_path, 'a', encoding='utf-8')
    log.write(f"\n=== sdlc/run wave {n} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
    try:
        _wave_run(n, ready, par_cfg, log, log_path, list(parked))
    finally:
        log.close()
        os.unlink(lock)


def _wave_groups(unstarted, par):
    """Groups of not-yet-started tasks whose agents run together: up to par['max'] tasks of the parallel roles,
    with no shared components unless allow_overlap. Groups of one are left out (they run as normal tasks)."""
    pool = [t for t in unstarted if role_for(TASKS[t]) in par['roles']]
    groups = []
    while pool and par['max'] > 1:
        g = []
        for t in list(pool):
            if len(g) < par['max'] and (par['allow_overlap'] or not any(
                    set(TASKS[t].get('components') or []) & set(TASKS[x].get('components') or []) for x in g)):
                g.append(t); pool.remove(t)
        if len(g) < 2:
            break
        groups.append(g)
    return groups


def _blocker_text(qid, comps, fid, fst):
    return (f"{PLAN_ID}/{qid} needs a change in {', '.join(comps)}" +
            (f", {fid} is {fst} (needs `done`)" if fid else ', no FLC resolves it yet'))


def _park_reasons(t):
    """Why an open task of a wave is parked: another component's change (FLC) or a revision waiting for approval."""
    st = load_state(t)
    if not st:
        return []
    pending = {r['question'] for r in _flcs(st, 'pending')}
    waits = _flc_waits(t)
    tracked = {r['question'] for r in _flcs(st, 'open', 'merged')}
    return [_blocker_text(*b) for b in _outside_blockers(t) if b[0] not in pending | tracked] + waits + _revision_waits(t)


def _wave_run(n, ready, par, log, log_path, parked):
    """Open tasks first (one at a time, `sdlc/run task`); then, while two or more test tasks are waiting, start the
    next group and run its agents in parallel; every task is then finished one at a time with `sdlc/run task`.
    So at most par['max'] tasks of the wave are open at once."""
    def note(msg):
        line = f"━━ [{datetime.datetime.now():%H:%M:%S}] {msg}"
        print(line, flush=True); log.write(line + '\n'); log.flush()

    queue = list(ready)
    parked = list(parked)
    while queue:
        open_now = [t for t in queue if load_state(t)]
        par['max'] = min(par['want'], par['max_open'] - par['held'] - len(parked))
        group = [] if open_now else (_wave_groups(queue, par) or [[]])[0]
        if group:
            for t in group:                      # S1 one after another: worktrees and packets come from one checkout
                if _step(t, 'S1 Start', ['start', t], log) != 0:
                    report(f'wave {n}: S1 Start of {t} was refused (see above).', waiting='your decision', ok=False)
            logs = {t: os.path.join(STATE_DIR, f'{PLAN_ID}-{t}.wave-implement.log') for t in group}

            def implement(t):
                note(f'▶ S2 Implementation (agent) — {t} — started, in parallel (output: {os.path.relpath(logs[t], ROOT)})')
                t0 = datetime.datetime.now()
                with open(logs[t], 'w', encoding='utf-8') as f:
                    rc = subprocess.run([sys.executable, os.path.abspath(__file__), 'implement', t], cwd=ROOT,
                                        text=True, stdout=f, stderr=subprocess.STDOUT).returncode
                mins, secs = divmod(int((datetime.datetime.now() - t0).total_seconds()), 60)
                note(f"{'✓' if rc == 0 else '✗'} S2 Implementation (agent) — {t} — finished in {mins}m{secs:02d}s"
                     f"{'' if rc == 0 else ' (step reported a problem; `sdlc/run task` handles it next)'}")
                return rc
            with ThreadPoolExecutor(max_workers=len(group)) as pool:
                list(pool.map(implement, group))
            for t in group:
                lines = open(logs[t], encoding='utf-8').read().rstrip().splitlines()
                at = max((i for i, l in enumerate(lines) if l.startswith('=' * 72)), default=len(lines))
                print(f'\n----- {t}: implement report -----\n' + '\n'.join(lines[max(0, at - 1):]))
            continue
        t = open_now[0] if open_now else queue[0]
        bl = _park_reasons(t)
        if bl:                                   # waits for another component's change or a Plan revision: park it
            note(f'⏸ {t} parked — ' + '; '.join(bl))
            parked.append(t); queue.remove(t)
            continue
        if _step(t, 'task', ['task', t], log) != 0:
            if _park_reasons(t):                 # it stopped for another component's change or a revision: park it
                note(f'⏸ {t} parked — ' + '; '.join(_park_reasons(t)))
                parked.append(t); queue.remove(t)
                continue
            report(f'wave {n}: stopped at {t} (see its report above). Tasks before it in this wave are done.',
                   found=[f'wave log: {os.path.relpath(log_path, ROOT)}'],
                   nxt=f'deal with {t}; then `sdlc/run wave {n}` continues with it', waiting='your decision', ok=False)
        queue.remove(t)
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
            if p.returncode != 0:
                note(f'note: `git pull --ff-only` failed; the wave goes on (worktrees start from {REMOTE}/{BASE}): '
                     + ((p.stderr or p.stdout).strip().splitlines() or ['no output'])[0])
    finished = [t for t in ready if t not in parked]
    if parked:
        report(f"wave {n}: {', '.join(finished) or 'no task'} merged, with their records; parked: {', '.join(parked)}.",
               found=[f'{t}: ' + '; '.join(_park_reasons(t)) for t in parked] +
                     [f'wave log: {os.path.relpath(log_path, ROOT)}'],
               nxt=f'finish the blocking change(s); then `sdlc/run wave {n}` continues the parked task(s)',
               waiting='the other components\' changes', ok=True)
    report(f"wave {n}: {', '.join(finished)} merged, with their records.",
           found=[f'wave log: {os.path.relpath(log_path, ROOT)}'],
           nxt='`sdlc/run wave next --dry-run`', waiting='your start signal for the next wave', ok=True)


# ---------------------------------------------------------------- autonomous run mode (sdlc/design/autonomy.md)
AUTO = CFG.get('autonomy') or {}
AI_GATE_TYPES = ('DES', 'TST', 'PLAN', 'FLC')   # BRF, SPEC, UXD, CON and PI gates are always human
AUTO_DIR = os.path.join(ROOT, '.sdlc', 'auto')
GATE_DIR = os.path.join(ROOT, '.sdlc', 'gates')
GATE_ROLE = 'gate-reviewer'
# artifact type → (author's card, template, usage phase, the human the gate stands in for)
GATE_FOR = {'DES': ('design', 'design.md', 'design', 'tech_lead'), 'TST': ('test-design', 'test.yaml', 'test_design', 'tech_lead'),
            'PLAN': ('planning', 'plan.yaml', 'planning', 'tech_lead'), 'FLC': ('fastlane', 'fastlane.yaml', 'fastlane', 'tech_lead')}
_GATE = None   # while the AI gate approves: {'items': {n: bool}, 'approve': bool}; otherwise the human answers (input)


def autonomy_for(subject):
    """The Brief `subject` belongs to when the autonomous run mode is on for it (run.yaml → autonomy), else None."""
    if str(AUTO.get('mode') or 'supervised') != 'autonomous':
        return None
    try:
        b = brief_of(ROOT, subject)
    except LookupError:
        return None
    return b if b in (AUTO.get('briefs') or []) else None


def ai_gate_allowed(aid, subject=None):
    """The Brief whose autonomous run lets the AI gate approve `aid`, or None (a human gate)."""
    kind = aid.split('-')[0]
    if kind not in AI_GATE_TYPES or kind in (AUTO.get('human_gates') or []):
        return None
    return autonomy_for(subject or aid)


def _ask(prompt, n=None):
    """input() at the human gate; the AI gate's verdict while _GATE is set (n: the checklist item's number)."""
    if _GATE is None:
        return input(prompt)
    ok = _GATE['approve'] if n is None else bool(_GATE['items'].get(n))
    print(prompt + ('y' if ok else 'n') + '   (AI gate)')
    return 'y' if ok else 'n'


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
    """Append entries ({kind, subject, text, link}) to the Brief's digest in checkout `root`. Returns the file's path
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
                                            'link': e.get('link'), 'status': 'to_confirm'})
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
    of a change request description."""
    out, inside, label = [], False, ''
    for line in body.splitlines():
        h = re.match(r'^\s*(?:#+\s*|\*\*)(.*?)(?:\*\*)?\s*:?\s*$', line)
        if h and line.strip() and (line.lstrip().startswith('#') or line.strip().startswith('**')):
            inside = bool(re.search(r'decided by', h.group(1), re.I))
            label = 'standing answer' if re.search(r'standing answer', h.group(1), re.I) else 'agent'
            continue
        if inside and re.match(r'^\s*(?:[-*]|\d+\.)\s+\S', line):
            out.append(f"({label}) " + re.sub(r'^\s*(?:[-*]|\d+\.)\s+', '', line).strip())
        elif inside and out and line.startswith('  ') and line.strip():
            out[-1] += ' ' + line.strip()
    return out


def cmd_digest(a):
    """List the digest's entries to confirm; record the human's confirmations and overturns (one change request)."""
    rel = os.path.join('sdlc', 'autonomy', f'{a.brief}.yaml')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    shown = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}'], check=False)
    d = yaml.safe_load(shown.stdout) if shown.returncode == 0 else None
    entries = (d or {}).get('entries') or []
    todo = [e for e in entries if e.get('status') == 'to_confirm']
    if not (a.confirm or a.overturn):
        for e in todo:
            print(f"{e['id']:5} {e['kind']:13} {e['subject']}\n      {e['text']}" + (f"\n      {e['link']}" if e.get('link') else ''))
        report(f"digest — {a.brief}: {len(todo)} to confirm, "
               f"{len([e for e in entries if e.get('status') == 'confirmed'])} confirmed, "
               f"{len([e for e in entries if e.get('status') == 'overturned'])} overturned ({REMOTE}/{BASE}:{rel}).",
               nxt=(f'`sdlc/run digest {a.brief} --confirm all` (or --confirm D-1,D-2), and '
                    f'`--overturn D-n --message <file with your answer>` for any you disagree with') if todo else None,
               waiting='your confirmations' if todo else None)
    ids = [e['id'] for e in todo] if a.confirm == 'all' else [x.strip() for x in (a.confirm or '').split(',') if x.strip()]
    if a.overturn and not a.message:
        report('nothing: --overturn needs --message <file> with your answer.', ok=False)
    unknown = [x for x in ids + ([a.overturn] if a.overturn else []) if x not in {e['id'] for e in todo}]
    if unknown:
        report(f"nothing: {', '.join(unknown)} not in the digest's entries to confirm.", ok=False)
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
    branch = f"digest/{a.brief}-{datetime.datetime.now():%Y%m%d-%H%M%S}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    over = None
    for e in d['entries']:
        if e['id'] in ids:
            e.update(status='confirmed', by=who, decided_at=now)
        if e['id'] == a.overturn:
            e.update(status='overturned', by=who, decided_at=now,
                     answer=re.sub(r'\s+', ' ', open(a.message, encoding='utf-8').read()).strip())
            over = e
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(DIGEST_HEADER + yaml.safe_dump(d, sort_keys=False, allow_unicode=True, width=120))
    what = ', '.join(x for x in [f"confirm {', '.join(ids)}" if ids else '', f'overturn {a.overturn}' if over else ''] if x)
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Digest {a.brief}: {what}', '-m', f'By {who} with sdlc/run digest.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    plat = platform()
    body = write_tmp(f"**{who}** reviews the autonomous run's digest of {a.brief}: {what}.\n\nOpened by `sdlc/run digest`.\n")
    cr = plat.open_change_request(branch, BASE, f'Digest {a.brief}: {what}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Digest {a.brief}: {what} (#{cr['number']})", wt, f'digest — {a.brief}',
                              f'sdlc/run digest {a.brief}')
    sh(['git', 'branch', '-D', branch], check=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    nxt = None
    if over:
        m = re.match(r'(PLAN-\d{3})/(TASK-\d+)$', str(over.get('subject')))
        if over['kind'] == 'decision' and m:
            nxt = (f"your answer acts like any answer: if {m.group(2)} isn't merged yet, `sdlc/run task {m.group(2)} --answer "
                   f"\"<question id>: <your answer>\"`; if it is, a fast-lane change (an FLC record, then `sdlc/run flc FLC-nnn`)")
        elif over['kind'] == 'gate_approval':
            nxt = (f"a new version of {over['subject'].split()[0]}: raise it as an answer that changes it (`sdlc/run task "
                   f"TASK-n --answer … --revise`), or draft the version by hand and approve it")
        else:
            nxt = 'a fast-lane change (an FLC record, then `sdlc/run flc FLC-nnn`)'
    report(f"digest — {a.brief}: {what}; merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=nxt, waiting='your next command')


# ---- the AI gate
def _gate(aid, rel, wt, meta, text, parts=None, subject=None):
    """One AI gate round on `rel` in worktree `wt`: the gate-review agent writes its record (and nothing else). Returns
    (record, local record path, checklist items, {n: verdict}). A record that breaks the card's rules counts as
    `needs_human`."""
    kind = aid.split('-')[0]
    card, tmpl, phase, stands = GATE_FOR[kind]
    if kind == 'TST':
        stands = 'pm' if parts == ['cases'] else 'tech_lead' if parts == ['strategy'] else 'tech_lead_and_pm'
    version = meta.get('version', 1)
    sfx = f"-{'-'.join(parts)}" if parts else ''
    os.makedirs(GATE_DIR, exist_ok=True)
    rnd = len(glob.glob(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}-r*.yaml'))) + 1
    name = f'{aid}-v{version}{sfx}-r{rnd}.yaml'
    out_rel = os.path.join('.sdlc', 'gate', name)   # inside the worktree; .sdlc/ is ignored by git
    os.makedirs(os.path.join(wt, '.sdlc', 'gate'), exist_ok=True)
    items = [l[6:] for l in re.findall(r'^- \[ \] .*$', text, re.M)]
    parents = [f"{p['id']} v{p.get('version')}: `{os.path.relpath(_artifact_file(p['id'], wt) or p['id'], wt)}`"
               for p in meta.get('parents') or []]
    earlier = sorted(glob.glob(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}-r*.yaml')))
    packet = f"""# Gate packet — {aid} v{version}{(' (' + ', '.join(parts) + ')') if parts else ''}

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/{GATE_ROLE}.md`. You are the AI gate of the autonomous
run mode, standing in for: {stands}.

- artifact: `{rel}` ({aid}, version {version}, status {meta.get('status')}){(', approving the part(s): ' + ', '.join(parts)) if parts else ''}
- author's role card: `sdlc/agents/{card}.md`; template: `sdlc/templates/{tmpl}`; rules: `sdlc/conventions.md`
  (the {kind} rules, and the Gates table)
- parents: {'; '.join(parents) or '-'}
- constitution: `sdlc/constitution.md`; components that always need human review: `sdlc/scope.yaml`
{f"- its change: run `git diff {REMOTE}/{BASE}...HEAD` in your checkout (a fast-lane record and its change are judged together)" if kind == 'FLC' else ''}
- validators: `sdlc/run` ran them on this version and they passed (open questions, parents, sdlc-validate.sh)
- earlier gate rounds of this version: {', '.join('`' + os.path.relpath(e, ROOT) + '`' for e in earlier) or 'none'}

Approval checklist, numbered (copy each item into your record's `checklist`, in this order):
{chr(10).join(f'{i}. {t}' for i, t in enumerate(items, 1)) or '(this artifact has no checklist items: judge it on the rules)'}

Write your gate record to `{out_rel}` (relative to your working directory), filled per `sdlc/templates/gate.yaml`, with
id `GATE-{aid}-v{version}{sfx}-r{rnd}`, round {rnd}. Change no other file, commit nothing. End with one line:
`outcome: approve | changes_requested | needs_human`.
"""
    pfile = write_tmp(packet)
    h = hashlib.sha256(packet.encode('utf-8')).hexdigest()
    run_agent({'worktree': wt}, aid, phase, f'{GATE_ROLE}@{card_version(GATE_ROLE)}', f'gate-{name[:-5]}', packet=pfile,
              packet_hash=h, subject=subject or aid, step=f'AI gate — {aid} v{version}',
              rerun='the same command')
    os.unlink(pfile)
    problems = []
    dirty = [l for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines()
             if l.strip() and not l[3:].startswith('.sdlc/')]
    if dirty:
        sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
        sh(['git', 'clean', '-fdq', '--exclude=.sdlc'], cwd=wt)
        problems.append('the gate agent changed files: ' + ', '.join(l[3:] for l in dirty[:5]))
    rec_path = os.path.join(wt, out_rel)
    try:
        rec = yaml.safe_load(open(rec_path, encoding='utf-8')) if os.path.isfile(rec_path) else None
    except yaml.YAMLError:
        rec = None
    if not isinstance(rec, dict) or rec.get('outcome') not in ('approve', 'changes_requested', 'needs_human'):
        problems.append('no valid gate record (outcome approve | changes_requested | needs_human)')
        rec = rec if isinstance(rec, dict) else {}
    verdicts = {}
    for c in rec.get('checklist') or []:
        if isinstance(c, dict) and str(c.get('n', '')).isdigit():
            verdicts[int(c['n'])] = c.get('verdict') is True
    heavy = [f for f in rec.get('findings') or [] if isinstance(f, dict) and f.get('severity') in ('blocking', 'major')]
    if rec.get('outcome') == 'approve':
        if any(not verdicts.get(i) for i in range(1, len(items) + 1)):
            problems.append('approve with a checklist item not ticked (or missing)')
        if heavy:
            problems.append(f'approve with {len(heavy)} blocking or major finding(s)')
    if problems:
        rec = {**rec, 'outcome': 'needs_human', 'needs_human': {'who': stands, 'decide': '; '.join(problems)}}
    local = os.path.join(GATE_DIR, name)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(yaml.safe_dump(rec, sort_keys=False, allow_unicode=True, width=120))
    with open(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}.last.yaml'), 'w', encoding='utf-8') as f:
        yaml.safe_dump({'outcome': rec['outcome'], 'round': rnd, 'record': os.path.relpath(local, ROOT)}, f)
    return rec, local, items, verdicts


def _gate_findings_text(rec):
    out = [f"{f.get('id', '?')} [{f.get('severity', '?')}] {f.get('where', '')}: {f.get('text', '')}" +
           (f" — fix: {f['fix']}" if f.get('fix') else '') for f in rec.get('findings') or [] if isinstance(f, dict)]
    if rec.get('needs_human'):
        out.append(f"needs {rec['needs_human'].get('who')}: {rec['needs_human'].get('decide')}")
    return out


def _gate_approve(aid, rel, wt, meta, text, today, parts=None, subject=None, write=True):
    """The AI gate in the human's place: one gate round, then the approval written as the human's would be (`write`).
    Returns (new text or None, files to commit relative to wt, approver). Stops the command unless the gate approves."""
    global _GATE
    brief = ai_gate_allowed(aid, subject)
    if not brief:
        report(f'nothing: {aid} has a human gate here.', ok=False)
    rec, local, items, verdicts = _gate(aid, rel, wt, meta, text, parts, subject)
    version = meta.get('version', 1)
    if rec['outcome'] != 'approve':
        report(f"nothing: the AI gate did not approve {aid} v{version}: {rec['outcome']}.",
               found=[rec.get('summary') or '(no summary)'] + _gate_findings_text(rec) +
                     [f'gate record: {os.path.relpath(local, ROOT)}'],
               nxt=('the drafting agent fixes the findings: `sdlc/run auto` does it (at most autonomy.max_gate_rounds), '
                    'or `sdlc/run draft <step> <Brief> --findings ' + os.path.relpath(local, ROOT) + '`'
                    if rec['outcome'] == 'changes_requested' else
                    f"decide it yourself: `sdlc/run approve {aid}` (or answer what it asks)"),
               waiting='the author\'s fix' if rec['outcome'] == 'changes_requested' else 'your decision', ok=False)
    model = (CFG.get('models') or {}).get(GATE_ROLE) or 'default model'
    who = f'AI gate ({GATE_ROLE}@{card_version(GATE_ROLE)}, {model})'
    new = None
    if write:
        _GATE = {'items': verdicts, 'approve': True}
        try:
            new = _approved_text(aid, rel, meta, text, who, today, parts)
        finally:
            _GATE = None
    gate_rel = os.path.join('sdlc', 'reviews', 'gates', os.path.basename(local))
    os.makedirs(os.path.dirname(os.path.join(wt, gate_rel)), exist_ok=True)
    with open(os.path.join(wt, gate_rel), 'w', encoding='utf-8') as f:
        f.write(open(local, encoding='utf-8').read())
    dig = _digest_add(wt, brief, [{'kind': 'gate_approval', 'link': gate_rel,
                                   'subject': f"{aid} v{version}" + (f" ({', '.join(parts)})" if parts else ''),
                                   'text': f"approved by the AI gate in place of the {GATE_FOR[aid.split('-')[0]][3]}: "
                                           f"{rec.get('summary') or ''}"}])
    return new, [gate_rel, dig], who


# ---- draft: steps 2–4 by their agents
STEP_KIND = {'spec': 'SPEC', 'design': 'DES', 'test-design': 'TST', 'plan': 'PLAN'}
STEP_ROLE = {'spec': 'spec', 'design': 'design', 'test-design': 'test-design', 'plan': 'planning'}
STEP_PHASE = {'spec': 'spec', 'design': 'design', 'test-design': 'test_design', 'plan': 'planning'}
ART_RE = re.compile(r'^(SPEC|DES|TST|UXD|PLAN)-(\d{3})\.(md|yaml)$')


def _chain(brief, root=None):
    """The Brief's artifacts, following `parents`: {'BRF': (id, meta), 'SPEC': …, 'DES', 'TST', 'UXD', 'PLAN'} (the
    highest number when there are several; missing types are absent)."""
    root = root or ROOT
    arts = {}
    for p in glob.glob(os.path.join(root, 'sdlc', 'artifacts', '**', '*.*'), recursive=True):
        m = ART_RE.match(os.path.basename(p))
        if m:
            arts[os.path.basename(p).rsplit('.', 1)[0]] = _artifact_meta(p)[0] or {}
    bp = _artifact_file(brief, root)
    out = {'BRF': (brief, _artifact_meta(bp)[0] if bp else {})}

    def child(kind, parent):
        ids = [i for i, m in arts.items() if i.startswith(kind + '-') and
               parent in [str(p.get('id')) for p in m.get('parents') or [] if isinstance(p, dict)]]
        return max(ids, key=lambda i: int(i.split('-')[1])) if ids else None
    spec = child('SPEC', brief)
    if spec:
        out['SPEC'] = (spec, arts[spec])
        for kind in ('DES', 'TST', 'UXD'):
            c = child(kind, spec)
            if c:
                out[kind] = (c, arts[c])
        if 'DES' in out:
            plan = child('PLAN', out['DES'][0])
            if plan:
                out['PLAN'] = (plan, arts[plan])
    return out


def _next_id(kind, root=None):
    nums = [int(ART_RE.match(os.path.basename(p)).group(2))
            for p in glob.glob(os.path.join(root or ROOT, 'sdlc', 'artifacts', '**', f'{kind}-*.*'), recursive=True)
            if ART_RE.match(os.path.basename(p))]
    return f'{kind}-{max(nums or [0]) + 1:03d}'


def _approved(meta, part=None):
    if part:
        return bool(((meta.get('approvals') or {}).get(part) or {}).get('by'))
    return meta.get('status') == 'approved'


def _draft_checks(step, target, folder, wt, chain, part=None):
    """The step's checker, links and (for a Plan) the validators, in worktree `wt`. Returns a list of failures."""
    tools = os.path.join(wt, 'sdlc', 'tools')
    d = os.path.join(wt, folder)
    spec = chain.get('SPEC', (None,))[0]
    cmds = []
    if step == 'spec':
        cmds = [['check_spec.py', f'{d}/{target}.md', '--root', wt], ['check_supersedes.py', f'{d}/{target}.md']]
    elif step == 'design':
        cat = sorted(p for p in glob.glob(f'{d}/{target}-*.yaml') if not p.endswith('.openapi.yaml'))
        cmds = [['check_design.py', f'{d}/{target}.md', f'{d}/{spec}.md', f'{d}/{target}.openapi.yaml', *cat]]
    elif step == 'test-design':
        cmds = [['check_test.py', f'{d}/{target}.yaml', f'{d}/{spec}.md'] + (['--part', 'cases'] if part == 'cases' else [])]
    elif step == 'plan':
        des, tst = chain['DES'][0], chain['TST'][0]
        cmds = [['check_plan.py', f'{d}/{target}.yaml', f'{d}/{spec}.md', f'{d}/{des}.md', f'{d}/{des}.openapi.yaml',
                 f'{d}/{tst}.yaml'], ['render_plan.py', f'{d}/{target}.yaml']]
    fails = []
    for c in cmds:
        p = subprocess.run([sys.executable, os.path.join(tools, c[0]), *c[1:]], cwd=d, capture_output=True, text=True)
        if p.returncode != 0:
            fails.append(f"{c[0]}: " + ' | '.join([l for l in (p.stdout + p.stderr).splitlines() if l.strip()][-8:]))
    mds = sorted(glob.glob(f'{d}/*.md'))
    for md in mds:   # agents write plain IDs; linkify adds anchors and links (format only)
        if os.path.basename(md).startswith(target):
            subprocess.run([sys.executable, os.path.join(tools, 'linkify.py'), md], cwd=d, capture_output=True, text=True)
    p = subprocess.run([sys.executable, os.path.join(tools, 'checklinks.py'), *mds], cwd=d, capture_output=True, text=True)
    if p.stdout.strip() != 'all links resolve':
        fails.append('checklinks.py: ' + ' | '.join(p.stdout.splitlines()[:8]))
    if step == 'plan':
        v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
        if v.returncode != 0:
            fails.append('sdlc-validate.sh: ' + ' | '.join([l for l in (v.stdout + v.stderr).splitlines()
                                                             if l.strip() and not l.startswith('::')][-8:]))
    return fails


def cmd_draft(a):
    """Steps 2–4 by their agents: draft (or complete, or fix after a gate round) the Brief's next artifact, check it, and
    merge it as `status: draft`. The gate follows: the PM's for a Spec, `approve --agent` for the others in the
    autonomous run mode, the human's otherwise."""
    bpath = _artifact_file(a.brief)
    if not bpath:
        report(f'nothing: no Brief {a.brief} under sdlc/artifacts/.', ok=False)
    bmeta, _ = _artifact_meta(bpath)
    if bmeta.get('status') != 'approved':
        report(f"nothing: {a.brief} is {bmeta.get('status')}; drafting starts from an approved Brief.",
               nxt=f'`sdlc/run approve {a.brief} --as "Name (PM)"`', ok=False)
    folder = os.path.relpath(os.path.dirname(bpath), ROOT)
    ch = _chain(a.brief)
    kind = STEP_KIND[a.step]
    part = a.part if a.step == 'test-design' else None
    if a.step == 'test-design' and not part:
        part = 'strategy' if kind in ch and _approved(ch[kind][1], 'cases') else 'cases'

    def need(k, part_=None):
        if k not in ch or not _approved(ch[k][1], part_):
            report(f"nothing: {a.step}{' ' + part if part else ''} needs an approved {k} for {a.brief}" +
                   (f" ({ch[k][0]} is {ch[k][1].get('status')})." if k in ch else ' (there is none yet).'), ok=False)
        return ch[k][0]
    parents, context = [], []
    if a.step != 'spec':
        parents.append(need('SPEC'))
    if a.step == 'design' and 'UXD' in ch:
        context.append(ch['UXD'][0])
    if part == 'strategy':
        parents.append(need('DES'))
    if a.step == 'plan':
        parents = [need('DES'), need('TST')] + ([need('UXD')] if 'UXD' in ch else [])
        context.append(ch['SPEC'][0])
    existing = ch.get(kind)
    if a.findings or part == 'strategy':
        if not existing:
            report(f'nothing: {a.brief} has no {kind} to {"fix" if a.findings else "complete"}.', ok=False)
        target = existing[0]
        if _approved(existing[1], part) and not a.findings:
            report(f'nothing: {target}' + (f' ({part})' if part else '') + ' is already approved.', ok=False)
    elif existing:
        report(f"nothing: {a.brief} already has {existing[0]} ({existing[1].get('status')}).",
               nxt=(f'its gate: `sdlc/run approve {existing[0]}' + (' --agent`' if ai_gate_allowed(existing[0]) else '`') +
                    f', or `--findings FILE` to have the agent fix a gate round') if existing[1].get('status') != 'approved'
               else None, ok=False)
    else:
        target = _next_id(kind)
    version = (existing[1].get('version') if existing else 1) or 1
    autonomous = bool(autonomy_for(a.brief))
    rnd = len(glob.glob(os.path.join(GATE_DIR, f'{target}-v{version}*-r*.yaml'))) if a.findings else 0
    branch = f"draft/{target}-v{version}" + (f'-{part}' if part else '') + (f'-fix{rnd}' if a.findings else '')
    plat = platform()
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'draft — {target}',
                                  f'sdlc/run draft {a.step} {a.brief}')
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        report(f"draft — {target}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=_draft_next(target, part))
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{target}-{a.step}' + (f'-{part}' if part else '') + '.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    args = [sys.executable, os.path.join(wt, 'sdlc', 'tools', 'step_context.py'), a.step, a.brief, '--target', target,
            '--root', wt, '-o', packet] + (['--part', part] if part else []) + \
        (['--parents', *parents] if parents else []) + (['--context', *context] if context else []) + \
        (['--autonomous'] if autonomous else []) + (['--findings', os.path.abspath(a.findings)] if a.findings else [])
    out = sh(args, cwd=wt, check=False)
    if out.returncode != 0:
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'nothing: step_context.py could not build the packet for {target}.',
               found=[l for l in (out.stderr + out.stdout).splitlines() if l.strip()][-6:], ok=False)
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    if a.dry_run:
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'dry run: the {STEP_ROLE[a.step]} agent would get {os.path.relpath(packet, ROOT)} (hash {phash[:12]}…) and '
               f'write {target} in {folder}/.', ok=True)
    role = STEP_ROLE[a.step]
    rerun = f'sdlc/run draft {a.step} {a.brief}' + (f' --part {part}' if part else '')
    st = {'worktree': wt}
    s = run_agent(st, target, STEP_PHASE[a.step], f'{role}@{card_version(role)}', f'draft-{a.step}', packet=packet,
                  packet_hash=phash, subject=a.brief, step=f'draft — {target}', rerun=rerun)
    result = (s or {}).get('result') or ''
    status = re.search(r'^\s*status:\s*(done|blocked)', result, re.M)
    if status and status.group(1) == 'blocked':
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'draft — {target}: the {role} agent is blocked.', found=[result.strip()[-1500:]], ok=False)
    for attempt in (1, 2):
        stray = _drop_stray(wt, folder)
        if stray:
            print(f"draft: not committed (not artifact files): {', '.join(stray)}", flush=True)
        sh(['git', 'add', '-A', folder], cwd=wt)
        outside = [l for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines() if l.strip()
                   and not l[3:].startswith(folder + '/')]
        outside += [f for f in sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.splitlines()
                    if f and not f.startswith(folder + '/')]
        if outside:
            sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
            report(f'nothing: the {role} agent changed files outside {folder}/ — not merged.', found=outside[:10], ok=False)
        fails = _draft_checks(a.step, target, folder, wt, {**ch, kind: (target, {})}, part)
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'draft — {target}: the checks still fail; the draft is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there and `sdlc/run ship` it, or run `{rerun}` again', ok=False)
        msg = write_tmp('The checks fail on your draft. Fix every failure below, run the checks again, commit, and end '
                        'with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, target, STEP_PHASE[a.step], f'{role}@{card_version(role)}', f'draft-{a.step}-fix',
                      resume=s['session_id'], message=msg, subject=a.brief, step=f'draft — {target} (checks)', rerun=rerun)
        os.unlink(msg)
    sh(['git', 'add', '-A', folder], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'{target}: links and generated view (sdlc/run draft)'], cwd=wt)
    if not sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.strip():
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'nothing: the {role} agent wrote nothing for {target}.', found=[result.strip()[-800:]], ok=False)
    ufiles, _ = _usage_entries(wt)   # the drafting runs' usage goes with the draft, as with approvals (L-018)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{target}: usage of the drafting runs'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    title = (f"Draft {target} v{version} ({a.step}{' ' + part if part else ''}) for {a.brief}" +
             (f': gate findings, round {rnd}' if a.findings else ''))
    body = write_tmp(f"The {role} agent drafted **{target}** v{version}{' (' + part + ')' if part else ''} for {a.brief} "
                     f"(`sdlc/run draft`; packet hash {phash[:12]}…). Status stays `draft`: its gate comes next.\n\n"
                     f"Agent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'draft — {target}', rerun)
    sh(['git', 'branch', '-D', branch], check=False)
    _reset_usage()
    m = re.search(r'-r(\d+)(?:\.findings\.md|\.yaml)$', a.findings or '')
    if m and autonomy_for(a.brief):   # the fix of gate round n is done: `auto` gates it next (L-039)
        ast = _auto_state(a.brief)
        key = f"{target}-v{version}" + (f'-{part}' if part else '')
        ast.setdefault('fixed', {})[key] = max(int(m.group(1)), int((ast.get('fixed') or {}).get(key, 0)))
        _auto_save(a.brief, ast)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f"draft — {target} v{version}{' (' + part + ')' if part else ''} drafted and merged to {BASE} as a draft "
           f"({sha[:7]}, {cr['url']}).", nxt=_draft_next(target, part), waiting='its gate')


def _draft_next(target, part=None):
    if target.startswith('SPEC-'):
        return f'the PM reads it, answers its open questions and approves it: `sdlc/run approve {target} --as "Name (PM)"`'
    gate = ' --agent' if ai_gate_allowed(target) else ''
    return f"its gate: `sdlc/run approve {target}{gate}" + (f' --part {part}' if part else '') + '`'


# ---- auto: the driver
def _auto_state(brief):
    p = os.path.join(AUTO_DIR, f'{brief}.yaml')
    return (yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}


def _auto_save(brief, st):
    os.makedirs(AUTO_DIR, exist_ok=True)
    with open(os.path.join(AUTO_DIR, f'{brief}.yaml'), 'w', encoding='utf-8') as f:
        yaml.safe_dump(st, f, sort_keys=False)


def _merged_of(plan_id):
    log = sh(['git', 'log', f'{REMOTE}/{BASE}', '--format=%s']).stdout.splitlines()
    return {m.group(2) for l in log if (m := TITLE_RE.match(l)) and m.group(1) == plan_id}


def _question_rows(path, ids):
    """'Q-n: question text' for the given open question IDs of an artifact (Markdown table or YAML list)."""
    meta, text = _artifact_meta(path)
    out = []
    for q in ids:
        if path.endswith('.yaml'):
            qq = next((x for x in meta.get('open_questions') or [] if str(x.get('id')).upper() == q), {})
            body = str(qq.get('question') or '')
        else:
            m = re.search(rf'^\|\s*<a id="{q.lower()}"></a>{q}\s*\|([^|]*)\|', text, re.M)
            body = m.group(1) if m else ''
        body = re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', body).strip()
        out.append(f"{q}: {body[:600]}{'…' if len(body) > 600 else ''}")
    return out


def _gate_step(brief, aid, meta, step, part=None):
    """The next action for a draft at an AI gate: the gate, the author's fix of its findings, or a stop."""
    version = meta.get('version', 1)
    path = _artifact_file(aid)
    oq = _open_qids(path) if path else []
    if oq:   # the drafting agent kept these open for a human (Brief, Spec or UX design change; cost; accounts)
        return ('stop', f"{aid} v{version} has open question(s) its agent left for a human: {', '.join(oq)}.",
                _question_rows(path, oq),
                f'answer them: `sdlc/run answer {aid} --answer "{oq[0]}: …"` (one --answer each; an answer that needs a '
                f'Spec or Brief change waits for that version first); then `sdlc/run auto {brief}`')
    sfx = f'-{part}' if part else ''
    last_p = os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}.last.yaml')
    last = yaml.safe_load(open(last_p, encoding='utf-8')) if os.path.isfile(last_p) else None
    fixed = (_auto_state(brief).get('fixed') or {}).get(f'{aid}-v{version}{sfx}', 0)
    if last and last['outcome'] == 'needs_human':
        try:
            rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
        except (OSError, yaml.YAMLError):
            rec = {}
        nh = rec.get('needs_human') or {}
        return ('stop', f"the AI gate hands {aid} v{version}{(' (' + part + ')') if part else ''} to a human"
                        f"{' (' + str(nh.get('who')) + ')' if nh.get('who') else ''}.",
                ([f"to decide: {nh['decide']}"] if nh.get('decide') else []) +
                ([f"gate summary: {re.sub(chr(10), ' ', str(rec['summary'])).strip()}"] if rec.get('summary') else []) +
                [f"gate record: {last['record']}"],
                f"read the record; decide and `sdlc/run approve {aid}" + (f' --part {part}' if part else '') +
                f' --as "Name (role)"` (or fix the draft), then `sdlc/run auto {brief}`')
    if last and last['outcome'] == 'changes_requested' and fixed < last['round']:
        if last['round'] >= int(AUTO.get('max_gate_rounds', 2)):
            try:
                rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
            except (OSError, yaml.YAMLError):
                rec = {}
            heavy = [x for x in _gate_findings_text(rec) if re.search(r'\[(blocking|major)\]', x)]
            return ('stop', f"{aid} v{version} is still not approved after {last['round']} gate rounds "
                            f"(autonomy.max_gate_rounds).",
                    heavy + ([f"gate summary: {re.sub(chr(10), ' ', str(rec['summary'])).strip()}"] if rec.get('summary') else []) +
                    [f"gate record: {last['record']}"],
                    f"either one more round, if the findings look fixable: `sdlc/run draft {step} {brief} "
                    f"--findings {last['record']}" + (f' --part {part}' if part else '') + f"`, then "
                    f"`sdlc/run auto {brief}` (it runs the gate again); or decide it yourself: `sdlc/run approve {aid}" +
                    (f' --part {part}' if part else '') + f'`, then `sdlc/run auto {brief}`')
        rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
        ff = os.path.join(AUTO_DIR, f'{aid}-v{version}{sfx}-r{last["round"]}.findings.md')
        os.makedirs(AUTO_DIR, exist_ok=True)
        with open(ff, 'w', encoding='utf-8') as f:
            f.write('\n'.join(f'- {x}' for x in _gate_findings_text(rec)) + '\n')
        return ('run', f"{aid}: the {STEP_ROLE[step]} agent fixes gate round {last['round']}",
                ['draft', step, brief, '--findings', ff] + (['--part', part] if part else []),
                {'fixed': (f'{aid}-v{version}{sfx}', last['round'])})
    return ('run', f'{aid}: AI gate' + (f' ({part})' if part else ''),
            ['approve', aid, '--agent'] + (['--part', part] if part else []), {})


def _auto_next(brief):
    """What `auto` does next for the Brief: ('run', label, args, effects[, env]) or ('stop', done, found, next[, ok])."""
    ch = _chain(brief)
    bid, bm = ch['BRF']
    if bm.get('status') != 'approved':
        return ('stop', f"{brief} is {bm.get('status')}: the Brief's gate is the PM's.", [],
                f'answer its open questions (`sdlc/run answer {brief} --answer "Q-n: …"` or --accept-recommendations); '
                f'`sdlc/run approve {brief} --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    if 'SPEC' not in ch:
        return ('run', 'Draft the Spec (spec agent)', ['draft', 'spec', brief], {})
    sid, sm = ch['SPEC']
    if sm.get('status') != 'approved':
        path = _artifact_file(sid)
        oq = _open_questions(sm, _artifact_meta(path)[1], path) if path else []
        return ('stop', f"{sid} is {sm.get('status')}: the Spec's gate is the PM's.",
                [f"open questions: {', '.join(oq)}"] if oq else [],
                (f'read {sid}; answer its open questions: `sdlc/run answer {sid} --answer "Q-1: …" [--answer …]` (or '
                 f'--accept-recommendations [--except Q-n,…]); then ' if oq else f'read {sid}, then ') +
                f'`sdlc/run approve {sid} --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    st = _auto_state(brief)
    if 'TST' not in ch:
        return ('run', 'Draft the Test design cases (test-design agent)', ['draft', 'test-design', brief, '--part', 'cases'], {})
    tid, tm = ch['TST']
    if not _approved(tm, 'cases'):
        return _gate_step(brief, tid, tm, 'test-design', 'cases')
    if 'DES' not in ch:
        return ('run', 'Draft the Design (design agent)', ['draft', 'design', brief], {})
    did, dm = ch['DES']
    if dm.get('status') != 'approved':
        return _gate_step(brief, did, dm, 'design')
    if not _approved(tm, 'strategy'):
        if not (st.get('drafted') or {}).get(f"{tid}-v{tm.get('version', 1)}-strategy"):
            return ('run', 'Draft the Test design strategy (test-design agent)',
                    ['draft', 'test-design', brief, '--part', 'strategy'],
                    {'drafted': f"{tid}-v{tm.get('version', 1)}-strategy"})
        return _gate_step(brief, tid, tm, 'test-design', 'strategy')
    if AUTO.get('ux_design', True) and ('UXD' not in ch or ch['UXD'][1].get('status') != 'approved'):
        u = ch.get('UXD')
        return ('stop', 'the UX design is next: its step runs in a Claude chat (mockups on a design canvas) and its gate '
                        'is the PM\'s.', [f"{u[0]} is {u[1].get('status')}"] if u else [f'{brief} has no UX design yet'],
                f'run the UX step for {sid} in a Claude chat (agents/ux.md), merge UXD-NNN, approve it: `sdlc/run approve '
                f'UXD-NNN --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    if 'PLAN' not in ch:
        return ('run', 'Draft the Plan (planning agent)', ['draft', 'plan', brief], {})
    pid, pm = ch['PLAN']
    if pm.get('status') != 'approved':
        return _gate_step(brief, pid, pm, 'plan')
    return _auto_tasks(brief, pid)


def _auto_tasks(brief, pid):
    path = _artifact_file(pid)
    plan_rel = os.path.relpath(path, ROOT)
    _use_plan(plan_rel, f'sdlc/run auto {brief}')   # the commands its stops suggest run for the same Plan
    env = {'SDLC_PLAN': plan_rel}
    plan = yaml.safe_load(open(path, encoding='utf-8'))
    tasks = {t['id']: t for t in plan['tasks']}
    merged = _merged_of(pid)
    wave = {}

    def w(n):
        if n not in wave:
            wave[n] = 1 + max((w(d) for d in tasks[n].get('depends_on') or []), default=0)
        return wave[n]
    prefix = f'SDLC_PLAN={plan_rel} '
    for ms in plan.get('milestones') or []:
        acc = os.path.join(ROOT, 'sdlc', 'releases', f"ACC-{pid[5:]}-{ms['id']}.yaml")
        accd = yaml.safe_load(open(acc, encoding='utf-8')) if os.path.isfile(acc) else None
        tracked = sh(['git', 'ls-files', '--error-unmatch', acc], check=False).returncode == 0
        if tracked and ((accd or {}).get('pm_signoff') or {}).get('decision') == 'accepted':
            continue
        left = [t for t in tasks.values() if t.get('milestone') == ms['id'] and t['id'] not in merged]
        if not left:
            if accd and not tracked:
                return ('stop', f"{pid}/{ms['id']}: every task is merged and its acceptance report is built: the PM's "
                                f"sign-off.", [f'report: {os.path.relpath(acc, ROOT)}'],
                        f"try the demo, then `{prefix}sdlc/run accept {ms['id']} --signoff --clients web,android,ios`; "
                        f"then `sdlc/run auto {brief}`")
            return ('run', f"{pid}/{ms['id']}: acceptance report", ['accept', ms['id']], {'stop_after': True}, env)
        ready = [t['id'] for t in left if all(d in merged for d in t.get('depends_on') or [])]
        agents = [t for t in ready if tasks[t].get('executor') != 'human']
        humans = [t for t in ready if tasks[t].get('executor') == 'human']
        if not agents:
            return ('stop', f"{pid}/{ms['id']}: the next task(s) are human tasks: {', '.join(humans) or 'none ready'}.",
                    [f"{t}: {tasks[t].get('title', '')}" for t in humans],
                    f"`{prefix}sdlc/run start TASK-n` shows each runbook; when done, `{prefix}sdlc/run confirm TASK-n`; "
                    f"then `sdlc/run auto {brief}`")
        n = min(w(t) for t in agents)
        these = sorted((t for t in agents if w(t) == n), key=lambda x: int(x[5:]))
        return ('run', f"{pid}/{ms['id']}: wave {n} ({', '.join(these)})", ['wave', str(n), '--tasks', ','.join(these)],
                {}, env)
    return ('stop', f'every milestone of {pid} is accepted: {brief} is delivered.',
            [f'digest: {_digest_count(brief)} entries to confirm (`sdlc/run digest {brief}`)'], None, True)


def _last_report(text):
    """(Done, [Found…], Next) of the last Done/Found/Next block a step printed (report()), continuation lines joined."""
    blocks = re.findall(r'^={20,}\n(Done:.*?)\n={20,}$', text, re.S | re.M)
    if not blocks:
        return None, [], None
    fields = []
    for line in blocks[-1].splitlines():
        m = re.match(r'^(Done|Found|Next|Waiting for):\s*(.*)$', line)
        if m:
            fields.append([m.group(1), m.group(2).strip()])
        elif fields and line.strip():
            fields[-1][1] += ' ' + line.strip()
    get = lambda k: [v for f, v in fields if f == k]
    return ((get('Done') or [None])[0], get('Found'), (get('Next') or [None])[0])


LIMIT_RE = re.compile(r'ended with an error[\s\S]{0,600}?(usage limit|hit your|rate limit|limit will reset|resets? at)', re.I)


def _use_plan(rel, why):
    """Remembers [rel] as this checkout's Plan in .sdlc/plan; says so when it changes."""
    old = open(USE_FILE, encoding='utf-8').read().strip() if os.path.isfile(USE_FILE) else ''
    if old and resolve_plan(old) == rel:
        return
    os.makedirs(os.path.dirname(USE_FILE), exist_ok=True)
    with open(USE_FILE, 'w', encoding='utf-8') as f:
        f.write(rel + '\n')
    print(f'Plan for the commands that follow: {rel} ({why}; change it with `sdlc/run use`)', flush=True)


def cmd_use(a):
    """`sdlc/run use PLAN-nnn`: the Plan for every later command in this checkout, until changed; `default` goes back to
    run.yaml's plan. --plan and SDLC_PLAN still win for one command."""
    if a.plan:
        if a.plan == 'default':
            if os.path.isfile(USE_FILE):
                open(USE_FILE, 'w', encoding='utf-8').close()   # empty: no Plan chosen
            report(f"use — back to run.yaml's Plan: {CFG['plan']}.")
        rel = resolve_plan(a.plan)
        _use_plan(rel, 'sdlc/run use')
        pid = yaml.safe_load(open(os.path.join(ROOT, rel), encoding='utf-8'))['id']
        report(f'use — {pid} ({rel}) for every later command in this checkout.',
               found=[f"run.yaml's plan stays {CFG['plan']}"] if rel != CFG['plan'] else None,
               nxt='`sdlc/run status`')
    report(f'use — active Plan: {PLAN_ID} ({PLAN_REL}), from {PLAN_SOURCE}.',
           found=[f"run.yaml's plan: {CFG['plan']}"] + ([f'.sdlc/plan: {open(USE_FILE).read().strip()}']
                                                         if os.path.isfile(USE_FILE) and open(USE_FILE).read().strip() else []),
           nxt='`sdlc/run use PLAN-nnn` to change it, or `sdlc/run --plan PLAN-nnn <command>` for one command')


def cmd_auto(a):
    """The autonomous run of one Brief: the next action, again and again, until a human gate or a hard stop."""
    if autonomy_for(a.brief) != a.brief:
        report(f'nothing: the autonomous run mode is not on for {a.brief} (sdlc/run.yaml → autonomy: mode autonomous, '
               f'briefs).', ok=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() != BASE:
        report(f'nothing: `sdlc/run auto` runs from {BASE} (it pulls after every merge).', nxt=f'`git checkout {BASE}`',
               ok=False)
    os.makedirs(AUTO_DIR, exist_ok=True)
    log_path = os.path.join(AUTO_DIR, f'{a.brief}.log')
    log = open(log_path, 'a', encoding='utf-8')
    log.write(f"\n=== sdlc/run auto {a.brief} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
    deadline = time.time() + float(AUTO.get('max_hours', 12)) * 3600
    actions, waited = 0, 0.0

    def stop(done, found=None, nxt=None, ok=False):
        log.write(f'STOP: {done}\n'); log.close()
        report(f'auto — {a.brief}: {done}', found=(found or []) + [f'log: {os.path.relpath(log_path, ROOT)}',
                                                                    f'digest: {_digest_count(a.brief)} to confirm'],
               nxt=nxt, waiting='you' if not ok else None, ok=ok)
    while True:
        p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        if p.returncode != 0:
            stop(f'`git pull` failed on {BASE}: ' + (p.stderr or p.stdout).strip()[:300],
                 nxt='make the checkout pullable (commit or stash local changes), then run it again')
        nx = _auto_next(a.brief)
        if nx[0] == 'stop':
            _, done, found, nxt, *ok = nx + ()
            if a.dry_run:
                report(f'dry run — {a.brief}: auto would stop: {done}', found=found, nxt=nxt, ok=True)
            stop(done, found, nxt, ok=bool(ok and ok[0]))
        _, label, args, effects, *env = nx
        env = env[0] if env else {}
        if a.dry_run:
            report(f'dry run — {a.brief}: next action: {label}', found=[
                f"command: {' '.join(f'{k}={v}' for k, v in env.items())}{' ' if env else ''}sdlc/run {' '.join(args)}"], ok=True)
        actions += 1
        if actions > int(AUTO.get('max_actions', 60)) or time.time() > deadline:
            stop(f'stopped at its bounds ({actions - 1} actions; autonomy.max_actions / max_hours).',
                 nxt=f'`sdlc/run auto {a.brief}` to go on')
        t0 = datetime.datetime.now()
        head = f"━━ [{t0:%H:%M:%S}] ▶ auto {actions}: {label} — sdlc/run {' '.join(args)}"
        print('\n' + head, flush=True); log.write(head + '\n'); log.flush()
        proc = subprocess.Popen([sys.executable, os.path.abspath(__file__), *args], cwd=ROOT, text=True,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, env={**os.environ, **env})
        out = []
        for line in proc.stdout:
            sys.stdout.write(line); log.write(line); out.append(line)
        proc.wait()
        mins, secs = divmod(int((datetime.datetime.now() - t0).total_seconds()), 60)
        tail = f"━━ {'✓' if proc.returncode == 0 else '✗'} auto {actions}: {label} — {mins}m{secs:02d}s"
        print(tail, flush=True); log.write(tail + '\n'); log.flush()
        text = ''.join(out)
        if proc.returncode != 0 and LIMIT_RE.search(text):
            if waited >= float(AUTO.get('wait_on_limit_hours', 6)):
                stop(f'an agent is still at its usage limit after {waited:.1f} h of waiting.',
                     nxt=f'`sdlc/run auto {a.brief}` once the limit has reset')
            print(f'auto: an agent hit its usage limit; waiting 30 minutes, then the same action again '
                  f'({waited:.1f} h waited so far).', flush=True)
            log.write('WAIT: usage limit, 30 min\n'); log.flush()
            time.sleep(1800)
            waited += 0.5
            actions -= 1
            continue
        if proc.returncode != 0 and args[0] == 'approve' and '--agent' in args and \
                re.search(r'the AI gate did not approve .*: (changes_requested|needs_human)', text):
            # a gate round that didn't approve is part of the loop, not a stop: the next action is the author's fix
            # round, or a stop for the human when the gate asks for one or the rounds are used up (_gate_step)
            print(f'auto: the AI gate did not approve; its record decides the next action.', flush=True)
            continue
        if proc.returncode != 0:
            done_, found_, next_ = _last_report(text)
            stop(f'{label} stopped: {done_ or "see its output above"}', found=found_,
                 nxt=(f'{next_}; then `sdlc/run auto {a.brief}` again' if next_ else
                      f'fix what it reports, then `sdlc/run auto {a.brief}` again'))
        st = _auto_state(a.brief)
        if effects.get('fixed'):
            st.setdefault('fixed', {})[effects['fixed'][0]] = effects['fixed'][1]
        if effects.get('drafted'):
            st.setdefault('drafted', {})[effects['drafted']] = True
        _auto_save(a.brief, st)
        if effects.get('stop_after'):
            stop(f'{label} is built: the milestone waits for the PM\'s sign-off.',
                 nxt=f"try the demo, then `{' '.join(f'{k}={v}' for k, v in env.items())} sdlc/run accept {args[1]} "
                     f"--signoff --clients web,android,ios`; then `sdlc/run auto {a.brief}`")



# ---------------------------------------------------------------- answer: a human's answers to a draft artifact's questions
# artifact type → (author's role card, usage phase)
AUTHOR = {'BRF': ('intake', 'intake'), 'SPEC': ('spec', 'spec'), 'DES': ('design', 'design'),
          'TST': ('test-design', 'test_design'), 'PLAN': ('planning', 'planning'), 'UXD': ('ux', 'design'),
          'CON': ('constitution', 'constitution')}


def _open_qids(path):
    meta, text = _artifact_meta(path)
    return [q.upper() for q in _open_questions(meta, text, path)]


ARTIFACT_FILE = re.compile(r'^[A-Z]+-\d{3}(?:[.-][\w.-]*)?\.(?:md|yaml)$|^runbooks/[\w.-]+\.(?:md|yaml)$')


def _drop_stray(wt, folder):
    """Remove files in `folder` of worktree `wt` that aren't artifact files (an agent's `sed -i -E` backup such as
    TST-002.yaml-E, editor files), whether new or committed by the agent on this branch. Returns their names."""
    base = os.path.join(wt, folder)
    stray = [os.path.relpath(p, base) for p in glob.glob(os.path.join(base, '**', '*'), recursive=True)
             if os.path.isfile(p) and not ARTIFACT_FILE.match(os.path.relpath(p, base))]
    for f in stray:
        tracked = sh(['git', 'ls-files', '--error-unmatch', os.path.join(folder, f)], cwd=wt, check=False).returncode == 0
        on_base = sh(['git', 'cat-file', '-e', f'{REMOTE}/{BASE}:{os.path.join(folder, f)}'], cwd=wt, check=False).returncode == 0
        if on_base:
            continue   # already on the protected branch: not this run's to remove
        if tracked:
            sh(['git', 'rm', '--quiet', '--cached', os.path.join(folder, f)], cwd=wt)
        os.unlink(os.path.join(base, f))
    return stray


def _artifact_checks(aid, rel, wt):
    """The checker of the artifact's type, links and the sdlc validators, in worktree `wt`. Returns failures."""
    kind = aid.split('-')[0]
    tools = os.path.join(wt, 'sdlc', 'tools')
    path = os.path.join(wt, rel)
    d = os.path.dirname(path)
    meta, _ = _artifact_meta(path)
    par = {str(p.get('id')).split('-')[0]: str(p.get('id')) for p in meta.get('parents') or [] if isinstance(p, dict)}

    def spec_of(x):
        m = _artifact_meta(os.path.join(d, x + ('.md' if x.startswith(('DES', 'SPEC', 'UXD')) else '.yaml')))[0]
        return next(str(p['id']) for p in m.get('parents') or [] if str(p.get('id')).startswith('SPEC-'))
    cmds = []
    if kind == 'BRF':
        cmds = [['check_brief.py', path, '--root', wt]]
    elif kind == 'SPEC':
        cmds = [['check_spec.py', path, '--root', wt], ['check_supersedes.py', path, '--root', wt]]
    elif kind == 'DES':
        cat = sorted(p for p in glob.glob(f'{d}/{aid}-*.yaml') if not p.endswith('.openapi.yaml'))
        cmds = [['check_design.py', path, f"{d}/{par['SPEC']}.md", f'{d}/{aid}.openapi.yaml', *cat]]
    elif kind == 'TST':
        cmds = [['check_test.py', path, f"{d}/{par['SPEC']}.md"] +
                ([] if ((meta.get('approvals') or {}).get('cases') or {}).get('by') else ['--part', 'cases'])]
    elif kind == 'UXD':
        cmds = [['check_ux.py', path, f"{d}/{par['SPEC']}.md"]]
    elif kind == 'PLAN':
        des, tst = par['DES'], par['TST']
        cmds = [['check_plan.py', path, f'{d}/{spec_of(tst)}.md', f'{d}/{des}.md', f'{d}/{des}.openapi.yaml',
                 f'{d}/{tst}.yaml'], ['render_plan.py', path]]
    fails = []
    for c in cmds:
        p = subprocess.run([sys.executable, os.path.join(tools, c[0]), *c[1:]], cwd=d, capture_output=True, text=True)
        if p.returncode != 0:
            fails.append(f"{c[0]}: " + ' | '.join([l for l in (p.stdout + p.stderr).splitlines() if l.strip()][-8:]))
    if path.endswith('.md'):   # agents write plain IDs; linkify adds anchors and links (format only)
        subprocess.run([sys.executable, os.path.join(tools, 'linkify.py'), path], cwd=d, capture_output=True, text=True)
        p = subprocess.run([sys.executable, os.path.join(tools, 'checklinks.py'), path], cwd=d, capture_output=True,
                           text=True)
        if p.stdout.strip() != 'all links resolve':
            fails.append('checklinks.py: ' + ' | '.join(p.stdout.splitlines()[:8]))
    v = subprocess.run(['bash', '.github/scripts/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        fails.append('sdlc-validate.sh: ' + ' | '.join([l for l in (v.stdout + v.stderr).splitlines()
                                                         if l.strip() and not l.startswith('::')][-8:]))
    return fails


def cmd_answer(a):
    """A human's answers to the open questions of a draft artifact: its authoring agent writes them in and applies them
    (the items they change, their sources), the checks run, and the draft is merged again. Approval stays a separate step."""
    kind = a.artifact.split('-')[0]
    if kind == 'FLC':
        report(f'nothing: a fast-lane record\'s questions are answered with `sdlc/run flc TASK-n --answer "Q-…: …"`.', ok=False)
    if kind not in AUTHOR:
        report(f'nothing: {a.artifact}: `sdlc/run answer` takes a Brief, Spec, Design, Test design, Plan, UX design or the '
               f'constitution (CON). A task\'s questions: `sdlc/run task TASK-n --answer …`.', ok=False)
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.',
               ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    version = meta.get('version', 1)
    if meta.get('status') == 'approved':
        report(f'nothing: {a.artifact} v{version} is approved, and an approved artifact never changes (conventions §3).',
               nxt=('a new version through `sdlc/run revise TASK-n` (an answer to a task\'s question), or by its owner\'s '
                    'step' if kind in ('DES', 'TST', 'PLAN') else 'a new version by its owner\'s step (the PM\'s, for a '
                    'Brief or Spec)'), ok=False)
    open_q = _open_qids(path)
    if not open_q:
        report(f'nothing: {a.artifact} v{version} has no open questions.',
               nxt=f'its gate: `sdlc/run approve {a.artifact}' + (' --agent' if ai_gate_allowed(a.artifact) else '') + '`',
               ok=False)
    answers = {}
    for x in a.answer or []:
        m = re.match(r'\s*(Q-\d+)\s*:\s*(.+)$', x, re.S | re.I)
        if not m:
            report(f'nothing: an answer is "Q-n: your answer", not {x!r}.', ok=False)
        answers[m.group(1).upper()] = m.group(2).strip()
    if a.accept_recommendations:
        skip = {x.strip().upper() for x in (a.except_ or '').split(',') if x.strip()}
        for q in open_q:
            if q not in answers and q not in skip:
                answers[q] = 'Accepted as recommended in the question (the option it recommends, as written).'
    if not answers:
        report(f'nothing: no answers given. Open in {a.artifact}: {", ".join(open_q)}.',
               nxt=f'`sdlc/run answer {a.artifact} --answer "Q-1: …" [--answer …]`, or --accept-recommendations '
                   f'[--except Q-n,…]', ok=False)
    unknown = [q for q in answers if q not in open_q]
    if unknown:
        report(f"nothing: {', '.join(unknown)} {'is' if len(unknown) == 1 else 'are'} not open in {a.artifact} "
               f"(open: {', '.join(open_q)}).", ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    today = datetime.date.today().isoformat()
    card, phase = AUTHOR[kind]
    ids = sorted(answers, key=lambda q: int(q[2:]))
    branch = f"answer/{a.artifact}-v{version}-{'-'.join(q.lower() for q in ids)}"
    plat = platform()
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'answer — {a.artifact}',
                                  f'sdlc/run answer {a.artifact}')
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        report(f"answer — {a.artifact}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=_answer_next(a.artifact))
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])

    def drop(done, found=None, nxt=None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(done, found=found, nxt=nxt, ok=False)
    if open(os.path.join(wt, rel), encoding='utf-8').read() != text:
        drop(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy.', nxt='`git pull`, then run this again')
    template = {'BRF': 'brief.md', 'SPEC': 'spec.md', 'DES': 'design.md', 'TST': 'test.yaml', 'PLAN': 'plan.yaml',
                'UXD': 'ux.md', 'CON': 'constitution.md'}[kind]
    parents = '; '.join(f"{p['id']} v{p.get('version')}: `{os.path.relpath(_artifact_file(p['id'], wt) or p['id'], wt)}`"
                        for p in meta.get('parents') or [] if isinstance(p, dict)) or '-'
    folder = os.path.dirname(rel) if kind != 'CON' else None
    scope = f'inside `{folder}/`' if folder else f'in `{rel}` only'
    ux_note = ("\n- An answer that changes how a screen looks (a mockup, the theme's values) can't be applied here: the "
               "mockups are on a design canvas. Leave that question open and list it under `needs_ux_step`.\n"
               if kind == 'UXD' else '')
    packet = f"""# Answer packet — {a.artifact} v{version} (draft)

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/{card}.md`. You are the {card} agent: the author of
`{rel}`. The human ({who}) has answered some of its open questions. Apply them.

- the artifact: `{rel}` ({a.artifact}, version {version}, status {meta.get('status')}); template `sdlc/templates/{template}`;
  rules `sdlc/conventions.md`
- its parents: {parents}

## The answers ({who}, {today})

{chr(10).join(f'- **{q}:** {answers[q]}' for q in ids)}

## What to do

- For each answered question: set its status to `answered` and write the answer into its Answer field, in the human's
  words (shortened only where it says "as recommended": then write out the option the question recommended), followed
  by "({who}, {today})". Keep the question's text.
- Apply each answer where it belongs, as your role card says: the items it changes or settles (for a Spec, the
  acceptance criteria, rules and NFRs it affects, with `source: answer:Q-n`; for a Brief, the goals, capabilities,
  non-goals and metrics it settles, with *(proposed)* removed where the answer confirms a proposal; for a Design, Test
  design or Plan, the sections, cases or tasks it affects), the Coverage table and the approval checklist if they
  change.
- An answer that raises a new question: add it to Open questions (next free ID), status `open`, with your
  recommendation. Don't guess.
- Change nothing an answer doesn't touch. The artifact stays a draft at version {version}: no new version, no
  Changelog row unless its template asks for one per draft change.
- Questions not answered here stay open.{ux_note}
- Write plain IDs (links are added later), {scope}. Run the artifact's checker yourself and fix what it finds.
  Commit with a message starting "{a.artifact}: answers to {', '.join(ids)}"; don't push.

## Hand-over (end your run with exactly this block)

```
status: done | blocked
applied: [<question IDs you applied>]
new_questions: [<IDs you added>]
needs_ux_step: [<IDs, UX design only>]
notes: <one or two lines>
```
"""
    pfile = write_tmp(packet)
    h = hashlib.sha256(packet.encode('utf-8')).hexdigest()
    if a.dry_run:
        print(packet)
        os.unlink(pfile)
        drop(f'dry run: the {card} agent would get the packet above.', nxt=None)
    try:
        subject = brief_of(ROOT, a.artifact) or a.artifact
    except LookupError:
        subject = a.artifact
    if kind == 'CON':
        subject = 'CON'
    rerun = f'sdlc/run answer {a.artifact}'
    st = {'worktree': wt}
    s = run_agent(st, a.artifact, phase, f'{card}@{card_version(card)}', 'answer', packet=pfile, packet_hash=h,
                  subject=subject, step=f'answer — {a.artifact}', rerun=rerun)
    os.unlink(pfile)
    result = (s or {}).get('result') or ''
    if re.search(r'^\s*status:\s*blocked', result, re.M):
        drop(f'answer — {a.artifact}: the {card} agent is blocked.', found=[result.strip()[-1500:]])
    for attempt in (1, 2):
        if folder:
            stray = _drop_stray(wt, folder)
            if stray:
                print(f"answer: not committed (not artifact files): {', '.join(stray)}", flush=True)
        outside = [l[3:] for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines() if l.strip()]
        outside += sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.splitlines()
        outside = sorted({f for f in outside if f and not (f == rel if kind == 'CON' else f.startswith(folder + '/'))})
        if outside:
            drop(f'nothing: the {card} agent changed files outside {folder or rel} — not merged.', found=outside[:10])
        fails = _artifact_checks(a.artifact, rel, wt)
        still = [q for q in _open_qids(os.path.join(wt, rel)) if q in answers]
        if kind == 'UXD':   # answers that need the canvas stay open on purpose
            ux = re.search(r'needs_ux_step:\s*\[(.*?)\]', result)
            still = [q for q in still if q not in re.findall(r'Q-\d+', ux.group(1) if ux else '')]
        if still:
            fails.append(f"still open after your answers: {', '.join(still)}")
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'answer — {a.artifact}: the checks still fail; the change is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there and `sdlc/run ship` it, or run `{rerun} …` again', ok=False)
        msg = write_tmp('The checks fail after your change. Fix every failure below, run the checks again, commit, and '
                        'end with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, a.artifact, phase, f'{card}@{card_version(card)}', 'answer-fix', resume=s['session_id'],
                      message=msg, subject=subject, step=f'answer — {a.artifact} (checks)', rerun=rerun)
        os.unlink(msg)
        result = (s or {}).get('result') or result
    sh(['git', 'add', '-A', folder or rel], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'{a.artifact}: links and generated view (sdlc/run answer)'], cwd=wt)
    if not sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.strip():
        drop(f'nothing: the {card} agent changed nothing in {a.artifact}.', found=[result.strip()[-800:]])
    ufiles, _ = _usage_entries(wt)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{a.artifact}: usage of the answer run'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    title = f"Answer {', '.join(ids)} in {a.artifact} v{version}"
    body = write_tmp(f"**{who}** answers {', '.join(ids)} in **{a.artifact}** v{version} (draft); the {card} agent applied "
                     f"them (`sdlc/run answer`). Approval is a separate step.\n\n" +
                     '\n'.join(f'- **{q}:** {answers[q]}' for q in ids) +
                     f"\n\nAgent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'answer — {a.artifact}', rerun)
    sh(['git', 'branch', '-D', branch], check=False)
    _reset_usage()
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    left = _open_qids(path) if os.path.isfile(path) else []
    report(f"answer — {', '.join(ids)} applied to {a.artifact} v{version} and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           found=([f"still open: {', '.join(left)}"] if left else []) +
                 [f"agent's notes: {m.group(1).strip()}" for m in [re.search(r'^\s*notes:\s*(.+)$', result, re.M)] if m],
           nxt=_answer_next(a.artifact, left), waiting='your next command')


def _answer_next(aid, left=None):
    if left:
        return f'`sdlc/run answer {aid} --answer "{left[0]}: …"` for the rest; then its gate'
    brief = autonomy_for(aid) if aid != 'CON' else None
    gate = f"read it, then `sdlc/run approve {aid}" + (' --agent`' if ai_gate_allowed(aid) else ' --as "Name (role)"`')
    return gate + (f'; then `sdlc/run auto {brief}`' if brief else '')


def main():
    ap = argparse.ArgumentParser(prog='sdlc/run', description=__doc__.split('\n\n')[0], formatter_class=argparse.RawDescriptionHelpFormatter, epilog=__doc__.split('\n\n', 1)[1])
    sub = ap.add_subparsers(dest='cmd', required=True)
    sub.add_parser('status').set_defaults(fn=cmd_status)
    p = sub.add_parser('use', help='the Plan every later command of this checkout runs for (.sdlc/plan); no argument: '
                                   'show the active Plan')
    p.add_argument('plan', nargs='?', help="PLAN-nnn, a Plan file's path, or `default` (run.yaml's plan)")
    p.set_defaults(fn=cmd_use)
    for name, fn in (('start', cmd_start), ('implement', cmd_implement), ('pr', cmd_pr), ('review', cmd_review),
                     ('fix', cmd_fix), ('adopt', cmd_adopt), ('merge', cmd_merge), ('records', cmd_records)):
        p = sub.add_parser(name)
        p.add_argument('task')
        if name == 'adopt':
            p.add_argument('--round', type=int, default=0, help='review rounds already done on this change request')
        if name == 'fix':
            p.add_argument('--message', help='send this file to the agent instead of the failure or the findings '
                                             '(used by `sdlc/run task` for open questions). It is also posted as a comment '
                                             'on the change request (public repository: no secrets or emails)')
            p.add_argument('--answer', action='append', metavar='TEXT',
                           help='an answer to one of the agent\'s open questions, e.g. "Q-TASK-18-1: option a"; repeat for '
                                'each question. Sent like --message (and posted on the change request unless --no-post)')
            p.add_argument('--no-post', action='store_true', help='send --message or --answer to the agent without posting it')
            p.add_argument('--force', action='store_true', help='run the agent even when an open blocking question needs '
                                                                'another component\'s change (see FLC)')
            p.add_argument('--revise', action='store_true', help='these answers need new artifact versions (a Plan version by default), also for questions '
                                                                 'without `changes_artifact` (then `sdlc/run revise`)')
            p.add_argument('--no-revise', action='store_true', help='these answers need no new artifact version, even for a '
                                                                    'question marked `changes_artifact` (L-041)')
        if name == 'merge':
            p.add_argument('--approve', action='store_true', help='you reviewed the change request and approve the merge')
            p.add_argument('--minutes', type=int, help='minutes you spent reviewing (logged as human usage)')
        p.set_defaults(fn=fn)
    p = sub.add_parser('task', help='run one task end to end: implement, pr, review, merge, records (with fixes)')
    p.add_argument('task')
    p.add_argument('--answer', action='append', metavar='TEXT',
                   help='an answer to one of the agent\'s open questions, e.g. "Q-TASK-18-1: option a"; repeat for each '
                        'question. Sent with `sdlc/run fix` first (posted on the change request unless --no-post), '
                        'then the task goes on')
    p.add_argument('--message', help='a file sent to the agent with the answers (like `sdlc/run fix --message`)')
    p.add_argument('--no-post', action='store_true', help='send --answer or --message without posting it')
    p.add_argument('--force', action='store_true', help='with --answer: run the agent even when an open blocking question '
                                                        'needs another component\'s change')
    p.add_argument('--revise', action='store_true', help='with --answer: the answers need new artifact versions (drafted by '
                                                         '`sdlc/run revise`), also for questions without `changes_artifact`')
    p.add_argument('--no-revise', action='store_true', help='with --answer: no new artifact version, even for a question '
                                                            'marked `changes_artifact`')
    p.set_defaults(fn=cmd_task)
    p = sub.add_parser('revise', help='draft the Design, Test-design and Plan versions an answer needs (their owning agents), or approve and merge them')
    p.add_argument('task')
    p.add_argument('--approve', action='store_true', help='you reviewed the drafted revision: approve it and merge it')
    p.add_argument('--as', dest='as_', help='with --approve: approver name and role; default: git user.name')
    p.add_argument('--agent', action='store_true', help='with --approve: the AI gate approves (autonomous run mode)')
    p.add_argument('--dry-run', action='store_true', help='print the first owning agent\'s packet; run nothing')
    p.set_defaults(fn=cmd_revise)
    p = sub.add_parser('flc', help='TASK-n: draft the fast-lane change an answer needs; FLC-nnn: run an approved record\'s task')
    p.add_argument('task')
    p.add_argument('--approve', action='store_true', help='you reviewed the drafted change: approve it, merge it, mark it done')
    p.add_argument('--as', dest='as_', help='with --approve: approver name; default: git user.name')
    p.add_argument('--dry-run', action='store_true', help='print the fast-lane agent\'s packet; run nothing')
    p.add_argument('--answer', action='append', metavar='TEXT',
                   help='an answer to one of the fast-lane agent\'s own questions, e.g. "Q-FLC-013-1: A"; repeat for each')
    p.add_argument('--message', help='with FLC-nnn: a file sent to the agent (your review), with a new push and pipeline')
    p.add_argument('--minutes', type=int, help='with FLC-nnn --approve: minutes you spent reviewing (human usage)')
    p.add_argument('--agent', action='store_true', help='with TASK-n --approve: the AI gate approves (autonomous run mode)')
    p.set_defaults(fn=cmd_flc)
    p = sub.add_parser('wave', help='every ready agent task of a Plan wave: test agents in parallel, then one task at a time')
    p.add_argument('wave', help='wave number (Wave column of the Plan view), or `next`')
    p.add_argument('--tasks', help='comma-separated task ids: only these tasks of the wave')
    p.add_argument('--dry-run', action='store_true', help='show what would run; start nothing')
    p.add_argument('--no-parallel', action='store_true', help='no parallel agent runs')
    p.set_defaults(fn=cmd_wave)
    p = sub.add_parser('accept', help='step 7: build a milestone\'s acceptance report; --signoff records the PM\'s decision')
    p.add_argument('milestone', help='MS-n of the Plan in run.yaml')
    p.add_argument('--evidence', action='append', metavar='RUN', help='a finished pipeline run of the protected branch '
                   '(link or id); repeat. Default: the newest of each workflow in run.yaml acceptance.workflows')
    p.add_argument('--signoff', action='store_true', help='record the PM\'s decision and merge the report')
    p.add_argument('--decision', choices=['accepted', 'rejected'], default='accepted')
    p.add_argument('--clients', help='with --signoff: where you tried the demo, e.g. web,android,ios')
    p.add_argument('--notes', help='with --signoff: what you tried; reactions to inferred ACs')
    p.add_argument('--as', dest='as_', help='with --signoff: your name and role; default: git user.name')
    p.add_argument('--minutes', type=int, help='with --signoff: minutes you spent (logged as human usage)')
    p.set_defaults(fn=cmd_accept)
    p = sub.add_parser('ship', help='push this branch, open its change request, wait for the pipeline, merge, then pull '
                                    f'{BASE}: for changes made by hand')
    p.add_argument('--title', help="the change request's title (default: the commit's subject, or the branch name)")
    p.add_argument('--no-merge', action='store_true', help='stop once the pipeline has passed, for a review first')
    p.add_argument('--keep-branch', action='store_true', help='keep the local branch after the merge')
    p.add_argument('--force', action='store_true', help='also ship a branch an sdlc/run command made (no bookkeeping)')
    p.set_defaults(fn=cmd_ship)
    p = sub.add_parser('close', help='close a task that needs no code change, from pipeline runs where its cases pass')
    p.add_argument('task')
    p.add_argument('--evidence', action='append', metavar='RUN', help='a pipeline run of the protected branch (link or '
                                                                       'id) whose test results prove the cases; repeat')
    p.add_argument('--approve', action='store_true', help='you checked the runs: merge the close record')
    p.add_argument('--as', dest='as_', help='with --approve: your name; default: git user.name')
    p.add_argument('--minutes', type=int, help='with --approve: minutes you spent (logged as human usage)')
    p.set_defaults(fn=cmd_close)
    p = sub.add_parser('rerun', help='re-run failed or cancelled pipeline jobs (runner problems)')
    p.add_argument('target', help='TASK-n, or a change request number')
    p.set_defaults(fn=cmd_rerun)
    p = sub.add_parser('approve', help='approve a draft artifact (the human gate)')
    p.add_argument('artifact', help='artifact id, e.g. SPEC-001, BRF-003, or CON for the constitution')
    p.add_argument('--as', dest='as_', help='approver name and role, e.g. "Tiberiu (PM)"; default: git user.name')
    p.add_argument('--part', choices=['cases', 'strategy'], help='for a test design: approve only this part')
    p.add_argument('--agent', action='store_true', help='the AI gate (autonomous run mode): the gate-review agent approves '
                                                        'a Design, Test design, Plan or fast-lane record in your place')
    p.set_defaults(fn=cmd_approve)
    p = sub.add_parser('auto', help='autonomous run mode: one Brief from approved to accepted milestones, until a human gate or a hard stop')
    p.add_argument('brief', help='BRF-nnn, listed in sdlc/run.yaml → autonomy.briefs')
    p.add_argument('--dry-run', action='store_true', help='say what it would do next, and do nothing')
    p.set_defaults(fn=cmd_auto)
    p = sub.add_parser('draft', help='steps 2–4: the step\'s agent drafts the Brief\'s next artifact; checks; merged as a draft')
    p.add_argument('step', choices=list(STEP_KIND))
    p.add_argument('brief')
    p.add_argument('--part', choices=['cases', 'strategy'], help='test-design: which part (default: the one not approved)')
    p.add_argument('--findings', help='a gate record or findings file: the agent fixes them in the same draft')
    p.add_argument('--dry-run', action='store_true', help='build the packet only')
    p.set_defaults(fn=cmd_draft)
    p = sub.add_parser('answer', help='your answers to a draft artifact\'s open questions: its author applies them; checks; merged')
    p.add_argument('artifact', help='BRF-nnn, SPEC-nnn, DES-nnn, TST-nnn, PLAN-nnn, UXD-nnn or CON (a draft)')
    p.add_argument('--answer', action='append', metavar='TEXT', help='"Q-n: your answer"; repeat for each question')
    p.add_argument('--accept-recommendations', action='store_true',
                   help='answer every other open question with the option it recommends')
    p.add_argument('--except', dest='except_', metavar='Q-n,…', help='with --accept-recommendations: leave these open')
    p.add_argument('--as', dest='as_', help='your name and role, e.g. "Tiberiu (PM)"; default: git user.name')
    p.add_argument('--dry-run', action='store_true', help='print the agent\'s packet; run nothing')
    p.set_defaults(fn=cmd_answer)
    p = sub.add_parser('digest', help='what agents decided and AI gates approved in an autonomous run, for you to confirm')
    p.add_argument('brief')
    p.add_argument('--confirm', help='D-1,D-2 or all')
    p.add_argument('--overturn', metavar='D-n', help='one entry you disagree with (with --message)')
    p.add_argument('--message', help='with --overturn: a file with your answer')
    p.set_defaults(fn=cmd_digest)
    p = sub.add_parser('confirm', help='confirm a human task done: its definition of done, findings, a merged record')
    p.add_argument('task')
    p.add_argument('--finding', action='append', metavar='TEXT',
                   help='a finding and what happened to it, e.g. "FLC-018: VoiceOver skips the set list"; repeat')
    p.add_argument('--as', dest='as_', help='your name; default: git user.name')
    p.add_argument('--minutes', type=int, help='minutes you spent on the task (logged as human usage)')
    p.set_defaults(fn=cmd_confirm)
    p = sub.add_parser('done', help='mark an approved fast-lane record done once its code is merged')
    p.add_argument('artifact', help='fast-lane record id, e.g. FLC-006')
    p.add_argument('--cr', help='the merged change request that holds its code (default: titles "FLC-nnn/TASK-1: …")')
    p.add_argument('--agent', action='store_true', help='autonomous run mode: no human confirms the definition of done; '
                                                        'the digest lists it')
    p.set_defaults(fn=cmd_done)
    a = ap.parse_args()
    a.fn(a)


if __name__ == '__main__':
    main()
