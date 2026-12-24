"""Retire what the feature folders own and nothing reads any more (conventions: Retire; L-063).
Usage: retire.py [BRF-NNN ...] [--apply] [--root <repository root>]
       With no Brief, looks at every Brief and fast-lane record.

From a Change proposal's consolidation on, the feature folders are the source of truth for its items, cases, screens
and design (L-063). What is left of a Brief is history, deleted once nothing needs it:
- A **Brief** is retired once every Change proposal of it is approved and consolidated, every milestone of its Plans
  accepted, a released release ships it and every feedback report due after that release is written (Feedback rule 1),
  no fast-lane record in its folder is still open, its folder holds no other Brief, no file outside sdlc/ reads a path
  in the folder (written whole or built from parts, L-058) and run.yaml's `plan` is not one of its Plans. Its whole
  folder goes: Brief, Change proposals, Architectures, UX designs, Test designs, Plans, fast-lane records, runbooks.
- A **fast-lane record** elsewhere is retired once it is done or rejected and every item it affects belongs to a
  Change proposal the feature folders own (or it affects none): its changes are in the feature folders.
Retiring deletes the files (`git rm`; git keeps every version), writes what the tools still need of each artifact into
`sdlc/features/register.yaml` (type, title, version, status, parents, Brief, a Change proposal's items, features,
supersedes and covers, a Test design's case ids, a Plan's milestones, a record's resolved questions), and turns every
relative Markdown link under sdlc/ into a deleted file into plain text (framework files untouched).
Without --apply, prints what it would do and what stops it. `sdlc/run retire` runs it on its own branch and merges the
change request once its pipeline passes: retirement is automatic (L-063)."""
import argparse, datetime, glob, os, re, subprocess, sys
import yaml
from sdlc_lib import find_root, front_matter, consolidation, owned_cps, register, register_entry, REGISTER

LINK = re.compile(r'\[([^\]]*)\]\(([^)\s#]+)(#[^)\s]*)?\)')
PART = re.compile(r'''(?<![\w-])(?:artifacts|archive)['"]''')   # the folder as a quoted part of a path (L-057)
ID_FILE = re.compile(r'^[A-Z]+-\d+\.(md|yaml)$')


def brief_folder(root, brf):
    hits = [p for d in ('artifacts', 'archive') for p in glob.glob(os.path.join(root, 'sdlc', d, '*', f'{brf}.md'))]
    return os.path.dirname(hits[0]) if len(hits) == 1 else None


def all_briefs(root):
    return sorted(os.path.basename(p)[:-3] for d in ('artifacts', 'archive')
                  for p in glob.glob(os.path.join(root, 'sdlc', d, '*', 'BRF-*.md')))


def _readers(root, folder):
    """Files outside sdlc/ that read a path in `folder`, written whole or built from parts (L-057, L-058)."""
    top, area = os.path.basename(os.path.dirname(folder)), os.path.basename(folder)
    prefix = f'sdlc/{top}/{area}/'
    r = subprocess.run(['git', 'grep', '-l', '-F', prefix, '--', '.', ':(exclude)sdlc/**'], cwd=root,
                       capture_output=True, text=True)
    users = [l for l in r.stdout.splitlines() if l.strip()]
    r = subprocess.run(['git', 'grep', '-l', '-F', area, '--', '.', ':(exclude)sdlc/**'], cwd=root,
                       capture_output=True, text=True)
    for f in r.stdout.splitlines():
        try:
            text = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()
        except OSError:
            continue
        if f not in users and PART.search(text) and re.search(r'[\'"/]' + re.escape(area) + r'[\'"/]', text):
            users.append(f)
    return users


def _shipped(root, brf):
    """(released at least once, [feedback reports still due]) for a Brief (Release, Feedback rule 1; L-060, L-061)."""
    from build_release import releases, feedback_due
    shipped = any(r.get('status') == 'released' and brf in [str(b) for b in r.get('briefs') or []]
                  for _, r in releases(root))
    due = [f'feedback report {n} of {k} after {rid}, due {d}' for b, rid, n, k, d in feedback_due(root) if b == brf]
    return shipped, due


def problems(root, brf):
    """(folder, what stops the Brief's retirement): a list of reasons, empty when it can go."""
    folder = brief_folder(root, brf)
    if not folder:
        return None, [f'{brf} is not in a folder of its own under sdlc/artifacts/ (or is retired already)']
    out = []
    others = sorted(os.path.basename(p)[:-3] for p in glob.glob(os.path.join(folder, 'BRF-*.md'))
                    if os.path.basename(p)[:-3] != brf)
    if others:
        out.append(f'{os.path.relpath(folder, root)}/ also holds {", ".join(others)}: a folder is retired as a whole')
    cps = []
    for p in sorted(glob.glob(os.path.join(folder, 'CP-*.md'))):
        meta = front_matter(open(p, encoding='utf-8').read()) or {}
        if brf in [x.get('id') for x in meta.get('parents') or []]:
            cps.append((os.path.basename(p)[:-3], meta))
    if not cps:
        out.append(f'{brf} has no Change proposal: nothing was delivered')
    for cp, meta in cps:
        c = consolidation(root, cp, meta)
        if meta.get('status') != 'approved':
            out.append(f'{cp} is {meta.get("status")}')
        if not c['plans']:
            out.append(f'{cp} has no Plan')
        if c['not_accepted']:
            out.append(f'{cp}: milestones not accepted: {", ".join(c["not_accepted"])}')
        if not c['features']:
            out.append(f'{cp} names no `features`, so it is in no feature folder')
        elif c['pending']:
            out.append(f'{cp} is not consolidated into {", ".join(c["pending"])} (`sdlc/run consolidate {cp}`)')
    shipped, due = _shipped(root, brf)
    if not shipped:
        out.append(f'{brf} is in no released release yet: it is retired after its release and its feedback reports')
    out += due
    for p in sorted(glob.glob(os.path.join(folder, 'FLC-*.yaml'))):
        st = (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('status')
        if st not in ('done', 'rejected'):
            out.append(f'{os.path.basename(p)[:-5]} is {st}: finish or reject it first')
    users = _readers(root, folder)
    if users:
        out.append(f'files outside sdlc/ read {os.path.relpath(folder, root)}/ (point them at sdlc/features/product/ or '
                   f'a file of their own): ' + ', '.join(users[:10]))
    run_yaml = os.path.join(root, 'sdlc', 'run.yaml')
    plan = str((yaml.safe_load(open(run_yaml, encoding='utf-8')) or {}).get('plan') or '') if os.path.isfile(run_yaml) else ''
    m = re.search(r'(PLAN-\d+)', plan)
    if m and os.path.isfile(os.path.join(folder, f'{m.group(1)}.yaml')):
        out.append(f"sdlc/run.yaml's `plan` is {m.group(1)}, one of {brf}'s Plans: point it at an active Plan first")
    return folder, out


def _affected_cps(rec):
    aff = rec.get('affects') or {}
    items = [str(x) for k in ('acceptance_criteria', 'rules', 'nfrs') for x in aff.get(k) or []]
    return {i.split('/')[0] for i in items if i.startswith('CP-')}, bool(aff.get('test_cases'))


def retirable_records(root, skip=()):
    """Paths of the fast-lane records outside the folders in `skip` that can go: done or rejected, and every item they
    affect owned by the feature folders (a record that affects only test cases: their Test design's Change proposal)."""
    owned, out = owned_cps(root), []
    for d in ('artifacts', 'archive'):
        for p in sorted(glob.glob(os.path.join(root, 'sdlc', d, '*', 'FLC-*.yaml'))):
            if os.path.dirname(p) in skip:
                continue
            rec = yaml.safe_load(open(p, encoding='utf-8')) or {}
            if rec.get('status') not in ('done', 'rejected'):
                continue
            cps, cases = _affected_cps(rec)
            if cases and not cps:
                from sdlc_lib import _case_verifies
                ac = _case_verifies(root, str((rec.get('affects') or {}).get('test_cases')[0]).split('/')[-1])
                cps = {ac.split('/')[0]} if ac else {None}
            if cps <= owned:
                out.append(p)
    return out


def unlink_all(root, gone):
    """Turn every relative Markdown link under sdlc/ into a file of `gone` (absolute paths) into its label. Returns the
    changed files. Framework files are never edited in a product."""
    gone = {os.path.abspath(p) for p in gone}
    lock = os.path.join(root, 'sdlc', 'framework.lock.yaml')
    owned = set(((yaml.safe_load(open(lock, encoding='utf-8')) or {}).get('files') or {}) if os.path.isfile(lock) else ())
    changed = []
    for p in glob.glob(os.path.join(root, 'sdlc', '**', '*.md'), recursive=True):
        p = os.path.abspath(p)
        if os.path.relpath(p, root) in owned or p in gone:
            continue
        text = open(p, encoding='utf-8').read()

        def rep(m):
            target = m.group(2)
            if re.match(r'^[a-z]+:', target) or target.startswith('/'):
                return m.group(0)
            return m.group(1) if os.path.normpath(os.path.join(os.path.dirname(p), target)) in gone else m.group(0)
        new = LINK.sub(rep, text)
        if new != text:
            open(p, 'w', encoding='utf-8').write(new)
            changed.append(os.path.relpath(p, root))
    return changed


def apply(root, folders, records):
    """Write the register entries, delete the folders and records, unlink the links to them. Returns
    (retired ids, files whose links changed)."""
    files = [p for f in folders for p in sorted(glob.glob(os.path.join(f, '**', '*'), recursive=True))
             if os.path.isfile(p)] + list(records)
    reg_path = os.path.join(root, REGISTER)
    doc = (yaml.safe_load(open(reg_path, encoding='utf-8')) or {}) if os.path.isfile(reg_path) else {}
    retired = doc.get('retired') or {}
    sha = subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=root, capture_output=True, text=True).stdout.strip()
    today = datetime.date.today().isoformat()
    ids = []
    for p in files:
        if not ID_FILE.match(os.path.basename(p)):
            continue
        aid, e = register_entry(root, p)
        e['retired'] = today
        if sha:
            e['last_commit'] = sha
        retired[aid] = e
        ids.append(aid)
    os.makedirs(os.path.dirname(reg_path), exist_ok=True)
    with open(reg_path, 'w', encoding='utf-8') as f:
        f.write('# The register of retired artifacts (conventions: Retire; L-063). Written by `sdlc/run retire`, never '
                'by hand:\n# what the tools still need of an artifact whose file is gone. `last_commit` still has '
                'the file (`git show <commit>:<path>`).\n')
        yaml.safe_dump({'retired': dict(sorted(retired.items()))}, f, sort_keys=False, allow_unicode=True, width=120)
    changed = unlink_all(root, files)
    for f in folders:
        subprocess.run(['git', 'rm', '-r', '-q', '--', f], cwd=root, check=True)
    if records:
        subprocess.run(['git', 'rm', '-q', '--', *records], cwd=root, check=True)
    for f in folders:   # untracked leftovers (a view rendered locally)
        if os.path.isdir(f):
            subprocess.run(['rm', '-rf', f], check=True)
    return ids, changed


def plan(root, briefs=None):
    """(folders to retire, records to retire, {brief: reasons it waits}) for the given Briefs (default: all)."""
    folders, waiting = [], {}
    for brf in briefs or all_briefs(root):
        folder, why = problems(root, brf)
        if why:
            waiting[brf] = why
        elif folder:
            folders.append(folder)
    records = [] if briefs else retirable_records(root, set(folders))
    return folders, records, waiting


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('briefs', nargs='*'); ap.add_argument('--apply', action='store_true'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    folders, records, waiting = plan(root, [b.upper() for b in a.briefs])
    for brf, why in waiting.items():
        print(f"{brf} waits:\n" + '\n'.join(f'  - {w}' for w in why))
    if not folders and not records:
        print('nothing to retire')
        return 1 if a.briefs else 0
    what = [os.path.relpath(f, root) + '/' for f in folders] + [os.path.relpath(r, root) for r in records]
    if not a.apply:
        print('would retire (--apply): ' + ', '.join(what))
        return 0
    ids, changed = apply(root, folders, records)
    print(f'retired {len(ids)} artifact(s) from {", ".join(what)}; links unlinked in {len(changed)} file(s)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
