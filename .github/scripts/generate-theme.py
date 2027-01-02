#!/usr/bin/env python3
"""Generates the app's theme from the approved theme file (DES-002 D-2, D-3).

Reads contracts/theme.yaml (the product's copy of the approved UXD-004-theme.yaml (UXD-002's theme plus `provider_buttons`)) and writes
  app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui/theme/Theme.kt   (the object AppTheme, DES-002 3.1)
  app/src/androidMain/res/values/theme_colors.xml                              (the window background, DES-002 D-3)

Usage: generate-theme.py [--check] [--theme FILE] [--root DIR]
  --check  write nothing; exit 1 when a committed file differs from a fresh generation (DES-002 D-10, check `theme`).
  --root   the repository root to write into or compare against (default: this repository).
"""
import argparse
import sys
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
THEME_FILE = 'contracts/theme.yaml'
KOTLIN_FILE = 'app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui/theme/Theme.kt'
ANDROID_FILE = 'app/src/androidMain/res/values/theme_colors.xml'

ROLES = ['background', 'surface', 'surface_raised', 'bar', 'border', 'text', 'text_muted', 'text_secondary',
         'accent', 'on_accent', 'error', 'focus']
GROUPS = ['chest', 'back', 'legs', 'shoulders', 'arms', 'core']


def camel(name):
    head, *rest = name.split('_')
    return head + ''.join(p.capitalize() for p in rest)


def number(value):
    """A number as Kotlin writes it: 22.4, 16, 0.08 (no float noise, no trailing zeros)."""
    text = f'{value:.4f}'.rstrip('0').rstrip('.')
    return text


def argb(hex_colour):
    h = hex_colour.lstrip('#').upper()
    if len(h) != 6 or any(c not in '0123456789ABCDEF' for c in h):
        raise SystemExit(f'generate-theme: colour {hex_colour} is not #RRGGBB')
    return f'Color(0xFF{h})'


def muscle_picture(theme):
    """The block muscle_picture (UXD-005 6); a missing block or value stops the generation."""
    block = theme.get('muscle_picture')
    if not isinstance(block, dict):
        raise SystemExit('generate-theme: the theme has no block muscle_picture')
    for key in ('height', 'neutral', 'secondary_opacity'):
        if block.get(key) is None:
            raise SystemExit(f'generate-theme: muscle_picture.{key} is missing')
    return block


REST_TIMER = {   # block rest_timer (UXD-006 6): group -> {key: kind}; kinds: dp, sp, int, ms, role, family, weight, number
    'row': {'height': 'dp', 'fill': 'role', 'wide_bar_width': 'dp'},
    'time': {'family': 'family', 'size': 'sp', 'weight': 'weight', 'line_height': 'number'},
    'progress': {'height': 'dp', 'fill': 'role', 'track': 'role'},
    'button': {'size': 'dp', 'fill': 'role', 'gap': 'dp', 'icon': 'dp', 'step_label': 'sp'},
    'over': {'fill': 'role', 'text': 'role', 'size': 'sp'},
    'flash': {'fill': 'role', 'text': 'role', 'count': 'int', 'on_ms': 'ms', 'off_ms': 'ms'},
    'rest_time_chip': {'height': 'dp', 'radius': 'dp', 'icon': 'dp'},
}


def rest_timer(theme):
    """The block rest_timer (UXD-006 6) as Kotlin lines; a missing block or value stops the generation.
    The block home_page (the plain HTML page of BRF-007) is not generated here."""
    block = theme.get('rest_timer')
    if not isinstance(block, dict):
        raise SystemExit('generate-theme: the theme has no block rest_timer')
    lines = []
    for group, keys in REST_TIMER.items():
        sub = block.get(group)
        if not isinstance(sub, dict):
            raise SystemExit(f'generate-theme: rest_timer.{group} is missing')
        for key, kind in keys.items():
            value = sub.get(key)
            if value is None:
                raise SystemExit(f'generate-theme: rest_timer.{group}.{key} is missing')
            name = camel('rest_timer_' + group + '_' + key)
            if kind == 'role':
                if value not in ROLES:
                    raise SystemExit(f'generate-theme: rest_timer.{group}.{key} is not a colour role: {value}')
                lines.append(f'    val {name} = {camel(value)}')
            elif kind == 'dp':
                lines.append(f'    val {name}: Dp = {number(value)}.dp')
            elif kind == 'sp':
                lines.append(f'    val {name}: TextUnit = {number(value)}.sp')
            elif kind == 'ms':
                lines.append(f'    const val {name}: Long = {int(value)}L')
            elif kind == 'int':
                lines.append(f'    const val {name}: Int = {int(value)}')
            elif kind == 'weight':
                lines.append(f'    val {name} = FontWeight({int(value)})')
            elif kind == 'family':
                if value not in ('display', 'body'):
                    raise SystemExit(f'generate-theme: rest_timer.{group}.{key} is not a font family: {value}')
                lines.append(f'    val {name} = FontRole.{value.capitalize()}')
            else:
                lines.append(f'    const val {name} = {number(value)}f')
    return lines


WORKOUT_SCREEN = {   # block workout_screen (UXD-010 6): nested groups; a leaf is its kind (dp, sp, int, role, number), as in REST_TIMER
    'margin': 'dp', 'narrow_below': 'dp',
    'card': {'padding': 'dp', 'gap': 'dp', 'narrow': {'padding': 'dp'}},
    'set_row': {'height': 'dp', 'gap': 'dp', 'column_gap': 'dp', 'previous': 'number', 'reps': 'number', 'weight': 'number',
                'drop': 'dp', 'field_padding': 'dp', 'previous_size': 'sp',
                'narrow': {'column_gap': 'dp', 'previous': 'number', 'field_padding': 'dp', 'previous_size': 'sp'}},
    'remove_column': {'width': 'dp', 'narrow': {'previous': 'number', 'reps': 'number', 'weight': 'number', 'previous_size': 'sp'}},
    'drop': {'indent': 'dp', 'narrow': {'indent': 'dp'}, 'line': 'dp', 'line_radius': 'dp', 'line_color': 'role', 'frame': 'dp'},
    'swipe': {'reveal': 'dp', 'remove_from': 'dp', 'edge': 'dp', 'fill': 'role', 'icon': 'role'},
    'closed_exercise': {'padding': 'dp', 'gap': 'dp', 'sets_size': 'sp', 'icon': 'role'},
    'alert': {'width': 'dp', 'radius': 'dp', 'fill': 'role', 'button_height': 'dp', 'button': 'role'},
    'icon': {'bar': 'dp', 'row': 'dp', 'drop': 'dp', 'keyboard': 'dp', 'add_exercise': 'dp', 'stroke': 'dp',
             'fill': 'role', 'primary': 'role', 'danger': 'role'},
    'top_bar': {'ios': {'background': 'role', 'border': 'role', 'tint': 'role', 'title': 'role'},
                'android': {'height': 'dp', 'fill': 'role', 'border': 'role', 'title_size': 'sp', 'icon': 'role', 'save': 'role'}},
    'keyboard_bar': {'height': 'dp', 'fill': 'role', 'border': 'role', 'gap': 'dp'},
    'add_set': {'height': 'dp', 'radius': 'dp', 'fill': 'role', 'icon': 'role'},
    'add_exercise': {'height': 'dp', 'radius': 'dp', 'border': 'dp', 'dash': 'role', 'icon': 'role'},
    'undo': {'height': 'dp', 'radius': 'dp', 'margin': 'dp', 'fill': 'role', 'text': 'role', 'seconds': 'int'},
    'hint': {'width': 'dp', 'radius': 'dp', 'fill': 'role', 'text': 'role', 'size': 'sp', 'arrow': 'dp', 'cross': 'dp', 'min_height': 'dp'},
    'menu': {'width': 'dp', 'entry_height': 'dp', 'radius': 'dp', 'fill': 'role', 'border': 'role'},
    'wide': {'save_width': 'dp', 'menu_width': 'dp', 'height': 'dp'},
}


def workout_screen(theme):
    """The block workout_screen (UXD-010 6) as Kotlin lines, narrow values (below narrow_below dp) included;
    a missing block or value stops the generation."""
    block = theme.get('workout_screen')
    if not isinstance(block, dict):
        raise SystemExit('generate-theme: the theme has no block workout_screen')
    lines = []

    def walk(spec, node, path):
        for key, kind in spec.items():
            where = '.'.join(['workout_screen', *path, key])
            value = node.get(key) if isinstance(node, dict) else None
            if value is None:
                raise SystemExit(f'generate-theme: {where} is missing')
            if isinstance(kind, dict):
                walk(kind, value, [*path, key])
                continue
            name = camel('_'.join(['workout_screen', *path, key]))
            if kind == 'role':
                if value not in ROLES:
                    raise SystemExit(f'generate-theme: {where} is not a colour role: {value}')
                lines.append(f'    val {name} = {camel(value)}')
            elif kind == 'dp':
                lines.append(f'    val {name}: Dp = {number(value)}.dp')
            elif kind == 'sp':
                lines.append(f'    val {name}: TextUnit = {number(value)}.sp')
            elif kind == 'int':
                lines.append(f'    const val {name}: Int = {int(value)}')
            else:
                lines.append(f'    const val {name} = {number(value)}f')

    walk(WORKOUT_SCREEN, block, [])
    return lines


def kotlin(theme):
    dark = theme['themes']['dark']
    typo = theme['typography']
    picture = muscle_picture(theme)
    rest = rest_timer(theme)
    workout = workout_screen(theme)
    lines = [
        '// GENERATED by .github/scripts/generate-theme.py from UXD-004-theme.yaml (DES-002 D-2). Do not edit: change the',
        '// theme file and run the generator. The pipeline fails when this file differs from a fresh generation (D-10).',
        'package io.github.tbgardner.fitness.app.ui.theme',
        '',
        'import androidx.compose.runtime.staticCompositionLocalOf',
        'import androidx.compose.ui.graphics.Color',
        'import androidx.compose.ui.text.font.FontWeight',
        'import androidx.compose.ui.unit.Dp',
        'import androidx.compose.ui.unit.TextUnit',
        'import androidx.compose.ui.unit.dp',
        'import androidx.compose.ui.unit.em',
        'import androidx.compose.ui.unit.sp',
        '',
        '/** The two font families of the theme file; the bundled fonts are bound to them where the fonts are loaded. */',
        'enum class FontRole { Display, Body, ProviderTitle }',
        '',
        '/** A type style of the theme file. [upperCase] styles are shown in upper case; [tracking] is in em. */',
        'data class AppTextStyle(',
        '    val role: FontRole,',
        '    val size: TextUnit,',
        '    val weight: FontWeight,',
        '    val lineHeight: TextUnit,',
        '    val upperCase: Boolean,',
        '    val tracking: TextUnit,',
        ')',
        '',
        '/** The one (dark) theme of the app: every colour, type style, space and corner screens use (SPEC-002/BR-3). */',
        'object AppTheme {',
    ]
    for role in ROLES:
        lines.append(f'    val {camel(role)} = {argb(dark[role])}')
    lines.append('')
    for group in GROUPS:
        lines.append(f'    val {group} = {argb(dark["categories"][group])}')
    lines += ['', '    /** The muscle-group colours in the order of SPEC-001/BR-5. */',
              '    val muscleGroups = listOf(' + ', '.join(GROUPS) + ')', '']
    lines.append(f'    val displayFamily = "{typo["families"]["display"]}"')
    lines.append(f'    val bodyFamily = "{typo["families"]["body"]}"')
    pb = theme['provider_buttons']
    lines.append(f'    val providerTitleFamily = "{pb["title"]["family"]}"')
    lines.append('')
    for style in typo['scale']:
        role = 'Display' if style['family'] == 'display' else 'Body'
        size = style['size']
        lines += [
            f'    val {camel(style["name"])} = AppTextStyle(',
            f'        role = FontRole.{role},',
            f'        size = {number(size)}.sp,',
            f'        weight = FontWeight({style["weight"]}),',
            f'        lineHeight = {number(size * style["line_height"])}.sp,',
            f'        upperCase = {"true" if style.get("case") == "upper" else "false"},',
            f'        tracking = {number(style.get("tracking", 0))}.em,',
            '    )',
        ]
    lines += ['', f'    /** Fixed-width figures for weights, reps, scores and dates: "{typo["numbers"]}". */',
              f'    const val numbers = "{typo["numbers"]}"', '']
    lines.append('    /** The spacing steps. */')
    lines.append('    val spacing: List<Dp> = listOf(' + ', '.join(f'{s}.dp' for s in theme['spacing']) + ')')
    for name, value in theme['shapes'].items():
        lines.append(f'    val corner{name.capitalize()}: Dp = {value}.dp')
    lines += [
        f'    val touchTargetMin: Dp = {theme["touch_target_min"]}.dp',
        f'    val todayRing: Dp = {theme["today_ring"]}.dp',
        f'    val dot: Dp = {theme["dot"]}.dp',
        '',
        '    /** The muscle picture on an exercise card (UXD-005 6, ARCH-005 D-8): its height, the grey of every part the exercise',
        '     *  does not work, and the opacity of the secondary muscle group (the main one is drawn at full strength). */',
        f'    val musclePictureHeight: Dp = {number(picture["height"])}.dp',
        f'    val musclePictureNeutral = {argb(picture["neutral"])}',
        f'    const val musclePictureSecondaryOpacity = {number(picture["secondary_opacity"])}f',
        '',
        '    /** The title of the two provider buttons (`provider_buttons.title`): Google Sans, the one font of both. */',
        '    val providerTitle = AppTextStyle(',
        '        role = FontRole.ProviderTitle,',
        f'        size = {number(pb["title"]["size"])}.sp,',
        f'        weight = FontWeight({pb["title"]["weight"]}),',
        f'        lineHeight = {number(pb["title"]["size"] * 1.2)}.sp,',
        '        upperCase = false,',
        '        tracking = 0.em,',
        '    )',
        f'    val providerButtonHeight: Dp = {pb["height"]}.dp',
        f'    val providerButtonFill = {argb(pb["fill"])}',
        f'    val appleTitle = {argb(pb["apple"]["title"])}',
        f'    val googleTitle = {argb(pb["google"]["title"])}',
        f'    val googleStroke = {argb(pb["google"]["stroke"])}',
        f'    val providerLogoBox: Dp = {pb["logo_box"]}.dp',
        f'    val providerLogoGap: Dp = {pb["logo_gap"]}.dp',
        '',
        '    /** The rest row, its buttons, the flash and the rest time chip (UXD-006 6). Colours are roles of this theme. */',
        *rest,
        '',
        '/** The workout screen and the exercise screens (UXD-010 6); the `Narrow` values apply below `workoutScreenNarrowBelow`. */',
        *workout,
        '}',
        '',
        '/** Screens read the theme through this local (DES-002 D-2). */',
        'val LocalAppTheme = staticCompositionLocalOf { AppTheme }',
        '',
    ]
    return '\n'.join(lines)


def android(theme):
    background = theme['themes']['dark']['background'].upper()
    return '\n'.join([
        '<?xml version="1.0" encoding="utf-8"?>',
        '<!-- GENERATED by .github/scripts/generate-theme.py from UXD-004-theme.yaml (DES-002 D-3). Do not edit. -->',
        '<resources>',
        f'    <color name="window_background">{background}</color>',
        '</resources>',
        '',
    ])


def generate(theme_file):
    theme = yaml.safe_load(Path(theme_file).read_text(encoding='utf-8'))
    return {KOTLIN_FILE: kotlin(theme), ANDROID_FILE: android(theme)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--check', action='store_true')
    ap.add_argument('--root', default=str(REPO))
    ap.add_argument('--theme', default=None)
    args = ap.parse_args()
    root = Path(args.root)
    theme_file = args.theme or root / THEME_FILE
    files = generate(theme_file)
    bad = 0
    for rel, text in files.items():
        path = root / rel
        if args.check:
            if not path.is_file() or path.read_text(encoding='utf-8') != text:
                print(f'theme: {rel} differs from a fresh generation; run .github/scripts/generate-theme.py', file=sys.stderr)
                bad = 1
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding='utf-8')
            print(f'wrote {rel}')
    return bad


if __name__ == '__main__':
    sys.exit(main())
