"""Release records (conventions: Release; L-060): what is accepted and not released yet, a new REL built from it,
and what stops a REL's approval.
Usage: build_release.py                                    the accepted milestones not in a release yet, and open releases
       build_release.py --new --version 1.0.0 [--targets android,ios] [--milestones PLAN-001/MS-1,…] [--out FILE]
                                                           a new REL record (the generated parts) to stdout or FILE
       build_release.py --check REL-NNN                    what stops its approval (exit 1 when anything does)
       build_release.py --check-all                        the form of every REL record (sdlc-validate.sh)

A release is its own step, not part of a Brief: it ships the accepted milestones of any number of Plans and Briefs,
when the PM decides (L-060). A milestone is released once a REL that is not `rolled_back` lists it; a rolled-back
release's milestones are free for the next one. Only one REL is open (planned, approved or in progress) at a time.
`sdlc/run status` also lists the feedback reports due after a release (Feedback rule 1; L-061).
`sdlc/run release` uses these functions; the release agent (agents/release.md) writes rollout, rollback and notes."""
import argparse, datetime, glob, os, re, subprocess, sys
import yaml
from sdlc_lib import artifact_tops, brief_of, find_root

STATUSES = ('planned', 'approved', 'in_progress', 'released', 'rolled_back')
OPEN = ('planned', 'approved', 'in_progress')
TARGETS = ('web', 'backend', 'android', 'ios')
MOBILE = {'android': 'Google Play', 'ios': 'App Store'}
PLACEHOLDER = re.compile(r'<[^<>\n]+>')


def all_plans(root):
    """{plan id: plan} for every Plan under sdlc/artifacts/ and sdlc/archive/."""
    out = {}
    for top in artifact_tops(root):
        for p in sorted(glob.glob(os.path.join(top, '**', 'PLAN-*.yaml'), recursive=True)):
            if re.fullmatch(r'PLAN-\d+\.yaml', os.path.basename(p)):
                d = yaml.safe_load(open(p, encoding='utf-8')) or {}
                out[d.get('id') or os.path.basename(p)[:-5]] = d
    return out


def acc_path(root, plan_id, ms):
    return os.path.join(root, 'sdlc', 'releases', f"ACC-{plan_id.split('-', 1)[1]}-{ms}.yaml")


def accepted_milestones(root, plans=None):
    """[(PLAN-nnn/MS-n, ACC id, acceptance report)] of every milestone with an accepted acceptance report."""
    out = []
    for pid, plan in sorted((plans or all_plans(root)).items()):
        for ms in plan.get('milestones') or []:
            p = acc_path(root, pid, ms['id'])
            doc = yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None
            if ((doc or {}).get('pm_signoff') or {}).get('decision') == 'accepted':
                out.append((f"{pid}/{ms['id']}", os.path.basename(p)[:-5], doc))
    return out


def releases(root):
    """[(REL id, record)] of every release record, oldest first."""
    out = []
    for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'releases', 'REL-*.yaml'))):
        out.append((os.path.basename(p)[:-5], yaml.safe_load(open(p, encoding='utf-8')) or {}))
    return out


def released_by(rels):
    """{PLAN-nnn/MS-n: REL id} for the milestones a release that isn't rolled back lists."""
    out = {}
    for rid, r in rels:
        if r.get('status') != 'rolled_back':
            for m in r.get('milestones') or []:
                out.setdefault(str(m), rid)
    return out


def open_release(rels):
    return next(((rid, r) for rid, r in rels if r.get('status') in OPEN), None)


def unreleased(root):
    """[(PLAN-nnn/MS-n, ACC id, report)] accepted and in no release yet."""
    taken = released_by(releases(root))
    return [m for m in accepted_milestones(root) if m[0] not in taken]


def _brief(root, plan_id):
    try:
        return brief_of(root, plan_id)
    except LookupError:
        return None


def next_id(root):
    nums = [int(rid.split('-')[1]) for rid, _ in releases(root) if re.fullmatch(r'REL-\d+', rid)]
    return f'REL-{(max(nums) + 1 if nums else 1):03d}'


def build(root, version, targets, milestones=None, today=None, commit=None):
    """A new REL record: the generated parts (contents, evidence, the empty rollout and rollback the release agent
    fills). `milestones` defaults to every accepted milestone not released yet. Raises ValueError for what stops it."""
    rels = releases(root)
    op = open_release(rels)
    if op:
        raise ValueError(f'{op[0]} is still {op[1].get("status")}: finish it (`sdlc/run release {op[0]} --mark released`'
                         f' or `--mark rolled_back`) before the next release')
    bad = [t for t in targets if t not in TARGETS]
    if bad or not targets:
        raise ValueError(f'targets must be some of {", ".join(TARGETS)}' + (f'; not {", ".join(bad)}' if bad else ''))
    free = {m: (acc, doc) for m, acc, doc in unreleased(root)}
    want = list(milestones) if milestones else list(free)
    if not want:
        raise ValueError('no accepted milestone is waiting for a release')
    taken = released_by(rels)
    for m in want:
        if m in taken:
            raise ValueError(f'{m} is already in {taken[m]}')
        if m not in free:
            raise ValueError(f'{m} has no accepted acceptance report')
    plans = all_plans(root)
    tasks, nfr, issues, quarantined, briefs = [], [], [], [], []
    for m in want:
        pid, ms = m.split('/')
        tasks += [f"{pid}/{t['id']}" for t in plans.get(pid, {}).get('tasks') or [] if t.get('milestone') == ms]
        doc = free[m][1] or {}
        nfr += [{'id': c.get('id'), 'status': c.get('status'), 'evidence': free[m][0]}
                for c in (doc.get('summary') or {}).get('nfr_checks') or []]
        issues += [{'id': f"{free[m][0]}/{i.get('id')}", 'text': i.get('text'), 'classification': i.get('classification'),
                    'follow_up': i.get('follow_up'), 'accepted_by': None}
                   for i in doc.get('issues') or [] if not i.get('follow_up')]
        if ((doc.get('summary') or {}).get('cases') or {}).get('quarantined'):
            quarantined.append({'milestone': m, 'count': doc['summary']['cases']['quarantined'], 'exception': None})
        b = _brief(root, pid)
        if b and b not in briefs:
            briefs.append(b)
    mobile = [{'store': MOBILE[t], 'target': t, 'track': 'production', 'rollout': '', 'status': 'not_submitted'}
              for t in targets if t in MOBILE]
    return {
        'id': next_id(root), 'type': 'release', 'version': str(version), 'targets': list(targets),
        'milestones': want, 'briefs': briefs, 'date': str(today or datetime.date.today()), 'status': 'planned',
        'contents': {'tasks': tasks, 'commit': commit or '', 'contract_version': '', 'data_changes': []},
        'evidence': {'acceptance': [free[m][0] for m in want], 'nfr_checks': nfr, 'open_issues': issues,
                     'quarantined_tests': quarantined},
        'rollout': {'steps': [], 'backend': '' if 'backend' in targets else None,
                    'web': '' if 'web' in targets else None, 'mobile': mobile,
                    'smoke_test': {'status': None, 'run': None}},
        'rollback': {'trigger': '', 'steps': [], 'data': ''},
        'release_notes': {'users': '', 'store_listing': '' if mobile else None},
        'approvals': {'release': {'by': None, 'at': None}},
        'history': [],
    }


def form_problems(rel):
    """What makes a REL record malformed (any status)."""
    out = []
    if rel.get('type') != 'release':
        out.append('type is not release')
    if rel.get('status') not in STATUSES:
        out.append(f"status {rel.get('status')!r} is not one of {', '.join(STATUSES)}")
    if not rel.get('milestones') or any(not re.fullmatch(r'PLAN-\d+/MS-\d+', str(m)) for m in rel.get('milestones')):
        out.append('milestones must list PLAN-nnn/MS-n')
    bad = [t for t in rel.get('targets') or [] if t not in TARGETS]
    if not rel.get('targets') or bad:
        out.append(f'targets must be some of {", ".join(TARGETS)}')
    if rel.get('status') in ('approved', 'in_progress', 'released') and not ((rel.get('approvals') or {})
                                                                            .get('release') or {}).get('by'):
        out.append(f"status {rel.get('status')} without approvals.release")
    return out


def approval_problems(root, rel):
    """Release rule 1: what stops the human from approving this release."""
    out = form_problems(rel)
    for m in rel.get('milestones') or []:
        pid, _, ms = str(m).partition('/')
        p = acc_path(root, pid, ms)
        doc = yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None
        if ((doc or {}).get('pm_signoff') or {}).get('decision') != 'accepted':
            out.append(f'{m} has no accepted acceptance report')
    others = released_by([(rid, r) for rid, r in releases(root) if rid != rel.get('id')])
    out += [f'{m} is already in {others[m]}' for m in rel.get('milestones') or [] if m in others]
    ev = rel.get('evidence') or {}
    out += [f"NFR check {c.get('id')} is {c.get('status')}" for c in ev.get('nfr_checks') or [] if c.get('status') != 'pass']
    out += [f"open issue {i.get('id')} has no accepted_by (the PM accepts shipping it)"
            for i in ev.get('open_issues') or [] if not i.get('accepted_by')]
    out += [f"quarantined tests in {q.get('milestone')} without a written exception"
            for q in ev.get('quarantined_tests') or [] if not q.get('exception')]
    ro, rb, notes = rel.get('rollout') or {}, rel.get('rollback') or {}, rel.get('release_notes') or {}
    if not ro.get('steps'):
        out.append('rollout.steps is empty: the steps the person releasing follows')
    for t in ('web', 'backend'):
        if t in (rel.get('targets') or []) and not ro.get(t):
            out.append(f'rollout.{t} is empty')
    stores = {s.get('target') for s in ro.get('mobile') or []}
    out += [f'rollout.mobile has no entry for {t}' for t in rel.get('targets') or [] if t in MOBILE and t not in stores]
    out += [f"rollout.mobile {s.get('target') or s.get('store')}: no staged rollout (Release rule 2)"
            for s in ro.get('mobile') or [] if not s.get('rollout')]
    if not rb.get('trigger') or not rb.get('steps'):
        out.append('rollback needs a trigger and steps (Release rule 1)')
    if not rb.get('data'):
        out.append('rollback.data is empty: how data changes are reversed, or why none are needed')
    if not notes.get('users'):
        out.append('release_notes.users is empty')
    if any(t in MOBILE for t in rel.get('targets') or []) and not notes.get('store_listing'):
        out.append('release_notes.store_listing is empty')
    text = yaml.safe_dump({k: rel.get(k) for k in ('rollout', 'rollback', 'release_notes')}, allow_unicode=True)
    if PLACEHOLDER.search(text):
        out.append(f'a template placeholder is left: {PLACEHOLDER.search(text).group(0)}')
    return out


FEEDBACK_WEEKS = (2, 6)   # Feedback rule 1's default; the constitution's `feedback_weeks` overrides it


def released_on(rel):
    """The date a release was marked released (its history), or its record date."""
    for h in reversed(rel.get('history') or []):
        if h.get('status') == 'released' and h.get('at'):
            return datetime.date.fromisoformat(str(h['at'])[:10])
    return datetime.date.fromisoformat(str(rel.get('date'))[:10])


def feedback_due(root, today=None):
    """Feedback rule 1: [(Brief, REL id, n, of, due date)] for every feedback report still to write: report n of each
    Brief a released (not rolled back) release shipped, due `feedback_weeks` after it was released. Written reports
    (sdlc/releases/FBK-*.yaml with that `brief` and the REL in `releases`) count in order."""
    from sdlc_lib import front_matter
    con = os.path.join(root, 'sdlc', 'constitution.md')
    weeks = ((front_matter(open(con, encoding='utf-8').read()) or {}).get('feedback_weeks')
             if os.path.isfile(con) else None) or FEEDBACK_WEEKS
    fbks = [yaml.safe_load(open(p, encoding='utf-8')) or {}
            for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'releases', 'FBK-*.yaml')))]
    out = []
    for rid, rel in releases(root):
        if rel.get('status') != 'released':
            continue
        day = released_on(rel)
        for b in rel.get('briefs') or []:
            done = sum(1 for f in fbks if f.get('brief') == b and rid in [str(r) for r in f.get('releases') or []])
            for n, w in enumerate(weeks, 1):
                if n > done:
                    out.append((b, rid, n, len(weeks), day + datetime.timedelta(weeks=w)))
    return out


def feedback_lines(root, today=None):
    """Lines for `sdlc/run status`: feedback reports due, overdue first. A to-do, never a problem."""
    today = today or datetime.date.today()
    due = sorted(feedback_due(root, today), key=lambda d: d[4])
    lines = [f"{b}: feedback report {n} of {k} after {rid}, " +
             (f'overdue since {d}' if d < today else 'due today' if d == today else f'due {d}') +
             ' (templates/feedback.yaml; agents/feedback.md)' for b, rid, n, k, d in due]
    return (['Feedback:'] + [f'  {l}' for l in lines]) if lines else []


def status_lines(root):
    """Lines for `sdlc/run status` and `sdlc/run release`: what waits for a release, and the open one."""
    rels = releases(root)
    out = []
    op = open_release(rels)
    if op:
        out.append(f"{op[0]} ({op[1].get('version')}, {', '.join(op[1].get('targets') or [])}) is {op[1].get('status')}")
    free = unreleased(root)
    if free:
        out.append(f"{len(free)} accepted milestone(s) not released yet: {', '.join(m for m, _, _ in free)} "
                   f"(`sdlc/run release --version X.Y.Z` when you decide to ship them)")
    return (['Release:'] + [f'  {l}' for l in out]) if out else []


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    ap.add_argument('--new', action='store_true')
    ap.add_argument('--version')
    ap.add_argument('--targets', default='android,ios')
    ap.add_argument('--milestones')
    ap.add_argument('--out')
    ap.add_argument('--check', metavar='REL-NNN')
    ap.add_argument('--check-all', action='store_true')
    ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    if a.check_all:
        bad = [f'{rid}: {p}' for rid, r in releases(root) for p in form_problems(r)]
        print('\n'.join(bad) if bad else f'{len(releases(root))} release record(s): form ok')
        return 1 if bad else 0
    if a.check:
        p = os.path.join(root, 'sdlc', 'releases', f'{a.check}.yaml')
        if not os.path.isfile(p):
            print(f'no {a.check} in sdlc/releases/')
            return 1
        why = approval_problems(root, yaml.safe_load(open(p, encoding='utf-8')) or {})
        print('\n'.join(f'- {w}' for w in why) if why else f'{a.check}: nothing stops its approval')
        return 1 if why else 0
    if a.new:
        if not a.version:
            ap.error('--new needs --version')
        sha = subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=root, capture_output=True, text=True).stdout.strip()
        try:
            rel = build(root, a.version, [t.strip() for t in a.targets.split(',') if t.strip()],
                        [m.strip() for m in a.milestones.split(',')] if a.milestones else None, commit=sha)
        except ValueError as e:
            print(f'no release: {e}')
            return 1
        text = yaml.safe_dump(rel, sort_keys=False, allow_unicode=True, width=120)
        if a.out:
            open(a.out, 'w', encoding='utf-8').write(text)
        else:
            sys.stdout.write(text)
        return 0
    lines = status_lines(root)
    print('\n'.join(lines) if lines else 'Release: nothing accepted is waiting for a release, and no release is open')
    return 0


if __name__ == '__main__':
    sys.exit(main())
