#!/usr/bin/env python3
"""Tests of generate-theme.py: the block muscle_picture (UXD-005 6) and the values the generator wrote before. Offline."""
import copy, importlib.util, os, subprocess, sys

import yaml

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
spec = importlib.util.spec_from_file_location('generate_theme', os.path.join(HERE, 'generate-theme.py'))
g = importlib.util.module_from_spec(spec); spec.loader.exec_module(g)
theme = yaml.safe_load(open(os.path.join(ROOT, 'contracts', 'theme.yaml'), encoding='utf-8'))

text = g.kotlin(theme)
assert 'val musclePictureHeight: Dp = 84.dp' in text
assert 'val musclePictureNeutral = Color(0xFF3A414C)' in text
assert 'const val musclePictureSecondaryOpacity = 0.42f' in text

# a missing block or value stops the generation
for broken in ('block', 'height', 'neutral', 'secondary_opacity'):
    t = copy.deepcopy(theme)
    if broken == 'block':
        del t['muscle_picture']
    else:
        del t['muscle_picture'][broken]
    try:
        g.kotlin(t)
    except SystemExit as e:
        assert 'muscle_picture' in str(e), e
    else:
        raise AssertionError(f'no failure without {broken}')

# every other generated value stays: the old values are still written
for line in ('val dot: Dp = 6.dp', 'val cornerPill: Dp = 28.dp', 'val chest = Color(0xFFE8552A)', 'val touchTargetMin: Dp = 48.dp'):
    assert line in text, line

# the committed files equal a fresh generation
assert subprocess.run([sys.executable, os.path.join(HERE, 'generate-theme.py'), '--check']).returncode == 0
print('generate-theme: ok')
