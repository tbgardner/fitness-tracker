"""Check a Feature Spec, the living description of how a feature behaves today (conventions: Feature Spec).
Usage: check_feature_spec.py <sdlc/features/name.md> [--root <repository root>]

Checks:
  1. Front matter: `type: feature_spec`, `feature` equal to the file name, `title`, `status` live | deprecated,
     `updated`, and a non-empty `change_proposals` list.
  2. Every Change proposal in `change_proposals` exists and is approved.
  3. Every item defined here (`**CP-NNN/US-n.AC-m**`, `**CP-NNN/BR-n**`, `**CP-NNN/NFR-n**`) belongs to a Change
     proposal in `change_proposals`, exists in it, is defined once, and is not superseded by an approved Change
     proposal: a superseded item is replaced by the item that supersedes it.
  3a. Every Change proposal in `change_proposals` names this feature in its `features` (Change proposal rule 12;
     a warning for one from before that rule, which has no `features`).
  4. Every item of those Change proposals that is not superseded is defined in this Feature Spec or in another one
     under sdlc/features/ (a Change proposal may touch several features). Nothing is consolidated halfway.
Exit code 1 on any error."""
import argparse, os, re, sys
from sdlc_lib import find_root, front_matter, proposal_items, all_proposals, supersessions, proposal_features

DEF = re.compile(r'\*\*(CP-\d+/(?:US-\d+\.AC-\d+|BR-\d+|NFR-\d+))\*\*')


def defined(text):
    """Items defined in a Feature Spec, in order (duplicates kept)."""
    return DEF.findall(re.sub(r'<!--.*?-->', '', text, flags=re.S))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('feature_spec'); ap.add_argument('--root')
    a = ap.parse_args()
    path = os.path.abspath(a.feature_spec)
    root = os.path.abspath(a.root) if a.root else find_root(os.path.dirname(path))
    text = open(path, encoding='utf-8').read()
    fm = front_matter(text) or {}
    name = os.path.basename(path)[:-3]
    err, warn = [], []
    if fm.get('type') != 'feature_spec':
        err.append(f'{name}: `type` is {fm.get("type")!r}, not feature_spec')
    if fm.get('feature') != name:
        err.append(f'{name}: `feature` is {fm.get("feature")!r}; it must be the file name ({name})')
    for f in ('title', 'updated'):
        if not fm.get(f):
            err.append(f'{name}: `{f}` is missing')
    if fm.get('status') not in ('live', 'deprecated'):
        err.append(f'{name}: `status` is {fm.get("status")!r}, not live or deprecated')
    cps = [str(c) for c in fm.get('change_proposals') or []]
    if not cps:
        err.append(f'{name}: `change_proposals` is empty: list the Change proposals consolidated here')

    props = all_proposals(root)
    sup = supersessions(root)
    items_of = {}
    for cp in cps:
        if cp not in props:
            err.append(f'{name}: {cp} in `change_proposals` does not exist under sdlc/artifacts/')
            continue
        if props[cp][1].get('status') != 'approved':
            err.append(f"{name}: {cp} is {props[cp][1].get('status')}, not approved: only approved Change proposals are "
                       f"consolidated")
        items_of[cp] = proposal_items(props[cp][2])
        names = proposal_features(props[cp][1])
        if not props[cp][1].get('features'):
            warn.append(f'{name}: {cp} has no `features` (from before Change proposal rule 12)')
        elif name not in names:
            err.append(f"{name}: {cp} doesn't name this feature in `features` ({', '.join(names)}): its items go only "
                       f"to the features it names")

    mine = defined(text)
    seen = set()
    for ref in mine:
        cp, item = ref.split('/', 1)
        if ref in seen:
            err.append(f'{name}: {ref} is defined twice')
        seen.add(ref)
        if cp not in cps:
            err.append(f'{name}: {ref}: {cp} is not in `change_proposals`')
        elif cp in items_of and item not in items_of[cp]:
            err.append(f'{name}: {ref} does not exist in {cp}')
        if ref in sup:
            err.append(f'{name}: {ref} is superseded by {sup[ref]}: replace it with that item')

    everywhere = set(seen)
    fdir = os.path.join(root, 'sdlc', 'features')
    for f in sorted(os.listdir(fdir)) if os.path.isdir(fdir) else []:
        p = os.path.join(fdir, f)
        if f.endswith('.md') and os.path.abspath(p) != path:
            everywhere |= set(defined(open(p, encoding='utf-8').read()))
    for cp, items in items_of.items():
        missing = [f'{cp}/{i}' for i in items if f'{cp}/{i}' not in sup and f'{cp}/{i}' not in everywhere]
        if missing:
            err.append(f'{name}: {cp} is listed but these items of it are in no Feature Spec: {", ".join(missing)}')

    for w in warn:
        print(f'warning: {w}')
    print('\n'.join(err) if err else f'{name}: feature spec checks passed ({len(seen)} items)')
    return 1 if err else 0


if __name__ == '__main__':
    sys.exit(main())
