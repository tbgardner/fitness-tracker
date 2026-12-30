"""sdlc/run revise (sdlc/tools/run.py): the Architecture, Test design and Plan versions an answer needs, drafted by their
owning agents on one branch, then approved and merged with `--approve`."""
import datetime, glob, hashlib, os, re, subprocess, sys, yaml
import question_text
from run_core import (ART_ID, BASE, PLAN, PLAN_ID, PLAN_PATH, QID, REMOTE, ROOT, STATE_DIR, _await_head,
    _finish_bookkeeping, ai_gate_allowed, autonomy_for, card_version, hands_off_for, load_state, merged_tasks, need_state, need_task,
    open_tasks, platform, report, role_for, run_agent, save_state, sh, write_tmp)
from run_gates import ART_DIR, _approval_problems, _approved_text, _artifact_meta, _gate_approve


# ---------------------------------------------------------------- revise (the artifact versions an answer needs)
CHANGES_ART = 'changes_artifact'
# `revise` drafts new versions of the Plan and of the Architecture and Test design it pins, each by the agent that owns it,
# in this order and on one branch. The Plan pins their versions (build_context.py refuses a mismatch), so a new Architecture or
# Test-design version always comes with a new Plan version, and one approval approves them together (as one FLC record
# approves every version in its artifact_changes). Change proposal and Brief changes stay with their owning steps (the PM).
REVISE_ROLE = {'ARCH': ('architecture', 'architecture'), 'TST': ('test-design', 'test_design'), 'PLAN': ('planning', 'planning')}
DES_ALWAYS = ('Open questions', 'Approval checklist', 'Changelog')   # Architecture sections a revision may always touch
TST_CASE_FIXED = ('id', 'verifies', 'kind', 'given', 'when', 'then', 'examples')   # the PM's part of a case


def _task_reports(task):
    """The task's agent reports, oldest first: the first hand-over, then agent-1, agent-2, …"""
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    return ([first] if os.path.isfile(first) else []) + outs


def _question_entries(text):
    """{question id: its fullest entry} in one report, in whatever form the agent wrote it (question_text.py)."""
    return {qid: q['text'] or '' for qid, q in question_text.read(text).items()}


def _artifact_questions(task):
    """{question id: ([artifact ids], entry text)} for the task's questions whose answer changes an approved artifact:
    entries with `changes_artifact: [PLAN-nnn]` (_shared.md §2). The latest report that has the entry counts."""
    out = {}
    for f in _task_reports(task):
        for qid, q in question_text.read(open(f, encoding='utf-8').read()).items():
            body = q['text'] or ''
            if q['arts']:
                out[qid] = (sorted(set(q['arts'])), body)
            elif q['arts'] is not None:   # stated as none
                out.pop(qid, None)
            elif qid in out:
                # a later entry without the field still has the newest wording, and the options the field was for
                was = [l for l in out[qid][1].splitlines() if CHANGES_ART in l or RECOMMENDED.search(l)]
                out[qid] = (out[qid][0], '\n'.join([body] + [l for l in was if l not in body]))
    return out


# "Option B", "option (b)", "(b)"
OPTION = r'(?:\boption\s+\(?|(?<=\()(?=\w\)))([A-Za-z]|\d)\b'
RECOMMENDED = re.compile(OPTION + r'[^\n]{0,12}\(recommended|\brecommend(?:ed|ation)?\b[\s:*`]*(?:is\s+)?(?:option\s+)?\(?([A-Za-z]|\d)\b(?=\)|[.,;:*`]|\s*$)',
                         re.I | re.M)


def _options_that_change(entry):
    """The options of a question that need its `changes_artifact`, upper case: "`changes_artifact: [PLAN-001]` if the human
    picks Option B" (PLAN-003/TASK-12's Q-TASK-12-2), or the field inside that option's own bullet. Empty: every option."""
    out = set()
    for line in entry.replace('`', '').splitlines():
        c = re.search(CHANGES_ART + r':[ \t]*(?:\[[^\]]*\]|\S+)(.*)', line)
        if not c:
            continue
        cond = re.match(r'[\s,(#]*(?:only\s+)?(?:if|for|with|when|under|in)\b([^.:]*)', c.group(1), re.I)
        own = re.match(r'\s*[-*]\s*\**' + OPTION, line, re.I)
        found = re.findall(OPTION, cond.group(1), re.I) if cond else [own.group(1)] if own else []
        if cond and re.search(r'\boptions\b|\boption\s+\w\s*(?:,|/|and|or)\s*\w\b', cond.group(1), re.I):
            return set()   # several options in one phrase: not read, so the answer queues the change as before
        if not found:
            return set()
        out |= {x.upper() for x in found}
    return out


def _option_picked(answer, entry):
    """The option an answer picks, upper case ("Q-…: a", "Q-…: option B, because …", "the recommended one"), or None."""
    said = re.sub(r'^[\s*`"\'(]+', '', question_text.split_answer(answer)[1])
    choice = r'(?:option\s+\(?([A-Za-z]|\d)\b|\(?([A-Za-z]|\d)(?=\s*(?:$|[*`"\'.,;:)(—–-])))'
    m = re.match(r'(?:(?:yes|ok|okay)\b[\s,.:—–-]*)?(?:(?:i(?:\'d|\'ll)?\s+)?(?:go(?:\s+(?:with|for))?|pick|choose|take|use|prefer|do)\s+)?'
                 + choice, said, re.I)
    if m:
        return (m.group(1) or m.group(2)).upper()
    if re.match(r'(?:yes|ok|(?:take |use )?(?:the |your )?recommend\w*)\b', said, re.I):
        r = RECOMMENDED.search(entry)
        return (r.group(1) or r.group(2)).upper() if r else None
    return None


def _option_asks_for(answer, entry):
    """'artifact' or 'component' when a question names both an artifact and a component to change, and the text of the option
    picked speaks of one of them only: "Option A: PLAN-003 adds …. Option B: a fast-lane change …" (PLAN-003/TASK-10)."""
    f, pick = question_text.fields(entry), _option_picked(answer, entry)
    if not (f['arts'] and f['needs'] and pick):
        return None
    own = [m for m in re.finditer(OPTION, entry, re.I)]
    text = ' '.join(entry[m.end():(own[n + 1].start() if n + 1 < len(own) else len(entry))]
                    for n, m in enumerate(own) if m.group(1).upper() == pick)
    art, comp = any(x in text for x in f['arts']), bool(re.search(r'fast-lane|\bFLC\b', text, re.I))
    return 'artifact' if art and not comp else 'component' if comp and not art else None


def _changes_artifact(answer, entry):
    """False when the answer picks an option that needs no new artifact version, or closes the question as resolved."""
    if question_text.closes(answer):
        return False
    if _option_asks_for(answer, entry) == 'component':
        return False
    only, pick = _options_that_change(entry), _option_picked(answer, entry)
    return not (only and pick and pick not in only)


def _cancel_revisions(st, answers, why='answered with --no-revise'):
    """--no-revise, or work given to another task: the pending (not drafted yet) revisions of the answered questions aren't needed. Returns them."""
    qids = {m.group(1) for x in answers if (m := re.match(r'\s*(' + QID + r')', x))}
    out = [r for r in _revisions(st, 'pending') if r['question'] in qids]
    for r in out:
        r['status'], r['reason'] = 'not_needed', why
    return out


def _queue_revisions(st, task, answers, forced, only_named=False):
    """Record a pending revision for each answer to a question that changes an approved artifact (or every answer, when
    the human said so with --revise). An answer that picks an option without that change queues none, nor does one that gives
    the work to another task or, with `only_named`, doesn't name the artifact itself. Returns the new entries."""
    marked = _artifact_questions(task)
    revs = st.setdefault('revisions', [])
    new = []
    for x in answers:
        m = re.match(r'\s*(' + QID + r')', x)
        qid = m.group(1) if m else '?'
        if question_text.given_to(x) and not question_text.fields(x)['arts'] and not forced:
            _cancel_revisions(st, [x], 'the work is given to another task')
        arts, entry = marked.get(qid) or ([], '')
        said = question_text.fields(x)['arts']   # the answer itself may name them: "Q-…: a. changes_artifact: [PLAN-001]"
        arts = said or arts
        if arts and not said and not forced and (only_named or question_text.given_to(x) or not _changes_artifact(x, entry)):
            continue
        arts = arts or ([PLAN_ID] if forced else [])
        if not arts or any(r['question'] == qid and r['status'] in ('pending', 'open') for r in revs + new):
            continue
        new.append({'question': qid, 'answer': x, 'artifacts': arts, 'status': 'pending',
                    'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')})
    revs.extend(new)
    return new


def _revisions(st, *statuses):
    return [r for r in (st or {}).get('revisions') or [] if r.get('status') in statuses]


def _parent_ids():
    """{'ARCH': 'ARCH-001', 'TST': 'TST-001'}: the Architecture and Test design the Plan pins."""
    return {p['id'].split('-')[0]: p['id'] for p in PLAN['parents']}


def _revise_targets(arts):
    """(the artifacts `revise` drafts for answers that change `arts`, in dependency order; the ones it can't draft).
    The Plan comes along whenever its Architecture or Test design changes, because it pins their versions."""
    par = _parent_ids()
    order = [par.get('ARCH'), par.get('TST'), PLAN_ID]
    want = {x for x in arts if x in order}
    if want:
        want.add(PLAN_ID)
    return [x for x in order if x in want], sorted(set(arts) - set(order))


def _rev_label(r):
    """'ARCH-001 v16 + PLAN-001 v17' for a drafted revision; before that, the artifacts it will change."""
    if r.get('versions'):
        return ' + '.join(f'{k} v{v}' for k, v in r['versions'].items())
    if r.get('version'):
        return f"{PLAN_ID} v{r['version']}"
    ours, other = _revise_targets(r.get('artifacts') or [PLAN_ID])
    return ' + '.join(ours + other) + ' revision'


def _revision_waits(task):
    """Lines for the revisions a task waits on (drafted, waiting for the human's approval)."""
    return [f"waits for your approval of {_rev_label(r)} ({(r.get('change_request') or {}).get('url')}): "
            f"`sdlc/run revise {task} --approve`" for r in _revisions(load_state(task), 'open')]


def _plan_files():
    """(plan path relative to the repository, its view, the check_plan.py arguments after the plan file)."""
    rel = os.path.relpath(PLAN_PATH, ROOT)
    des = next(p['id'] for p in PLAN['parents'] if p['id'].startswith('ARCH-'))
    tst = next(p['id'] for p in PLAN['parents'] if p['id'].startswith('TST-'))
    tmeta = yaml.safe_load(open(os.path.join(ART_DIR, tst + '.yaml'), encoding='utf-8'))
    spec = next(p['id'] for p in tmeta['parents'] if p['id'].startswith('CP-'))
    return rel, rel[:-len('.yaml')] + '.view.md', [f'{spec}.md', f'{des}.md', f'{des}.openapi.yaml', f'{tst}.yaml']


def _art_rel(aid):
    """An artifact's path relative to the repository: ARCH-001.md, TST-001.yaml, PLAN-001.yaml."""
    ext = '.md' if aid.split('-')[0] in ('ARCH', 'CP', 'BRF') else '.yaml'
    return os.path.relpath(os.path.join(ART_DIR, aid + ext), ROOT)


def _text_meta(rel, text):
    if rel.endswith('.md'):
        m = re.match(r'---\n(.*?)\n---\n', text, re.S)
        return yaml.safe_load(m.group(1)) if m else {}
    return yaml.safe_load(text) or {}


def _md_sections(text):
    """{key: (title, text)} of a Markdown artifact: key '' for the front matter and what precedes the first section, then
    one entry per `##` heading and per numbered `###` heading, keyed '§3', '§3.2', or by title when unnumbered
    ('Changelog'). Unnumbered `###` headings (decisions D-n, sub-parts) stay in their section."""
    out, key, title, buf = {}, '', '', []
    for line in text.splitlines():
        m = re.match(r'^(#{2,3})\s+(?:<a id="[^"]*"></a>)?(.*?)\s*$', line)
        n = re.match(r'(\d+(?:\.\d+)*)\.?\s+(.*)$', m.group(2)) if m else None
        if m and (m.group(1) == '##' or n):
            out[key] = (title, '\n'.join(buf))
            key, title = (f'§{n.group(1)}', n.group(2)) if n else (m.group(2), m.group(2))
            buf = []
        buf.append(line)
    out[key] = (title, '\n'.join(buf))
    return out


def _changed_sections(old, new):
    """Keys of the Markdown sections that differ between two texts (added and removed ones too)."""
    a, b = _md_sections(old), _md_sections(new)
    return sorted(k for k in set(a) | set(b) if (a.get(k) or ('', None))[1] != (b.get(k) or ('', None))[1])


def _in_sections(key, declared):
    """True when section `key` ('§3.2') is one of `declared` (['§3.2'], ['3'], ['§3.2 Screen labels']) or inside one."""
    k = key[1:] if key.startswith('§') else None
    for d in declared:
        m = re.match(r'\s*§?\s*(\d+(?:\.\d+)*)', str(d))
        if k and m and (k == m.group(1) or k.startswith(m.group(1) + '.')):
            return True
    return False


def _section_impact(des, old_text, new_text):
    """Tasks whose `context` names an Architecture section this revision changes: [(task, entry, 'merged'|'open'|'not started')]."""
    changed = [c[1:] for c in _changed_sections(old_text, new_text) if c.startswith('§')]
    if not changed:
        return []
    merged = merged_tasks()
    opened = set(open_tasks(merged))
    out = []
    for t in PLAN['tasks']:
        for e in t.get('context') or []:
            m = re.match(re.escape(des) + r'\s+§(\d+(?:\.\d+)*)', str(e))
            if m and any(c == m.group(1) or c.startswith(m.group(1) + '.') or m.group(1).startswith(c + '.')
                         for c in changed):
                out.append((t['id'], str(e), 'merged' if t['id'] in merged else 'open' if t['id'] in opened
                            else 'not started'))
                break
    return out


def _asked(task, pending):
    """The questions and the human's answers, for a revision packet."""
    qs = _artifact_questions(task)
    asked = []
    for r in pending:
        body = (qs.get(r['question']) or ([], ''))[1]
        if not body:
            for f in reversed(_task_reports(task)):
                body = _question_entries(open(f, encoding='utf-8').read()).get(r['question']) or ''
                if body:
                    break
        asked.append(f"### {r['question']}\n\nThe question, as {task}'s agent raised it (its latest report):\n\n"
                     f"```\n{body or '(entry not found: see the change request)'}\n```\n\n"
                     f"The human's answer: **{r['answer']}**\n")
    return '\n'.join(asked)


def _revise_packet(kind, aid, task, pending, meta, new_v, branch, drafted, moved, impact):
    """The packet of one revision stage: the owning agent's card in revision mode, the question(s) and answer(s), the
    steps for its artifact, and the hand-over block that `sdlc/run revise` reads."""
    role = REVISE_ROLE[kind][0]
    rel = _art_rel(aid)
    art_rel = os.path.dirname(rel)
    qids = ', '.join(r['question'] for r in pending)
    today = datetime.date.today().isoformat()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', f'{role}.md'), encoding='utf-8').read().rstrip()
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    author = f"Claude ({role.replace('-', ' ')} agent, sdlc/run revise), for the tech lead"
    if isinstance(meta.get('approvals'), dict):   # a Test design: one approval per part
        approved = f"v{meta.get('version')} was approved on " + '; '.join(
            f"{k}: {(v or {}).get('at')} by {(v or {}).get('by')}" for k, v in meta['approvals'].items())
    else:
        approved = f"v{meta.get('version')} was approved on {meta.get('approved_at')} by {meta.get('approved_by')}"
    head = f"""# Context packet — {aid} revision from {task}'s question(s)

## Instructions

{shared}

---

{card}

## This run: revision mode

You are in a git worktree of `{BASE}` on branch `{branch}`. `{rel}` is v{meta.get('version')} ({meta.get('status')}).
The human answered the question(s) below, and the answer needs a new version of the approved artifacts. Make
**{aid} v{new_v}**: the smallest change the answer needs, following your card's "Revision from a task question" section.
""" + (f"\nThis branch already holds: {', '.join(f'{d} v{v}' for d, v, _ in drafted)} (drafted by the step before you, "
       f"not approved yet). Build on it.\n" if drafted else '') + f"\n{_asked(task, pending)}\n### Steps\n"

    if kind == 'ARCH':
        des = aid
        steps = f"""1. Read `sdlc/conventions.md` (Architecture rules) and the sections of `{rel}` the question and its follow-up name.
2. Edit `{rel}` only, plus `{art_rel}/{des}.openapi.yaml` or a data file `{art_rel}/{des}-*.yaml` when the answer
   changes them. Change only the sections the answer needs. Front matter: `version: {new_v}`, `status: draft`,
   `updated: {today}`, `approved_by: null`, `approved_at: null`; nothing else in it. Untick every item of the approval
   checklist (`- [ ]`): the tech lead confirms them again. Add one Changelog row for v{new_v} with author '{author}',
   naming {task}'s {qids} and the answer, the sections you changed, what did not change (components, decisions, API,
   data), and ending "{approved}". When the answer settles something §14 should record, add a row there, answered.
3. Checks, all must pass: `bash sdlc/ci/sdlc-validate.sh` (from the repository root).
4. Commit the files you changed in one commit titled "Revise {des} to v{new_v} (answer to {task}'s {qids})". Don't push.

**Amend, don't redesign.** If the answer needs a design decision rather than an amendment of the sections it names — a
new component, screen, flow, operation or decision (D-n), a data-model or contract change it doesn't spell out, or
anything users see that the Change proposal doesn't state — change nothing and hand over `status: needs_architecture_step` with the
reason. If it needs a Change proposal change, hand over `blocked` with an open question. If the Architecture needs no change after all,
change nothing and hand over `no_change` with the reason. The planning agent runs after you and moves the Plan to your
version: don't edit the Plan.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | needs_architecture_step | blocked
  artifact: {des}
  version: {new_v}
  sections: []            # every section you changed, e.g. ["§7"] (front matter, §14, §15 and the Changelog don't count)
  files: []               # every file you changed
  changes: []             # one line per change
  test_design: no         # yes when the Test design's strategy or levels must change with this version
  reason: null            # for no_change, needs_architecture_step or blocked
  open_questions: []
```
"""
    elif kind == 'TST':
        steps = f"""1. Read `sdlc/conventions.md` (Test design rules) and the cases and strategy the question names in `{rel}`.
2. Edit `{rel}` only, and only the strategy part: `strategy`, `nfr_approach`, a case's `level` and `manual_reason`.
   A case's {', '.join(f'`{k}`' for k in TST_CASE_FIXED)} are the PM's part: never change them. Header:
   `version: {new_v}`, `status: draft`, `updated: '{today}'`, `approvals.strategy: {{ by: null, at: null }}` written
   exactly so, `approvals.cases` unchanged; parents: {', '.join(f'{p} v{v}' for p, v in moved) or 'unchanged'}.
   Append one `changelog` entry for version {new_v} with author '{author}', naming {task}'s {qids} and the answer,
   saying the cases are unchanged, and ending "{approved}".
3. Checks, all must pass: `bash sdlc/ci/sdlc-validate.sh` (from the repository root).
4. Commit `{rel}` in one commit titled "Revise {aid} to v{new_v} (answer to {task}'s {qids})". Don't push.

If the answer needs a change to a case's given, when, then or verifies, change nothing and hand over `blocked`: that
goes back to the PM through the Change proposal. If the Test design needs no change, change nothing and hand over `no_change`.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | blocked
  artifact: {aid}
  version: {new_v}
  changes: []             # one line per change
  reason: null
  open_questions: []
```
"""
    else:
        rel, view, check_args = _plan_files()
        must_move = [f'{p} v{v}' for p, v in moved]
        moving = (f"\n**Parents:** set `parents` to {', '.join(must_move)}. That change is required, so `no_change` is not "
                  f"possible in this run: when the answer needs nothing else, change only the parents, the header and the "
                  f"changelog (\"Parent … → …. No change to tasks, scope, coverage, dependencies or numbering.\").\n"
                  if moved else '')
        imp = ''
        if impact:
            imp = ("\n**Tasks whose context names a changed Architecture section:**\n" +
                   ''.join(f'- {t} ({e}): {s}\n' for t, e, s in impact) +
                   "Update the context, description or definition of done of tasks that are not merged when the new "
                   "version changes what they must do. Don't change merged tasks: list each one that may need a follow-up "
                   "under `follow_ups` with what it may need, for the human.\n")
        steps = f"""{moving}{imp}
1. Read `sdlc/conventions.md` (Plan rules) and the tasks the question names in `{rel}`.
2. Edit `{rel}` only. Header: `version: {new_v}`, `status: draft`, `updated: '{today}'`, `approved_by: null`,
   `approved_at: null`. Append one `changelog` entry for version {new_v} in the style of the last ones, with author
   '{author}', naming {task}'s {qids} and the answer, and ending "{approved}".
3. Regenerate the view: `python3 sdlc/tools/render_plan.py {rel}` (never edit `{view}` by hand).
4. Checks, all must pass:
   - `cd {art_rel} && python3 ../../tools/check_plan.py {os.path.basename(rel)} {' '.join(check_args)}`
   - for every task you changed and each role it has (coder and reviewer; implementation-test and reviewer for test
     tasks), and for {task}: `python3 sdlc/tools/build_context.py {rel} TASK-n --role <role> --allow-draft -o /tmp/packet.md`
5. Commit `{rel}` and `{view}` in one commit titled "Revise {PLAN_ID} to v{new_v} (answer to {task}'s {qids})",
   with one body line per change. Don't push.

If the answer needs a change to the Change proposal, or behaviour the Architecture doesn't contain, change nothing and hand over
`status: blocked` with an open question. If it needs no Plan change after all (and no parent moves), change nothing and
hand over `status: no_change` with the reason.

### Hand-over
End your reply with this block:

```yaml
revision:
  status: done            # done | no_change | blocked
  plan_version: {new_v}
  changed_tasks: []       # TASK-n
  changes: []             # one line per change, e.g. "TASK-41: TC-4.1.1 leaves tests and definition_of_done"
  follow_ups: []          # merged tasks the new versions may affect, e.g. "TASK-46: dots need the outline (§7)"
  checks: []              # {{name, result}}
  reason: null            # for no_change or blocked
  open_questions: []
```
"""
    return head + steps


def _revision_handover(text):
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text or '', re.S)):
        if re.search(r'^revision:', b, re.M):
            try:
                return (yaml.safe_load(b) or {}).get('revision') or {}
            except yaml.YAMLError:
                break
    return {}


def _validators(wt):
    v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode == 0:
        return []
    tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
    return ['sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail)]


def _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, task):
    """Deterministic checks of one drafted stage in worktree `wt` (its commits are base..HEAD): only the artifact's own
    files changed, the header, the part the stage may change, the sdlc validators; for the Plan, its parents and the
    context packets of the changed tasks. Returns (problems, changed tasks)."""
    problems = []
    rel = _art_rel(aid)
    files = set(sh(['git', 'diff', '--name-only', '--no-renames', f'{base}..HEAD'], cwd=wt).stdout.split())
    if not files:
        return ['no commit with the revision'], []
    art_dir = os.path.dirname(rel)
    if kind == 'ARCH':
        allowed = {rel, f'{art_dir}/{aid}.openapi.yaml'} | {f for f in files if re.fullmatch(
            re.escape(f'{art_dir}/{aid}-') + r'[\w.-]+\.yaml', f)}
    elif kind == 'TST':
        allowed = {rel}
    else:
        allowed = {rel, rel[:-len('.yaml')] + '.view.md'}
    if files - allowed:
        problems.append(f"changes outside {aid}'s files: {', '.join(sorted(files - allowed))}")
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    text = open(os.path.join(wt, rel), encoding='utf-8').read()
    try:
        old, new = _text_meta(rel, old_text), _text_meta(rel, text)
    except yaml.YAMLError as e:
        return problems + [f'{rel} is not valid YAML: {e}'], []
    want = {'version': new_v, 'status': 'draft'}
    if kind != 'TST':
        want.update(approved_by=None, approved_at=None)
    for k, v in want.items():
        if new.get(k) != v:
            problems.append(f'{rel}: {k} is {new.get(k)!r}, expected {v!r}')
    changed = []
    if kind == 'ARCH':
        extra = sorted(k for k in set(old) | set(new) if old.get(k) != new.get(k)
                       and k not in ('version', 'status', 'updated', 'approved_by', 'approved_at'))
        if extra:
            problems.append(f"{rel}: front matter fields other than the header changed: {', '.join(extra)}")
        intro = [re.sub(r'\A---\n.*?\n---\n', '', _md_sections(x)[''][1] + '\n', flags=re.S).strip() for x in (old_text, text)]
        if intro[0] != intro[1]:   # it has no section to declare, so nobody would be told it changed (L-067)
            problems.append(f'{rel}: the text before its first section changed; a revision changes sections only')
        titles = {k: t for k, (t, _) in {**_md_sections(old_text), **_md_sections(text)}.items()}
        declared = [str(s) for s in h.get('sections') or []]
        outside = [k for k in _changed_sections(old_text, text) if k and not _in_sections(k, declared)
                   and not any(str(titles.get(k, '')).endswith(n) for n in DES_ALWAYS)]
        if outside:
            problems.append(f"{rel}: sections changed that the hand-over doesn't declare: {', '.join(outside)} "
                            f"(declared: {', '.join(declared) or 'none'}). Change only what the answer needs, and "
                            f"declare every section you changed")
        checklist = next((b for k, (t, b) in _md_sections(text).items() if t.endswith('Approval checklist')), '')
        if re.search(r'^- \[[xX]\]', checklist, re.M):
            problems.append(f'{rel}: the approval checklist still has ticked items; untick them for the tech lead')
    elif kind == 'TST':
        o = {c['id']: {k: c.get(k) for k in TST_CASE_FIXED} for c in old.get('test_cases') or []}
        n = {c['id']: {k: c.get(k) for k in TST_CASE_FIXED} for c in new.get('test_cases') or []}
        if o != n:
            diff = sorted(k for k in set(o) | set(n) if o.get(k) != n.get(k))
            problems.append(f"{rel}: the PM's part of cases changed ({', '.join(diff[:8])}): only levels and the strategy "
                            f"may change in a revision")
        if (new.get('approvals') or {}).get('cases') != (old.get('approvals') or {}).get('cases'):
            problems.append(f'{rel}: approvals.cases changed; it must stay as it was')
        if not re.search(r'^\s*strategy:\s*\{\s*by:\s*null,\s*at:\s*null\s*\}', text, re.M):
            problems.append(f'{rel}: approvals.strategy must read `strategy: {{ by: null, at: null }}`')
    if kind in ('TST', 'PLAN'):
        pins = {p['id']: p['version'] for p in new.get('parents') or []}
        for pid, v in moved:
            if pins.get(pid) != v:
                problems.append(f'{rel}: parent {pid} is v{pins.get(pid)}, expected v{v}')
    if kind == 'PLAN':
        olds = {t['id']: t for t in old.get('tasks') or []}
        changed = [t['id'] for t in new.get('tasks') or [] if olds.get(t['id']) != t]
    problems += _validators(wt)
    if kind == 'PLAN' and not problems:
        nt = {t['id']: t for t in new['tasks']}
        for tid in sorted(set(changed) | ({task} if task in nt else set()), key=lambda x: int(x[5:])):
            if nt[tid].get('executor') == 'human':
                continue
            roles = ['implementation-test', 'reviewer'] if role_for(nt[tid]) == 'implementation-test' else ['coder', 'reviewer']
            for role in roles:
                p = subprocess.run([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'build_context.py'),
                                    os.path.join(wt, rel), tid, '--role', role, '--allow-draft', '-o', os.devnull],
                                   cwd=wt, capture_output=True, text=True)
                if p.returncode != 0 or re.search(r'expects \S+ v\d+, found', p.stderr or ''):
                    problems.append(f'build_context.py {tid} --role {role}: ' +
                                    ' '.join((p.stderr or p.stdout).strip().splitlines()[-2:]))
    return problems, changed


def _revise_stage(a, kind, aid, wt, branch, pending, meta, old_text, new_v, drafted, moved, impact):
    """Run one stage: the owning agent drafts `aid` v`new_v` in `wt`, then the checks (one round to fix what they find).
    Returns ('done' | 'no_change', hand-over, report path). Stops the command when the agent can't make the revision or
    the checks still fail."""
    role, phase = REVISE_ROLE[kind]
    role_at = f'{role}@{card_version(role)}'
    rerun = f'sdlc/run revise {a.task}'
    qids = ', '.join(r['question'] for r in pending)
    packet = _revise_packet(kind, aid, a.task, pending, meta, new_v, branch, drafted, moved, impact)
    pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}-revise.md')
    os.makedirs(os.path.dirname(pfile), exist_ok=True)
    with open(pfile, 'w', encoding='utf-8') as f:
        f.write(packet)
    base = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    s = run_agent({'worktree': wt}, a.task, phase, role_at, f'revise-{kind.lower()}', packet=pfile,
                  packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step=f'Revise {aid}', rerun=rerun)
    if not s:
        report(f'revise — {a.task}: the agent adapter gave no result for {aid}.', ok=False)
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.revise-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.revise-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    print(f'\n----- {role} agent ({aid}) -----\n' + s['result'] + '\n' + '-' * 30)
    h = _revision_handover(s['result'])
    status = str(h.get('status') or '').strip()

    def give_up():
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)

    if status == 'no_change' and not (kind == 'PLAN' and moved):
        sh(['git', 'reset', '--hard', '--quiet', base], cwd=wt)
        return 'no_change', h, out
    if status == 'needs_architecture_step':
        give_up()
        report(f"revise — {a.task}: the architecture agent found that the answer to {qids} needs a design decision, not an "
               f"amendment of {aid}.",
               found=[f"reason: {h.get('reason')}", f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=f"run the architecture step yourself for {aid} (architecture agent, full mode) and approve the new version with "
                   f"`sdlc/run approve {aid}`; then `sdlc/run task {a.task}`: the revision finds the Architecture changed and "
                   f"has the planning agent move {PLAN_ID} to it",
               waiting='the architecture step', ok=False)
    if status in ('blocked', '') or status not in ('done', 'no_change'):
        give_up()
        report(f"revise — {a.task}: the {role} agent can't make the {aid} revision" +
               ('' if status else ' (no hand-over block)') + '.',
               found=[f"reason: {h.get('reason')}"] + [f'open question: {q}' for q in h.get('open_questions') or []] +
                     [f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=f"answer it (a Change proposal change goes to the PM's step first); then `{rerun}`",
               waiting='your decision', ok=False)
    if status == 'no_change':   # the Plan said no_change, but its parents must move
        problems = [f"`no_change` isn't possible: {PLAN_ID}'s parents must move to " +
                    ', '.join(f'{p} v{v}' for p, v in moved)]
    else:
        problems, _ = _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, a.task)
    if problems and s.get('session_id'):   # one round to fix what the checks found
        msg = write_tmp('The checks of your revision failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                        '\n\nFix them in new commits on the same branch (don\'t push), then end with the hand-over block again.')
        s2 = run_agent({'worktree': wt}, a.task, phase, role_at, f'revise-{kind.lower()}', resume=s['session_id'],
                       message=msg, step=f'Revise {aid} (checks)', rerun=rerun)
        os.unlink(msg)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
            h = _revision_handover(s2['result']) or h
        problems, _ = _stage_checks(kind, aid, wt, base, old_text, new_v, h, moved, a.task)
    if problems:
        report(f"revise — {a.task}: the drafted {aid} v{new_v} fails its checks; nothing was pushed.",
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'fix it in the worktree and push it yourself, or run `{rerun}` again (it starts over)',
               waiting='your decision', ok=False)
    return 'done', h, out


def cmd_revise(a):
    """Have the owning agents draft the new artifact versions that an answer to the task's question needs: Architecture,
    then Test design, then the Plan, in that order on one branch, as one change request. With --approve, hands over to
    _revise_approve (you reviewed it: approve, merge, pull).

    Before: S1 is done and an answer queued a revision (`sdlc/run fix --answer` with `changes_artifact`, or --revise).
    It refuses while a drafted revision waits for your approval, while another revision's change request is open, when
    the answer changes a Change proposal or Brief (the PM's step owns those), and when a target artifact on the protected branch
    isn't approved.
    Changes: with --dry-run, nothing (it prints the first packet). Otherwise creates branch revise/PLAN-nnn-vM and its
    worktree, runs each owning agent, pushes, opens "Revise ARCH-nnn to vN and PLAN-nnn to vM (answer to …)", marks the
    revision open in the state file and comments on the task's change request. If no agent finds anything to change, it
    removes the branch and marks the revision not needed.
    Stops: always; waits for your review and `sdlc/run revise TASK-n --approve`. The task's `merge` refuses until the
    revision is merged."""
    need_task(a.task)
    st = need_state(a.task, 'S1')
    if a.approve:
        return _revise_approve(a, st)
    plat = platform()
    waiting = _revisions(st, 'open')
    if waiting:
        r = waiting[0]
        report(f"nothing: {_rev_label(r)} is drafted and waits for your approval.",
               nxt=f"review {(r.get('change_request') or {}).get('url')}, then `sdlc/run revise {a.task} --approve`",
               waiting='your review and approval', ok=False)
    pending = _revisions(st, 'pending')
    if not pending:
        report(f"nothing: no answer of {a.task}'s waits for a revision.", ok=False)
    qids = ', '.join(r['question'] for r in pending)
    targets, other = _revise_targets(sorted({x for r in pending for x in r['artifacts']}))
    if other:
        report(f"nothing: the answer to {qids} changes {', '.join(other)}. sdlc/run drafts new Architecture, Test design and "
               f"Plan versions, not {', '.join(other)}: that is its owning step's (the Change proposal and the Brief are the PM's).",
               nxt=f"start the owning step for {', '.join(other)} and approve its new version; then `sdlc/run task "
                   f"{a.task}` drafts the rest", waiting='the other artifact', ok=False)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    texts, metas = {}, {}
    par = _parent_ids()
    for aid in dict.fromkeys(targets + [par.get('ARCH'), par.get('TST')]):
        if not aid:
            continue
        rel = _art_rel(aid)
        texts[aid] = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}']).stdout
        metas[aid] = _text_meta(rel, texts[aid])
    for aid in targets:
        if metas[aid].get('status') != 'approved':
            report(f"nothing: {aid} v{metas[aid].get('version')} on {REMOTE}/{BASE} is {metas[aid].get('status')}: approve "
                   f"or finish that version first, so this revision starts from an approved one.",
                   waiting=f'the open {aid} version', ok=False)
    other_cr = [c for c in plat.list_change_requests() if c['branch'].startswith(f'revise/{PLAN_ID}-')]
    if other_cr:
        report(f"nothing: another revision is open: {other_cr[0]['url']}. One at a time, so versions don't collide.",
               nxt='approve or close it; then run this again', waiting='the other revision', ok=False)
    new_v = {aid: int(metas[aid].get('version')) + 1 for aid in metas}
    branch = f'revise/{PLAN_ID}-v{new_v[PLAN_ID]}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    pins = {p['id']: p['version'] for p in metas[PLAN_ID].get('parents') or []}
    # a parent already ahead of the Plan's pin (an Architecture version approved by hand): the Plan must move to it too
    behind = [(p, int(metas[p]['version'])) for p in (par.get('ARCH'), par.get('TST'))
              if p and p in metas and pins.get(p) != metas[p].get('version')]
    if a.dry_run:
        first = targets[0]
        print(_revise_packet(first.split('-')[0], first, a.task, pending, metas[first], new_v[first], branch, [],
                             behind if first == PLAN_ID else [], []))
        report(f"revise — {a.task} (dry run): the packet for {first} v{new_v[first]} is above; nothing ran. The revision "
               f"drafts {' → '.join(targets)} in that order.", nxt=f'`sdlc/run revise {a.task}`', waiting='your go')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])

    drafted, follow, impact, outs = [], [], [], []
    stages = list(targets)
    i = 0
    while i < len(stages):
        aid = stages[i]
        kind = aid.split('-')[0]
        versions_so_far = {d: v for d, v, _ in drafted}
        moved = [(d, v) for d, v, _ in drafted] + [(p, v) for p, v in behind if p not in {d for d, _, _ in drafted}]
        if kind == 'PLAN' and par.get('ARCH') in {d for d, _, _ in drafted}:
            impact = _section_impact(par['ARCH'], texts[par['ARCH']],
                                     open(os.path.join(wt, _art_rel(par['ARCH'])), encoding='utf-8').read())
        if kind == 'TST':   # a Test design pins the Architecture too: always the current one (`approve` checks it)
            des = par.get('ARCH')
            moved = [(des, versions_so_far.get(des) or int(metas[des]['version']))] if des else []
        result, h, out = _revise_stage(a, kind, aid, wt, branch, pending, metas[aid], texts[aid], new_v[aid], drafted,
                                       moved if kind != 'ARCH' else [], impact if kind == 'PLAN' else [])
        outs.append(out)
        if result == 'done':
            drafted.append((aid, new_v[aid], h))
            follow += [str(x) for x in h.get('follow_ups') or []]
            tst = par.get('TST')
            if kind == 'ARCH' and str(h.get('test_design')).strip().lower() in ('yes', 'true') and tst not in stages:
                stages.insert(stages.index(PLAN_ID), tst)
        i += 1

    if not drafted:   # every owning agent found nothing to change
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        for r in pending:
            r['status'], r['reason'] = 'not_needed', 'no artifact needs a change (see the agents\' reports)'
        save_state(a.task, st)
        report(f"revise — {a.task}: the owning agents found that {' and '.join(targets)} need no change for this answer.",
               found=[f'their reports: {", ".join(os.path.relpath(o, ROOT) for o in outs)}'],
               nxt=f'`sdlc/run task {a.task}` goes on', waiting='your go')
    versions = {d: v for d, v, _ in drafted}
    label = ' + '.join(f'{d} v{v}' for d, v in versions.items())
    # --force: no change request is open on this branch (checked above), so a remote copy is a leftover of an earlier try
    sh(['git', 'push', '--quiet', '--force', '-u', REMOTE, branch], cwd=wt)
    title = f"Revise {' and '.join(f'{d} to v{v}' for d, v in versions.items())} (answer to {a.task}'s {qids})"
    task_cr = st.get('change_request') or {}
    body = write_tmp(
        f"**{label}**, drafted by the owning agents from the human's answer to {a.task}'s question(s):\n\n" +
        ''.join(f"- {r['answer']}\n" for r in pending) + '\n' +
        ''.join(f"**{d} v{v}** ({REVISE_ROLE[d.split('-')[0]][0]} agent)" +
                (f", sections {', '.join(map(str, h.get('sections') or []))}" if h.get('sections') else '') + '\n\n' +
                ''.join(f'- {c}\n' for c in h.get('changes') or ['(see the diff)']) + '\n' for d, v, h in drafted) +
        (('**Tasks whose context names a changed Architecture section**\n\n' +
          ''.join(f'- {t} ({e}): {s}\n' for t, e, s in impact) + '\n') if impact else '') +
        (('**Merged work that may need a follow-up** (for you to decide)\n\n' + ''.join(f'- {x}\n' for x in follow) + '\n')
         if follow else '') +
        f"**Checks** (run by `sdlc/run revise`): each artifact changed only its own files; headers draft at the new "
        f"versions; the Architecture changed only the sections it declares and its checklist is unticked; the Test design kept "
        f"every case's given, when and then; {PLAN_ID} pins the new versions; sdlc validators pass; context packets build.\n\n" +
        (f"{a.task}'s change request: {task_cr.get('url')}. It can't merge until this revision is approved and merged.\n\n"
         if task_cr.get('url') else '') +
        f"**Next:** review the diff, then `sdlc/run revise {a.task} --approve`: it approves {label} together (each "
        f"artifact's checklist, in that order), adds the approval to this change request and merges it. To change the "
        f"draft, push commits to `{branch}` first.\n\nOpened by `sdlc/run revise`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    for r in pending:
        r.update(status='open', versions=versions, version=versions.get(PLAN_ID), branch=branch, worktree=wt,
                 change_request={'number': cr['number'], 'url': cr['url']})
    save_state(a.task, st)
    if task_cr.get('number'):
        note = write_tmp(f"Waiting on **{label}** ({cr['url']}), drafted from the answer to {qids}. "
                         f"This change request can't merge until it is approved and merged.\n")
        plat.comment(task_cr['number'], note)
        os.unlink(note)
    report(f"revise — {a.task}: {label} drafted and opened as {cr['url']}; {a.task} waits for it.",
           found=[f'{d} v{v}: {c}' for d, v, h in drafted for c in h.get('changes') or []] +
                 [f'merged work to check: {x}' for x in follow],
           nxt=f"review {cr['url']}, then `sdlc/run revise {a.task} --approve`", waiting='your review and approval')


def _drop_approvals(wt):
    """Undo a half-done approval in worktree `wt`: the approved files, and the gate records and digest entries that came
    with them (new files, which a checkout leaves behind: the next try would count them again; L-067)."""
    sh(['git', 'checkout', '--quiet', '--', '.'], cwd=wt)
    sh(['git', 'clean', '-fdq', '--', 'sdlc/reviews', 'sdlc/autonomy'], cwd=wt)


def _revise_approve(a, st):
    opened = _revisions(st, 'open')
    if not opened:
        pend = _revisions(st, 'pending')
        report(f"nothing: no drafted revision of {a.task}'s waits for approval." +
               (' Draft it first.' if pend else ''), nxt=f'`sdlc/run revise {a.task}`' if pend else None, ok=False)
    r0 = opened[0]
    agent = getattr(a, 'agent', False)
    if agent and not autonomy_for(f'{PLAN_ID}/{a.task}'):
        report(f'nothing: --agent needs the autonomous run mode for {a.task}\'s Brief (sdlc/run.yaml → autonomy).', ok=False)
    plat = platform()
    n = r0['change_request']['number']
    cr = plat.get_change_request(n)
    same = [r for r in opened if r.get('change_request', {}).get('number') == n]
    qids = ', '.join(r['question'] for r in same)
    versions = r0.get('versions') or {PLAN_ID: r0['version']}
    label = _rev_label(r0)
    title = f"Revise {label} and approve (answer to {a.task}'s {qids}) (#{n})"
    sha = None
    if not cr['merged']:
        wt, branch = r0.get('worktree') or os.path.join(ROOT, '.sdlc', 'worktrees', r0['branch'].replace('/', '-')), r0['branch']
        sh(['git', 'fetch', '--quiet', REMOTE, BASE, branch])
        if not os.path.isdir(wt):
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        else:   # drop a half-done approval of an earlier run, take commits the human pushed to the draft
            _drop_approvals(wt)
            sh(['git', 'merge', '--ff-only', '--quiet', f'{REMOTE}/{branch}'], cwd=wt)
        head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
        if head != cr['sha']:
            report(f"nothing: the revision's worktree is at {head[:7]}, its change request at {cr['sha'][:7]}.",
                   found=[f'worktree: {os.path.relpath(wt, ROOT)}'], nxt='push or drop the local commits, then run this again',
                   ok=False)
        who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
        today = datetime.date.today().isoformat()
        done, files = [], []
        for aid in versions:   # dependency order: a parent is approved on disk before its child checks it
            rel = _art_rel(aid)
            path = os.path.join(wt, rel)
            meta, text = _artifact_meta(path)
            if meta.get('status') == 'approved':   # an earlier run approved it and then its pipeline failed
                continue
            problems = _approval_problems(meta, text, path, wt)
            if problems:
                _drop_approvals(wt)
                report(f"nothing: {aid} v{meta.get('version')} can't be approved yet.", found=problems, ok=False)
            parts = ['strategy'] if isinstance(meta.get('approvals'), dict) else None
            if agent:   # the AI gate, one artifact at a time (orchestrator card: Autonomous mode)
                if not ai_gate_allowed(aid, f'{PLAN_ID}/{a.task}'):
                    _drop_approvals(wt)
                    report(f'nothing: {aid} has a human gate (autonomy.human_gates).',
                           nxt=f'review it, then `sdlc/run revise {a.task} --approve`', ok=False)
                try:
                    new, extra, who = _gate_approve(aid, rel, wt, meta, text, today, parts, subject=f'{PLAN_ID}/{a.task}',
                                                    risk='changed planning documents'
                                                    if hands_off_for(f'{PLAN_ID}/{a.task}') else None)
                except SystemExit:
                    _drop_approvals(wt)
                    raise
                files += extra
            else:
                new = _approved_text(aid, rel, meta, text, who, today, parts)
            with open(path, 'w', encoding='utf-8') as f:
                f.write(new)
            files.append(rel)
            if aid == PLAN_ID:
                sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'render_plan.py'), path], cwd=wt)
                files.append(rel[:-len('.yaml')] + '.view.md')
            done.append(f"{aid} v{meta.get('version')}")
        if done:
            sh(['git', 'add', *files], cwd=wt)
            sh(['git', 'commit', '--quiet', '-m', f"Approve {' and '.join(done)}",
                '-m', f'Approved by {who} on {today} with sdlc/run revise --approve' + (' --agent.' if agent else '.')], cwd=wt)
            sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
            cr = _await_head(plat, n, sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())
        sha = _finish_bookkeeping(plat, cr, title, wt, f"revise — {label}",
                                  f'sdlc/run revise {a.task} --approve' + (' --agent' if agent else ''))
    for r in same:
        r.update(status='merged', merged_commit=sha)
        r.pop('worktree', None)
    save_state(a.task, st)
    sh(['git', 'branch', '-D', r0['branch']], check=False)
    pulled = f'not on {BASE}: pull it before going on'
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        pulled = 'pulled' if p.returncode == 0 else 'pull failed: ' + ((p.stderr or p.stdout).strip().splitlines() or ['?'])[0]
    report(f"revise — {label} is approved and merged to {BASE}" + (f' ({sha[:7]})' if sha else '') +
           f"; {a.task} can go on.",
           found=[f'your checkout: {pulled}'],
           nxt=f"`sdlc/run task {a.task}`: it merges {BASE} into the task branch, has the agent check the task against "
               f"{label}, then pr, review and merge", waiting='your go')
