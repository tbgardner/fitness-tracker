#!/usr/bin/env python3
"""Rename a product's Spec and Design artifacts to the framework's new names (L-050), once, after upgrading to the
release that introduced them:

    Spec   SPEC-NNN  ->  Change proposal  CP-NNN    (type: proposal; proposal agent; template proposal.md)
    Design DES-NNN   ->  Architecture     ARCH-NNN  (type: architecture; architecture agent; template architecture.md)

Usage, from the product's root, on a clean branch:
    python3 sdlc/tools/migrate_names.py            # dry run: lists the files it would rename and rewrite
    python3 sdlc/tools/migrate_names.py --apply    # renames (git mv) and rewrites; review the diff, run the validators

It touches only the product's own files under sdlc/ (artifacts, reviews, autonomy, usage, releases, pi, run.yaml,
constitution.md, scope.yaml, …): never the framework's files that sdlc/framework.lock.yaml lists. Renaming is a
format-only change, like linkifying: an approved artifact keeps its status and version. Code, tests and docs outside
sdlc/ that name SPEC-NNN or DES-NNN are listed, not changed.
Plain Python 3.9+; no platform-specific code."""
import argparse
import os
import re
import subprocess
import sys

# (pattern, replacement), applied in order. Specific forms come before the generic word rules.
RULES = [
    # ids and type names
    (r'\bSPEC\b', 'CP'),
    (r'\bDES\b', 'ARCH'),
    (r'\bSPEC_ITEM\b', 'CP_ITEM'),
    (r'\btype: spec\b', 'type: proposal'),
    (r'\btype: design\b', 'type: architecture'),
    # files, steps, roles, usage phases, record values
    (r'\bcheck_spec\.py\b', 'check_proposal.py'),
    (r'\bcheck_design\.py\b', 'check_architecture.py'),
    (r'(?<![\w$-])spec\.md\b', 'proposal.md'),
    (r'(?<![\w$-])design\.md\b', 'architecture.md'),
    (r'\bspec_items\b', 'proposal_items'),
    (r'\ball_specs\b', 'all_proposals'),
    (r'\bspec_change\b', 'proposal_change'),
    (r'\bdesign_conformance\b', 'architecture_conformance'),
    (r'\bneeds_design_step\b', 'needs_architecture_step'),
    (r'\bspec@', 'proposal@'),
    (r'(?<![\w-])(?<!test )(?<!Test )(?<!UX )design@', 'architecture@'),
    (r'\bphase: spec\b', 'phase: proposal'),
    (r'\bphase: design\b', 'phase: architecture'),
    (r'--phase spec\b', '--phase proposal'),
    (r'--phase design\b', '--phase architecture'),
    (r'\bdraft spec\b', 'draft proposal'),
    (r'\bdraft design\b', 'draft architecture'),
    (r"'spec'", "'proposal'"),
    (r"'design'", "'architecture'"),
    (r'"spec"', '"proposal"'),
    (r'"design"', '"architecture"'),
    (r'(?m)^(\s+)spec:', r'\1proposal:'),
    (r'(?m)^(\s+)design:', r'\1architecture:'),
    (r'\bSpec agent\b', 'Proposal agent'),
    (r'\bspec agent\b', 'proposal agent'),
    (r'(?<![\w-])(?<!test )(?<!Test )(?<!UX )Design agent\b', 'Architecture agent'),
    (r'(?<![\w-])(?<!test )(?<!Test )(?<!UX )design agent\b', 'architecture agent'),
    (r'(?<![\w-])(?<!test )(?<!Test )(?<!UX )design step\b', 'architecture step'),
    # the artifact names in prose ("Test design" and "UX design" stay)
    (r'\bSpecification\b', 'Change proposal'),
    (r'\bSpecs\b', 'Change proposals'),
    (r'\bSpec\b', 'Change proposal'),
    (r'(?<!Test )(?<!test )(?<!Test-)(?<!UX )\bDesigns\b', 'Architectures'),
    (r'(?<!Test )(?<!test )(?<!Test-)(?<!UX )\bDesign\b', 'Architecture'),
    (r'\b([aA]) Architecture\b', r'\1n Architecture'),
]
COMPILED = [(re.compile(p), r) for p, r in RULES]
FILE_RE = re.compile(r'^(SPEC|DES)-(\d+)')
NEW_PREFIX = {'SPEC': 'CP', 'DES': 'ARCH'}
TEXT_EXT = ('.md', '.yaml', '.yml', '.json', '.jsonl', '.txt')


def rewrite(text):
    for rx, rep in COMPILED:
        text = rx.sub(rep, text)
    return text


def new_name(name):
    m = FILE_RE.match(name)
    return NEW_PREFIX[m.group(1)] + '-' + m.group(2) + name[m.end():] if m else name


def framework_files(root):
    """Paths (relative to root) that the installed framework release owns, from sdlc/framework.lock.yaml."""
    path = os.path.join(root, 'sdlc', 'framework.lock.yaml')
    if not os.path.exists(path):
        return set()
    import yaml
    lock = yaml.safe_load(open(path, encoding='utf-8')) or {}
    files = lock.get('files') or {}
    return set(files) if isinstance(files, (dict, list)) else set()


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    ap.add_argument('--root', default='.')
    ap.add_argument('--apply', action='store_true', help='rename and rewrite (default: dry run)')
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    owned = framework_files(root) | {'sdlc/framework.lock.yaml'}
    git = os.path.isdir(os.path.join(root, '.git'))
    renames, rewrites = [], []
    for d, dirs, files in os.walk(os.path.join(root, 'sdlc')):
        dirs[:] = [x for x in dirs if x not in ('.git', '__pycache__')]
        for f in files:
            rel = os.path.relpath(os.path.join(d, f), root)
            if rel in owned:
                continue
            if f.endswith(TEXT_EXT):
                old = open(os.path.join(root, rel), encoding='utf-8').read()
                new = rewrite(old)
                if new != old:
                    rewrites.append((rel, new))
            parts = rel.split(os.sep)
            moved = os.sep.join(new_name(p) for p in parts)
            if moved != rel:
                renames.append((rel, moved))
    others = []
    if git:
        out = subprocess.run(['git', 'grep', '-l', '-E', r'\b(SPEC|DES)-[0-9]{3}\b', '--', '.', ':!sdlc'],
                             cwd=root, capture_output=True, text=True).stdout
        others = [x for x in out.splitlines() if x]
    print(f'{len(rewrites)} file(s) to rewrite, {len(renames)} to rename.')
    for rel, _ in rewrites:
        print(f'  rewrite {rel}')
    for rel, moved in renames:
        print(f'  rename  {rel} -> {moved}')
    if others:
        print('Outside sdlc/, these files name SPEC-NNN or DES-NNN (not changed; update them by hand if you like):')
        for x in others:
            print(f'  {x}')
    if not a.apply:
        print('Dry run: nothing changed. Run again with --apply.')
        return 0
    for rel, new in rewrites:
        with open(os.path.join(root, rel), 'w', encoding='utf-8') as fh:
            fh.write(new)
    for rel, moved in sorted(renames, key=lambda x: -x[0].count(os.sep)):
        src, dst = os.path.join(root, rel), os.path.join(root, moved)
        if not os.path.exists(src):
            continue
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        if git:
            subprocess.run(['git', 'mv', src, dst], cwd=root, check=True)
        else:
            os.rename(src, dst)
    print('Done. Review the diff, run sdlc/ci/sdlc-validate.sh, and merge it as one change request.')
    return 0


if __name__ == '__main__':
    sys.exit(main())
