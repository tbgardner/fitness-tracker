#!/usr/bin/env python3
"""contracts/ holds copies of approved design files (contracts/sources.yaml names each one's source). Fails when a copy
differs from its source, or a source can't be found in sdlc/artifacts/*/ or sdlc/archive/*/.
Usage: check-contracts.py [--root DIR]"""
import argparse
import glob
import os
import sys

import yaml

ap = argparse.ArgumentParser()
ap.add_argument('--root', default=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))
root = ap.parse_args().root
sources = yaml.safe_load(open(os.path.join(root, 'contracts', 'sources.yaml'), encoding='utf-8')) or {}
status = 0
for copy, source in sources.items():
    found = sorted(glob.glob(os.path.join(root, 'sdlc', 'artifacts', '*', source))
                   + glob.glob(os.path.join(root, 'sdlc', 'archive', '*', source)))
    mine = os.path.join(root, 'contracts', copy)
    if len(found) != 1:
        print(f'contracts: FAIL — {source} (source of contracts/{copy}) found {len(found)} times, expected once', file=sys.stderr)
        status = 1
    elif not os.path.isfile(mine):
        print(f'contracts: FAIL — contracts/{copy} is missing', file=sys.stderr)
        status = 1
    elif open(mine, 'rb').read() != open(found[0], 'rb').read():
        print(f'contracts: FAIL — contracts/{copy} differs from {os.path.relpath(found[0], root)}', file=sys.stderr)
        status = 1
    else:
        print(f'contracts: ok — contracts/{copy} equals {os.path.relpath(found[0], root)}')
for name in sorted(os.listdir(os.path.join(root, 'contracts'))):
    if name not in sources and name not in ('sources.yaml', 'README.md'):
        print(f'contracts: FAIL — contracts/{name} has no source in contracts/sources.yaml', file=sys.stderr)
        status = 1
sys.exit(status)
