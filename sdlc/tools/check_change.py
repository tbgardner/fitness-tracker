"""Check that a change request stays inside its Plan task (conventions: Review rule 3 `scope`; Test design rules 8–9).
Usage: check_change.py <PLAN-NNN.yaml> <TASK-n> --changed <file-with-paths | -> [--repo <root>] [--title "<CR title>"]
       (--title: the change request's title; one written with a task number from before a renumbering
        (the plan's `renumbered`) is checked against the task's current number, with a warning)
       (paths relative to the repository root, one per line; e.g. from `git diff --name-only --no-renames <base>...HEAD`)
Checks:
  1. No protected framework or artifact path is changed.
  2. A test task changes only acceptance-test paths, and names every case in `writes_tests` in a test there.
     A case in its `retires_tests` (retired by a later Change proposal, Change proposal rule 10) is named in no test any more.
     A harness task (`type: test` with neither `writes_tests` nor `retires_tests`) may change acceptance-test paths,
     tests and support code alike (it moves tests onto its helpers), and otherwise only its components' paths (4).
  5. A change to sdlc/scope.yaml may not add paths to `acceptance_support` or `acceptance_tests`, nor drop any from
     `protected`: what the tests and the framework protect is a human's change, never a Plan task's (L-040).
  3. Any other task changes no acceptance-test path, and names every unit-level case in `tests` in a test outside it.
     Exception: the `acceptance_support` paths of sdlc/scope.yaml (harness fixes, conventions: Task execution) give
     a warning: the change request lists them under *Harness fixes*, and its review becomes human.
  4. With sdlc/scope.yaml: every changed path belongs to one of the task's components or its `may_change` entries,
     or to `shared_paths` (warning). A `may_change` entry never allows a protected or acceptance-test path.
A change of only the task's approved close record (sdlc/reviews/<plan>/<task>/no-change.yaml, written by
`sdlc/run close`) and usage entries passes: the task needed no code change. So does a change of only a human
task's confirm record (sdlc/reviews/<plan>/<task>/human.yaml, written by `sdlc/run confirm`) and usage entries.
Exit code 1 on any error."""
import argparse, os, re, sys, yaml
from sdlc_lib import (Artifacts, find_root, load_scope, matches, overlaps, case_source_re, first_design, task_from_title,
                      retired_cases, needs_prefix)

DEFAULT_PROTECTED = ['sdlc/artifacts/**', 'sdlc/features/**', 'sdlc/templates/**', 'sdlc/tools/**', 'sdlc/agents/**',
                     'sdlc/conventions.md', 'sdlc/constitution.md', 'sdlc/reviews/**', 'sdlc/usage/**']
TEXT_EXT = ('.kt', '.kts', '.java', '.ts', '.tsx', '.js', '.py', '.swift', '.yaml', '.yml', '.json', '.feature', '.md')


def texts(root, include, exclude):
    """(path, text) of every text file under the include globs and not under the exclude globs."""
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x not in ('.git', 'build', 'node_modules', '.gradle', 'cdk.out')]
        for f in files:
            rel = os.path.relpath(os.path.join(d, f), root).replace(os.sep, '/')
            if not f.endswith(TEXT_EXT) or not matches(rel, include) or matches(rel, exclude):
                continue
            try:
                yield rel, open(os.path.join(d, f), encoding='utf-8').read()
            except (UnicodeDecodeError, OSError):
                continue


def files_naming_retired(root, refs, include, exclude):
    """'TST-NNN/TC-…' -> files that still name that case. A test of a later Test design's case with the same number
    ("TST-002 TC-1.1.1") doesn't name TST-001's; a bare number means the earliest Test design that has it (L-041)."""
    first, found = first_design(root), {r: [] for r in refs}
    pats = {}
    for r in refs:
        cid = r.split('/')[-1]
        us = 'tc_' + cid[3:].replace('.', '_')
        pats[r] = re.compile(r'(?<![\w.])(?:(?:TST-(\d{3})[ /:_]+)?' + re.escape(cid) + r'(?!\.?\d)|(?i:(?:tst_(\d{3})_)?'
                             + us + r'(?!\d)))')
    for rel, text in texts(root, include, exclude):
        for r, p in pats.items():
            tst, cid = r.split('/')
            if any((f'TST-{m.group(1) or m.group(2)}' if m.group(1) or m.group(2) else first.get(cid)) == tst
                   for m in p.finditer(text)):
                found[r].append(rel)
    return found


def files_naming(root, case_ids, include, exclude, tst=None):
    """case id -> files (under include globs, not under exclude globs) whose text contains the id as a whole token. An id
    that an earlier Test design also has must appear with `tst` in front (TST-002 TC-1.2.1, L-041)."""
    found = {c: [] for c in case_ids}
    pre = needs_prefix(root, tst) if tst else set()
    pats = {c: case_source_re(c, tst if c in pre else None) for c in case_ids}
    for rel, text in texts(root, include, exclude):
        for c, p in pats.items():
            if p.search(text):
                found[c].append(rel)
    return found


def scope_widening(root):
    """Errors for a sdlc/scope.yaml that adds to `acceptance_support` or `acceptance_tests`, or drops from `protected`,
    compared with the protected branch (the merge base with the branch it goes into, else HEAD~1)."""
    import subprocess
    def git(*args):
        p = subprocess.run(['git', *args], cwd=root, capture_output=True, text=True)
        return p.stdout if p.returncode == 0 else None
    target = os.environ.get('SDLC_BASE') or os.environ.get('GITHUB_BASE_REF') or os.environ.get('CI_MERGE_REQUEST_TARGET_BRANCH_NAME') or 'main'
    base = (git('merge-base', 'HEAD', f'origin/{target}') or git('rev-parse', 'HEAD~1') or '').strip()
    old_text = git('show', f'{base}:sdlc/scope.yaml') if base else None
    if old_text is None:
        return ['sdlc/scope.yaml changed, and its version on the protected branch could not be read to compare']
    old = yaml.safe_load(old_text) or {}
    new = yaml.safe_load(open(os.path.join(root, 'sdlc', 'scope.yaml'), encoding='utf-8')) or {}
    as_list = lambda v: [v] if isinstance(v, str) else list(v or [])
    err = [f'sdlc/scope.yaml: {key} gains {p!r}: a Plan task may not widen it (only a human change may)'
           for key in ('acceptance_support', 'acceptance_tests')
           for p in as_list(new.get(key)) if p not in as_list(old.get(key))]
    err += [f'sdlc/scope.yaml: protected loses {p!r}: a Plan task may not narrow it (only a human change may)'
            for p in as_list(old.get('protected')) if p not in as_list(new.get('protected'))]
    return err


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('plan'); ap.add_argument('task')
    ap.add_argument('--changed', required=True); ap.add_argument('--repo'); ap.add_argument('--title')
    a = ap.parse_args()
    root = os.path.abspath(a.repo) if a.repo else find_root(os.path.dirname(os.path.abspath(a.plan)))
    plan = yaml.safe_load(open(a.plan, encoding='utf-8'))
    err, warn = [], []
    if a.title:
        tid, note = task_from_title(plan, a.title)
        if note:
            warn.append(f'{note}: checking {tid}'); a.task = tid
    task = next((t for t in plan['tasks'] if t['id'] == a.task), None)
    if not task:
        sys.exit(f'error: {a.task} not in {plan["id"]}')
    src = sys.stdin if a.changed == '-' else open(a.changed, encoding='utf-8')
    changed = sorted({l.strip().replace('\\', '/') for l in src if l.strip()})
    # A no-change close (`sdlc/run close`): the task's own close record, approved by a human, and usage entries,
    # nothing else. The task needed no code; its cases passed in pipeline runs of the protected branch.
    record = f'sdlc/reviews/{plan["id"]}/{a.task}/no-change.yaml'
    if record in changed and all(p == record or matches(p, ['sdlc/usage/**']) for p in changed):
        rec = os.path.join(root, record)
        doc = yaml.safe_load(open(rec, encoding='utf-8')) if os.path.isfile(rec) else None
        ok = isinstance(doc, dict) and doc.get('type') == 'no_change_close' and \
            doc.get('task') == f'{plan["id"]}/{a.task}' and (doc.get('human_decision') or {}).get('decision') == 'approved'
        print(f'{plan["id"]}/{a.task}: {len(changed)} changed paths, a no-change close record')
        print('change checks passed' if ok else f'{record}: not an approved no_change_close record of {a.task}')
        sys.exit(0 if ok else 1)
    # A human task confirmed done (`sdlc/run confirm`): its confirm record and usage entries, nothing else.
    record = f'sdlc/reviews/{plan["id"]}/{a.task}/human.yaml'
    if record in changed and all(p == record or matches(p, ['sdlc/usage/**']) for p in changed):
        rec = os.path.join(root, record)
        doc = yaml.safe_load(open(rec, encoding='utf-8')) if os.path.isfile(rec) else None
        ok = task.get('executor') == 'human' and isinstance(doc, dict) and doc.get('type') == 'human_task_confirm' and \
            doc.get('task') == f'{plan["id"]}/{a.task}' and (doc.get('human_decision') or {}).get('decision') == 'done'
        print(f'{plan["id"]}/{a.task}: {len(changed)} changed paths, a human task confirm record')
        print('change checks passed' if ok else f'{record}: not a confirm record of human task {a.task}')
        sys.exit(0 if ok else 1)
    scope = load_scope(root)
    acc = [(scope or {}).get('acceptance_tests', 'tests/acceptance/**')]
    protected = (scope or {}).get('protected', DEFAULT_PROTECTED)

    # cases and their levels
    arts = Artifacts(os.path.dirname(os.path.abspath(a.plan)))
    tst_id = next(p['id'] for p in plan['parents'] if p['id'].startswith('TST-'))
    levels = {c['id']: c['level'] for c in arts.data(tst_id)['test_cases']}

    # 1. protected paths
    err += [f'protected path changed: {p}' for p in changed if matches(p, protected)]

    is_test_task = task['type'] == 'test' and (task.get('writes_tests') or task.get('retires_tests'))
    is_harness_task = task['type'] == 'test' and not is_test_task
    if 'sdlc/scope.yaml' in changed:   # 5. no Plan task widens what is support or narrows what is protected
        err += scope_widening(root)
    if task.get('retires_tests'):
        retired = retired_cases(root)
        err += [f'{c}: in retires_tests but not a retired case (TST-NNN/TC-…, its AC superseded by an approved Change proposal)'
                for c in task['retires_tests'] if c not in retired]
        left = files_naming_retired(root, sorted(c for c in task['retires_tests'] if c in retired), acc, protected)
        err += [f'{c}: retired, but still named in {", ".join(fs)}' for c, fs in left.items() if fs]
    if is_test_task:
        # 2. test task: only acceptance paths; every written case named in a test
        err += [f'test task changed a non-acceptance path: {p}' for p in changed
                if not matches(p, acc) and not matches(p, protected)]
        found = files_naming(root, task.get('writes_tests') or [], acc, protected, tst_id)
        pre = needs_prefix(root, tst_id)
        err += [f'{c}: no acceptance test names this case' +
                (f' (with its Test design: "{tst_id} {c}", as an earlier Test design also has {c})' if c in pre else '')
                for c, fs in found.items() if not fs]
    elif is_harness_task:
        # 2 (harness task): acceptance paths allowed, tests and support alike; the rest is checked in 4
        moved = [p for p in changed if matches(p, acc)]
        if moved:
            warn.append(f'harness task changed {len(moved)} acceptance-test path(s): the review checks that no assertion, '
                        f'case data or expected result changed')
    else:
        # 3. implementing task: no acceptance paths; unit cases named outside them
        support = (scope or {}).get('acceptance_support') or []
        for p in changed:
            if matches(p, acc) and matches(p, support):
                warn.append(f'harness fix (list it under *Harness fixes*; the review becomes human): {p}')
            elif matches(p, acc):
                err.append(f'implementing task changed an acceptance test: {p}')
        unit = [c for c in task.get('tests', []) if levels.get(c) == 'unit']
        if unit:
            found = files_naming(root, unit, ['**'], acc + protected, tst_id)
            err += [f'{c}: unit-level case not named in any test' for c, fs in found.items() if not fs]

    # 4. components
    if scope:
        comps = scope.get('components', {})
        mine = [g for c in task['components'] for g in (comps.get(c) or {}).get('paths', [])]
        extra = task.get('may_change', [])
        err += [f'may_change entry overlaps a protected or acceptance-test path: {g}' for g in extra
                if overlaps(g, protected + acc)]
        mine += [g for g in extra if not overlaps(g, protected + acc)]
        others = {c: (v or {}).get('paths', []) for c, v in comps.items() if c not in task['components']}
        shared = scope.get('shared_paths', [])
        for p in changed:
            if matches(p, protected) or matches(p, acc):
                continue
            if matches(p, mine):
                continue
            if matches(p, shared):
                warn.append(f'shared path changed (list it in the change request): {p}'); continue
            owner = [c for c, g in others.items() if matches(p, g)]
            err.append(f'{p}: belongs to {", ".join(owner)}, not to {a.task} ({", ".join(task["components"])})'
                       if owner else f'{p}: not in any component of sdlc/scope.yaml')
    else:
        warn.append('sdlc/scope.yaml not found: component check skipped')

    print(f'{plan["id"]}/{a.task}: {len(changed)} changed paths, type {task["type"]}')
    for w in warn:
        print(f'warning: {w}')
    print('\n'.join(err) if err else 'change checks passed')
    sys.exit(1 if err else 0)


if __name__ == '__main__':
    main()
