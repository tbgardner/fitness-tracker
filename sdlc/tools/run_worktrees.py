"""sdlc/run's working folders (sdlc/tools/run.py): where a task's worktree is, taking one away without losing work or touching
another Plan's, what stands in the way of a start, and `cleanup` (what a Plan's finished tasks left behind; L-087)."""
import os, re, subprocess, sys, yaml
from run_core import (BASE, PLAN, PLAN_ID, PLAN_REL, REMOTE, ROOT, RUN_PY, STATE_DIR, TASKS, merged_tasks, platform, report, sh)
from sdlc_lib import dropped_tasks

WORKTREES = os.path.join(ROOT, '.sdlc', 'worktrees')


def worktree_path(task, kind=''):
    """The folder of a task's worktree, or of its `kind` of bookkeeping (records, close, confirm, revert). It names the Plan:
    every Plan has a TASK-15."""
    return os.path.join(WORKTREES, f"{kind + '-' if kind else ''}{PLAN_ID}-{task}")


def _worktrees():
    """{folder: its branch, or None when no branch is checked out} of every worktree git knows."""
    out, path = {}, None
    for l in sh(['git', 'worktree', 'list', '--porcelain']).stdout.splitlines():
        if l.startswith('worktree '):
            path = os.path.realpath(l[9:])
            out[path] = None
        elif l.startswith('branch refs/heads/'):
            out[path] = l[len('branch refs/heads/'):]
    return out


def drop_worktree(wt, branch):
    """Remove the worktree `wt` of `branch`, whatever is in it. When another branch is checked out there, it is another task's
    by now, and stays: state files of before L-087 name a folder that a later Plan may use."""
    if wt and _worktrees().get(os.path.realpath(wt), branch) in (branch, None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)


def _rel(path):
    return os.path.relpath(path, os.path.realpath(ROOT))


def _is_in(commit, ref):
    return sh(['git', 'merge-base', '--is-ancestor', commit, ref], check=False).returncode == 0


def _dirty(wt):
    """Why the files in worktree `wt` are not all committed, or None."""
    p = sh(['git', 'status', '--porcelain'], cwd=wt, check=False) if os.path.isdir(wt) else None
    if p is None:
        return None
    if p.returncode != 0:
        return 'git can\'t read its state'
    n = len(p.stdout.splitlines())
    return f'{n} file(s) not committed' if n else None


def in_the_way(branch, path, clear=False):
    """Why a task can't start on `branch` in the folder `path`, or None. What holds no work of its own is not in the way: a
    branch without commits, an empty folder. `clear` removes it."""
    if clear:
        sh(['git', 'worktree', 'prune'], check=False)
    known, path = _worktrees(), os.path.realpath(path)
    at = next((p for p, b in known.items() if b == branch), None)
    if sh(['git', 'rev-parse', '--verify', '--quiet', f'refs/heads/{branch}'], check=False).returncode == 0:
        n = int(sh(['git', 'rev-list', '--count', f'{REMOTE}/{BASE}..refs/heads/{branch}']).stdout)
        dirty = at and _dirty(at)
        if n or dirty:
            return f"branch {branch} exists" + (f' in {_rel(at)}' if at else '') + \
                f": {f'{n} commit(s) that are not on {BASE}' if n else dirty}"
        if clear:
            if at:
                sh(['git', 'worktree', 'remove', '--force', at])
            sh(['git', 'branch', '-D', branch])
    if path == at or not os.path.exists(path):
        return None
    if os.path.isdir(path) and not os.listdir(path):
        if clear:
            os.rmdir(path)
        return None
    return f"the folder {_rel(path)} exists" + (f' (branch {known[path]})' if known.get(path) else '')


def start_blockers(pid, tasks):
    """What would stop agents' tasks of Plan `pid` from starting, found before the run instead of one task at a time (L-087)."""
    out = []
    for t in tasks:
        if not os.path.isfile(os.path.join(STATE_DIR, f'{pid}-{t}.yaml')):
            why = in_the_way(f'task/{pid}-{t}', os.path.join(WORKTREES, f'{pid}-{t}'))
            out += [f'{t}: {why}'] if why else []
    return out


def _state(pid, task):
    p = os.path.join(STATE_DIR, f'{pid}-{task}.yaml')
    return (yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}


def owes_records(pid, tasks):
    """The merged tasks whose review rounds and usage never reached the protected branch: a person merged them with `sdlc/run
    merge --approve`, and nothing went on from there."""
    return [t for t in tasks if 'S6' in (steps := _state(pid, t).get('steps') or []) and 'S7' not in steps]


def _unsaved(branch, wt, st):
    """What would be lost with `branch` and its worktree, or None: files not committed, or commits that are neither on the
    protected branch nor pushed nor the head of the task's merged change request."""
    dirty = wt and _dirty(wt)
    if dirty:
        return dirty
    head = sh(['git', 'rev-parse', f'refs/heads/{branch}']).stdout.strip()
    if any(_is_in(head, f'refs/remotes/{REMOTE}/{b}') for b in (BASE, branch)):
        return None
    if branch.startswith('task/') and st.get('change_request'):   # the pushed branch is gone after a squash merge
        cr = platform().get_change_request(st['change_request']['number'])
        if cr['merged'] and cr['sha'] == head:
            return None
    return 'commits that were never pushed'


def leftovers(pid, done, version):
    """(what the tasks `done` of Plan `pid` left here and can go, what holds work that is nowhere else): each a list of
    (branch, its worktree or None, why it stays). Drafted revisions up to the Plan's `version` count as done."""
    at = {b: p for p, b in _worktrees().items() if b}
    gone, kept = [], []
    for b in sh(['git', 'for-each-ref', '--format=%(refname:lstrip=2)', 'refs/heads']).stdout.split():
        m = re.fullmatch(rf'(?:task|records|close|confirm|revert)/{pid}-(TASK-\d+)', b)
        r = re.fullmatch(rf'revise/{pid}-v(\d+)', b)
        if m and m.group(1) in done or r and int(r.group(1)) <= int(version or 0):
            why = _unsaved(b, at.get(b), _state(pid, m.group(1)) if m else {})
            (kept if why else gone).append((b, at.get(b), why))
    return gone, kept


def _name(branch, wt):
    return f'{branch}' + (f' ({_rel(wt)})' if wt else '')


def kept_lines(kept):
    return [f'kept: {_name(b, wt)}: {why}' for b, wt, why in kept]


def cmd_cleanup(a):
    """After a Plan's tasks: commit the records that merged tasks still owe, then remove the worktrees and local branches of
    its merged and dropped tasks. `signoff` and `auto` run it at the end of a Brief.

    Before: no wave is running in this checkout.
    Changes: `sdlc/run records` for each merged task that has none yet; then only local folders and branches. One that holds
    files not committed or commits never pushed stays, and is named. Tasks still in progress are not touched. With --dry-run,
    nothing.
    Stops: when a task's records don't get merged."""
    lock = os.path.join(ROOT, '.sdlc', 'wave.lock')
    if os.path.exists(lock):
        report(f'nothing: a wave is running ({open(lock).read().strip()}).', nxt='once it has ended, run this again',
               found=[f'if it is not, delete {os.path.relpath(lock, ROOT)}'], ok=False)
    done = merged_tasks() | dropped_tasks(ROOT, PLAN_ID)
    owed = [t for t in owes_records(PLAN_ID, TASKS) if t in done]
    if a.dry_run:
        gone, kept = leftovers(PLAN_ID, done, PLAN.get('version'))
        report(f'dry run of cleanup, {PLAN_ID}: nothing changed.', found=[f'records to commit: {t}' for t in owed] +
               [f'to remove: {_name(b, wt)}' for b, wt, _ in gone] + kept_lines(kept), nxt='`sdlc/run cleanup`')
    for t in owed:
        if subprocess.run([sys.executable, RUN_PY, 'records', t], cwd=ROOT, env={**os.environ, 'SDLC_PLAN': PLAN_REL}).returncode != 0:
            report(f'cleanup, {PLAN_ID}: the records of {t} are not merged (see above).',
                   nxt='`sdlc/run cleanup` again once the cause is gone: it resumes', waiting='you', ok=False)
    sh(['git', 'worktree', 'prune'], check=False)
    gone, kept = leftovers(PLAN_ID, done, PLAN.get('version'))
    removed = []
    for b, wt, _ in gone:   # no --force on the folder: git itself refuses one that got new files since
        p = sh(['git', 'worktree', 'remove', wt], check=False) if wt else None
        if p and p.returncode != 0:
            kept.append((b, wt, p.stderr.strip()))
            continue
        sh(['git', 'branch', '-D', b])
        removed.append(_name(b, wt))
    others = sorted({m.group(1) for b in _worktrees().values() if (m := re.match(r'task/(PLAN-\d+)-TASK-', b or ''))} - {PLAN_ID})
    report(f"cleanup, {PLAN_ID}: " + (f"{len(owed)} task(s) got their records, " if owed else '') +
           f"{len(removed)} leftover(s) removed.",
           found=[f'removed: {x}' for x in removed] + kept_lines(kept) +
           [f'{p} has worktrees here too: once its tasks are done, `sdlc/run --plan {p} cleanup`' for p in others],
           nxt='save what you need of what was kept (commit and push it, or delete it), then `sdlc/run cleanup`' if kept else None)
