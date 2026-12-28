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

# the block rest_timer (UXD-006 6): every value is written
for line in ('val restTimerRowHeight: Dp = 68.dp', 'val restTimerRowFill = surfaceRaised', 'val restTimerRowWideBarWidth: Dp = 440.dp',
             'val restTimerTimeFamily = FontRole.Display', 'val restTimerTimeSize: TextUnit = 40.sp',
             'val restTimerTimeWeight = FontWeight(700)', 'const val restTimerTimeLineHeight = 1f',
             'val restTimerProgressHeight: Dp = 4.dp', 'val restTimerProgressFill = accent', 'val restTimerProgressTrack = border',
             'val restTimerButtonSize: Dp = 48.dp', 'val restTimerButtonFill = surface', 'val restTimerButtonGap: Dp = 6.dp',
             'val restTimerButtonIcon: Dp = 24.dp', 'val restTimerButtonStepLabel: TextUnit = 16.sp',
             'val restTimerOverFill = accent', 'val restTimerOverText = onAccent', 'val restTimerOverSize: TextUnit = 32.sp',
             'val restTimerFlashFill = surface', 'val restTimerFlashText = accent', 'const val restTimerFlashCount: Int = 4',
             'const val restTimerFlashOnMs: Long = 250L', 'const val restTimerFlashOffMs: Long = 250L',
             'val restTimerRestTimeChipHeight: Dp = 40.dp', 'val restTimerRestTimeChipRadius: Dp = 20.dp',
             'val restTimerRestTimeChipIcon: Dp = 18.dp'):
    assert line in text, line

# a missing block, group or value stops the generation
for group, keys in g.REST_TIMER.items():
    for key in [None, *keys]:
        t = copy.deepcopy(theme)
        if key is None:
            del t['rest_timer'][group]
        else:
            del t['rest_timer'][group][key]
        try:
            g.kotlin(t)
        except SystemExit as e:
            assert 'rest_timer' in str(e), e
        else:
            raise AssertionError(f'no failure without rest_timer.{group}.{key}')
t = copy.deepcopy(theme)
del t['rest_timer']
try:
    g.kotlin(t)
except SystemExit as e:
    assert 'rest_timer' in str(e), e
else:
    raise AssertionError('no failure without rest_timer')

# a colour that is not a role stops the generation
t = copy.deepcopy(theme)
t['rest_timer']['row']['fill'] = 'pink'
try:
    g.kotlin(t)
except SystemExit as e:
    assert 'rest_timer.row.fill' in str(e), e
else:
    raise AssertionError('no failure for an unknown role')

# home_page belongs to the HTML page of BRF-007: the generator skips it
assert 'homePage' not in text and 'home_page' not in text
t = copy.deepcopy(theme)
del t['home_page']
assert g.kotlin(t) == text

# every other generated value stays: the old values are still written
for line in ('val dot: Dp = 6.dp', 'val cornerPill: Dp = 28.dp', 'val chest = Color(0xFFE8552A)', 'val touchTargetMin: Dp = 48.dp'):
    assert line in text, line

# the committed files equal a fresh generation
assert subprocess.run([sys.executable, os.path.join(HERE, 'generate-theme.py'), '--check']).returncode == 0
print('generate-theme: ok')
