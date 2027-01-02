"""sdlc/run's task steps S1–S7 (sdlc/tools/run.py): status, start, implement, pr, adopt, review, fix, merge, records and
rerun. `sdlc/run task` (run_task.py) runs them in order."""
import datetime, glob, json, os, re, shlex, subprocess, sys, tempfile, time, yaml
import question_text
from sdlc_lib import FIRST_TASK, brief_of, load_scope, matches, task_from_title
from run_core import (AUTO, BASE, BRANCH_RULE, CFG, PLAN, PLAN_ID, PLAN_PATH, PLAN_REL, QID, REMOTE, ROOT, STATE_DIR,
    TASKS, _await_head, _decided_items, _digest_add, _digest_count, _finish_bookkeeping, _local_check, _timing,
    _usage_entries, _wait_pipeline, autonomy_for, card_version, changed_paths, conflicted, drop_pending, failure_logs,
    git_hint, hands_off_for, load_state, merge_base_message, merged_tasks, need_state, need_task, note_failure, open_tasks, pending_digest, platform, progress, report, role_for, run_agent, save_state, second_notes, sh, still_running,
    stop_on_agent_error, write_tmp)
from run_revise import _artifact_questions, _cancel_revisions, _queue_revisions, _rev_label, _revise_targets, _revisions, _task_reports
from run_questions import (_agent_status, _artifact_versions, _open_question_ids, _outside_blockers, _question_text, _waiting_report,
    cant_take, name_answers, note_answers, stop_on_outside_blockers, tell, told)
from run_flc import _flc_is_done, _flcs, _queue_flcs
from run_worktrees import drop_worktree, in_the_way, worktree_path


# ---------------------------------------------------------------- status
def cmd_status(_):
    """Show where the Plan stands: merged, open, ready and waiting tasks, run settings and the readiness check.

    Before: nothing; it works at any time.
    Changes: nothing. It reads the Plan, the local state files and the platform's change requests.
    Stops: always, after printing. For an open task it names what the task waits for (a fast-lane change or a
    revision) and the command that moves it on."""
    merged = merged_tasks()
    opened = open_tasks(merged)
    ready, waiting = [], []
    for tid, t in TASKS.items():
        if tid in merged or tid in opened:
            continue
        deps = t.get('depends_on') or []
        (ready if all(d in merged for d in deps) else waiting).append(tid)
    print(f"{PLAN_ID} v{PLAN.get('version')} ({PLAN.get('status')}) — {len(TASKS)} tasks")
    print(f"Run settings: {CFG['settings']}")
    if str(AUTO.get('mode') or 'supervised') in ('autonomous', 'hands_off'):
        for b in AUTO.get('briefs') or []:
            print(f"Autonomous: {b} — `sdlc/run auto {b}`; digest: {_digest_count(b)} to confirm (`sdlc/run digest {b}`)")
    print(f"Merged ({len(merged)}): {', '.join(sorted(merged, key=lambda x: int(x[5:]))) or '-'}")
    for tid in opened:
        st = load_state(tid)
        if st:
            cr = st.get('change_request') or {}
            print(f"Open:   {tid} — last step {st['steps'][-1]}" + (f", change request {cr.get('url')}" if cr else ''))
            for r in _flcs(st, 'pending', 'open', 'merged'):
                if r['status'] == 'merged' and _flc_is_done(r['id']):
                    continue
                print(f"        waits for a fast-lane change ({r['question']}): " +
                      {'pending': f'not drafted — `sdlc/run flc {tid}`',
                       'open': f"{r.get('id')} {(r.get('change_request') or {}).get('url')} — `sdlc/run flc {tid} --approve`",
                       'merged': f"{r.get('id')} merged — `sdlc/run done {r.get('id')}`"}[r['status']])
            for r in _revisions(st, 'pending', 'open'):
                print(f"        waits for {_rev_label(r)} ({r['question']}): " +
                      (f"{r['change_request']['url']} — `sdlc/run revise {tid} --approve`"
                       if r['status'] == 'open' else f'not drafted — `sdlc/run revise {tid}`'))
        else:
            print(f"Open:   {tid} — change request open on the platform (not started with sdlc/run)")
    print('Ready:')
    for tid in ready:
        t = TASKS[tid]
        print(f"  {tid:8} {t.get('executor', 'agent'):5} {t.get('type', ''):6} {t['title']}")
    print(f"Waiting for dependencies: {len(waiting)} tasks")
    if PLAN.get('status') != 'approved':
        print(f"Note: {PLAN_ID} is {PLAN.get('status')}; tasks can't start until it is approved.")
    try:   # readiness check (conventions: PI rule 5, Constitution rule 5); never blocks status
        from readiness import readiness
        print('\n'.join(readiness(ROOT)[0]))
    except Exception as e:
        print(f'Readiness check failed: {e}')


# ---------------------------------------------------------------- S1 start
def _review_mode(task, packet):
    """(mode, relaxed, second) of a task from its context packet's text: the review mode as it runs now, the human review the
    autonomous mode relaxed to an AI one, and why the change needs two AI reviewers. `two_ai` exists only in the hands-off
    mode: there it also stands in for `human`, and in every other mode a human reviews the task."""
    found = re.search(r'review_mode: (\w+)', packet)
    mode, reason = (found.group(1) if found else None), re.search(r"review_mode: '?\w+ \((.*)\)'?\s*$", packet, re.M)
    why = reason.group(1) if reason else 'the Plan asks for it'
    if mode not in ('human', 'two_ai'):
        return mode, None, None
    if mode == 'human' and why.startswith(FIRST_TASK) and autonomy_for(f'{PLAN_ID}/{task}'):   # orchestrator card: Autonomous mode
        return 'ai', why, None
    return ('two_ai', None, why) if hands_off_for(f'{PLAN_ID}/{task}') else ('human', None, None)


def _human_reviews(st, task):
    """Whether a human has to review the task's change: `two_ai` counts as `human` once the hands-off mode is off."""
    return st.get('review_mode') in ('human', 'two_ai') and not hands_off_for(f'{PLAN_ID}/{task}')


def cmd_start(a):
    """S1: start a task.

    Before: the task is in the Plan, not merged and not started yet (no state file), every task in its `depends_on`
    is merged, and fewer than `max_parallel` (sdlc/run.yaml) tasks are open.
    Changes: for an agent task, creates branch task/PLAN-nnn-TASK-n and its worktree .sdlc/worktrees/PLAN-nnn-TASK-n from the
    protected branch, builds the role's context packet in .sdlc/packets/ (if that fails, the branch and worktree are
    removed again) and writes the state file .sdlc/tasks/PLAN-nnn-TASK-n.yaml with steps [S1] and the review mode (in
    autonomous mode, the human review of a first implementing task becomes an AI one). For a human task, only the
    state file. No change request yet.
    Stops: always. An agent task waits for your go to `implement`; a human task waits for you to do it and run
    `sdlc/run confirm`."""
    t = need_task(a.task)
    merged = merged_tasks()
    if a.task in merged:
        report(f'nothing: {a.task} is already merged.', ok=False)
    if load_state(a.task):
        report(f'nothing: {a.task} is already started (see sdlc/run status).', ok=False)
    opened = open_tasks(merged)
    if len(opened) >= int(CFG['settings'].get('max_parallel', 1)):
        report(f"nothing: {', '.join(opened)} is still open and max_parallel is {CFG['settings'].get('max_parallel', 1)}.",
               waiting=f'{opened[0]} to be merged, or a change to max_parallel in sdlc/run.yaml', ok=False)
    missing = [d for d in t.get('depends_on') or [] if d not in merged]
    if missing:
        report(f"nothing: {a.task} depends on {', '.join(missing)}, not merged yet.", ok=False)

    if t.get('executor') == 'human':
        runbook = glob.glob(os.path.join(os.path.dirname(PLAN_PATH), 'runbooks', f'{a.task}.md'))
        save_state(a.task, {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'human', 'steps': ['S1']})
        dod = '\n'.join(f'             - {d}' for d in t.get('definition_of_done') or [])
        report(f"S1 Start — {a.task} is a human task: {t['title']}.\n"
               f"             Runbook: {os.path.relpath(runbook[0], ROOT) if runbook else 'none'}\n"
               f"             Definition of done:\n{dod}",
               nxt=f'when you are done: `sdlc/run confirm {a.task} [--finding "…" ...] [--minutes M]` — confirms each '
                   f'item and merges the confirm record',
               waiting='you to do the task and confirm each item')

    branch = f'task/{PLAN_ID}-{a.task}'
    worktree = worktree_path(a.task)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    why = in_the_way(branch, worktree, clear=True)   # a start that broke halfway leaves an empty branch (L-087)
    if why:
        report(f'nothing: {a.task} can\'t start: {why}.', nxt='save or delete what it holds, then start it again', ok=False)
    sh(['git', 'worktree', 'add', '-b', branch, worktree, f'{REMOTE}/{BASE}'])
    role = role_for(t)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    plan_in_wt = os.path.join(worktree, PLAN_REL)
    out = sh([sys.executable, os.path.join(worktree, 'sdlc', 'tools', 'build_context.py'), plan_in_wt, a.task,
              '--role', role, '-o', packet], cwd=worktree, check=False)
    if out.returncode != 0:
        sh(['git', 'worktree', 'remove', '--force', worktree]); sh(['git', 'branch', '-D', branch])
        report(f'S1 Start failed — build_context.py could not build the packet for {a.task}.',
               found=[l for l in (out.stderr + out.stdout).splitlines() if l.strip()][-10:], ok=False)
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    mode, relaxed, second = _review_mode(a.task, open(packet, encoding='utf-8').read())
    save_state(a.task, {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'agent', 'branch': branch, 'worktree': worktree,
                        'role': f'{role}@{card_version(role)}', 'packet': packet, 'packet_hash': phash,
                        'review_mode': mode, 'review_relaxed': relaxed, 'review_second': second, 'agent_session': None,
                        'change_request': None, 'steps': ['S1']})
    report(f"S1 Start — {a.task}: {t['title']}\n"
           f"             branch {branch} from {REMOTE}/{BASE}, worktree {os.path.relpath(worktree, ROOT)}\n"
           f"             packet {os.path.relpath(packet, ROOT)} (role {role}, hash {phash[:12]}…), "
           f"review mode {mode or '?'}" + (f" (autonomous mode: AI review instead of the human one for the {relaxed})"
                                           if relaxed else f' (two AI reviewers, no human: {second})'
                                           if second else ' (two_ai needs the hands-off mode, which is off for this Brief)'
                                           if mode == 'human' and t.get('review') == 'two_ai' else ''),
           nxt=f'sdlc/run implement {a.task} — runs the {role} agent headless; its usage is logged',
           waiting='your go')


# ---------------------------------------------------------------- S2 implement
def cmd_implement(a):
    """S2: run the task's coding or test agent, headless, through the agent adapter (its usage is logged).

    Before: S1 is done, the task is an agent task and the agent hasn't run yet (S2 not in the steps). Later agent
    rounds go through `sdlc/run fix`.
    Changes: the agent commits on the task branch in the worktree; it doesn't push. Saves the hand-over to
    .sdlc/tasks/PLAN-nnn-TASK-n.handover-1.md and records the agent's session (for `fix` to resume), the hand-over and
    step S2 in the state file. If the agent ends in an error (a usage limit, max turns), nothing is recorded and the
    same command can be run again.
    Stops: always. With commits and usage logged, it waits for your go to `pr`. Without commits, with open questions
    (Q-TASK-n-m) or with usage not logged, it waits for your decision."""
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    if st.get('executor') == 'human':
        report(f'nothing: {a.task} is a human task.', ok=False)
    if 'S2' in st['steps']:
        report(f'nothing: the agent already ran for {a.task}. Later agent rounds go through `sdlc/run fix`.', ok=False)
    role = st['role'].split('@')[0]
    summary = os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.implement.json')
    cmd = [sys.executable, os.path.join(ROOT, CFG['adapters']['agent']), '--packet', st['packet'],
           '--packet-hash', st['packet_hash'], '--worktree', st['worktree'], '--subject', f'{PLAN_ID}/{a.task}',
           '--phase', 'implementation', '--role', st['role'], '--summary-out', summary]
    extra = ''
    if st.get('first_try'):   # hands-off mode: a fresh start with what the first try left (run_task.py, start_over)
        extra = open(st['first_try']['notes'], encoding='utf-8').read()
    elif os.path.isfile(second_notes(a.task)):   # the run starts a task once more that it had set aside (autonomy.second_try)
        extra = open(second_notes(a.task), encoding='utf-8').read()
    if told(a.task):
        extra = told(a.task) + ('\n' + extra if extra else '')
    if extra:
        notes = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}.extra.md')
        os.makedirs(os.path.dirname(notes), exist_ok=True)
        with open(notes, 'w', encoding='utf-8') as f:
            f.write(extra)
        cmd += ['--extra', notes]
    model = (CFG.get('models') or {}).get(role)
    if model:
        cmd += ['--model', model]
    progress(f'Running the {role} agent for {a.task} (this can take a while)…')
    t0 = time.monotonic()
    with still_running(f'the {role} agent, {a.task}'):
        p = subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True)
    _timing(a.task, 'agent', role, time.monotonic() - t0, work='implementation', result='pass' if p.returncode == 0 else 'fail')
    sys.stderr.write(p.stderr)
    if not os.path.isfile(summary):
        report(f'S2 Implementation failed — the agent adapter gave no result for {a.task}.',
               found=(p.stderr.strip().splitlines() or ['no output'])[-5:], ok=False)
    s = json.load(open(summary, encoding='utf-8'))
    stop_on_agent_error(s, a.task, 'S2 Implementation', summary, f'sdlc/run implement {a.task}')
    handover = os.path.join(ROOT, '.sdlc', 'tasks', f'{PLAN_ID}-{a.task}.handover-1.md')
    with open(handover, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    st['agent_session'] = s['session_id']
    st['last_agent_output'] = handover
    st['steps'].append('S2')
    save_state(a.task, st)
    commits = sh(['git', 'log', '--oneline', f'{REMOTE}/{BASE}..HEAD'], cwd=st['worktree']).stdout.strip()
    status = re.search(r'^\s*status:\s*(done|partial|blocked|no_change)\b', s['result'], re.M)
    questions = re.findall(r'\bQ-TASK-\d+-\d+\b', s['result'])
    found = []
    if questions:
        found.append(f"open questions raised: {', '.join(sorted(set(questions)))} — see the hand-over")
    if not s['usage_logged']:
        found.append('usage was NOT logged: the step counts as failed (orchestrator card v4)')
    print('\n----- agent hand-over -----\n' + s['result'] + '\n---------------------------')
    ok = not s['is_error'] and s['usage_logged']
    report(f"S2 Implementation — {a.task}: agent finished, hand-over status "
           f"{status.group(1) if status else 'not stated'}; cost {s['cost_usd']} USD (estimate), {s['duration_s']}s\n"
           f"             commits:\n" + '\n'.join(f'               {c}' for c in (commits.splitlines() or ['(none)'])) +
           f"\n             hand-over saved to {os.path.relpath(handover, ROOT)}",
           found=found,
           nxt=(f'sdlc/run pr {a.task} — local checks, push, change request, pipeline' if commits and ok
                else f'`sdlc/run task {a.task}`: it says what a hand-over without commits needs' if ok and not questions
                else 'answer the open questions or decide how to continue'),
           waiting='your go' if commits and ok else 'your decision', ok=ok)


# ---------------------------------------------------------------- S3 change request
DESCRIPTION_RE = re.compile(r'<!-- description -->(.*?)<!-- /description -->', re.S)
ANSWERS_MARK = '<!-- sdlc:answers -->'
DESCRIPTION_ASK = ("\n\nThe change request description is written by sdlc/run from your reports. If anything in it changed "
                   "(commits, case status, open questions and their answers, decisions to confirm), end your reply with the "
                   "complete new description between the lines <!-- description --> and <!-- /description -->: "
                   "sdlc/run replaces the description with it at the next `sdlc/run pr`.")


def _description(st, task):
    """(text, source) of the change request description: the newest agent report that holds a full description
    between <!-- description --> markers, else the first hand-over; ('', None) for an adopted task that has neither
    (its change request keeps the description it came with)."""
    outs = sorted(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.agent-*.md')),
                  key=lambda f: int(re.search(r'\.agent-(\d+)\.md$', f).group(1)))
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.handover-1.md')
    for f in reversed([first] + outs):
        if os.path.isfile(f):
            m = DESCRIPTION_RE.search(open(f, encoding='utf-8').read())
            if m:
                return m.group(1).strip(), f
    return (open(first, encoding='utf-8').read(), first) if os.path.isfile(first) else ('', None)


def cmd_pr(a):
    """S3: local checks, push, change request, pipeline result.

    Before: S2 is done and the task branch has commits the protected branch lacks. Run it again after every `fix`.
    Changes: runs the `local_checks` of sdlc/run.yaml that match the changed paths, in the worktree, and stops at the
    first failure (nothing is pushed; the state records S3-failed and the output for `fix`). Pushes the branch; a push
    refused because the agent rewrote history stops with the force-with-lease command for you to run (it never
    forces). Opens the change request "PLAN-nnn/TASK-n: <title>" with the description from the hand-over, or updates
    the description when the agent sent a new one, and posts answers that were given before it existed. Waits for
    the pipeline and records its result, S3 or S3-failed, in the state file. Hands-off mode with
    `autonomy.review_during_pipeline`: the reviewer reads the change while the pipeline runs. `review` uses its record
    once the pipeline passed; after a failed pipeline, `fix` sends its findings along.
    Stops: once the pipeline has finished. Passed: waits for your go to `review`. Failed: waits for your decision
    (usually `fix`)."""
    t = need_task(a.task)
    st = need_state(a.task, 'S2')
    wt = st['worktree']
    changed = changed_paths(wt)
    if not changed:
        report(f'nothing: {a.task} has no commits to push.', ok=False)
    with tempfile.NamedTemporaryFile('w', suffix='.txt', delete=False) as f:
        f.write('\n'.join(changed) + '\n')
        changed_file = f.name
    results = []
    for c in CFG.get('local_checks') or []:
        if c.get('when') and not any(matches(p, c['when']) for p in changed):
            results.append((c['name'], 'skipped', ''))
            continue
        cmd = c['cmd'].format(plan=shlex.quote(PLAN_REL), task=a.task, changed=shlex.quote(changed_file))
        p = _local_check(a.task, c['name'], cmd, wt)
        results.append((c['name'], 'pass' if p.returncode == 0 else 'fail', (p.stdout + p.stderr).strip()[-3000:]))
        if p.returncode != 0:
            break
    os.unlink(changed_file)
    failed = [r for r in results if r[1] == 'fail']
    if failed:
        st['last_failure'] = {'kind': 'local check', 'name': failed[0][0], 'output': failed[0][2]}
        st['steps'].append('S3-failed')
        save_state(a.task, st)
        print(f"\n----- {failed[0][0]} output (last lines) -----\n{failed[0][2]}\n-----")
        report(f"S3 Change request — {a.task}: a local check failed, nothing was pushed.",
               found=[f"{n}: {r}" for n, r, _ in results],
               nxt=f'sdlc/run fix {a.task} — the same agent gets this output',
               waiting='your decision', ok=False)

    t0 = time.monotonic()
    p = sh(['git', 'push', '--quiet', '-u', REMOTE, st['branch']], cwd=wt, check=False)
    _timing(a.task, 'push', 'git push', time.monotonic() - t0, result='pass' if p.returncode == 0 else 'fail')
    if p.returncode != 0:
        remote = sh(['git', 'rev-parse', '--verify', '--quiet', f"{REMOTE}/{st['branch']}"], cwd=wt, check=False).stdout.strip()
        if 'non-fast-forward' in (p.stderr or '') or 'fetch first' in (p.stderr or ''):
            report(f"S3 Change request — {a.task}: the push was refused because the branch's history changed (the agent "
                   f"rebased or amended commits it had handed over); nothing was pushed.",
                   found=[f"remote {st['branch']}: {remote[:7] or 'unknown'}; local: "
                          f"{sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()[:7]}",
                          'if the local branch is what should be reviewed (check `git log` in the worktree), replace '
                          'the remote branch with it'],
                   nxt=f"git -C {os.path.relpath(wt, ROOT)} push --force-with-lease={st['branch']}:{remote or '<remote sha>'} "
                       f"{REMOTE} {st['branch']}; then `sdlc/run pr {a.task}`",
                   waiting='your decision', ok=False)
        out = (p.stderr or p.stdout or '').strip()
        raise SystemExit(f"error: git push --quiet -u {REMOTE} {st['branch']}\n{out}{git_hint(['git', 'push'], out)}")
    plat = platform()
    cr = plat.find_change_request(st['branch'])
    body, source = _description(st, a.task)
    first = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.handover-1.md')
    if not cr or (source not in (first, None) and st.get('description_from') != source):   # never re-applies the first hand-over
        with tempfile.NamedTemporaryFile('w', suffix='.md', delete=False) as f:
            f.write(f"{body[:60000]}\n\n---\nPacket: {st['packet_hash']} · role {st['role']} · "
                    f"review mode {st['review_mode']} · written by sdlc/run from {os.path.basename(source)}\n")
            body_file = f.name
        if not cr:
            cr = plat.open_change_request(st['branch'], BASE, f"{PLAN_ID}/{a.task}: {t['title']}", body_file)
            progress(f"Change request opened: {cr['url']}")
        else:   # a later round: the agent sent a new description
            plat.update_change_request(cr['number'], body_file)
            print(f"Change request description updated from {os.path.relpath(source, ROOT)}", flush=True)
        os.unlink(body_file)
        st['description_from'] = source
    st['change_request'] = cr
    save_state(a.task, st)
    if st.get('pending_answers'):   # answers given before the change request existed (cmd_fix): on record now
        for body in st['pending_answers']:
            _post_answers(plat, cr, body)
        st['pending_answers'] = []
        save_state(a.task, st)
    progress(f"Change request {cr['url']} — waiting for the pipeline…")
    head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    cr = _await_head(plat, cr['number'], head)   # not the previous commit's finished checks
    if cr['sha'] != head:
        report(f"S3 Change request — {a.task}: pushed, but {cr['url']} still shows an older commit than {head[:7]}; its "
               f"checks were not read.", nxt=f'`sdlc/run pr {a.task}` again in a minute', waiting='the platform', ok=False)
    st['change_request'] = cr
    _review_ahead(st, t, plat, cr)
    passed, checks = _wait_pipeline(plat, cr['number'], a.task)
    st['steps'].append('S3' if passed else 'S3-failed')
    st['pipeline'] = {'passed': passed, 'sha': head,
                      'checks': [{'name': n, 'result': r, 'link': l} for n, r, l in checks]}
    st['last_failure'] = None if passed else {
        'kind': 'conflict' if conflicted(checks) else 'pipeline', 'checks': [n for n, r, _ in checks if r not in ('success', 'skipped', 'neutral')]}
    if passed:
        st.pop('failures', None)
    elif not conflicted(checks):
        note_failure(plat, st, a.task, head)
    save_state(a.task, st)
    report(f"S3 Change request — {a.task}: local checks passed, pushed, {cr['url']}\n"
           f"             pipeline {'PASSED' if passed else 'FAILED'}:\n" +
           '\n'.join(f'               {r:8} {n}' for n, r, _ in checks),
           found=[f"local: {n}: {r}" for n, r, _ in results],
           nxt=(f'sdlc/run review {a.task} — a fresh reviewer, round {len(st.get("rounds") or []) + 1}' if passed
                else f'sdlc/run fix {a.task} — the same agent merges {BASE} into the branch' if conflicted(checks)
                else f'sdlc/run fix {a.task} — the same agent gets the failure'),
           waiting='your go', ok=passed)


# ---------------------------------------------------------------- adopt
def cmd_adopt(a):
    """Take over a change request opened before sdlc/run, so the later steps can run for it.

    Before: sdlc/run doesn't know the task yet (no state file) and an open change request is titled
    "PLAN-nnn/TASK-n: …". --round N says how many review rounds it already had.
    Changes: checks out the change request's branch in .sdlc/worktrees/PLAN-nnn-TASK-n, builds the context packet, reads the
    pipeline of its head and writes the state file with steps S1, S2 and S3 (or S3-failed) and N review rounds marked
    changes_requested. The original agent's session is unknown, so a later `fix` starts a fresh agent with the packet.
    Stops: always; waits for your go to `review` (pipeline passed) or `fix`."""
    t = need_task(a.task)
    if load_state(a.task):
        report(f'nothing: {a.task} is already known to sdlc/run.', ok=False)
    plat = platform()
    cr = next((c for c in plat.list_change_requests() if task_from_title(PLAN, c['title'])[0] == a.task), None)
    if not cr:
        report(f'nothing: no open change request titled {PLAN_ID}/{a.task}: …', ok=False)
    worktree = worktree_path(a.task)
    sh(['git', 'fetch', '--quiet', REMOTE, cr['branch']])
    sh(['git', 'worktree', 'add', '-B', cr['branch'], worktree, f"{REMOTE}/{cr['branch']}"])
    role = role_for(t)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{a.task}-{role}.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    out = sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'build_context.py'), PLAN_PATH, a.task,
              '--role', role, '-o', packet])
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    mode, relaxed, second = _review_mode(a.task, open(packet, encoding='utf-8').read())
    rounds = [{'n': n, 'commit': None, 'outcome': 'changes_requested', 'file': None, 'adopted': True}
              for n in range(1, a.round + 1)]
    passed, checks = _wait_pipeline(plat, cr['number'], a.task, appear_timeout_s=10)
    st = {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'agent', 'branch': cr['branch'], 'worktree': worktree,
          'role': f'{role}@{card_version(role)}', 'packet': packet, 'packet_hash': phash,
          'review_mode': mode, 'review_relaxed': relaxed, 'review_second': second, 'agent_session': None, 'change_request': cr,
          'rounds': rounds, 'adopted': True, 'steps': ['S1', 'S2', 'S3' if passed else 'S3-failed'],
          'pipeline': {'passed': passed, 'sha': cr['sha'], 'checks': [{'name': n, 'result': r, 'link': l} for n, r, l in checks]}}
    save_state(a.task, st)
    report(f"adopted {a.task}: {cr['url']} (branch {cr['branch']}, head {cr['sha'][:7]}), {a.round} review round(s) done.\n"
           f"             pipeline on the head commit: {'PASSED' if passed else 'FAILED or not finished'}.\n"
           f"             The original coding agent's session is unknown: a fix starts a fresh {role} agent with the packet.",
           nxt=(f'sdlc/run review {a.task} — round {a.round + 1}' if passed else f'sdlc/run fix {a.task}'),
           waiting='your go')


# ---------------------------------------------------------------- S5 review
def _changes_since(wt, prev, head):
    """What the author changed since the round that reviewed `prev`. A plain diff prev..HEAD when the branch only got
    commits on top; when it was rebased or the protected branch was merged in, that diff would also hold everything new
    on the protected branch, so the diff is limited to the files the task itself changes."""
    p, n = prev['commit'], prev['n']
    linear = sh(['git', 'merge-base', '--is-ancestor', p, 'HEAD'], cwd=wt, check=False).returncode == 0 and \
        not sh(['git', 'rev-list', '--merges', f'{p}..HEAD'], cwd=wt, check=False).stdout.strip()
    note = "New findings in later rounds are limited to these changes (role card: Later rounds)."
    if linear:
        d = sh(['git', 'diff', f'{p}..HEAD'], cwd=wt, check=False).stdout
        return f"## Changes since round {n} ({p[:7]}..{head[:7]})\n\n{note}\n\n```diff\n{d}\n```\n\n"
    base_then = sh(['git', 'merge-base', p, f'{REMOTE}/{BASE}'], cwd=wt, check=False).stdout.strip()
    base_now = sh(['git', 'merge-base', 'HEAD', f'{REMOTE}/{BASE}'], cwd=wt, check=False).stdout.strip()
    files = sorted(set(sh(['git', 'diff', '--name-only', '--no-renames', f'{base_then}..{p}'], cwd=wt, check=False).stdout.split()) |
                   set(sh(['git', 'diff', '--name-only', '--no-renames', f'{base_now}..HEAD'], cwd=wt, check=False).stdout.split()))
    d = sh(['git', 'diff', p, 'HEAD', '--', *files], cwd=wt, check=False).stdout if files else ''
    return (f"## Changes since round {n} ({p[:7]} → {head[:7]}, branch rebased or updated from {BASE})\n\n{note} "
            f"Only the files this task changes are shown, so what came from {BASE} in other files is left out.\n\n"
            f"```diff\n{d}\n```\n\n")


SECOND_REVIEW = """

## You are the second reviewer
No human reviews this change: the task runs in the hands-off mode and needs two AI reviewers ({why}). A first reviewer
approved this commit; you judge it again, on your own, and both of you have to approve. Fill the complete record. Look hardest
at what a human would look for here, and make it a `blocking` finding when it is real:
- security: who may do this, tokens and secrets, input that reaches a query or a command, what an attacker could reach;
- data: anything that could delete, overwrite or expose stored data, on dev or on production, now or at the next deployment;
- cost: a paid service, a resource that bills by the hour, a loop that calls one;
- tests: for every acceptance test this change edits, compare it with its approved case and with what it checked before. One
  that checks less, or accepts what the case doesn't, is `blocking`."""


def edited_tests(wt):
    """Existing acceptance tests (support code aside) that the branch in `wt` changes or deletes."""
    scope = load_scope(ROOT) or {}
    tests = scope.get('acceptance_tests')
    if not tests or not wt or not os.path.isdir(wt):
        return []
    out = sh(['git', 'diff', '--name-only', '--no-renames', '--diff-filter=MD', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout
    return [p for p in out.splitlines() if matches(p, [tests]) and not matches(p, scope.get('acceptance_support') or [])]


def second_review_reason(st, t):
    """Hands-off mode: why a change a human would review needs a second AI reviewer, else None."""
    if not hands_off_for(f"{PLAN_ID}/{t['id']}"):
        return None
    if st.get('review_second'):
        return st['review_second']
    if st.get('review_mode') in ('human', 'two_ai'):   # started before the hands-off mode was on
        return 'the Plan asks for it'
    harness = _harness_fixes(st, t)
    if harness:
        return f"it changes acceptance-test support code: {', '.join(harness)}"
    tests = edited_tests(st.get('worktree'))
    return f"it changes existing acceptance tests: {', '.join(tests)}" if tests else None


def _outcome(claimed, supported, reasons, counted):
    """The outcome check: the reviewer card's rule, applied to the record itself; the stricter outcome wins. A record that
    can't be checked goes to the human (escalated), whatever the round. Returns (outcome, the check's note or None)."""
    outcome, notes = claimed, []
    if claimed == 'escalated' and counted < 3:   # only the third counted round escalates (the check may, below)
        outcome, notes = 'changes_requested', [f'only counted round 3 escalates; this is counted round {counted}']
    if claimed not in STRICTNESS:
        outcome, notes = supported or 'escalated', ['the record states no outcome']
    elif supported is None:
        if outcome != 'changes_requested':   # an unchecked record never leads to a merge
            outcome = 'escalated'
    elif STRICTNESS.index(supported) > STRICTNESS.index(outcome):
        outcome = supported
    if outcome == 'changes_requested' and counted >= 3:   # the third counted round, and any extra round after it
        outcome = 'escalated'
    return outcome, ({'claimed': claimed, 'outcome': outcome, 'reasons': notes + reasons} if outcome != claimed else None)


AHEAD = """The pipeline of this commit is still running: you review at the same time, to save the wait. Your record counts only
if the pipeline passes; if it fails, the author gets the failure together with your findings, and the next commit gets a new
review. So a missing result is no finding and no reason for `unclear`, `not_proven` or `waiting`: write `pending` in `checks`,
judge from the code and the tests as if they pass, and name the pipeline job that runs them where a result is the evidence."""


def _pipeline_lines(st):
    return '\n'.join(f"- {c['name']}: {c['result']}" for c in st['pipeline']['checks'])


def _judge(st, t, plat, cr, ahead=False):
    """The reviewers of one round, for the change request's head `cr['sha']`. Nothing is recorded or posted: returns what
    `review` needs for that: {n, sha, steps, versions, packet, why2, records: [{file, result, cost_usd, usage_logged, outcome,
    check, readable}]}, one record per reviewer. `ahead`: the pipeline is still running (_review_ahead)."""
    task, wt, head = t['id'], st['worktree'], cr['sha']
    rounds = st.setdefault('rounds', [])
    n, counted = len(rounds) + 1, _counted_rounds(rounds) + 1   # rounds that ended `waiting` don't count toward 3
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{task}-reviewer.md')
    out = sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'build_context.py'), PLAN_PATH, task,
              '--role', 'reviewer', '-o', packet])
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    diff = sh(['git', 'diff', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout
    prev = next((r for r in reversed(rounds) if r.get('commit')), None)
    if prev and prev['commit'] == head:
        since = f"## Changes since round {prev['n']}\n\nNone: the head is the commit round {prev['n']} reviewed ({head[:7]}).\n\n"
    elif prev:
        since = _changes_since(wt, prev, head)
    else:
        since = ''
    earlier = []
    for r in rounds:
        if r.get('file') and os.path.isfile(r['file']):
            earlier.append(f"## Round {r['n']} ({r['outcome']})\n\n" + open(r['file'], encoding='utf-8').read())
    if any(r.get('adopted') for r in rounds):
        for c in plat.list_comments(cr['number']):
            if re.match(r'\**REV-', c['body'].lstrip()):
                earlier.append('## Earlier round (summary comment on the change request)\n\n' + c['body'])
    answers = [c for c in plat.list_comments(cr['number']) if c['body'].lstrip().startswith(ANSWERS_MARK)]
    answered = '\n\n'.join(f"### {c['author']}, {c['at']}\n\n{c['body'].replace(ANSWERS_MARK, '').strip()}"
                             for c in answers) or 'none'
    pipe = AHEAD if ahead else _pipeline_lines(st)
    inputs = (f"This is review round {n} of change request #{cr['number']} ({cr['url']}), head commit {cr['sha']}. "
              f"It is counted round {counted} of 3 (rounds that ended `waiting` don't count).\n"
              f"The branch is checked out read-only in the current directory: don't modify, commit or push anything.\n\n"
              f"## Pipeline results (head {cr['sha'][:7]})\n{pipe}\n\n"
              f"## Change request description\n\n{cr['body']}\n\n"
              f"## Answers recorded on the change request (by the human or, in the hands-off mode, the deciding agent; they "
              f"count as recorded answers)\n\n{answered}\n\n"
              f"{told(task) and told(task) + chr(10)}"
              f"## Earlier rounds\n\n" + ('\n\n'.join(earlier) or 'none (this is round 1)') + "\n\n"
              f"{since}"
              f"## Diff ({REMOTE}/{BASE}...{cr['sha'][:7]})\n\n```diff\n{diff}\n```\n\n"
              f"## Output\nReply with the review record REV-{task}-r{n} as your role card requires, including its outcome. "
              f"Put the summary comment for the change request between the lines <!-- summary --> and <!-- /summary -->.")
    def one_review(out_name, ask=''):
        """One fresh reviewer: (the agent's summary, the outcome its record states, check_outcome's outcome and reasons)."""
        extra = write_tmp(inputs + ask)
        try:
            s = run_agent(st, task, 'review', f"reviewer@{card_version('reviewer')}", out_name, packet=packet,
                          packet_hash=phash, extra=extra, round_=n, step=f'S5 Review round {n}',
                          rerun=f'sdlc/run review {task}')
        finally:
            os.unlink(extra)
        if not s:
            report(f'S5 Review failed — the agent adapter gave no result for {task} round {n}.', ok=False)
        m = re.findall(r'^\s*outcome:\s*(approved|changes_requested|escalated|waiting)', s['result'], re.M)
        return (s, m[-1] if m else 'unknown') + check_outcome(s['result'], t)

    def judged_review(sfx='', ask=''):
        """One reviewer's record, saved, and the outcome sdlc/run gives it:
        (the agent's summary, the record's path, outcome, the outcome check or None, can the record be checked?)."""
        s, claimed, supported, reasons = one_review(f'review-r{n}{sfx}', ask)
        if supported is None and claimed != 'changes_requested':   # nobody can act on it: ask a fresh reviewer once (L-084)
            progress(f"The review record of {task} can't be checked ({'; '.join(reasons)}); a fresh reviewer writes it again.")
            with open(os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.REV-r{n}{sfx}.unreadable.md'), 'w', encoding='utf-8') as f:
                f.write(s['result'])
            s, claimed, supported, reasons = one_review(
                f'review-r{n}{sfx}', ask + "\n\nAn earlier reviewer's record of this round could not be read: " +
                '; '.join(reasons) + '. Follow the record format of your role card exactly.')
        record = os.path.join(STATE_DIR, f'{PLAN_ID}-{task}.REV-r{n}{sfx}.md')
        with open(record, 'w', encoding='utf-8') as f:
            f.write(s['result'])
        outcome, check = _outcome(claimed, supported, reasons, counted)
        if check:
            with open(record, 'a', encoding='utf-8') as f:
                f.write(f"\n\n## Outcome check by sdlc/run\n\nThe record says `{claimed}`; the reviewer card's rule gives "
                        f"`{outcome}`:\n" + ''.join(f'- {x}\n' for x in check['reasons']))
        return s, record, outcome, check, supported is not None

    versions = {'plan_version': PLAN.get('version'), 'artifact_versions': _artifact_versions()}

    def entry(judged):
        s, record, outcome, check, readable = judged
        return {'file': record, 'result': s['result'], 'cost_usd': s['cost_usd'], 'usage_logged': s['usage_logged'],
                'outcome': outcome, 'check': check, 'readable': readable}

    records = [entry(judged_review())]
    why2 = second_review_reason(st, t) if records[0]['outcome'] == 'approved' else None
    if why2:   # hands-off mode: a second fresh reviewer where a human would review; both have to approve
        progress(f'{task} was approved; a second reviewer looks at it, because {why2}.')
        records.append(entry(judged_review('-second', SECOND_REVIEW.format(why=why2))))
    return {'n': n, 'sha': head, 'steps': len(st['steps']), 'versions': versions, 'packet': phash, 'why2': why2, 'records': records}


def _review_ahead(st, t, plat, cr):
    """Hands-off mode with autonomy.review_during_pipeline: review the pushed commit while its pipeline runs (L-092), and keep the
    result in the state file (`review_ahead`). Only where `task` would go straight to the review once the pipeline passes. It
    never stops `pr`: a review that doesn't work out is done after the pipeline, as without the setting."""
    task, done = t['id'], st.get('review_ahead')
    if done and done['sha'] == cr['sha'] and done['steps'] == len(st['steps']):   # `pr` runs again after a crash
        return
    st.pop('review_ahead', None)
    if not (AUTO.get('review_during_pipeline') and hands_off_for(f'{PLAN_ID}/{task}')):
        return
    if (st.get('pipeline') or {}).get('sha') == cr['sha']:   # no new commit: its pipeline already ended, there is no wait to use
        return
    _, open_q, blocking = _agent_status(st.get('last_agent_output'))
    if (open_q and blocking) or _counted_rounds(st.get('rounds') or []) >= 3 + int(st.get('extra_rounds') or 0) or \
            any(not r.get('applied') for r in _flcs(st, 'pending', 'open', 'merged') + _revisions(st, 'pending', 'open', 'merged')):
        return
    progress(f'{task} is reviewed while its pipeline runs.')
    try:
        sh(['git', 'fetch', '--quiet', REMOTE, BASE, st['branch']], cwd=st['worktree'])
        st['review_ahead'] = _judge(st, t, plat, cr, ahead=True)
    except (Exception, SystemExit) as e:   # report() exits: an agent error such as a usage limit
        progress(f"The review of {task} during the pipeline didn't work out ({type(e).__name__}); it runs after the pipeline.")
    save_state(task, st)


def _ahead_findings(st):
    """What the review during a pipeline that failed adds to the fix: its findings, unless it approved. '' without one."""
    r = st.get('review_ahead')
    if not r or r['sha'] != (st.get('pipeline') or {}).get('sha') or r['records'][-1]['outcome'] == 'approved':
        return ''
    return ("\n\nA reviewer read the same commit while the pipeline ran. Their record follows; it is no counted review round. "
            "Address its findings in the same go (notes only if you think they help, and findings with `waits_on` not at all), and "
            "list in your reply what you did for each.\n\n" + r['records'][-1]['result'])


def cmd_review(a):
    """S5: one review round by a fresh review agent; posts the round's summary comment on the change request.

    Before: the last step is S3 (the pipeline passed on the latest push), no fast-lane change or revision is pending
    or open for the task, fewer than 3 counted review rounds were done (rounds that ended `waiting` don't count; each
    message to an escalated task grants one more), and the worktree is at the change request's head.
    Changes: nothing on the branch (the reviewer reads it only). Saves the review record to
    .sdlc/tasks/PLAN-nnn-TASK-n.REV-rN.md, applies the outcome check (the reviewer card's rule; the stricter outcome
    wins, a record that can't be checked never leads to a merge, and changes_requested in the third counted round
    becomes escalated), comments the summary on the change request, and adds the round (outcome and reviewed commit)
    and step S5 to the state file. If the agent ends in an error, nothing is recorded. A commit that was reviewed while its
    pipeline ran (`pr`, autonomy.review_during_pipeline) isn't reviewed again: that record is used, with the results added.
    Stops: always. approved: waits for your go to `merge` (review mode human: for your review and approval on the
    change request first). changes_requested: waits for your go to `fix`. escalated: waits for your decision.
    waiting: waits for answers to open questions or another component's change."""
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    if st['steps'][-1] != 'S3':
        report(f"nothing: {a.task}'s last step is {st['steps'][-1]}; a review needs a passing pipeline (S3) first.", ok=False)
    if _flcs(st, 'pending', 'open'):   # the pipeline can't pass without the other component's change
        report(f"nothing: {a.task} waits for a fast-lane change.",
               nxt=f'`sdlc/run flc {a.task}` (draft) or `sdlc/run flc {a.task} --approve`', waiting='the fast-lane change',
               ok=False)
    if _revisions(st, 'pending', 'open'):   # a review now would only wait on the new versions
        report(f"nothing: {a.task} waits for {_rev_label(_revisions(st, 'pending', 'open')[0])}; review it against the "
               f"new versions.",
               nxt=f'`sdlc/run revise {a.task}` (draft) or `sdlc/run revise {a.task} --approve`', waiting='the revision',
               ok=False)
    rounds = st.setdefault('rounds', [])
    n = len(rounds) + 1
    counted = _counted_rounds(rounds) + 1   # rounds that ended `waiting` (on a human answer) don't count toward 3
    if counted > 3 + int(st.get('extra_rounds') or 0):   # the human may grant one more round per message (L-012)
        report(f'nothing: {a.task} already had {counted - 1} review rounds; it is escalated to you.',
               nxt=f'`sdlc/run merge {a.task} --approve`, or one more round with your diagnosis: '
                   f'`sdlc/run task {a.task} --message <file>`', ok=False)
    plat = platform()
    cr = plat.get_change_request(st['change_request']['number'])
    wt = st['worktree']
    sh(['git', 'fetch', '--quiet', REMOTE, BASE, st['branch']], cwd=wt)
    head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    if head != cr['sha']:
        report(f"nothing: the worktree is at {head[:7]} but the change request's head is {cr['sha'][:7]}. "
               f"Run `sdlc/run pr {a.task}` first.", ok=False)
    ahead = st.pop('review_ahead', None)
    if ahead and ahead['sha'] == cr['sha'] and ahead['n'] == n:
        progress(f'{a.task} was reviewed while its pipeline ran; that record counts now.')
        judged = ahead
        for r in judged['records']:
            with open(r['file'], 'a', encoding='utf-8') as f:
                f.write(f"\n\n## Pipeline results, added by sdlc/run\n\nReviewed while the pipeline of {cr['sha'][:7]} ran. "
                        f"It passed:\n{_pipeline_lines(st)}\n")
    else:
        judged = _judge(st, t, plat, cr)

    def post_summary(s, check, which=''):
        summ = re.search(r'<!-- summary -->(.*?)<!-- /summary -->', s['result'], re.S)
        f = write_tmp((summ.group(1).strip() if summ else s['result']) +
                      (f"\n\n**Outcome check:** the record says `{check['claimed']}`; sdlc/run made it `{check['outcome']}`: "
                       + '; '.join(check['reasons']) + '.' if check else '') +
                      f"\n\n---\nReview round {n}{which} by sdlc/run · reviewer packet {judged['packet'][:12]}… · "
                      f"cost {s['cost_usd']} USD (estimate)")
        plat.comment(cr['number'], f)
        os.unlink(f)

    for i, r in enumerate(judged['records']):
        post_summary(r, r['check'], ', second reviewer' if i else '')
    why2, s = judged['why2'], judged['records'][-1]
    record, outcome, check, readable = s['file'], s['outcome'], s['check'], s['readable']
    first = {k: judged['records'][0][k] for k in ('file', 'outcome', 'check') if judged['records'][0][k]} if why2 else None
    rounds.append({'n': n, 'commit': cr['sha'], 'outcome': outcome, 'file': record, **judged['versions'],
                   **({'first': first, 'second': why2} if first else {}),
                   **({'check': check} if check else {})})
    st['steps'].append('S5')
    save_state(a.task, st)
    progress(f"Review round {n} of {a.task}: {outcome.replace('_', ' ')}")
    print('\n----- review record -----\n' + s['result'] + '\n-------------------------')
    human = _human_reviews(st, a.task)
    if outcome == 'approved':
        nxt = (f'sdlc/run merge {a.task}' + (' — review mode is human: your review and approval on the change request first' if human else ''))
        waiting = 'your review and approval on the change request' if human else 'your go'
    elif outcome == 'escalated':
        nxt, waiting = ('you decide: the record could not be checked (see Found); read it, then `sdlc/run merge '
                        f'{a.task} --approve` or `sdlc/run fix {a.task}`' if not readable else
                        f'you decide: `sdlc/run merge {a.task} --approve`, or one more round with your diagnosis: '
                        f'`sdlc/run task {a.task} --message <file>`'), 'your decision'
    elif outcome == 'waiting':
        waited, nxt, waiting = _waiting_report(a.task, record)
    else:
        nxt, waiting = f'sdlc/run fix {a.task} — the same agent gets these findings', 'your go'
    report(f"S5 Review — {a.task} round {n}: outcome {outcome.upper()}; summary posted on {cr['url']}\n"
           f"             record saved to {os.path.relpath(record, ROOT)}; cost {s['cost_usd']} USD (estimate)",
           found=([] if s['usage_logged'] else ['usage was NOT logged: the step counts as failed']) +
                 ([f"outcome check: the record says {check['claimed']}, sdlc/run made it {check['outcome']}: "
                   + '; '.join(check['reasons'])] if check else []) +
                 (waited[:-1] if outcome == 'waiting' else []),
           nxt=nxt, waiting=waiting, ok=s['usage_logged'] and outcome != 'unknown')


# ---------------------------------------------------------------- S4 fix
def _counted_rounds(rounds):
    """Review rounds that count toward the limit of 3: a round that ended `waiting` was blocked on a human answer or
    another component's change, which the author could not fix (reviewer card v4)."""
    return sum(1 for r in rounds if r.get('outcome') != 'waiting')


def _fix_rerun(a):
    """The `sdlc/run fix` command line to repeat this fix, with the same answers and message file."""
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    cmd = f'sdlc/run fix {a.task}' + ''.join(f' --answer {shlex.quote(x)}' for x in answers)
    return cmd + (f' --message {shlex.quote(a.message)}' if getattr(a, 'message', None) else '')


def _answers_comment(task, how, message):
    """The change request comment that records the human's answers, or the deciding agent's in the hands-off mode (the
    reviewer counts only these)."""
    if how is None:
        return (f"{ANSWERS_MARK}\n**Answers to {task}'s open questions**, decided by the deciding agent (hands-off mode, "
                f"`sdlc/run decide`) on {datetime.date.today().isoformat()}; the human confirms them at the end of the run:"
                f"\n\n{message}")
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'the human')
    return (f"{ANSWERS_MARK}\n**Answers to {task}'s open questions**, sent to the agent with `sdlc/run fix {how}` by {who} "
            f"on {datetime.date.today().isoformat()}:\n\n{message}")


def _post_answers(plat, cr, body):
    f = write_tmp(body)
    plat.comment(cr['number'], f)
    os.unlink(f)
    print(f"Recorded the answers on {cr['url']}", flush=True)


def _defer(task, st, defers):
    """--defer (L-052): postpone open questions with a provisional answer. "Q-…" takes the agent's recommended option,
    "Q-…: <answer>" the human's. Refused for a question that changes an approved artifact (`changes_artifact`), needs
    another component's change (`needs_change_in`) or isn't open: those can't be built on a guess. Records each one in
    the state file (`deferred`), which `records` turns into digest entries, and returns the answers to send."""
    if not defers:
        return []
    texts = [open(f, encoding='utf-8').read() for f in _task_reports(task)]
    open_q = set().union(*[_open_question_ids(t) for t in texts[-1:]]) if texts else set()
    arts, outside = _artifact_questions(task), {b[0]: b[1] for b in _outside_blockers(task)}
    out, refused, rec = [], [], []
    for x in defers:
        m = re.match(r'\s*(' + QID + r')\s*(?::\s*(.*))?$', x, re.S)
        if not m:
            report(f'nothing: --defer "{x}" names no question (expected "Q-TASK-n-m" or "Q-TASK-n-m: <answer>").', ok=False)
        qid, ans = m.group(1), (m.group(2) or '').strip()
        if qid in arts:
            refused.append(f"{qid} changes {', '.join(arts[qid][0])}: answer it (`--answer`), which drafts the new version")
        elif qid in outside:
            refused.append(f"{qid} needs a change in {', '.join(outside[qid])}: answer it (`--answer`), which drafts the "
                           f"fast-lane change")
        elif open_q and qid not in open_q:
            refused.append(f"{qid} is not open in the agent's last report")
        else:
            pick = ans or "the option you recommended"
            out.append(f"{qid}: postponed by the human. Go on with {pick}, as a provisional answer: record the question "
                       f"with `status: answered`, `blocking: no` and `answer: \"deferred: {pick}\"`, and list it in the "
                       f"change request under **Decided by the agent (to confirm)** with the option you took. The human "
                       f"confirms or overturns it before the milestone is accepted.")
            rec.append({'question': qid, 'answer': ans or 'the agent\'s recommended option',
                        'text': _question_text(qid, list(reversed(texts))) or '',
                        'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')})
    if refused:
        report(f'nothing: {task}: these questions can\'t be postponed.', found=refused,
               nxt=f'`sdlc/run task {task} --answer "Q-…: …"` for them (and --defer for the others)', ok=False)
    have = {d['question'] for d in st.setdefault('deferred', [])}
    st['deferred'].extend(r for r in rec if r['question'] not in have)
    save_state(task, st)
    return out


def cmd_fix(a):
    """S4: send the same coding agent what it has to fix, resuming its session.

    Before: S1 is done, and there is something to send:
      - --answer / --message: answers to open questions or your own message, after implement, a pipeline result,
        a fix, or a review round that ended waiting, changes_requested or escalated (on an escalated task this
        grants one more review round);
      - otherwise, the last step is S3-failed (it sends the local check output, the failed pipeline logs, or, when the
        change request conflicts with the protected branch, the order to merge that branch) or a
        review round that came back changes_requested (it sends the review record).
    Unless --force, it first stops when an open blocking question needs another component's change and no finished
    fast-lane record resolves it.
    Changes: answers are posted on the change request (or kept in the state file until `pr` opens it); an answer
    that needs another component's change queues a fast-lane change, and one with `changes_artifact` (or --revise)
    queues a revision. The agent commits on the task branch and doesn't push. Saves its reply as
    .sdlc/tasks/PLAN-nnn-TASK-n.agent-N.md and adds step S4 to the state file. If the agent ends in an error, nothing
    is recorded.
    Stops: always. With new commits it waits for your go to `pr`; with a queued fast-lane change or revision, for your
    go to `flc` or `revise`; with neither, for your decision."""
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    last = st['steps'][-1]
    rounds = st.get('rounds') or []
    plat = platform()
    answers = [x.strip() for x in getattr(a, 'answer', None) or [] if x.strip()]
    by_agent = getattr(a, 'by_agent', False)   # sdlc/run decide: it names its questions itself
    answers = name_answers(a.task, answers, getattr(a, 'force', False)) if answers and not by_agent else answers
    answers += _defer(a.task, st, [x.strip() for x in getattr(a, 'defer', None) or [] if x.strip()])
    if not getattr(a, 'force', False):
        stop_on_outside_blockers(a.task, skip={m.group(1) for x in answers if (m := re.match(r'\s*(' + QID + r')', x))})
    review_wait = last == 'S5' and rounds and (rounds[-1]['outcome'] in ('waiting', 'changes_requested') or
                                               bool(st.get('merge_refused')) and bool(getattr(a, 'message', None)))
    # Escalated: the human decides. With their message (a diagnosis, a direction) they may grant one more round instead
    # of merging as is; without one, nothing new would reach the agent (PLAN-001/TASK-58: 3 rounds, each a new guess).
    extra = last == 'S5' and rounds and rounds[-1]['outcome'] == 'escalated' and \
        bool(getattr(a, 'message', None) or answers)
    review_wait = review_wait or extra
    if extra:
        print(f"{a.task} is escalated: your message starts one more round (extra round "
              f"{int(st.get('extra_rounds') or 0) + 1}); the next "
              f"review that isn't approved escalates again.", flush=True)
    if getattr(a, 'message', None) or answers:
        # S3: stopped before the review for open questions. S3-failed: the pipeline still fails after the automatic fixes
        # and the human sends what they found (PLAN-001/TASK-46: the failure's cause was in the harness, not in the log).
        if last not in ('S2', 'S3', 'S3-failed', 'S4') and not review_wait:
            report(f"nothing: a message to the agent fits after implement, a failed pipeline, fix or a review that waits on "
                   f"answers, but {a.task}'s last step is {last}.", ok=False)
        message = '\n'.join(f'- {x}' for x in answers)
        if getattr(a, 'message', None):
            message += ('\n\n' if message else '') + open(a.message, encoding='utf-8').read()
        kind, round_ = ('your message on the pipeline failure' if last == 'S3-failed' and not answers
                        else 'answers to open questions'), None
        said = list(answers)
        if getattr(a, 'message', None) and not getattr(a, 'no_post', False):   # answers written in the file count, too
            said += [x for line in message.splitlines() if (x := re.sub(r'^\s*[-*]\s+', '', line)) not in answers
                     and re.match(r'[*`]*' + QID + r'[*`]*\s*:\s*\S', x)]
            said = [re.sub(r'^[*`]*(' + QID + r')[*`]*\s*:[*`]*', r'\1:', x) for x in said]
        given = {m.group(1): (to, x) for x in said if (to := question_text.given_to(x)) and (m := re.match(r'\s*(' + QID + r')', x))}
        cant = [f'{q}: {why}' for q, (to, _) in given.items() for t2 in to if (why := cant_take(a.task, t2))]
        if cant:
            report(f'nothing: {a.task}: an answer gives work to a task that can\'t take it, so nothing was sent.', found=cant,
                   nxt='name another task, or `needs_change_in: [COMP-n]` for a change of its own', waiting='your answers', ok=False)
        asked = question_text.read_all(open(f, encoding='utf-8').read() for f in _task_reports(a.task))
        for q, (to, x) in given.items():
            for t2 in to:
                tell(a.task, t2, q, (asked.get(q) or {}).get('text') or '(the question is in its report only)', x)
            print(f"{', '.join(to)} gets the answer to {q} with its packet.", flush=True)
        flcq = _queue_flcs(st, a.task, said, only_named=by_agent)
        if flcq:
            save_state(a.task, st)
            print(f"The answer to {', '.join(r['question'] for r in flcq)} needs a change in "
                  f"{', '.join(sorted({c for r in flcq for c in r['components']}))}: `sdlc/run flc {a.task}` drafts the "
                  f"fast-lane change after this step.", flush=True)
        if getattr(a, 'no_revise', False):
            dropped = _cancel_revisions(st, said)
            if dropped:
                save_state(a.task, st)
                print(f"Cancelled, not drafted yet: {'; '.join(_rev_label(r) for r in dropped)} "
                      f"({', '.join(r['question'] for r in dropped)}).", flush=True)
        queued = [] if getattr(a, 'no_revise', False) else _queue_revisions(st, a.task, said, getattr(a, 'revise', False),
                                                                                         only_named=by_agent)
        if queued:
            save_state(a.task, st)
            for r in queued:   # say which artifacts, and who drafts them (PLAN-001/TASK-54: an Architecture change was
                ours, other = _revise_targets(r['artifacts'])   # announced as a Plan revision, then refused)
                print(f"The answer to {r['question']} needs new versions of {', '.join(ours + other)}: " +
                      (f"`sdlc/run revise {a.task}` has the owning agents draft {' → '.join(ours)} after this step."
                       if not other else f"{', '.join(other)} comes from its owning step (the PM's), so `sdlc/run "
                       f"revise` will stop until that version is approved.") +
                      f" If it needs none, answer again with `--no-revise`.", flush=True)
        note_answers(st, said, {r['question'] for r in flcq + queued}, getattr(a, 'no_revise', False),
                     {q: (e['needs'] or []) + (e['arts'] or []) for q, e in asked.items()} if by_agent else None)
        for q, (to, _) in given.items():
            message += (f"\n\n{q}: {', '.join(to)} does this and has the answer; leave it out of your change. Close the question in your "
                        f"report (\"resolved: given to {', '.join(to)}\"); it no longer blocks {a.task}.")
        save_state(a.task, st)
        if not getattr(a, 'no_post', False):   # on record where the reviewer looks
            how = ' and '.join(f for f, on in (('--answer', answers), ('--message', getattr(a, 'message', None))) if on)
            body = _answers_comment(a.task, None if by_agent else how, message)
            if st.get('change_request'):
                _post_answers(plat, st['change_request'], body)
            else:   # no change request yet: `sdlc/run pr` posts it when it opens one (PLAN-001/TASK-39 lost Q-TASK-39-4)
                st.setdefault('pending_answers', []).append(body)
                save_state(a.task, st)
                print('No change request yet: the answers will be posted on it when `sdlc/run pr` opens it.', flush=True)
        if review_wait:   # the answers resolve findings of the last review round: send its record along
            r = rounds[-1]
            message += (f"\n\nReview round {r['n']} (REV-{a.task}-r{r['n']}, on {(r['commit'] or '')[:7]}) came back as "
                        f"{r['outcome']}" + (" and the human grants one more round: follow their message above first" if
                                             r['outcome'] == 'escalated' else '') +
                        f". Apply the answers above to its findings that wait on them, and address any other "
                        f"open finding. Commit on the same branch, don't push. Reply with the new commit(s) and a `resolves:` "
                        f"list mapping each finding to what you did.\n\n" + open(r['file'], encoding='utf-8').read())
            kind, round_ = f"answers to review round {r['n']}", r['n'] + 1
    elif last == 'S3-failed' and conflicted((st.get('pipeline') or {}).get('checks')) and \
            (st.get('last_failure') or {}).get('kind') != 'local check':
        sh(['git', 'fetch', '--quiet', REMOTE, BASE], cwd=st['worktree'])
        message = (merge_base_message('Your change request') + " Commit on the same branch, don't push. Reply with the new "
                   "commit(s) and how you resolved each conflict.")
        kind, round_ = f'conflict with {BASE}', None
    elif last == 'S3-failed':
        lf = st.get('last_failure') or {}
        if lf.get('kind') == 'local check':
            what = f"A local check failed before pushing: {lf['name']}.\n\n```\n{lf['output']}\n```"
        else:
            logs = failure_logs(plat, st['change_request']['number'], a.task)
            if not logs.strip():   # the head has no failed check (a newer commit's pipeline is running or passed)
                report(f"nothing: no failed check on {a.task}'s change request head; its pipeline may still be running "
                       f"or have passed since. Nothing for the agent to fix.",
                       nxt=f'sdlc/run pr {a.task} (reads the pipeline again)', waiting='your go', ok=False)
            what = f"The pipeline failed on the change request: {', '.join(lf.get('checks') or [])}.\n\n```\n{logs}\n```"
        message = (f"{what}\n\nThis is a pipeline failure, not a review round. Fix it within your task's allowed paths "
                   f"(if the only fix is outside them, raise an open question with `needs_change_in: [COMP-n]`). Commit on the same branch, don't push. "
                   f"Reply with the new commit(s) and what you changed.")
        kind, round_ = 'pipeline fix', None
    elif last == 'S5' and rounds and rounds[-1]['outcome'] == 'changes_requested':
        r = rounds[-1]
        message = (f"Review round {r['n']} (REV-{a.task}-r{r['n']}, on {(r['commit'] or '')[:7]}) came back as "
                   f"changes_requested. The review record follows. Address its findings (findings marked as notes need no "
                   f"action unless you think they help). Commit on the same branch, don't push. Reply with the new "
                   f"commit(s), a `resolves:` list mapping each finding to what you did, and any update to the change "
                   f"request's open questions.\n\n" + open(r['file'], encoding='utf-8').read())
        kind, round_ = f"review round {r['n']} findings", r['n'] + 1
    else:
        report(f"nothing: {a.task}'s last step is {last}; there is no failure or changes_requested review to fix.", ok=False)
    if last == 'S3-failed' and (st.get('last_failure') or {}).get('kind') != 'local check':
        message += _ahead_findings(st)
    message += DESCRIPTION_ASK + BRANCH_RULE
    msg_file = write_tmp(message)
    work = 'answers' if kind == 'answers to open questions' else 'fix'
    if st.get('agent_session'):
        s = run_agent(st, a.task, 'implementation', st['role'], 'fix', resume=st['agent_session'], message=msg_file, round_=round_,
                      step=f'S4 Fix ({kind})', rerun=_fix_rerun(a), work=work)
    else:   # adopted: the original session is unknown, start a fresh agent with the packet and the message
        s = run_agent(st, a.task, 'implementation', st['role'], 'fix', packet=st['packet'], packet_hash=st['packet_hash'],
                      extra=msg_file, round_=round_, step=f'S4 Fix ({kind})', rerun=_fix_rerun(a), work=work)
    os.unlink(msg_file)
    if not s:
        report(f'S4 Fix failed — the agent adapter gave no result for {a.task}.', ok=False)
    if not st.get('agent_session'):
        st['agent_session'] = s['session_id']
    n_out = len(glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.agent-*.md'))) + 1
    out = os.path.join(STATE_DIR, f'{PLAN_ID}-{a.task}.agent-{n_out}.md')
    with open(out, 'w', encoding='utf-8') as f:
        f.write(s['result'])
    st['last_agent_output'] = out
    if extra:   # only now: a run that ended in an error is repeated with the same message, and grants one round (L-068)
        st['extra_rounds'] = int(st.get('extra_rounds') or 0) + 1
    st['steps'].append('S4')
    save_state(a.task, st)
    sh(['git', 'fetch', '--quiet', REMOTE, st['branch']], cwd=st['worktree'], check=False)
    pushed = sh(['git', 'rev-parse', '--verify', '--quiet', f"{REMOTE}/{st['branch']}"], cwd=st['worktree'],
                check=False).returncode == 0
    new = sh(['git', 'log', '--oneline', f"{REMOTE}/{st['branch'] if pushed else BASE}..HEAD"], cwd=st['worktree'],
             check=False).stdout.strip()   # never pushed (before `pr`, or a local check failed): all its commits are new
    print('\n----- agent reply -----\n' + s['result'] + '\n-----------------------')
    pend = _revisions(st, 'pending')
    fpend = _flcs(st, 'pending')
    nxt = (f'sdlc/run pr {a.task} — local checks, push, pipeline; or `sdlc/run task {a.task}` to go on through '
           f'review and merge' if new else 'decide how to continue (no new commits)')
    if fpend:
        nxt = (f"sdlc/run flc {a.task} — the fast-lane agent drafts the change for "
               f"{', '.join(r['question'] for r in fpend)}; or `sdlc/run task {a.task}` (it does that, then waits for "
               f"your approval)")
    elif pend:   # the answer needs new versions first: the change request can't merge before them (merge refuses)
        nxt = (f"sdlc/run revise {a.task} — the owning agents draft {', '.join(_rev_label(r) for r in pend)} for "
               f"{', '.join(r['question'] for r in pend)}; or `sdlc/run task {a.task}` (it does that, then waits for "
               f"your approval of the revision)")
    report(f"S4 Fix — {a.task} ({kind}): agent finished; cost {s['cost_usd']} USD (estimate)\n"
           f"             new commits:\n" + '\n'.join(f'               {c}' for c in (new.splitlines() or ['(none)'])),
           found=([] if s['usage_logged'] else ['usage was NOT logged: the step counts as failed']) +
                 [f"{_rev_label(r)} is pending for {r['question']} ({r['answer']})" for r in pend] +
                 [f"a fast-lane change is pending for {r['question']} ({r['answer']})" for r in fpend],
           nxt=nxt, waiting='your go',
           ok=(bool(new) or bool(pend) or bool(fpend)) and s['usage_logged'] and not s['is_error'])


# ---------------------------------------------------------------- S6 merge
def _harness_fixes(st, t):
    """Acceptance-support paths an implementing task's change request changes: harness fixes (conventions: Task
    execution). Their review is human, whatever the task's review mode."""
    support = (load_scope(ROOT) or {}).get('acceptance_support') or []
    wt = st.get('worktree')
    if role_for(t) != 'coder' or not support or not wt or not os.path.isdir(wt):
        return []
    return [p for p in changed_paths(wt) if matches(p, support)]


def cmd_merge(a):
    """S6: squash-merge the task's change request if the merge rules allow it.

    Before: S1 is done and the change request exists. No fast-lane change or revision may be pending, open, or
    merged but not done. The last review round is approved or escalated, it reviewed the change request's head, and
    the pipeline passed on that head. If the change request was already merged on the platform, it only records S6.
    Changes: with --approve, records your decision on the last review round (and your minutes with --minutes).
    Squash-merges as "PLAN-nnn/TASK-n: <title> (#N)" and adds step S6 and the merge commit to the state file.
    Stops: before merging, waiting for your review and `--approve`, when the review mode is human, the gate is
    per_change_request, the outcome is escalated, or the change touches acceptance-test support code (harness fixes).
    After merging it waits for your go to `records`."""
    t = need_task(a.task)
    st = need_state(a.task, 'S1')
    plat = platform()
    cr = plat.get_change_request(st['change_request']['number'])
    title = f"{PLAN_ID}/{a.task}: {t['title']} (#{cr['number']})"
    rounds = st.get('rounds') or []
    if cr['merged']:
        st['steps'].append('S6'); st['merged'] = {'by': 'human, on the platform', 'commit': None}
        save_state(a.task, st)
        report(f"S6 Merge — {a.task}: {cr['url']} was already merged on the platform.",
               nxt=f'sdlc/run records {a.task} — commits the review rounds and usage entries', waiting='your go')
    fl = _flcs(st, 'pending', 'open') + [r for r in _flcs(st, 'merged') if not _flc_is_done(r['id'])]
    if fl:
        r = fl[0]
        report(f"nothing: {a.task} waits for the fast-lane change that the answer to {r['question']} needs" +
               (f" ({r['id']}, {r['change_request']['url']})." if r.get('id') else ' (not drafted yet).'),
               nxt={'pending': f'`sdlc/run flc {a.task}`', 'open': f'`sdlc/run flc {a.task} --approve` after reviewing it',
                    'merged': f"`sdlc/run done {r.get('id')}`"}[r['status']] + f'; then `sdlc/run task {a.task}`',
               waiting='the fast-lane change', ok=False)
    revs = _revisions(st, 'pending', 'open')
    if revs:   # the task's tests and definition of done change with that version: merging first breaks main
        r = revs[0]
        report(f"nothing: {a.task} waits for {_rev_label(r)}, which the answer to {r['question']} needs" +
               (f" ({r['change_request']['url']})." if r['status'] == 'open' else ' (not drafted yet).'),
               nxt=(f"`sdlc/run revise {a.task} --approve` after reviewing it" if r['status'] == 'open'
                    else f'`sdlc/run revise {a.task}`') + f'; then `sdlc/run task {a.task}`',
               waiting='the revision', ok=False)
    last = rounds[-1] if rounds else None
    if not last or last['outcome'] not in ('approved', 'escalated'):
        report(f"nothing: {a.task} has no approved (or escalated) review round yet.", ok=False)
    if last['commit'] != cr['sha']:
        report(f"nothing: the last review round reviewed {(last['commit'] or '?')[:7]}, but the change request's head is "
               f"{cr['sha'][:7]}. A new commit needs a new review round.", ok=False)
    if not (st.get('pipeline') or {}).get('passed') or st['pipeline'].get('sha') != cr['sha']:
        report(f"nothing: the pipeline hasn't passed on {cr['sha'][:7]}. Run `sdlc/run pr {a.task}`.", ok=False)
    gate = CFG['settings'].get('gate', 'per_milestone')
    harness = _harness_fixes(st, t)
    hands_off = hands_off_for(f'{PLAN_ID}/{a.task}')
    if hands_off and last['outcome'] == 'approved' and second_review_reason(st, t) and not last.get('second'):
        report(f"nothing: {a.task} needs a second reviewer, because {second_review_reason(st, t)}, and the last round had only one.",
               nxt=f'`sdlc/run pr {a.task}`, then `sdlc/run review {a.task}`', ok=False)
    human = (_human_reviews(st, a.task) or bool(harness) and not hands_off or gate == 'per_change_request' and not hands_off
             or last['outcome'] == 'escalated')
    if human and not a.approve:
        why = ('the review mode is human' if _human_reviews(st, a.task) else
               'the outcome is escalated' if last['outcome'] == 'escalated' else
               f"it changes acceptance-test support code (harness fixes: {', '.join(harness)})" if harness and not hands_off else
               'the gate is per_change_request')
        report(f"S6 Merge — {a.task}: waiting for you, because {why}.\n"
               f"             Review {cr['url']} (diff, pipeline, the review summaries), then run "
               f"`sdlc/run merge {a.task} --approve` (add `--minutes M` to log the minutes you spent).",
               waiting='your review and approval', ok=False)
    if a.approve:
        last['human'] = {'decision': 'approved', 'by': os.environ.get('USER', 'human'), 'commit': cr['sha'],
                         'at': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')}
        if a.minutes:
            sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
                f'{PLAN_ID}/{a.task}', '--phase', 'review', '--who', last['human']['by'], '--activity', 'review',
                '--minutes', str(a.minutes)])
    st.pop('merge_refused', None)
    try:
        sha = plat.merge_change_request(cr['number'], title, cr['sha'])
    except RuntimeError as e:   # the platform said no: not a crash, and not a wait for the human's review
        st['merge_refused'] = ' '.join(str(e).split())[:500]
        save_state(a.task, st)
        report(f"S6 Merge — {a.task}: the platform refused to merge {cr['url']}; nothing was merged.",
               found=[st['merge_refused']], nxt=f'once the reason is gone: `sdlc/run task {a.task}`',
               waiting='your decision', ok=False)
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run', 'commit': sha}
    save_state(a.task, st)
    progress(f"Merged {a.task}: {cr['url']}")
    report(f"S6 Merge — {a.task}: {cr['url']} squash-merged as {sha[:7]} ({title}).",
           nxt=f'sdlc/run records {a.task} — commits the review rounds and usage entries', waiting='your go')


# ---------------------------------------------------------------- S7 records
def _review_yaml(text):
    """The review record as YAML: the fenced block that holds `id: REV-`, else the whole text."""
    for block in re.findall(r'```ya?ml\n(.*?)```', text, re.S):
        if re.search(r'^id:\s*REV-', block, re.M):
            return block, 'yaml'
    return text, 'md'


STRICTNESS = ('approved', 'waiting', 'changes_requested', 'escalated')


def _named(value, key='name', val='result'):
    """[(name, value)] of a record's field that is a mapping, or a list of entries instead: `{name, result}`, one-key
    mappings or "name: result" (a reviewer wrote `checks` as a list, and reading it crashed the review of PLAN-003/TASK-27)."""
    if isinstance(value, dict):
        return list(value.items())
    out = []
    for x in value if isinstance(value, list) else []:
        if isinstance(x, dict) and (x.get(key) or x.get('id')):
            out.append((x.get(key) or x.get('id'), x.get(val, x.get('status', x.get('verdict')))))
        elif isinstance(x, dict):
            out += list(x.items())
        elif isinstance(x, str) and ':' in x:
            out.append(tuple(y.strip() for y in x.rsplit(':', 1)))
    return out


def _entries(value):
    """The entries of a record's list as mappings with an `id`; a mapping "id: {…}" or "id: verdict" is read the same way."""
    if isinstance(value, dict):
        value = [{'id': k, **(v if isinstance(v, dict) else {'verdict': v})} for k, v in value.items()]
    return [x for x in value if isinstance(x, dict)] if isinstance(value, list) else []


def check_outcome(record_text, task):
    """Apply the reviewer card's outcome rule to a review record (reviewer card: Severity and outcome).
    Returns (outcome the record supports, [reasons]); the outcome is None when the record can't be checked
    (no REV YAML block, YAML that doesn't parse, a covered AC or an assigned case without a verdict).
    Not counted: findings with `waits_on` or listed in `resolves`, and negative verdicts whose evidence names a
    finding with `waits_on`."""
    body, ext = _review_yaml(record_text or '')
    if ext != 'yaml':
        return None, ['the record has no YAML block with `id: REV-…`']
    try:
        doc = yaml.safe_load(body) or {}
    except yaml.YAMLError as e:
        return None, [f"the record's YAML doesn't parse: {str(e).splitlines()[0]}"]
    if not isinstance(doc, dict):
        return None, ["the record's YAML is not a mapping"]
    ai = doc.get('ai_review') or {}
    if not isinstance(ai, dict):
        return None, ["the record's `ai_review` is not a mapping"]
    if not isinstance(ai.get('findings') or [], (list, dict)) or \
            any(not isinstance(f, dict) for f in (ai.get('findings') if isinstance(ai.get('findings'), list) else [])):
        return None, ["the record's `findings` can't be read"]   # one could be blocking: never read as "none"
    findings = _entries(ai.get('findings'))
    waiting = {str(f.get('id')) for f in findings if f.get('waits_on')}
    cites_waiting = lambda v: bool(waiting) and any(re.search(rf'\b{re.escape(w)}\b', json.dumps(v.get('evidence') or ''))
                                                    for w in waiting)
    why, unverifiable = [], []
    for name, result in _named(doc.get('checks')):
        if str(result).strip().lower() == 'fail':
            why.append(f'check {name} failed')
    for key, required, good in (('acceptance_criteria', task.get('covers') or [], ('met',)),
                                ('test_cases', (task.get('tests') or []) + (task.get('writes_tests') or []), ('proven',)),
                                ('architecture_conformance', [], ('met',))):
        verdicts = {}
        for v in _entries(ai.get(key)):
            if v.get('id'):
                verdicts[str(v['id'])] = v
        unverifiable += [f'{x} has no verdict' for x in required
                         if x not in verdicts and not any(k.endswith('/' + x) or x.endswith('/' + k) for k in verdicts)]
        for vid, v in verdicts.items():
            if str(v.get('verdict')) not in good and not cites_waiting(v):
                why.append(f"{vid}: {v.get('verdict')}")
    resolves = doc.get('resolves') or []
    resolved = {str(x) for x in ([resolves] if isinstance(resolves, str) else resolves)}   # a finding listed again but resolved by this commit
    counted = [f for f in findings if str(f.get('severity')) in ('blocking', 'major') and not f.get('waits_on')
               and str(f.get('id')) not in resolved]
    why += [f"{f.get('id')} ({f.get('severity')}) is open" for f in counted]
    if unverifiable:
        return None, unverifiable
    if why:
        return 'changes_requested', why
    held = sorted(str(f.get('id')) for f in findings if str(f.get('severity')) in ('blocking', 'major')
                  and f.get('waits_on') and str(f.get('id')) not in resolved)
    if held:
        return 'waiting', [f"{', '.join(held)} wait{'s' if len(held) == 1 else ''} on an answer or another change"]
    return 'approved', []


def _all_rounds(st):
    """The review rounds to record: a round with two reviewers gives two files (rN-first, rN), and a first try the
    hands-off run started over gives its rounds as first-try-rN."""
    out = []
    for r in st.get('rounds') or []:
        if r.get('first'):
            out.append({**r['first'], 'n': r['n'], 'name': f"r{r['n']}-first"})
        out.append(r)
    for r in (st.get('first_try') or {}).get('rounds') or []:
        if r.get('file') and os.path.isfile(r['file']):
            out.append({**r, 'name': f"first-try-r{r['n']}"})
    return out


def cmd_records(a):
    """S7: commit the task's closed review rounds and its usage entries to the protected branch.

    Before: S6 is done and S7 isn't.
    Changes: on branch records/PLAN-nnn-TASK-n (its own worktree, from the protected branch), writes each review round
    to sdlc/reviews/PLAN-nnn/TASK-n/rN.yaml (with the outcome check and the human decision, where there was one), the
    usage entries the protected branch lacks to sdlc/usage/ and, in autonomous mode, the Brief's digest entries. Commits
    and pushes them, opens "Records: PLAN-nnn/TASK-n", waits for the pipeline and merges it. Then resets the local
    sdlc/usage/ to the protected branch, removes the task's worktree and adds step S7 to the state file. If the records
    change request is already open (an earlier failed pipeline), it resumes: waits for the pipeline and merges.
    Stops: on a failed pipeline, waiting for your decision; the change request stays open, and running this again
    after `sdlc/run rerun` merges it."""
    need_task(a.task)
    st = need_state(a.task, 'S6')
    if 'S7' in st['steps']:
        report(f'nothing: the records of {a.task} are already committed.', ok=False)
    plat = platform()
    branch = f'records/{PLAN_ID}-{a.task}'
    wt = worktree_path(a.task, 'records')
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"Records: {PLAN_ID}/{a.task} (#{cr['number']})", None,
                                  f'S7 Records — {a.task} (resumed)', f'sdlc/run records {a.task}')
        _records_done(a.task, st, cr, sha, 'resumed: the records change request')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    files = []
    # review rounds
    rdir = os.path.join(wt, 'sdlc', 'reviews', PLAN_ID, a.task)
    os.makedirs(rdir, exist_ok=True)
    comments = None
    for r in _all_rounds(st):
        if r.get('file') and os.path.isfile(r['file']):
            body, ext = _review_yaml(open(r['file'], encoding='utf-8').read())
            if r.get('check') and ext == 'yaml':
                body = body.rstrip() + '\n# outcome check by sdlc/run (the reviewer card\'s rule, applied to this record)\n' + \
                    yaml.safe_dump({'outcome_check': r['check']}, sort_keys=False, allow_unicode=True)
            if r.get('human') and ext == 'yaml':
                body = body.rstrip() + '\n# human decision recorded by sdlc/run\n' + yaml.safe_dump(
                    {'human_decision': r['human']}, sort_keys=False)
        else:   # adopted round: only its summary comment exists
            if comments is None:
                comments = plat.list_comments(st['change_request']['number'])
            match = [c['body'] for c in comments if re.match(rf"\**REV-{a.task}-r{r['n']}\b", c['body'].lstrip())]
            if not match:
                continue
            body, ext = ('Summary comment only: this round ran before sdlc/run, its full record was not kept.\n\n'
                         + match[-1]), 'md'
        path = os.path.join(rdir, f"{r.get('name') or 'r' + str(r['n'])}.{ext}")
        with open(path, 'w', encoding='utf-8') as f:
            f.write(body if body.endswith('\n') else body + '\n')
        files.append(os.path.relpath(path, wt))
    # usage entries: the ones in the local ledgers that the protected branch doesn't have yet
    ufiles, moved = _usage_entries(wt)
    files += ufiles
    brief = autonomy_for(f'{PLAN_ID}/{a.task}')
    deferred = st.get('deferred') or []
    if brief or deferred:   # the digest: what the human didn't decide in this task (orchestrator card: Autonomous mode),
        url = st['change_request']['url']   # and the questions they postponed (--defer, any mode; L-052)
        ents = [{'kind': 'deferred', 'subject': f'{PLAN_ID}/{a.task}', 'link': url,
                 'text': f"{d['question']} postponed; provisional answer: {d['answer']}" +
                         (f" — {d['text']}" if d.get('text') else '')} for d in deferred]
        if brief:
            ents += [{'kind': 'review_mode', 'subject': f'{PLAN_ID}/{a.task}', 'link': url,
                      'text': f"AI review only: no human review for the {st['review_relaxed']} (autonomous mode)"}] \
                if st.get('review_relaxed') else []
            body = plat.get_change_request(st['change_request']['number']).get('body') or ''
            ents += [{'kind': 'decision', 'subject': f'{PLAN_ID}/{a.task}', 'text': d, 'link': url}
                     for d in _decided_items(body) if not any(q['question'] in d for q in deferred)]
        hands = hands_off_for(f'{PLAN_ID}/{a.task}')
        if hands:
            seconds = dict.fromkeys(r['second'] for r in st.get('rounds') or [] if r.get('second'))
            ents += [{'kind': 'review_mode', 'subject': f'{PLAN_ID}/{a.task}', 'link': url, 'risk':
                      'changed tests' if 'existing acceptance tests' in why else 'sensitive code',
                      'text': f'two AI reviews approved it instead of you, because {why}'} for why in seconds]
            ents += [{'kind': 'decision', 'subject': f'{PLAN_ID}/{a.task}', 'link': url, 'risk': 'unsettled question',
                      'text': f"{d['question']}: {d['text']} — decided: {d['answer']}. Why: {d['why']}" +
                              (f" Rejected: {d['rejected']}" if d.get('rejected') else '')} for d in st.get('decided') or []]
        waiting = pending_digest(hands)   # what the run did between two bookkeeping change requests
        dig = _digest_add(wt, brief or brief_of(ROOT, f'{PLAN_ID}/{a.task}'), ents + waiting)
        if dig:
            files.append(dig)
    if not files:
        sh(['git', 'worktree', 'remove', '--force', wt])
        sh(['git', 'branch', '-D', branch])
        drop_worktree(st.get('worktree'), st.get('branch'))
        st['steps'].append('S7')   # nothing left to do: not a task that still owes its records (L-087)
        save_state(a.task, st)
        report(f'S7 Records — {a.task}: no review rounds or usage entries to record; {a.task} is done.')
    sh(['git', 'add', *files], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Records: {PLAN_ID}/{a.task} review rounds and usage'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f"Closed review rounds and usage entries of {PLAN_ID}/{a.task} (Review rule 5; Usage), "
                     f"committed by `sdlc/run records`.\n\n" + '\n'.join(f'- `{f}`' for f in files) + '\n')
    cr = plat.open_change_request(branch, BASE, f'Records: {PLAN_ID}/{a.task}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Records: {PLAN_ID}/{a.task} (#{cr['number']})", wt,
                              f'S7 Records — {a.task}', f'sdlc/run records {a.task}')
    if brief or deferred:
        drop_pending(hands, waiting)
    _records_done(a.task, st, cr, sha, f"{len([f for f in files if '/reviews/' in f])} review round(s) and {moved} "
                  f"usage entr{'y' if moved == 1 else 'ies'}")


def _records_done(task, st, cr, sha, what):
    # the entries now live on the protected branch: drop the local copies so `git pull` brings them back cleanly
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)
    drop_worktree(st.get('worktree'), st.get('branch'))
    st['steps'].append('S7'); st['records'] = {'change_request': cr['url'], 'commit': sha}
    save_state(task, st)
    report(f"S7 Records — {task}: {what} merged to {BASE} via {cr['url']} ({sha[:7]}); task worktree removed.\n"
           f"             {task} is done.",
           nxt='run `git pull`, then `sdlc/run status` to see the next ready tasks',
           waiting='your start signal for the next task')
# ---------------------------------------------------------------- rerun (runner problems)




def cmd_rerun(a):
    """Re-run the failed or cancelled pipeline jobs of a task's change request (TASK-n) or of change request #N.

    Before: the change request exists and has failed or cancelled jobs.
    Changes: asks the platform to re-run those jobs and waits for the pipeline. For a task, records the new pipeline
    result in the state file, and a last step S3-failed becomes S3 when it passes. No agent runs.
    Stops: once the pipeline has finished. Passed: waits for your go (`review` for a task; for a bookkeeping change
    request, the command that opened it, which resumes and merges). Failed: waits for your decision."""
    plat = platform()
    st = None
    if re.fullmatch(r'#?\d+', a.target):
        number = int(a.target.lstrip('#'))
    else:
        need_task(a.target)
        st = load_state(a.target)
        if not st or not st.get('change_request'):
            report(f'nothing: {a.target} has no change request yet.', ok=False)
        number = st['change_request']['number']
    n = plat.rerun_failed_jobs(number)
    if not n:
        report(f'nothing: no failed or cancelled jobs on change request #{number}.', ok=False)
    progress(f'Re-running the failed jobs of {n} workflow run(s) on #{number} — waiting for the pipeline…')
    import time; time.sleep(20)   # let GitHub queue the new attempts before polling
    passed, checks = _wait_pipeline(plat, number, a.target)
    if st is not None:
        cr = plat.get_change_request(number)
        st['pipeline'] = {'passed': passed, 'sha': cr['sha'],
                          'checks': [{'name': c, 'result': r, 'link': l} for c, r, l in checks]}
        if passed and st['steps'][-1] == 'S3-failed':
            st['steps'].append('S3'); st['last_failure'] = None
        if passed:
            st.pop('failures', None)
        elif not conflicted(checks):
            note_failure(plat, st, a.target, cr['sha'])
        save_state(a.target, st)
    nxt = (f'sdlc/run review {a.target}' if st is not None and passed else
           f'sdlc/run fix {a.target}' if st is not None else
           'run the command that opened it again (approve / records): it resumes and merges' if passed else None)
    report(f"rerun — #{number}: pipeline {'PASSED' if passed else 'FAILED again'}:\n" +
           '\n'.join(f'               {r:8} {c}' for c, r, _ in checks),
           nxt=nxt, waiting='your go' if passed else 'your decision', ok=passed)
