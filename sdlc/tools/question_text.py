"""The open questions in an agent's report and the human's answers to them, read from free text (sdlc/tools/run.py).
_shared.md §2 names the fields of a question (`status`, `blocking`, `needs_change_in`, `changes_artifact`), but agents write
them in many forms: a YAML entry, a bullet with the fields in parentheses, in backticks, after a dash or on lines of their
own, a heading, a table row, the hand-over's `open_questions` list. Reading one form at a time made `sdlc/run` ignore the
human's answer three times (L-075, L-080, L-081), so every command reads a question's fields here, wherever they stand."""
import re, yaml

QID = r'Q-[A-Z]*-?\d+(?:-\d+)?'
ART_ID = r'\b(?:PLAN|CP|ARCH|TST|BRF|FLC)-\d{3}\b'
COMP = r'COMP-\d+|acceptance[_ ]tests'
NEEDS, ARTS = r'needs?[_ -]+(?:a[_ -]+)?changes?[_ -]+in\b', r'changes?[_ -]+artifacts?\b'
EMPTY = ' \t\n"\'*_`[]{}()-–—.,;'   # what may stand around "none", or alone in its place: "[]", "-"
FIELD = rf'(?:status|blocking|raised[_ -]by|affects|question|options?|answer|follow-?up|evidence|recommend\w*|{NEEDS}|{ARTS})'
MARKS = re.compile(r'[*`"\']')
OPEN, ANSWERED = ('open', 'reopened'), ('answered', 'decided')
CLOSED = ('resolved', 'closed', 'withdrawn', 'superseded')
STATUS = '|'.join(OPEN + ANSWERED + CLOSED)
STILL = r'(?:(?:is|now|still|stays|kept|remains|marked|as)\s+)*'

# A line that starts a question's entry: "- **Q-…**", "- id: Q-…", "- { id: Q-…", "1. Q-…", "### Q-…", "| Q-… |", "**Q-…**".
START = re.compile(r'^([ \t]*)((?:[-*+]|\d+[.)])[ \t]+(?:\[[ xX]\][ \t]*)?|#{1,6}[ \t]+|\|[ \t]*|)'
                   r'["\'{\[ \t]*[*_`]*(?:id[*_`]*[ \t]*:[*_`]*[ \t]*)?["\'*_`(]*(' + QID + r')(?![\w-])', re.M)


def entries(text):
    """[(question id, entry text, listed)] for every place in a report that starts with a question's id, in order. `listed`
    is False for a plain paragraph ("Q-… stays open, because …"), which describes the question less reliably."""
    out = []
    for m in START.finditer(text):
        ind, mark = len(m.group(1)), m.group(2).strip()
        lines = [text[m.start():(text.find('\n', m.start()) + 1 or len(text) + 1) - 1]]
        plain, blank = not mark, False
        yaml_key = plain and re.match(r'\s*id\b', lines[0])
        for line in text[m.start() + len(lines[0]):].splitlines()[1:]:
            if mark == '|':
                break
            s = line.lstrip()
            if not s:
                blank = True
                lines.append(line)
                continue
            deep = len(line) - len(s)
            field = re.match(rf'(?:[-*+][ \t]+)?[*`"]*{FIELD}[*`"]*[ \t]*:', s, re.I)
            if s.startswith(('```', '<!--')) or re.match(r'#{1,6}\s', s):
                break
            if (nxt := START.match(line)) and (deep <= ind or nxt.group(2).strip()) and nxt.group(3) != m.group(3) and \
                    (deep <= ind or mark.startswith('#') or plain):
                break
            if mark.startswith('#'):
                pass                                   # a heading's entry runs to the next heading or question
            elif yaml_key:
                if deep < ind or blank or (deep == ind and s.startswith('- ')):
                    break
            elif deep <= ind and not field and not (plain and (not blank or s[:2] in ('- ', '* '))):
                break
            blank = False
            lines.append(line)
        out.append((m.group(3), '\n'.join(lines).rstrip(), not plain or bool(yaml_key)))
    return out


def _balanced(text, start):
    """The text inside the bracket that opens at `start`, or None when it isn't closed."""
    depth = 0
    for i in range(start, len(text)):
        depth += (text[i] in '([{') - (text[i] in ')]}')
        if depth == 0:
            return text[start + 1:i]
    return None


def _ids(text, name, one):
    """(the ids after each `name` field in `text`, or None when it isn't there; a value that names none, or None)."""
    found, unread = None, None
    for m in re.finditer(rf'(?<![\w-]){name}\s*[:=]?\s*', text, re.I):
        rest = text[m.end():]
        if '\n' in m.group(0) and re.match(r'[-*+\s]*[*`"]*\w+[*`"]*[ \t]*:', rest):
            rest = ''                                  # left empty: the next line is another field
        if rest.startswith('['):
            value = _balanced(rest, 0)
            value = rest[1:].split('\n')[0] if value is None else value
        else:
            run = re.match(rf'(?:[\s,/&+(-]|\band\b|\bthe\b|{one})+', rest, re.I)
            value = run.group(0) if run and re.search(one, run.group(0), re.I) else rest.split('\n')[0]
            value = value if run or ':' in m.group(0) or '=' in m.group(0) else ''
        ids = [x.replace(' ', '_') if x.lower().startswith('acc') else x for x in re.findall(one, value, re.I)]
        stated = ':' in m.group(0) or '=' in m.group(0)
        if ids:
            found = (found or []) + [x for x in ids if x not in (found or [])]
        elif stated and (value.strip(EMPTY).lower() in ('', 'no') or re.match(r'\W*(?:none|null|n/?a)\b', value, re.I)):
            found = found or []
        elif stated and value.strip():
            unread = value.strip()[:80]
    return found, unread


def fields(entry):
    """What an entry says of its question: {'status': 'open'|'answered'|'closed', 'blocking': bool, 'needs': [component],
    'arts': [artifact id], 'unread': text}, each None when the entry doesn't say it (`unread`: a component or artifact field
    whose value names none). The first status and blocking statement count."""
    t = MARKS.sub('', entry)
    q = re.search(QID, t)
    head = t[q.end():].lstrip(' \t*_:;,.—–-') if q else t
    inside = _balanced(head, 0) if head.startswith('(') else head.replace('|', ',') if t.startswith('|') else None
    status = None
    for m in re.finditer(rf'(?<![\w-])status\s*[:=]?\s*{STILL}({STATUS})\b', t, re.I):
        status = m.group(1).lower()
        break
    if not status:   # without the word: "Q-…: answered (a).", "Q-… stays open", "Q-… (blocking, open)"
        m = re.match(rf'{STILL}({STATUS})\b(?!\s+(?:question|the|a|an)\b)', head, re.I) or \
            (inside and re.search(rf'(?:^|[,;])\s*{STILL}({STATUS})\s*(?=[,;(]|$|by\b|with\b)', inside, re.I))
        status = m.group(1).lower() if m else None
    if status not in OPEN and any(re.search(r'\bresolved by (?:[A-Z]+-\d+|#\d+)', c) and not
                                  re.search(r'\b(until|once|when|if|after|before|waits?|needs?)\b', c)
                                  for c in re.split(r'[.;\n]\s', head.split('\n')[0])):
        status = 'closed'
    blocking = None
    for m in re.finditer(r'(?<![\w-])blocking\s*[:=]?\s*(yes|no|true|false)\b', t, re.I):
        blocking = m.group(1).lower() in ('yes', 'true')
        break
    if blocking is None:
        m = re.search(r'(?:^|[(,;—–]|\b(?:is|stays|still|remains|and|open)\b)\s*(not |non-?)?blocking\s*(?=[),;.]|$|until\b)',
                      head.split('\n')[0], re.I)
        blocking = not m.group(1) if m else None
    needs, no_comp = _ids(t, NEEDS, COMP)
    arts, no_art = _ids(t, ARTS, ART_ID)
    if arts is None and inside:
        arts = re.findall(ART_ID, ' '.join(re.findall(r'(?:^|[,;])\s*changes\s+([^,;]*)', inside))) or None
    status = 'open' if status in OPEN else 'answered' if status in ANSWERED else 'closed' if status else None
    return {'status': status, 'blocking': blocking, 'needs': needs, 'arts': arts, 'unread': no_comp or no_art}


def _yaml_entries(text):
    """[(question id, entry as text)] for the mappings with a question's `id` in a report's YAML blocks, whatever the
    order of their keys; under "**Open question for COMP-n**", with that component when they name none (older reports)."""
    out = []

    def walk(x, comp):
        if isinstance(x, dict):
            if re.fullmatch(QID, str(x.get('id', ''))):
                y = {k: ('yes' if v else 'no') if isinstance(v, bool) else v for k, v in x.items() if k != 'id'}
                if comp and not y.get('needs_change_in'):
                    y['needs_change_in'] = [comp]
                out.append((x['id'], '\n'.join([f"- id: {x['id']}"] + [f'  {k}: {v}' for k, v in y.items()])))
            else:
                [walk(v, comp) for v in x.values()]
        elif isinstance(x, list):
            [walk(v, comp) for v in x]
    for m in re.finditer(r'(?:\*\*Open question for (COMP-\d+)\*\*\s*\n)?```ya?ml\n(.*?)\n[ \t]*```', text, re.S):
        try:
            walk(yaml.safe_load(m.group(2)), m.group(1))
        except (yaml.YAMLError, ValueError):
            continue
    return out


def read(text):
    """{question id: {the fields of `fields`, 'text': the fullest entry}} for one report. A field comes from the last
    listed entry that states it; what no such entry states, from the YAML blocks, from "Q-… (status: …, …)" anywhere (the
    hand-over's list), then from a paragraph that starts with the id."""
    listed, other = [], []
    for qid, entry, sure in entries(text):
        (listed if sure else other).append((qid, entry))
    inline = [(m.group(1), f'{m.group(1)} ({inside})') for m in re.finditer(rf'({QID})[*`]*[ \t]*(?=\()', text)
              if (inside := _balanced(text[:m.end() + 1500], m.end())) is not None]
    out = {}
    for group in (listed, _yaml_entries(text), inline, other):
        seen = {}
        for qid, entry in group:
            s = seen.setdefault(qid, {'text': ''})
            s.update({k: v for k, v in fields(entry).items() if v is not None})
            s['text'] = max(s['text'], entry, key=len)
        for qid, s in seen.items():
            q = out.setdefault(qid, dict.fromkeys(('status', 'blocking', 'needs', 'arts', 'unread', 'text')))
            for k, v in s.items():
                if q[k] is None:
                    q[k] = v
    return out


def read_all(texts):
    """`read` over a task's reports, oldest first: the newest statement of each field counts, because a later report often
    repeats only the question's status."""
    out = {}
    for text in texts:
        for qid, q in read(text).items():
            out.setdefault(qid, {}).update({k: v for k, v in q.items() if v is not None or k not in out[qid]})
    return out


# ---------------------------------------------------------------- the human's answers
NAMED = r'[\s*`"\'(]*(?:answers?\s+(?:to\s+|for\s+)?)?[*`"\'(]*((?:Q-)?TASK-\d+-\d+|' + QID + r')(?![\w-])[*`"\')]*'


def split_answer(answer):
    """([question ids], the answer without them) of one `--answer`: "Q-…: a", "Q-… a", "Q-1 and Q-2: a", in any case."""
    ids, rest = [], answer
    while m := re.match(NAMED, rest, re.I):
        qid = m.group(1).upper()
        ids.append(qid if qid.startswith('Q-') else 'Q-' + qid)
        rest = rest[m.end():]
        more = re.match(r'\s*(?:,|&|\+|/|\band\b)\s*(?=' + NAMED + ')', rest, re.I)
        if not more:
            break
        rest = rest[more.end():]
    return ids, re.sub(r'^\s*[:=—–-]?\s*', '', rest) if ids else answer.strip()


def closes(answer):
    """True when an answer only closes its question ("Q-…: resolved by FLC-007"): it asks for no change."""
    said = split_answer(answer)[1]
    return bool(re.match(r'(?:already\s+|now\s+|is\s+)*(?:resolved|closed|done)\b', said, re.I) or
                re.search(r'\bresolved (?:by|in|with) \S*(?:[A-Z]+-\d+|#\d+)', said))


def given_to(answer):
    """The tasks an answer gives the work to ("Q-…: the remove button. given_to: [TASK-23]")."""
    said = re.search(r'\bgiven[_ -]to\s*[:=]\s*\[?((?:[\s,`]*TASK-\d+\b)+)', answer, re.I)
    return re.findall(r'TASK-\d+', said.group(1).upper()) if said else []
