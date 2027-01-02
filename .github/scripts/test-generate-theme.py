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

# the block workout_screen (UXD-010 6): every value is written, the narrow ones too
for line in ('val workoutScreenMargin: Dp = 8.dp', 'val workoutScreenNarrowBelow: Dp = 400.dp',
             'val workoutScreenCardPadding: Dp = 12.dp', 'val workoutScreenCardNarrowPadding: Dp = 8.dp',
             'const val workoutScreenSetRowPrevious = 1.1f', 'const val workoutScreenSetRowNarrowPrevious = 1.25f',
             'val workoutScreenSetRowNarrowPreviousSize: TextUnit = 15.sp', 'val workoutScreenSetRowNarrowFieldPadding: Dp = 6.dp',
             'const val workoutScreenRemoveColumnNarrowReps = 0.8f', 'const val workoutScreenRemoveColumnNarrowWeight = 1.05f',
             'val workoutScreenDropIndent: Dp = 20.dp', 'val workoutScreenDropNarrowIndent: Dp = 16.dp',
             'val workoutScreenDropLineColor = accent', 'val workoutScreenSwipeFill = error', 'val workoutScreenSwipeIcon = onAccent',
             'val workoutScreenAlertWidth: Dp = 300.dp', 'val workoutScreenIconStroke: Dp = 2.dp', 'val workoutScreenIconDanger = error',
             'val workoutScreenTopBarIosTint = accent', 'val workoutScreenTopBarAndroidHeight: Dp = 56.dp',
             'val workoutScreenTopBarAndroidTitleSize: TextUnit = 20.sp', 'val workoutScreenKeyboardBarGap: Dp = 16.dp',
             'val workoutScreenAddExerciseDash = textMuted', 'const val workoutScreenUndoSeconds: Int = 10',
             'val workoutScreenUndoFill = text', 'val workoutScreenHintSize: TextUnit = 15.sp', 'val workoutScreenMenuEntryHeight: Dp = 52.dp',
             'val workoutScreenWideSaveWidth: Dp = 72.dp'):
    assert line in text, line


def leaves(spec, path=()):
    for key, kind in spec.items():
        yield from leaves(kind, (*path, key)) if isinstance(kind, dict) else [(*path, key)]


# a missing block, group or value stops the generation
t = copy.deepcopy(theme)
del t['workout_screen']
try:
    g.kotlin(t)
except SystemExit as e:
    assert 'workout_screen' in str(e), e
else:
    raise AssertionError('no failure without workout_screen')
for path in leaves(g.WORKOUT_SCREEN):
    t = copy.deepcopy(theme)
    node = t['workout_screen']
    for key in path[:-1]:
        node = node[key]
    del node[path[-1]]
    try:
        g.kotlin(t)
    except SystemExit as e:
        assert '.'.join(['workout_screen', *path]) in str(e), e
    else:
        raise AssertionError(f'no failure without workout_screen.{".".join(path)}')
t = copy.deepcopy(theme)
t['workout_screen']['swipe']['fill'] = 'pink'
try:
    g.kotlin(t)
except SystemExit as e:
    assert 'workout_screen.swipe.fill' in str(e), e
else:
    raise AssertionError('no failure for an unknown role in workout_screen')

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
