"""Check the framework's lessons file (sdlc/README.md: Improving the framework).
Usage: check_lessons.py <LESSONS.md> [--base <the file at the base commit>] [--changed <file list>]
                        [--messages <commit messages>]

Always:
  1. Every Log entry starts with `- **L-NNN** (YYYY-MM-DD) <title>` and has `Evidence:`, `Lesson:` and
     `Change:` lines. IDs run L-001, L-002, ... in order, with no gaps or repeats.
  2. Warning when more than FOLD_AFTER entries aren't cited in the themed sections above the Log yet:
     time to fold them in.
With --changed (the files a change request changes, one per line):
  3. A change to a framework file (FRAMEWORK below) adds at least one Log entry: an ID that isn't in --base.
     The exception is a commit message line `Lesson: none — <reason>` in --messages (a typo, a rename,
     a wording fix).
Exit code 1 on any error."""
import argparse, re, sys
from sdlc_lib import matches

FRAMEWORK = ['sdlc/conventions.md', 'sdlc/README.md', 'sdlc/run', 'sdlc/framework', 'sdlc/templates/**', 'sdlc/tools/**',
             'sdlc/agents/**', 'sdlc/ci/**', 'adapters/**', '.claude/skills/sdlc/**']
FOLD_AFTER = 10
LOG_HEADING = re.compile(r'^## Log\s*$', re.M)
ENTRY = re.compile(r'^- \*\*(L-\d{3})\*\* \((\d{4}-\d{2}-\d{2})\) \S', re.M)
PARTS = ('Evidence:', 'Lesson:', 'Change:')
NONE = re.compile(r'^\s*Lesson:\s*none\s*[—–:-]+\s*(\S.{4,})$', re.M | re.I)


def split(text):
    m = LOG_HEADING.search(text)
    if not m:
        return text, None
    log = re.sub(r'^```.*?^```[^\n]*\n?', '', text[m.end():], flags=re.M | re.S)   # the form example
    return text[:m.start()], log


def entries(log):
    """[(id, block text)] in file order."""
    starts = list(ENTRY.finditer(log))
    out = []
    for i, m in enumerate(starts):
        end = starts[i + 1].start() if i + 1 < len(starts) else len(log)
        body = log.find('\n', m.end())
        body = end if body < 0 or body > end else body + 1
        nxt = re.search(r'^\S', log[body:end], re.M)   # the entry ends at the next unindented line
        out.append((m.group(1), log[m.start():body + nxt.start() if nxt else end]))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('lessons'); ap.add_argument('--base'); ap.add_argument('--changed'); ap.add_argument('--messages')
    a = ap.parse_args()
    err, warn = [], []
    themes, log = split(open(a.lessons, encoding='utf-8').read())
    if log is None:
        sys.exit(f'error: {a.lessons} has no "## Log" section')

    found = entries(log)
    for line in log.splitlines():
        if line.startswith('- ') and not ENTRY.match(line):
            err.append(f'Log line not in the entry form `- **L-NNN** (YYYY-MM-DD) <title>`: {line[:80]}')
    for n, (eid, block) in enumerate(found, 1):
        if eid != f'L-{n:03d}':
            err.append(f'{eid}: expected L-{n:03d} (IDs run in order, no gaps or repeats)')
        for part in PARTS:
            if not re.search(r'^\s+- ' + part + r'\s*\S', block, re.M):
                err.append(f'{eid}: no `{part}` line (an indented `- {part} …` under the entry)')
    unfolded = [eid for eid, _ in found if not re.search(r'\b' + eid + r'\b', themes)]
    if len(unfolded) > FOLD_AFTER:
        warn.append(f'{len(unfolded)} Log entries aren\'t in the themed sections yet ({", ".join(unfolded)}): '
                    'fold them in and update "The short version"')

    if a.changed:
        changed = [l.strip() for l in open(a.changed, encoding='utf-8') if l.strip()]
        fw = [p for p in changed if matches(p, FRAMEWORK)]
        if fw:
            before = set()
            if a.base:
                _, base_log = split(open(a.base, encoding='utf-8').read())
                before = {eid for eid, _ in entries(base_log or '')}
            new = [eid for eid, _ in found if eid not in before]
            msgs = open(a.messages, encoding='utf-8').read() if a.messages else ''
            none = NONE.search(msgs)
            if new:
                print(f'framework change ({len(fw)} files) records {", ".join(new)}')
            elif none:
                print(f'framework change ({len(fw)} files), no lesson: {none.group(1).strip()}')
            else:
                err.append(f'this change request changes framework files ({", ".join(fw[:5])}'
                           f'{", …" if len(fw) > 5 else ""}) but adds no entry to the Log of {a.lessons}. '
                           'Add one (sdlc/README.md: Improving the framework), or, for a change with nothing to '
                           'learn from, add a commit whose message has the line `Lesson: none — <reason>`.')

    for w in warn:
        print('warning:', w)
    for e in err:
        print('error:', e)
    if not err:
        print(f'lessons: {len(found)} entries, {len(unfolded)} not folded into the themes yet')
    sys.exit(1 if err else 0)


if __name__ == '__main__':
    main()
