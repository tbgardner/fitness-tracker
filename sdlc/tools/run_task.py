"""sdlc/run task (sdlc/tools/run.py): the whole task in one command. It runs the steps of run_steps.py as separate
sdlc/run processes, in order, with fixes, and stops for blocking questions, your review or approval, escalation and
repeated failures."""
import datetime, glob, os, re, shutil, subprocess, sys, yaml
import question_text
from run_core import (ASIDE, BASE, BROKE, HALT, LIMIT_RE, PLAN_ID, PLAN_PATH, REMOTE, ROOT, RUN_PY, STATE_DIR, agent_error,
    autonomy_for, changed_paths, conflicted, failure_logs, hands_off_for, load_state, need_task, over_cost, platform, progress, repeated_failures, report, runner_only,
    save_state, set_aside, sh, tasks_aside, write_tmp)
from run_revise import _queue_revisions, _rev_label, _revisions, _task_reports
from run_questions import (_agent_status, _artifact_now, _round_artifact_version, _waited_artifacts, _waited_questions,
    _outside_blockers, _waiting_report, ignored_answers, stop_on_ignored_answers, stop_on_outside_blockers)
from run_gates import _snapshot, _undo
from run_flc import _flc_is_done, _flc_status_on_disk, _flcs, _queue_flcs
from run_steps import _counted_rounds
from run_worktrees import drop_worktree


PICKS = """No human is available to answer open questions right now. For every open question you raised:
- If a standing answer matches it (`sdlc/agents/_shared.md` §2a, or §8 of `sdlc/constitution.md`), apply it and record
  it as `status: answered`, `blocking: no`, `answer: "SA-n: …"`, under "Decided by standing answer (to confirm)".
- Otherwise, if it can be decided within your task (its allowed paths, its description, the approved artifacts), choose the
  option you recommend, apply it, and record it in the change request description under "Decided by the agent
  (to confirm)": the question, the options, your pick and why.
- If it can't be decided without changing an approved artifact (Change proposal, Architecture, Test design, Plan), without money,
  an account or a platform setting, or without guessing what the human wants, keep it open and mark it
  `blocking: yes`.
Then continue the task as far as you can. Commit on the same branch, don't push. End with your hand-over report;
list any question that is still open with `status: open` and `blocking: yes` or `blocking: no`."""
PICKS_AUTO = PICKS.replace('No human is available to answer open questions right now.',
                           'This task runs in the autonomous run mode: no human answers questions while it runs, and every '
                           'decision you record goes to a digest the human confirms later. Decide as much as you can.') + \
    """

Keep a question open and `blocking: yes` only when deciding it would change the approved Brief, Change proposal or UX design, or
needs money, an account, a secret or a platform setting, or a new version of the Architecture, the Test design or the Plan
(mark that one `changes_artifact: [...]` as usual, with the option you recommend first).

Never "decide" to make a failing check pass by changing what it checks against: sdlc/scope.yaml (what is support code,
what is protected), sdlc/tools, the pipeline's checks, or a test's assertions. A check that blocks work the task asks for
is a blocking question for the human, with the check's output quoted."""


DECIDE_FLC = ('No human is available (hands-off mode). Take the option you recommend for every question of yours, record it with '
              'the options in the record\'s `origin`, and make the change. Stay blocked only if it would change the approved Brief, '
              'Change proposal or UX design, cost money, need an account or a secret, touch production or delete stored data.')


FIND_CAUSE = """The same tests failed again in the pipeline, so the change made after the last failure did not reach their cause:

{tests}

Don't change the app to make them pass until you know why they fail.

1. Read the messages above and in the log below. A message such as "Timeout of 10000ms exceeded" or a lost browser is the cause
   itself: the test ran out of time and no assertion failed.
2. Run exactly these tests here. If they fail here too, find the cause as usual.
3. If they pass here, the difference is between the two machines: speed and time limits, the time zone and the hour, the browser
   and its window, the order and number of tests, what another test left behind. Measure how long each test takes here and compare
   it with its limit. Make the failure appear here (a lower limit, one core, the pipeline's settings), or quote the message that
   proves it. A guess that fits isn't a cause.
4. Only with the cause proven: fix it, in new commits, inside your task's paths. If the fix belongs elsewhere (a limit in a build
   file, a test), change nothing and raise an open question with `needs_change_in: [COMP-n]`. Prefer a shorter or split
   test to a higher limit.
5. If you can't prove a cause, change nothing and say what you ruled out and what you would need. A human decides then.

End your reply with this block, next to your hand-over:

```yaml
diagnosis:
  local: pass        # pass | fail | not_run: these tests on this machine
  cause: found       # found | unknown
  why: ""            # the cause in one or two sentences; for unknown, what you ruled out and what is missing
  evidence: ""       # the message you quote, or how you made the failure appear here
```

```
{logs}
```"""


def _cause(path):
    """(the agent's `diagnosis:` block, None), or (None, what is wrong with it)."""
    text = open(path, encoding='utf-8').read() if path and os.path.isfile(path) else ''
    for b in reversed(re.findall(r'```ya?ml\n(.*?)\n```', text, re.S)):
        if re.search(r'^diagnosis:', b, re.M):
            try:
                d = (yaml.safe_load(b) or {}).get('diagnosis')
            except yaml.YAMLError as e:
                return None, f'its `diagnosis:` block is not valid YAML ({str(e).splitlines()[0]})'
            d = {k: str(d.get(k) or '').strip() for k in ('local', 'cause', 'why', 'evidence')} if isinstance(d, dict) else {}
            if d.get('cause') not in ('found', 'unknown'):
                return None, 'its `diagnosis:` block has no `cause: found` or `cause: unknown`'
            lacks = [k for k in ('why', 'evidence') if not d[k] and (k == 'why' or d['cause'] == 'found')]
            return (None, f"its `diagnosis:` block has no {' and no '.join(lacks)}") if lacks else (d, None)
    return None, 'it has no `diagnosis:` block'


def _step(task, label, args, log, out=None):
    """Run one sdlc/run step as its own process, log its start and finish, stream its output (and append its lines to
    `out`). Returns the exit code."""
    t0 = datetime.datetime.now()
    head = f"━━ [{t0:%H:%M:%S}] ▶ {label} — {task} — started"
    print('\n' + head, flush=True); log.write(head + '\n'); log.flush()
    p = subprocess.Popen([sys.executable, RUN_PY, *args], cwd=ROOT, text=True,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    for line in p.stdout:
        sys.stdout.write(line); log.write(line)
        if out is not None:
            out.append(line)
    p.wait()
    t1 = datetime.datetime.now()
    mins, secs = divmod(int((t1 - t0).total_seconds()), 60)
    tail = f"━━ [{t1:%H:%M:%S}] {'✓' if p.returncode == 0 else '✗'} {label} — {task} — finished in {mins}m{secs:02d}s" \
           f"{'' if p.returncode == 0 else ' (step reported a problem)'}"
    print(tail, flush=True); log.write(tail + '\n'); log.flush()
    return p.returncode


class _Again(Exception):
    """Hands-off mode: the task was started over; drive it from its first step."""


class _TaskRun:
    """One `sdlc/run task` call: its log, its limits, and what to do next in each state the task can be in.
    Each state's method runs one step and returns True (cmd_task looks at the task again), or stops the command; the
    methods for revisions and fast-lane changes return None when they have nothing to do."""

    def __init__(self, a):
        self.task = a.task
        self.t = need_task(self.task)
        if self.t.get('executor') == 'human':
            report(f'nothing: {self.task} is a human task; `sdlc/run start {self.task}` shows its runbook.', ok=False)
        os.makedirs(STATE_DIR, exist_ok=True)
        self.log_path = os.path.join(STATE_DIR, f'{PLAN_ID}-{self.task}.task.log')
        self.log = open(self.log_path, 'a', encoding='utf-8', buffering=1)   # by line: it can be followed
        self.log.write(f"\n=== sdlc/run task {self.task} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
        self.brief = autonomy_for(f'{PLAN_ID}/{self.task}')   # orchestrator card: Autonomous mode
        self.hands = bool(hands_off_for(f'{PLAN_ID}/{self.task}'))   # orchestrator card: Hands-off mode
        self.out, self.rc = '', 0   # what the last step printed, and its exit code
        self.limits = {'picks': 2 if self.brief else 1, 'pipeline_fixes': 2, 'conflict_fixes': 2, 'reruns': 1}
        if self.hands:
            print(f'{self.task}: hands-off run mode ({self.brief}): agents review, fix, decide and approve; what they can\'t '
                  f'settle is set aside, and every decision goes to the digest.', flush=True)
        elif self.brief:
            print(f'{self.task}: autonomous run mode ({self.brief}): agents decide their questions, AI gates approve '
                  f'revisions and fast-lane records; every decision goes to the digest.', flush=True)

    def run(self, label, args, refund=None, soft=False):
        """One step; returns its exit code. `refund`: the counter to give back when it recorded nothing; `soft`: the caller
        handles a step that failed and changed nothing."""
        before = len((load_state(self.task) or {}).get('steps') or [])
        out = []
        rc = _step(self.task, label, args, self.log, out)
        after = len((load_state(self.task) or {}).get('steps') or [])
        if rc == BROKE and after == before:   # it broke, it didn't decide: a lost connection or a crash often passes (L-084)
            print(f'{self.task}: {label} broke; it runs once more.', flush=True)
            out = []
            rc = _step(self.task, f'{label}, once more', args, self.log, out)
            after = len((load_state(self.task) or {}).get('steps') or [])
        self.out, self.rc = ''.join(out), rc
        if rc in (ASIDE, HALT):   # the step set the task aside itself, or found what the whole run has to stop for
            self.log.write(f'STOP: {label} ended with exit code {rc}\n'); self.log.close()
            sys.exit(rc)
        if rc != 0 and after == before and refund:   # the step recorded nothing (e.g. an agent error): give the try back
            st_r = load_state(self.task)
            st_r['auto'][refund] = max(0, st_r['auto'].get(refund, 0) - 1)
            save_state(self.task, st_r)
        if rc != 0 and self.hands and self.limit():   # nothing is wrong with the task: `auto` waits, then goes on
            self.stop(f'task — {self.task}: an agent is at its usage limit.', nxt=f'`sdlc/run task {self.task}` once it has reset')
        if soft:
            return rc
        if rc != 0 and after == before and args[0] not in ('rerun', 'merge', 'pr', 'review'):
            self.stop(f'task — {self.task}: {label} failed and changed nothing (see above).',
                      nxt=f'once the cause is gone, `sdlc/run task {self.task}` again: it resumes from the same step')
        return rc

    def limit(self):
        said = agent_error(self.out) if self.rc != 0 else None
        return bool(said and LIMIT_RE.search(said))

    def give_up(self, done, found, again):
        """Hands-off mode, in place of a stop: start the task over once with a fresh agent (`again`), else set it aside for
        the end of the run. A merged task can do neither: the whole run stops."""
        st = load_state(self.task) or {}
        why = done.replace(f'task — {self.task}: ', '')
        if 'S6' in (st.get('steps') or []):
            self.log.write(f'STOP: {done}\n'); self.log.close()
            report(done, found=found, nxt=f'`sdlc/run task {self.task}` once the cause is gone', waiting='you', code=HALT)
        if again and not st.get('first_try'):
            self.start_over(st, why, found)
            raise _Again
        url = (st.get('change_request') or {}).get('url')
        set_aside(self.brief, self.task, why, found, url)
        if url:
            f = write_tmp(f'**Set aside** by the hands-off run: {why}\n\n' + ''.join(f'- {x}\n' for x in found or []) +
                          '\nThe run goes on with the other tasks; the human decides this one at the end.\n')
            try:
                platform().comment(st['change_request']['number'], f)
            except Exception as e:   # a note only: never lose the reason because of it
                print(f'(no comment on {url}: {e})', flush=True)
            os.unlink(f)
        self.log.write(f'SET ASIDE: {done}\n'); self.log.close()
        report(f'{self.task} is set aside: {why}', found=found, nxt='the run goes on with the other tasks', code=ASIDE)

    def start_over(self, st, why, found):
        """Drop the first try (its change request, branch and worktree) and start again from the protected branch, with a
        fresh agent that gets what the first one ran into. Its review rounds and decisions are kept for the records."""
        progress(f'{self.task} starts over once with a fresh agent: {why}')
        reports = [p for p in ((st.get('rounds') or [{}])[-1].get('file'), st.get('last_agent_output')) if p and os.path.isfile(p)]
        keep = os.path.join(STATE_DIR, f'{PLAN_ID}-{self.task}.first-try')
        shutil.rmtree(keep, ignore_errors=True)
        os.makedirs(keep)
        diff = sh(['git', 'diff', f'{REMOTE}/{BASE}...HEAD'], cwd=st['worktree'], check=False).stdout \
            if os.path.isdir(st.get('worktree') or '') else ''
        notes = os.path.join(ROOT, '.sdlc', 'packets', f'{PLAN_ID}-{self.task}.start-over.md')
        failure = (st.get('last_failure') or {}).get('output') or ''
        os.makedirs(os.path.dirname(notes), exist_ok=True)
        with open(notes, 'w', encoding='utf-8') as f:
            f.write(f"## An earlier try at this task was dropped\n\nAnother agent tried this task on its own branch, and it was given "
                    f"up: {why}\n\n" + ''.join(f'- {x}\n' for x in found or []) +
                    "\nStart fresh from the protected branch. Don't repeat what failed: read what stopped it, find the cause first, "
                    "and choose another approach where the old one is the cause. Nothing of the old branch is merged.\n" +
                    ''.join(f"\nDecided for this task already (apply it): {d['question']}: {d['answer']}\n" for d in st.get('decided') or []) +
                    (f'\n### The last failure\n\n```\n{failure[-6000:]}\n```\n' if failure else '') +
                    ''.join(f'\n### {os.path.basename(p)}\n\n{open(p, encoding="utf-8").read()[-12000:]}\n' for p in reports) +
                    (f'\n### Its change, for reference only\n\n```diff\n{diff[:30000]}\n```\n' if diff else ''))
        if st.get('change_request'):
            f = write_tmp(f'Closed by the hands-off run: {why} {self.task} starts over once with a fresh agent, in a new change request.\n')
            plat = platform()
            plat.comment(st['change_request']['number'], f)
            os.unlink(f)
            plat.close_change_request(st['change_request']['number'])
        if st.get('branch'):
            drop_worktree(st['worktree'], st['branch'])
            sh(['git', 'branch', '-D', st['branch']], check=False)
            sh(['git', 'push', '--quiet', REMOTE, '--delete', st['branch']], check=False)
        moved = {}
        for p in glob.glob(os.path.join(STATE_DIR, f'{PLAN_ID}-{self.task}.*')):
            if os.path.isfile(p) and p != self.log_path:
                moved[p] = os.path.join(keep, os.path.basename(p))
                shutil.move(p, moved[p])
        rounds = [{**r, 'file': moved.get(r.get('file'), r.get('file')),
                   **({'first': {**r['first'], 'file': moved.get(r['first'].get('file'), r['first'].get('file'))}} if r.get('first') else {})}
                  for r in st.get('rounds') or []]
        if self.run('S1 Start, once more', ['start', self.task], soft=True) != 0:
            set_aside(self.brief, self.task, f'{why} It could not be started over.', found)
            report(f'{self.task} is set aside: it could not be started over.', found=found, code=ASIDE)
        new = load_state(self.task)
        new['first_try'] = {'why': why, 'notes': notes, 'rounds': rounds, 'change_request': st.get('change_request')}
        for k in ('decided', 'deferred', 'answers', 'failures'):   # failures: the same tests failing again count from the first try on
            if st.get(k):
                new[k] = st[k]
        save_state(self.task, new)

    def decide(self, st, auto):
        """Hands-off mode: a separate agent decides what is left open (`sdlc/run decide`), at most twice per task."""
        if not self.hands or auto.get('decides', 0) >= 2:
            return False
        auto['decides'] = auto.get('decides', 0) + 1
        save_state(self.task, st)
        self.run(f"Decision {auto['decides']} (deciding agent)", ['decide', self.task], refund='decides')
        return True

    def redraft(self, st, auto, what, label):
        """Hands-off mode: a drafted fast-lane change or revision wasn't approved or merged; its agent fixes the findings, at
        most twice."""
        n = auto.setdefault('redrafts', {}).get(label, 0)
        if not self.hands or n >= 2:
            return False
        auto['redrafts'][label] = n + 1
        save_state(self.task, st)
        return self.run(f'{label}: fix of its findings, round {n + 1}', ['redraft', self.task, what], soft=True) == 0

    def stop(self, done, found=None, nxt=None, waiting='your decision', ok=False, again=True):
        if self.hands and not ok and not self.limit():
            self.give_up(done, found, again)
        # The same stop again, with nothing new since (PLAN-001/TASK-20 stopped 7 times on one report): say so, so
        # the next command is the answer, not another `sdlc/run task`.
        s = load_state(self.task) or {}
        out = s.get('last_agent_output')
        sig = [done, out, os.path.getmtime(out) if out and os.path.isfile(out) else None, len(s.get('steps') or [])]
        prev = s.get('last_stop') or {}
        if s and prev.get('sig') == sig:
            found = [f"the same stop as at {prev.get('at')}: nothing changed since. Running `sdlc/run task {self.task}` "
                     f"again won't move it; do what Next says first"] + (found or [])
        elif s:
            s['last_stop'] = {'sig': sig, 'at': datetime.datetime.now().strftime('%H:%M')}
            save_state(self.task, s)
        self.log.write(f'STOP: {done}\n'); self.log.close()
        report(done, found=found, nxt=nxt, waiting=waiting, ok=ok)

    def send_answers(self, a, answers):
        """The human's answers first (the fix step, S4); then the task goes on from there."""
        args = ['fix', self.task] + [y for x in answers for y in ('--answer', x)]
        args += [y for x in getattr(a, 'defer', None) or [] if x.strip() for y in ('--defer', x.strip())]
        args += (['--message', a.message] if a.message else []) + (['--no-post'] if a.no_post else []) + \
            (['--force'] if a.force else []) + (['--revise'] if a.revise else []) + \
            (['--no-revise'] if getattr(a, 'no_revise', False) else [])
        if self.run('S4 Fix — your answers (agent)', args) != 0 and \
                (load_state(self.task) or {}).get('steps', [''])[-1] != 'S4':
            self.stop(f'task — {self.task}: the fix with your answers did not run (see above).')

    def late_answers(self, st):
        """An answer can come before the agent says what its question needs ("answered, needs_change_in: [COMP-8]" stands only
        in its reply): queue that change now, from the answer the human gave, instead of asking for it again."""
        said = question_text.read_all(open(f, encoding='utf-8').read() for f in _task_reports(self.task))
        named = lambda q: set((said.get(q, {}).get('needs') or []) + (said.get(q, {}).get('arts') or []))
        left = {q: r['answer'] for q, r in (st.get('answers') or {}).items() if not r.get('started') and not r.get('closes') and
                not (r.get('declined') and named(q) <= set(r['declined']))}   # the deciding agent knew it when it answered
        if not left:
            return False
        new = _queue_flcs(st, self.task, list(left.values()))
        ignored = {q: x for q, x, _ in ignored_answers(self.task, st)}
        new += _queue_revisions(st, self.task, [x for q, x in ignored.items() if q in left and not st['answers'][q].get('no_revise')], False)
        for r in new:
            st['answers'][r['question']]['started'] = True
            print(f"{self.task}: your answer to {r['question']} (\"{r['answer']}\") needs a change in "
                  f"{', '.join(r.get('components') or r['artifacts'])}: started now.", flush=True)
        if new:
            save_state(self.task, st)
        return bool(new)

    def fast_lane(self, st):
        """An answer needs another component's change: draft it, approve it (AI gate), mark it done, or stop."""
        if _flcs(st, 'pending'):   # an answer needs another component's change: the fast-lane agent drafts it
            rc = self.run('Fast-lane change (fast-lane agent)', ['flc', self.task], soft=self.hands)
            if rc != 0 and _flcs(load_state(self.task), 'pending'):   # hands-off: it decides its own questions, once
                if self.run('Fast-lane change, once more (its agent decides)', ['flc', self.task, '--answer', DECIDE_FLC],
                            soft=True) != 0 and _flcs(load_state(self.task), 'pending'):
                    self.stop(f"task — {self.task}: no fast-lane change could be made for "
                              f"{', '.join(r['question'] for r in _flcs(st, 'pending'))}.", again=False)
            return True
        if _flcs(st, 'open') and self.brief:
            r = _flcs(st, 'open')[0]
            if self.run(f"Fast-lane change {r['id']} — AI gate, merge, done",
                        ['flc', self.task, '--approve', '--agent'], soft=self.hands) != 0:
                if self.hands and not _flcs(load_state(self.task), 'open') or \
                        self.redraft(load_state(self.task), load_state(self.task)['auto'], 'flc', r['id']):
                    return True
                self.stop(f"task — {self.task}: the AI gate did not approve {r['id']} (see above); it is yours to "
                          f"decide.",
                          found=[f"fast-lane change: {r['change_request']['url']}"],
                          nxt=f"review it, then `sdlc/run flc {self.task} --approve`; then `sdlc/run task {self.task}`",
                          waiting='your review and approval of the fast-lane change', again=False)
            return True
        if _flcs(st, 'open'):
            r = _flcs(st, 'open')[0]
            self.stop(f"task — {self.task}: waits for your approval of {r['id']}, drafted from the answer to "
                      f"{r['question']}.",
                      found=[f"fast-lane change: {r['change_request']['url']}"],
                      nxt=f"review it, then `sdlc/run flc {self.task} --approve` (merges it and marks it done); then "
                          f"`sdlc/run task {self.task}`", waiting='your review and approval of the fast-lane change')
        merged = _flcs(st, 'merged')
        if self.brief and any(_flc_status_on_disk(r['id']) != 'done' for r in merged if not r.get('applied')):
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)   # `done` marks it on the protected branch only
        undone = [r for r in merged if not _flc_is_done(r['id'])]
        if undone and self.brief and not st.get('auto_done_tried', {}).get(undone[0]['id']):
            st.setdefault('auto_done_tried', {})[undone[0]['id']] = True
            save_state(self.task, st)
            self.run(f"Mark {undone[0]['id']} done (autonomous)", ['done', undone[0]['id'], '--agent'])
            return True
        if undone:
            self.stop(f"task — {self.task}: {undone[0]['id']} is merged but not marked done (or your checkout is "
                      f"behind).",
                      nxt=f"`git pull`, `sdlc/run done {undone[0]['id']}`, then `sdlc/run task {self.task}`",
                      waiting='the fast-lane record to be done')

    def revision(self, st):
        """An answer needs new artifact versions: draft them, approve them (AI gate), or stop."""
        if _revisions(st, 'pending'):   # an answer needs new versions: the owning agents draft them
            if self.run('Revision (design / test-design / planning agents)', ['revise', self.task], soft=self.hands) != 0 and \
                    self.run('Revision, once more', ['revise', self.task], soft=True) != 0:
                self.stop(f"task — {self.task}: the new version its question needs could not be drafted.", again=False)
            return True
        opened = _revisions(st, 'open')
        if opened and self.brief:
            r = opened[0]
            if self.run(f'Revision {_rev_label(r)} — AI gate', ['revise', self.task, '--approve', '--agent'],
                        soft=self.hands) != 0:
                if self.hands and not _revisions(load_state(self.task), 'open') or \
                        self.redraft(load_state(self.task), load_state(self.task)['auto'], 'revise', _rev_label(r)):
                    return True
                self.stop(f"task — {self.task}: the AI gate did not approve {_rev_label(r)} (see above); it is yours "
                          f"to decide.",
                          found=[f"revision: {r['change_request']['url']}"],
                          nxt=f"review it, then `sdlc/run revise {self.task} --approve`; then `sdlc/run task {self.task}`",
                          waiting='your review and approval of the revision', again=False)
            return True
        if opened:
            r = opened[0]
            self.stop(f"task — {self.task}: waits for your approval of {_rev_label(r)}, drafted from the answer to "
                      f"{r['question']}.", found=[f"revision: {r['change_request']['url']}"],
                      nxt=f"review it, then `sdlc/run revise {self.task} --approve`; then `sdlc/run task {self.task}`",
                      waiting='your review and approval of the revision')

    def bring_up_to_date(self, st, last):
        """Merged revisions and fast-lane changes the branch hasn't taken yet: the agent merges and applies them."""
        todo = [r for r in _revisions(st, 'merged') if not r.get('applied')]
        ftodo = [r for r in _flcs(st, 'merged') if not r.get('applied')]
        if (todo or ftodo) and last in ('S2', 'S3', 'S4'):   # after a failed pipeline, its fix comes first
            parts = []
            if todo:
                if self.hands:
                    sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
                v = max(int(r['version']) for r in todo)
                fresh = yaml.safe_load(open(PLAN_PATH, encoding='utf-8'))
                if int(fresh.get('version') or 0) < v or fresh.get('status') != 'approved':
                    self.stop(f"task — {self.task}: {PLAN_ID} v{v} is merged, but your checkout has "
                              f"v{fresh.get('version')} ({fresh.get('status')}).",
                              nxt=f'`git pull` on {BASE}, then `sdlc/run task {self.task}`', waiting='your pull')
                others = sorted({f'{k} v{x}' for r in todo for k, x in (r.get('versions') or {}).items()
                                 if k != PLAN_ID})
                parts.append(f"{', '.join(others + [f'{PLAN_ID} v{v}'])} {'are' if others else 'is'} approved and on "
                             f"{BASE}, made from the answer to {', '.join(r['question'] for r in todo)}. Check this "
                             f"task against {'them' if others else 'it'}: its tests, definition_of_done and depends_on" +
                             (", and the changed Architecture sections it builds" if others else '') +
                             "; change code or tests only where the new versions ask for it, and close the "
                             "questions they answer.")
            if ftodo:
                parts.append(f"{', '.join(sorted({r['id'] for r in ftodo}))} is done and on {BASE}: it resolves "
                             f"{', '.join(r['question'] for r in ftodo)}. Close those questions in your report "
                             f"(\"resolved by FLC-…\") and rerun what they blocked." +
                             ''.join(f" The human decided, for that change: {d}." for d in
                                     dict.fromkeys(d for r in ftodo for d in r.get('decisions') or [])))
            label = ' and '.join(([f'{PLAN_ID} v{v}'] if todo else []) + sorted({r['id'] for r in ftodo}))
            msg = write_tmp(f"Merge {REMOTE}/{BASE} into this branch.\n\n" + '\n\n'.join(parts) +
                            "\n\nCommit, don't push, and end with your hand-over report (with the complete change "
                            "request description if it changed: the definition of done, the cases, the questions).")
            before = len(st['steps'])
            self.run(f'S4 Fix — bring {self.task} up to {label} (agent)',
                     ['fix', self.task, '--message', msg, '--no-post', '--force'])
            os.unlink(msg)
            st2 = load_state(self.task)
            if len(st2['steps']) > before:
                for r in (st2.get('revisions') or []) + (st2.get('flcs') or []):
                    if r.get('status') == 'merged':
                        r['applied'] = True
                save_state(self.task, st2)
            return True

    def after_agent(self, st, auto):
        """S2 or S4 done: one round of the agent's own picks, a stop for questions or no change, or S3."""
        status, open_q, blocking = _agent_status(st.get('last_agent_output'))
        # A question the agent may still decide itself gets one picks round. `partial` with no open question is
        # not one: agents reported it for checks they can't run locally (no Android SDK, tests against dev), and
        # the pipeline and the review judge the rest (PLAN-001/TASK-19, TASK-20).
        needs = status == 'blocked' or open_q
        if needs and auto['picks'] < self.limits['picks']:
            auto['picks'] += 1
            save_state(self.task, st)
            msg = write_tmp(PICKS_AUTO if self.brief else PICKS)
            self.run(f"S4 Fix — the agent decides its open questions (round {auto['picks']})",
                       ['fix', self.task, '--message', msg, '--no-post'], refund='picks')
            os.unlink(msg)
            return True
        if status == 'blocked' or (open_q and (blocking or status == 'partial')):
            if open_q and self.decide(st, auto):
                return True
            self.stop(f'task — {self.task}: the agent still has blocking open questions after its own picks.',
                      found=[f"open: {', '.join(open_q)}" if open_q else 'no open question listed (hand-over blocked)',
                             f"its last report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}",
                             f'hand-over status: {status or "not stated"}'],
                      nxt=f'answer them: `sdlc/run task {self.task} --answer "Q-…: option …"` (one --answer per '
                          f'question, or --message <file>); it sends the answers, then goes on', again=not open_q)
        if not st.get('change_request') and not changed_paths(st['worktree']):
            # Nothing to push (PLAN-001/TASK-48: the controls existed; only e2e runs against dev could prove the
            # case). S3 would only refuse; the proof is in the protected branch's pipeline runs.
            cases = ', '.join(self.t.get('tests') or []) or 'its cases'
            if self.hands and self.run(f'Close without a change ({cases} on dev)', ['close', self.task, '--agent'], soft=True) == 0:
                return True
            self.stop(f"task — {self.task}: the agent changed nothing (hand-over {status or 'without a status'}).",
                      found=([] if status == 'no_change' else
                             [f"the hand-over says {status or 'nothing'}, but the branch has no commits: treat it as "
                              f"no_change (nothing to change) only if its evidence shows that"]) +
                            [f"its report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}",
                             f"proof needed: {cases} passing in pipeline runs of {BASE} (post-deployment, nightly) "
                             f"that contain "
                             f"{sh(['git', 'rev-parse', '--short', 'HEAD'], cwd=st['worktree']).stdout.strip()}"],
                      nxt=f"when those runs have finished: if {cases} pass, `sdlc/run close {self.task} --evidence "
                          f"<run link> [--evidence …]`; if not, save the failure to a file and `sdlc/run task "
                          f"{self.task} --message <file>`",
                      waiting='the pipeline runs, then your decision', again=False)
        if status == 'partial':
            print(f'{self.task}: the hand-over says partial with no open question; the pipeline and the review '
                  f'decide whether anything is missing.', flush=True)
        if self.run('S3 Change request (local checks, push, pipeline)', ['pr', self.task]) != 0:
            st2 = load_state(self.task)
            if st2['steps'][-1] not in ('S3', 'S3-failed'):
                self.stop(f'task — {self.task}: S3 could not run (see above).')
        return True

    def pipeline_failed(self, st, auto):
        """S3 failed: re-run runner problems once, send failures to the agent twice, then stop. When the agent answered a
        pipeline failure without a commit (it is not the task's own), the failed jobs run again once first. A change request
        that conflicts with the protected branch has no pipeline: the agent merges that branch, which is no failure of the task."""
        checks = (st.get('pipeline') or {}).get('checks') or []
        local = (st.get('last_failure') or {}).get('kind') == 'local check'
        if not local and conflicted(checks):
            if auto.get('conflict_fixes', 0) < self.limits['conflict_fixes']:
                auto['conflict_fixes'] = auto.get('conflict_fixes', 0) + 1
                save_state(self.task, st)
                self.run(f'S4 Fix — merge {BASE} into the branch: they conflict (agent)', ['fix', self.task], refund='conflict_fixes')
                return True
            self.stop(f"task — {self.task}: the change request still conflicts with {BASE} after "
                      f"{self.limits['conflict_fixes']} merges.", found=[f"change request: {(st.get('change_request') or {}).get('url')}"],
                      nxt=f'merge {REMOTE}/{BASE} into its branch in the worktree, then `sdlc/run task {self.task}`')
        runner = (not local) and runner_only(checks)
        if runner and auto['reruns'] < self.limits['reruns']:
            auto['reruns'] += 1
            save_state(self.task, st)
            self.run('Re-run of cancelled pipeline jobs', ['rerun', self.task])
            return True
        sha = None if local else (st.get('pipeline') or {}).get('sha')
        if sha and auto.get('fixed_sha') == sha and auto.get('same_commit_reruns', 0) < self.limits['reruns']:
            # The same commit failed, the agent saw why and changed nothing: the same log again tells it nothing new
            # (PLAN-003/TASK-11 used up both fixes that way). One re-run tells a real failure from an unstable one.
            auto['same_commit_reruns'] = auto.get('same_commit_reruns', 0) + 1
            save_state(self.task, st)
            print(f'{self.task}: the agent changed nothing for the pipeline failure on {sha[:7]}; its failed jobs run '
                  f'again once.', flush=True)
            self.run('Re-run of the failed pipeline jobs', ['rerun', self.task])
            return True
        again = [] if local else repeated_failures(st)
        if again:
            return self.find_cause(st, auto, again)
        if auto['pipeline_fixes'] < self.limits['pipeline_fixes']:
            auto['pipeline_fixes'] += 1
            auto['fixed_sha'] = sha
            save_state(self.task, st)
            self.run(f"S4 Fix — {'local check' if local else 'pipeline'} failure (agent)", ['fix', self.task],
                     refund='pipeline_fixes')
            return True
        self.stop(f"task — {self.task}: the {'local checks' if local else 'pipeline'} still fail after "
                  f"{self.limits['pipeline_fixes']} fixes.",
                  nxt=f'look at the failure; `sdlc/run fix {self.task}` or decide')

    def find_cause(self, st, auto, again):
        """The same tests failed in two pipelines, so the change made for the first failure missed the cause (L-099). The agent looks
        for the cause before anything else changes. A task whose cause isn't found, or whose tests fail again after it was,
        goes to the human; a fresh agent would only start guessing anew."""
        said = [f"{t}: {next(f['tests'][t] for f in reversed(st['failures']) if t in f['tests']) or 'no message'}" for t in again]
        url = (st.get('change_request') or {}).get('url')
        nxt = f'`sdlc/run task {self.task} --message <file>` with what the cause is or where to look'
        if set(again) & set(auto.get('causes') or {}) or auto.get('cause_rounds', 0) >= 2:
            known = [f'the cause given before: {c}' for c in dict.fromkeys((auto.get('causes') or {}).get(t) for t in again) if c]
            self.stop(f'task — {self.task}: the same tests still fail in the pipeline, after their cause was looked for.',
                      found=said + known + [f'change request: {url}'], nxt=nxt, again=False)
        auto['cause_rounds'] = auto.get('cause_rounds', 0) + 1
        auto['fixed_sha'] = (st.get('pipeline') or {}).get('sha')
        save_state(self.task, st)
        wt, extra = st['worktree'], ''
        head, before = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip(), _snapshot(wt)
        logs = failure_logs(platform(), st['change_request']['number'], self.task)
        for _ in range(2):
            steps = len(st['steps'])
            msg = write_tmp(FIND_CAUSE.format(tests='\n'.join(f'- {x}' for x in said), logs=logs) + extra)
            self.run('S4 Fix — the same tests failed again: find the cause first (agent)',
                     ['fix', self.task, '--message', msg, '--no-post'], refund='cause_rounds')
            os.unlink(msg)
            st = load_state(self.task)
            if len(st['steps']) == steps:
                self.stop(f'task — {self.task}: the agent that looks for the cause did not run (see above).')
            found, problem = _cause(st.get('last_agent_output'))
            if found and found['cause'] == 'found':
                st['auto'].setdefault('causes', {}).update({t: found['why'] for t in again})
                save_state(self.task, st)
                progress(f"{self.task}: the cause of the repeated failure: {found['why']}")
                return True
            _undo(wt, head, before)   # no change without a cause
            if found:
                break
            extra = f'\n\nYour last reply could not be used, and its changes were undone: {problem}.'
        st['steps'].append('S3-failed')   # nothing changed: the same failure is still the task's last result
        save_state(self.task, st)
        self.stop(f'task — {self.task}: the same tests failed twice in the pipeline and the agent did not find out why.',
                  found=said + [f"what it found: {found['why']}" if found else f'its answer: {problem}',
                                f"in its own run: {found['local']}" if found else 'no run of its own reported', f'change request: {url}'],
                  nxt=nxt, again=False)

    def review(self, st, auto):
        """S3 passed: the review (S5), unless open questions come first."""
        auto['pipeline_fixes'] = auto['conflict_fixes'] = auto['cause_rounds'] = 0
        auto.pop('causes', None)
        save_state(self.task, st)
        # Questions first: a review of work that waits on an answer only repeats the question as a finding until
        # round 3 escalates (PLAN-001/TASK-14, TASK-16, TASK-20).
        _, open_q, blocking_q = _agent_status(st.get('last_agent_output'))
        if open_q and self.brief and not blocking_q:
            print(f"{self.task}: open, not blocking: {', '.join(open_q)}; the autonomous run reviews anyway (they are in "
                  f"the change request for the digest).", flush=True)
        elif open_q and self.decide(st, auto):
            return True
        elif open_q:
            self.stop(f'task — {self.task}: the agent\'s last report has open questions; answer them before the review.',
                      found=[f"open: {', '.join(open_q)}",
                             f"its last report: {os.path.relpath(st.get('last_agent_output') or '', ROOT)}"],
                      nxt=f'`sdlc/run task {self.task} --answer "Q-…: option …"` (one per question; it sends the '
                          f'answers, then goes on), or `sdlc/run review {self.task}` to review anyway', again=False)
        n = len(st.get('rounds') or []) + 1
        if self.run(f'S5 Review — round {n} (fresh agent)', ['review', self.task]) != 0 and \
                load_state(self.task)['steps'][-1] != 'S5':
            self.stop(f'task — {self.task}: the review could not run (see above).')
        return True

    def after_review(self, st, auto):
        """S5 done: a fix for the findings, the waiting outcome, a stop, or the merge (S6)."""
        outcome = (st.get('rounds') or [{}])[-1].get('outcome')
        if outcome == 'changes_requested':
            self.run('S4 Fix — review findings (agent)', ['fix', self.task])
            return True
        if outcome == 'waiting':
            return self.review_waits(st, auto)
        if outcome == 'escalated':
            self.stop(f'task — {self.task}: escalated after {_counted_rounds(st.get("rounds") or [])} review rounds.',
                      nxt=f'review {st["change_request"]["url"]}; then `sdlc/run merge {self.task} --approve`, or one more '
                          f'round with your diagnosis: `sdlc/run task {self.task} --message <file>`')
        if outcome != 'approved':
            self.stop(f'task — {self.task}: the review outcome is {outcome!r}.')
        if self.run('S6 Merge', ['merge', self.task]) != 0:
            st2 = load_state(self.task)
            if st2.get('merge_refused') and 'S6' not in st2['steps']:
                if self.hands and not st2['auto'].get('merge_fix'):   # most often a conflict with what merged meanwhile
                    st2['auto']['merge_fix'] = True
                    save_state(self.task, st2)
                    msg = write_tmp(f"The change is approved, but the platform refused the merge: {st2['merge_refused']}\n\nMerge "
                                    f"{REMOTE}/{BASE} into this branch, resolve any conflict so that both sides keep working, and "
                                    f"run your checks. Commit, don't push, and end with your hand-over report.")
                    self.run('S4 Fix — the merge was refused (agent)', ['fix', self.task, '--message', msg, '--no-post'])
                    os.unlink(msg)
                    return True
                self.stop(f'task — {self.task}: approved, but the platform refused the merge.',
                          found=[f"change request: {st2['change_request']['url']}", st2['merge_refused']],
                          nxt=f'once the reason is gone (a check still running or failed, a conflict): '
                              f'`sdlc/run task {self.task}` merges it')
            if 'S6' not in st2['steps']:
                self.stop(f'task — {self.task}: approved by the AI review; it waits for YOUR review and approval.',
                          found=[f"change request: {st['change_request']['url']}",
                                 f"review mode: {st.get('review_mode')}"],
                          nxt=f'review it, then `sdlc/run merge {self.task} --approve [--minutes M]` and '
                              f'`sdlc/run task {self.task}` to finish (records)',
                          waiting='your review and approval')
        return True

    def review_waits(self, st, auto):
        """The review waits on answers or artifact versions: a fix once they are there, the agent's picks (autonomous),
        or a stop."""
        last_round = (st.get('rounds') or [{}])[-1]
        rtext = open(last_round['file'], encoding='utf-8').read() \
            if last_round.get('file') and os.path.isfile(last_round['file']) else ''
        waited_arts = _waited_artifacts(rtext)
        newer = []   # (artifact, version seen, version now) for each artifact the review waits on
        for art, _, _ in waited_arts:
            seen = _round_artifact_version(last_round, art)
            v, status = _artifact_now(art)
            if seen is not None and v is not None and status == 'approved' and int(v) > seen:
                newer.append((art, seen, int(v)))
        if waited_arts and len(newer) == len(waited_arts) and not _waited_questions(self.task, rtext):
            what = ', '.join(f'{art} v{v} (the review saw v{seen})' for art, seen, v in newer)
            blocks = ', '.join(f for _, fs, _ in waited_arts for f in fs)
            msg = write_tmp(
                f"Approved and on {BASE} since the last review (round {last_round.get('n')}): {what}. That review "
                f"waited on them ({blocks}).\n\n"
                f"Merge {REMOTE}/{BASE} into this branch. Then check this task against the new versions: for the "
                f"Plan, its tests, definition_of_done and depends_on; for another artifact, what the findings "
                f"name. Change the code or tests only where the new versions ask for it, and address the "
                f"review's other open findings. Commit, don't push, and end with your hand-over report.")
            rc = self.run(f"S4 Fix — {', '.join(f'{art} v{v}' for art, _, v in newer)} approved (agent)",
                          ['fix', self.task, '--message', msg, '--no-post'])
            os.unlink(msg)
            if rc != 0 and load_state(self.task)['steps'][-1] == 'S5':
                self.stop(f'task — {self.task}: the fix step for the new artifact versions did not run (see above).')
            return True
        waited, nxt, waiting = _waiting_report(self.task, (st.get('rounds') or [{}])[-1].get('file'))
        # no human to ask: the agent decides what the review waits on
        if self.brief and auto['picks'] < self.limits['picks']:
            auto['picks'] += 1
            save_state(self.task, st)
            msg = write_tmp(PICKS_AUTO + '\n\nThe last review waits on these (its findings with `waits_on`):\n' +
                            '\n'.join(f'- {w}' for w in waited))
            self.run(f"S4 Fix — the agent decides what the review waits on (round {auto['picks']})",
                     ['fix', self.task, '--message', msg, '--no-post'], refund='picks')
            os.unlink(msg)
            return True
        if self.decide(st, auto):
            return True
        self.stop(f'task — {self.task}: the review waits on answers only a human can give (findings with `waits_on`).',
                  found=waited, nxt=nxt, waiting=waiting, again=False)

    def records(self, st, auto):
        """S6 done: records (S7). Hands-off mode: first watch what the merge does to the protected branch."""
        if self.hands and not st.get('watched'):
            self.run(f'Watch {BASE} after the merge', ['watch', self.task], soft=True)
            if not load_state(self.task).get('watched'):
                self.stop(f'task — {self.task}: {BASE} could not be watched after its merge (see above).')
            return True
        if self.run('S7 Records (review rounds + usage)', ['records', self.task]) != 0:
            self.stop(f'task — {self.task}: records did not finish (see above).',
                      nxt=f'`sdlc/run task {self.task}` again: records resumes')
        return True

    def done(self, st, auto):
        """S7 done: the task is done."""
        if st.get('watched') == 'reverted':
            set_aside(self.brief, self.task, f"its merge broke {BASE}, and one fix didn't help: it is reverted.",
                      st.get('watch_found'), (st.get('change_request') or {}).get('url'))
            self.log.write('SET ASIDE: reverted\n'); self.log.close()
            report(f'{self.task} is set aside: its merge was reverted.', found=st.get('watch_found'),
                   nxt='the run goes on with the other tasks', code=ASIDE)
        self.stop(f"task — {self.task} is done: merged, review rounds and usage on {BASE}.",
                  found=[f'full log: {os.path.relpath(self.log_path, ROOT)}',
                         'usage per task: `python3 sdlc/tools/usage_report.py <Brief>`'],
                  nxt='`git pull`, then `sdlc/run status`', waiting='your start signal for the next task', ok=True)


def cmd_task(a):
    """Drive one task from wherever it is to done: start, implement, pr, review, merge, records, with fixes.
    Stops for: open questions still blocking after one round of the agent's own picks, human review or approval,
    escalation, repeated pipeline failures, and anything a step refuses."""
    tr = _TaskRun(a)
    brief = tr.brief if tr.hands else None
    if brief and a.task in tasks_aside(brief):
        report(f'nothing: {a.task} is set aside.', nxt=f'`sdlc/run aside {a.task}` (--retry, --mine or --drop)', ok=False)
    answers = [x.strip() for x in a.answer or [] if x.strip()]
    if answers or a.message or [x for x in getattr(a, 'defer', None) or [] if x.strip()]:
        tr.send_answers(a, answers)
    while True:
        try:
            _drive(a, tr)
        except _Again:
            continue


def _drive(a, tr):
    """The steps from where the task is to its end; every path out of it is a report."""
    steps = {'S2': tr.after_agent, 'S4': tr.after_agent, 'S3-failed': tr.pipeline_failed, 'S3': tr.review,
             'S5': tr.after_review, 'S6': tr.records, 'S7': tr.done}
    for _ in range(40):   # a safety bound on the number of steps, not a product limit
        st = load_state(a.task)
        if not st:
            if tr.run('S1 Start', ['start', a.task]) != 0:
                tr.stop(f'task — {a.task}: S1 Start was refused (see above).')
            continue
        cost = over_cost(tr.brief) if tr.hands else None
        if cost:
            report(f'task — {a.task}: {cost}.', nxt='raise autonomy.max_cost_usd in sdlc/run.yaml to go on', waiting='you', code=HALT)
        auto = st.setdefault('auto', {'picks': 0, 'pipeline_fixes': 0, 'reruns': 0})
        last = st['steps'][-1]

        if last not in ('S1', 'S6', 'S7') and (_revisions(st, 'pending', 'open', 'merged') or
                                               _flcs(st, 'pending', 'open', 'merged')):
            if tr.fast_lane(st) or tr.revision(st) or tr.bring_up_to_date(st, last):
                continue
        if last == 'S1':
            tr.run('S2 Implementation (agent)', ['implement', a.task])
            continue
        if last in ('S2', 'S4', 'S3-failed') and tr.late_answers(st):
            continue
        if last in ('S2', 'S4', 'S3-failed') and tr.hands and (_outside_blockers(a.task) or ignored_answers(a.task, st)) and \
                tr.decide(st, auto):   # only a decision moves these: the task's own agent can't make that change
            continue
        if last in ('S2', 'S4', 'S3-failed'):   # each of these leads to another agent round: is one any use?
            stop_on_outside_blockers(a.task, stop_fn=lambda done, **kw: tr.stop(done.replace('nothing: ', 'task — '),
                                                                                 **kw, again=False))
            stop_on_ignored_answers(a.task, st, lambda done, **kw: tr.stop(done, **kw, again=False))
        if last not in steps:
            tr.stop(f'task — {a.task}: unexpected state {last}.')
        steps[last](st, auto)
    tr.stop(f'task — {a.task}: too many steps; stopped as a safety measure.')
