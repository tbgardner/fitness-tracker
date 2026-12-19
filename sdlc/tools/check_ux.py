"""Check a UX design and its theme (conventions: UX design rules 1–7).
Usage: check_ux.py <UXD-NNN.md> <CP-NNN.md>
The theme file is the one the UX design names in `theme`, next to it. Prints the contrast of every colour pair the theme
must meet (WCAG 2.1: 4.5:1 for text, 3:1 for controls, focus and meaningful graphics); exit code 1 on any error."""
import os, re, sys, yaml
from sdlc_lib import front_matter

HEX = re.compile(r'^#[0-9A-Fa-f]{6}$')
ROLES = ('background', 'surface', 'text', 'text_muted', 'accent', 'on_accent', 'error', 'focus')
PAIRS = (   # (foreground, background, minimum, what)
    ('text', 'background', 4.5, 'body text'), ('text', 'surface', 4.5, 'text on cards'),
    ('text_muted', 'background', 4.5, 'secondary text'), ('text_muted', 'surface', 4.5, 'secondary text on cards'),
    ('on_accent', 'accent', 4.5, 'text on the accent'), ('error', 'background', 4.5, 'error text'),
    ('error', 'surface', 4.5, 'error text on cards'), ('accent', 'background', 3.0, 'accent controls'),
    ('accent', 'surface', 3.0, 'accent controls on cards'), ('focus', 'background', 3.0, 'focus ring'))
SECTIONS = ('1. Summary', '2. Direction', '3. Screens', '4. Navigation', '5. States', '6. Theme', '7. Accessibility',
            '8. Open questions')


def luminance(h):
    def ch(c):
        c = c / 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (int(h[i:i + 2], 16) for i in (1, 3, 5))
    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)


def contrast(a, b):
    la, lb = sorted((luminance(a), luminance(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


def check_theme(theme, errors):
    """Errors of the theme file; prints the contrast table."""
    for k in ('id', 'type', 'version', 'status', 'themes', 'typography', 'spacing', 'shapes'):
        if k not in theme:
            errors.append(f'theme: missing {k}')
    if theme.get('type') != 'theme':
        errors.append('theme: type must be theme')
    for name, t in (theme.get('themes') or {}).items():
        for role in ROLES:
            v = (t or {}).get(role)
            if not isinstance(v, str) or not HEX.match(v):
                errors.append(f'theme {name}: {role} must be a colour like "#1A2B3C" (got {v!r})')
        if any(e.startswith(f'theme {name}:') for e in errors):
            continue
        for fg, bg, need, what in PAIRS:
            r = contrast(t[fg], t[bg])
            ok = r >= need
            print(f"  {name:6} {fg:>10} on {bg:<10} {r:5.2f}:1 (needs {need}:1, {what}) {'ok' if ok else 'TOO LOW'}")
            if not ok:
                errors.append(f'theme {name}: {fg} on {bg} is {r:.2f}:1, below {need}:1 ({what})')
        for cname, cv in ((t or {}).get('categories') or {}).items():
            if not isinstance(cv, str) or not HEX.match(cv):
                errors.append(f'theme {name}: category {cname} must be a colour like "#1A2B3C"'); continue
            r = contrast(cv, t['surface'])
            print(f"  {name:6} {cname:>10} on surface    {r:5.2f}:1 (needs 3.0:1, meaningful graphic) {'ok' if r >= 3 else 'TOO LOW'}")
            if r < 3:
                errors.append(f'theme {name}: category {cname} on surface is {r:.2f}:1, below 3.0:1')
    if not theme.get('themes'):
        errors.append('theme: no themes')
    scale = (theme.get('typography') or {}).get('scale') or []
    if not scale or any(not {'name', 'size'} <= set(s) for s in scale if isinstance(s, dict)):
        errors.append('theme: typography.scale needs entries with name and size')


def main():
    ux_p, spec_p = sys.argv[1:3]
    errors, warnings = [], []
    text = open(ux_p, encoding='utf-8').read()
    fm = front_matter(text) or {}
    spec_text = open(spec_p, encoding='utf-8').read()
    spec = front_matter(spec_text) or {}
    for k in ('id', 'type', 'title', 'version', 'status', 'parents', 'theme', 'mockups', 'owner'):
        if k not in fm:
            errors.append(f'missing front matter field: {k}')
    if fm.get('type') != 'ux':
        errors.append('type must be ux')
    par = next((p for p in fm.get('parents') or [] if str(p.get('id', '')).startswith('CP-')), None)
    if not par or par.get('id') != spec.get('id'):
        errors.append(f"parents must name {spec.get('id')}")
    elif par.get('version') != spec.get('version') or spec.get('status') != 'approved':
        errors.append(f"parent {par['id']} v{par.get('version')} is not the approved Change proposal "
                      f"(it is v{spec.get('version')}, {spec.get('status')})")
    marks = fm.get('mockups') or []
    labels = {str(m.get('label')) for m in marks if isinstance(m, dict) and m.get('link')}
    if not labels:
        errors.append('mockups: at least one entry with a label and a link')
    for s in SECTIONS:
        if not re.search(rf'^## {re.escape(s)}\s*$', text, re.M):
            errors.append(f'missing section: ## {s}')
    # §3 Screens: stories exist, every row has a mockup that `mockups` names
    sec = re.search(r'^## 3\. Screens\s*$(.*?)(?=^## )', text, re.M | re.S)
    rows = [[c.strip() for c in l.strip().strip('|').split('|')] for l in (sec.group(1) if sec else '').splitlines()
            if l.strip().startswith('|') and not re.match(r'^\|[-\s|:]+\|$', l.strip())][1:]
    rows = [r for r in rows if any(r)]
    stories = set(re.findall(r'<a id="us-\d+"></a>(US-\d+)', spec_text))
    seen = set()
    if not rows:
        errors.append('§3 Screens: no screen')
    for r in rows:
        if len(r) < 4 or not r[0]:
            errors.append(f"§3 Screens: incomplete row: {' | '.join(r)}"); continue
        for us in re.findall(r'US-\d+', r[1]):
            seen.add(us)
            if us not in stories:
                errors.append(f'§3 Screens: {r[0]}: {us} is not a story of {spec.get("id")}')
        if not r[3] or r[3] not in labels:
            errors.append(f"§3 Screens: {r[0]}: its mockup {r[3]!r} is not a label in `mockups`")
    if stories - seen:
        warnings.append(f"stories on no screen (fine if they have none): {', '.join(sorted(stories - seen, key=lambda s: int(s[3:])))}")
    # theme
    theme_p = os.path.join(os.path.dirname(os.path.abspath(ux_p)), str(fm.get('theme') or ''))
    theme = {}
    if not fm.get('theme') or not os.path.isfile(theme_p):
        errors.append(f"theme file not found: {fm.get('theme')}")
    else:
        theme = yaml.safe_load(open(theme_p, encoding='utf-8')) or {}
        print(f"contrast ({os.path.basename(theme_p)}):")
        check_theme(theme, errors)
    # approval
    open_q = re.findall(r'^\|\s*<a id="(q-\d+)"></a>Q-\d+\s*\|.*\|\s*open\s*\|', text, re.M)
    if fm.get('status') == 'approved':
        if open_q:
            errors.append(f"approved with open questions: {', '.join(open_q)}")
        if not fm.get('approved_by'):
            errors.append('approved without approved_by')
        if theme and theme.get('status') != 'approved':
            errors.append('approved, but its theme file is not')
    for w in warnings:
        print(f'warning: {w}')
    print(f"{fm.get('id')}: {len(rows)} screens, {len(labels)} mockup entries, {len(open_q)} open questions")
    print('\n'.join(errors) if errors else 'ux checks passed')
    sys.exit(1 if errors else 0)


if __name__ == '__main__':
    main()
