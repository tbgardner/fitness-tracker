"""Write the parts of feature folders that are copied, not written (conventions: Feature).
Usage: build_feature.py [<sdlc/features/name> ...] [--product] [--consolidating CP-NNN] [--root <repository root>]

From a Change proposal's consolidation on, the feature folders are the source of truth for its cases and the product
files for its contract, theme and data (L-063), so they are copied in once, while it is consolidated:
- `--consolidating CP-NNN`: `<folder>/tests.yaml` keeps the cases already there, drops those that verify no item of
  spec.md any more or only superseded ones, and copies in the Change proposal's current cases of spec.md's items, with
  their ids as `TST-NNN/TC-…`; with `--product`, its Architectures' contracts are merged into `product/openapi.yaml`, its
  Architectures' `data_files` copied into `product/` (without the `ARCH-NNN-` in the name) and the theme of its latest
  UX design written to `product/theme.yaml`.
- Without it: a missing tests.yaml is built from every Change proposal spec.md lists; one that exists keeps its cases
  (the folder owns them; a fast-lane change edits them) and gets `untested` brought up to date. `--product` builds a
  missing product file the same way and leaves one that exists alone.
- `untested` lists the acceptance criteria no case verifies and keeps the reasons already written there (an empty
  reason fails check_feature.py until someone writes one).
- `<folder>/architecture.md`: its `## Operations` table, from the current contract, when the file doesn't exist yet and
  each time with `--consolidating` (L-101).
- `<folder>/ux.md`, when it doesn't exist yet: a `from` block for each UX design screen that shows one of its stories.
`sdlc/run consolidate` runs it with `--consolidating` before check_feature.py."""
import argparse, os, sys
import yaml
from sdlc_lib import find_root, front_matter
import feature_lib as fl


def dump(data):
    return yaml.safe_dump(data, sort_keys=False, allow_unicode=True, width=120)


TESTS_HEAD = ('# The current test cases of this feature (conventions: Feature). Each was copied from its Test design when its\n'
              '# Change proposal was consolidated (build_feature.py --consolidating); from then on this file is their source\n'
              '# of truth, changed only by a consolidation or a fast-lane change (L-063).\n')


def build_folder(root, name, cp=None):
    folder = os.path.join(fl.features_dir(root), name)
    spec = fl.read(os.path.join(folder, 'spec.md'))
    if spec is None:
        sys.exit(f'error: {name}/spec.md is missing')
    tp = os.path.join(folder, 'tests.yaml')
    old = yaml.safe_load(open(tp, encoding='utf-8')) if os.path.isfile(tp) else None
    doc = fl.build_tests(root, name, spec, old, cp)
    with open(tp, 'w', encoding='utf-8') as f:
        f.write(TESTS_HEAD + dump(doc))
    fm = front_matter(spec) or {}
    cps = [str(c) for c in fm.get('change_proposals') or []]
    title = fm.get('title') or name
    items = set(fl.spec_items(spec))
    ap = os.path.join(folder, 'architecture.md')
    arch = fl.read(ap)
    if arch is None or cp:
        table = fl.operations_table(fl.current_operations(root), items)
        new = fl.with_operations(arch, table) if arch is not None else (
            f"# {title} — Architecture\n\n## Operations\n{table}\n\n## Design\n<!-- Copy the decisions, screen texts and "
            f"rules of the Architectures that still apply, each under its own from marker (ARCH-NNN#d-n). -->\n")
        if new and new != arch:
            with open(ap, 'w', encoding='utf-8') as f:
                f.write(new)
    up = os.path.join(folder, 'ux.md')
    if not os.path.isfile(up):
        stories = {i.split('.')[0] for i in items if '.AC-' in i}
        parts = []
        for uid, screen in fl.ux_screens(root, [cp] if cp else cps, stories):
            src, _ = fl.resolve(root, f'{uid} §3 "{screen}"', folder)
            parts.append(f'<!-- from: {uid} §3 "{screen}" -->\n| Screen | Stories | Layout | Mockup |\n|---|---|---|---|\n{src}\n')
        with open(up, 'w', encoding='utf-8') as f:
            f.write(f"# {title} — UX\n\n## Screens\n" + ('\n'.join(parts) or 'No screen of its own.\n'))
    print(f'{name}: built tests.yaml ({len(doc["cases"])} cases'
          + (f', {len(doc.get("untested") or [])} untested' if doc.get('untested') else '') + ')')


def build_product(root, cp=None):
    d = os.path.join(fl.features_dir(root), fl.PRODUCT)
    os.makedirs(d, exist_ok=True)
    tp, apath = os.path.join(d, 'theme.yaml'), os.path.join(d, 'openapi.yaml')
    done = []
    theme = fl.product_theme(root, [cp] if cp else None)
    if theme and (cp or not os.path.isfile(tp)):
        with open(tp, 'w', encoding='utf-8') as f:
            f.write(f'# The current theme (conventions: Feature): copied from {theme[0]} at its consolidation; the source of '
                    f'truth from then on (L-063).\n' + dump(theme[1]))
        done.append('theme.yaml')
    if cp or not os.path.isfile(apath):
        base = (yaml.safe_load(open(apath, encoding='utf-8')) or {}) if cp and os.path.isfile(apath) else None
        api = fl.product_contract(root, [cp] if cp else None, base)
        if api and api != base:
            with open(apath, 'w', encoding='utf-8') as f:
                f.write('# The current API contract (conventions: Feature): each Architecture\'s contract merged in at its '
                        'consolidation; the source of truth from then on (L-063).\n' + dump(api))
            done.append('openapi.yaml')
    for fname, (aid, data) in fl.product_data(root, [cp] if cp else None).items():
        fp = os.path.join(d, fname)
        if cp or not os.path.isfile(fp):
            with open(fp, 'w', encoding='utf-8') as f:
                f.write(f'# Data copied from {aid} at its consolidation; the source of truth from then on (L-063).\n'
                        + dump(data))
            done.append(fname)
    print(f'product: {", ".join(done) or "nothing to write"}')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('folders', nargs='*'); ap.add_argument('--product', action='store_true'); ap.add_argument('--root')
    ap.add_argument('--consolidating', metavar='CP-NNN', help='copy in this Change proposal\'s cases, contract, theme and '
                                                              'data (L-063)')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.abspath(a.folders[0]) if a.folders else os.getcwd())
    if a.product:   # first: the folders' Operations tables come from the contract
        build_product(root, a.consolidating)
    for f in a.folders:
        build_folder(root, os.path.basename(os.path.normpath(f)), a.consolidating)


if __name__ == '__main__':
    main()
