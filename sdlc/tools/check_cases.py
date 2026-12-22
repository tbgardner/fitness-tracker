"""Gate test results per test case (Test design rules 8, 9, 13).
Usage: check_cases.py <PLAN-NNN.yaml> --results <JUnit XML files or folders ...>
                      (--merged <file with one TASK-n per line> | --git-log <file with merged change request titles>)
                      [--current TASK-n] [--levels unit contract ...] [--quarantine tests/quarantine.yaml] [--today YYYY-MM-DD]
A case is REQUIRED when its implementing task (`tests`) is merged or is the current change request's task;
otherwise PENDING (its acceptance test may fail, test-first). Required cases must have at least one test whose
name starts with the case ID (TC-4.4.1, or tc_4_4_1 where names can't hold dots), and every such test must pass. Manual-level cases are skipped.
A case ID that an earlier Test design also has is named with its Test design (TST-002 TC-1.2.1, tst_002_tc_1_2_1); a bare
ID is the first Test design's. Tests of another Test design's cases are left out of this Plan's gate (L-041).
Quarantined cases (max 5 working days, with an issue) are reported as not passing but don't fail the check;
an expired quarantine does. A case whose acceptance criterion an approved later Change proposal supersedes (`supersedes:`,
Change proposal rule 10) is RETIRED: never required; a test still named after it is reported. --levels limits the gate to the levels this pipeline runs (e.g. unit contract
integration ui); cases at other levels are reported as not run here. Exit code 1 on any error."""
import argparse, datetime, os, re, sys, yaml
import xml.etree.ElementTree as ET
from sdlc_lib import (Artifacts, case_owners, case_ref_in_name, find_root, retired_cases, first_design, resolve_case,
                      needs_prefix, task_from_title)


def junit_results(paths, own=None, root=None):
    """case id -> list of (test name, status) with status pass | fail | skip. With `own` (a Test design id), only the
    tests whose case resolves to `own` or to no Test design (so the gate still reports them) count (L-041)."""
    first = first_design(root) if own and root else {}
    files = []
    for p in paths:
        if os.path.isdir(p):
            files += [os.path.join(d, f) for d, _, fs in os.walk(p) for f in fs if f.endswith('.xml')]
        else:
            files.append(p)
    res = {}
    for f in sorted(files):
        for tc in ET.parse(f).getroot().iter('testcase'):
            name = tc.get('name', '')
            ref = case_ref_in_name(name)
            if not ref:
                continue
            tst, cid = resolve_case(ref, first) if own else ref
            if own and tst not in (own, None):
                continue
            if tc.find('failure') is not None or tc.find('error') is not None:
                st = 'fail'
            elif tc.find('skipped') is not None:
                st = 'skip'
            else:
                st = 'pass'
            res.setdefault(cid, []).append((name, st))
    return res


def working_days(a, b):
    d, n = a, 0
    while d < b:
        d += datetime.timedelta(days=1)
        n += d.weekday() < 5
    return n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('plan'); ap.add_argument('--results', nargs='+', required=True)
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument('--merged'); g.add_argument('--git-log')
    ap.add_argument('--current'); ap.add_argument('--quarantine'); ap.add_argument('--today')
    ap.add_argument('--levels', nargs='+')
    a = ap.parse_args()
    plan = yaml.safe_load(open(a.plan, encoding='utf-8'))
    arts = Artifacts(os.path.dirname(os.path.abspath(a.plan)))
    tst_id = next(p['id'] for p in plan['parents'] if p['id'].startswith('TST-'))
    cases = {c['id']: c for c in arts.data(tst_id)['test_cases']}
    impl, _ = case_owners(plan)
    retired = retired_cases(find_root(os.path.dirname(os.path.abspath(a.plan))))

    if a.merged:
        merged = {l.strip() for l in open(a.merged) if l.strip()}
    else:
        # a title from before a renumbering names the task's old number (Plan rule 13)
        merged = {tid for l in open(a.git_log, encoding='utf-8') if (tid := task_from_title(plan, l)[0])}
    if a.current:
        merged.add(a.current)

    quarantine = {}
    if a.quarantine and os.path.isfile(a.quarantine):
        for q in yaml.safe_load(open(a.quarantine)) or []:
            quarantine[q['case']] = q
    today = datetime.date.fromisoformat(a.today) if a.today else datetime.date.today()

    root = find_root(os.path.dirname(os.path.abspath(a.plan)))
    results = junit_results(a.results, tst_id, root)
    prefixed = needs_prefix(root, tst_id)
    err, counts = [], {'required_pass': 0, 'required_fail': 0, 'pending': 0, 'pending_pass': 0,
                       'quarantined': 0, 'manual': 0, 'not_run_here': 0, 'retired': 0}
    notes = []
    for cid, c in sorted(cases.items(), key=lambda kv: [int(x) for x in kv[0][3:].split('.')]):
        if f'{tst_id}/{cid}' in retired:
            counts['retired'] += 1
            if results.get(cid):
                notes.append(f"{cid}: retired (superseded by {retired[f'{tst_id}/{cid}']}), but a test is still named after it")
            continue
        if c.get('level') == 'manual':
            counts['manual'] += 1; continue
        if a.levels and c.get('level') not in a.levels:
            counts['not_run_here'] += 1; continue
        required = impl.get(cid) in merged
        runs = results.get(cid, [])
        passed = bool(runs) and all(st == 'pass' for _, st in runs)
        if cid in quarantine:
            q = quarantine[cid]
            age = working_days(datetime.date.fromisoformat(str(q['since'])), today)
            counts['quarantined'] += 1
            if not q.get('issue'):
                err.append(f'{cid}: quarantined without an issue')
            if age > 5:
                err.append(f'{cid}: quarantined for {age} working days (max 5)')
            continue
        if not required:
            counts['pending'] += 1
            counts['pending_pass'] += passed
            continue
        if passed:
            counts['required_pass'] += 1
        else:
            counts['required_fail'] += 1
            if not runs:
                err.append(f'{cid}: required (implemented by {impl.get(cid)}) but no test is named after it' +
                           (f' (its name must start with "{tst_id} {cid}": an earlier Test design also has {cid})'
                            if cid in prefixed else ''))
            else:
                bad = [f'{n} [{st}]' for n, st in runs if st != 'pass']
                err.append(f'{cid}: required (implemented by {impl.get(cid)}) and not passing: ' + '; '.join(bad))
    unknown = sorted(set(results) - set(cases))
    err += [f'{u}: test named after a case that is not in {tst_id}' for u in unknown]

    print(f"{plan['id']}: merged {len(merged)} tasks; required cases {counts['required_pass']} passing, "
          f"{counts['required_fail']} not passing; pending {counts['pending']} ({counts['pending_pass']} already passing); "
          f"quarantined {counts['quarantined']}; manual {counts['manual']}; other levels {counts['not_run_here']}; "
          f"retired {counts['retired']}")
    for n in notes:
        print(f'note: {n}')
    print('\n'.join(err) if err else 'case checks passed')
    sys.exit(1 if err else 0)


if __name__ == '__main__':
    main()
