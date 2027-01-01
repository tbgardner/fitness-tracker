"""sdlc/run flc and done (sdlc/tools/run.py): the fast-lane change an answer needs (`flc TASK-n`), the task of an approved
fast-lane record (`flc FLC-nnn`), and marking a record done once its code is merged (`done FLC-nnn`)."""
import datetime, glob, hashlib, os, re, shlex, subprocess, sys, yaml
from sdlc_lib import brief_of, load_scope, matches, sha256
from run_core import (BASE, BRANCH_RULE, BRIEF, CFG, PARALLEL, PLAN_ID, PLAN_REL, QID, REMOTE, ROOT, RUN_PY, STATE_DIR, _await_head, flc_block,
    _digest_add, _finish_bookkeeping, _flc_brief, _local_check, _reset_usage, _usage_entries, _wait_pipeline,
    autonomy_for, card_version, conflicted, failure_logs, hands_off_for, load_state, merge_base_message, need_state, need_task,
    platform, progress, report, run_agent, runner_only, save_state, sh, write_tmp)
from run_gates import ART_DIR, _approval_problems, _approved_text, _artifact_file, _artifact_meta, _gate_approve
import question_text
from run_revise import _artifact_questions, _option_asks_for, _option_picked, _options_that_change, _question_entries, _task_reports
from run_questions import _agent_status, _outside_blockers


# ---------------------------------------------------------------- done (fast-lane records)
def cmd_done(a):
    """Mark an approved fast-lane record done once its code is on the protected branch: finds the merged change request(s)
    of its task (titles "FLC-nnn/TASK-1: …", or --cr N), asks you to confirm its definition of done, writes
    `status: done` with the merge reference, and merges a "Mark … done" change request. Tasks waiting on the questions in
    its `resolves_questions` can then go on (see _outside_blockers)."""
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    task = meta.get('task') if isinstance(meta.get('task'), dict) else None
    if not task:
        report(f'nothing: {a.artifact} is not a fast-lane record (it has no `task`). Other artifacts are approved, never done.',
               ok=False)
    plat = platform()
    branch = f'done/{a.artifact}-v{meta.get("version", 1)}'
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))],
           check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'done — {a.artifact} (resumed)',
                                  f'sdlc/run done {a.artifact}')
        _reset_usage()
        report(f"done — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).",
               nxt=_done_next(meta), waiting='your next command')
    status = meta.get('status')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if status == 'done' or _flc_is_done(a.artifact, rel):   # what was asked for holds: not a failure
        report(f'nothing to do: {a.artifact} is already done.', nxt=_done_next(meta), waiting='your next command')
    if status != 'approved':
        report(f'nothing: {a.artifact} is {status}, not approved: run `sdlc/run approve {a.artifact}` first, '
               f'then merge its code.', ok=False)

    task_id = task.get('id') or f'{a.artifact}/TASK-1'
    if a.cr:
        c = plat.get_change_request(int(str(a.cr).lstrip('#')))
        if not c['merged']:
            report(f"nothing: #{c['number']} ({c['url']}) is not merged yet: merge it first.", ok=False)
        merged = [c]
    else:
        prefix = f'{task_id}:'
        merged = [c for c in plat.list_merged_change_requests() if c['title'].startswith(prefix)]
        if not merged:
            still_open = [c for c in plat.list_change_requests() if c['title'].startswith(prefix)]
            report(f'nothing: no merged change request titled "{prefix} …" for {a.artifact}.',
                   found=[f"open, not merged yet: #{c['number']} {c['url']}" for c in still_open] or
                         ['none is open either (or it was merged long ago, or titled differently)'],
                   nxt=(f"merge #{still_open[0]['number']}, then `sdlc/run done {a.artifact}` again" if still_open else
                        f'`sdlc/run done {a.artifact} --cr N` with the number of the change request that holds its code'),
                   ok=False)
        merged.sort(key=lambda c: c['number'])
    refs = ', '.join(f"#{c['number']} merged ({(c.get('merge_sha') or c['sha'])[:7]})" for c in merged)

    print(f"Marking {a.artifact} v{meta.get('version', 1)} done ({rel}): {refs}.")
    print('Its definition of done. Items that can only follow this step (closing its questions on the waiting tasks, runs\n'
          'after those tasks merge) are checked later; every other item must be true now (anything but y stops).\n')
    for item in task.get('definition_of_done') or []:
        print(f'  - {item}')
    brief = _flc_brief(meta) if getattr(a, 'agent', False) else None
    if getattr(a, 'agent', False) and not brief:
        report(f'nothing: --agent needs the autonomous run mode for the Brief of the task {a.artifact} answers.', ok=False)
    if brief:
        print('Autonomous run mode: marked done without a human confirming it; the digest lists it for you.')
    elif input(f'\nIs every item that can be checked now true, and is {a.artifact} done? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not marked done. {a.artifact} stays {status}.',
               nxt='finish what is missing (a follow-up goes in a new record), then run this again', ok=False)

    today = datetime.date.today().isoformat()
    note = f'done {today}: {refs}'
    def mark(m):   # keeps the comment and its column: "status: done   # … — approved D; done D: #N merged (sha)"
        line = m.group(0)
        if '#' not in line:
            return f'status: done               # {note}'
        head, comment = line.split('#', 1)
        comment = comment.rstrip()
        return 'status: done'.ljust(max(len(head), len('status: done '))) + '#' + comment + \
            ('; ' if '—' in comment else ' — ') + note
    new, n = re.subn(r'^status:[^\n]*$', mark, text, count=1, flags=re.M)
    if not n:
        report(f'nothing: could not find the status field in {rel}.', ok=False)

    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    target = os.path.join(wt, rel)
    if open(target, encoding='utf-8').read() != text:
        sh(['git', 'worktree', 'remove', '--force', wt])
        report(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy. Run `git pull` and try again.', ok=False)
    with open(target, 'w', encoding='utf-8') as f:
        f.write(new)
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    # The usage entries the protected branch doesn't have go with it: this change request runs the validators only, so they
    # cost no build (L-018). Fast-lane runs are logged here, not in `sdlc/run flc FLC-nnn --approve`.
    ufiles, moved = _usage_entries(wt)
    if brief:
        dig = _digest_add(wt, brief, [{'kind': 'flc_done', 'subject': a.artifact, 'link': refs,
                                       'text': 'marked done by the autonomous run; nobody confirmed its definition of done: '
                                               + '; '.join(str(d) for d in task.get('definition_of_done') or [])}])
        ufiles.append(dig)
        who = 'the autonomous run (sdlc/run done --agent)'
    sh(['git', 'add', rel, *ufiles], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Mark {a.artifact} done', '-m', f'{refs}. Confirmed by {who} on {today} with '
        f'sdlc/run done.' + (f' Usage entries: {moved}.' if moved else '')], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    qs = meta.get('resolves_questions') or []
    body = write_tmp(f"**{who}** marks **{a.artifact}** done ({today}): its code is on `{BASE}` ({refs}), and every item "
                     f"of its definition of done is confirmed.\n\n" +
                     (f"Resolves: {', '.join(f'`{q}`' for q in qs)}.\n\n" if qs else '') +
                     "Opened by `sdlc/run done`.\n")
    cr = plat.open_change_request(branch, BASE, f'Mark {a.artifact} done', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Mark {a.artifact} done (#{cr['number']})", wt, f'done — {a.artifact}',
                              f'sdlc/run done {a.artifact}')
    _reset_usage()
    report(f"done — {a.artifact} is done and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           nxt=_done_next(meta), waiting='your next command')


def _done_next(meta):
    """What to run after a fast-lane record is done: record the resolved questions on the tasks that wait on them."""
    by_task = {}
    for ref in meta.get('resolves_questions') or []:
        q = str(ref).split('/')[-1]
        m = re.match(r'Q-(TASK-\d+)-\d+$', q)
        if m:
            by_task.setdefault(m.group(1), []).append(q)
    if not by_task:
        return 'run `git pull`; then `sdlc/run status`'
    cmds = [f'sdlc/run task {t} ' + ' '.join(f'--answer "{q}: resolved by {meta.get("id")}"' for q in qs)
            for t, qs in by_task.items()]
    return 'run `git pull`; then, for the waiting task(s):\n' + '\n'.join(f'               {c}' for c in cmds)


# ---------------------------------------------------------------- flc (a fast-lane change an answer needs)
def _flcs(st, *statuses):
    return [r for r in (st or {}).get('flcs') or [] if r.get('status') in statuses]


def _queue_flcs(st, task, answers, only_named=False):
    """Record a pending fast-lane change for each answer to an open or answered blocking question with `needs_change_in`
    that no fast-lane record resolves yet (_outside_blockers), and to each answer that names the component itself
    ("Q-…: a. needs_change_in: [COMP-8]"). `only_named`: only what the answer names itself counts. An answer that names another
    task for the work queues none, and drops the change that waits to be drafted for its question. Returns the new entries."""
    blockers = {q: (comps, fid) for q, comps, fid, _ in _outside_blockers(task)}
    flcs = st.setdefault('flcs', [])
    marked = _artifact_questions(task)
    new = []
    for x in answers:
        m = re.match(r'\s*(' + QID + r')', x)
        qid = m.group(1) if m else None
        said = question_text.fields(x)['needs']
        comps, fid = blockers.get(qid) or (None, None)
        given = question_text.given_to(x)
        if given and not said:
            for r in flcs:
                if r['question'] == qid and r['status'] == 'pending':
                    r['status'], r['reason'] = 'dropped', f"given to {', '.join(given)}"
        if (given or only_named) and not said:
            continue
        if not qid or not (said or comps) or fid or question_text.closes(x):
            continue   # not such a question, a record already resolves it, or the human is closing it
        entry = (marked.get(qid) or ([], ''))[1]
        if not said and (_option_picked(x, entry) in _options_that_change(entry) or
                         _option_asks_for(x, entry) == 'artifact'):
            continue   # the option picked is a new artifact version instead (_queue_revisions)
        if any(r['question'] == qid and r['status'] in ('pending', 'open', 'merged') for r in flcs + new):
            continue
        new.append({'question': qid, 'answer': x, 'components': said or comps, 'status': 'pending',
                    'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')})
    flcs.extend(new)
    return new


def _flc_waits(task):
    """Lines for the fast-lane changes a task waits on that only the human can move (drafted, or merged but not done)."""
    out = []
    for r in _flcs(load_state(task), 'open', 'merged'):
        out.append(f"waits for your approval of {r['id']} ({(r.get('change_request') or {}).get('url')}): "
                   f"`sdlc/run flc {task} --approve`" if r['status'] == 'open' else
                   f"{r['id']} is merged; mark it done: `sdlc/run done {r['id']}`")
    return out


def _flc_status_on_disk(fid):
    p = os.path.join(ART_DIR, f'{fid}.yaml')
    try:
        return (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('status') if os.path.isfile(p) else None
    except yaml.YAMLError:
        return None


def _flc_is_done(fid, rel=None):
    """True when a fast-lane record is done in this checkout or on the protected branch, as last fetched. `sdlc/run done` marks
    it there, and the checkout only follows with a pull, which local changes can hold up (PLAN-004/TASK-13)."""
    if _flc_status_on_disk(fid) == 'done':
        return True
    rel = rel or os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    there = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}'], check=False)
    try:
        return there.returncode == 0 and (yaml.safe_load(there.stdout) or {}).get('status') == 'done'
    except yaml.YAMLError:
        return False


def _next_flc_id(plat):
    """The next free FLC number across every folder of the protected branch, this checkout (a draft written by hand may
    not be committed yet: L-026, L-067) and the register: a retired record keeps its number (L-063)."""
    from sdlc_lib import register
    names = sh(['git', 'ls-tree', '-r', '--name-only', f'{REMOTE}/{BASE}', 'sdlc/artifacts/', 'sdlc/archive/']).stdout.split()
    names += glob.glob(os.path.join(ROOT, 'sdlc', 'artifacts', '**', 'FLC-*.yaml'), recursive=True)
    nums = [int(m.group(1)) for n in names if (m := re.search(r'FLC-(\d{3})\.yaml$', n))]
    nums += [int(i[4:]) for i in register(ROOT) if re.fullmatch(r'FLC-\d{3}', i)]
    nums += [int(m.group(1)) for c in plat.list_change_requests() if (m := re.match(r'flc/FLC-(\d{3})$', c['branch']))]
    block = flc_block(BRIEF) if BRIEF else None
    if block:   # a parallel Brief numbers its own: another Brief's branch can't be seen from here (FLC-076 to 078, given twice)
        n = max([x for x in nums if x in block] or [block.start - 1]) + 1
        if n not in block:
            raise SystemExit(f'error: {BRIEF} has used its fast-lane numbers {block.start} to {block.stop - 1}: give it a wider block '
                             f'(sdlc/run.yaml → parallel_briefs)')
        return f'FLC-{n:03d}'
    taken = [b for b in map(flc_block, PARALLEL) if b]
    n = max([x for x in nums if not any(x in b for b in taken)] or [0]) + 1
    while any(n in b for b in taken):
        n += 1
    return f'FLC-{n:03d}'


def _paths_of(comp, scope):
    """The paths of a component in sdlc/scope.yaml, or of `acceptance_tests` (its tests and their support code)."""
    if comp == 'acceptance_tests':
        return [scope.get('acceptance_tests', 'tests/acceptance/src/**')]
    return ((scope.get('components') or {}).get(comp) or {}).get('paths') or []


def _unowned(path, task, scope):
    """A file that no component owns and nothing protects, named by its exact path in the record's `change`: no component
    could make that change, so the record that names it may (PLAN-003/TASK-29: contracts/openapi.yaml)."""
    owned = [p for c in (scope.get('components') or {}).values() for p in (c or {}).get('paths') or []]
    owned += [scope.get('acceptance_tests', 'tests/acceptance/src/**')] + list(scope.get('acceptance_support') or [])
    named = re.search(r'(?<![\w./-])' + re.escape(path) + r'(?![\w/-]|\.\w)', str(task.get('change') or ''))
    return bool(named) and not matches(path, owned + list(scope.get('protected') or ['sdlc/**'])) and not path.startswith('sdlc/')


def _flc_packet(task, pending, fid, branch):
    scope = load_scope(ROOT) or {}
    comps = sorted({c for r in pending for c in r['components']})
    paths = '\n'.join(f"- {c}: {', '.join(_paths_of(c, scope) or ['(not in scope.yaml)'])}" for c in comps)
    if 'acceptance_tests' in comps:
        paths += ('\n\nAn acceptance test may only be adapted to the approved artifacts: name them in `origin`. Its case (given, when, '
                  'then) stays, and so does every check on what it covered before; if that is not possible, hand over '
                  '`not_eligible`. The record\'s task has `type: test` and `components: [acceptance_tests]`. A human approves it '
                  '(two gate reviewers in the hands-off mode).')
    paths += ('\n\nA file that no component owns (a contract, a document) may change too, when the record\'s `change` names its '
              'exact path.')
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    examples = sorted(glob.glob(os.path.join(ART_DIR, 'FLC-*.yaml')))
    example = next((os.path.relpath(p, ROOT) for p in reversed(examples)
                    if (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('type') == 'maintenance'), None)
    asked = []
    for r in pending:
        body = ''
        for f in reversed(_task_reports(task)):
            body = _question_entries(open(f, encoding='utf-8').read()).get(r['question']) or ''
            if body:
                break
        said = "The human's answer" if not (r.get('text') or r.get('by_agent')) else 'The decision (hands-off mode)'
        asked.append(f"### {r['question']}\n\n" +
                     (f"sdlc/run found this (no agent raised it):\n\n```\n{r['text']}\n```\n\n" if r.get('text') else
                      f"The question, as {task}'s agent raised it (its latest report):\n\n"
                      f"```\n{body or '(entry not found: see the change request)'}\n```\n\n") +
                     f"{said}: **{r['answer']}**\n")
    decided = list(dict.fromkeys(d for r in pending for d in r.get('decisions') or []))
    if decided:   # answers to the fast-lane agent's own questions from an earlier draft (PLAN-001/TASK-55, Q-FLC-013-1)
        asked.append("### Your earlier questions, answered by the human\n\nAn earlier draft stopped with these questions "
                     "(its report is in .sdlc/tasks/). Apply the answers; don't ask them again.\n\n" +
                     ''.join(f'- **{d}**\n' for d in decided))
    sensitive = any(c == 'acceptance_tests' or ((scope.get('components') or {}).get(c) or {}).get('review') == 'human' for c in comps)
    review = 'human' if not hands_off_for(f'{PLAN_ID}/{task}') else 'two_ai' if sensitive else 'ai'   # who really approves it
    qrefs = ', '.join(f"{PLAN_ID}/{r['question']}" for r in pending)
    task_cr = ((load_state(task) or {}).get('change_request') or {}).get('url') or '(none yet)'
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', 'fastlane.md'), encoding='utf-8').read().rstrip()
    return f"""# Context packet — {fid}, a fast-lane change for {task}'s question(s)

## Instructions

{shared}

---

{card}

## This run

You are in a git worktree of `{BASE}` on branch `{branch}`. {task}'s agent can't make the change below: it lies in
paths another component owns. The human answered, and the answer is the go-ahead for a fast-lane change. Draft **{fid}**
and make its change, in this worktree.

{chr(10).join(asked)}
{task}'s change request: {task_cr}

### The component(s) the change may touch (sdlc/scope.yaml)
{paths}

### Steps
1. Read `sdlc/conventions.md` (fast-lane rules), `sdlc/templates/fastlane.yaml`{f' and, as an example, `{example}`' if example else ''}.
2. Write `{rel}`: `id: {fid}`, `version: 1`, `status: draft`, `created: {datetime.date.today().isoformat()}`,
   `drafted_by: "Claude (fast-lane agent, sdlc/run flc), for the tech lead"`, `resolves_questions: [{qrefs}]`, an
   `origin` that names the question, the answer and the evidence from the entry, every `eligibility` check, and one
   `task` with `id: {fid}/TASK-1`, `executor: agent`, `review: {review}`, the component(s) above, the exact `change` and
   a `definition_of_done` that includes closing the question(s) on {task}'s change request. `approvals.tech_lead` stays
   `{{ by: null, at: null }}`; keep `pm` only when the type needs it (small_change, or a new test case).
3. Make the change the record describes, inside the component paths above (and nowhere else), and run the checks your
   card names. This change merges before {task}'s: it must pass here, without {task}'s work, and again with it. Commit
   the record first, then the change, each with a message in the style of `git log`. Don't push.

If the answer can't be done within those paths, or any eligibility check fails, write nothing and hand over
`status: not_eligible` with the reason (the full path applies). If you need a decision first, hand over
`status: blocked` with an open question.

### Hand-over
End your reply with this block:

```yaml
fastlane:
  status: done            # done | not_eligible | blocked
  id: {fid}
  type: maintenance       # bug | small_change | maintenance
  title: ""
  changed_files: []
  checks: []              # {{name, result, output}}
  reason: null            # for not_eligible or blocked
  open_questions: []
```
"""


def _flc_handover(text):
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text or '', re.S)):
        if re.search(r'^fastlane:', b, re.M):
            try:
                return (yaml.safe_load(b) or {}).get('fastlane') or {}
            except yaml.YAMLError:
                break
    return {}


def _flc_checks(wt, fid, pending, want_status='draft'):
    """Deterministic checks of a drafted fast-lane change in worktree `wt`. Returns (problems, record or {})."""
    problems = []
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    files = set(sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split())
    if rel not in files:
        return [f'no commit adds {rel}'], {}
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    try:
        rec = yaml.safe_load(open(os.path.join(wt, rel), encoding='utf-8')) or {}
    except yaml.YAMLError as e:
        return problems + [f'{rel} is not valid YAML: {e}'], {}
    t = rec.get('task') if isinstance(rec.get('task'), dict) else {}
    want = {f"{PLAN_ID}/{r['question']}" for r in pending}
    for cond, msg in ((rec.get('id') == fid, f'id is {rec.get("id")!r}, expected {fid}'),
                      (rec.get('status') == want_status, f'status is {rec.get("status")!r}, expected {want_status}'),
                      (rec.get('type') in ('bug', 'small_change', 'maintenance'), f'type {rec.get("type")!r}'),
                      (want <= set(rec.get('resolves_questions') or []), f"resolves_questions lacks {', '.join(sorted(want))}"),
                      (all(v is True for v in (rec.get('eligibility') or {}).values()) and rec.get('eligibility'),
                       'an eligibility check is not true (the full path applies)'),
                      (t.get('id') == f'{fid}/TASK-1', f"task id is {t.get('id')!r}, expected {fid}/TASK-1"),
                      (bool(t.get('definition_of_done')), 'the task has no definition_of_done'),
                      (bool(t.get('components')), 'the task names no component')):
        if not cond:
            problems.append(f'{rel}: {msg}')
    scope = load_scope(ROOT) or {}
    allowed = [p for c in t.get('components') or [] for p in _paths_of(c, scope)]
    allowed_comps = {c for r in pending for c in r['components']}
    if set(t.get('components') or []) - allowed_comps:
        problems.append(f"the task names components the question didn't: {', '.join(sorted(set(t['components']) - allowed_comps))}")
    arts = [_artifact_file(x['artifact']) for x in rec.get('artifact_changes') or [] if isinstance(x, dict) and x.get('artifact')]
    arts = {os.path.relpath(p, ROOT) for p in arts if p}
    arts |= {f'{p[:-5]}.view.md' for p in arts if p.endswith('.yaml')}   # a Plan's view comes with it
    problems += [f'{rel}: {p}' for p in _ownership_problems(rec, files)]
    outside = sorted(f for f in files - {rel} - arts - _feature_files(rec) if not matches(f, allowed)
                     and not _unowned(f, t, scope))
    if outside:
        problems.append(f"changes outside the record's component paths: {', '.join(outside)}")
    if not files - {rel}:
        problems.append('no change besides the record')
    v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
        problems.append('sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail))
    changed = sorted(files)
    for c in CFG.get('local_checks') or []:   # the repository's local checks that don't need a Plan task
        if '{task}' in c['cmd'] or (c.get('when') and not any(matches(p, c['when']) for p in changed)):
            continue
        p = _local_check(fid, c['name'], c['cmd'].format(plan=shlex.quote(PLAN_REL)), wt)
        if p.returncode != 0:
            problems.append(f"local check failed: {c['name']}\n    " + '\n    '.join((p.stdout + p.stderr).strip().splitlines()[-8:]))
    return problems, rec


def _flc_record_packet(fid, rel, text, t, role, branch, meta=None):
    """Packet for the agent that makes an approved, hand-written fast-lane record's change."""
    scope = load_scope(ROOT) or {}
    paths = '\n'.join(f"- {c}: {', '.join(((scope.get('components') or {}).get(c) or {}).get('paths') or ['(not in scope.yaml)'])}"
                      for c in t.get('components') or []) or '- (none)'
    extra = []
    if t.get('writes_tests'):
        extra.append(f"- acceptance tests: {scope.get('acceptance_tests', 'tests/acceptance/src/**')} (the tests of "
                     f"{', '.join(t['writes_tests'])} and their support code)")
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', f'{role}.md'), encoding='utf-8').read().rstrip()
    return f"""# Context packet — {fid}/TASK-1, the task of an approved fast-lane change

## Instructions

{shared}

---

{card}

## This run

You are in a git worktree of `{BASE}` on branch `{branch}`. Your task is the `task` of the fast-lane record **{fid}**
(`{rel}`), written by hand and **approved** by the human. The record is your task definition, in place of a Plan task:
its `change` says what to do, its `definition_of_done` what must hold, its `context` what to read. Don't edit the record.

```yaml
{text.rstrip()}
```

### The paths you may change
{paths}
{chr(10).join(extra)}

{_flc_artifact_steps(fid, meta)}### Steps
1. Read the record's `context` and the files its `change` names.
2. Make the change, inside those paths only. Run what you can locally (your card's step 7); a pipeline or release change
   follows "Pipeline and release changes are proven in the pipeline" (conventions: Task execution).
3. Commit with messages starting `{fid}/TASK-1:`. Don't push: `sdlc/run` pushes and opens the change request
   "{fid}/TASK-1: {t.get('title')}".
4. End with your hand-over block (`_shared.md`), with every definition-of-done item and its evidence, or why it can only be
   checked after merge (a post-deployment run, a release tag).
"""


def _flc_artifact_steps(fid, meta):
    """Packet section for the artifact versions and feature-folder files a fast-lane record lists (Fast lane rules 3
    and 7), or ''."""
    fchanges = [x for x in (meta or {}).get('feature_changes') or [] if isinstance(x, dict)]
    out = ''
    if fchanges:
        rows = ''.join(f"- `{x.get('file')}`: {x.get('change')}\n" for x in fchanges)
        out = (f"### The feature-folder files this record changes (Fast lane rule 7)\n{rows}\n"
               f"The feature folders own these items (L-063): change them there, exactly as described and nothing more, "
               f"and add a row to spec.md's Change log naming {fid}. An item keeps its ID; a changed case keeps its id. "
               f"`python3 sdlc/tools/build_feature.py sdlc/features/<name>` brings `untested` up to date, then "
               f"`python3 sdlc/tools/check_feature.py` must pass. Commit them before the code.\n\n")
    changes = [x for x in (meta or {}).get('artifact_changes') or [] if isinstance(x, dict)]
    if not changes:
        return out
    who = (((meta or {}).get('approvals') or {}).get('tech_lead') or {}).get('by') or 'the tech lead'
    rows = ''.join(f"- `{x['artifact']}` v{x.get('from_version')} → v{x.get('to_version')}: {x.get('change')}\n" for x in changes)
    return out + (f"### The artifact versions this record approves (Fast lane rule 3)\n{rows}\n"
            f"Write each one in this change, exactly as described and nothing more: `version` → the new number, the parents "
            f"that move with it, a Changelog row naming {fid}, `status: approved`, `approved_by: \"{who}, through {fid}\"`, "
            f"`approved_at: {datetime.date.today().isoformat()}`. A Plan's view is regenerated with "
            f"`python3 sdlc/tools/render_plan.py <plan>`, never edited. Commit them before the code.\n\n")


def _owned_by_features(aid):
    """The Change proposal that owns `aid` when the feature folders own it (L-063): the Change proposal itself, or its
    Architecture, Test design, UX design or Plan, once it is consolidated. None otherwise."""
    from sdlc_lib import artifact_meta, owned_cps
    owned = owned_cps(ROOT)
    seen, cur = set(), str(aid)
    while cur and cur not in seen:
        seen.add(cur)
        if cur.startswith('CP-'):
            return cur if cur in owned else None
        try:
            meta = artifact_meta(ROOT, cur)
        except LookupError:
            return None
        nxt = [str(p.get('id')) for p in meta.get('parents') or [] if isinstance(p, dict)]
        cur = next((x for x in nxt if x.startswith('CP-')), None) or next((x for x in nxt if x.startswith('ARCH-')), None)
    return None


def _feature_files(meta):
    """The feature-folder files a record's `feature_changes` lists (Fast lane rule 7, L-063)."""
    return {str(x.get('file')).lstrip('./') for x in (meta or {}).get('feature_changes') or []
            if isinstance(x, dict) and str(x.get('file') or '').startswith('sdlc/features/')}


def _ownership_problems(meta, files):
    """Fast lane rule 7: an item the feature folders own changes there (`feature_changes`), not in its consolidated
    artifacts; every file `feature_changes` lists is in the change, and nothing else under sdlc/features/ is."""
    problems = []
    for x in (meta or {}).get('artifact_changes') or []:
        aid = x.get('artifact') if isinstance(x, dict) else x
        cp = _owned_by_features(aid) if aid else None
        if cp:
            problems.append(f'artifact_changes: {aid} belongs to {cp}, which the feature folders own: list the files to '
                            f'change under `feature_changes` instead (Fast lane rule 7, L-063)')
    for x in (meta or {}).get('feature_changes') or []:
        f = str((x or {}).get('file') or '') if isinstance(x, dict) else str(x)
        if not f.startswith('sdlc/features/'):
            problems.append(f'feature_changes: {f!r} is not a file under sdlc/features/')
    listed = _feature_files(meta)
    problems += [f'{f}: feature_changes lists it, but the change doesn\'t touch it' for f in sorted(listed - files)]
    problems += [f'{f}: a feature folder file feature_changes doesn\'t list' for f in sorted(files)
                 if f.startswith('sdlc/features/') and f not in listed]
    return problems


def _flc_record_checks(wt, rel, t, meta=None):
    """Deterministic checks of an agent's change for a hand-written fast-lane record. Returns problems."""
    problems = []
    files = set(sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split())
    if not files:
        return ['no commits']
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        problems.append('uncommitted changes left in the worktree')
    if rel in files and _read(os.path.join(wt, rel)) != _read(os.path.join(ROOT, rel)):
        problems.append(f'{rel} changed: the approved record is not the agent\'s to edit')
    if rel.startswith('sdlc/archive/'):
        problems.append(f'{rel}: a fast-lane record lives in sdlc/artifacts/ (L-059)')
    problems += _ownership_problems(meta, files)
    scope = load_scope(ROOT) or {}
    allowed = [p for c in t.get('components') or [] for p in ((scope.get('components') or {}).get(c) or {}).get('paths') or []]
    if t.get('writes_tests'):
        allowed += [scope.get('acceptance_tests', 'tests/acceptance/src/**')] + list(scope.get('acceptance_support') or [])
    arts = set()   # Fast lane rule 3: the artifact versions the record lists come with its change (FLC-017: CP, ARCH, TST, PLAN)
    for x in (meta or {}).get('artifact_changes') or []:
        ap = _artifact_file(str(x.get('artifact'))) if isinstance(x, dict) else None
        if not ap:
            problems.append(f"artifact_changes: {x.get('artifact') if isinstance(x, dict) else x} not found"); continue
        arel = os.path.relpath(ap, ROOT)
        arts.add(arel)
        if arel.endswith('.yaml') and os.path.isfile(os.path.join(wt, arel[:-5] + '.view.md')):
            arts.add(arel[:-5] + '.view.md')
        if arel not in files:
            problems.append(f"{arel}: artifact_changes lists v{x.get('to_version')}, but the change doesn't touch it"); continue
        am, _ = _artifact_meta(os.path.join(wt, arel))
        if am.get('version') != x.get('to_version') or am.get('status') != 'approved':
            problems.append(f"{arel}: expected version {x.get('to_version')}, status approved (through {(meta or {}).get('id')}); "
                            f"found version {am.get('version')}, status {am.get('status')}")
    outside = sorted(f for f in files - {rel} - arts - _feature_files(meta) if not matches(f, allowed)
                     and not _unowned(f, t, scope))
    if outside:
        problems.append(f"changes outside the record's paths: {', '.join(outside)}")
    v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::group')][-8:]
        problems.append('sdlc validators fail:\n' + '\n'.join('    ' + l for l in tail))
    for c in CFG.get('local_checks') or []:   # the repository's local checks that don't need a Plan task
        if '{task}' in c['cmd'] or (c.get('when') and not any(matches(p, c['when']) for p in files)):
            continue
        p = _local_check(str(t.get('id') or os.path.basename(rel)).split('/')[0], c['name'], c['cmd'].format(plan=shlex.quote(PLAN_REL)), wt)
        if p.returncode != 0:
            problems.append(f"local check failed: {c['name']}\n    " + '\n    '.join((p.stdout + p.stderr).strip().splitlines()[-8:]))
    return problems


def _read(path):
    return open(path, encoding='utf-8').read() if os.path.isfile(path) else None


def _flc_approve_here(fid, path, rel, meta, text, a):
    """The human gate of a draft fast-lane record, inside `sdlc/run flc` (L-026): the checks of `sdlc/run approve`, then
    the approval asked for and written into the local file. The record reaches the protected branch with the change, as
    the first commit of its change request, so record and change are one change request and one pipeline."""
    problems = _approval_problems(meta, text, path, ROOT)
    if problems:
        report(f"nothing: {fid} v{meta.get('version')} can't be approved yet.", found=problems, ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    parts = ([k for k, v in meta['approvals'].items() if not (v or {}).get('by')]
             if isinstance(meta.get('approvals'), dict) else None)
    new = _approved_text(fid, rel, meta, text, who, datetime.date.today().isoformat(), parts)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(new)
    print(f'{fid} v{meta.get("version")} approved by {who}; it goes to {BASE} with its change, in one change request.',
          flush=True)
    return _artifact_meta(path)


def _flc_record_into_branch(wt, rel, path, meta):
    """Commit the approved record as the branch's first commit when the protected branch doesn't have this version
    (a draft approved by `sdlc/run flc`, L-026). A record approved on the protected branch adds nothing."""
    mine = _read(path)
    committed = sh(['git', 'show', f'HEAD:{rel}'], cwd=wt, check=False)   # what the branch has, not what a failed try left
    if mine is None or (committed.returncode == 0 and committed.stdout == mine):
        return
    os.makedirs(os.path.dirname(os.path.join(wt, rel)), exist_ok=True)
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(mine)
    who = ', '.join(sorted({str((v or {}).get('by')) for v in (meta.get('approvals') or {}).values() if (v or {}).get('by')}))
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f"{meta.get('id')} v{meta.get('version')}: {meta.get('title')}",
        '-m', f'Approved by {who or meta.get("approved_by")} with sdlc/run flc; the change follows in this change request.'],
       cwd=wt)


def _flc_local_record_done(path, rel):
    """After the merge: a local copy of the record that the protected branch now has (untracked, or with the approval
    written in) makes way, so `git pull` brings the merged one instead of refusing to overwrite it."""
    if not os.path.isfile(path):
        return
    if sh(['git', 'ls-files', '--error-unmatch', rel], check=False).returncode != 0:
        os.remove(path)
    elif sh(['git', 'diff', '--quiet', '--', rel], check=False).returncode != 0:
        sh(['git', 'checkout', '--', rel])


def cmd_flc_record(a):
    """The task of an approved fast-lane record written by hand (not drafted by `sdlc/run flc TASK-n`). Before this,
    such tasks had no command: FLC-015…FLC-017 were run outside sdlc/run, and FLC-018/019 waited (L-014).
    A draft record (on disk only, or on the protected branch) is approved here first: the checks of `sdlc/run approve`,
    then your approval, and the record goes with the change as the first commit of one change request (L-026).
    First call: the coding or test agent (by the task's type) makes the change on branch flc/FLC-nnn, sdlc/run checks it,
    pushes it and opens "FLC-nnn/TASK-1: …", and waits for the pipeline. When the checks fail nothing is pushed, and your
    --message goes to the same agent in the kept worktree (L-067). Later calls: a failed pipeline, or your --message
    (your review), goes to the same agent, then push and pipeline again. --approve: you reviewed it; it merges."""
    fid = a.task
    path = _artifact_file(fid)
    if not path:
        report(f'nothing: no record {fid} in {os.path.relpath(ART_DIR, ROOT)}.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    t = meta.get('task') if isinstance(meta.get('task'), dict) else None
    if not t:
        report(f'nothing: {fid} has no task.', ok=False)
    if meta.get('status') == 'done':
        report(f'nothing: {fid} is done.', ok=False)
    if t.get('executor') == 'human':
        report(f'nothing: {fid}/TASK-1 is a human task: do it, then `sdlc/run done {fid}`.', ok=False)
    plat = platform()
    title = f"{fid}/TASK-1: {t.get('title') or meta.get('title')}"
    if any(c['title'].startswith(f'{fid}/TASK-1:') for c in plat.list_merged_change_requests()):
        report(f'nothing: {title} is merged.',
               nxt=f'once the runs its definition of done names have passed: `sdlc/run done {fid}`', ok=False)
    branch = f'flc/{fid}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    stp = os.path.join(STATE_DIR, f'{fid}.yaml')
    os.makedirs(STATE_DIR, exist_ok=True)
    st = (yaml.safe_load(open(stp, encoding='utf-8')) if os.path.isfile(stp) else None) or {}
    st.update(worktree=wt, branch=branch)

    def save():
        os.makedirs(STATE_DIR, exist_ok=True)
        with open(stp, 'w', encoding='utf-8') as f:
            yaml.safe_dump(st, f, sort_keys=False, allow_unicode=True)
    role = 'implementation-test' if t.get('type') == 'test' else 'coder'
    role_at = f'{role}@{card_version(role)}'
    rerun = f'sdlc/run flc {fid}'
    try:   # every agent run must be logged (Usage rule 2): find the ledger before the agent runs, not after (L-016)
        brief_of(ROOT, fid)
    except LookupError as e:
        report(f'nothing: the usage of {fid} can\'t be attributed to a Brief, so its agent runs would not be logged.',
               found=[str(e)], nxt=f'fix {rel} (`affects`) in a new version, or the attribution rule', ok=False)
    cr = plat.find_change_request(branch)
    if meta.get('status') != 'approved':   # one change request for record and change (L-026): approve the draft here
        if cr or meta.get('status') not in ('draft', 'in_review') or a.approve:
            report(f"nothing: {fid} is {meta.get('status')}" + (f" and has a change request ({cr['url']})" if cr else '') +
                   '; its task starts once it is approved.', nxt=f'`{rerun}` approves a draft and runs the task', ok=False)
        if a.dry_run:
            report(f'flc — {fid} (dry run): {fid} is {meta.get("status")}; `{rerun}` would ask you to approve it first.')
        meta, text = _flc_approve_here(fid, path, rel, meta, text, a)
        t = meta['task']

    if a.approve:
        if not cr:
            report(f'nothing: {fid} has no open change request.', nxt=f'`{rerun}`', ok=False)
        passed, checks = _wait_pipeline(plat, cr['number'], fid)
        if not passed:
            report(f"nothing: the pipeline of {cr['url']} doesn't pass.",
                   nxt=(f'`{rerun}` re-runs the cancelled jobs (a runner problem, nothing for the agent)'
                        if runner_only(checks) else f'`{rerun}` has the agent merge {BASE}: they conflict' if conflicted(checks)
                        else f'`{rerun}` sends the failure to the agent'),
                   ok=False)
        if input(f"You reviewed {cr['url']} ({title}). Merge it? [y/N] ").strip().lower() != 'y':
            report('nothing: not merged.', ok=False)
        who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
        if a.minutes:
            sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject', fid,
                '--phase', 'fastlane', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
        # The usage entries are not added here: a commit of usage only would run the whole pipeline again (7–22 min per
        # record, L-018). They stay in the local ledgers and reach the protected branch with `sdlc/run done FLC-nnn`, whose
        # records-only change request runs the validators only (Usage rule 6; L-017 put them here before).
        sha = plat.merge_change_request(cr['number'], f"{title} (#{cr['number']})", cr['sha'])
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        _flc_local_record_done(path, rel)
        st['merged'] = {'change_request': cr['url'], 'commit': sha, 'by': who}
        save()
        dod = [d for d in t.get('definition_of_done') or []]
        report(f"flc — {title} merged ({sha[:7]}, {cr['url']}).",
               found=[f'definition of done: {d}' for d in dod],
               nxt=f"`git pull`; once every item above holds (the post-deployment run of {sha[:7]}, a release tag, …): "
                   f"`sdlc/run done {fid}`", waiting='those runs')

    kept = not cr and st.get('agent_session') and os.path.isdir(wt)   # its change failed the checks: nothing was pushed
    if a.message and not cr and not kept:
        report(f'nothing: {fid} has no change yet for your message to go to.', nxt=f'`{rerun}`', ok=False)
    fix = cr or (kept and a.message)   # else a fresh start; without a message, a change that failed the checks starts over
    if cr and not a.message:   # no message: a failed pipeline goes to the agent; otherwise it waits for the human
        passed, checks = _wait_pipeline(plat, cr['number'], fid)
        if passed:
            report(f"flc — {fid}: {cr['url']} passes its pipeline and waits for your review.",
                   nxt=f'`{rerun} --approve [--minutes M]`, or changes: `{rerun} --message <file>`',
                   waiting='your review')
        if runner_only(checks):   # cancelled or timed-out jobs only: re-run them once, spend no agent run (L-019)
            if not plat.rerun_failed_jobs(cr['number']):
                report(f"nothing: {cr['url']} has no failed or cancelled job to re-run.", nxt=f'`{rerun}` again', ok=False)
            progress(f"Re-running the cancelled jobs of {cr['url']} (a runner problem) — waiting for the pipeline…")
            import time; time.sleep(20)   # let GitHub queue the new attempts before polling
            passed, checks = _wait_pipeline(plat, cr['number'], fid)
            again = runner_only(checks)
            report(f"flc — {fid}: re-ran the cancelled jobs of {cr['url']}; pipeline {'PASSED' if passed else 'FAILED again'}:\n" +
                   '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
                   found=(['cancelled again: look at the runner (a timeout, a newer push, a concurrency group) before '
                           'sending anything to the agent'] if not passed and again else []),
                   nxt=(f'review {cr["url"]}, then `{rerun} --approve [--minutes M]` (or `{rerun} --message <file>` for changes)'
                        if passed else f'`{rerun}` re-runs them once more' if again
                        else f'`{rerun}` sends the failure to the agent'),
                   waiting='your review' if passed else 'your decision', ok=passed)
        if conflicted(checks):
            sh(['git', 'fetch', '--quiet', REMOTE, BASE])
            message = (merge_base_message('Your change request') + " Commit on the same branch; don't push. Reply with the new "
                       "commit(s) and how you resolved each conflict." + BRANCH_RULE)
        else:
            logs = failure_logs(plat, cr['number'])
            message = (f"The pipeline failed on the change request: "
                       f"{', '.join(n for n, r, _ in checks if r not in ('success', 'skipped', 'neutral'))}.\n\n```\n{logs}\n```\n\n"
                       f"Fix it within the record's paths, in new commits on the same branch; don't push. Reply with the new "
                       f"commit(s) and what you changed." + BRANCH_RULE)
    elif fix:
        message = open(a.message, encoding='utf-8').read() + '\n\nMake the changes in new commits on the same branch; ' \
            "don't push. Reply with the new commit(s) and what you changed." + BRANCH_RULE
    packet = _flc_record_packet(fid, rel, text, t, role, branch, meta) if not fix else None
    if a.dry_run:
        print(packet or message)
        report(f'flc — {fid} (dry run): the {"packet" if packet else "message"} is above; nothing ran.', ok=True)

    if not fix:
        st.pop('agent_session', None)   # the new agent's session, not the one whose change is dropped here
        sh(['git', 'fetch', '--quiet', REMOTE, BASE])
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])
        _flc_record_into_branch(wt, rel, path, meta)
        pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{fid}-{role}.md')
        os.makedirs(os.path.dirname(pfile), exist_ok=True)
        with open(pfile, 'w', encoding='utf-8') as f:
            f.write(packet)
        s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', packet=pfile,
                      packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step=f'{fid}/TASK-1', rerun=rerun,
                      subject=fid)
    else:
        if not os.path.isdir(wt):
            sh(['git', 'fetch', '--quiet', REMOTE, branch])
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        mfile = write_tmp(message)
        if st.get('agent_session'):
            s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', resume=st['agent_session'], message=mfile,
                          step=f'{fid}/TASK-1 (fix)', rerun=rerun, subject=fid)
        else:
            pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{fid}-{role}.md')
            s = run_agent(st, fid, 'fastlane', role_at, 'flc-task', packet=pfile,
                          packet_hash=sha256(pfile), extra=mfile, step=f'{fid}/TASK-1 (fix)', rerun=rerun, subject=fid)
        os.unlink(mfile)
    if not s:
        report(f'flc — {fid}: the agent adapter gave no result.', ok=False)
    st['agent_session'] = st.get('agent_session') or s.get('session_id')
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{fid}.agent-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{fid}.agent-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    save()
    print('\n----- agent -----\n' + s['result'] + '\n-----------------')
    problems = _flc_record_checks(wt, rel, t, meta)
    if problems and st.get('agent_session'):   # one round to fix what the checks found
        mfile = write_tmp('The checks of your change failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                          '\n\nFix them in new commits on the same branch (don\'t push), then hand over again.')
        s2 = run_agent(st, fid, 'fastlane', role_at, 'flc-task', resume=st['agent_session'], message=mfile,
                       step=f'{fid}/TASK-1 (checks)', rerun=rerun, subject=fid)
        os.unlink(mfile)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
        problems = _flc_record_checks(wt, rel, t, meta)
    if problems:
        report(f'flc — {fid}: the change fails its checks; nothing was pushed.',
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'`{rerun} --message <file>` with what to fix (or that you fixed it, committed in the worktree); '
                   f'`{rerun}` without a message starts over',
               waiting='your decision', ok=False)
    _, open_q, _ = _agent_status(out)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    if not cr:
        change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
        body = write_tmp(f"**{fid}** ({meta.get('type')}, approved): {meta.get('title')}\n\n**Change** "
                         f"({', '.join(t.get('components') or [])}): {change_txt}\n\n**Definition of done**\n\n" +
                         ''.join(f'- [ ] {d}\n' for d in t.get('definition_of_done') or []) +
                         f"\nMade by the {role} agent with `sdlc/run flc {fid}`; its report is in .sdlc/tasks/. Review: "
                         f"human. **Next:** review the diff, then `sdlc/run flc {fid} --approve`.\n")
        cr = plat.open_change_request(branch, BASE, title, body)
        os.unlink(body)
    st['change_request'] = {'number': cr['number'], 'url': cr['url']}
    save()
    progress(f"{cr['url']} — waiting for the pipeline…")
    _await_head(plat, cr['number'], sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())   # not the old head's checks
    passed, checks = _wait_pipeline(plat, cr['number'], fid)
    report(f"flc — {fid}: pushed to {cr['url']}; pipeline {'PASSED' if passed else 'FAILED'}:\n" +
           '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
           found=([f"open questions: {', '.join(open_q)} — see {os.path.relpath(out, ROOT)}"] if open_q else []) +
                 [f'cost {s.get("cost_usd")} USD (estimate)'],
           nxt=(f'review {cr["url"]}, then `{rerun} --approve [--minutes M]` (or `{rerun} --message <file>` for changes)'
                if passed else f'`{rerun}` re-runs the cancelled jobs (a runner problem, nothing for the agent)'
                if runner_only(checks) else f'`{rerun}` sends the failure to the agent'),
           waiting='your review' if passed else 'your go', ok=passed)


def cmd_flc(a):
    """Fast-lane changes. With FLC-nnn: the task of a fast-lane record written by hand (cmd_flc_record). With TASK-n:
    the fast-lane agent drafts the change in another component that an answer needs; with --approve, hands over to
    _flc_approve (you reviewed it: record the approval, merge, mark the record done).

    Before (TASK-n): S1 is done and an answer queued a fast-lane change (a blocking question with
    `needs_change_in: [COMP-n]`). It refuses while a drafted fast-lane change waits for your approval.
    Changes: --answer records your decisions on the pending change. With --dry-run, nothing else (it prints the
    packet). Otherwise picks the next FLC id, creates branch flc/FLC-nnn and its worktree, and runs the fast-lane agent,
    which commits the FLC record and its change. The checks run (one agent round to fix what they find); then it
    pushes, opens "FLC-nnn/TASK-1: …", marks the change open in the state file and comments on the task's change
    request.
    Stops: always. When the agent finds the change not eligible or needs a decision, the branch is removed and it waits
    for your decision (answer with `--answer`); when the checks still fail, nothing is pushed, the worktree is kept and
    it waits for your decision; otherwise it waits for your review and `sdlc/run flc TASK-n --approve`."""
    if re.fullmatch(r'FLC-\d+', a.task):   # an approved fast-lane record written by hand (L-014)
        return cmd_flc_record(a)
    need_task(a.task)
    st = need_state(a.task, 'S1')
    if a.approve:
        return _flc_approve(a, st)
    opened = _flcs(st, 'open')
    if opened:
        r = opened[0]
        report(f"nothing: {r['id']} is drafted and waits for your approval.",
               nxt=f"review {r['change_request']['url']}, then `sdlc/run flc {a.task} --approve`",
               waiting='your review and approval', ok=False)
    pending = _flcs(st, 'pending')
    if not pending:
        report(f"nothing: no answer of {a.task}'s waits for a fast-lane change.", ok=False)
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    if answers:   # the human's decisions on the fast-lane agent's own questions: kept on every pending change
        for r in pending:
            r['decisions'] = list(dict.fromkeys((r.get('decisions') or []) + answers))
        save_state(a.task, st)
        print(f"Recorded for the fast-lane agent: {'; '.join(answers)}", flush=True)
    plat = platform()
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    fid = _next_flc_id(plat)
    branch = f'flc/{fid}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    packet = _flc_packet(a.task, pending, fid, branch)
    if a.dry_run:
        print(packet)
        report(f"flc — {a.task} (dry run): the packet for {fid} is above; nothing ran.", nxt=f'`sdlc/run flc {a.task}`',
               waiting='your go')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    pfile = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-fastlane.md')
    os.makedirs(os.path.dirname(pfile), exist_ok=True)
    with open(pfile, 'w', encoding='utf-8') as f:
        f.write(packet)
    rerun = f'sdlc/run flc {a.task}'
    role_at = f"fastlane@{card_version('fastlane')}"
    s = run_agent({'worktree': wt}, a.task, 'fastlane', role_at, 'flc', packet=pfile,
                  packet_hash=hashlib.sha256(packet.encode('utf-8')).hexdigest(), step='Fast-lane change', rerun=rerun)
    if not s:
        report(f'flc — {a.task}: the agent adapter gave no result.', ok=False)
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.flc-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.flc-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    print('\n----- fast-lane agent -----\n' + s['result'] + '\n---------------------------')
    h = _flc_handover(s['result'])
    status = str(h.get('status') or '').strip()
    if status in ('not_eligible', 'blocked'):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(f"flc — {a.task}: the fast-lane agent " +
               ("found the change not eligible for the fast lane." if status == 'not_eligible' else "needs a decision first."),
               found=[f"reason: {h.get('reason')}"] + [f'open question: {q}' for q in h.get('open_questions') or []] +
                     [f'its report: {os.path.relpath(out, ROOT)}'],
               nxt=('the full path applies: a new Change proposal, Architecture or Plan version for the other component\'s change' if
                    status == 'not_eligible' else
                    f'answer it: `{rerun} --answer "Q-…: …"` (one per question), then `sdlc/run task {a.task}`'),
               waiting='your decision', ok=False)
    problems, rec = _flc_checks(wt, fid, pending)
    if problems and s.get('session_id'):   # one round to fix what the checks found
        msg = write_tmp('The checks of your fast-lane change failed:\n\n' + '\n'.join(f'- {p}' for p in problems) +
                        '\n\nFix them in new commits on the same branch (don\'t push), then end with the hand-over block again.')
        s2 = run_agent({'worktree': wt}, a.task, 'fastlane', role_at, 'flc', resume=s['session_id'], message=msg,
                       step='Fast-lane change (checks)', rerun=rerun)
        os.unlink(msg)
        if s2:
            with open(out, 'a', encoding='utf-8') as f:
                f.write('\n\n----- after the checks -----\n\n' + s2['result'])
        problems, rec = _flc_checks(wt, fid, pending)
    if problems:
        report(f"flc — {a.task}: the drafted {fid} fails its checks; nothing was pushed.",
               found=problems + [f'worktree: {os.path.relpath(wt, ROOT)}', f'agent report: {os.path.relpath(out, ROOT)}'],
               nxt=f'fix it in the worktree and push it yourself, or run `{rerun}` again (it starts over)',
               waiting='your decision', ok=False)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    t = rec.get('task') or {}
    title = f"{fid}/TASK-1: {t.get('title') or rec.get('title')}"
    task_cr = st.get('change_request') or {}
    qids = ', '.join(r['question'] for r in pending)
    change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
    body = write_tmp(
        f"**{fid}** ({rec.get('type')}): {rec.get('title')}\n\nDrafted by the fast-lane agent from the human's answer to "
        f"{a.task}'s question(s):\n\n" + ''.join(f"- {r['answer']}\n" for r in pending) +
        f"\n**Change** ({', '.join(t.get('components') or [])}): {change_txt}\n\n"
        "**Definition of done**\n\n" + ''.join(f'- [ ] {d}\n' for d in t.get('definition_of_done') or []) +
        "\n**Checks** (run by `sdlc/run flc`): the record's fields and eligibility, changes only in its component paths, "
        "sdlc validators, the repository's local checks.\n\n" +
        (f"{a.task}'s change request: {task_cr.get('url')}. It waits until {fid} is done.\n\n" if task_cr.get('url') else '') +
        f"**Next:** review the record and the diff, then `sdlc/run flc {a.task} --approve` (records your approval in the "
        f"record, merges this change request once its pipeline passes, then marks {fid} done).\n\nOpened by `sdlc/run flc`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    for r in pending:
        r.update(status='open', id=fid, branch=branch, worktree=wt, session=s.get('session_id'), change_request={'number': cr['number'], 'url': cr['url']})
    save_state(a.task, st)
    if task_cr.get('number'):
        note = write_tmp(f"Waiting on **{fid}** ({cr['url']}), drafted from the answer to {qids}.\n")
        plat.comment(task_cr['number'], note)
        os.unlink(note)
    report(f"flc — {a.task}: {fid} drafted and opened as {cr['url']}; {a.task} waits for it.",
           found=[f"change: {change_txt[:300]}",
                  f'cost {s.get("cost_usd")} USD (estimate)'],
           nxt=f"review {cr['url']}, then `sdlc/run flc {a.task} --approve`", waiting='your review and approval')


def _flc_approve(a, st):
    opened = _flcs(st, 'open')
    if not opened:
        merged = _flcs(st, 'merged')
        if merged and not _flc_is_done(merged[0]['id']):
            report(f"nothing to approve: {merged[0]['id']} is merged.", nxt=f"`sdlc/run done {merged[0]['id']}`", ok=False)
        report(f"nothing: no drafted fast-lane change of {a.task}'s waits for approval." +
               (' Draft it first.' if _flcs(st, 'pending') else ''),
               nxt=f'`sdlc/run flc {a.task}`' if _flcs(st, 'pending') else None, ok=False)
    r0 = opened[0]
    agent = getattr(a, 'agent', False)
    if agent and not autonomy_for(f'{PLAN_ID}/{a.task}'):
        report(f'nothing: --agent needs the autonomous run mode for {a.task}\'s Brief (sdlc/run.yaml → autonomy).', ok=False)
    fid, branch, n = r0['id'], r0['branch'], r0['change_request']['number']
    plat = platform()
    cr = plat.get_change_request(n)
    rel = os.path.relpath(os.path.join(ART_DIR, f'{fid}.yaml'), ROOT)
    if not cr['merged']:
        wt = r0.get('worktree') or os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
        sh(['git', 'fetch', '--quiet', REMOTE, BASE, branch])
        if not os.path.isdir(wt):
            sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
        else:
            sh(['git', 'merge', '--ff-only', '--quiet', f'{REMOTE}/{branch}'], cwd=wt)
        head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
        if head != cr['sha']:
            report(f"nothing: {fid}'s worktree is at {head[:7]}, its change request at {cr['sha'][:7]}.",
                   nxt='push or drop the local commits, then run this again', ok=False)
        path = os.path.join(wt, rel)
        text = open(path, encoding='utf-8').read()
        rec = yaml.safe_load(text) or {}
        if rec.get('status') != 'approved':
            who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
            today = datetime.date.today().isoformat()
            t = rec.get('task') or {}
            needs_pm = rec.get('type') == 'small_change' or bool(rec.get('artifact_changes')) or bool(rec.get('feature_changes'))
            change_txt = re.sub(r'\s+', ' ', str(t.get('change') or '')).strip()
            extra = []
            if agent:   # the AI gate (orchestrator card: Autonomous mode): record and change together
                if re.search(r'\b(BRF|CP|UXD)-\d+', ' '.join(str(x) for x in rec.get('artifact_changes') or [])) or \
                        rec.get('feature_changes'):
                    report(f'nothing: {fid} changes an approved Brief, Change proposal, UX design or feature folder: its '
                           f'gate is the human\'s.',
                           nxt=f'review {cr["url"]}, then `sdlc/run flc {a.task} --approve`', ok=False)
                files = sh(['git', 'diff', '--name-only', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split()
                scope, hands = load_scope(ROOT) or {}, hands_off_for(f'{PLAN_ID}/{a.task}')
                tests = any(matches(f, _paths_of('acceptance_tests', scope)) for f in files)
                risky = sorted(c for c, v in (scope.get('components') or {}).items() if (v or {}).get('review') == 'human'
                               and any(matches(f, v.get('paths') or []) for f in files))
                second = ('it changes an existing acceptance test or its support code' if tests else
                          f"it touches {', '.join(risky)}, which a human reviews outside this mode" if risky else None) \
                    if hands else None
                if tests and not hands:
                    report(f'nothing: {fid} changes an acceptance test, which decides what counts as done: its gate is the '
                           f'human\'s.', nxt=f'review {cr["url"]}, then `sdlc/run flc {a.task} --approve`', ok=False)
                _, extra, who = _gate_approve(fid, rel, wt, rec, text, today, None, subject=f'{PLAN_ID}/{a.task}',
                                              write=False, second=second,
                                              risk=('changed tests' if tests else 'sensitive code' if risky else None)
                                              if hands else None)
            else:
                print(f"Approving {fid} ({rec.get('type')}): {rec.get('title')}\n  change: {change_txt}\n  definition of done:")
                for d in t.get('definition_of_done') or []:
                    print(f'    - {d}')
                print(f"  eligibility: {', '.join(k for k, v in (rec.get('eligibility') or {}).items() if v is True)}")
                if input(f'\nYou reviewed {cr["url"]}. Approve {fid} as tech lead? [y/N] ').strip().lower() != 'y':
                    report(f'nothing: not approved. {fid} stays {rec.get("status")}.', ok=False)
            parts = ['tech_lead']
            if needs_pm:
                if not agent and input(f'{fid} is a {rec.get("type")}: it needs the PM\'s approval too. Approve as PM as '
                                       f'well? [y/N] ').strip().lower() != 'y':
                    report(f'nothing: {fid} needs the PM\'s approval; not approved.', ok=False)
                parts.append('pm')
            new = text
            for part in parts:
                new, k = re.subn(rf'^(\s*{part}:\s*)\{{\s*by:\s*null,\s*at:\s*null\s*\}}', rf'\g<1>{{ by: "{who}", at: {today} }}',
                                 new, count=1, flags=re.M)
                if not k:
                    report(f'nothing: could not find approvals.{part} in {rel}.', ok=False)
            new = re.sub(r'^status:[ \t]*\S+', 'status: approved', new, count=1, flags=re.M)
            with open(path, 'w', encoding='utf-8') as f:
                f.write(new)
            sh(['git', 'add', rel, *extra], cwd=wt)
            sh(['git', 'commit', '--quiet', '-m', f"Approve {fid} v{rec.get('version', 1)} ({', '.join(parts)})",
                '-m', f'Approved by {who} on {today} with sdlc/run flc --approve' + (' --agent.' if agent else '.')], cwd=wt)
            sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
            cr = _await_head(plat, n, sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())
        _finish_bookkeeping(plat, cr, f"{cr['title']} (#{n})", wt, f'flc — {fid}',
                            f'sdlc/run flc {a.task} --approve' + (' --agent' if agent else ''))
    for r in opened:
        if r.get('id') == fid:
            r['status'] = 'merged'
            r.pop('worktree', None)
    save_state(a.task, st)
    sh(['git', 'branch', '-D', branch], check=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() != BASE or \
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False).returncode != 0:
        report(f"flc — {fid} is approved and merged to {BASE}; your checkout couldn't be pulled.",
               nxt=f'`git pull` on {BASE}, then `sdlc/run done {fid}` and `sdlc/run task {a.task}`', waiting='your pull')
    print(f'{fid} is approved and merged. Marking it done:', flush=True)
    os.execv(sys.executable, [sys.executable, RUN_PY, 'done', fid, '--cr', str(n)] +
             (['--agent'] if agent else []))
