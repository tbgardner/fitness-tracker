"""Shared parsing for check_brief.py and check_proposal.py: Markdown sections, table rows, open questions, the vague-word
lint (conventions §7). Plain Python 3.9+; no platform-specific code."""
import re

VAGUE = ['fast', 'quick', 'slow', 'easy', 'simple', 'intuitive', 'user-friendly', 'modern', 'robust', 'scalable',
         'appropriate', 'reasonable', 'as needed', 'etc.', 'and so on', 'some', 'many', 'few', 'should be able to', 'TBD']
_VAGUE_RE = re.compile(r'(?i)(?<![\w-])(' + '|'.join(re.escape(w) for w in VAGUE) + r')(?![\w-])')
EMPTY = {'', '—', '-', '–', 'n/a', 'tbd', '?'}


def plain(text):
    """Markdown links and HTML comments removed: '[G-1](#g-1)' -> 'G-1'."""
    text = re.sub(r'<!--.*?-->', '', text, flags=re.S)
    text = re.sub(r'<a id="[^"]*"></a>', '', text)
    return re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', text)


def section(text, title):
    """Body of the '## <n>. <title>' section (title matched at the start, case-insensitive), or ''."""
    m = re.search(rf'^##\s+\d+\.\s+{title}.*$', text, re.M | re.I)
    if not m:
        return ''
    rest = text[m.end():]
    n = re.search(r'^##\s', rest, re.M)
    return rest[:n.start()] if n else rest


def rows(body, anchor_prefix):
    """Table rows whose first cell holds <a id="<anchor_prefix>…">: list of cell lists (cells stripped, plain)."""
    out = []
    for line in body.split('\n'):
        if line.lstrip().startswith('|') and f'<a id="{anchor_prefix}' in line:
            cells = [plain(c).strip() for c in line.strip().strip('|').split('|')]
            out.append(cells)
    return out


def open_questions(text, title='Open questions'):
    """IDs of open-question rows whose status cell is 'open'."""
    return [r[0].split()[-1] for r in rows(section(text, title), 'q-') if any(c.lower() == 'open' for c in r[1:])]


def vague(text):
    """Vague words found in text (conventions §7), lower-case, in order, without repeats."""
    seen = []
    for w in _VAGUE_RE.findall(plain(text)):
        if w.lower() not in seen:
            seen.append(w.lower())
    return seen


def empty(cell):
    return plain(cell).replace('*(proposed)*', '').strip().lower() in EMPTY


def report(name, err, warn, approved):
    """Print the findings and return the exit code. For an approved artifact the rules came after its approval,
    or it would not have been approved: findings are warnings (fix them in its next version), never a failure."""
    if approved and err:
        warn = [f'(approved before this check) {e}' for e in err] + warn
        err = []
    for w in warn:
        print(f'warning: {w}')
    for e in err:
        print(f'error: {e}')
    print(f'{name}: ' + ('ok' if not err else f'{len(err)} error(s)') + (f', {len(warn)} warning(s)' if warn else ''))
    return 1 if err else 0
