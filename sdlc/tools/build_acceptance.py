"""Build a milestone acceptance report, ACC-<plan>-<MS> (conventions: Acceptance; templates/acceptance.yaml).
Usage: build_acceptance.py <PLAN-NNN.yaml> <MS-n> --merged <file with one TASK-n per line>
                           --runs <runs.yaml> [--previous <ACC file>] [--quarantine tests/quarantine.yaml] [--out FILE]
runs.yaml lists the pipeline runs on the test environment's branch, each downloaded into its own folder:
  - {id: '48261187408', url: …, workflow: Deploy, commit: <sha>, conclusion: success, dir: <folder>}
Results are the JUnit files in those folders (case IDs in test names, as check_cases.py reads them); evidence is every
other file whose path names a case (a folder TC-1.1.1/, or a file name with TC-1.1.1 or tc_1_1_1). Paths in the report
are '<run id>:<path in the run's download>'.

Per milestone: the acceptance criteria its tasks cover, grouped by story; every case that verifies one of them (left out:
cases retired by a consolidated Change proposal, L-102); per case its result over the runs: pass (it ran and every test named after it passed), fail, not_run or
quarantined; a story is accepted when every AC has a case, all its cases pass and the tasks covering it are merged.
A case whose implementing task is in a later milestone is listed as `later` (with that task and milestone) and judged in
that milestone's report: an AC can be covered by tasks of several milestones (L-048). A manual
case passes on the human confirm record of the task that owns it. NFR checks: the milestone's `verifies_nfr` tasks, pass
when the task is merged and its own cases pass.
Never marks a case passed without a run (Acceptance card). Keeps what people wrote in a previous version of the report:
pm_signoff, demo.clients, and every issue's classification and follow_up; issues the tool proposes carry
`source: generated` and are proposals until the PM classifies them. Prints the YAML (or writes --out); exit 0."""
import argparse, datetime, os, re, subprocess, sys, yaml
from check_cases import junit_results
from feature_lib import consolidated_cps
from sdlc_lib import (case_in_name, case_owners, dropped_tasks, find_artifact, find_root, retired_cases, proposal_items, brief_of,
                      _plain)

SOURCE = re.compile(r'`source:\s*([^`]+)`')
RESULT_ORDER = ('fail', 'quarantined', 'not_run', 'pass')


def case_key(cid):
    return [int(x) for x in cid[3:].split('.')]


def evidence_files(runs, own=None, root=None):
    """case id -> ['<run id>:<relative path>'] for every non-XML file whose path names a case (of `own`, L-041)."""
    from sdlc_lib import case_ref_in_name, first_design, resolve_case
    first = first_design(root) if own and root else {}
    out = {}
    for r in runs:
        top = r['dir']
        for d, _, files in os.walk(top):
            for f in files:
                if f.endswith('.xml') or f.endswith('.bin'):
                    continue
                rel = os.path.relpath(os.path.join(d, f), top).replace(os.sep, '/')
                parts = rel.split('/')   # only the file has an extension: a folder TC-1.1.1 is not "TC-1.1" plus ".1" (L-069)
                parts[-1] = os.path.splitext(parts[-1])[0]
                refs = [r_ for part in parts for r_ in [case_ref_in_name(part)] if r_]
                ids = {cid for t_, cid in (resolve_case(x, first) if own else x for x in refs)
                       if not own or t_ in (own, None)}
                for c in ids:
                    out.setdefault(c, []).append(f"{r['id']}:{rel}")
    return {c: sorted(v) for c, v in out.items()}


def review_refs(root, plan_id, task, merged):
    """Review record references of a task: every r<n> round, a human confirm record, or a note."""
    d = os.path.join(root, 'sdlc', 'reviews', plan_id, task)
    refs = []
    if os.path.isdir(d):
        rounds = sorted((f for f in os.listdir(d) if re.fullmatch(r'r\d+\.(ya?ml|md)', f)),
                        key=lambda f: int(re.match(r'r(\d+)', f).group(1)))
        refs += [f"{plan_id}/{task}/{os.path.splitext(f)[0]}" for f in rounds]
        if os.path.isfile(os.path.join(d, 'human.yaml')):
            refs.append(f'{plan_id}/{task}/human')
    if not refs:
        refs.append(f'{plan_id}/{task}: merged, before review records were kept' if task in merged
                    else f'{plan_id}/{task}: not merged')
    return refs


def human_confirmed(root, plan_id, task):
    p = os.path.join(root, 'sdlc', 'reviews', plan_id, task, 'human.yaml')
    if not os.path.isfile(p):
        return False
    rec = yaml.safe_load(open(p, encoding='utf-8')) or {}
    return (rec.get('human_decision') or {}).get('decision') == 'done'


def demo_sections(runbook_text, ms):
    heads = [re.sub(r'^#+\s*', '', l).strip() for l in runbook_text.split('\n') if re.match(r'^#{1,4}\s', l)]
    part_a = [h for h in heads if re.match(r'Part A\b', h)][:1]
    mine = [h for h in heads if re.search(rf'\b{re.escape(ms)}\b', h)]
    return part_a + mine


def usage_to_date(root, plan_id):
    """The Brief's usage totals so far (usage_report.py; slow on a long ledger, so callers building several reports
    compute it once). The totals and what was not measured, or {'error': …}."""
    try:
        b = brief_of(root, plan_id)
        out = subprocess.run([sys.executable, os.path.join(root, 'sdlc', 'tools', 'usage_report.py'), b, '--root', root,
                              '--format', 'yaml'], capture_output=True, text=True)
        if out.returncode != 0:
            return {'error': (out.stderr or '').strip()[:200]}
        full = yaml.safe_load(out.stdout) or {}
        return {'brief': b, 'total': full.get('total'), 'not_measured': full.get('not_measured')}
    except Exception as ex:                         # the report is still useful without the figures
        return {'error': str(ex)[:200]}


def digest_to_confirm(root, plan_id, task_ms, ms, digest=None):
    """The Brief's digest entries (sdlc/autonomy/BRF-NNN.yaml: autonomous decisions, postponed questions) still `to_confirm` that this milestone's
    sign-off waits for (L-052): every one except those of a task in a later milestone. `digest`: the file's content
    (e.g. read from the protected branch), or None to read it from `root`. Returns (Brief or None, [entries])."""
    try:
        b = brief_of(root, plan_id)
    except LookupError:
        return None, []
    if digest is None:
        p = os.path.join(root, 'sdlc', 'autonomy', f'{b}.yaml')
        digest = yaml.safe_load(open(p, encoding='utf-8')) if b and os.path.isfile(p) else None
    order = {m: n for n, m in enumerate(dict.fromkeys(task_ms.values()))}
    out = []
    for e in (digest or {}).get('entries') or []:
        if e.get('status') != 'to_confirm':
            continue
        m = re.fullmatch(rf'{re.escape(plan_id)}/(TASK-\d+)', str(e.get('subject') or '').strip())
        t_ms = task_ms.get(m.group(1)) if m else None
        if t_ms and ms in order and t_ms in order and order[t_ms] > order[ms]:
            continue
        out.append({'id': e.get('id'), 'kind': e.get('kind'), 'subject': e.get('subject'), 'link': e.get('link')})
    return b, out


def build(plan_path, ms, merged, runs, previous=None, quarantine=None, root=None, usage=None, digest=None):
    root = root or find_root(os.path.dirname(os.path.abspath(plan_path)))
    plan = yaml.safe_load(open(plan_path, encoding='utf-8'))
    pid = plan['id']
    mil = next((m for m in plan['milestones'] if m['id'] == ms), None)
    if not mil:
        raise SystemExit(f'{ms} is not a milestone of {pid}')
    dropped = dropped_tasks(root, pid) - set(merged)   # left out of the Brief by the human (hands-off mode)
    tasks = [t for t in plan['tasks'] if t['milestone'] == ms and t['id'] not in dropped]
    tst_id = next(p['id'] for p in plan['parents'] if p['id'].startswith('TST-'))
    tst = yaml.safe_load(open(find_artifact(root, tst_id), encoding='utf-8'))
    tst_ver = tst.get('version')
    spec_id = next(p['id'] for p in tst['parents'] if p['id'].startswith('CP-'))
    spec_items_ = proposal_items(open(find_artifact(root, spec_id), encoding='utf-8').read())
    # A case retires here once the Change proposal that supersedes it is consolidated, so delivered (L-102): one that is only
    # approved, in a Brief that runs beside this one, says nothing about what this milestone delivers.
    delivered = set(consolidated_cps(root))
    retired = {ref for ref, new in retired_cases(root).items() if new.split('/', 1)[0] in delivered}
    cases = {c['id']: c for c in tst['test_cases'] if f"{tst_id}/{c['id']}" not in retired}
    impl, _ = case_owners(plan)
    quarantine = quarantine or {}
    ms_order = {m['id']: n for n, m in enumerate(plan['milestones'])}
    task_ms = {t['id']: t.get('milestone') for t in plan['tasks']}

    def later_ms(cid):
        """The later milestone whose task implements [cid], or None when it belongs to this milestone or an earlier one."""
        m = task_ms.get(impl.get(cid))
        return m if m in ms_order and ms_order[m] > ms_order[ms] else None

    per_run = {r['id']: junit_results([r['dir']], tst_id, root) for r in runs}
    ev = evidence_files(runs, tst_id, root)
    by_url = {r['id']: r.get('url') or r['id'] for r in runs}

    def case_entry(cid):
        c = cases[cid]
        tests = [(rid, n, st) for rid, res in per_run.items() for n, st in res.get(cid, [])]
        if cid in quarantine:
            result = 'quarantined'
        elif c.get('level') == 'manual':
            owner = impl.get(cid)
            result = 'pass' if owner and human_confirmed(root, pid, owner) else 'not_run'
        elif any(st == 'fail' for _, _, st in tests):
            result = 'fail'
        elif tests and all(st == 'pass' for _, _, st in tests):   # as check_cases.py: a skipped one proves nothing (L-069)
            result = 'pass'
        else:
            result = 'not_run'
        e = {'id': cid, 'level': c.get('level'), 'result': result,
             'run': sorted({by_url[rid] for rid, _, _ in tests})}
        if c.get('level') == 'manual' and impl.get(cid):
            e['run'] = [f"{pid}/{impl[cid]}/human"] if result == 'pass' else []
        bad = sorted(f'{n} [{st}] (run {rid})' for rid, n, st in tests if st != 'pass')
        if bad:
            e['failing_tests'] = bad
        e['evidence'] = ev.get(cid, [])
        return e

    # ACs this milestone's tasks cover, grouped by story, in Change proposal order
    covering = {}
    for t in tasks:
        for ac in t.get('covers') or []:
            covering.setdefault(ac, []).append(t['id'])
    order = {f'{spec_id}/{iid}': n for n, iid in enumerate(spec_items_)}
    acs = sorted(covering, key=lambda a: order.get(a, 10 ** 6))
    stories, entries = {}, {}
    for ac in acs:
        story = ac.split('/')[-1].split('.')[0]
        sid = f'{spec_id}/{story}' if not ac.startswith(spec_id) else ac.rsplit('.', 1)[0]
        line = (spec_items_.get(ac.split('/', 1)[-1]) or {}).get('line', '')
        m = SOURCE.search(_plain(line))
        acc_cases = sorted((cid for cid, c in cases.items() if ac in (c.get('verifies') or []) and impl.get(cid) not in dropped), key=case_key)
        for cid in acc_cases:
            if later_ms(cid):
                entries.setdefault(cid, {'id': cid, 'level': cases[cid].get('level'), 'result': 'later',
                                         'task': impl.get(cid), 'milestone': later_ms(cid)})
            else:
                entries.setdefault(cid, case_entry(cid))
        refs = [r for t in sorted(set(covering[ac]), key=lambda x: int(x.split('-')[1]))
                for r in review_refs(root, pid, t, merged)]
        stories.setdefault(sid, []).append({
            'id': ac, 'source': m.group(1).strip() if m else 'unknown',
            'tasks': sorted(set(covering[ac]), key=lambda x: int(x.split('-')[1])),
            'cases': [entries[cid] for cid in acc_cases], 'review': refs})

    story_list, problems = [], []
    for sid, ac_list in stories.items():
        ok = True
        for a in ac_list:
            if not [c for c in a['cases'] if c['result'] != 'later']:
                a['note'] = 'every case of this AC is implemented in a later milestone'
            if not a['cases']:
                ok = False; problems.append((a['id'], f"{a['id']}: no test case verifies it"))
            if any(c['result'] not in ('pass', 'later') for c in a['cases']):
                ok = False
            if any(t not in merged for t in a['tasks']):
                ok = False
                problems.append((a['id'], f"{a['id']}: covering task(s) not merged: "
                                          + ', '.join(t for t in a['tasks'] if t not in merged)))
        story_list.append({'id': sid, 'status': 'accepted' if ok else 'not_accepted', 'acceptance_criteria': ac_list})

    nfr_checks = []
    for t in tasks:
        own = [entries.get(c) or case_entry(c) for c in t.get('tests') or [] if c in cases]
        for nfr in t.get('verifies_nfr') or []:
            if t['id'] not in merged:
                st = 'not_run'
            elif any(c['result'] == 'fail' for c in own):
                st = 'fail'
            elif any(c['result'] != 'pass' for c in own):
                st = 'not_run'
            else:
                st = 'pass'
            nfr_checks.append({'id': nfr, 'task': t['id'], 'status': st,
                               'evidence': review_refs(root, pid, t['id'], merged) + [c['id'] for c in own]})

    unmerged = [t['id'] for t in tasks if t['id'] not in merged]
    left_out = [t['id'] for t in plan['tasks'] if t['milestone'] == ms and t['id'] in dropped]
    counts = {'passed': 0, 'failed': 0, 'quarantined': 0, 'not_run': 0, 'later': 0}
    key = {'pass': 'passed', 'fail': 'failed', 'quarantined': 'quarantined', 'not_run': 'not_run', 'later': 'later'}
    for e in entries.values():
        counts[key[e['result']]] += 1
    auto = sum(1 for c in cases.values() if c.get('level') != 'manual')
    if usage is None:
        usage = usage_to_date(root, pid)
    prev = previous or {}
    runbook = os.path.join(os.path.dirname(plan_path), 'runbooks', 'acceptance-demo.md')
    demo = {'runbook': os.path.relpath(runbook, os.path.dirname(plan_path)).replace(os.sep, '/') if os.path.isfile(runbook) else None,
            'sections': demo_sections(open(runbook, encoding='utf-8').read(), ms) if os.path.isfile(runbook) else [],
            'clients': (prev.get('demo') or {}).get('clients') or []}

    # issues: what people wrote is kept; the tool proposes one per case or AC that keeps a story from being accepted
    old = prev.get('issues') or []
    kept = [i for i in old if i.get('source') != 'generated']
    old_gen = {i.get('about'): i for i in old if i.get('source') == 'generated'}
    gen = []
    for e in sorted(entries.values(), key=lambda e: case_key(e['id'])):
        if e['result'] in ('pass', 'later'):
            continue
        text = {'fail': 'fails: ' + '; '.join(e.get('failing_tests') or []),
                'not_run': 'no human confirm record' if e['level'] == 'manual' else
                           'not every test ran: ' + '; '.join(e['failing_tests']) if e.get('failing_tests') else
                           'no test result in these runs',
                'quarantined': 'quarantined (counts as not passing)'}[e['result']]
        gen.append((e['id'], text, 'bug' if e['result'] == 'fail' else None))
    gen += [(about, text, None) for about, text in problems]
    gen += [(t, f'{t} is not merged', None) for t in unmerged]
    issues, n = [], 0
    used = {i.get('id') for i in old}   # also the ids that proposed issues keep, so a new one never takes them (L-069)
    for about, text, proposal in gen:
        o = old_gen.get(about) or {}
        while True:
            n += 1
            if f'I-{n}' not in used:
                break
        issue = {'id': o.get('id') or f'I-{n}', 'about': about, 'text': text, 'source': 'generated',
                 'proposed': proposal, 'classification': o.get('classification'), 'follow_up': o.get('follow_up')}
        used.add(issue['id'])
        issues.append(issue)
    issues = kept + issues

    # Rounds (L-027): a rejected sign-off ends a round, not the milestone. It is kept, with the runs and the stories it was
    # based on, and the report starts the next round; only an accepted sign-off freezes it.
    rounds = list(prev.get('rounds') or [])
    signoff = prev.get('pm_signoff') or {}
    if signoff.get('decision') == 'rejected':
        ps = prev.get('summary') or {}
        rounds.append({'round': prev.get('round') or len(rounds) + 1, 'decision': 'rejected', 'by': signoff.get('by'),
                       'at': signoff.get('at'), 'notes': signoff.get('notes') or '',
                       'runs': [r.get('id') for r in prev.get('runs') or []],
                       'stories_accepted': f"{ps.get('stories_accepted')}/{ps.get('stories_total')}"})
        signoff = {}
    signoff = signoff if signoff.get('decision') else {'decision': None, 'by': None, 'at': None, 'notes': ''}
    # UX review (L-029): with a UX design in the Plan's parents, the PM also judges the screens against its mockups
    ux_review = None
    upar = next((p for p in plan['parents'] if str(p['id']).startswith('UXD-')), None)
    if upar:
        ut = open(find_artifact(root, upar['id']), encoding='utf-8').read()
        um = re.match(r'---\n(.*?)\n---\n', ut, re.S)
        ufm = yaml.safe_load(um.group(1)) if um else {}
        sec = re.search(r'^## 3\. Screens\s*$(.*?)(?=^## )', ut, re.M | re.S)
        rows = [[c.strip() for c in l.strip().strip('|').split('|')] for l in (sec.group(1) if sec else '').splitlines()
                if l.strip().startswith('|') and not re.match(r'^\|[-\s|:]+\|$', l.strip())][1:]
        ux_review = {'ux_design': f"{upar['id']} v{upar.get('version')}",
                     'mockups': [m for m in ufm.get('mockups') or [] if isinstance(m, dict)],
                     'screens': [r[0] for r in rows if r and r[0]]}
    # Autonomous decisions (L-052): what no human decided yet is confirmed or overturned before the milestone is accepted
    dig_brief, dig = digest_to_confirm(root, pid, task_ms, ms, digest)
    num = pid.split('-')[1]
    commits = sorted({r.get('commit', '')[:12] for r in runs if r.get('commit')})
    report = {
        'id': f'ACC-{num}-{ms}', 'type': 'acceptance', 'plan': pid, 'plan_version': plan.get('version'),
        'test_design': f'{tst_id} v{tst_ver}', 'milestone': ms, 'milestone_goal': mil.get('goal', ''),
        'environment': 'dev', 'build': commits,
        'generated': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M'),
        'runs': [{k: r.get(k) for k in ('id', 'url', 'workflow', 'commit', 'conclusion')} for r in runs],
        'summary': {
            'stories_accepted': sum(s['status'] == 'accepted' for s in story_list), 'stories_total': len(story_list),
            'cases': counts, 'tasks_not_merged': unmerged, **({'tasks_dropped': left_out} if left_out else {}),
            'inferred_acs': [ac['id'] for st in story_list for ac in st['acceptance_criteria'] if ac['source'] == 'inferred'],
            'automation': f"{round(100 * auto / max(len(cases), 1))}% of {tst_id}'s {len(cases)} cases",
            'nfr_checks': nfr_checks, 'decisions_to_confirm': len(dig), 'usage_to_date': usage},
        'stories': story_list, 'demo': demo, 'ux_review': ux_review,
        'autonomy': {'digest': f'sdlc/autonomy/{dig_brief}.yaml', 'to_confirm': dig} if dig else None,
        'issues': issues,
        'rounds': rounds, 'round': len(rounds) + 1,
        'pm_signoff': signoff,
    }
    return report


def signoff_problems(report, decision='accepted'):
    """Why the PM can't sign off with `decision` yet (conventions: Acceptance rule 2). [] when they can."""
    out = []
    if decision == 'accepted':
        s = report['summary']
        if s['stories_accepted'] != s['stories_total']:
            out.append(f"{s['stories_total'] - s['stories_accepted']} of {s['stories_total']} stories not accepted")
        out += [f"{n['id']} ({n['task']}): {n['status']}" for n in s['nfr_checks'] if n['status'] != 'pass']
        out += [f'{t} is not merged' for t in s['tasks_not_merged']]
        aut = report.get('autonomy') or {}
        if aut.get('to_confirm'):
            b = os.path.splitext(os.path.basename(aut['digest']))[0]
            out.append(f"{len(aut['to_confirm'])} decision(s) not confirmed in {aut['digest']}: "
                       f"{', '.join(str(e['id']) for e in aut['to_confirm'])} (`sdlc/run digest {b}`: --confirm, or "
                       f"--overturn with your answer)")
    out += [f"{i['id']} ({i['about']}): not classified (bug | proposal_change | new_brief)" for i in report['issues']
            if i.get('source') != 'generated' and i.get('classification') not in ('bug', 'proposal_change', 'new_brief')]
    return out


HEADER = ('# {id}: acceptance report for {plan}/{milestone}, generated by sdlc/tools/build_acceptance.py\n'
          '# (conventions: Acceptance). Regenerated by `sdlc/run accept {milestone}` until the PM accepts it; frozen after. A rejected\n'
          '# sign-off is kept in `rounds`, and the next run starts round {round}+1.\n'
          '# Only pm_signoff, demo.clients and issues[].classification / follow_up are written by people.\n')


def dump(report):
    return HEADER.format(**report) + yaml.safe_dump(report, sort_keys=False, allow_unicode=True, width=120)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    ap.add_argument('plan'); ap.add_argument('milestone')
    ap.add_argument('--merged', required=True); ap.add_argument('--runs', required=True)
    ap.add_argument('--previous'); ap.add_argument('--quarantine'); ap.add_argument('--out')
    ap.add_argument('--usage', help="YAML file with the usage figures (usage_to_date's output); default: computed")
    a = ap.parse_args()
    merged = {l.strip() for l in open(a.merged) if l.strip()}
    runs = yaml.safe_load(open(a.runs)) or []
    prev = yaml.safe_load(open(a.previous)) if a.previous and os.path.isfile(a.previous) else None
    q = {}
    if a.quarantine and os.path.isfile(a.quarantine):
        q = {x['case']: x for x in yaml.safe_load(open(a.quarantine)) or []}
    usage = yaml.safe_load(open(a.usage)) if a.usage else None
    text = dump(build(a.plan, a.milestone, merged, runs, prev, q, usage=usage))
    if a.out:
        open(a.out, 'w', encoding='utf-8').write(text)
    else:
        print(text)


if __name__ == '__main__':
    main()
