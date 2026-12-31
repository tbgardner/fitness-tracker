"""Check feature folders, the current picture of how each product feature works (conventions: Feature).
Usage: check_feature.py [<sdlc/features/name> ...] [--consolidating CP-NNN] [--root <repository root>]
       With no folder, checks every folder under sdlc/features/ and the product files.

From a Change proposal's consolidation on, the feature folders are the source of truth for its items, cases, screens
and design (L-063): its copies are compared with their sources once, while it is consolidated (`--consolidating
CP-NNN`, run by `sdlc/run consolidate` and by the pipeline of its "Consolidate CP-NNN into …" change request). After
that a fast-lane change edits the folder, and the checks are about the folders themselves.

spec.md
  S1. Front matter: `type: feature_spec`, `feature` equal to the folder name, `title`, `status` live | deprecated,
      `updated`, and a non-empty `change_proposals` list.
  S2. Every Change proposal listed exists (a file, or the register once retired), is approved and names this feature in
      `features` (Change proposal rule 12; a warning for one from before that rule, which has no `features`).
  S3. Every item defined here (`**CP-NNN/US-n.AC-m**`, `**CP-NNN/BR-n**`, `**CP-NNN/NFR-n**`) belongs to a listed
      Change proposal, exists in it, is defined once and isn't superseded by a consolidated Change proposal (an
      approved one changes the folders only at `sdlc/run consolidate`, L-062).
  S4. No item is defined in more than one feature folder. Consolidating: every item of the Change proposal that isn't
      superseded is defined in exactly one.
  S5. Consolidating: every item of the Change proposal reads as it says it: an AC says its Given, When and Then in
      order, a BR its rule, an NFR its category, requirement, threshold and verification (links, case and punctuation
      aside).
tests.yaml
  T1. Every case verifies an item of spec.md, is listed once, and isn't retired (every item it verifies superseded by
      a consolidated Change proposal); `feature` and `change_proposals` match spec.md. Consolidating: every current
      case of the Change proposal's approved Test designs that verifies an item of spec.md is there, copied unchanged
      with its id as `TST-NNN/TC-…` (build_feature.py --consolidating copies them).
  T2. Every acceptance criterion of spec.md is verified by one of its cases, or is in `untested` with a reason.
ux.md, architecture.md
  B1. Every `<!-- from: REF -->` block names (`ID#anchor`, `ID §n`, `ID §n "first cell"`) a known UX design,
      Architecture, Test design or Change proposal of a consolidated Change proposal (any feature folder's; a later
      UX design may show an earlier one's behaviour). Consolidating: a block from one of that Change proposal's
      artifacts resolves to the approved artifact, and the copy says what the source says (links, anchors, heading
      marks and table rules aside).
  B2. Consolidating: ux.md copies every §3 screen row of the Change proposal's UX designs whose Stories name a story
      of spec.md.
  B3. architecture.md's `## Operations` table lists every operation of the current contract (`product/openapi.yaml`)
      whose `x-sdlc-covers` names an item of spec.md, with its method, path and the items of spec.md it covers as the
      contract has them, and no other operation. Another feature's items in a row aren't compared (L-101).
product (with no folder given)
  P1. Consolidating: `product/openapi.yaml` has every operation of the Change proposal's Architectures as their
      contracts have it, `product/theme.yaml` is the theme of its latest approved UX design (when it has one), and each
      of its Architectures' `data_files` is in `product/` under its name without the `ARCH-NNN-` (build_feature.py
      --consolidating writes them).
Exit code 1 on any error."""
import argparse, os, re, sys
import yaml
from sdlc_lib import (find_root, front_matter, proposal_items, all_proposals, proposal_features, proposal_metas,
                      proposal_item_ids, artifact_meta, known_ids)
import feature_lib as fl


def check_spec(root, name, text, metas, sup, cp_new, err, warn):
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
        if cp not in metas:
            err.append(f'{name}/spec.md: {cp} does not exist under sdlc/artifacts/ or in the register (S2)')
            continue
        meta = metas[cp]
        if meta.get('status') != 'approved':
            err.append(f"{name}/spec.md: {cp} is {meta.get('status')}, not approved (S2)")
        items_of[cp] = proposal_item_ids(root, cp)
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
    # S5, consolidating: the Change proposal's items read as it says them (checked once, at consolidation; L-063)
    props = all_proposals(root)
    if cp_new in cps and cp_new in props:
        texts = fl.item_texts(props[cp_new][2])
        for ref, line in fl.spec_lines(text).items():
            cp, item = ref.split('/', 1)
            parts = texts.get(item) if cp == cp_new else None
            if parts and fl.wording_differs(line, parts, ordered='.AC-' in item):
                err.append(f'{name}/spec.md: {ref} does not read as {cp} v{props[cp][1].get("version")} says it: copy '
                           f'its wording (S5)')
    return cps


def check_tests(root, name, spec_text, cp_new, sup, err):
    path = os.path.join(fl.features_dir(root), name, 'tests.yaml')
    if not os.path.isfile(path):
        err.append(f'{name}/tests.yaml is missing: run `python3 sdlc/tools/build_feature.py sdlc/features/{name}` (T1)')
        return
    have = yaml.safe_load(open(path, encoding='utf-8')) or {}
    fm = front_matter(spec_text) or {}
    items = set(fl.spec_items(spec_text))
    hlist = [c for c in have.get('cases') or [] if isinstance(c, dict)]
    hc = {c.get('id'): c for c in hlist}
    if len(hc) != len(have.get('cases') or []):
        err.append(f'{name}/tests.yaml: a case is listed twice, or a case is not a mapping (T1)')
    for ref, c in hc.items():
        vs = [str(v) for v in c.get('verifies') or []]
        if not items & set(vs):
            err.append(f'{name}/tests.yaml: case {ref} verifies no item of spec.md (T1)')
        elif all(v in sup for v in vs):
            err.append(f'{name}/tests.yaml: case {ref} is retired: every item it verifies is superseded (T1)')
    if have.get('feature') != name or [str(c) for c in have.get('change_proposals') or []] != \
            [str(c) for c in fm.get('change_proposals') or []]:
        err.append(f'{name}/tests.yaml: `feature` and `change_proposals` must match spec.md (T1)')
    if cp_new in [str(c) for c in fm.get('change_proposals') or []]:   # consolidating: its cases, as its Test designs say
        for ref, c in fl.current_cases(root, [cp_new]).items():
            if not items & set(c.get('verifies') or []):
                continue
            want = {'id': ref}
            want.update({k: v for k, v in c.items() if k != 'id'})
            if ref not in hc:
                err.append(f'{name}/tests.yaml: case {ref} verifies an item of spec.md and is missing (T1)')
            elif hc[ref] != want:
                err.append(f'{name}/tests.yaml: case {ref} differs from its Test design: rebuild with build_feature.py '
                           f'--consolidating {cp_new} (T1)')
    verified = {v for c in hc.values() for v in c.get('verifies') or []}
    untested = {u.get('item'): u.get('reason') for u in have.get('untested') or [] if isinstance(u, dict)}
    for item in fl.spec_items(spec_text):
        if '.AC-' not in item or item in verified:
            continue
        if not str(untested.get(item) or '').strip():
            err.append(f'{name}/tests.yaml: {item} is verified by no case: give the reason in `untested` (T2)')
    for item in untested:
        if item in verified:
            err.append(f'{name}/tests.yaml: {item} is in `untested` but {", ".join(r for r, c in hc.items() if item in (c.get("verifies") or []))} verifies it (T2)')
        elif item not in items:
            err.append(f'{name}/tests.yaml: `untested` names {item}, which is not in spec.md (T2)')


def _block_cp(root, aid):
    """The Change proposal an artifact belongs to (itself for a Change proposal), from its file or the register."""
    if aid.startswith('CP-'):
        return aid
    try:
        return fl.parent_cp(artifact_meta(root, aid))
    except LookupError:
        return None


def check_blocks(root, name, fname, text, cp_new, err):
    consolidated = set(fl.consolidated_cps(root))
    known = known_ids(root)
    for line, ref, body in fl.blocks(text):
        m = fl.REF.match(ref.strip())
        if not m:
            err.append(f'{name}/{fname}:{line}: from {ref}: not ID#anchor, ID §n or ID §n "first cell" (B1)')
            continue
        aid = m.group('id')
        if aid not in known:
            err.append(f'{name}/{fname}:{line}: from {ref}: {aid} is not a known artifact (B1)')
            continue
        cp = _block_cp(root, aid)
        if cp not in consolidated:
            err.append(f'{name}/{fname}:{line}: from {ref}: {aid} belongs to {cp}, which no feature folder lists (B1)')
        if not cp_new or cp != cp_new:
            continue   # the folder owns the copy: it was compared once, at consolidation (L-063)
        try:
            src, _ = fl.resolve(root, ref)
        except LookupError as e:
            err.append(f'{name}/{fname}:{line}: from {ref}: {e} (B1)')
            continue
        if (artifact_meta(root, aid) or {}).get('status') != 'approved':
            err.append(f'{name}/{fname}:{line}: from {ref}: {aid} is not approved (B1)')
        if fl.plain(body) != fl.plain(src):
            err.append(f'{name}/{fname}:{line}: the block from {ref} differs from its source: copy it as it is (B1)')


def check_ux(root, name, text, cp_new, stories, err):
    have = {fl.REF.match(ref.strip()).group('row') for _, ref, _ in fl.blocks(text)
            if fl.REF.match(ref.strip()) and fl.REF.match(ref.strip()).group('row')}
    for uid, screen in fl.ux_screens(root, [cp_new], stories):
        if screen not in have:
            err.append(f'{name}/ux.md: screen "{screen}" of {uid} shows a story of this feature: copy it '
                       f'(`<!-- from: {uid} §3 "{screen}" -->`) (B2)')


def check_arch(root, name, text, ops, items, err):
    table = fl.ops_table(text)
    want = {o: d for o, d in ops.items() if set(d['covers']) & items}
    for o, d in sorted(want.items()):
        if o not in table:
            err.append(f'{name}/architecture.md: operation {o} ({d["method"]} {d["path"]}) covers an item of this feature: '
                       f'add it to `## Operations` (B3)')
    for o, (method, route, covers) in sorted(table.items()):
        d = ops.get(o)
        if not d:
            err.append(f'{name}/architecture.md: operation {o} is in no current contract (B3)')
        elif o not in want:
            err.append(f'{name}/architecture.md: operation {o} covers no item of this feature (B3)')
        elif (method, route, set(covers) & items) != (d['method'], d['path'], set(d['covers']) & items):
            # only this feature's items: another feature's consolidation may add its own to the operation (L-101)
            err.append(f'{name}/architecture.md: operation {o} must read {d["method"]} {d["path"]} covering '
                       f'{", ".join(c for c in d["covers"] if c in items)} (B3)')


def check_folder(root, name, metas, sup, ops, cp_new, err, warn):
    folder = os.path.join(fl.features_dir(root), name)
    text = fl.read(os.path.join(folder, 'spec.md'))
    if text is None:
        err.append(f'{name}/spec.md is missing')
        return set()
    cps = check_spec(root, name, text, metas, sup, cp_new, err, warn)
    items = set(fl.spec_items(text))
    check_tests(root, name, text, cp_new, sup, err)
    stories = {i.split('.')[0] for i in items if '.AC-' in i}
    for fname in ('ux.md', 'architecture.md'):
        t = fl.read(os.path.join(folder, fname))
        if t is None:
            err.append(f'{name}/{fname} is missing')
            continue
        check_blocks(root, name, fname, t, cp_new if cp_new in cps else None, err)
        if fname == 'ux.md':
            if cp_new in cps:
                check_ux(root, name, t, cp_new, stories, err)
        else:
            check_arch(root, name, t, ops, items, err)
    return items


def same_operation(now, op):
    """The contract's operation is `op`, whose `x-sdlc-covers` may stand among others."""
    if not (isinstance(now, dict) and isinstance(op, dict)):
        return now == op
    rest = [{k: v for k, v in o.items() if k != 'x-sdlc-covers'} for o in (now, op)]
    return rest[0] == rest[1] and set(op.get('x-sdlc-covers') or []) <= set(now.get('x-sdlc-covers') or [])


def check_product(root, cp, err):
    """P1 for the Change proposal being consolidated: its contract, theme and data files are in product/."""
    d = os.path.join(fl.features_dir(root), fl.PRODUCT)
    api_p = os.path.join(d, 'openapi.yaml')
    have = (yaml.safe_load(open(api_p, encoding='utf-8')) or {}) if os.path.isfile(api_p) else {}
    for aid, p, data in fl.sources(root, [cp])['ARCH']:
        doc = fl.contract(p, data) or {}
        for route, ops in (doc.get('paths') or {}).items():
            for method, op in (ops or {}).items():
                now = ((have.get('paths') or {}).get(route) or {}).get(method)
                # covers: at least its own; the merge keeps those of earlier Change proposals beside them (L-101)
                if not same_operation(now, op):
                    err.append(f'product/openapi.yaml: {method.upper()} {route} is not as {aid}\'s contract has it: '
                               f'run `python3 sdlc/tools/build_feature.py --product --consolidating {cp}` (P1)')
        for fname in data.get('data_files') or []:
            fp = os.path.join(os.path.dirname(p), str(fname))
            dp = os.path.join(d, fl.data_name(aid, fname))
            if os.path.isfile(fp) and (not os.path.isfile(dp) or yaml.safe_load(open(dp, encoding='utf-8'))
                                       != yaml.safe_load(open(fp, encoding='utf-8'))):
                err.append(f'product/{fl.data_name(aid, fname)} is not {aid}\'s {fname} (P1)')
    theme = fl.product_theme(root, [cp])
    tp = os.path.join(d, 'theme.yaml')
    if theme and (not os.path.isfile(tp) or (yaml.safe_load(open(tp, encoding='utf-8')) or {}) != theme[1]):
        err.append(f'product/theme.yaml is not the theme of {theme[0]}: rebuild it with build_feature.py --product '
                   f'--consolidating {cp} (P1)')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('folders', nargs='*'); ap.add_argument('--root')
    ap.add_argument('--consolidating', metavar='CP-NNN', help='the Change proposal being consolidated: compare its copies '
                                                              'with their sources (L-063)')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.abspath(a.folders[0]) if a.folders else os.getcwd())
    names = [os.path.basename(os.path.normpath(f)) for f in a.folders] or fl.feature_names(root)
    cp_new = a.consolidating
    metas, sup = proposal_metas(root), fl.consolidated_supersessions(root)   # L-062: not before consolidation
    ops = fl.current_operations(root)
    err, warn, everywhere = [], [], {}
    for n in fl.feature_names(root):
        for i in fl.spec_items(fl.read(os.path.join(fl.features_dir(root), n, 'spec.md'))):
            everywhere.setdefault(i, set()).add(n)
    if cp_new and cp_new not in all_proposals(root):
        err.append(f'{cp_new}: no Change proposal file to consolidate')
    for n in names:
        check_folder(root, n, metas, sup, ops, cp_new, err, warn)
    # S4: no item in more than one folder; consolidating: every current item of the Change proposal in exactly one
    for ref, where in sorted(everywhere.items()):
        if len(where) > 1 and (not a.folders or where & set(names)):
            err.append(f'{ref.split("/")[0]}: {ref} is in more than one feature folder: {", ".join(sorted(where))} (S4)')
    if cp_new in all_proposals(root):
        for item in proposal_items(all_proposals(root)[cp_new][2]):
            ref = f'{cp_new}/{item}'
            if ref not in sup and not everywhere.get(ref):
                err.append(f'{cp_new}: {ref} is in no feature folder (S4)')
        if not a.folders:
            check_product(root, cp_new, err)
    for w in warn:
        print(f'warning: {w}')
    print('\n'.join(err) if err else f'features: {", ".join(names) or "none"}: checks passed'
          + (f' (consolidating {cp_new})' if cp_new else ''))
    return 1 if err else 0


if __name__ == '__main__':
    sys.exit(main())
