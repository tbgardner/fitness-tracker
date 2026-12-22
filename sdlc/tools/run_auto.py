"""sdlc/run's autonomous run mode and its drivers (sdlc/tools/run.py; sdlc/design/autonomy.md): `use` (this checkout's
Plan), `wave` (one start signal for a Plan wave), `auto` (one Brief from approved to accepted milestones) and `digest`
(what agents decided and AI gates approved, for the human to confirm)."""
import datetime, os, re, subprocess, sys, time, yaml
from concurrent.futures import ThreadPoolExecutor
from run_core import (AUTO, AUTO_DIR, BASE, CFG, DIGEST_HEADER, GATE_DIR, PLAN, PLAN_ID, PLAN_REL, PLAN_SOURCE, REMOTE,
    ROOT, RUN_PY, STATE_DIR, TASKS, USE_FILE, _auto_save, _auto_state, _digest_count, _finish_bookkeeping,
    autonomy_for, load_state, merged_tasks, open_tasks, platform, report, resolve_plan, role_for, sh,
    still_running, write_tmp)
from run_gates import (STEP_ROLE, _approved, _artifact_file, _artifact_meta, _chain, _gate_findings_text, _open_qids,
    _open_questions)
from run_revise import _revision_waits
from run_questions import _outside_blockers
from run_flc import _flc_waits, _flcs
from run_task import _step
from sdlc_lib import consolidation


# ---------------------------------------------------------------- wave (one start signal for a Plan wave)
def _waves():
    """Task -> wave: 1 + the highest wave among its dependencies (as in the Plan view; render_plan.py)."""
    w = {}

    def f(n):
        if n not in w:
            w[n] = 1 + max((f(d) for d in TASKS[n].get('depends_on') or []), default=0)
        return w[n]
    for n in TASKS:
        f(n)
    return w


def cmd_wave(a):
    """Every ready agent task of one Plan wave, on one start signal. Test tasks go in groups of up to `parallel.max`:
    `start` one after another, `implement` for the whole group at once, then `sdlc/run task` finishes each one, one at
    a time (pr, review, merge and records never overlap). Other tasks run with `sdlc/run task`, one at a time.
    Stops where `sdlc/run task` stops; run it again to continue."""
    if PLAN.get('status') != 'approved':
        report(f'nothing: {PLAN_ID} is {PLAN.get("status")}; tasks start only from an approved Plan.', ok=False)
    waves = _waves()
    merged = merged_tasks()
    opened = open_tasks(merged)
    if a.wave == 'next':
        left = [waves[t] for t, d in TASKS.items() if d.get('executor') != 'human' and t not in merged]
        if not left:
            report(f'nothing: every agent task of {PLAN_ID} is merged.', ok=True)
        n = min(left)
    elif a.wave.isdigit():
        n = int(a.wave)
    else:
        report(f'nothing: the wave is a number or `next`, not {a.wave!r}.', ok=False)
    in_wave = [t for t in TASKS if waves[t] == n]
    if a.tasks:
        want = [x.strip() for x in a.tasks.split(',') if x.strip()]
        bad = [x for x in want if x not in in_wave]
        if bad:
            report(f"nothing: {', '.join(bad)} not in wave {n} (wave {n}: {', '.join(in_wave)}).", ok=False)
        in_wave = want
    order = {t: i for i, t in enumerate(TASKS)}
    done_ = [t for t in in_wave if t in merged]
    human = [t for t in in_wave if t not in merged and TASKS[t].get('executor') == 'human']
    blocked = [(t, [d for d in TASKS[t].get('depends_on') or [] if d not in merged]) for t in in_wave
               if t not in merged and t not in human and any(d not in merged for d in TASKS[t].get('depends_on') or [])]
    ready = [t for t in in_wave if t not in merged and t not in human and t not in dict(blocked)]
    # open tasks first (they hold max_parallel), then test tasks, then plan order
    ready.sort(key=lambda t: (t not in opened, role_for(TASKS[t]) != 'implementation-test', order[t]))

    par = CFG.get('parallel') or {}
    roles = set(par.get('roles') or ['implementation-test'])
    others = [t for t in opened if t not in in_wave]
    # parked: open tasks of this wave waiting for another component's change (an FLC); they hold a slot, nothing more
    parked = {t: _outside_blockers(t) for t in ready if t in opened}
    parked = {t: b for t, b in parked.items() if b}
    ready = [t for t in ready if t not in parked]
    max_open = int(CFG['settings'].get('max_parallel', 1))
    want = 1 if a.no_parallel else int(par.get('max', 1))
    pmax = min(want, max_open - len(others) - len(parked))
    par_cfg = {'roles': roles, 'max': pmax, 'want': want, 'max_open': max_open, 'held': len(others),
               'allow_overlap': bool(par.get('allow_overlap'))}
    groups = _wave_groups([t for t in ready if t not in opened], par_cfg)

    print(f"{PLAN_ID} v{PLAN.get('version')} — wave {n}")
    print(f"  merged:  {', '.join(done_) or '-'}")
    print(f"  ready:   {', '.join(ready) or '-'}")
    for t, deps in blocked:
        print(f"  blocked: {t} (waits for {', '.join(deps)})")
    if human:
        print(f"  human:   {', '.join(human)} — not started by wave; `sdlc/run start <task>` shows the runbook")
    if others:
        print(f"  open outside this wave: {', '.join(others)} (they count against max_parallel)")
    for t, bl in parked.items():
        print(f"  parked:  {t} — " + '; '.join(_blocker_text(q, c, f, st) for q, c, f, st in bl) +
              " (skipped; it still holds a max_parallel slot)")
    if [t for t in ready if t in opened]:
        print(f"  already open, continued first: {', '.join(t for t in ready if t in opened)}")
    if want > 1 and pmax < want:
        print(f"  note: only {max(pmax, 1)} agent(s) at once: max_parallel {max_open} minus {len(others) + len(parked)} "
              f"open task(s). For {want} at once, set settings.max_parallel to {want + len(others) + len(parked)}.")
    print(f"  test agents in parallel, up to {pmax} at once: " +
          ('; '.join(', '.join(g) for g in groups) if groups else '- (none)'))
    print(f"  then each task with `sdlc/run task`, one at a time (pr, review, merge, records never overlap)")
    if a.dry_run:
        report(f'dry run of wave {n}: nothing started.', nxt=f'`sdlc/run wave {n}` to run it', ok=True)
    if not ready:
        report(f'nothing ready in wave {n}.', waiting=('the parked tasks\' blockers' if parked else
                                                       'the blocked tasks\' dependencies' if blocked else
                                                       'the human tasks' if human else None),
               ok=not (blocked or parked))

    lock = os.path.join(ROOT, '.sdlc', 'wave.lock')
    os.makedirs(os.path.dirname(lock), exist_ok=True)
    try:
        fd = os.open(lock, os.O_CREAT | os.O_EXCL | os.O_WRONLY)
    except FileExistsError:
        report(f'nothing: another wave is running ({open(lock).read().strip()}).',
               found=[f'if it is not, delete {os.path.relpath(lock, ROOT)}'], ok=False)
    os.write(fd, f'pid {os.getpid()}, wave {n}, since {datetime.datetime.now():%H:%M}\n'.encode()); os.close(fd)
    os.makedirs(STATE_DIR, exist_ok=True)
    log_path = os.path.join(STATE_DIR, f'{PLAN_ID}-wave-{n}.log')
    log = open(log_path, 'a', encoding='utf-8', buffering=1)   # by line: it can be followed
    log.write(f"\n=== sdlc/run wave {n} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
    try:
        _wave_run(n, ready, par_cfg, log, log_path, list(parked))
    finally:
        log.close()
        os.unlink(lock)


def _wave_groups(unstarted, par):
    """Groups of not-yet-started tasks whose agents run together: up to par['max'] tasks of the parallel roles,
    with no shared components unless allow_overlap. Groups of one are left out (they run as normal tasks)."""
    pool = [t for t in unstarted if role_for(TASKS[t]) in par['roles']]
    groups = []
    while pool and par['max'] > 1:
        g = []
        for t in list(pool):
            if len(g) < par['max'] and (par['allow_overlap'] or not any(
                    set(TASKS[t].get('components') or []) & set(TASKS[x].get('components') or []) for x in g)):
                g.append(t); pool.remove(t)
        if len(g) < 2:
            break
        groups.append(g)
    return groups


def _blocker_text(qid, comps, fid, fst):
    return (f"{PLAN_ID}/{qid} needs a change in {', '.join(comps)}" +
            (f", {fid} is {fst} (needs `done`)" if fid else ', no FLC resolves it yet'))


def _park_reasons(t):
    """Why an open task of a wave is parked: another component's change (FLC) or a revision waiting for approval."""
    st = load_state(t)
    if not st:
        return []
    pending = {r['question'] for r in _flcs(st, 'pending')}
    waits = _flc_waits(t)
    tracked = {r['question'] for r in _flcs(st, 'open', 'merged')}
    return [_blocker_text(*b) for b in _outside_blockers(t) if b[0] not in pending | tracked] + waits + _revision_waits(t)


def _wave_run(n, ready, par, log, log_path, parked):
    """Open tasks first (one at a time, `sdlc/run task`); then, while two or more test tasks are waiting, start the
    next group and run its agents in parallel; every task is then finished one at a time with `sdlc/run task`.
    So at most par['max'] tasks of the wave are open at once."""
    def note(msg):
        line = f"━━ [{datetime.datetime.now():%H:%M:%S}] {msg}"
        print(line, flush=True); log.write(line + '\n'); log.flush()

    queue = list(ready)
    parked = list(parked)
    while queue:
        open_now = [t for t in queue if load_state(t)]
        par['max'] = min(par['want'], par['max_open'] - par['held'] - len(parked))
        group = [] if open_now else (_wave_groups(queue, par) or [[]])[0]
        if group:
            for t in group:                      # S1 one after another: worktrees and packets come from one checkout
                if _step(t, 'S1 Start', ['start', t], log) != 0:
                    report(f'wave {n}: S1 Start of {t} was refused (see above).', waiting='your decision', ok=False)
            logs = {t: os.path.join(STATE_DIR, f'{PLAN_ID}-{t}.wave-implement.log') for t in group}

            def implement(t):
                note(f'▶ S2 Implementation (agent) — {t} — started, in parallel (output: {os.path.relpath(logs[t], ROOT)})')
                t0 = datetime.datetime.now()
                with open(logs[t], 'w', encoding='utf-8') as f:
                    rc = subprocess.run([sys.executable, RUN_PY, 'implement', t], cwd=ROOT,
                                        text=True, stdout=f, stderr=subprocess.STDOUT).returncode
                mins, secs = divmod(int((datetime.datetime.now() - t0).total_seconds()), 60)
                note(f"{'✓' if rc == 0 else '✗'} S2 Implementation (agent) — {t} — finished in {mins}m{secs:02d}s"
                     f"{'' if rc == 0 else ' (step reported a problem; `sdlc/run task` handles it next)'}")
                return rc
            with still_running(f"the agents of {', '.join(group)}"), ThreadPoolExecutor(max_workers=len(group)) as pool:
                list(pool.map(implement, group))
            for t in group:
                lines = open(logs[t], encoding='utf-8').read().rstrip().splitlines()
                at = max((i for i, l in enumerate(lines) if l.startswith('=' * 72)), default=len(lines))
                print(f'\n----- {t}: implement report -----\n' + '\n'.join(lines[max(0, at - 1):]))
            continue
        t = open_now[0] if open_now else queue[0]
        bl = _park_reasons(t)
        if bl:                                   # waits for another component's change or a Plan revision: park it
            note(f'⏸ {t} parked — ' + '; '.join(bl))
            parked.append(t); queue.remove(t)
            continue
        if _step(t, 'task', ['task', t], log) != 0:
            if _park_reasons(t):                 # it stopped for another component's change or a revision: park it
                note(f'⏸ {t} parked — ' + '; '.join(_park_reasons(t)))
                parked.append(t); queue.remove(t)
                continue
            report(f'wave {n}: stopped at {t} (see its report above). Tasks before it in this wave are done.',
                   found=[f'wave log: {os.path.relpath(log_path, ROOT)}'],
                   nxt=f'deal with {t}; then `sdlc/run wave {n}` continues with it', waiting='your decision', ok=False)
        queue.remove(t)
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
            if p.returncode != 0:
                note(f'note: `git pull --ff-only` failed; the wave goes on (worktrees start from {REMOTE}/{BASE}): '
                     + ((p.stderr or p.stdout).strip().splitlines() or ['no output'])[0])
    finished = [t for t in ready if t not in parked]
    if parked:
        report(f"wave {n}: {', '.join(finished) or 'no task'} merged, with their records; parked: {', '.join(parked)}.",
               found=[f'{t}: ' + '; '.join(_park_reasons(t)) for t in parked] +
                     [f'wave log: {os.path.relpath(log_path, ROOT)}'],
               nxt=f'finish the blocking change(s); then `sdlc/run wave {n}` continues the parked task(s)',
               waiting='the other components\' changes', ok=True)
    report(f"wave {n}: {', '.join(finished)} merged, with their records.",
           found=[f'wave log: {os.path.relpath(log_path, ROOT)}'],
           nxt='`sdlc/run wave next --dry-run`', waiting='your start signal for the next wave', ok=True)


def cmd_digest(a):
    """List the digest's entries to confirm; record the human's confirmations and overturns (one change request)."""
    rel = os.path.join('sdlc', 'autonomy', f'{a.brief}.yaml')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    shown = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}'], check=False)
    d = yaml.safe_load(shown.stdout) if shown.returncode == 0 else None
    entries = (d or {}).get('entries') or []
    todo = [e for e in entries if e.get('status') == 'to_confirm']
    if not (a.confirm or a.overturn):
        for e in todo:
            print(f"{e['id']:5} {e['kind']:13} {e['subject']}\n      {e['text']}" + (f"\n      {e['link']}" if e.get('link') else ''))
        report(f"digest — {a.brief}: {len(todo)} to confirm, "
               f"{len([e for e in entries if e.get('status') == 'confirmed'])} confirmed, "
               f"{len([e for e in entries if e.get('status') == 'overturned'])} overturned ({REMOTE}/{BASE}:{rel}).",
               nxt=(f'`sdlc/run digest {a.brief} --confirm all` (or --confirm D-1,D-2), and '
                    f'`--overturn D-n --message <file with your answer>` for any you disagree with') if todo else None,
               waiting='your confirmations' if todo else None)
    ids = [e['id'] for e in todo] if a.confirm == 'all' else [x.strip() for x in (a.confirm or '').split(',') if x.strip()]
    ids = [x for x in ids if x != a.overturn]   # `--confirm all --overturn D-3`: D-3 is overturned, not confirmed
    if a.overturn and not a.message:
        report('nothing: --overturn needs --message <file> with your answer.', ok=False)
    unknown = [x for x in ids + ([a.overturn] if a.overturn else []) if x not in {e['id'] for e in todo}]
    if unknown:
        report(f"nothing: {', '.join(unknown)} not in the digest's entries to confirm.", ok=False)
    if not ids and not a.overturn:
        report(f'nothing: the digest of {a.brief} has nothing to confirm.', ok=False)
    who = sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
    branch = f"digest/{a.brief}-{datetime.datetime.now():%Y%m%d-%H%M%S}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    over = None
    for e in d['entries']:
        if e['id'] in ids:
            e.update(status='confirmed', by=who, decided_at=now)
        if e['id'] == a.overturn:
            e.update(status='overturned', by=who, decided_at=now,
                     answer=re.sub(r'\s+', ' ', open(a.message, encoding='utf-8').read()).strip())
            over = e
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(DIGEST_HEADER + yaml.safe_dump(d, sort_keys=False, allow_unicode=True, width=120))
    what = ', '.join(x for x in [f"confirm {', '.join(ids)}" if ids else '', f'overturn {a.overturn}' if over else ''] if x)
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Digest {a.brief}: {what}', '-m', f'By {who} with sdlc/run digest.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    plat = platform()
    body = write_tmp(f"**{who}** reviews the autonomous run's digest of {a.brief}: {what}.\n\nOpened by `sdlc/run digest`.\n")
    cr = plat.open_change_request(branch, BASE, f'Digest {a.brief}: {what}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Digest {a.brief}: {what} (#{cr['number']})", wt, f'digest — {a.brief}',
                              f'sdlc/run digest {a.brief}')
    sh(['git', 'branch', '-D', branch], check=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    nxt = None
    if over:
        m = re.match(r'(PLAN-\d{3})/(TASK-\d+)$', str(over.get('subject')))
        if over['kind'] in ('decision', 'deferred') and m:
            nxt = (f"your answer acts like any answer: if {m.group(2)} isn't merged yet, `sdlc/run task {m.group(2)} --answer "
                   f"\"<question id>: <your answer>\"`; if it is, a fast-lane change (an FLC record, then `sdlc/run flc FLC-nnn`)")
        elif over['kind'] == 'gate_approval':
            nxt = (f"a new version of {over['subject'].split()[0]}: raise it as an answer that changes it (`sdlc/run task "
                   f"TASK-n --answer … --revise`), or draft the version by hand and approve it")
        else:
            nxt = 'a fast-lane change (an FLC record, then `sdlc/run flc FLC-nnn`)'
    report(f"digest — {a.brief}: {what}; merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=nxt, waiting='your next command')
# ---- auto: the driver




def _question_rows(path, ids):
    """'Q-n: question text' for the given open question IDs of an artifact (Markdown table or YAML list)."""
    meta, text = _artifact_meta(path)
    out = []
    for q in ids:
        if path.endswith('.yaml'):
            qq = next((x for x in meta.get('open_questions') or [] if str(x.get('id')).upper() == q), {})
            body = str(qq.get('question') or '')
        else:
            m = re.search(rf'^\|\s*<a id="{q.lower()}"></a>{q}\s*\|([^|]*)\|', text, re.M)
            body = m.group(1) if m else ''
        body = re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', body).strip()
        out.append(f"{q}: {body[:600]}{'…' if len(body) > 600 else ''}")
    return out


def _gate_step(brief, aid, meta, step, part=None):
    """The next action for a draft at an AI gate: the gate, the author's fix of its findings, or a stop."""
    version = meta.get('version', 1)
    path = _artifact_file(aid)
    oq = _open_qids(path) if path else []
    if oq:   # the drafting agent kept these open for a human (Brief, Change proposal or UX design change; cost; accounts)
        return ('stop', f"{aid} v{version} has open question(s) its agent left for a human: {', '.join(oq)}.",
                _question_rows(path, oq),
                f'answer them: `sdlc/run answer {aid} --answer "{oq[0]}: …"` (one --answer each; an answer that needs a '
                f'Change proposal or Brief change waits for that version first); then `sdlc/run auto {brief}`')
    sfx = f'-{part}' if part else ''
    last_p = os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}.last.yaml')
    last = yaml.safe_load(open(last_p, encoding='utf-8')) if os.path.isfile(last_p) else None
    fixed = (_auto_state(brief).get('fixed') or {}).get(f'{aid}-v{version}{sfx}', 0)
    if last and last['outcome'] == 'needs_human':
        try:
            rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
        except (OSError, yaml.YAMLError):
            rec = {}
        nh = rec.get('needs_human') or {}
        return ('stop', f"the AI gate hands {aid} v{version}{(' (' + part + ')') if part else ''} to a human"
                        f"{' (' + str(nh.get('who')) + ')' if nh.get('who') else ''}.",
                ([f"to decide: {nh['decide']}"] if nh.get('decide') else []) +
                ([f"gate summary: {re.sub(chr(10), ' ', str(rec['summary'])).strip()}"] if rec.get('summary') else []) +
                [f"gate record: {last['record']}"],
                f"read the record; decide and `sdlc/run approve {aid}" + (f' --part {part}' if part else '') +
                f' --as "Name (role)"` (or fix the draft), then `sdlc/run auto {brief}`')
    if last and last['outcome'] == 'changes_requested' and fixed < last['round']:
        if last['round'] >= int(AUTO.get('max_gate_rounds', 2)):
            try:
                rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
            except (OSError, yaml.YAMLError):
                rec = {}
            heavy = [x for x in _gate_findings_text(rec) if re.search(r'\[(blocking|major)\]', x)]
            return ('stop', f"{aid} v{version} is still not approved after {last['round']} gate rounds "
                            f"(autonomy.max_gate_rounds).",
                    heavy + ([f"gate summary: {re.sub(chr(10), ' ', str(rec['summary'])).strip()}"] if rec.get('summary') else []) +
                    [f"gate record: {last['record']}"],
                    f"either one more round, if the findings look fixable: `sdlc/run draft {step} {brief} "
                    f"--findings {last['record']}" + (f' --part {part}' if part else '') + f"`, then "
                    f"`sdlc/run auto {brief}` (it runs the gate again); or decide it yourself: `sdlc/run approve {aid}" +
                    (f' --part {part}' if part else '') + f'`, then `sdlc/run auto {brief}`')
        rec = yaml.safe_load(open(os.path.join(ROOT, last['record']), encoding='utf-8')) or {}
        ff = os.path.join(AUTO_DIR, f'{aid}-v{version}{sfx}-r{last["round"]}.findings.md')
        os.makedirs(AUTO_DIR, exist_ok=True)
        with open(ff, 'w', encoding='utf-8') as f:
            f.write('\n'.join(f'- {x}' for x in _gate_findings_text(rec)) + '\n')
        return ('run', f"{aid}: the {STEP_ROLE[step]} agent fixes gate round {last['round']}",
                ['draft', step, brief, '--findings', ff] + (['--part', part] if part else []),
                {'fixed': (f'{aid}-v{version}{sfx}', last['round'])})
    return ('run', f'{aid}: AI gate' + (f' ({part})' if part else ''),
            ['approve', aid, '--agent'] + (['--part', part] if part else []), {})


def _auto_next(brief):
    """What `auto` does next for the Brief: ('run', label, args, effects[, env]) or ('stop', done, found, next[, ok])."""
    ch = _chain(brief)
    bid, bm = ch['BRF']
    if bm.get('status') != 'approved':
        return ('stop', f"{brief} is {bm.get('status')}: the Brief's gate is the PM's.", [],
                f'answer its open questions (`sdlc/run answer {brief} --answer "Q-n: …"` or --accept-recommendations); '
                f'`sdlc/run approve {brief} --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    if 'CP' not in ch:
        return ('run', 'Draft the Change proposal (proposal agent)', ['draft', 'proposal', brief], {})
    sid, sm = ch['CP']
    if sm.get('status') != 'approved':
        path = _artifact_file(sid)
        oq = _open_questions(sm, _artifact_meta(path)[1], path) if path else []
        return ('stop', f"{sid} is {sm.get('status')}: the Change proposal's gate is the PM's.",
                [f"open questions: {', '.join(oq)}"] if oq else [],
                (f'read {sid}; answer its open questions: `sdlc/run answer {sid} --answer "Q-1: …" [--answer …]` (or '
                 f'--accept-recommendations [--except Q-n,…]); then ' if oq else f'read {sid}, then ') +
                f'`sdlc/run approve {sid} --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    st = _auto_state(brief)
    if 'TST' not in ch:
        return ('run', 'Draft the Test design cases (test-design agent)', ['draft', 'test-design', brief, '--part', 'cases'], {})
    tid, tm = ch['TST']
    if not _approved(tm, 'cases'):
        return _gate_step(brief, tid, tm, 'test-design', 'cases')
    if 'ARCH' not in ch:
        return ('run', 'Draft the Architecture (architecture agent)', ['draft', 'architecture', brief], {})
    did, dm = ch['ARCH']
    if dm.get('status') != 'approved':
        return _gate_step(brief, did, dm, 'architecture')
    if not _approved(tm, 'strategy'):
        if not (st.get('drafted') or {}).get(f"{tid}-v{tm.get('version', 1)}-strategy"):
            return ('run', 'Draft the Test design strategy (test-design agent)',
                    ['draft', 'test-design', brief, '--part', 'strategy'],
                    {'drafted': f"{tid}-v{tm.get('version', 1)}-strategy"})
        return _gate_step(brief, tid, tm, 'test-design', 'strategy')
    if AUTO.get('ux_design', True) and ('UXD' not in ch or ch['UXD'][1].get('status') != 'approved'):
        u = ch.get('UXD')
        return ('stop', 'the UX design is next: its step runs in a Claude chat (mockups on a design canvas) and its gate '
                        'is the PM\'s.', [f"{u[0]} is {u[1].get('status')}"] if u else [f'{brief} has no UX design yet'],
                f'run the UX step for {sid} in a Claude chat (agents/ux.md), merge UXD-NNN, approve it: `sdlc/run approve '
                f'UXD-NNN --as "Name (PM)"`; then `sdlc/run auto {brief}`')
    if 'PLAN' not in ch:
        return ('run', 'Draft the Plan (planning agent)', ['draft', 'plan', brief], {})
    pid, pm = ch['PLAN']
    if pm.get('status') != 'approved':
        return _gate_step(brief, pid, pm, 'plan')
    return _auto_tasks(brief, pid)


def _auto_tasks(brief, pid):
    path = _artifact_file(pid)
    plan_rel = os.path.relpath(path, ROOT)
    _use_plan(plan_rel, f'sdlc/run auto {brief}')   # the commands its stops suggest run for the same Plan
    env = {'SDLC_PLAN': plan_rel}
    plan = yaml.safe_load(open(path, encoding='utf-8'))
    tasks = {t['id']: t for t in plan['tasks']}
    merged = merged_tasks(plan, path)
    wave = {}

    def w(n):
        if n not in wave:
            wave[n] = 1 + max((w(d) for d in tasks[n].get('depends_on') or []), default=0)
        return wave[n]
    prefix = f'SDLC_PLAN={plan_rel} '
    for ms in plan.get('milestones') or []:
        acc = os.path.join(ROOT, 'sdlc', 'releases', f"ACC-{pid[5:]}-{ms['id']}.yaml")
        accd = yaml.safe_load(open(acc, encoding='utf-8')) if os.path.isfile(acc) else None
        tracked = sh(['git', 'ls-files', '--error-unmatch', acc], check=False).returncode == 0
        if tracked and ((accd or {}).get('pm_signoff') or {}).get('decision') == 'accepted':
            continue
        left = [t for t in tasks.values() if t.get('milestone') == ms['id'] and t['id'] not in merged]
        if not left:
            if accd and not tracked:
                return ('stop', f"{pid}/{ms['id']}: every task is merged and its acceptance report is built: the PM's "
                                f"sign-off.", [f'report: {os.path.relpath(acc, ROOT)}'],
                        f"try the demo, then `{prefix}sdlc/run accept {ms['id']} --signoff --clients web,android,ios`; "
                        f"then `sdlc/run auto {brief}`")
            return ('run', f"{pid}/{ms['id']}: acceptance report", ['accept', ms['id']], {'stop_after': True}, env)
        ready = [t['id'] for t in left if all(d in merged for d in t.get('depends_on') or [])]
        agents = [t for t in ready if tasks[t].get('executor') != 'human']
        humans = [t for t in ready if tasks[t].get('executor') == 'human']
        if not agents:
            return ('stop', f"{pid}/{ms['id']}: the next task(s) are human tasks: {', '.join(humans) or 'none ready'}.",
                    [f"{t}: {tasks[t].get('title', '')}" for t in humans],
                    f"`{prefix}sdlc/run start TASK-n` shows each runbook; when done, `{prefix}sdlc/run confirm TASK-n`; "
                    f"then `sdlc/run auto {brief}`")
        n = min(w(t) for t in agents)
        these = sorted((t for t in agents if w(t) == n), key=lambda x: int(x[5:]))
        return ('run', f"{pid}/{ms['id']}: wave {n} ({', '.join(these)})", ['wave', str(n), '--tasks', ','.join(these)],
                {}, env)
    arch = next((p['id'] for p in plan.get('parents') or [] if str(p.get('id', '')).startswith('ARCH-')), None)
    apath = _artifact_file(arch) if arch else None
    cp = next((p['id'] for p in (_artifact_meta(apath)[0].get('parents') or []) if str(p.get('id', '')).startswith('CP-')),
              None) if apath else None
    c = consolidation(ROOT, cp) if cp else None
    if c and c['features'] and c['pending'] and not c['not_accepted']:   # step 7a before the Brief counts as delivered
        cr = platform().find_change_request(f'consolidate/{cp}')
        if cr:
            return ('stop', f"{cp}: its feature folder consolidation waits for the PM's review.", [cr['url']],
                    f'`sdlc/run consolidate {cp} --approve --as "Name (PM)"`; then `sdlc/run auto {brief}`')
        return ('run', f"{cp}: consolidate into the feature folders {', '.join(c['pending'])} (proposal agent)",
                ['consolidate', cp], {})
    return ('stop', f'every milestone of {pid} is accepted: {brief} is delivered.',
            [f'digest: {_digest_count(brief)} entries to confirm (`sdlc/run digest {brief}`)'], None, True)


def _last_report(text):
    """(Done, [Found…], Next) of the last Done/Found/Next block a step printed (report()), continuation lines joined."""
    blocks = re.findall(r'^={20,}\n(Done:.*?)\n={20,}$', text, re.S | re.M)
    if not blocks:
        return None, [], None
    fields = []
    for line in blocks[-1].splitlines():
        m = re.match(r'^(Done|Found|Next|Waiting for):\s*(.*)$', line)
        if m:
            fields.append([m.group(1), m.group(2).strip()])
        elif fields and line.strip():
            fields[-1][1] += ' ' + line.strip()
    get = lambda k: [v for f, v in fields if f == k]
    return ((get('Done') or [None])[0], get('Found'), (get('Next') or [None])[0])


AGENT_ERROR_RE = re.compile(r'the agent ended with an error; nothing was recorded\.\n\s*agent: ([\s\S]*?)(?=\n\s*cost |\n={20,}|\Z)')
LIMIT_RE = re.compile(r'(usage|rate|session|weekly|hour) limit|hit your [^\n]{0,40}limit|limit (reached|will reset)|limit[^\n]{0,40}\bresets?\b', re.I)


def _agent_error(text):
    """What the agent said when its run ended in an error (stop_on_agent_error's report), or None. Only its own words:
    the report around them mentions usage limits whatever the error was (L-075)."""
    said = AGENT_ERROR_RE.findall(text)
    return re.sub(r'\s+', ' ', said[-1]).strip() if said else None


def _use_plan(rel, why):
    """Remembers [rel] as this checkout's Plan in .sdlc/plan; says so when it changes."""
    old = open(USE_FILE, encoding='utf-8').read().strip() if os.path.isfile(USE_FILE) else ''
    if old and resolve_plan(old) == rel:
        return
    os.makedirs(os.path.dirname(USE_FILE), exist_ok=True)
    with open(USE_FILE, 'w', encoding='utf-8') as f:
        f.write(rel + '\n')
    print(f'Plan for the commands that follow: {rel} ({why}; change it with `sdlc/run use`)', flush=True)


def cmd_use(a):
    """`sdlc/run use PLAN-nnn`: the Plan for every later command in this checkout, until changed; `default` goes back to
    run.yaml's plan. --plan and SDLC_PLAN still win for one command."""
    if a.plan:
        if a.plan == 'default':
            if os.path.isfile(USE_FILE):
                open(USE_FILE, 'w', encoding='utf-8').close()   # empty: no Plan chosen
            report(f"use — back to run.yaml's Plan: {CFG['plan']}.")
        rel = resolve_plan(a.plan)
        _use_plan(rel, 'sdlc/run use')
        pid = yaml.safe_load(open(os.path.join(ROOT, rel), encoding='utf-8'))['id']
        report(f'use — {pid} ({rel}) for every later command in this checkout.',
               found=[f"run.yaml's plan stays {CFG['plan']}"] if rel != CFG['plan'] else None,
               nxt='`sdlc/run status`')
    report(f'use — active Plan: {PLAN_ID} ({PLAN_REL}), from {PLAN_SOURCE}.',
           found=[f"run.yaml's plan: {CFG['plan']}"] + ([f'.sdlc/plan: {open(USE_FILE).read().strip()}']
                                                         if os.path.isfile(USE_FILE) and open(USE_FILE).read().strip() else []),
           nxt='`sdlc/run use PLAN-nnn` to change it, or `sdlc/run --plan PLAN-nnn <command>` for one command')


def cmd_auto(a):
    """The autonomous run of one Brief: the next action, again and again, until a human gate or a hard stop."""
    if autonomy_for(a.brief) != a.brief:
        report(f'nothing: the autonomous run mode is not on for {a.brief} (sdlc/run.yaml → autonomy: mode autonomous, '
               f'briefs).', ok=False)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() != BASE:
        report(f'nothing: `sdlc/run auto` runs from {BASE} (it pulls after every merge).', nxt=f'`git checkout {BASE}`',
               ok=False)
    os.makedirs(AUTO_DIR, exist_ok=True)
    log_path = os.path.join(AUTO_DIR, f'{a.brief}.log')
    log = open(log_path, 'a', encoding='utf-8', buffering=1)
    log.write(f"\n=== sdlc/run auto {a.brief} — {datetime.datetime.now():%Y-%m-%d %H:%M:%S} ===\n")
    deadline = time.time() + float(AUTO.get('max_hours', 12)) * 3600
    actions, waited = 0, 0.0

    def stop(done, found=None, nxt=None, ok=False):
        log.write(f'STOP: {done}\n'); log.close()
        report(f'auto — {a.brief}: {done}', found=(found or []) + [f'log: {os.path.relpath(log_path, ROOT)}',
                                                                    f'digest: {_digest_count(a.brief)} to confirm'],
               nxt=nxt, waiting='you' if not ok else None, ok=ok)
    while True:
        p = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        if p.returncode != 0:
            stop(f'`git pull` failed on {BASE}: ' + (p.stderr or p.stdout).strip()[:300],
                 nxt='make the checkout pullable (commit or stash local changes), then run it again')
        nx = _auto_next(a.brief)
        if nx[0] == 'stop':
            _, done, found, nxt, *ok = nx + ()
            if a.dry_run:
                report(f'dry run — {a.brief}: auto would stop: {done}', found=found, nxt=nxt, ok=True)
            stop(done, found, nxt, ok=bool(ok and ok[0]))
        _, label, args, effects, *env = nx
        env = env[0] if env else {}
        if a.dry_run:
            report(f'dry run — {a.brief}: next action: {label}', found=[
                f"command: {' '.join(f'{k}={v}' for k, v in env.items())}{' ' if env else ''}sdlc/run {' '.join(args)}"], ok=True)
        actions += 1
        if actions > int(AUTO.get('max_actions', 60)) or time.time() > deadline:
            stop(f'stopped at its bounds ({actions - 1} actions; autonomy.max_actions / max_hours).',
                 nxt=f'`sdlc/run auto {a.brief}` to go on')
        t0 = datetime.datetime.now()
        head = f"━━ [{t0:%H:%M:%S}] ▶ auto {actions}: {label} — sdlc/run {' '.join(args)}"
        print('\n' + head, flush=True); log.write(head + '\n'); log.flush()
        proc = subprocess.Popen([sys.executable, RUN_PY, *args], cwd=ROOT, text=True,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, env={**os.environ, **env})
        out = []
        for line in proc.stdout:
            sys.stdout.write(line); log.write(line); out.append(line)
        proc.wait()
        mins, secs = divmod(int((datetime.datetime.now() - t0).total_seconds()), 60)
        tail = f"━━ {'✓' if proc.returncode == 0 else '✗'} auto {actions}: {label} — {mins}m{secs:02d}s"
        print(tail, flush=True); log.write(tail + '\n'); log.flush()
        text = ''.join(out)
        error = _agent_error(text) if proc.returncode != 0 else None
        if error and LIMIT_RE.search(error):
            if waited >= float(AUTO.get('wait_on_limit_hours', 6)):
                stop(f'an agent is still at its usage limit after {waited:.1f} h of waiting.',
                     nxt=f'`sdlc/run auto {a.brief}` once the limit has reset')
            again = datetime.datetime.now() + datetime.timedelta(minutes=30)
            print(f'auto: an agent hit its usage limit; waiting 30 minutes, until {again:%H:%M}, then the same action again '
                  f'({waited:.1f} h waited so far).', flush=True)
            log.write('WAIT: usage limit, 30 min\n'); log.flush()
            time.sleep(1800)
            waited += 0.5
            actions -= 1
            continue
        if proc.returncode != 0 and args[0] == 'approve' and '--agent' in args and \
                re.search(r'the AI gate did not approve .*: (changes_requested|needs_human)', text):
            # a gate round that didn't approve is part of the loop, not a stop: the next action is the author's fix
            # round, or a stop for the human when the gate asks for one or the rounds are used up (_gate_step)
            print(f'auto: the AI gate did not approve; its record decides the next action.', flush=True)
            continue
        if proc.returncode != 0:
            done_, found_, next_ = _last_report(text)
            stop(f'{label} stopped: {done_ or "see its output above"}', found=([f'agent error: {error}'] if error else []) + found_,
                 nxt=(f'{next_}; then `sdlc/run auto {a.brief}` again' if next_ else
                      f'fix what it reports, then `sdlc/run auto {a.brief}` again'))
        st = _auto_state(a.brief)
        if effects.get('fixed'):
            st.setdefault('fixed', {})[effects['fixed'][0]] = effects['fixed'][1]
        if effects.get('drafted'):
            st.setdefault('drafted', {})[effects['drafted']] = True
        _auto_save(a.brief, st)
        if effects.get('stop_after'):
            stop(f'{label} is built: the milestone waits for the PM\'s sign-off.',
                 nxt=f"try the demo, then `{' '.join(f'{k}={v}' for k, v in env.items())} sdlc/run accept {args[1]} "
                     f"--signoff --clients web,android,ios`; then `sdlc/run auto {a.brief}`")
