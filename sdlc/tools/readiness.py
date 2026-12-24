"""Readiness check (conventions: Constitution rule 5, PI rule 5): what the humans must approve next.
Usage: readiness.py [--date YYYY-MM-DD] [--pi PI-NNN]     (run from anywhere inside the repository)
`sdlc/run status` prints the same lines.

cadence: flow — lists the Briefs between intake and an approved Plan, with what each still needs, and warns when
               there are more than the constitution's `planning_wip`.
cadence: pi   — reads the PI record whose sprints cover the date (or the next approved one; --pi picks one) and lists,
               for the coming sprint, every scheduled milestone whose Plan isn't approved and every `briefs_ready`
               Brief that is due by the end of the current sprint, with the artifacts still missing or unapproved.
               Anything that should already be approved is listed as overdue.
Both: lists every delivered Change proposal not yet consolidated into its feature folders (step 7a), and the accepted
      milestones not released yet with the open release (step 8, its own step: a to-do, never a problem; L-060), and the
      feedback reports due 2 and 6 weeks after each release, per Brief it shipped (step 9; L-061).
Both: a product with Briefs but no sdlc/constitution.md is a problem; a constitution not yet approved is listed first.
Exit code 0 when nothing is overdue, over the limit or missing, 1 otherwise (so a pipeline or a script can use it)."""
import argparse, datetime, glob, os, re, sys, yaml
from sdlc_lib import artifact_meta, consolidation, find_root, front_matter

ART_RE = re.compile(r'^(BRF|CP|UXD|ARCH|TST|PLAN)-\d{3}\.(md|yaml)$')
STAGES = (('CP', 'Change proposal'), ('ARCH', 'Architecture'), ('TST', 'Test design'), ('PLAN', 'Plan'))


def load_artifacts(root):
    """id -> meta for every Brief, Change proposal, Architecture, Test design and Plan under sdlc/artifacts/."""
    arts = {}
    for p in glob.glob(os.path.join(root, 'sdlc', 'artifacts', '**', '*'), recursive=True):
        if not ART_RE.match(os.path.basename(p)):
            continue
        text = open(p, encoding='utf-8').read()
        meta = front_matter(text) if p.endswith('.md') else (yaml.safe_load(text) or {})
        if isinstance(meta, dict) and meta.get('id'):
            if meta['id'].startswith('ARCH-'):   # an Architecture with screens: ui_components, or §3.2 Screen texts (older ones)
                meta['_screens'] = bool(meta.get('ui_components')) or bool(re.search(r'^### 3\.2 Screen', text, re.M))
            arts[meta['id']] = meta
    return arts


def parents(meta, prefix):
    return [p['id'] for p in meta.get('parents') or [] if str(p.get('id', '')).startswith(prefix)]


def children(arts, parent_id, kind):
    return sorted(a for a, m in arts.items() if a.startswith(kind + '-') and parent_id in parents(m, ''))


def brief_chain(arts, brief):
    """(ready, [what is still missing or unapproved]) for one Brief: ready when it has at least one Change proposal and every
    Change proposal has an approved Plan (through its Architecture). A Change proposal of a product with screens also needs a UX design (L-029)."""
    def st(aid):
        m = arts[aid]
        return f"{aid} v{m.get('version')} is {m.get('status')}"
    if brief not in arts:
        return False, [f'{brief} not found']
    todo = [] if arts[brief].get('status') == 'approved' else [st(brief)]
    specs = [s for s in children(arts, brief, 'CP') if arts[s].get('status') != 'superseded']
    if not specs:
        return False, todo + ['no Change proposal yet']
    ready = True
    product_has_screens = any(m.get('_screens') for a, m in arts.items() if a.startswith('ARCH-'))
    for s in specs:
        des = [d for d in children(arts, s, 'ARCH') if arts[d].get('status') != 'superseded']
        tst = [t for t in children(arts, s, 'TST') if arts[t].get('status') != 'superseded']
        plans = [p for d in des for p in children(arts, d, 'PLAN') if arts[p].get('status') != 'superseded']
        uxd = [u for u in children(arts, s, 'UXD') if arts[u].get('status') != 'superseded']
        if any(arts[p].get('status') == 'approved' for p in plans):
            continue
        ready = False
        if uxd:   # UX design rules (L-029): approved by the PM, with the Architecture
            todo += [st(u) for u in uxd if arts[u].get('status') != 'approved']
        elif any(arts[d].get('_screens') for d in des) or (not des and product_has_screens):
            todo.append('no UX design yet (needed if it changes screens)' + (f' (for {s})' if len(specs) > 1 else ''))
        for kind, label, ids in (('CP', 'Change proposal', [s]), ('ARCH', 'Architecture', des), ('TST', 'Test design', tst),
                                 ('PLAN', 'Plan', plans)):
            if not ids:
                todo.append(f'no {label} yet' + (f' (for {s})' if len(specs) > 1 else ''))
            todo += [st(i) for i in ids if arts[i].get('status') != 'approved']
    return ready, todo


def plan_brief(arts, plan_id):
    d = next(iter(parents(arts.get(plan_id, {}), 'ARCH-')), None)
    s = next(iter(parents(arts.get(d, {}), 'CP-')), None) if d else None
    return next(iter(parents(arts.get(s, {}), 'BRF-')), None) if s else None


def pick_pi(root, today, want=None):
    recs = []
    for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'pi', 'PI-*.yaml'))):
        r = yaml.safe_load(open(p, encoding='utf-8')) or {}
        if r.get('sprints'):
            recs.append(r)
    if want:
        return next((r for r in recs if r.get('id') == want), None)
    live = [r for r in recs if r.get('status') == 'approved']
    for r in live:
        if r['sprints'][0]['start'] <= today <= r['sprints'][-1]['end']:
            return r
    later = [r for r in live if r['sprints'][0]['start'] > today]
    return min(later, key=lambda r: r['sprints'][0]['start']) if later else None


def finished(root, art_id):
    """An artifact that left sdlc/artifacts/ because its work is done: retired (the register keeps it; L-063), or in the
    archive of framework 0.4–0.6."""
    try:
        artifact_meta(root, str(art_id))
        return True
    except LookupError:
        return False


def flow_lines(arts, wip):
    briefs = sorted(a for a, m in arts.items() if a.startswith('BRF-') and m.get('status') != 'superseded')
    planning = [(b, brief_chain(arts, b)[1]) for b in briefs if not brief_chain(arts, b)[0]]
    lines = [f'Cadence: flow — {len(planning)} Brief(s) between intake and an approved Plan (planning_wip {wip})']
    lines += [f"  {b}: " + '; '.join(todo) for b, todo in planning]
    bad = len(planning) > wip
    if bad:
        lines.append(f'  over the limit by {len(planning) - wip}: finish planning a Brief before starting intake on another')
    return lines, bad


def pi_lines(root, arts, today, want=None):
    pi = pick_pi(root, today, want)
    if not pi:
        return ['Cadence: pi — no approved PI record covers or follows ' + today.isoformat() +
                ' (sdlc/pi/PI-NNN.yaml; PI planning is due)'], True
    sprints = pi['sprints']
    # the current sprint; between two sprints (a weekend) the next one, 0 before the PI starts
    k = 0 if today < sprints[0]['start'] else next((i for i, s in enumerate(sprints, 1) if today <= s['end']), 0)
    if not k and today > sprints[-1]['end']:
        return [f"Cadence: pi — {pi['id']} ended on {sprints[-1]['end']}; PI planning for the next PI is due"], True
    if k:
        s = sprints[k - 1]
        when = f"starts {s['start']}" if today < s['start'] else f"ends {s['end']} ({(s['end'] - today).days} day(s) left)"
        head = f"Cadence: pi — {pi['id']} v{pi.get('version')} ({pi.get('status')}), SPR-{k} of {len(sprints)}, {when}"
    else:
        head = f"Cadence: pi — {pi['id']} v{pi.get('version')} ({pi.get('status')}) starts {sprints[0]['start']}: PI planning"
    nxt = k + 1
    sched = pi.get('schedule') or {}
    overdue, coming = [], []
    for e in sched.get('milestones') or []:
        m, s = e.get('milestone'), e.get('sprint')
        n = int(str(s).split('-')[1]) if re.fullmatch(r'SPR-\d+', str(s)) else None
        pid = str(m).split('/')[0]
        pm = arts.get(pid)
        if n is None or (pm and pm.get('status') == 'approved') or (not pm and finished(root, pid)):
            continue
        what = f"{m}, scheduled in {s}: {pid}" + (f" v{pm.get('version')} is {pm.get('status')}" if pm else ' not found')
        if n <= k or (k == 0 and n == 1):
            overdue.append(what)
        elif n == nxt:
            coming.append(what)
    for e in sched.get('briefs_ready') or []:
        b, s = e.get('brief'), e.get('by')
        n = int(str(s).split('-')[1]) if re.fullmatch(r'SPR-\d+', str(s)) else None
        ready, todo = brief_chain(arts, b)
        if n is None or ready or (b not in arts and finished(root, b)):
            continue
        what = f"{b}, ready by the end of {s}: " + '; '.join(todo)
        if n < k:
            overdue.append(what)
        elif n == k or (k == 0 and n == 1):
            coming.append(what)
    lines = [head]
    lines += [f'  OVERDUE: {x}' for x in overdue]
    if k < len(sprints) or coming:
        due = max(k, 1)
        lines.append(f'  Due by the end of SPR-{due}' + (f' (for SPR-{due + 1})' if due < len(sprints) else '') +
                     (':' if coming else ': nothing'))
        lines += [f'    {x}' for x in coming]
    elif not overdue:
        lines.append('  last sprint: nothing left to approve in this PI; prepare the next PI planning')
    return lines, bool(overdue)


def readiness(root, today=None, want_pi=None):
    """(lines, problem) for the product at `root`; problem = something overdue or over the WIP limit."""
    today = today or datetime.date.today()
    cp = os.path.join(root, 'sdlc', 'constitution.md')
    con = front_matter(open(cp, encoding='utf-8').read()) if os.path.isfile(cp) else {}
    arts = load_artifacts(root)
    if con.get('cadence', 'flow') == 'pi':
        lines, problem = pi_lines(root, arts, today, want_pi)
    else:
        lines, problem = flow_lines(arts, int(con.get('planning_wip', 2)))
    c_lines, c_problem = constitution_lines(os.path.isfile(cp), con, arts)
    return c_lines + lines + consolidation_lines(root, arts) + release_lines(root) + retire_lines(root), \
        problem or c_problem


def retire_lines(root):
    """Conventions: Retire (L-063): what the feature folders own and nothing reads any more. A to-do that runs by
    itself in `sdlc/run auto`."""
    import retire
    folders, records, _ = retire.plan(root)
    if not folders and not records:
        return []
    what = [os.path.relpath(f, root) + '/' for f in folders] + ([f'{len(records)} done fast-lane record(s)'] if records else [])
    return ['Retire:', f"  {', '.join(what)}: the feature folders own them (`sdlc/run retire`; `sdlc/run auto` runs it)"]


def release_lines(root):
    """Step 8 (conventions: Release; L-060): what is accepted and waits for a release the PM decides on; step 9
    (conventions: Feedback; L-061): the feedback reports due after a release."""
    from build_release import feedback_lines, status_lines
    return status_lines(root) + feedback_lines(root)


def consolidation_lines(root, arts):
    """Step 7a (conventions: Feature): every approved Change proposal whose Plan's milestones are all accepted
    and that isn't in every feature folder its `features` names yet. A to-do, not a problem."""
    out = []
    for aid in sorted(a for a, m in arts.items() if a.startswith('CP-') and m.get('status') == 'approved'):
        c = consolidation(root, aid, arts[aid])
        if not c['plans'] or c['not_accepted']:
            continue
        if not c['features']:
            out.append(f'{aid} is delivered and names no `features` (from before Change proposal rule 12): write its '
                       f'items into the feature folders by hand.')
        elif c['pending']:
            out.append(f"{aid} is delivered: consolidate it into {', '.join(c['pending'])} "
                       f"(`sdlc/run consolidate {aid}`; the PM approves).")
    return (['Feature folders to update:'] + [f'  {l}' for l in out]) if out else []


def constitution_lines(exists, con, arts):
    """Constitution rule 4 (L-021): a product whose Briefs go through the framework has a constitution, approved
    before the features that inherit it. Missing while any Brief exists = a problem; not yet approved = a to-do."""
    if not any(a.startswith('BRF-') for a in arts):
        return [], False
    if not exists:
        return ['No constitution: sdlc/constitution.md is missing. Write version 1 (step 0; for an existing product,'
                ' extracted from the code base: conventions Constitution rule 4) before the next Brief goes further.'], True
    if con.get('status') != 'approved':
        return [f"Constitution v{con.get('version')} is {con.get('status')}: approve it first (tech lead; PM for §1,"
                ' §6 and the cadence). Change proposals, Architectures and Plans inherit it.'], False
    return [], False


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    ap.add_argument('--date', type=datetime.date.fromisoformat, help='check as of this date (default: today)')
    ap.add_argument('--pi', help='this PI record instead of the current one')
    a = ap.parse_args()
    lines, problem = readiness(find_root(os.getcwd()), a.date, a.pi)
    print('\n'.join(lines))
    sys.exit(1 if problem else 0)


if __name__ == '__main__':
    main()
