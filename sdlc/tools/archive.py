"""Archive a released Brief's artifacts (conventions: Archive; L-056).
Usage: archive.py BRF-NNN [--apply] [--root <repository root>]

Once a Brief is released and consolidated into its feature folders, its artifacts (Brief, Change proposals,
Architectures, UX designs, Test designs, Plans, fast-lane records, runbooks) are history: `git mv` moves its folder
sdlc/artifacts/<area>/ to sdlc/archive/<area>/, and every relative Markdown link under sdlc/ that pointed into or out of
it is rewritten. The tools read sdlc/archive/ like sdlc/artifacts/ (IDs, cases, `from` blocks, supersedes), so nothing
that names an archived ID breaks; only paths change. Without --apply, prints what it would do and what stops it.
`sdlc/run archive BRF-NNN` runs it on its own branch and opens the change request."""
import argparse, glob, os, re, subprocess, sys
import yaml
from sdlc_lib import find_root, front_matter, consolidation, proposal_plans

LINK = re.compile(r'(\]\()([^)\s#]+)(#[^)\s]*)?(\))')
PART = re.compile(r'''(?<![\w-])artifacts['"]''')   # the artifacts folder as a quoted part of a path (L-057)


def brief_folder(root, brf):
    hits = glob.glob(os.path.join(root, 'sdlc', 'artifacts', '*', f'{brf}.md'))
    return os.path.dirname(hits[0]) if len(hits) == 1 else None


def problems(root, brf):
    """(folder, what stops the archive): a list of reasons, empty when it can go."""
    folder = brief_folder(root, brf)
    if not folder:
        return None, [f'{brf} is not in a folder of its own under sdlc/artifacts/ (or is archived already)']
    out, area = [], os.path.basename(folder)
    others = sorted(os.path.basename(p)[:-3] for p in glob.glob(os.path.join(folder, 'BRF-*.md'))
                    if os.path.basename(p)[:-3] != brf)
    if others:
        out.append(f'sdlc/artifacts/{area}/ also holds {", ".join(others)}: a folder is archived as a whole')
    cps = []
    for p in sorted(glob.glob(os.path.join(folder, 'CP-*.md'))):
        meta = front_matter(open(p, encoding='utf-8').read()) or {}
        if brf in [x.get('id') for x in meta.get('parents') or []]:
            cps.append((os.path.basename(p)[:-3], meta))
    if not cps:
        out.append(f'{brf} has no Change proposal: nothing was delivered')
    plans = []
    for cp, meta in cps:
        c = consolidation(root, cp, meta)
        plans += c['plans']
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
    rels = []
    for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'releases', 'REL-*.yaml'))):
        d = yaml.safe_load(open(p, encoding='utf-8')) or {}
        if d.get('plan') in plans:
            rels.append((os.path.basename(p)[:-5], d.get('status')))
    if rels and rels[-1][1] != 'released':
        out.append(f'its latest release record {rels[-1][0]} is {rels[-1][1]}, not released')
    for p in sorted(glob.glob(os.path.join(folder, 'FLC-*.yaml'))):
        st = (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('status')
        if st not in ('done', 'rejected'):
            out.append(f'{os.path.basename(p)[:-5]} is {st}: finish or reject it first')
    prefix = f'sdlc/artifacts/{area}/'
    r = subprocess.run(['git', 'grep', '-l', '-F', prefix, '--', '.', ':(exclude)sdlc/**'], cwd=root,
                       capture_output=True, text=True)
    users = [l for l in r.stdout.splitlines() if l.strip()]
    # A path built from parts (path.join('sdlc', 'artifacts', 'visual-refresh', …)) has no prefix to find: a file that
    # names the area and the artifacts folder as a separate part reads it too (L-057).
    r = subprocess.run(['git', 'grep', '-l', '-F', area, '--', '.', ':(exclude)sdlc/**'], cwd=root,
                       capture_output=True, text=True)
    for f in r.stdout.splitlines():
        try:
            text = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()
        except OSError:
            continue
        if f not in users and PART.search(text) and re.search(r'[\'"/]' + re.escape(area) + r'[\'"/]', text):
            users.append(f)
    if users:
        out.append(f'files outside sdlc/ read {prefix} (point them at sdlc/features/product/ or a file of their own): '
                   + ', '.join(users[:10]))
    return folder, out


def relink_all(root, old_dir, new_dir):
    """Rewrite the relative Markdown links under sdlc/ after `old_dir` moved to `new_dir`. Returns changed files."""
    old_dir, new_dir = os.path.abspath(old_dir), os.path.abspath(new_dir)

    def before(path):   # where a file was before the move
        return old_dir + path[len(new_dir):] if path.startswith(new_dir + os.sep) else path

    def after(path):    # where a file is after the move
        return new_dir + path[len(old_dir):] if path.startswith(old_dir + os.sep) or path == old_dir else path
    lock = os.path.join(root, 'sdlc', 'framework.lock.yaml')
    owned = set(((yaml.safe_load(open(lock, encoding='utf-8')) or {}).get('files') or {}) if os.path.isfile(lock) else ())
    changed = []
    for p in glob.glob(os.path.join(root, 'sdlc', '**', '*.md'), recursive=True):
        if os.path.relpath(p, root) in owned:   # framework files are never edited in a product
            continue
        p = os.path.abspath(p)
        text = open(p, encoding='utf-8').read()

        def rep(m):
            target = m.group(2)
            if re.match(r'^[a-z]+:', target) or target.startswith('/'):
                return m.group(0)
            was = os.path.normpath(os.path.join(os.path.dirname(before(p)), target))
            if after(was) == was and before(p) == p:   # neither end moved: leave the link as it is
                return m.group(0)
            now = os.path.relpath(after(was), os.path.dirname(p))
            return f'{m.group(1)}{now}{m.group(3) or ""}{m.group(4)}'
        new = LINK.sub(rep, text)
        if new != text:
            open(p, 'w', encoding='utf-8').write(new)
            changed.append(os.path.relpath(p, root))
    return changed


def apply(root, brf, folder):
    area = os.path.basename(folder)
    dest = os.path.join(root, 'sdlc', 'archive', area)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    subprocess.run(['git', 'mv', folder, dest], cwd=root, check=True)
    return relink_all(root, folder, dest)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('brief'); ap.add_argument('--apply', action='store_true'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    brf = a.brief.upper()
    folder, why = problems(root, brf)
    if why:
        print(f'{brf} can\'t be archived yet:\n' + '\n'.join(f'  - {w}' for w in why))
        return 1
    area = os.path.basename(folder)
    if not a.apply:
        print(f'{brf}: would move sdlc/artifacts/{area}/ to sdlc/archive/{area}/ and rewrite the links to it (--apply)')
        return 0
    changed = apply(root, brf, folder)
    print(f'{brf}: moved sdlc/artifacts/{area}/ to sdlc/archive/{area}/; links rewritten in {len(changed)} file(s)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
