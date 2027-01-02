"""sdlc/run's hands-off run mode (sdlc/tools/run.py; orchestrator card: Hands-off mode): what stands in for the human while
the agents implement a Plan, and the one approval at the end. `decide` (a separate agent settles a task's open questions),
`redraft` (a drafted fast-lane change or revision that wasn't approved), `watch` (the protected branch after a merge),
`devtest` (a milestone's tests on dev), `aside` (the human's word on a task that was set aside), `rework` (decisions the
human overturned) and `signoff` (one sign-off for the Brief). `sdlc/run auto` calls them in order (hands_off_next)."""
import datetime, glob, hashlib, os, re, shlex, shutil, signal, subprocess, sys, time, yaml
import xml.etree.ElementTree as ET
from run_core import (ART_ID, ASIDE, AUTO, BASE, DIGEST_HEADER, GATE_DIR, GATE_FOR, HALT, MAIN, PLAN, PLAN_ID, PLAN_PATH, REMOTE,
    ROOT, RUN_PY, STATE_DIR, TASKS, _auto_save, _auto_state, _digest_add, _digest_count, _finish_bookkeeping, _timing, _wait_pipeline, card_version,
    drop_pending, failure_logs, fast, hands_off_for, load_state, machine_lock, main_news, merge_base_message, merged_tasks, need_state, need_task, pend_digest,
    pending_digest, platform, progress, report, run_agent, save_state, second_notes, set_aside, sh, still_running, tasks_aside, write_tmp)
from run_gates import _gate_findings_text, _snapshot, _undo
from run_revise import _question_entries, _rev_label, _revisions, _task_reports
from run_questions import _agent_status, _outside_blockers, _waited_artifacts, _waited_questions, cant_take, ignored_answers
from run_flc import _flc_checks, _flcs
from run_steps import cmd_fix
from run_task import _step
from run_finish import _accept_download
from run_worktrees import drop_worktree, worktree_path
from run_parallel import LAND, note_clashes
from sdlc_lib import case_owners, dropped_tasks, setup_and_final

NOT_YOURS = ('BRF', 'CP', 'UXD')   # approved by the human; no agent changes what they say
NO_HUMAN = 'the hands-off run mode is not on for {} (sdlc/run.yaml → autonomy: mode hands_off, briefs).'


def _brief(subject):
    return hands_off_for(subject) or report(f'nothing: {NO_HUMAN.format(subject)}', ok=False)


def _now():
    return datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')


def _pull():
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)


def notify(text):
    """A notification on the person's own machine (macOS); `autonomy.notify: false` turns it off."""
    if sys.platform == 'darwin' and AUTO.get('notify', True):
        said = re.sub(r'["\\]', "'", text)[:200]
        subprocess.run(['osascript', '-e', f'display notification "{said}" with title "sdlc/run"'], capture_output=True)


# ---------------------------------------------------------------- decide (a task's open questions)
def _to_decide(task, st):
    """[(question id, its text, [artifact ids it waits on])]: every question that keeps the task from going on."""
    reports = [open(f, encoding='utf-8').read() for f in reversed(_task_reports(task))]

    def text(q):
        return next((e for r in reports if (e := _question_entries(r).get(q))), '')
    out = {}
    for q in _agent_status(st.get('last_agent_output'))[1]:
        out[q] = (text(q), [])
    for q, comps, fid, _ in _outside_blockers(task):
        if not fid:
            out[q] = (text(q) or f"needs a change in {', '.join(comps)}", [])
    for q, answer, _ in ignored_answers(task, st):
        out[q] = (f'{text(q)}\n\nDecided before: "{answer}", but the task is still blocked by it: that decision started no change. '
                  f'Name the component or artifact that has to change, or say how the task goes on without one.', [])
    last = (st.get('rounds') or [{}])[-1]
    if st['steps'][-1] == 'S5' and last.get('outcome') == 'waiting' and os.path.isfile(last.get('file') or ''):
        record = open(last['file'], encoding='utf-8').read()
        for q, findings, asked in _waited_questions(task, record):
            out.setdefault(q, (f"{text(q) or asked or ''}\n\nThe review waits on it ({', '.join(findings)}).", []))
        used = {r['question'] for k in ('flcs', 'revisions') for r in st.get(k) or []} | set(st.get('answers') or {})
        for art, findings, needs in _waited_artifacts(record):
            out[_free_question(task, used | set(out))] = (f"The review ({', '.join(findings)}) waits on a new version of {art}: "
                                                          f"{needs or 'see the review record'}", [art])
    return [(q, *v) for q, v in out.items()]


def _free_question(task, used):
    """An id for a question no agent raised (a broken protected branch, a failing test on dev): Q-TASK-n-901 and up."""
    n = 901
    while f'Q-{task}-{n}' in used:
        n += 1
    return f'Q-{task}-{n}'


def _decide_packet(task, st, questions):
    t = need_task(task)
    shared = open(os.path.join(ROOT, 'sdlc', 'agents', '_shared.md'), encoding='utf-8').read().rstrip()
    card = open(os.path.join(ROOT, 'sdlc', 'agents', 'decider.md'), encoding='utf-8').read().rstrip()
    last = (st.get('rounds') or [{}])[-1].get('file')
    asked = '\n\n'.join(f'### {q}\n\n```\n{text.strip()}\n```' for q, text, _ in questions)
    return f"""# Context packet — decisions for {PLAN_ID}/{task}

## Instructions

{shared}

---

{card}

## This run

You are in {task}'s worktree (branch `{st.get('branch')}`), to read only. Its agent, or its review, can't go on without
an answer to the question(s) below, and no human is there to give one.

- the task: `{os.path.relpath(PLAN_PATH, ROOT)}`, {task}: {t.get('title')} (components {', '.join(t.get('components') or []) or '-'})
- its agent's packet: `{st.get('packet')}`; its last report: `{st.get('last_agent_output')}`
- the last review: {f'`{last}`' if last else 'none yet'}
- the approved artifacts: `{os.path.relpath(os.path.dirname(PLAN_PATH), ROOT)}/`; the constitution: `sdlc/constitution.md`
- which component owns which path: `sdlc/scope.yaml`

{asked}

End with one `decisions:` block, one entry per question above ({', '.join(q for q, _, _ in questions)}).
"""


def _decisions(text, ids, task=None):
    """({question: entry}, [problems]) from the deciding agent's last `decisions:` block."""
    found = {}
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text or '', re.S)):
        if re.search(r'^decisions:', b, re.M):
            try:
                rows = (yaml.safe_load(b) or {}).get('decisions') or []
            except yaml.YAMLError as e:
                return {}, [f'the block is not valid YAML: {e}']
            found = {str(d.get('question')).split('/')[-1]: d for d in rows if isinstance(d, dict)}
            break
    problems = [f'no decision for {q}' for q in ids if q not in found]
    for q, d in found.items():
        if d.get('decision') not in ('decide', 'set_aside'):
            problems.append(f"{q}: decision is {d.get('decision')!r}, expected decide or set_aside")
        elif d.get('given_to') and task and (why := [w for t in _list(d['given_to']) if (w := cant_take(task, t))]):
            problems.append(f"{q}: {'; '.join(why)}")
        elif not str(d.get('answer' if d['decision'] == 'decide' else 'why') or '').strip():
            problems.append(f"{q}: no {'answer' if d['decision'] == 'decide' else 'why'}")
    return found, problems


def _list(value):
    return [str(x) for x in (value if isinstance(value, list) else [value]) if x]


def cmd_decide(a):
    """Hands-off mode: the deciding agent (agents/decider.md; another model than the task's agent) settles the questions a task
    or its review waits on, inside the approved documents.

    Before: S1 is done and a question is open: the agent's own picks didn't settle it, or it needs another component's
    change or a new Architecture, Test design or Plan version.
    Changes: the answers go to the task's agent as a human's would (`fix --answer`): on the change request, and into a
    fast-lane change or revision where the answer names one. Each decision is kept for the digest.
    Stops: always. A question that no agent may decide sets the task aside (exit code 4)."""
    need_task(a.task)
    brief = _brief(f'{PLAN_ID}/{a.task}')
    st = need_state(a.task, 'S1')
    if not st.get('to_send'):
        questions = _to_decide(a.task, st)
        if not questions:
            report(f'nothing: {a.task} has no open question.', ok=False)
        packet = _decide_packet(a.task, st, questions)
        text, problems = _ask_decider(a.task, st, packet, [q for q, _, _ in questions])
        if problems:
            report(f"decide — {a.task}: the deciding agent's answer can't be read.", found=problems, ok=False)
        aside, answers = [], []
        for q, asked, arts in questions:
            d = text[q]
            arts = sorted(set(re.findall(ART_ID, ' '.join(_list(d.get('changes_artifact'))))) or set(arts))
            theirs = [x for x in arts if x.split('-')[0] in NOT_YOURS]
            if d['decision'] == 'set_aside' or theirs:
                aside.append(f'{q}: ' + re.sub(r'\s+', ' ', asked).strip()[:400])
                aside.append(f"why no agent decides it: {d.get('why')}" + (f" (it would change {', '.join(theirs)})" if theirs else ''))
                continue
            said = re.sub(r'\s+', ' ', str(d['answer'])).strip()
            comps, to = _list(d.get('needs_change_in')), _list(d.get('given_to'))
            answers.append(f'{q}: {said}' + (f" needs_change_in: [{', '.join(comps)}]" if comps else '') +
                           (f" changes_artifact: [{', '.join(arts)}]" if arts else '') + (f" given_to: [{', '.join(to)}]" if to else ''))
            st.setdefault('decided', []).append({
                'question': q, 'text': re.sub(r'\s+', ' ', asked).strip()[:600], 'answer': said + (f" ({', '.join(to)} does it)" if to else ''), 'at': _now(),
                'why': re.sub(r'\s+', ' ', str(d.get('why') or '')).strip(), 'rejected': '; '.join(_list(d.get('rejected')))})
        if aside:
            save_state(a.task, st)
            url = (st.get('change_request') or {}).get('url')
            set_aside(brief, a.task, 'a question that only you can decide.', aside, url, yours=True)
            report(f'{a.task} is set aside: a question that only the human can decide.', found=aside,
                   nxt='the run goes on with the other tasks', code=ASIDE)
        st['to_send'] = answers
        save_state(a.task, st)
    before = len(st['steps'])
    a.answer, a.message, a.defer, a.no_post, a.force, a.revise, a.no_revise, a.by_agent = \
        st['to_send'], None, None, False, True, False, False, True
    try:
        cmd_fix(a)
    finally:
        st = load_state(a.task)
        if len(st['steps']) > before:   # delivered; after an agent error the same answers go out again
            st.pop('to_send', None)
            save_state(a.task, st)


def _ask_decider(task, st, packet, ids):
    """One run of the deciding agent, and a second when its block can't be read. Returns ({question: entry}, problems)."""
    wt, head = st['worktree'], sh(['git', 'rev-parse', 'HEAD'], cwd=st['worktree']).stdout.strip()
    before, extra = _snapshot(wt), ''
    for _ in range(2):
        pfile = write_tmp(packet + extra)
        s = run_agent(st, task, 'implementation', f"decider@{card_version('decider')}", 'decide', packet=pfile,
                      packet_hash=hashlib.sha256((packet + extra).encode('utf-8')).hexdigest(), step='Decision',
                      rerun=f'sdlc/run decide {task}')
        os.unlink(pfile)
        _undo(wt, head, before)   # it reads only
        found, problems = _decisions((s or {}).get('result'), ids, task)
        if not problems:
            print('\n----- decisions -----\n' + s['result'] + '\n---------------------')
            return found, []
        extra = '\n\nAn earlier answer could not be read: ' + '; '.join(problems) + '. Follow the format of your role card exactly.\n'
    return {}, problems


# ---------------------------------------------------------------- redraft (a draft that its gate or its pipeline refused)
def _last_gate(ids):
    """The newest local gate record of these artifacts (`ARCH-001-v2`, …): (record, its path), or ({}, None)."""
    lasts = [p for i in ids for p in glob.glob(os.path.join(GATE_DIR, f'{i}*.last.yaml'))]
    if not lasts:
        return {}, None
    last = yaml.safe_load(open(max(lasts, key=os.path.getmtime), encoding='utf-8'))
    p = os.path.join(ROOT, last['record'])
    return {**((yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}), 'outcome': last['outcome']}, last['record']


def _unapprove(text):
    """A draft again: its content changes, so its approval has to be given anew."""
    text = re.sub(r'^status:[ \t]*approved', 'status: draft', text, count=1, flags=re.M)
    return re.sub(r'^(\s*(?:tech_lead|pm|cases|strategy):\s*)\{\s*by:[^}\n]*\}', r'\1{ by: null, at: null }', text, flags=re.M)


def cmd_redraft(a):
    """Hands-off mode: the agent of a drafted fast-lane change (`flc`) or revision (`revise`) of a task fixes what its gate
    or its pipeline found, on the open change request's branch.

    Before: the change request is open, and its last gate round asked for changes, or approved and its pipeline failed.
    Changes: new commits on that branch, checked like the first draft and pushed; an approval given before is taken back.
    Stops: always. When the gate handed it to a human, the task is set aside (exit code 4)."""
    need_task(a.task)
    brief = _brief(f'{PLAN_ID}/{a.task}')
    st = need_state(a.task, 'S1')
    opened = _flcs(st, 'open') if a.what == 'flc' else _revisions(st, 'open')
    if not opened:
        report(f"nothing: {a.task} has no open {'fast-lane change' if a.what == 'flc' else 'revision'}.", ok=False)
    r = opened[0]
    label = r['id'] if a.what == 'flc' else _rev_label(r)
    ids = [f"{r['id']}-v"] if a.what == 'flc' else [f'{k}-v{v}' for k, v in (r.get('versions') or {}).items()]
    rec, record = _last_gate(ids)
    url, number = r['change_request']['url'], r['change_request']['number']
    if rec.get('outcome') == 'needs_human':
        found = _gate_findings_text(rec) + [f'gate record: {record}']
        set_aside(brief, a.task, f'the gate of {label} leaves a decision to you.', found, url, yours=True)
        report(f'{a.task} is set aside: the gate of {label} leaves a decision to the human.', found=found, code=ASIDE)
    plat = platform()
    findings = _gate_findings_text(rec) if rec.get('outcome') == 'changes_requested' else []
    conflict = not findings and plat.has_conflict(number)
    if conflict:   # no pipeline ran: nothing is wrong with the draft itself
        findings = [merge_base_message('Your draft')]
    elif not findings:   # approved, or never judged: then its pipeline is what failed
        logs = failure_logs(plat, number)
        findings = [f'The pipeline of {url} failed:\n\n```\n{logs}\n```'] if logs.strip() else \
            [f'the gate or its preparation refused it: {rec.get("summary") or "see the output of the last command"}']
    branch = r['branch']
    wt = r.get('worktree') or os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE, branch])
    if not os.path.isdir(wt):
        sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}'])
    sh(['git', 'reset', '--quiet', '--hard', f'{REMOTE}/{branch}'], cwd=wt)   # a half-written approval goes
    files = lambda: set(sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.split())
    before, head = files(), sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    kind = 'FLC' if a.what == 'flc' else ((record and re.search(r'/([A-Z]+)-\d+-v', record)) or [None, 'PLAN'])[1]
    card, _, phase, _ = GATE_FOR[kind]
    body = ('What to fix:\n\n' + '\n'.join(f'- {x}' for x in findings) +
            f'\n\nFix it in new commits on this branch (`{branch}`), inside the files the draft already changes'
            f"{' and its component paths' if kind == 'FLC' else ''}; don't push. Keep its status `draft`. End with your hand-over block.")
    role = f'{card}@{card_version(card)}'
    if r.get('session'):
        msg = write_tmp(f'Your draft {label} was not merged. {body}')
        s = run_agent({'worktree': wt}, a.task, phase, role, f'redraft-{a.what}', resume=r['session'], message=msg,
                      step=f'Fix of {label}', rerun=f'sdlc/run redraft {a.task} {a.what}')
    else:
        text = '\n\n---\n\n'.join(open(os.path.join(ROOT, 'sdlc', 'agents', f'{x}.md'), encoding='utf-8').read().rstrip()
                                  for x in ('_shared', card)) + \
            f'\n\n## This run\n\nYou are in a worktree with the draft {label} ({url}), made for {PLAN_ID}/{a.task}: read it with ' \
            f'`git diff {REMOTE}/{BASE}...HEAD`. It was not merged. {body}\n'
        msg = write_tmp(text)
        s = run_agent({'worktree': wt}, a.task, phase, role, f'redraft-{a.what}', packet=msg,
                      packet_hash=hashlib.sha256(text.encode('utf-8')).hexdigest(), step=f'Fix of {label}',
                      rerun=f'sdlc/run redraft {a.task} {a.what}')
    os.unlink(msg)
    if not s or sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip() == head:
        report(f'redraft — {a.task}: the {card} agent changed nothing in {label}.', ok=False)
    taken_back = []
    for f in sorted(files()):
        p = os.path.join(wt, f)
        if re.search(r'/(?:FLC|ARCH|TST|PLAN)-\d{3}\.(?:md|yaml)$', f) and os.path.isfile(p):
            old = open(p, encoding='utf-8').read()
            if _unapprove(old) != old and (a.what == 'flc' and f.endswith(f"{r['id']}.yaml")):
                with open(p, 'w', encoding='utf-8') as fh:
                    fh.write(_unapprove(old))
                taken_back.append(f)
    if taken_back:
        sh(['git', 'commit', '--quiet', '-am', f'{label} is a draft again: its content changed'], cwd=wt)
    if a.what == 'flc':
        problems, _ = _flc_checks(wt, r['id'], [x for x in opened if x.get('id') == r['id']])
    else:
        problems = [f'files the draft did not change before: {", ".join(sorted(files() - before))}'] if files() - before else []
        v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
        problems += ['sdlc validators fail:\n' + (v.stdout + v.stderr)[-1500:]] if v.returncode else []
    if problems:
        sh(['git', 'reset', '--quiet', '--hard', f'{REMOTE}/{branch}'], cwd=wt)
        report(f'redraft — {a.task}: the fixed {label} fails its checks; nothing was pushed.', found=problems, ok=False)
    sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
    report(f'redraft — {a.task}: {label} is fixed and pushed ({url}).', nxt='its gate again')


# ---------------------------------------------------------------- repair: a fast-lane change for something no agent asked for
def repair(task, what, answer, comps, log):
    """Queue a fast-lane change on `task` for `what` (a broken protected branch, a failing test, an overturned decision), have
    it drafted, approved by the AI gate, merged and marked done. Returns (the record's id or None, [what went wrong])."""
    st = load_state(task) or {'task': task, 'plan_version': PLAN.get('version'), 'executor': 'agent', 'steps': ['S1', 'S6', 'S7']}
    q = _free_question(task, {r['question'] for r in st.get('flcs') or []} | set(st.get('answers') or {}))
    st.setdefault('flcs', []).append({'question': q, 'answer': f'{q}: {answer}', 'text': what, 'components': comps,
                                      'status': 'pending', 'at': _now()})
    save_state(task, st)
    entry = lambda: next(r for r in load_state(task)['flcs'] if r['question'] == q)
    out, rc, last, drafts, redrafts = [], 0, None, 0, 0
    while entry()['status'] in ('pending', 'open'):
        if entry()['status'] == 'pending':
            if drafts == 2:
                break
            drafts += 1
            last = ['flc', task]
        elif rc != 0 and last[0] == 'flc':   # its gate or its pipeline refused it
            if redrafts == 2:
                break
            redrafts += 1
            last = ['redraft', task, 'flc']
        elif rc != 0:   # the redraft failed: nothing new to judge
            break
        else:
            last = ['flc', task, '--approve', '--agent']
        out = []
        rc = _step(task, f"Repair ({' '.join(last)})", last, log, out)
    r = entry()
    if r['status'] == 'merged':
        return r['id'], []
    st = load_state(task)   # not drafted, or not approved: nobody else picks it up
    next(x for x in st['flcs'] if x['question'] == q)['status'] = 'dropped'
    save_state(task, st)
    _unset_aside(task)      # redraft sets the task aside for a human's decision; whoever called repair says what happens
    if r.get('change_request'):
        platform().close_change_request(r['change_request']['number'])
    return None, [l.strip() for l in ''.join(out).splitlines() if l.startswith(('Done:', 'Found:'))][-6:]


def _unset_aside(task):
    brief = hands_off_for(PLAN_ID)
    st = _auto_state(brief)
    if (st.get('aside') or {}).pop(f'{PLAN_ID}/{task}', None):
        _auto_save(brief, st)


def _log(task):
    os.makedirs(STATE_DIR, exist_ok=True)
    return open(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.repair.log'), 'a', encoding='utf-8', buffering=1)


# ---------------------------------------------------------------- watch (the protected branch after a merge)
RED = ('failure', 'timed_out', 'startup_failure')
POLL_S, APPEAR_S, WATCH_S = 20, 120, 5400


def _later():
    """The workflows whose runs after a merge are looked at later (autonomy.watch_later), e.g. the deployment to dev."""
    return set(AUTO.get('watch_later') or [])


def _runs_since(plat, since):
    """The runs that commit `since` and the later ones on the protected branch started, oldest commit first; `on` is the commit."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    shas = [since] + sh(['git', 'rev-list', '--first-parent', '--reverse', f'{since}..{REMOTE}/{BASE}']).stdout.split()
    return [{**r, 'on': s} for s in shas for r in plat.commit_runs(s) if r.get('event') != 'workflow_dispatch']


def _busy(runs):
    return [r for r in runs if r.get('status') not in ('completed', 'waiting')]


def _waited_runs(plat, since, later=()):
    """_runs_since, once every run has finished; runs of the workflows `later` may still be going."""
    start = time.time()
    with still_running(f'the runs of {BASE} after {since[:7]}'):
        while True:
            runs = _runs_since(plat, since)
            busy = [r for r in _busy(runs) if r.get('name') not in later]
            waited = time.time() - start
            if not busy and waited >= (30 if runs else APPEAR_S):
                _timing(PLAN_ID, 'branch_wait', f'{BASE} after {since[:7]}', waited)
                return runs
            if waited > WATCH_S:
                raise RuntimeError(f"{BASE}: {', '.join(str(r.get('url')) for r in busy)} not finished after {WATCH_S // 60} minutes")
            time.sleep(POLL_S)


def _records_only(sha):
    out = sh(['git', 'diff', '--name-only', f'{sha}^', sha], check=False)
    return out.returncode == 0 and all(p.startswith('sdlc/') for p in out.stdout.split())


def _results(runs):
    """{workflow: its first finished run that wasn't cancelled}: a newer commit cancels an older one's run, so the later ones count
    where the first has none. For a workflow that is looked at later, other merges have followed: a failure counts only while its
    newest run failed too (that is also the one to run again: an older deployment would put older code on dev), and the run of a
    commit that changed only records proves nothing."""
    by = {}
    for r in runs:
        if r.get('status') in ('completed', 'waiting') and r.get('conclusion') not in ('cancelled', 'skipped', 'stale', None):
            by.setdefault(r.get('name'), []).append(r)
    out = {}
    for name, rs in by.items():
        if name in _later():
            rs = [r for r in rs if not _records_only(r['on'])] or rs
        out[name] = rs[-1] if name in _later() and rs[0].get('conclusion') in RED else rs[0]
    return out


def _settled(plat, since):
    """What the protected branch's runs from commit `since` on concluded (_results), once every one has finished."""
    return _results(_waited_runs(plat, since))


def _red(runs):
    return [r for r in runs.values() if r.get('conclusion') in RED]


def _was_red(plat, sha, names):
    """Workflows of `names` whose newest finished run before commit `sha` had failed already."""
    out, left = [], set(names)
    for s in sh(['git', 'rev-list', '--first-parent', '--max-count=15', f'{sha}^'], check=False).stdout.split():
        for r in plat.commit_runs(s):
            if r.get('name') in left and r.get('conclusion') in RED + ('success',):
                left.discard(r['name'])
                out += [r['name']] if r['conclusion'] in RED else []
        if not left:
            break
    return out


def _title_commit(prefix):
    """The newest commit on the protected branch whose title starts with `prefix`."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    log = sh(['git', 'log', f'{REMOTE}/{BASE}', '--format=%H %s']).stdout.splitlines()
    return next((l.split(' ', 1)[0] for l in log if l.split(' ', 1)[1:] and l.split(' ', 1)[1].startswith(prefix)), None)


def _revert(plat, task, shas):
    """Take the commits `shas` (newest first) back in one change request, records under sdlc/ aside. Returns the merge commit;
    raises RuntimeError when they don't come out cleanly or the pipeline of the revert fails."""
    t = TASKS[task]
    title = f"Revert {PLAN_ID}/{task}: {t['title']}"
    branch = f'revert/{PLAN_ID}-{task}'
    wt = worktree_path(task, 'revert')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    for s in shas:
        sh(['git', 'revert', '--no-commit', s], cwd=wt, check=False)
        sh(['git', 'checkout', '--quiet', 'HEAD', '--', 'sdlc'], cwd=wt, check=False)
        added = sh(['git', 'diff', '--name-only', '--diff-filter=A', 'HEAD', '--', 'sdlc'], cwd=wt).stdout.split()
        if added:
            sh(['git', 'rm', '--quiet', '-f', '--', *added], cwd=wt, check=False)
        bad = sh(['git', 'diff', '--name-only', '--diff-filter=U'], cwd=wt).stdout.split()
        if bad:
            sh(['git', 'worktree', 'remove', '--force', wt], check=False)
            raise RuntimeError(f"reverting {s[:7]} conflicts in {', '.join(bad)}")
        sh(['git', 'commit', '--quiet', '--allow-empty', '-m', title, '-m', f'Takes back {s}, which broke {BASE} (hands-off run).'], cwd=wt)
    sh(['git', 'push', '--quiet', '--force', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f'The merge of {PLAN_ID}/{task} broke `{BASE}`, and one re-run and one fix did not help. This takes it back; the '
                     f'task is set aside for the end of the run.\n\nOpened by `sdlc/run watch`.\n')
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    passed, checks = _wait_pipeline(plat, cr['number'], task)
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    if not passed:
        raise RuntimeError(f"the pipeline of the revert failed ({cr['url']}): " +
                           ', '.join(n for n, r, _ in checks if r not in ('success', 'skipped', 'neutral')))
    return plat.merge_change_request(cr['number'], f"{title} (#{cr['number']})", cr['sha'])


def _halt(task, why, found=None):
    report(f'watch — {task}: {why}', found=found, nxt=f'repair {BASE}, then `sdlc/run auto`', waiting='you', code=HALT)


def _mend(plat, task, sha, runs):
    """What the merge `sha` of `task` started has finished as `runs`. When something failed: one re-run, one fast-lane fix, then the
    revert. Returns (ok, fixed or reverted; what was found); the whole run stops when the branch can't be repaired."""
    red = _red(_results(runs))
    if not red:
        return 'ok', []
    for r in red:
        progress(f"{r['name']} failed on {BASE} after {task}: {r['url']}; its failed jobs run again once.")
        plat.rerun_run(r['id'])
    time.sleep(30)   # let the platform queue the new attempts before polling
    red = _red(_settled(plat, sha))
    if not red:
        return 'ok', ['a job failed once and passed when it ran again']
    links = [f"{r['name']}: {r['url']}" for r in red]
    before = _was_red(plat, sha, [r['name'] for r in red])
    if before:
        _halt(task, f"{', '.join(before)} had failed on {BASE} before this merge already.", links)
    logs = '\n\n'.join(plat.run_logs(r['id']) for r in red)[-20000:]
    fid, why = repair(task, f'After the merge of {PLAN_ID}/{task} ({sha[:7]}), {BASE} is broken:\n' + '\n'.join(links) + f'\n\n{logs}',
                      f'fix it, so that these runs pass on {BASE} again; keep what {task} built',
                      sorted(set(TASKS[task].get('components') or [])), _log(task))
    fix = _title_commit(f'{fid}/TASK-1:') if fid else None
    if fix and not _red(_settled(plat, fix)):
        return 'fixed', [f'{fid} fixed it'] + links
    try:
        back = _revert(plat, task, ([fix] if fix else []) + [sha])
    except RuntimeError as e:
        _halt(task, f'{BASE} is broken by this merge and could not be repaired: {e}', links + why)
    _pull()
    still = _red(_settled(plat, back))
    if still:
        _halt(task, f'{BASE} stays red after the revert.', [f"{r['name']}: {r['url']}" for r in still])
    return 'reverted', links + why


def _note_unchecked(brief, task, sha=None):
    """Remember that runs of autonomy.watch_later were still going when the watch of `task` ended; without `sha`, forget it."""
    st = _auto_state(brief)
    left = st.setdefault('unchecked', {})
    left.pop(f'{PLAN_ID}/{task}', None)
    if sha:
        left[f'{PLAN_ID}/{task}'] = sha
    _auto_save(brief, st)


def unchecked(brief, pid):
    """{task: its merge commit} of a Plan's tasks whose later runs nobody has looked at yet, in the order they were merged."""
    return {k.split('/')[1]: s for k, s in (_auto_state(brief).get('unchecked') or {}).items() if k.startswith(f'{pid}/')}


def _look_back(plat, brief, wait, before=None):
    """The runs that earlier merges left going (autonomy.watch_later): a failed one is mended as if the watch had waited for it, and
    a task it takes back is set aside. With `wait` until none is left, else only what has finished. `before` is the merge commit of
    the task being watched now, which answers for its own runs. Returns what was found."""
    found, todo = [], list(unchecked(brief, PLAN_ID).items())
    for i, (task, sha) in enumerate(todo):
        runs = _runs_since(plat, sha)
        nxt = todo[i + 1][1] if i + 1 < len(todo) else before
        if not wait:
            mine = [r for r in runs if r.get('name') in _later()]
            cut = next((n for n, r in enumerate(mine) if r['on'] == nxt), len(mine))
            if _busy(mine[:cut]) and not _red(_results(mine)):
                continue
        if wait or _red(_results(runs)):
            runs = _waited_runs(plat, sha) if _busy(runs) else runs
        first = [r for r in runs if r.get('name') in _later() and r.get('conclusion') in RED + ('success',) and not _records_only(r['on'])][:1]
        own = sh(['git', 'rev-list', '--first-parent', f'{sha}..{nxt}']).stdout.split() if nxt else []
        if first and nxt and first[0]['on'] not in [sha] + own[1:]:
            _note_unchecked(brief, task)   # its own run was cancelled for a later task's, which answers for both
            continue
        how, why = _mend(plat, task, sha, runs)
        _note_unchecked(brief, task)
        if how == 'reverted':
            set_aside(brief, task, f"its merge broke {BASE}, and one fix didn't help: it is reverted.", why)
        if why:
            found.append(f"{task}, merged before: {'; '.join(why)}")
        st = load_state(task)
        if st:
            st['watched'], st['watch_found'] = how, why
            save_state(task, st)
    return found


def cmd_watch(a):
    """Hands-off mode, after a task's merge: wait for what the merge started on the protected branch (its pipeline, the
    deployment to dev). When it fails: one re-run, one fast-lane fix, then the merge is reverted and the task set aside.
    The workflows of autonomy.watch_later aren't waited for: the watch of the next task looks at them, and this command, run
    again for a task they were left open for, waits for them (`auto` does that before the tests on dev and before it ends).

    Before: S6 is done.
    Changes: `watched` in the state file (ok, fixed or reverted); a fix and a revert are change requests of their own.
    Stops: always. The whole run stops (exit code 5) when the branch stays red after the revert, or was red before."""
    need_task(a.task)
    brief = _brief(f'{PLAN_ID}/{a.task}')
    plat = platform()
    if a.task in unchecked(brief, PLAN_ID):
        found = _look_back(plat, brief, wait=True)
        report(f'watch — {a.task}: what the last merges left running on {BASE} has finished.', found=found)
    st = need_state(a.task, 'S6')
    sha = (st.get('merged') or {}).get('commit') or _title_commit(f'{PLAN_ID}/{a.task}:')
    if not sha:
        _halt(a.task, f'its merge commit is not on {BASE}.')
    earlier = _look_back(plat, brief, wait=False, before=sha)
    runs = _waited_runs(plat, sha, _later())
    if _red(_results(runs)) and (_busy(runs) or unchecked(brief, PLAN_ID)):   # a repair needs the whole picture, the earlier merges first
        earlier += _look_back(plat, brief, wait=True, before=sha)
        runs = _waited_runs(plat, sha)
    how, found = _mend(plat, a.task, sha, runs)
    left = sorted({r['name'] for r in _busy(runs)}) if how == 'ok' and not found else []
    if left:
        _note_unchecked(brief, a.task, sha)
    s = load_state(a.task)
    s['watched'], s['watch_found'] = how, found
    save_state(a.task, s)
    note_clashes()
    report(f'watch — {a.task}: {BASE} is ' + {'ok': 'fine after its merge.', 'fixed': 'fine again after a fix.',
                                              'reverted': 'fine again: the merge is reverted.'}[how],
           found=found + earlier + [f'{n} is still running; the run looks at it later' for n in left])


# ---------------------------------------------------------------- devtest (a milestone's tests on dev)
def _dev_workflows():
    """[(workflow, inputs)] of autonomy.dev_tests: one mapping {workflow, inputs}, or a list of them."""
    d = AUTO.get('dev_tests') or []
    return [(x['workflow'], x.get('inputs') or {}) for x in ([d] if isinstance(d, dict) else d)]


def _code_since(sha):
    """Whether anything but records changed on the protected branch since `sha`."""
    out = sh(['git', 'diff', '--name-only', sha, f'{REMOTE}/{BASE}'], check=False)
    return out.returncode != 0 or any(not p.startswith('sdlc/') for p in out.stdout.split())


def awaited(plan, plan_path, ms, merged):
    """The agent tasks that a milestone's cases still need: a case that the milestone's report judges on dev has no result before
    the tasks that write and implement it are merged, so a round before that is bound to fail (L-093). Cases that a later
    milestone's task implements are judged there, and what a human's task brings is not waited for."""
    import build_acceptance as ba
    doc = ba.build(plan_path, ms, merged, [], None, {}, ROOT, {}, digest={})
    owners = case_owners(plan)
    need = {who.get(c['id']) for s in doc['stories'] for ac in s['acceptance_criteria'] for c in ac['cases']
            if c['result'] != 'later' and c.get('level') != 'manual' for who in owners}
    agents = {t['id'] for t in plan['tasks'] if t.get('executor') != 'human'}
    return sorted((need & agents) - set(merged) - dropped_tasks(ROOT, plan['id']), key=lambda t: int(t[5:]))


def _kept_runs(brief):
    """The ids of the last dev test runs when only records changed on the protected branch since, else None."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    kept = _auto_state(brief).get('dev_runs') or {}
    return kept['ids'] if kept.get('commit') and not _code_since(kept['commit']) else None


TURNS = 3   # how often a round of tests on dev starts when dev refuses the branch


def _bring_main(brief):
    """The protected branch into a parallel Brief's own, when it has moved: dev takes only a branch that holds all of it, and the
    local tests before this took their time. What stops that stops the caller too."""
    if main_news():
        progress(f'{MAIN} has moved: it comes into {BASE} before the tests on dev.')
        p = subprocess.run([sys.executable, RUN_PY, 'parallel', 'sync', brief], cwd=ROOT)
        if p.returncode != 0:
            sys.exit(p.returncode)


def _refused(plat, runs):
    """Whether dev refused a parallel Brief's branch: a run failed without any test result, and the protected branch has moved."""
    return any(r.get('conclusion') in RED and _accept_download(plat, str(r['id']), f"run {r['id']}")[1] for r in runs) and \
        bool(main_news())


def dev_runs(plat, brief, subject=PLAN_ID):
    """The dev test runs of the protected branch as it is now: the last ones when only records changed since, else new ones,
    started and waited for. A parallel Brief takes the protected branch in first, and again when dev refused it because that moved
    while the round waited for its turn (L-097). Returns [run_info], and keeps them for the next caller. `subject`: whose time it is."""
    kept = _kept_runs(brief)
    if kept is not None:
        return [plat.run_info(r) for r in kept]
    for turn in range(1, TURNS + 1):
        _bring_main(brief)
        head = sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip()
        out, refused = _dev_round(plat, subject)
        if not refused:
            break
        progress(f'Dev refused {BASE}, because {MAIN} moved while the round waited' + ('; it starts again.' if turn < TURNS else '.'))
    st = _auto_state(brief)
    st['dev_runs'] = {'commit': None if refused else head, 'ids': [r['id'] for r in out]}   # a refused round tested nothing
    _auto_save(brief, st)
    return out


def _dev_round(plat, subject):
    """One round: ([run_info], whether dev refused the branch)."""
    runs = [plat.start_run(wf, BASE, inputs) for wf, inputs in _dev_workflows()]
    out = []
    for r in runs:
        progress(f"Tests on dev started: {r.get('url')}")
        out.append(_finished(plat, r['id'], subject))
    if _refused(plat, out):
        return out, True
    again = [r for r in out if r.get('conclusion') in RED and _worth_a_rerun(plat, r)]
    if again:
        for r in again:
            progress(f"{r.get('url')} failed; its failed jobs run again once.")
            plat.rerun_run(r['id'])
        time.sleep(30)
        out = [_finished(plat, r['id'], subject) for r in out]
    return out, False


def _worth_a_rerun(plat, run):
    """Whether a failed dev test run gets its second attempt. A test or two that fail once aren't a defect yet, and a run without a
    failed test broke on something else; but a second attempt repeats every test of the failed job, and many failures at once are
    real (L-091), so above autonomy.dev_rerun_max failed tests they go straight to the fixes."""
    d, why = _accept_download(plat, str(run['id']), f"run {run['id']}")
    if why:
        return True
    n = len(failed_tests(d))
    if n <= int(AUTO.get('dev_rerun_max', 3)):
        return True
    progress(f"{run.get('url')} failed {n} tests: too many for chance, so it doesn't run again before the fixes.")
    return False


def failed_tests(folder):
    """The names of the tests that failed in a run's downloaded results (JUnit XML)."""
    out = set()
    for d, _, files in os.walk(folder):
        for f in files:
            if f.endswith('.xml'):
                try:
                    cases = ET.parse(os.path.join(d, f)).iter('testcase')
                except ET.ParseError:
                    continue
                out |= {(c.get('classname'), c.get('name')) for c in cases
                        if c.find('failure') is not None or c.find('error') is not None}
    return out


def _finished(plat, rid, subject):
    start = time.time()
    with still_running(f'the dev test run {rid}'):
        while True:
            info = plat.run_info(rid)
            if info.get('status') in ('completed', 'waiting'):   # waiting: only a deployment someone has to approve is left
                _timing(subject, 'dev_tests', info.get('name') or str(rid), time.time() - start, number=rid,
                        result='fail' if info.get('conclusion') in RED else 'pass')
                return info
            if time.time() - start > 2 * WATCH_S:
                raise RuntimeError(f"{info.get('url')} not finished after {2 * WATCH_S // 60} minutes")
            time.sleep(POLL_S)


def _dev_results(plat, runs, ms):
    """({case: its failing tests}, [cases without a result], [problems]) of a milestone in these runs."""
    usable, problems = [], []
    for r in runs:
        shutil.rmtree(os.path.join(ROOT, '.sdlc', 'acceptance', str(r['id'])), ignore_errors=True)   # an earlier attempt's
        d, why = _accept_download(plat, str(r['id']), f"run {r['id']}")
        if why:
            problems.append(why)
        else:
            usable.append({'id': r['id'], 'url': r.get('url'), 'workflow': r.get('name'), 'commit': r.get('head_sha') or '',
                           'conclusion': r.get('conclusion'), 'dir': d})
    if not usable:
        return {}, [], problems
    return (*_judged(usable, ms), problems)


def _judged(usable, ms):
    """({case: its failing tests}, [cases without a result]) of a milestone, or of several ("MS-1,MS-2"), in these downloaded results."""
    import build_acceptance as ba
    cases, merged = {}, merged_tasks()
    for m in ms.split(','):
        doc = ba.build(PLAN_PATH, m, merged, usable, None, {}, ROOT, {}, digest={})
        for c in (c for s in doc['stories'] for ac in s['acceptance_criteria'] for c in ac['cases']):
            if c['id'] not in cases or cases[c['id']]['result'] == 'later':   # a later milestone's case: that one judges it
                cases[c['id']] = c
    return ({i: c.get('failing_tests') or ['failed'] for i, c in cases.items() if c['result'] == 'fail'},
            sorted(i for i, c in cases.items() if c['result'] == 'not_run' and c.get('level') != 'manual'))


def _end(p):
    """End a process and what it started: its whole group, with a minute to clean up."""
    for sig in (signal.SIGTERM, signal.SIGKILL):
        try:
            os.killpg(p.pid, sig)
            p.wait(60)
            return
        except (ProcessLookupError, subprocess.TimeoutExpired):
            continue


NO_LOCAL_RESULT = 'no result: its test never ran in the local tests, or was skipped there'


def _dev_only(conf):
    """The cases (TST-nnn/TC-n.n.n) that the project says need the dev environment: the first word of each line of
    autonomy.local_tests.dev_only, a file of the project."""
    if not conf.get('dev_only'):
        return set()
    with open(os.path.join(ROOT, conf['dev_only']), encoding='utf-8') as f:
        return {line.split()[0] for line in f if line.strip() and not line.lstrip().startswith('#')}


def _without_local_result(conf, missing, built, owner):
    """Of the milestone's cases [missing] a result, the ones the local tests should have run: at a level of
    autonomy.local_tests.levels, their code merged, and not on the project's dev_only list. Without `levels`: none."""
    levels = conf.get('levels') or []
    if not levels or not missing:
        return []
    from build_acceptance import find_artifact
    tst = next(p['id'] for p in PLAN['parents'] if p['id'].startswith('TST-'))
    with open(find_artifact(ROOT, tst), encoding='utf-8') as f:
        level = {c['id']: c.get('level') for c in yaml.safe_load(f)['test_cases']}
    dev_only = _dev_only(conf)
    return [c for c in missing if level.get(c) in levels and owner.get(c) in built and f'{tst}/{c}' not in dev_only]


def _local_tests(ms):
    """Run autonomy.local_tests, the project's own command for the tests that need no dev environment, on the protected branch as it
    is now. Returns ({case of the milestone: its failing tests}, the end of the output, why it could not run or None). A case that
    should have run and has no result counts as failing (_without_local_result), unless the command could not run."""
    conf = AUTO['local_tests']
    _pull()
    if sh(['git', 'diff', '--quiet', f'{REMOTE}/{BASE}', '--', '.', ':(exclude)sdlc'], check=False).returncode != 0:
        return {}, '', f'this checkout is not {REMOTE}/{BASE} as it is now'
    folder = os.path.join(ROOT, '.sdlc', 'local-tests')
    shutil.rmtree(folder, ignore_errors=True)
    os.makedirs(folder)
    minutes, log = float(conf.get('minutes', 60)), os.path.join(ROOT, '.sdlc', 'local-tests.log')
    progress(f'Local tests before the tests on dev: {conf["cmd"]} (log: .sdlc/local-tests.log)')
    with machine_lock('local-tests', 'the local tests'):   # fixed ports and one emulator: one folder at a time
        return _run_local_tests(ms, conf, folder, minutes, log)


def _run_local_tests(ms, conf, folder, minutes, log):
    t0, late = time.time(), False
    with still_running('the local tests'), open(log, 'w', encoding='utf-8') as f:   # a file: a daemon it leaves can't block the run
        p = subprocess.Popen(conf['cmd'].replace('{results}', shlex.quote(folder)), shell=True, cwd=ROOT, stdin=subprocess.DEVNULL,
                             stdout=f, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            p.wait(minutes * 60)
        except subprocess.TimeoutExpired:
            late = True
        finally:   # also when the run itself is interrupted
            if p.poll() is None:
                _end(p)
    _timing(f'{PLAN_ID}/{ms}', 'local_check', 'local tests', time.time() - t0, result='pass' if p.returncode == 0 and not late else 'fail')
    out = open(log, encoding='utf-8', errors='replace').read()[-20000:]
    if p.returncode == 0 and not late and not conf.get('levels'):
        return {}, out, None
    try:
        failing, missing = _judged([{'id': 'local', 'url': 'local', 'workflow': 'local', 'commit': '', 'conclusion': 'failure', 'dir': folder}], ms)
        built, owner = merged_tasks(), case_owners(PLAN)[0]
        failing = {c: t for c, t in failing.items() if owner.get(c) in built}   # a case without its code yet may fail
        others = failed_tests(folder)
        if not late and (p.returncode == 0 or (p.returncode == 1 and (failing or others))):   # it ran: a missing result is a finding
            silent = _without_local_result(conf, missing, built, owner)
            if silent:
                progress(f"Local tests: no result for {', '.join(silent)}.")
            failing.update({c: [NO_LOCAL_RESULT] for c in silent})
    except ET.ParseError as e:   # cut off while it wrote
        return {}, out, f'its results cannot be read ({e})'
    except OSError as e:
        return {}, out, f'autonomy.local_tests.dev_only cannot be read ({e})'
    if failing:
        return failing, out, None
    if p.returncode == 0 and not late:
        return {}, out, None
    if late:
        return {}, out, f'not finished after {minutes:g} minutes'
    if others:
        progress(f"Local tests: {len(others)} failed, none of them of a case of {ms}.")
        return {}, out, None
    return {}, out, f'exit code {p.returncode} without a failed test: ' + ' '.join(out.split())[-200:]


def cmd_devtest(a):
    """Hands-off mode, once a milestone's tasks are merged or set aside: run its tests on dev (autonomy.dev_tests), have failing
    cases fixed through the fast lane, at most two rounds, and keep the result for the end of the run. With autonomy.local_tests the
    project's local tests come first, each time: what fails there is fixed in the same way, at most twice, and the tests on dev
    start only when no case of the milestone fails there or, with local_tests.levels, stays without a result. Local tests that can't run
    hold nothing up; --skip-local leaves them out. Several milestones ("MS-1,MS-2"; autonomy.dev_tests_at: end) share one round.

    Changes: the fixes, each a change request of its own; the milestone's result in the run's local state and the digest.
    Stops: always, with exit code 0 also when cases still fail: the human sees them at the end."""
    mss = a.milestone.split(',')
    unknown = [m for m in mss if m not in {x['id'] for x in PLAN.get('milestones') or []}]
    if unknown:
        report(f"nothing: {', '.join(unknown)} is not a milestone of {PLAN_ID}.", ok=False)
    brief = _brief(PLAN_ID)
    if not _dev_workflows():
        report('nothing: autonomy.dev_tests names no workflow (sdlc/run.yaml).', ok=False)
    plat, owner = platform(), case_owners(PLAN)[0]
    log, fixes, notes = _log(a.milestone), [], []
    runs, failing, missing, problems, held = [], {}, [], [], None

    def fix(where, logs):
        """One fast-lane change per task whose cases fail; whether any was merged."""
        merged, by_task, mended = merged_tasks(), {}, False
        for c in failing:
            if owner.get(c) in merged:
                by_task.setdefault(owner[c], []).append(c)
        for task, cases in by_task.items():
            comps = sorted(set(TASKS[task].get('components') or []) | {'acceptance_tests'})
            fid, why = repair(task, f'These cases of {task} fail {where}:\n' +
                              '\n'.join(f"- {c}: {'; '.join(failing[c])}" for c in cases) + f'\n\n{logs}',
                              'find out whether the code or the test is wrong against the approved case, and fix that one; a test '
                              'may never check less than its case. A case without a result was never run: make the local tests run it, '
                              'for example by giving them what it needs. Only a case that checks something the dev environment alone '
                              'has may go on the list autonomy.local_tests.dev_only, with the reason', comps, log)
            fixes.extend([fid] if fid else [])
            notes.extend(why)
            mended = mended or bool(fid)
        _pull()
        return mended

    def settled():
        try:
            _settled(plat, sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip())   # dev has the fixes before it is tested
        except RuntimeError as e:
            notes.append(str(e))

    local_fixes, fixed = 0, False
    for rnd in range(3):
        try:
            while AUTO.get('local_tests') and not a.skip_local and _kept_runs(brief) is None:
                failing, out, why = _local_tests(a.milestone)
                if why:
                    notes.append(f'the local tests could not run, so the tests on dev went ahead without them: {why}')
                if not failing:
                    break
                sha = sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip()
                if local_fixes == 2 or not fix(f'in the local tests, on {BASE} at {sha[:7]}', out):
                    held = sha
                    break
                local_fixes, fixed = local_fixes + 1, True
            if held:
                problems = ['the tests on dev were not started: these cases already fail, or have no result, in the local tests']
                break
            if fixed:
                settled()
            runs = dev_runs(plat, brief, f'{PLAN_ID}/{a.milestone}')
            failing, missing, problems = _dev_results(plat, runs, a.milestone)
        except (RuntimeError, subprocess.SubprocessError, OSError) as e:   # no result is a result: the run goes on without it
            problems = [f'the tests on dev could not be run: {e}']
            break
        if rnd == 2 or not any(owner.get(c) in merged_tasks() for c in failing):
            break
        logs = '\n\n'.join(plat.run_logs(r['id']) for r in runs if r.get('conclusion') in RED)[-20000:]
        if not fix(f"on dev, on {BASE} at {(runs[0].get('head_sha') or '')[:7]}", logs):
            break
        fixed = True
    urls = [r.get('url') for r in runs]
    st = _auto_state(brief)
    main = sh(['git', 'rev-parse', f'{REMOTE}/{MAIN}']).stdout.strip()
    refused = bool(runs) and not (st.get('dev_runs') or {}).get('commit')
    sha = (st.get('dev_runs') or {}).get('commit') if runs else sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip()
    done, entries, bad = merged_tasks(), [], []
    for m in mss:
        of = lambda c: len(mss) == 1 or TASKS.get(owner.get(c), {}).get('milestone', m) == m
        fails, silent = sorted(c for c in failing if of(c)), [c for c in missing if of(c)]
        before = (st.get('milestones') or {}).get(m)
        st.setdefault('milestones', {})[m] = {
            'sha': sha, 'runs': urls, 'failing': fails, 'not_run': silent, 'problems': problems, 'fixes': fixes, 'at': _now(),
            **({'held': held} if held else {}),
            **({'refused': (before or {}).get('refused', 0) + 1} if refused else {}),
            **({'again': {main: (before.get('again') or {}).get(main, 0) + 1}} if BASE != MAIN and before else {}),
            'merged': sorted(t for t in done if TASKS.get(t, {}).get('milestone') == m)}
        its = [f"{c} fails: {'; '.join(failing[c])}" for c in fails] + ([f"no result: {', '.join(silent)}"] if silent else [])
        bad += its
        entries.append({'kind': 'dev_tests', 'subject': f'{PLAN_ID}/{m}', 'link': urls[0] if urls else None,
                        **({'risk': 'failing tests'} if its or problems else {}),
                        'text': (f'{m} on dev: ' + ('; '.join(its + problems) if its or problems else 'every case passes') +
                                 (f". Fixed on the way: {', '.join(fixes)}" if fixes else ''))})
    bad += problems
    _auto_save(brief, st)
    pend_digest(brief, entries)
    report(f"devtest — {a.milestone}: " + ('every case passes on dev.' if not bad else 'not everything passes; it is in the digest.'),
           found=bad + notes + urls + ([f"fixed by {', '.join(fixes)}"] if fixes else []))


# ---------------------------------------------------------------- the digest on the protected branch
def digest_change(brief, mutate, what, why):
    """Change the Brief's digest on the protected branch in one change request: the entries waiting in the run's local state,
    then `mutate(digest)`. Returns (merge commit, the change request)."""
    rel = os.path.join('sdlc', 'autonomy', f'{brief}.yaml')
    branch = f"digest/{brief}-{datetime.datetime.now():%Y%m%d-%H%M%S}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    waiting = pending_digest(brief)
    _digest_add(wt, brief, waiting)
    path = os.path.join(wt, rel)
    d = (yaml.safe_load(open(path, encoding='utf-8')) if os.path.isfile(path) else None) or \
        {'id': f'DIG-{brief}', 'type': 'autonomy_digest', 'brief': brief, 'entries': []}
    if mutate:
        mutate(d)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        f.write(DIGEST_HEADER + yaml.safe_dump(d, sort_keys=False, allow_unicode=True, width=120))
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Digest {brief}: {what}', '-m', why], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    plat = platform()
    body = write_tmp(f'{why}\n\nOpened by `sdlc/run`.\n')
    cr = plat.open_change_request(branch, BASE, f'Digest {brief}: {what}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Digest {brief}: {what} (#{cr['number']})", wt, f'digest — {brief}', f'sdlc/run digest {brief}')
    drop_pending(brief, waiting)
    sh(['git', 'branch', '-D', branch], check=False)
    _pull()
    return sha, cr


def _digest_entries(brief):
    p = os.path.join(ROOT, 'sdlc', 'autonomy', f'{brief}.yaml')
    return ((yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}).get('entries') or []


def _to_rework(brief):
    """Overturned decisions about work that is merged already, which no change has followed yet."""
    return [e for e in _digest_entries(brief) if e.get('status') == 'overturned' and not e.get('reworked') and
            (e.get('task') or re.search(r'/TASK-\d+$', str(e.get('subject'))))]


def cmd_rework(a):
    """Hands-off mode, after the digest: each decision the human overturned becomes a fast-lane change with their answer, under
    the same rules as the run itself. What it changed comes back as new digest entries.

    Changes: one change request per overturned decision, then one that notes them in the digest.
    Stops: always; with exit code 1 when one of them could not be made."""
    if _brief(a.brief) != a.brief:
        report(f'nothing: give the Brief, not {a.brief}.', ok=False)
    todo = _to_rework(a.brief)
    if not todo:
        report(f'nothing: no overturned decision of {a.brief} waits for a change.', ok=False)
    log, made, failed = _log('rework'), {}, []
    for e in todo:
        task = e.get('task') or str(e['subject']).split('/')[-1]
        if task not in TASKS:
            failed.append(f"{e['id']}: {task} is not in {PLAN_ID}")
            continue
        fid, why = repair(task, f"The human read what agents decided in this Brief and overturned {e['id']} ({e['kind']}, {e['subject']}):"
                          f"\n{e.get('text')}\n{e.get('link') or ''}\n\nTheir answer: {e.get('answer')}",
                          str(e.get('answer')), sorted(set(TASKS[task].get('components') or []) | {'acceptance_tests'}), log)
        if fid:
            made[e['id']] = fid
        else:
            failed += [f"{e['id']}: no agent could make this change"] + why
        _pull()
    if made:
        def note(d):
            for e in d['entries']:
                if e['id'] in made:
                    e['reworked'] = made[e['id']]
        digest_change(a.brief, note, f"{', '.join(made)} reworked", 'The changes that follow the overturned decisions: ' +
                      ', '.join(f'{k} by {v}' for k, v in made.items()) + '.')
        st = _auto_state(a.brief)
        st['milestones'] = {}   # the code changed: its tests on dev run again
        _auto_save(a.brief, st)
    report(f"rework — {a.brief}: {len(made)} of {len(todo)} overturned decision(s) changed.",
           found=[f'{k}: {v}' for k, v in made.items()] + failed,
           nxt=(f'for what no agent could change: a fast-lane record of your own (`sdlc/run flc FLC-nnn`), then `sdlc/run digest '
                f'{a.brief} --reworked D-n=FLC-nnn`') if failed else None, ok=not failed)


# ---------------------------------------------------------------- aside (the human's word on a task set aside)
def _dependents(tasks, task, merged):
    """The unmerged tasks that can't be done without `task`."""
    out, todo = [], [task]
    while todo:
        d = todo.pop()
        for t in tasks.values():
            if d in (t.get('depends_on') or []) and t['id'] not in merged and t['id'] not in out:
                out.append(t['id'])
                todo.append(t['id'])
    return sorted(out, key=lambda x: int(x[5:]))


def _forget(task, plat):
    """Drop what a task left behind (its open change request, branch, worktree and state), so that it can start anew."""
    st = load_state(task) or {}
    if st.get('change_request') and not plat.get_change_request(st['change_request']['number'])['merged']:
        plat.close_change_request(st['change_request']['number'])
    if st.get('branch'):
        drop_worktree(st['worktree'], st['branch'])
        sh(['git', 'branch', '-D', st['branch']], check=False)
        sh(['git', 'push', '--quiet', REMOTE, '--delete', st['branch']], check=False)
    keep = os.path.join(STATE_DIR, f"{PLAN_ID}-{task}.old-{datetime.datetime.now():%Y%m%d-%H%M%S}")
    for p in glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.*')):
        if os.path.isfile(p):
            os.makedirs(keep, exist_ok=True)
            shutil.move(p, keep)


def cmd_aside(a):
    """Hands-off mode: your decision on a task the run set aside. Without an option it shows why, and what you can do.

    --answer / --message: the task goes on with your answer. --retry: it starts anew with fresh agents. --mine: you do it
    yourself; the run waits for a merged change request titled "PLAN-nnn/TASK-n: …". --drop: it isn't done in this Brief,
    nor are the unmerged tasks that depend on it; the digest and the acceptance report say so. With autonomy.second_try the run
    itself uses --retry --by-agent, once per task, unless only you can decide what stopped it."""
    need_task(a.task)
    brief = _brief(PLAN_ID)
    e = tasks_aside(brief).get(a.task)
    if not e:
        report(f'nothing: {a.task} is not set aside.', ok=False)
    told = bool(a.answer or a.message)
    if sum(map(bool, (told, a.retry, a.mine, a.drop))) > 1:
        report('nothing: choose one of --answer/--message, --retry, --mine and --drop.', ok=False)
    after = _dependents(TASKS, a.task, merged_tasks())
    if not (told or a.retry or a.mine or a.drop):
        report(f"{a.task} ({TASKS[a.task]['title']}) is set aside: {e['reason']}",
               found=e.get('found', []) + ([e['url']] if e.get('url') else []) +
               ([f"tasks that wait for it: {', '.join(after)}"] if after else []),
               nxt=f'`sdlc/run aside {a.task}` with --answer "Q-…: …" (or --message FILE), --retry, --mine or --drop', waiting='your decision')
    if a.mine:
        st = _auto_state(brief)
        st['aside'][f'{PLAN_ID}/{a.task}']['mine'] = True
        _auto_save(brief, st)
        report(f'{a.task} is yours.', nxt=f'merge your change request with the title "{PLAN_ID}/{a.task}: {TASKS[a.task]["title"]}", '
               f'then `sdlc/run auto {brief}`', waiting='your change')
    plat = platform()
    if getattr(a, 'by_agent', False):   # the run itself, at its end: once per task, with what stopped it in the new agent's packet
        st = _auto_state(brief)
        st.setdefault('tried_again', []).append(f'{PLAN_ID}/{a.task}')
        _auto_save(brief, st)
        decided = (load_state(a.task) or {}).get('decided') or []
        os.makedirs(os.path.dirname(second_notes(a.task)), exist_ok=True)
        with open(second_notes(a.task), 'w', encoding='utf-8') as f:
            f.write(f"## Earlier tries at this task were given up\n\nIt was set aside: {e['reason']}\n\n" + ''.join(f'- {x}\n' for x in e.get('found') or []) +
                    "\nNothing of them is merged. Start fresh from the protected branch and take another approach where the old one was the cause. "
                    "Where something is open, make your best guess inside the approved documents, say so in your hand-over, and go on.\n" +
                    ''.join(f"\nDecided for this task already (apply it): {d['question']}: {d['answer']}\n" for d in decided))
        pend_digest(brief, [{'kind': 'second_try', 'subject': f'{PLAN_ID}/{a.task}', 'link': e.get('url'),
                             'text': f"{a.task} was set aside ({e['reason']}) and started once more without you"}])
    elif a.retry and os.path.isfile(second_notes(a.task)):
        os.remove(second_notes(a.task))
    if a.drop:
        gone = [a.task] + after
        print(''.join(f"  {t}: {TASKS[t]['title']}\n" for t in gone))
        if input(f"Leave {'these' if len(gone) > 1 else 'this'} out of {brief}? [y/N] ").strip().lower() != 'y':
            report('nothing: not dropped.', ok=False)
        who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')

        def note(d):
            for t in gone:
                n = max([int(str(x.get('id', 'D-0'))[2:]) for x in d['entries']] or [0]) + 1
                d['entries'].append({'id': f'D-{n}', 'at': _now(), 'kind': 'dropped', 'subject': f'{PLAN_ID}/{t}', 'link': None,
                                     'text': f"{TASKS[t]['title']}: left out of this Brief. {e['reason'] if t == a.task else f'It depends on {a.task}.'}",
                                     'status': 'confirmed', 'by': who, 'decided_at': _now()})
        digest_change(brief, note, f"drop {', '.join(gone)}", f"**{who}** leaves {', '.join(gone)} out of {brief}.")
        for t in gone:
            _forget(t, plat)
            _unset_aside(t)
        report(f"{', '.join(gone)} dropped from {brief}.", nxt=f'`sdlc/run auto {brief}`')
    st = load_state(a.task)
    if not told or not st or 'S6' in st['steps']:
        _forget(a.task, plat)
        _unset_aside(a.task)
        report(f'{a.task} starts anew with the next run.', found=['your answer was not kept: the task has no agent left to send it to']
               if told else None, nxt=f'`sdlc/run auto {brief}`')
    st['auto'] = {'picks': 0, 'pipeline_fixes': 0, 'reruns': 0}
    save_state(a.task, st)
    _unset_aside(a.task)
    args = ['task', a.task] + [y for x in a.answer or [] for y in ('--answer', x)] + (['--message', a.message] if a.message else [])
    print(f"{a.task} goes on with your answer: sdlc/run {' '.join(map(shlex.quote, args))}", flush=True)
    os.execv(sys.executable, [sys.executable, RUN_PY, *args])


# ---------------------------------------------------------------- signoff (one for the Brief)
def _accepted(plan, ms):
    p = os.path.join(ROOT, 'sdlc', 'releases', f"ACC-{plan['id'][5:]}-{ms}.yaml")
    d = yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None
    return ((d or {}).get('pm_signoff') or {}).get('decision') == 'accepted' and \
        sh(['git', 'ls-files', '--error-unmatch', p], check=False).returncode == 0


def cmd_signoff(a):
    """Hands-off mode, the end of the Brief: the final human tasks, each confirmed as always, `cleanup`, then one sign-off that
    accepts every milestone.

    Before: every agent task is merged or dropped, and no digest entry waits.
    Changes: the confirm records and the milestones' acceptance reports, each in its own change request; what the tasks left in
    this checkout goes.
    Stops: when an item isn't confirmed, a report has a blocker, or you don't sign off."""
    if _brief(a.brief) != a.brief:
        report(f'nothing: give the Brief, not {a.brief}.', ok=False)
    merged, dropped = merged_tasks(), dropped_tasks(ROOT, PLAN_ID)
    final = setup_and_final(PLAN)[1]
    left = [t for t in TASKS if t not in merged and t not in dropped and t not in final]
    waits = _digest_count(a.brief) + len(pending_digest(a.brief))
    if left or waits:
        report(f'nothing: {a.brief} is not ready for its sign-off.',
               found=([f"not merged: {', '.join(left)}"] if left else []) + ([f'{waits} digest entries to confirm'] if waits else []),
               nxt=f'`sdlc/run auto {a.brief}` says what is next', ok=False)
    if not a.clients:
        report('nothing: say where you tried the demo: `--clients web,android,ios` (any of them).', ok=False)
    for t in final:
        if t not in merged and subprocess.run([sys.executable, RUN_PY, 'confirm', t], cwd=ROOT).returncode != 0:
            report(f'signoff — {a.brief}: {t} is not confirmed.', nxt=f'finish it, then `sdlc/run signoff {a.brief}` again', ok=False)
    if subprocess.run([sys.executable, RUN_PY, 'cleanup'], cwd=ROOT).returncode != 0:   # missing records first: the reports count them
        report(f'signoff — {a.brief}: the cleanup did not finish (see above).', nxt=f'`sdlc/run signoff {a.brief}` again', ok=False)
    todo = [m for m in PLAN.get('milestones') or [] if not _accepted(PLAN, m['id'])]
    for m in todo:
        print(f"  {m['id']} {m.get('name', '')}: {m.get('goal', '')}")
    if todo and input(f"\nYou tried the demo of all of this on {a.clients}, and it is what {a.brief} asked for. Sign it off? [y/N] ")\
            .strip().lower() != 'y':
        report(f'nothing: {a.brief} is not signed off.', nxt='an objection is a fast-lane change, or a new Change proposal version', ok=False)
    for m in todo:
        args = ['accept', m['id'], '--signoff', '--yes', '--clients', a.clients] + (['--notes', a.notes] if a.notes else [])
        if subprocess.run([sys.executable, RUN_PY, *args], cwd=ROOT).returncode != 0:
            report(f"signoff — {a.brief}: {m['id']} could not be accepted (see above).", nxt=f'`sdlc/run signoff {a.brief}` again once it is '
                   f'settled; the milestones before it stay accepted', ok=False)
        _pull()
    report(f'{a.brief} is signed off: every milestone of {PLAN_ID} is accepted.', nxt=f'`sdlc/run auto {a.brief}` (consolidation)')


# ---------------------------------------------------------------- production without a human (autonomy.auto_release)
def unfit_for_production(plan, state, merged, dropped):
    """Why a Brief may not go to production by itself, [] when it may: everything was built, and every milestone's cases passed on
    dev, with the code as it is now on a parallel Brief's branch. On the protected branch the run that deploys tests again itself."""
    out = [f"{t} is left out of the Brief" for t in sorted(dropped)]
    for m in plan.get('milestones') or []:
        if _accepted(plan, m['id']) or not any(t['milestone'] == m['id'] and t.get('executor') != 'human' for t in plan['tasks']):
            continue
        r = (state.get('milestones') or {}).get(m['id'])
        if not r or not r.get('sha') or not r.get('runs'):
            out.append(f"{m['id']} was not tested on dev")
        elif r.get('failing') or r.get('not_run') or r.get('problems') or r.get('held') or r.get('refused'):
            out.append(f"{m['id']}: not every case passes on dev")
        elif BASE != MAIN and _code_since(r['sha']):
            out.append(f"{m['id']} was not tested on dev with the code as it is now")
    left = [t['id'] for t in plan['tasks'] if t.get('executor') != 'human' and t['id'] not in merged and t['id'] not in dropped]
    return out + ([f"not merged: {', '.join(left)}"] if left else [])


def cmd_golive(a):
    """Hands-off mode with autonomy.auto_release: start the project's own workflow that tests on dev and then deploys to production,
    on the protected branch, and wait for it. A run with a test or two that fail gets its failed jobs once more; anything else is yours.

    Before: every agent task is merged and every milestone's cases passed on dev; a parallel Brief has landed.
    Changes: production, through that workflow; the result in the run's local state and the digest.
    Stops: when the Brief is not fit for it, the platform asks a person to approve the deployment, or it fails."""
    conf, go = AUTO.get('auto_release') if fast(a.brief) else None, f'`sdlc/run auto {a.brief}`'
    if not conf or not hands_off_for(a.brief) or _brief(PLAN_ID) != a.brief:
        report(f'nothing: {a.brief} does not go to production by itself: that takes `pace: fast` in the Brief and autonomy.auto_release in '
               f'sdlc/run.yaml.', ok=False)
    if BASE != MAIN:
        report(f'nothing: {a.brief} is not on {MAIN} yet.', nxt=go, ok=False)
    _pull()
    state = _auto_state(a.brief)
    why = unfit_for_production(PLAN, state, merged_tasks(), dropped_tasks(ROOT, PLAN_ID))
    if why:
        report(f'nothing: {a.brief} does not go to production by itself.', found=why, nxt=go, ok=False)
    plat, last = platform(), state.get('released') or {}
    if last.get('conclusion') == 'success':
        report(f"nothing: {a.brief} is in production already ({last.get('url')}).", nxt=go)

    def keep(r):
        st = _auto_state(a.brief)
        st['released'] = {'id': r['id'], 'url': r.get('url'), 'sha': r.get('head_sha'), 'at': _now(),
                          'conclusion': r.get('conclusion') if r.get('status') == 'completed' else None}
        _auto_save(a.brief, st)

    if last and not last.get('conclusion'):   # interrupted, or it waited for an approval: the same run, never a second one
        r = plat.run_info(last['id'])
    else:
        r = plat.start_run(conf['workflow'], MAIN, conf.get('inputs') or {})
    keep(r)
    progress(f"Tests on dev, then production: {r.get('url')}")
    subject = f'{PLAN_ID}/production'
    r = _finished(plat, r['id'], subject)
    if r.get('status') == 'completed' and r.get('conclusion') in RED:
        d, none = _accept_download(plat, str(r['id']), f"run {r['id']}")
        if not none and 0 < len(failed_tests(d)) <= int(AUTO.get('dev_rerun_max', 3)):
            progress(f"{r.get('url')} failed a test or two; its failed jobs run again once.")
            plat.rerun_run(r['id'])
            time.sleep(30)
            r = _finished(plat, r['id'], subject)
    keep(r)
    if r.get('status') != 'completed':
        report(f'golive — {a.brief}: the tests passed; the deployment to production waits for an approval on the platform.',
               found=[r.get('url')], nxt=f'approve it there; then {go}', ok=False)
    if r.get('conclusion') != 'success':
        report(f"golive — {a.brief}: not in production: the run ended with {r.get('conclusion')}.", found=[r.get('url')],
               nxt=f'look at the run; then `sdlc/run golive {a.brief}`', ok=False)
    pend_digest(a.brief, [{'kind': 'production', 'subject': PLAN_ID, 'link': r.get('url'), 'risk': 'production',
                           'text': f"{a.brief} went to production by itself, at {(r.get('head_sha') or '')[:7]}: every milestone had passed on "
                                   f'dev, and the same run tested it again before it deployed'}])
    report(f"golive — {a.brief} is in production.", found=[r.get('url')], nxt=go)


# ---------------------------------------------------------------- what comes next in a hands-off run
RETESTS = 3


def _retest(state, plan, order):
    """The first milestone whose code changed since its tests on dev, for a Brief that is about to land; with autonomy.dev_tests_at:
    end all of them ("MS-1,MS-2"), which share one round. A repair during one
    milestone's tests asks for the others again, so at most RETESTS times for each state of the protected branch."""
    if not AUTO.get('dev_tests'):
        return None
    main, found = sh(['git', 'rev-parse', f'{REMOTE}/{MAIN}']).stdout.strip(), []
    for m in order:
        r = (state.get('milestones') or {}).get(m)
        if r and not _accepted(plan, m) and (not r.get('sha') or _code_since(r['sha'])) and (r.get('again') or {}).get(main, 0) < RETESTS:
            found.append(m)
    return (','.join(found) if _one_round(plan['id']) else found[0]) if found else None


def _one_round(pid):
    """Whether the tests on dev run once for all milestones, after the last task (the fast pace, or autonomy.dev_tests_at: end;
    L-103)."""
    return AUTO.get('dev_tests_at') == 'end' or fast(pid)


def hands_off_next(brief, pid, plan, merged, wave_of, env):
    """What `auto` does next for the Plan of a hands-off Brief, in the form _auto_next gives it; None once every milestone is
    accepted. Setup by the human, then the agents' tasks and each milestone's tests on dev, then the human's part: what was set
    aside, the digest, the demo and one sign-off."""
    tasks = {t['id']: t for t in plan['tasks']}
    prefix = ' '.join(f'{k}={v}' for k, v in env.items()) + ' '
    go = f'`sdlc/run auto {brief}`'
    setup, final = setup_and_final(plan)
    left = [t for t in setup if t not in merged]
    if left:
        folder = os.path.relpath(os.path.join(os.path.dirname(os.path.join(ROOT, env['SDLC_PLAN'])), 'runbooks'), ROOT)
        return ('stop', f'the setup is yours, all of it now; after it the agents work alone: {", ".join(left)}.',
                [f"{t}: {tasks[t]['title']} — " + (f'{folder}/{t}.md' if os.path.isfile(os.path.join(ROOT, folder, f'{t}.md')) else
                                                   'no runbook; its definition of done says what to do') for t in left],
                f'do them in this order; after each one `{prefix}sdlc/run confirm TASK-n` (it checks what it can itself); then {go}')
    state = _auto_state(brief)
    aside = {k.split('/')[1]: v for k, v in (state.get('aside') or {}).items() if k.startswith(f'{pid}/')
             and k.split('/')[1] not in merged}
    dropped = dropped_tasks(ROOT, pid)
    stuck = set(aside) | dropped
    for t in list(aside) + list(dropped):
        stuck |= set(_dependents(tasks, t, merged))
    todo = [t for t in tasks if tasks[t].get('executor') != 'human' and t not in merged and t not in stuck]
    ready = [t for t in todo if all(d in merged for d in tasks[t].get('depends_on') or [])]
    if todo and not ready:
        return ('stop', f"{pid}: no task can start: {', '.join(todo)} wait for tasks that are neither merged nor set aside.", [],
                f'look at their `depends_on` in the Plan; then {go}')
    order = [m['id'] for m in plan.get('milestones') or []]
    open_ = list(unchecked(brief, pid))   # what the last merges left running (autonomy.watch_later): settled before it is built on
    look = ('run', f'{pid}: what the last merges left running on {BASE}', ['watch', open_[-1]], {}, env) if open_ else None
    news = main_news()   # a parallel Brief: what others brought to the protected branch comes in before more is built on it
    bring = ('run', f'{brief}: bring {MAIN} into {BASE}', ['parallel', 'sync', brief], {}, env) if news else None
    if not todo and (AUTO.get('second_try') or fast(pid)):   # before anyone is asked, and before the tests that need these tasks (L-103)
        for t, e in aside.items():
            if t not in dropped and not e.get('mine') and not e.get('yours') and f'{pid}/{t}' not in (state.get('tried_again') or []):
                return look or ('run', f"{pid}: {t} starts once more: {e['reason'][:120]}", ['aside', t, '--retry', '--by-agent'], {}, env)
    untested, due = [], []
    if AUTO.get('dev_tests') and not (_one_round(pid) and todo):   # a milestone whose tasks are all settled is tested before more is built on it
        for m in order:
            mine = sorted(t for t in merged if tasks.get(t, {}).get('milestone') == m)
            built = [t for t in mine if tasks[t].get('executor') != 'human']
            last = (state.get('milestones') or {}).get(m, {})
            again = last.get('held') and not ready and _code_since(last['held'])   # failed in the local tests: once more at the end
            again = again or 0 < last.get('refused', 0) < TURNS   # dev never tested it
            if built and not any(tasks[t].get('milestone') == m for t in todo) and (last.get('merged') != mine or again) \
                    and not _accepted(plan, m):
                need = awaited(plan, os.path.join(ROOT, env['SDLC_PLAN']), m, merged)
                if need:   # set aside, or behind a task that is: its round comes once they are merged or dropped
                    untested.append(f"{m} is not tested on dev yet: its cases need {', '.join(need)}")
                    continue
                due.append(m)
                if not _one_round(pid):
                    break
    if due:
        return look or bring or ('run', f"{pid}/{','.join(due)}: tests on dev", ['devtest', ','.join(due)], {}, env)
    if ready and news == 'code':
        return look or bring
    if ready:
        m = min((tasks[t].get('milestone') for t in ready), key=lambda x: order.index(x) if x in order else 99)
        these = [t for t in ready if tasks[t].get('milestone') == m]
        n = min(wave_of(t) for t in these)
        these = sorted((t for t in these if wave_of(t) == n), key=lambda x: int(x[5:]))
        return ('run', f"{pid}/{m}: wave {n} ({', '.join(these)})", ['wave', str(n), '--tasks', ','.join(these)], {}, env)
    if look:
        return look
    waiting = {t: e for t, e in aside.items() if not e.get('mine') and t not in dropped}
    if waiting:
        return ('stop', f"the agents are done; {len(waiting)} task(s) were set aside for you: {', '.join(waiting)}.",
                [f"{t} {tasks[t]['title']}: {e['reason']}" + (f" [{e['url']}]" if e.get('url') else '') for t, e in waiting.items()] +
                [f'waits for them: {t}' for t in sorted(stuck - set(aside) - dropped)] + untested,
                f'`{prefix}sdlc/run aside TASK-n` shows the details; then with --answer "Q-…: …", --retry, --mine or --drop; then {go}')
    mine = [t for t in aside if aside[t].get('mine') and t not in dropped]
    if mine:
        return ('stop', f"you took over {', '.join(mine)}, not merged yet.", untested,
                f'merge each with the title "{pid}/TASK-n: <title>"; then {go}')
    if BASE != MAIN:   # it lands as it was tested: with all of the protected branch in it
        if bring:
            return bring
        again = _retest(state, plan, order)
        if again:
            return ('run', f'{pid}/{again}: tests on dev again, the code has changed since', ['devtest', again], {}, env)
    if pending_digest(brief):
        return ('run', 'write the digest', ['digest', brief, '--flush'], {})
    released, alone = state.get('released') or {}, AUTO.get('auto_release') and fast(pid)   # a standard Brief always waits for the human
    if alone and not released.get('conclusion') and not _to_rework(brief) and not all(_accepted(plan, m) for m in order) \
            and not unfit_for_production(plan, state, merged, dropped):   # the digest is read afterwards
        if BASE != MAIN:
            return ('run', f'{brief} passes on dev: into {MAIN}', ['parallel', 'land', '--by-agent'], {}, env)
        return ('run', f'{brief} to production', ['golive', brief], {}, env)
    if alone and released.get('conclusion') not in (None, 'success'):
        return ('stop', f"{brief} is not in production: the run ended with {released['conclusion']}.", [released.get('url')],
                f'look at the run; then `{prefix}sdlc/run golive {brief}`; then {go}')
    live = released.get('conclusion') == 'success'
    waits = _digest_count(brief)
    if waits:
        risky = [e for e in _digest_entries(brief) if e.get('status') == 'to_confirm' and e.get('risk')]
        return ('stop', f"{'it is in production' if live else 'everything is built'}; {waits} decision(s) wait for your approval, {len(risky)} of them to read one by one.",
                [f"{e['id']} [{e['risk']}] {e['subject']}: {str(e.get('text'))[:200]}" for e in risky],
                f'`sdlc/run digest {brief} --review`; then {go}')
    if _to_rework(brief):
        return ('run', 'change what you overturned', ['rework', brief], {}, env)
    if all(_accepted(plan, m) for m in order):
        return None
    results = [f"{m} on dev: " + ('every case passes' if not (r.get('failing') or r.get('not_run') or r.get('problems')) else
                                  ', '.join([f'{c} fails' for c in r['failing']] + [f'{c} has no result' for c in r['not_run']] + r['problems']))
               for m, r in (state.get('milestones') or {}).items()]
    if BASE != MAIN:
        return ('stop', f'{brief} is finished on {BASE}; it goes into {MAIN} with your word.', results + untested +
                [f'{m} was not tested on dev with the code as it is now' for m, r in (state.get('milestones') or {}).items()
                 if not r.get('sha') or _code_since(r['sha'])],
                f'`{prefix}{LAND}`; then {go} for the demo, the production deployment and the sign-off')
    demo = os.path.join(os.path.dirname(env['SDLC_PLAN']), 'runbooks', 'acceptance-demo.md')
    ends = [t for t in final if t not in merged and t not in dropped]
    return ('stop', f"{brief} waits for its last step, yours: " + ('the final checks and the sign-off; it is in production.' if live else
                                                                'the demo, the production deployment and the sign-off.'),
            results + ([f'demo on dev: {demo}'] if os.path.isfile(os.path.join(ROOT, demo)) else ['demo on dev: no runbook']) +
            ([f"in production: {released.get('url')}"] if live else [f"production deployment: {AUTO['prod_deploy']}"] if AUTO.get('prod_deploy') else []) +
            [f"final check {t}: {tasks[t]['title']}" for t in ends],
            f"{'try it' if live else 'try the demo, deploy to production'} and do the final checks; then `{prefix}sdlc/run signoff {brief} --clients web,android,ios`")
