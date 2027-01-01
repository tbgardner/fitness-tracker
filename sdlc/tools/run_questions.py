"""What a task waits on (sdlc/tools/run.py): the open questions in its agents' reports and review records, the artifact
versions those wait for, and blocking questions that only another component's change can answer."""
import glob, os, re, yaml
from sdlc_lib import dropped_tasks, load_scope, matches
from run_core import ART_ID, BASE, PLAN, PLAN_ID, PLAN_PATH, QID, ROOT, STATE_DIR, TASKS, load_state, merged_tasks, report
from run_gates import ART_DIR, _artifact_file, _artifact_meta
import question_text
from run_revise import _task_reports


# ---------------------------------------------------------------- task: the whole task in one command






def _says_closed(line):
    """True when a line states that its question is answered or resolved (a status), not that it waits for that."""
    if re.search(r'status:\s*open', line, re.I) or \
            re.search(r'\b(until|once|when|if|after|before|waits?|wait for|needs?)\b[^.;]*\b(answered|resolved)\b', line, re.I):
        return False
    return bool(re.search(r'status:\s*(answered|resolved|closed)|\((answered|resolved)\b|'
                          r'\b(answered|resolved|closed)\s*(\.|:|\(|,|by\b|with\b|in\b|—)', line, re.I))


def _open_question_ids(text):
    """Open questions in an agent report. Agents list them in up to three forms, not always all: the hand-over's
    `open_questions: [Q-…]`, entries `- id: Q-…` with `status: open`, and an "Open questions" section of the change
    request description. A question is open unless a line says it is answered, resolved or closed. `status: open` alone
    missed questions written as "(blocking: no; …)" (PLAN-001/TASK-21), and the whole report's text matched old ones."""
    ids, closed = set(), set()
    blocks = [b for b in re.findall(r'```ya?ml\n(.*?)\n```', text, re.S) if 'handover:' in b]
    if blocks:
        m = re.search(r'^\s*open_questions:\s*\[([^\]]*)\]', blocks[-1], re.M)
        if m:
            ids |= set(re.findall(QID, m.group(1)))
        for m in re.finditer(r'^\s*open_questions:\s*(?=\[)', blocks[-1], re.M):   # entries with lists of their own
            ids |= set(re.findall(QID, question_text._balanced(blocks[-1], m.end()) or ''))
    desc = re.findall(r'<!-- description -->(.*?)<!-- /description -->', text, re.S)
    body = desc[-1] if desc else text
    sec = re.search(r'^(?:#+\s*|\*\*)Open questions\b.*?$(.*?)(?=^#+\s|^\*\*[A-Z][^\n]*\*\*\s*$|\Z)', body, re.M | re.S)
    if sec:
        for line in sec.group(1).splitlines():
            m = re.match(r'\s*[-*]\s*(?:id:\s*)?\**(' + QID + r')', line)
            if m:
                ids.add(m.group(1))
    # the question's own `status`, in whatever form it stands, over prose lines that mention the id
    by_status = {q: f['status'] for q, f in question_text.read(body).items() if f['status']}
    for line in text.splitlines():
        if _says_closed(line):
            closed |= set(re.findall(QID, line))
    # A prose line can fail _says_closed when the question's own title has a "wait for" in it ("TC-1.5.1 didn't wait for
    # the verification): resolved by FLC-007", PLAN-001/TASK-29), so a resolved entry closes it too.
    ids |= {q for q, s in by_status.items() if s == 'open'}
    closed |= {q for q, s in by_status.items() if s in ('answered', 'closed')}
    return ids - closed


def _review_findings(record_text):
    """The findings of a review record (the last YAML block with `type: review`), as dicts; [] if it can't be read."""
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', record_text or '', re.S)):
        if re.search(r'^type:\s*review\b', b, re.M):
            try:
                doc = yaml.safe_load(b) or {}
            except yaml.YAMLError:
                break
            return [f for f in (doc.get('ai_review') or {}).get('findings') or [] if isinstance(f, dict)]
    return []


def _question_text(qid, texts, width=220):
    """The question asked under `qid`, shortened to `width` characters. Tried in order, each over all texts (newest
    first): an entry `- id: Q-…` with a `question:` field (plus its `needs_change_in`); an "Open questions" entry
    "**Q-…** (blocking: …; status: …)" with the question on the next indented line; a sentence that introduces the question
    ("**Q-…: where should …?**"). Lines that hold an `--answer` or an `sdlc/run` command are skipped: an agent that suggests
    `sdlc/run fix … --answer "Q-…: a"` doesn't ask anything (PLAN-001/TASK-39 showed `a" --answer "Q-…: a` as the question).
    None if no text states it."""
    def clean(t):
        t = re.sub(r'\s+', ' ', t.replace('**', '')).strip().strip('`"\'').strip()
        t = re.sub(r'^(?:[-*]\s*)?(?:question\s*:\s*)?', '', t, flags=re.I)   # "- Question: …" in some reports
        t = t[:1].upper() + t[1:]
        return t if len(t) <= width else t[:width - 1].rstrip() + '…'

    def in_command(text, m):
        line = text[text.rfind('\n', 0, m.start()) + 1:(text.find('\n', m.end()) + 1 or len(text) + 1) - 1]
        return '--answer' in line or bool(re.match(r'\s*[`$>]*\s*sdlc/run\b', line))
    q_at = re.escape(qid) + r'(?!\d)'
    for text in texts:
        for m in re.finditer(r'id:\s*' + q_at + r'(.*?)(?=\n\s*-\s*id:|\n```|\Z)', text or '', re.S):
            q = re.search(r'^\s*question:\s*(.+)$', m.group(1), re.M)
            if q:
                n = re.search(r'^\s*needs_change_in:\s*\[([^\]]*)\]', m.group(1), re.M)
                return clean(q.group(1)) + (f' · needs a change in {n.group(1).strip()}' if n and n.group(1).strip() else '')
    for text in texts:
        for m in re.finditer(q_at + r'\**[ \t]*\([^)\n]*\b(?:status|blocking):[^)\n]*\)[ \t]*\n[ \t]+(\S.*)', text or ''):
            if not in_command(text, m):
                return clean(m.group(1))
    for text in texts:
        for m in re.finditer(q_at, text or ''):
            if in_command(text, m):
                continue
            q = re.match(r'\**[ \t]*(?:\([^)\n]*\))?[^:\n]{0,40}?:[ \t]*(\S.*)', text[m.end():m.end() + 600])
            if q:
                return clean(q.group(1))
    return None


def _waited_questions(task, record_text):
    """[(question id, [finding ids], question text or None)] for the questions a `waiting` review waits on, in the
    order of the findings. The text comes from the task's agent reports (newest first), then from the review itself."""
    order, by_q, about = [], {}, {}
    for f in _review_findings(record_text):
        w = f.get('waits_on')
        for q in ([w] if isinstance(w, str) else w or []):
            for qid in re.findall(QID, str(q)):
                if qid not in by_q:
                    order.append(qid)
                    by_q[qid] = []
                by_q[qid].append(f"{f.get('id', '?')}" + (f" ({f['severity']})" if f.get('severity') else ''))
                about.setdefault(qid, f.get('text') or f.get('about'))
    if not order:   # a record without readable findings: fall back to the ids named after `waits_on:`
        for qid in re.findall(r'waits_on:\s*\[?\s*(' + QID + ')', record_text or ''):
            if qid not in by_q:
                order.append(qid)
                by_q[qid] = []
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: -int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    texts = [open(f, encoding='utf-8').read() for f in outs + ([first] if os.path.isfile(first) else [])] + [record_text or '']
    out = []
    for q in order:
        t = _question_text(q, texts)
        if not t and about.get(q):
            t = 'finding: ' + re.sub(r'\s+', ' ', str(about[q])).strip()
            t = t if len(t) <= 220 else t[:219].rstrip() + '…'
        out.append((q, by_q[q], t))
    return out


def _waited_artifacts(record_text):
    """[(artifact id, [finding ids], suggestion or text)] for findings whose `waits_on` names an artifact (a new
    approved version of it) rather than a question, in the order of the findings."""
    order, by_a, what = [], {}, {}
    for f in _review_findings(record_text):
        w = f.get('waits_on')
        for x in ([w] if isinstance(w, str) else w or []):
            if re.search(QID, str(x)):
                continue
            for art in re.findall(ART_ID, str(x)):
                if art not in by_a:
                    order.append(art)
                    by_a[art] = []
                by_a[art].append(f"{f.get('id', '?')}" + (f" ({f['severity']})" if f.get('severity') else ''))
                what.setdefault(art, f.get('suggestion') or f.get('text') or f.get('about'))
    out = []
    for art in order:
        t = re.sub(r'\s+', ' ', str(what.get(art) or '')).strip()
        out.append((art, by_a[art], (t if len(t) <= 260 else t[:259].rstrip() + '…') or None))
    return out


def _artifact_versions():
    """{artifact id: version} of the artifacts in the Plan's folder, as they are now (what a review round saw)."""
    out = {}
    for f in sorted(glob.glob(os.path.join(os.path.dirname(PLAN_PATH), '*.md')) +
                    glob.glob(os.path.join(os.path.dirname(PLAN_PATH), '*.yaml'))):
        if f.endswith('.view.md'):
            continue
        try:
            meta, _ = _artifact_meta(f)
        except Exception:
            continue
        if isinstance(meta, dict) and meta.get('id') and meta.get('version') is not None:
            out[str(meta['id'])] = meta['version']
    return out


def _artifact_now(aid):
    """(version, status) of an artifact as it is on this checkout, or (None, None)."""
    if aid == PLAN_ID:
        return PLAN.get('version'), PLAN.get('status')
    path = _artifact_file(aid)
    if not path:
        return None, None
    meta, _ = _artifact_meta(path)
    return (meta or {}).get('version'), (meta or {}).get('status')


def _round_artifact_version(rnd, aid):
    """The version of `aid` a review round saw: recorded since rounds keep `artifact_versions`, else read from the review
    record ("ARCH-001 v14"); for the Plan, as _round_plan_version reads it."""
    if (rnd.get('artifact_versions') or {}).get(aid) is not None:
        return int(rnd['artifact_versions'][aid])
    if aid == PLAN_ID:
        return _round_plan_version(rnd)
    text = open(rnd['file'], encoding='utf-8').read() if rnd.get('file') and os.path.isfile(rnd['file']) else ''
    m = re.search(re.escape(aid) + r'\s+v(\d+)\b', text)
    return int(m.group(1)) if m else None


def _round_plan_version(rnd):
    """The Plan version a review round saw: recorded since this change, else read from the review record."""
    if rnd.get('plan_version'):
        return int(rnd['plan_version'])
    text = open(rnd['file'], encoding='utf-8').read() if rnd.get('file') and os.path.isfile(rnd['file']) else ''
    m = re.search(re.escape(PLAN_ID) + r'(?:\.yaml)?\s+(?:on main is |is )?v(?:ersion\s+)?(\d+)', text) or \
        re.search(r'version\s+(\d+)', text)
    return int(m.group(1)) if m else None


def _newer_version(art):
    """What a review waits on when it needs another version of `art`. For the Plan, names the current version, so it
    doesn't read as if that version were the one waited for ("a new approved version of PLAN-001 (now v23, approved)")."""
    if art == PLAN_ID and PLAN.get('version') is not None:
        return (f'an approved {art} version newer than v{PLAN.get("version")} '
                f'(v{PLAN.get("version")} is the current one, {PLAN.get("status")}, and doesn\'t do this yet)')
    return f'a new approved version of {art}'


def _waiting_report(task, record_path):
    """(found lines, next step, waiting for) for a review that ended `waiting`: names each question it waits on, the
    findings it blocks and the question itself, and gives the `fix` command with one --answer per question."""
    text = open(record_path, encoding='utf-8').read() if record_path and os.path.isfile(record_path) else ''
    qs = _waited_questions(task, text)
    arts = _waited_artifacts(text)
    pad = ' ' * 13
    art_lines, art_steps = [], []
    for art, fs, t in arts:
        art_lines.append(f'the review waits on {_newer_version(art)}' +
                         (f' — blocks {", ".join(fs)}' if fs else '') +
                         (f'\n{pad}    it needs: {t}' if t else ''))
        art_steps.append(f'get a new {art} version that does this approved (`sdlc/run approve {art}`) and onto {BASE}; '
                         f'then pull {BASE} and run `sdlc/run task {task}`: it sees the newer version and reviews again')
    if arts and not qs:
        found = art_lines + [f'review record: {os.path.relpath(record_path, ROOT)}']
        nxt = ('\n' + pad).join(art_steps) + f'\n{pad}No answer is needed. This round does not count toward the 3.'
        return found, nxt, ', '.join(_newer_version(a_) for a_, _, _ in arts)
    if not qs:
        return ([f'review record: {os.path.relpath(record_path or "", ROOT)}'],
                f'answer the questions the review waits on (its findings with `waits_on`): `sdlc/run task {task} '
                f'--answer "Q-…: …"` (it sends the answers, then goes on). This round does not count toward the 3.',
                'your answers')
    pad = ' ' * 13
    # a question already answered (by the human, in the agent's words) waits on the change its answer needs, not on you
    answered = {q for q, _, t in qs if t and re.search(r'(?<!not )\banswered\b', t, re.I)}
    head = f'the review waits on {len(qs)} question{"s" if len(qs) > 1 else ""}:'
    for q, fs, t in qs:
        head += (f'\n{pad}  {q}' + (f' — blocks {", ".join(fs)}' if fs else '') +
                 (' — already answered, waits on the change' if q in answered else '') +
                 f'\n{pad}    {t or "(text not found: see the review record and the agent report)"}')
    found = [head] + art_lines + [f'review record: {os.path.relpath(record_path, ROOT)}']
    ask = [q for q, _, _ in qs if q not in answered]
    steps = []
    if ask:
        steps.append('answer:\n' + pad + '  ' + f'sdlc/run task {task} ' + ' '.join(f'--answer "{q}: …"' for q in ask))
    if answered:
        steps.append('make the change ' + ', '.join(sorted(answered)) + ' needs (a fast-lane change with '
                     '`resolves_questions`, or a new artifact version), then record it with `sdlc/run task '
                     f'{task} --answer "<question>: resolved by …"`')
    steps += art_steps
    nxt = ('\n' + pad + '(one command: put every --answer in it)\n' + pad).join(steps) if len(steps) > 1 else steps[0]
    nxt += f'\n{pad}It sends the answers to the agent, then goes on: pr, review, merge. This round does not count toward the 3.'
    waiting = ', '.join(x for x in (('your answers to ' + ', '.join(ask)) if ask else '',
                                    ('the change for ' + ', '.join(sorted(answered))) if answered else '',
                                    ', '.join(_newer_version(a_) for a_, _, _ in arts)) if x)
    return found, nxt, waiting


def _agent_status(path):
    """(handover status, open question ids (sorted; empty when none), blocking question?) from an agent's last report."""
    text = open(path, encoding='utf-8').read() if path and os.path.isfile(path) else ''
    m = re.findall(r'^\s*status:\s*(done|partial|blocked|no_change)\b', text, re.M)
    return (m[-1] if m else None, sorted(_open_question_ids(text)),
            bool(re.search(r'blocking:\s*yes', text, re.I)))


def _components_elsewhere(comps, own, entry, scope):
    """The components a question needs changed that aren't the task's own. `acceptance_tests` stands for the acceptance tests,
    which no component owns: an agent names the component next to them, often its own (PLAN-003/TASK-12's Q-TASK-12-2), so a
    question whose components are all its own but that names such a test is about that test."""
    out = [c for c in comps if c not in own]
    tests = (scope or {}).get('acceptance_tests')
    if comps and not out and tests and 'acceptance_tests' not in own:
        support = (scope or {}).get('acceptance_support') or []
        if any(matches(p, [tests]) and not matches(p, support) for p in re.findall(r'[\w./-]+\.\w+', entry)):
            return ['acceptance_tests']
    return out


def _outside_blockers(task):
    """Open, blocking questions of a task whose only fix lies in another component's paths, and that no finished
    fast-lane change (FLC) resolves yet. Another agent round can't fix those: the task's agent may only touch its own
    components' paths, so sending it back just spends a run on the same refusal.
    A question names the components it needs with `needs_change_in: [COMP-n]` (_shared.md §2); older reports put
    the component in the heading above the block ("**Open question for COMP-n**"). The latest statement of each field
    counts, wherever it stands (question_text.py).
    An FLC resolves it when its `resolves_questions` lists `PLAN-NNN/Q-…` and its status is `done`.
    Returns [(question id, [components], FLC id or None, FLC status or None)]."""
    t = TASKS.get(task, {})
    # A task that writes or retires cases may change only the acceptance tests (check_change.py), not the paths of the
    # components it lists: for it, every component is another one (PLAN-003/TASK-8's Q-TASK-8-2).
    writes_cases = t.get('type') == 'test' and (t.get('writes_tests') or t.get('retires_tests'))
    own = {'acceptance_tests'} if writes_cases else set(t.get('components') or [])
    scope = load_scope(ROOT)
    latest = question_text.read_all(open(f, encoding='utf-8').read() for f in _task_reports(task))
    flcs = {}
    for f in sorted(glob.glob(os.path.join(ART_DIR, 'FLC-*.yaml'))):
        try:
            r = yaml.safe_load(open(f, encoding='utf-8')) or {}
        except yaml.YAMLError:
            continue
        for ref in r.get('resolves_questions') or []:
            flcs.setdefault(str(ref).split('/')[-1] if str(ref).startswith(PLAN_ID + '/') else str(ref),
                            []).append((r.get('id'), r.get('status')))
    from sdlc_lib import register
    for fid, e in register(ROOT).items():   # a retired record still resolves what it resolved (L-063)
        for ref in e.get('resolves_questions') or []:
            flcs.setdefault(str(ref).split('/')[-1] if str(ref).startswith(PLAN_ID + '/') else str(ref),
                            []).append((fid, e.get('status')))
    from run_flc import _flc_is_done   # it imports this module
    for r in (load_state(task) or {}).get('flcs') or []:   # done on the protected branch, before the checkout has pulled it
        if r.get('status') == 'merged' and _flc_is_done(r['id']):
            flcs.setdefault(r['question'], []).append((r['id'], 'done'))
    out = []
    kept = (load_state(task) or {}).get('answers') or {}
    for qid, q in latest.items():
        # answered still blocks: the answer says what to change, and only the done record makes it (TASK-41's Q-4). One
        # that doesn't say whether it blocks does while it is open: its agent can't make the change itself.
        status, blocking = q['status'] or 'open', q['blocking']
        if blocking is None:
            blocking = status == 'open'
        if not re.match(r'Q-TASK-\d+-\d+$', qid) or status == 'closed' or not blocking or \
                settled_elsewhere(kept.get(qid), q):
            continue
        comps = _components_elsewhere(q['needs'] or [], own, q['text'] or '', scope)
        if not comps:
            continue
        fl = flcs.get(qid) or []
        if any(s == 'done' for _, s in fl):
            continue
        fid, fst = fl[-1] if fl else (None, None)
        out.append((qid, comps, fid, fst))
    return out


def name_answers(task, answers, force=False):
    """The answers with the id of their question in front: "Q-1 and Q-2: a" becomes one answer each, "task-22-1: a" gets its
    `Q-`, and "a" alone goes to the only open question. Stops when an answer's question can't be told: an answer that reaches
    no question starts no change, and the task would only stop again (L-081)."""
    paths = _task_reports(task)
    texts = [open(f, encoding='utf-8').read() for f in paths]
    st = load_state(task) or {}
    texts += [open(r['file'], encoding='utf-8').read() for r in st.get('rounds') or []
              if r.get('file') and os.path.isfile(r['file'])]
    known = {q for t in texts for q in re.findall(QID, t)} | {r.get('question') for k in ('revisions', 'flcs')
                                                              for r in st.get(k) or []}
    open_q = sorted(_open_question_ids(open(paths[-1], encoding='utf-8').read())) if paths else []
    out, bad = [], []
    for x in answers:
        ids, said = question_text.split_answer(x)
        if not ids and len(open_q) == 1:
            ids = open_q
            print(f'"{x}" names no question: taken as the answer to {open_q[0]}, the only open one.', flush=True)
        if not ids and (not open_q or force):   # nothing is asked: the agent gets it as your message
            out.append(x)
            continue
        if not ids:
            bad.append(f'"{x}" names no question')
        elif known and set(ids) - known and not force:
            bad.append(f"{', '.join(sorted(set(ids) - known))} is in none of {task}'s reports or reviews")
        out += [x] if len(ids) == 1 and re.match(r'\s*' + re.escape(ids[0]) + r'\b', x) else [f'{q}: {said}' for q in ids]
    if bad:
        ask = open_q or ['Q-…']
        report(f"nothing: {task}: an answer whose question can't be found starts nothing, so nothing was sent.",
               found=bad + [f"open in its last report: {', '.join(open_q) or 'none'}"],
               nxt=f'sdlc/run task {task} ' + ' '.join(f'--answer "{q}: …"' for q in ask), waiting='your answers', ok=False)
    return out


TOLD_DIR = os.path.join(ROOT, '.sdlc', 'told')


def cant_take(task, to):
    """Why `to` can't get work that an answer to a question of `task` gives it, or None."""
    if to not in TASKS or to == task:
        return f'{to} is no other task of {PLAN_ID}'
    if TASKS[to].get('executor') == 'human':
        return f'{to} is a human task'
    if to in dropped_tasks(ROOT, PLAN_ID):
        return f'{to} is dropped'
    if to in merged_tasks() or 'S2' in ((load_state(to) or {}).get('steps') or []):
        return f'{to} has started already, so it would not get the answer'


def tell(task, to, qid, question, answer):
    """Keep an answer for the task it gives work to: its agent and its reviewers get it with their packet (told)."""
    path = os.path.join(TOLD_DIR, f'{PLAN_ID}-{to}.yaml')
    notes = (yaml.safe_load(open(path, encoding='utf-8')) if os.path.isfile(path) else None) or {}
    notes[qid] = {'from': task, 'question': question, 'answer': answer}
    os.makedirs(TOLD_DIR, exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        yaml.safe_dump(notes, f, sort_keys=False, allow_unicode=True)


def told(task):
    """What answers to other tasks' questions gave this task to do, as a section for its packet; '' without any."""
    path = os.path.join(TOLD_DIR, f'{PLAN_ID}-{task}.yaml')
    notes = (yaml.safe_load(open(path, encoding='utf-8')) if os.path.isfile(path) else None) or {}
    return ('## Work given to this task by answers to other tasks\n\nEach was decided while another task was built, and is part of this '
            'task now, as if its definition of done said so.\n\n' +
            '\n\n'.join(f"### {q}, asked by {n['from']}\n\n{n['question']}\n\nThe answer: **{n['answer']}**" for q, n in notes.items()) +
            '\n') if notes else ''


def settled_elsewhere(kept, q):
    """Whether an answer leaves nothing for its question to wait for, although the agent's report still names what it needs: another
    task does it, or the deciding agent saw that need and said that no other component or artifact has to change."""
    if not kept:
        return False
    declined = set(kept.get('declined') or [])
    return bool(kept.get('given_to')) or bool(declined) and q['status'] == 'answered' and \
        set((q['needs'] or []) + (q['arts'] or [])) <= declined


def note_answers(st, answers, queued, no_revise=False, declined=None):
    """Keep each answer in the state file with what it started: `queued` holds the questions a fast-lane change or a new
    artifact version was queued for. `no_revise`: the human said that none is needed. `declined`: {question: the components and
    artifacts it named, of which the deciding agent's answer needs none}."""
    kept = st.setdefault('answers', {})
    for x in answers:
        ids, said = question_text.split_answer(x)
        for q in ids:
            kept[q] = {'answer': x, 'started': q in queued, 'closes': question_text.closes(x),
                       **({'no_revise': True} if no_revise else {}),
                       **({'given_to': to} if (to := question_text.given_to(x)) else {}),
                       **({'declined': declined[q]} if (declined or {}).get(q) else {})}


def ignored_answers(task, st):
    """[(question id, the answer, the question's fields)] for answers that started no change while the agent's reports still
    say that their question blocks the task: another agent round or the same answer again can't move those."""
    kept = {q: r for q, r in (st.get('answers') or {}).items() if not r.get('started') and not r.get('closes')}
    if not kept:
        return []
    moving = {r.get('question') for k in ('revisions', 'flcs') for r in st.get(k) or [] if r.get('status') not in ('not_needed', 'dropped')}
    now = question_text.read_all(open(f, encoding='utf-8').read() for f in _task_reports(task))
    return [(q, r['answer'], now[q]) for q, r in kept.items()
            if q in now and q not in moving and now[q]['status'] != 'closed' and now[q]['blocking'] and
            not settled_elsewhere(st['answers'][q], now[q])]


def stop_on_ignored_answers(task, st, stop_fn):
    """Stop when an answer was sent but started nothing, and its question still blocks: say so, and how to start the change."""
    left = ignored_answers(task, st)
    if not left:
        return
    found = []
    for q, answer, now in left:
        found.append(f'you answered "{answer}", and the agent got it, but {q} still blocks {task} and no change was started '
                     f'for it' + (f": its report names \"{now['unread']}\", which is no component (COMP-n) or artifact this "
                                  f"command can change" if now.get('unread') else
                                  ": its report names no other component or artifact that must change"))
    q = left[0][0]
    stop_fn(f"task — {task}: your answer to {', '.join(x[0] for x in left)} started nothing; running this again won't help.",
            found=found + [f"its last report: {os.path.relpath(_task_reports(task)[-1], ROOT)}"],
            nxt=f'read what {q} still needs, then one of:\n'
                f'               a change in another component:  sdlc/run task {task} --answer "{q}: … needs_change_in: [COMP-n]"\n'
                f'               a new version of an artifact:   sdlc/run task {task} --answer "{q}: … changes_artifact: [PLAN-nnn]"\n'
                f'               the agent can do it itself:     sdlc/run fix {task} --answer "{q}: … (say what to do, and that it no '
                f'longer blocks)"')


def stop_on_outside_blockers(task, stop_fn=None, skip=()):
    """Stop before an agent round that can't help: see _outside_blockers. `skip`: questions being answered now (the
    answer queues their fast-lane change)."""
    bl = [b for b in _outside_blockers(task) if b[0] not in skip]
    if not bl:
        return
    found, nxt = [], []
    for qid, comps, fid, fst in bl:
        found.append(f"{PLAN_ID}/{qid} needs a change in {', '.join(comps)} (outside {task}'s paths)" +
                     (f"; {fid} resolves it, status {fst}" if fid else '; no fast-lane change resolves it yet'))
        nxt.append(f"finish {fid} (status `done`)" if fid else
                   f"answer it: `sdlc/run task {task} --answer \"{qid}: …\"` (the fast-lane agent then drafts the change; "
                   f"`sdlc/run flc {task}`), or write an FLC from sdlc/templates/fastlane.yaml with "
                   f"`resolves_questions: [{PLAN_ID}/{qid}]`")
    args = dict(found=found,
                nxt='; '.join(nxt) + f"; then `sdlc/run fix {task}` (or `--force` to send the agent anyway)",
                waiting='the other component\'s change', ok=False)
    done = f"nothing: {task} is blocked by an open question that only another component's change can answer."
    (stop_fn or report)(done, **args)
