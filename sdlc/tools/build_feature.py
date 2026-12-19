"""Write the parts of feature folders that are copied, not written (conventions: Feature).
Usage: build_feature.py [<sdlc/features/name> ...] [--product] [--root <repository root>]

- `<folder>/tests.yaml`: every current case of the folder's spec.md items, from the approved Test designs of its
  Change proposals, with its id as `TST-NNN/TC-…`; `untested` lists the acceptance criteria no case verifies and keeps
  the reasons already written there (an empty reason fails check_feature.py until someone writes one).
- `<folder>/architecture.md`, when it doesn't exist yet: its `## Operations` table, from the current contracts.
- `<folder>/ux.md`, when it doesn't exist yet: a `from` block for each UX design screen that shows one of its stories.
- `--product`: `product/theme.yaml` and `product/openapi.yaml`, the current theme and API contract.
Run it after spec.md changes; `sdlc/run consolidate` runs it before check_feature.py."""
import argparse, os, sys
import yaml
from sdlc_lib import find_root, front_matter
import feature_lib as fl


def dump(data):
    return yaml.safe_dump(data, sort_keys=False, allow_unicode=True, width=120)


def build_folder(root, name):
    folder = os.path.join(fl.features_dir(root), name)
    spec = fl.read(os.path.join(folder, 'spec.md'))
    if spec is None:
        sys.exit(f'error: {name}/spec.md is missing')
    tp = os.path.join(folder, 'tests.yaml')
    old = yaml.safe_load(open(tp, encoding='utf-8')) if os.path.isfile(tp) else None
    doc = fl.build_tests(root, name, spec, old)
    with open(tp, 'w', encoding='utf-8') as f:
        f.write(f'# Built by sdlc/tools/build_feature.py from the Test designs of {", ".join(doc["change_proposals"])}: '
                f'do not edit the cases.\n' + dump(doc))
    fm = front_matter(spec) or {}
    cps = [str(c) for c in fm.get('change_proposals') or []]
    title = fm.get('title') or name
    items = set(fl.spec_items(spec))
    ap = os.path.join(folder, 'architecture.md')
    if not os.path.isfile(ap):
        ops = [o for o in fl.operations(root, cps).values() if set(o['covers']) & items]
        rows = '\n'.join(f"| `{o['id']}` | `{o['method']} {o['path']}` | {', '.join(o['covers'])} |" for o in ops)
        with open(ap, 'w', encoding='utf-8') as f:
            f.write(f"# {title} — Architecture\n\n## Operations\n| Operation | Method and path | Covers |\n|---|---|---|\n"
                    f"{rows or '| — | — | — |'}\n\n## Design\n<!-- Copy the decisions, screen texts and rules of the "
                    f"Architectures that still apply, each under its own from marker (ARCH-NNN#d-n). -->\n")
    up = os.path.join(folder, 'ux.md')
    if not os.path.isfile(up):
        stories = {i.split('.')[0] for i in items if '.AC-' in i}
        parts = []
        for uid, screen in fl.ux_screens(root, cps, stories):
            src, _ = fl.resolve(root, f'{uid} §3 "{screen}"', folder)
            parts.append(f'<!-- from: {uid} §3 "{screen}" -->\n| Screen | Stories | Layout | Mockup |\n|---|---|---|---|\n{src}\n')
        with open(up, 'w', encoding='utf-8') as f:
            f.write(f"# {title} — UX\n\n## Screens\n" + ('\n'.join(parts) or 'No screen of its own.\n'))
    print(f'{name}: built tests.yaml ({len(doc["cases"])} cases'
          + (f', {len(doc.get("untested") or [])} untested' if doc.get('untested') else '') + ')')


def build_product(root):
    d = os.path.join(fl.features_dir(root), fl.PRODUCT)
    os.makedirs(d, exist_ok=True)
    theme = fl.product_theme(root)
    if theme:
        with open(os.path.join(d, 'theme.yaml'), 'w', encoding='utf-8') as f:
            f.write(f'# Built by sdlc/tools/build_feature.py: the theme of {theme[0]}. Do not edit.\n' + dump(theme[1]))
    api = fl.product_contract(root)
    if api:
        with open(os.path.join(d, 'openapi.yaml'), 'w', encoding='utf-8') as f:
            f.write('# Built by sdlc/tools/build_feature.py: the merged contracts of the consolidated Architectures. '
                    'Do not edit.\n' + dump(api))
    print(f'product: theme.yaml {"built" if theme else "not needed"}, openapi.yaml {"built" if api else "not needed"}')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('folders', nargs='*'); ap.add_argument('--product', action='store_true'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.abspath(a.folders[0]) if a.folders else os.getcwd())
    for f in a.folders:
        build_folder(root, os.path.basename(os.path.normpath(f)))
    if a.product:
        build_product(root)


if __name__ == '__main__':
    main()
