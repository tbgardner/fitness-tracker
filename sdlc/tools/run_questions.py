"""What a task waits on (sdlc/tools/run.py): the open questions in its agents' reports and review records, the artifact
versions those wait for, and blocking questions that only another component's change can answer."""
import glob, os, re, yaml
from sdlc_lib import load_scope, matches
from run_core import ART_ID, BASE, PLAN, PLAN_ID, PLAN_PATH, QID, ROOT, STATE_DIR, TASKS, report
from run_gates import ART_DIR, _artifact_file, _artifact_meta
from run_revise import _question_entries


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
    desc = re.findall(r'<!-- description -->(.*?)<!-- /description -->', text, re.S)
    body = desc[-1] if desc else text
    sec = re.search(r'^(?:#+\s*|\*\*)Open questions\b.*?$(.*?)(?=^#+\s|^\*\*[A-Z][^\n]*\*\*\s*$|\Z)', body, re.M | re.S)
    if sec:
        for line in sec.group(1).splitlines():
            m = re.match(r'\s*[-*]\s*(?:id:\s*)?\**(' + QID + r')', line)
            if m:
                ids.add(m.group(1))
    by_status = {}   # the entry's own `status:` decides, over prose lines that mention the id (latest entry counts)
    for m in re.finditer(r'id:\s*(' + QID + r')(.*?)(?=\n\s*-?\s*id:|\Z)', body, re.S):
        s = re.search(r'status:\s*(\w+)', m.group(2).split('```')[0])   # this entry only, not the hand-over below it
        if s:
            by_status[m.group(1)] = s.group(1).lower()
    # "- **Q-…**" bullets carry their status on a line of their own ("  - status: answered"), so neither the entry form
    # above nor a prose line closed them: TASK-41's answered Q-TASK-41-1 and Q-TASK-41-4 read as open.
    for qid, entry in _question_entries(body).items():
        s = re.search(r'^[ \t]*(?:-[ \t]*)?status:[ \t]*(\w+)', entry.replace('`', ''), re.M)
        if s:
            by_status.setdefault(qid, s.group(1).lower())
    for line in text.splitlines():
        if _says_closed(line):
            closed |= set(re.findall(QID, line))
    # A prose line can fail _says_closed when the question's own title has a "wait for" in it ("TC-1.5.1 didn't wait for
    # the verification): resolved by FLC-007", PLAN-001/TASK-29), so a resolved entry closes it too.
    ids |= {q for q, s in by_status.items() if s == 'open'}
    closed |= {q for q, s in by_status.items() if s in ('answered', 'resolved', 'closed')}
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
    the component in the heading above the block ("**Open question for COMP-n**"). The latest block per id counts.
    An FLC resolves it when its `resolves_questions` lists `PLAN-NNN/Q-…` and its status is `done`.
    Returns [(question id, [components], FLC id or None, FLC status or None)]."""
    t = TASKS.get(task, {})
    # A task that writes or retires cases may change only the acceptance tests (check_change.py), not the paths of the
    # components it lists: for it, every component is another one (PLAN-003/TASK-8's Q-TASK-8-2).
    writes_cases = t.get('type') == 'test' and (t.get('writes_tests') or t.get('retires_tests'))
    own = {'acceptance_tests'} if writes_cases else set(t.get('components') or [])
    scope = load_scope(ROOT)
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    latest = {}
    for f in outs:
        text = open(f, encoding='utf-8').read()
        for m in re.finditer(r'(?:\*\*Open question for (COMP-\d+)\*\*\s*\n)?```ya?ml\n(.*?)\n```', text, re.S):
            try:
                data = yaml.safe_load(m.group(2))
            except yaml.YAMLError:
                continue
            if isinstance(data, dict) and isinstance(data.get('handover'), dict):   # the hand-over's own list
                data = data['handover'].get('open_questions') or []                  # (PLAN-001/TASK-54's Q-TASK-54-2)
            for q in (data if isinstance(data, list) else [data]):
                if isinstance(q, dict) and re.match(r'Q-TASK-\d+-\d+$', str(q.get('id', ''))):
                    comps = q.get('needs_change_in') or ([m.group(1)] if m.group(1) else [])
                    latest[q['id']] = (str(q.get('status', '')).strip(), str(q.get('blocking', '')).strip().lower(),
                                       _components_elsewhere(comps, own, str(q), scope))
        for qid, entry in _question_entries(text).items():   # "- **Q-…**" bullets (PLAN-001/TASK-41)
            entry = entry.replace('`', '')   # "(`status: open`, `blocking: yes`, …)" (PLAN-003/TASK-8, TASK-12)
            n = re.search(r'needs_change_in:[ \t]*\[([^\]]*)\]', entry)
            if not n or not re.match(r'Q-TASK-\d+-\d+$', qid):
                continue
            # as its own line ("  status: open") or inline ("- Q-… (status: open, blocking: yes, …): …")
            st_ = re.search(r'(?:^[ \t]*(?:-[ \t]*)?|[(,;][ \t]*)status:[ \t]*(\w+)', entry, re.M)
            bl_ = re.search(r'(?:^[ \t]*(?:-[ \t]*)?|[(,;][ \t]*)blocking:[ \t]*(\w+)', entry, re.M)
            latest[qid] = (st_.group(1) if st_ else '', bl_.group(1).lower() if bl_ else '',
                           _components_elsewhere(re.findall(r'COMP-\d+|acceptance_tests', n.group(1)), own, entry, scope))
    flcs = {}
    for f in sorted(glob.glob(os.path.join(ART_DIR, 'FLC-*.yaml'))):
        try:
            r = yaml.safe_load(open(f, encoding='utf-8')) or {}
        except yaml.YAMLError:
            continue
        for ref in r.get('resolves_questions') or []:
            flcs.setdefault(str(ref).split('/')[-1] if str(ref).startswith(PLAN_ID + '/') else str(ref),
                            []).append((r.get('id'), r.get('status')))
    out = []
    for qid, (status, blocking, comps) in latest.items():
        # answered still blocks: the answer says what to change, and only the done record makes it (TASK-41's Q-4)
        if status not in ('open', 'answered') or blocking not in ('yes', 'true') or not comps:
            continue
        fl = flcs.get(qid) or []
        if any(s == 'done' for _, s in fl):
            continue
        fid, fst = fl[-1] if fl else (None, None)
        out.append((qid, comps, fid, fst))
    return out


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
