"""The failing tests of a pipeline as text for an agent: which come first, and what is left out when there are many (L-099).
Used by the platform adapters (adapters/*/platform.py) and by sdlc/run. A test is a dict: class, name, kind (failure | error),
message, stack (a list of lines)."""
import re

DETAILED, STACK_LINES, DETAIL_CHARS, ALL_CHARS = 20, 12, 12000, 16000


def title(t):
    return f"{t.get('class') or '?'} › {t.get('name') or '?'}"


def reason(t, chars=500):
    """The first words of why it failed: its message, or the first line of its stack where a runner writes the message there."""
    said = (t.get('message') or '').strip() or next((x.strip() for x in t.get('stack') or [] if x.strip()), '')
    return re.sub(r'\s+', ' ', said)[:chars]


def listing(tests, order=None):
    """Every failing test with its name and reason, sorted by `order(name)`, lowest first. The first DETAILED also
    have the start of their stack; nothing is dropped without a line that says so."""
    tests = sorted(tests, key=lambda t: order(t.get('name') or '')) if order else list(tests)   # stable: ties as they came
    out, size, shown = [], 0, 0
    for n, t in enumerate(tests):
        full = f"- {title(t)}\n  {t.get('kind') or 'failure'}: {(t.get('message') or '').strip()[:500]}\n" + \
            ''.join(f'    {x.rstrip()[:500]}\n' for x in (t.get('stack') or [])[:STACK_LINES])
        entry = full if n < DETAILED and size + len(full) <= DETAIL_CHARS else f'- {title(t)}: {reason(t, 200) or "no message"}\n'
        if size + len(entry) > ALL_CHARS:
            break
        out.append(entry)
        size, shown = size + len(entry), shown + 1
    if shown < len(tests):
        out.append(f'- … and {len(tests) - shown} more failing case(s)\n')
    return ''.join(out).strip()
