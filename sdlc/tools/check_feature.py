"""Check feature folders, the consolidated picture of how each product feature works today (conventions: Feature).
Usage: check_feature.py [<sdlc/features/name> ...] [--root <repository root>]
       With no folder, checks every folder under sdlc/features/ and the product files.

spec.md
  S1. Front matter: `type: feature_spec`, `feature` equal to the folder name, `title`, `status` live | deprecated,
      `updated`, and a non-empty `change_proposals` list.
  S2. Every Change proposal listed exists, is approved and names this feature in `features` (Change proposal rule 12;
      a warning for one from before that rule, which has no `features`).
  S3. Every item defined here (`**CP-NNN/US-n.AC-m**`, `**CP-NNN/BR-n**`, `**CP-NNN/NFR-n**`) belongs to a listed
      Change proposal, exists in it, is defined once and isn't superseded by a consolidated Change proposal (an
      approved one changes the folders only at `sdlc/run consolidate`, L-062).
  S4. Every item of a listed Change proposal that isn't superseded is defined in exactly one feature folder.
  S5. Every item reads as its Change proposal says it today: an AC says its Given, When and Then in order, a BR its
      rule, an NFR its category, requirement, threshold and verification (links, case and punctuation aside), so a
      later version of the Change proposal (a fast-lane change, an answer) can't leave a stale copy.
tests.yaml
  T1. It is what build_feature.py builds: every current case (not retired) of the listed Change proposals' approved Test
      designs that verifies an item of spec.md, copied unchanged with its id as `TST-NNN/TC-…`, and nothing else.
  T2. Every acceptance criterion of spec.md is verified by one of its cases, or is in `untested` with a reason.
ux.md, architecture.md
  B1. Every `<!-- from: REF -->` block resolves (`ID#anchor`, `ID §n`, `ID §n "first cell"`) to an approved UX design,
      Architecture, Test design or Change proposal of a consolidated Change proposal (any feature folder's; a later
      UX design may show an earlier one's behaviour), and the copy says what the source says (links, anchors, heading
      marks and table rules aside).
  B2. ux.md copies every §3 screen row of the listed Change proposals' UX designs whose Stories name a story of spec.md.
  B3. architecture.md's `## Operations` table lists every operation whose `x-sdlc-covers` names an item of spec.md,
      with its method, path and covers as the current contract has them, and no other operation.
product (with no folder given)
  P1. `product/theme.yaml` is the theme of the latest approved UX design of a consolidated Change proposal, and
      `product/openapi.yaml` the merged contract of their Architectures (build_feature.py writes both); required when
      there is one.
Exit code 1 on any error."""
import argparse, os, re, sys
import yaml
from sdlc_lib import find_root, front_matter, proposal_items, all_proposals, proposal_features
import feature_lib as fl


def check_spec(root, name, text, props, sup, err, warn):
    fm = front_matter(text) or {}
    if fm.get('type') != 'feature_spec':
        err.append(f'{name}/spec.md: `type` is {fm.get("type")!r}, not feature_spec (S1)')
    if fm.get('feature') != name:
        err.append(f'{name}/spec.md: `feature` is {fm.get("feature")!r}; it must be the folder name (S1)')
    for f in ('title', 'updated'):
        if not fm.get(f):
            err.append(f'{name}/spec.md: `{f}` is missing (S1)')
    if fm.get('status') not in ('live', 'deprecated'):
        err.append(f'{name}/spec.md: `status` is {fm.get("status")!r}, not live or deprecated (S1)')
    cps = [str(c) for c in fm.get('change_proposals') or []]
    if not cps:
        err.append(f'{name}/spec.md: `change_proposals` is empty: list the Change proposals consolidated here (S1)')
    items_of = {}
    for cp in cps:
        if cp not in props:
            err.append(f'{name}/spec.md: {cp} does not exist under sdlc/artifacts/ (S2)')
            continue
        meta = props[cp][1]
        if meta.get('status') != 'approved':
            err.append(f"{name}/spec.md: {cp} is {meta.get('status')}, not approved (S2)")
        items_of[cp] = proposal_items(props[cp][2])
        if not meta.get('features'):
            warn.append(f'{name}: {cp} has no `features` (from before Change proposal rule 12)')
        elif name not in proposal_features(meta):
            err.append(f"{name}/spec.md: {cp} doesn't name this feature in `features` "
                       f"({', '.join(proposal_features(meta))}) (S2)")
    seen = set()
    for ref in fl.spec_items(text):
        cp, item = ref.split('/', 1)
        if ref in seen:
            err.append(f'{name}/spec.md: {ref} is defined twice (S3)')
        seen.add(ref)
        if cp not in cps:
            err.append(f'{name}/spec.md: {ref}: {cp} is not in `change_proposals` (S3)')
        elif cp in items_of and item not in items_of[cp]:
            err.append(f'{name}/spec.md: {ref} does not exist in {cp} (S3)')
        if ref in sup:
            err.append(f'{name}/spec.md: {ref} is superseded by {sup[ref]}: replace it with that item (S3)')
    # S5: each item reads as its Change proposal says it today (a later version, e.g. from a fast-lane change, changes it)
    texts = {cp: fl.item_texts(props[cp][2]) for cp in items_of}
    for ref, line in fl.spec_lines(text).items():
        cp, item = ref.split('/', 1)
        parts = texts.get(cp, {}).get(item)
        if parts and fl.wording_differs(line, parts, ordered='.AC-' in item):
            err.append(f'{name}/spec.md: {ref} does not read as {cp} v{props[cp][1].get("version")} says it: copy its '
                       f'wording (S5)')
    return cps, items_of


def check_tests(root, name, spec_text, err):
    path = os.path.join(fl.features_dir(root), name, 'tests.yaml')
    if not os.path.isfile(path):
        err.append(f'{name}/tests.yaml is missing: run `python3 sdlc/tools/build_feature.py sdlc/features/{name}` (T1)')
        return
    have = yaml.safe_load(open(path, encoding='utf-8')) or {}
    want = fl.build_tests(root, name, spec_text, have)
    hc = {c.get('id'): c for c in have.get('cases') or [] if isinstance(c, dict)}
    wc = {c['id']: c for c in want['cases']}
    for ref in sorted(set(wc) - set(hc)):
        err.append(f'{name}/tests.yaml: case {ref} verifies an item of spec.md and is missing (T1)')
    for ref in sorted(set(hc) - set(wc)):
        err.append(f'{name}/tests.yaml: case {ref} is not a current case of an item of spec.md (T1)')
    for ref in sorted(set(hc) & set(wc)):
        if hc[ref] != wc[ref]:
            err.append(f'{name}/tests.yaml: case {ref} differs from its Test design: rebuild with build_feature.py (T1)')
    if len(hc) != len(have.get('cases') or []):
        err.append(f'{name}/tests.yaml: a case is listed twice (T1)')
    if have.get('feature') != name or [str(c) for c in have.get('change_proposals') or []] != want['change_proposals']:
        err.append(f'{name}/tests.yaml: `feature` and `change_proposals` must match spec.md (T1)')
    verified = {v for c in wc.values() for v in c.get('verifies') or []}
    untested = {u.get('item'): u.get('reason') for u in have.get('untested') or [] if isinstance(u, dict)}
    for item in fl.spec_items(spec_text):
        if '.AC-' not in item or item in verified:
            continue
        if not str(untested.get(item) or '').strip():
            err.append(f'{name}/tests.yaml: {item} is verified by no case: give the reason in `untested` (T2)')
    for item in untested:
        if item in verified:
            err.append(f'{name}/tests.yaml: {item} is in `untested` but {", ".join(r for r, c in wc.items() if item in (c.get("verifies") or []))} verifies it (T2)')
        elif item not in fl.spec_items(spec_text):
            err.append(f'{name}/tests.yaml: `untested` names {item}, which is not in spec.md (T2)')


def check_blocks(root, name, fname, text, cps, err):
    consolidated = set(fl.consolidated_cps(root))
    for line, ref, body in fl.blocks(text):
        try:
            src, aid = fl.resolve(root, ref)
        except LookupError as e:
            err.append(f'{name}/{fname}:{line}: from {ref}: {e} (B1)')
            continue
        data = fl._artifacts(root, aid.split('-')[0]).get(aid, (None, {}))[1] if not aid.startswith('CP-') else \
            all_proposals(root).get(aid, (None, {}))[1]
        if (data or {}).get('status') != 'approved':
            err.append(f'{name}/{fname}:{line}: from {ref}: {aid} is not approved (B1)')
        cp = aid if aid.startswith('CP-') else fl.parent_cp(data or {})
        if cp not in consolidated:
            err.append(f'{name}/{fname}:{line}: from {ref}: {aid} belongs to {cp}, which no feature folder lists (B1)')
        if fl.plain(body) != fl.plain(src):
            err.append(f'{name}/{fname}:{line}: the block from {ref} differs from its source: copy it as it is (B1)')


def check_ux(root, name, text, cps, stories, err):
    have = {fl.REF.match(ref.strip()).group('row') for _, ref, _ in fl.blocks(text)
            if fl.REF.match(ref.strip()) and fl.REF.match(ref.strip()).group('row')}
    for uid, screen in fl.ux_screens(root, cps, stories):
        if screen not in have:
            err.append(f'{name}/ux.md: screen "{screen}" of {uid} shows a story of this feature: copy it '
                       f'(`<!-- from: {uid} §3 "{screen}" -->`) (B2)')


def check_arch(root, name, text, cps, items, err):
    ops = fl.operations(root, cps)
    table = fl.ops_table(text)
    want = {o: d for o, d in ops.items() if set(d['covers']) & items}
    for o, d in sorted(want.items()):
        if o not in table:
            err.append(f'{name}/architecture.md: operation {o} ({d["method"]} {d["path"]}) covers an item of this feature: '
                       f'add it to `## Operations` (B3)')
    for o, (method, route, covers) in sorted(table.items()):
        d = ops.get(o)
        if not d:
            err.append(f'{name}/architecture.md: operation {o} is in no current contract of the listed Change proposals (B3)')
        elif o not in want:
            err.append(f'{name}/architecture.md: operation {o} covers no item of this feature (B3)')
        elif (method, route, covers) != (d['method'], d['path'], sorted(d['covers'])):
            err.append(f'{name}/architecture.md: operation {o} must read {d["method"]} {d["path"]} covering '
                       f'{", ".join(d["covers"])} (B3)')


def check_folder(root, name, props, sup, err, warn):
    folder = os.path.join(fl.features_dir(root), name)
    text = fl.read(os.path.join(folder, 'spec.md'))
    if text is None:
        err.append(f'{name}/spec.md is missing')
        return set()
    cps, _ = check_spec(root, name, text, props, sup, err, warn)
    items = set(fl.spec_items(text))
    check_tests(root, name, text, err)
    stories = {i.split('.')[0] for i in items if '.AC-' in i}
    for fname in ('ux.md', 'architecture.md'):
        t = fl.read(os.path.join(folder, fname))
        if t is None:
            err.append(f'{name}/{fname} is missing')
            continue
        check_blocks(root, name, fname, t, cps, err)
        if fname == 'ux.md':
            check_ux(root, name, t, cps, stories, err)
        else:
            check_arch(root, name, t, cps, items, err)
    return items


def check_product(root, err):
    d = os.path.join(fl.features_dir(root), fl.PRODUCT)
    for fname, want, what in (('theme.yaml', fl.product_theme(root), 'theme'),
                              ('openapi.yaml', fl.product_contract(root), 'API contract')):
        p = os.path.join(d, fname)
        if want is None:
            continue
        data = want[1] if fname == 'theme.yaml' else want
        if not os.path.isfile(p):
            err.append(f'product/{fname} is missing: run `python3 sdlc/tools/build_feature.py --product` (P1)')
        elif (yaml.safe_load(open(p, encoding='utf-8')) or {}) != data:
            err.append(f'product/{fname} is not the current {what}: rebuild it with build_feature.py --product (P1)')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('folders', nargs='*'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.abspath(a.folders[0]) if a.folders else os.getcwd())
    names = [os.path.basename(os.path.normpath(f)) for f in a.folders] or fl.feature_names(root)
    props, sup = all_proposals(root), fl.consolidated_supersessions(root)   # L-062: not before consolidation
    err, warn, everywhere = [], [], {}
    for n in fl.feature_names(root):
        for i in fl.spec_items(fl.read(os.path.join(fl.features_dir(root), n, 'spec.md'))):
            everywhere.setdefault(i, set()).add(n)
    for n in names:
        check_folder(root, n, props, sup, err, warn)
    # S4: every current item of a consolidated Change proposal is in exactly one folder
    listed = set()
    for n in names:
        listed |= {str(c) for c in (front_matter(fl.read(os.path.join(fl.features_dir(root), n, 'spec.md')) or '')
                                    or {}).get('change_proposals') or []}
    for cp in sorted(listed):
        if cp not in props:
            continue
        for item in proposal_items(props[cp][2]):
            ref = f'{cp}/{item}'
            where = everywhere.get(ref, set())
            if ref in sup:
                continue
            if not where:
                err.append(f'{cp}: {ref} is in no feature folder (S4)')
            elif len(where) > 1:
                err.append(f'{cp}: {ref} is in more than one feature folder: {", ".join(sorted(where))} (S4)')
    if not a.folders:
        check_product(root, err)
    for w in warn:
        print(f'warning: {w}')
    print('\n'.join(err) if err else f'features: {", ".join(names) or "none"}: checks passed')
    return 1 if err else 0


if __name__ == '__main__':
    sys.exit(main())
