"""sdlc/run commands that finish work outside the task path (sdlc/tools/run.py): `ship` (a branch made by hand), `accept`
(a milestone's acceptance report), `close` (a task that needs no code change) and `confirm` (a human task)."""
import datetime, glob, os, re, sys, tempfile, time, yaml
from run_core import (BASE, CFG, PLAN, PLAN_ID, PLAN_PATH, REMOTE, ROOT, _await_head, _finish_bookkeeping, _timing,
    _usage_entries, _wait_pipeline, changed_paths, git_hint, load_state, merged_tasks, need_state, need_task, platform,
    report, sh, write_tmp)
from run_questions import _agent_status
from run_steps import _records_done


# ---------------------------------------------------------------- ship (L-031)
OWNED_BRANCHES = (('task/', 'sdlc/run task TASK-n'), ('flc/', 'sdlc/run flc FLC-nnn'), ('records/PLAN-', 'sdlc/run records TASK-n'),
                  ('close/', 'sdlc/run close TASK-n'), ('approve/', 'sdlc/run approve ARTIFACT'),
                  ('done/', 'sdlc/run done FLC-nnn'), ('revise/', 'sdlc/run revise TASK-n'), ('accept/', 'sdlc/run accept MS-n'),
                  ('draft/', 'sdlc/run draft STEP BRF-nnn'), ('digest/', 'sdlc/run digest BRF-nnn'),
                  ('answer/', 'sdlc/run answer ARTIFACT'))


def cmd_ship(a):
    """Ship the current branch: push it, open its change request (or use the open one), wait for the pipeline,
    squash-merge it, switch to the protected branch and pull. For changes made by hand (framework fixes, records,
    runbooks); a branch an sdlc/run command made stays with that command, which also does its bookkeeping."""
    branch = sh(['git', 'branch', '--show-current']).stdout.strip()
    if not branch:
        report('nothing: HEAD is detached; check out the branch to ship.', ok=False)
    if branch == BASE:
        report(f'nothing: you are on {BASE}. Commit your change on a branch (`git switch -c <name>`), then ship it.', ok=False)
    owner = next((cmd for prefix, cmd in OWNED_BRANCHES if branch.startswith(prefix)), None)
    if owner and not a.force:
        report(f"nothing: {branch} belongs to an sdlc/run command; `{owner}` waits, merges and does its bookkeeping.",
               found=['--force ships it anyway, without that bookkeeping'], ok=False)
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    ahead = int(sh(['git', 'rev-list', '--count', f'{REMOTE}/{BASE}..HEAD']).stdout.strip() or 0)
    if not ahead:
        report(f'nothing: {branch} has no commits that {BASE} lacks.', ok=False)
    dirty = [l[3:] for l in sh(['git', 'status', '--porcelain', '--untracked-files=no']).stdout.splitlines()]
    if dirty:
        print(f"Not shipped (uncommitted, stays in your checkout): {', '.join(dirty)}", flush=True)
    head = sh(['git', 'rev-parse', 'HEAD']).stdout.strip()

    t0 = time.monotonic()
    p = sh(['git', 'push', '--quiet', '-u', REMOTE, branch], check=False)
    _timing(branch, 'push', 'git push', time.monotonic() - t0, result='pass' if p.returncode == 0 else 'fail')
    if p.returncode != 0:
        out = (p.stderr or p.stdout or '').strip()
        report(f'ship — {branch}: the push was refused; nothing was opened or merged.',
               found=[out.splitlines()[-1] if out else 'no output'] + ([git_hint(['git', 'push'], out).strip()]
                                                                      if git_hint(['git', 'push'], out) else []),
               nxt='if the remote branch has commits you lack: `git pull --rebase`, then `sdlc/run ship` again',
               waiting='your decision', ok=False)

    plat = platform()
    cr = plat.find_change_request(branch)
    if not cr:
        subjects = sh(['git', 'log', '--reverse', '--format=%s', f'{REMOTE}/{BASE}..HEAD']).stdout.splitlines()
        title = a.title or (subjects[0] if len(subjects) == 1 else branch.replace('-', ' ').replace('/', ': ', 1))
        body = sh(['git', 'log', '--reverse', '--format=### %s%n%n%b', f'{REMOTE}/{BASE}..HEAD']).stdout.strip()
        with tempfile.NamedTemporaryFile('w', suffix='.md', delete=False) as f:
            f.write(f"{body[:60000]}\n\n---\nOpened by `sdlc/run ship` from {branch} ({ahead} commit(s)).\n")
            body_file = f.name
        cr = plat.open_change_request(branch, BASE, title, body_file)
        os.unlink(body_file)
        print(f"Opened {cr['url']}", flush=True)
    else:
        print(f"Using the open change request {cr['url']}", flush=True)
    cr = _await_head(plat, cr['number'], head)   # not the previous head's finished checks
    if cr['sha'] != head:
        report(f"ship — {branch}: {cr['url']} still shows an older head after 3 minutes; nothing was merged.",
               nxt='`sdlc/run ship` again in a minute', waiting='GitHub', ok=False)

    print(f"{cr['url']} — waiting for the pipeline…", flush=True)
    passed, checks = _wait_pipeline(plat, cr['number'], branch)
    lines = '\n'.join(f'               {r:8} {n}' for n, r, _ in checks)
    if not passed:
        report(f"ship — {branch}: {cr['url']} is open, but its pipeline FAILED:\n{lines}",
               found=['a cancelled job is usually a runner problem; a failing check means the change needs a fix'],
               nxt=f"runner problem: `sdlc/run rerun {cr['number']}`, then `sdlc/run ship`; a real failure: fix, commit, "
                   f"`sdlc/run ship` (it pushes and uses the same change request)",
               waiting='your decision', ok=False)
    if a.no_merge:
        report(f"ship — {branch}: pipeline passed on {cr['url']}; not merged (--no-merge).",
               nxt=f'`sdlc/run ship` to merge', waiting='your review')

    sha = plat.merge_change_request(cr['number'], f"{cr['title']} (#{cr['number']})", head)
    sw = sh(['git', 'switch', BASE], check=False)
    pull = sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False) if sw.returncode == 0 else sw
    found = []
    if pull.returncode != 0:
        found.append(f"`git switch {BASE} && git pull` failed: {((pull.stderr or pull.stdout or '').strip().splitlines() or ['?'])[-1]}")
    elif not a.keep_branch:
        sh(['git', 'branch', '-D', branch], check=False)   # squash-merged: git can't tell it is merged, -d would refuse
        found.append(f'local branch {branch} deleted (its head {head[:7]} is what was merged)')
    report(f"ship — {branch}: merged {cr['url']} into {BASE} ({sha[:7]})" +
           (f'; on {BASE}, pulled' if pull.returncode == 0 else '') + f":\n{lines}",
           found=found, ok=pull.returncode == 0,
           nxt=None if pull.returncode == 0 else f'`git switch {BASE} && git pull` by hand',
           waiting=None if pull.returncode == 0 else 'your checkout')


# ---------------------------------------------------------------- accept (step 7: milestone acceptance)
ACCEPT_WORKFLOWS = ('deploy.yml', 'nightly-ios-e2e.yml', 'pr-pipeline.yml')


def _accept_download(plat, rid, label):
    """Download a run's test results and evidence once to .sdlc/acceptance/<run id>/. Returns (folder, problem):
    problem when nothing could be downloaded or the download holds no test results (a run that tested nothing, such
    as the deploy run of a records-only merge, FLC-032); the empty folder is removed then."""
    import shutil
    d = os.path.join(ROOT, '.sdlc', 'acceptance', rid)
    if not (os.path.isdir(d) and os.listdir(d)):
        os.makedirs(d, exist_ok=True)
        print(f'Downloading the results of {label}…', flush=True)
        note = plat.download_test_results(rid, d)
        if note:
            shutil.rmtree(d, ignore_errors=True)
            return None, f'{label}: no test results to download ({note})'
    if not any(f.endswith('.xml') for _, _, fs in os.walk(d) for f in fs):
        shutil.rmtree(d, ignore_errors=True)
        return None, f'{label}: its download holds no test results'
    return d, None


def _accept_runs(plat, refs, ms):
    """Pipeline runs for an acceptance report, each finished, on a commit of the protected branch, with test results.
    Runs given with --evidence must all qualify. By default, per workflow in run.yaml's `acceptance.workflows`, the
    newest finished run on the protected branch that has test results: runs that tested nothing (the deploy run of a
    records-only merge, FLC-032) are skipped and named. Returns (runs, problems, notes)."""
    notes, runs, problems = [], [], []

    def entry(info, d):
        return {'id': info['id'], 'url': info.get('url'), 'workflow': info.get('name'),
                'commit': info.get('head_sha') or '', 'conclusion': info.get('conclusion'), 'dir': d}

    def on_base(info):
        return sh(['git', 'merge-base', '--is-ancestor', info.get('head_sha') or '', f'{REMOTE}/{BASE}'],
                  check=False).returncode == 0

    def label(info):
        return f"run {info['id']} ({info.get('name')}, {(info.get('head_sha') or '?')[:7]})"

    if refs:
        for ref in refs:
            rid = _run_id(ref)
            if not rid:
                problems.append(f'{ref}: not a pipeline run link or id'); continue
            info = plat.run_info(rid)
            if info.get('status') != 'completed':
                problems.append(f"{label(info)} is {info.get('status')}: wait for it to finish"); continue
            if not on_base(info):
                problems.append(f'{label(info)}: not a commit of {BASE} (a pull request run proves nothing on the test '
                                f'environment; start the workflow on {BASE} instead)'); continue
            d, why = _accept_download(plat, rid, label(info))
            if why:
                problems.append(why); continue
            runs.append(entry(info, d))
        return runs, problems, notes
    if not hasattr(plat, 'recent_runs'):
        return [], [f'the platform adapter has no recent_runs: give the runs with --evidence'], []
    for wf in (CFG.get('acceptance') or {}).get('workflows') or ACCEPT_WORKFLOWS:
        skipped, found = [], None
        for info in plat.recent_runs(wf, BASE, 10):
            if not on_base(info):
                continue
            d, why = _accept_download(plat, info['id'], label(info))
            if why:
                skipped.append(info['id']); continue
            found = entry(info, d); break
        if skipped:
            notes.append(f"{wf}: skipped {len(skipped)} newer run(s) without test results ({', '.join(skipped)}), "
                         f"e.g. merges that changed only records")
        if found:
            runs.append(found)
        else:
            notes.append(f'no recent run of {wf} on {BASE} has test results: its cases count as not run. Start it on '
                         f'{BASE} (a pull-request run doesn\'t count), then run this again')
    return runs, problems, notes


def _accept_local_done(rel):
    """After an acceptance report is merged (L-028): the local ledgers and the local copy of the report make way for the
    merged ones, so `git pull` doesn't refuse to overwrite them. The usage entries went with the change request
    (_usage_entries); the report on the protected branch is the one that was signed."""
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'checkout', f'{REMOTE}/{BASE}', '--', 'sdlc/usage'], check=False)
    local = os.path.join(ROOT, rel)
    if os.path.isfile(local) and sh(['git', 'ls-files', '--error-unmatch', rel], check=False).returncode != 0:
        os.remove(local)


def cmd_accept(a):
    """Step 7 (conventions: Acceptance): build the milestone's acceptance report from the Plan, the Test design, the
    test results and evidence of pipeline runs on the protected branch, and the review records; with --signoff, record
    the PM's decision and merge the report in an "Accept PLAN-NNN/MS-n" change request. Frozen once signed off."""
    import build_acceptance as ba
    ms = a.milestone
    if ms not in {m['id'] for m in PLAN.get('milestones') or []}:
        report(f'nothing: {ms} is not a milestone of {PLAN_ID}.', ok=False)
    acc_id = f"ACC-{PLAN_ID.split('-')[1]}-{ms}"
    rel = os.path.join('sdlc', 'releases', f'{acc_id}.yaml')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    on_main = sh(['git', 'show', f'{REMOTE}/{BASE}:{rel}'], check=False)
    main_doc = yaml.safe_load(on_main.stdout) if on_main.returncode == 0 else None
    if main_doc and (main_doc.get('pm_signoff') or {}).get('decision') == 'accepted':   # rejected: a new round (L-027)
        so = main_doc['pm_signoff']
        report(f"nothing: {acc_id} is accepted ({so.get('by')}, {so.get('at')}) and frozen.",
               nxt='a change after sign-off is a new issue: a fast-lane change or a new Spec version', ok=False)
    plat = platform()
    if not all(hasattr(plat, f) for f in ('run_info', 'download_test_results')):
        report(f'nothing: the platform adapter ({CFG["adapters"]["platform"]}) has no run_info / '
               f'download_test_results, which `accept` needs to read the runs.', ok=False)
    runs, problems, notes = _accept_runs(plat, a.evidence, ms)
    if problems or not runs:
        report(f'accept — {ms}: no report; these runs can\'t be used.', found=problems or ['no runs'],
               nxt=f'wait for a run to finish, or give the runs: `sdlc/run accept {ms} --evidence <run> …`',
               waiting='your decision', ok=False)
    local = os.path.join(ROOT, rel)
    previous = yaml.safe_load(open(local, encoding='utf-8')) if os.path.isfile(local) else main_doc
    if main_doc and (main_doc.get('pm_signoff') or {}).get('decision') == 'rejected' and \
            ((previous or {}).get('round') or 0) <= (main_doc.get('round') or 1):
        previous = main_doc   # the rejected round on the protected branch starts the next one; a later local round is kept
    q = {}
    qp = os.path.join(ROOT, 'tests', 'quarantine.yaml')
    if os.path.isfile(qp):
        q = {x['case']: x for x in yaml.safe_load(open(qp, encoding='utf-8')) or []}
    print('Reading the usage ledger (this takes a while on a long one)…', flush=True)
    usage = ba.usage_to_date(ROOT, PLAN_ID)
    doc = ba.build(PLAN_PATH, ms, merged_tasks(), runs, previous, q, ROOT, usage)
    os.makedirs(os.path.dirname(local), exist_ok=True)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(ba.dump(doc))
    s = doc['summary']
    ev = ' '.join(f"--evidence {r['id']}" for r in runs)
    lines = notes + [f"{r['workflow']}: {r['url']} ({r['commit'][:7]}, {r['conclusion']})" for r in runs]
    lines += [f"stories accepted {s['stories_accepted']}/{s['stories_total']}; cases " +
              ', '.join(f'{k} {v}' for k, v in s['cases'].items())]
    if s['inferred_acs']:
        lines.append(f"inferred ACs, seen working for the first time in the demo: {', '.join(s['inferred_acs'])}")
    lines += [f"{n['id']} ({n['task']}): {n['status']}" for n in s['nfr_checks'] if n['status'] != 'pass']
    lines += [f"issue {i['id']} ({i['about']}): {i['text'][:110]}" for i in doc['issues']][:25]
    if not a.signoff:
        demo = doc['demo']
        report(f"accept — {ms}: {rel} generated (not committed)" +
               (f", round {doc['round']} (round(s) {', '.join(str(r['round']) for r in doc['rounds'])} rejected)" if doc['rounds'] else '') + '.',
               found=lines + ([f"demo: {demo['runbook']}, sections: {'; '.join(demo['sections'])}"] if demo['runbook']
                              else ['no demo runbook (runbooks/acceptance-demo.md next to the Plan)']),
               nxt=(f"read the report and try the demo; classify your own objections in its `issues` (bug | "
                    f"spec_change | new_brief), then `sdlc/run accept {ms} {ev} --signoff --clients web,android,ios "
                    f"[--decision rejected] [--notes \"…\"] [--as NAME] [--minutes M]`"),
               waiting='your review')
    decision = a.decision
    blockers = ba.signoff_problems(doc, decision)
    if blockers:
        report(f'accept — {ms}: not signed off as {decision}.', found=blockers + lines,
               nxt=('a failing case is a bug (fast lane) or a wrong AC (new Spec version): classify it, fix it, then run '
                    f'`sdlc/run accept {ms}` again; or sign off with `--decision rejected`'),
               waiting='your decision', ok=False)
    if not a.clients:
        report(f'nothing: say where you tried the demo: `--clients web,android,ios` (any of them).', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    print('\n'.join(lines))
    if input(f"\nYou tried {doc['demo'].get('runbook') or 'the demo'} ({'; '.join(doc['demo']['sections'])}) on "
             f"{a.clients}? [y/N] ").strip().lower() != 'y':
        report(f'nothing: try the demo first. {acc_id} is not signed off.', ok=False)
    ux = doc.get('ux_review')
    if ux and decision == 'accepted' and input(
            f"The screens ({', '.join(ux['screens'])}) match the approved UX design {ux['ux_design']} "
            f"({'; '.join(m.get('link', '') for m in ux['mockups'])})? [y/N] ").strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off. A screen that doesn\'t match is an issue: add it to `issues` and '
               f'classify it (bug | spec_change | new_brief), or sign off with `--decision rejected`.', ok=False)
    if input(f'Sign off {ms} as {decision}, as {who}? [y/N] ').strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off.', ok=False)
    now = datetime.datetime.now(datetime.timezone.utc)
    doc['pm_signoff'] = {'decision': decision, 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ'),
                         'notes': a.notes or ''}
    doc['demo']['clients'] = [c.strip() for c in a.clients.split(',') if c.strip()]
    if a.minutes:
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject', acc_id,
            '--phase', 'acceptance', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
    text = ba.dump(doc)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(text)
    verb = 'Accept' if decision == 'accepted' else 'Reject'
    title = f'{verb} {PLAN_ID}/{ms} ({acc_id})'
    branch = f"accept/{acc_id}-r{doc['round']}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'accept — {acc_id} (resumed)',
                                  f'sdlc/run accept {ms} {ev} --signoff --clients {a.clients}')
        _accept_local_done(rel)
        report(f"accept — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt='run `git pull`')
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    os.makedirs(os.path.dirname(os.path.join(wt, rel)), exist_ok=True)
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write(text)
    ufiles, moved = _usage_entries(wt)
    sh(['git', 'add', rel, *ufiles], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', title, '-m', f'Signed off by {who} with sdlc/run accept.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f"**{who}** signs off **{PLAN_ID}/{ms}** as **{decision}** ({now:%Y-%m-%d}), after trying the "
                     f"demo on {a.clients}.\n\n" + ''.join(f'- {l}\n' for l in lines) +
                     f"\nReport: `{rel}`. Opened by `sdlc/run accept`.\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'accept — {acc_id}',
                              f'sdlc/run accept {ms} {ev} --signoff --clients {a.clients}')
    _accept_local_done(rel)
    report(f"accept — {PLAN_ID}/{ms} signed off as {decision} by {who} and merged to {BASE} ({sha[:7]}, {cr['url']}), "
           f"with {moved} usage entr{'y' if moved == 1 else 'ies'}.",
           nxt='run `git pull`; then the next milestone, or `sdlc/run status`', waiting='your next command')


# ---------------------------------------------------------------- close (a task that needs no code change)
CLOSE_TITLE_TAIL = ' (no code change)'


def _run_id(ref):
    m = re.search(r'/actions/runs/(\d+)', ref) or re.fullmatch(r'\s*(\d+)\s*', ref)
    return m.group(1) if m else None


def _close_evidence(plat, task, t, base, refs):
    """Check the pipeline runs `refs` for task `t`: each finished, on a commit of the protected branch that contains
    `base`, and every case in the task's `tests` has test results there, all passing.
    Returns (runs, lines, problems)."""
    import shutil
    from check_cases import junit_results
    cases = t.get('tests') or []
    runs, problems, seen = [], [], {c: [] for c in cases}
    for ref in refs:
        rid = _run_id(ref)
        if not rid:
            problems.append(f'{ref}: not a pipeline run link or id'); continue
        info = plat.run_info(rid)
        label = f"run {rid} ({info.get('name')}, {(info.get('head_sha') or '?')[:7]})"
        if info.get('status') != 'completed':
            problems.append(f"{label} is {info.get('status')}: wait for it to finish"); continue
        sha = info.get('head_sha') or ''
        if sh(['git', 'merge-base', '--is-ancestor', sha, f'{REMOTE}/{BASE}'], check=False).returncode != 0:
            problems.append(f'{label}: not a commit of {BASE}'); continue
        if sh(['git', 'merge-base', '--is-ancestor', base, sha], check=False).returncode != 0:
            problems.append(f"{label}: older than {base[:7]}, where {task}'s branch started; it doesn't run what "
                            f"{task} depends on"); continue
        tmp = tempfile.mkdtemp(prefix=f'sdlc-close-{rid}-')
        try:
            note = plat.download_test_results(rid, tmp)
            got = junit_results([tmp])
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
        if note:
            problems.append(f'{label}: could not download its test results ({note})')
        mine = {c: [{'test': n, 'result': r} for n, r in got.get(c, [])] for c in cases}
        for c, v in mine.items():
            seen[c] += [(rid, x['test'], x['result']) for x in v]
        runs.append({'run': info.get('url'), 'workflow': info.get('name'), 'commit': sha,
                     'conclusion': info.get('conclusion'), 'cases': mine})
    lines = [f'{c}: {n} [{r}] (run {rid})' for c in cases for rid, n, r in seen[c]]
    lines += [f"run {r['run']}: {r['workflow']} on {r['commit'][:7]}, concluded {r['conclusion']}" for r in runs]
    for c in cases:
        if not seen[c]:
            problems.append(f'{c}: no test named after it in these runs')
        bad = [f'{n} [{r}] (run {rid})' for rid, n, r in seen[c] if r != 'pass']
        if bad:
            problems.append(f"{c}: not passing: {'; '.join(bad)}")
    if not cases:
        problems.append(f"{task} has no cases in `tests`: nothing a pipeline run can prove; it needs a Plan revision "
                        f"or a human decision, not `close`")
    return runs, lines, problems


def cmd_close(a):
    """S6 + S7 for an agent task that needs no code change: its cases pass in pipeline runs of the protected branch,
    and a human approves. The close record and the usage entries reach the protected branch in one change request
    titled "PLAN-nnn/TASK-n: <title> (no code change)", so the task counts as merged (titles, Plan rule 13) and its
    cases are required from then on (check_cases.py)."""
    t = need_task(a.task)
    st = need_state(a.task, 'S2')
    if st.get('executor') == 'human':
        report(f'nothing: {a.task} is a human task.', ok=False)
    if 'S6' in st['steps']:
        report(f'nothing: {a.task} is already merged or closed.', ok=False)
    plat = platform()
    branch = f'close/{PLAN_ID}-{a.task}'
    cwt = os.path.join(ROOT, '.sdlc', 'worktrees', f'close-{a.task}')
    title = f"{PLAN_ID}/{a.task}: {t['title']}{CLOSE_TITLE_TAIL}"
    rerun = f'sdlc/run close {a.task}'
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', cwt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", None, f'close — {a.task} (resumed)', rerun)
        _close_done(a.task, st, cr, sha, 'resumed: the close change request')
    if not all(hasattr(plat, f) for f in ('run_info', 'download_test_results')):
        report(f'nothing: the platform adapter ({CFG["adapters"]["platform"]}) has no run_info / download_test_results, '
               f'which `close` needs to read the runs.', ok=False)
    if st.get('change_request'):
        report(f"nothing: {a.task} has a change request ({st['change_request']['url']}); it goes through review and "
               f"`sdlc/run merge`.", ok=False)
    wt = st['worktree']
    if not os.path.isdir(wt):
        report(f'nothing: the worktree of {a.task} is gone ({os.path.relpath(wt, ROOT)}).', ok=False)
    if changed_paths(wt):
        report(f"nothing: {st['branch']} has commits; {a.task} goes through `sdlc/run task {a.task}` (pr, review, "
               f"merge).", ok=False)
    status, open_q, _ = _agent_status(st.get('last_agent_output'))
    if open_q:
        report(f"nothing: the agent's last report has open questions ({', '.join(open_q)}); answer them first.", ok=False)
    if not a.evidence:
        report(f'nothing: give the pipeline runs that prove {a.task}: `--evidence <run link or id>`, once per run.',
               ok=False)
    base = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    print(f"Reading {len(a.evidence)} pipeline run(s) for {', '.join(t.get('tests') or []) or a.task}…", flush=True)
    runs, lines, problems = _close_evidence(plat, a.task, t, base, a.evidence)
    ev = ' '.join(f'--evidence {e}' for e in a.evidence)
    if problems:
        report(f'close — {a.task}: not closed; these runs don\'t prove it.', found=problems + lines,
               nxt=f'a failing case: save the failure to a file and `sdlc/run task {a.task} --message <file>`; '
                   f'a run still going or missing: wait for it, then `{rerun} {ev}`', waiting='your decision', ok=False)
    note = [] if status == 'no_change' else [f"the hand-over says {status or 'no status'}, not no_change: check that "
                                              f"its evidence shows nothing needed to change"]
    if not a.approve:
        report(f"close — {a.task}: {', '.join(t.get('tests') or [])} pass in these runs; the branch has no commits.\n"
               f"             Check that every platform the cases run on is in the list (e.g. browser, Android, iOS), "
               f"then approve.", found=note + lines,
               nxt=f'`{rerun} {ev} --approve [--as NAME] [--minutes M]` — merges "{title}" with the close record',
               waiting='your approval')
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    now = datetime.datetime.now(datetime.timezone.utc)
    if a.minutes:   # before the usage entries are copied, so this entry goes with them
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
            f'{PLAN_ID}/{a.task}', '--phase', 'review', '--who', who, '--activity', 'review', '--minutes', str(a.minutes)])
    sh(['git', 'worktree', 'add', '-B', branch, cwt, f'{REMOTE}/{BASE}'])
    rel = os.path.join('sdlc', 'reviews', PLAN_ID, a.task, 'no-change.yaml')
    os.makedirs(os.path.dirname(os.path.join(cwt, rel)), exist_ok=True)
    record = {'id': f'CLOSE-{a.task}', 'type': 'no_change_close', 'task': f'{PLAN_ID}/{a.task}',
              'date': now.strftime('%Y-%m-%d'), 'plan_version': PLAN.get('version'), 'base': base,
              'agent': {'role': st.get('role'), 'status': status,
                        'report': os.path.basename(st.get('last_agent_output') or '')},
              'definition_of_done': t.get('definition_of_done') or [], 'tests': t.get('tests') or [],
              'evidence': runs,
              'human_decision': {'decision': 'approved', 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ')}}
    with open(os.path.join(cwt, rel), 'w', encoding='utf-8') as f:
        f.write(f"# {PLAN_ID}/{a.task} closed without a code change by `sdlc/run close`: the branch had no commits, and "
                f"the task's cases passed\n# in these pipeline runs of {BASE}. The agent's report stays in the local "
                f"state (.sdlc/tasks/).\n" + yaml.safe_dump(record, sort_keys=False, allow_unicode=True))
    ufiles, moved = _usage_entries(cwt)
    files = [rel] + ufiles
    sh(['git', 'add', *files], cwd=cwt)
    sh(['git', 'commit', '--quiet', '-m', title], cwd=cwt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=cwt)
    body = write_tmp(f"{PLAN_ID}/{a.task} needs no code change: the agent found the behaviour already built, and "
                     f"its cases pass in pipeline runs of `{BASE}`. Approved by {who}; opened by `sdlc/run close`.\n\n" +
                     ''.join(f"- {r['workflow']}: {r['run']} ({r['commit'][:7]}, {r['conclusion']})\n" for r in runs) +
                     '\n' + ''.join(f'- `{l}`\n' for l in lines if not l.startswith('run ')) +
                     '\nFiles:\n' + ''.join(f'- `{f}`\n' for f in files))
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", cwt, f'close — {a.task}', rerun)
    _close_done(a.task, st, cr, sha, f"the close record and {moved} usage entr{'y' if moved == 1 else 'ies'}")


def _close_done(task, st, cr, sha, what):
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run close (no code change)', 'commit': sha}
    if st.get('branch'):
        sh(['git', 'worktree', 'remove', '--force', st['worktree']], check=False)
        sh(['git', 'branch', '-D', st['branch']], check=False)
    _records_done(task, st, cr, sha, what)


# ---------------------------------------------------------------- confirm (a human task is done)
def cmd_confirm(a):
    """S6 + S7 for a human task (executor: human). The human confirms each item of its definition of done and lists
    the findings; a change request titled "PLAN-nnn/TASK-n: <title>" merges the confirm record
    (sdlc/reviews/<plan>/<task>/human.yaml) with the usage entries. The title makes the task count as merged, so the
    tasks that depend on it can start. Before this, a human task counted as done only when a task depending on it had
    merged, so one whose dependents were all human tasks could never be done (PLAN-001/TASK-56 → TASK-57)."""
    t = need_task(a.task)
    if t.get('executor') != 'human':
        report(f'nothing: {a.task} is an agent task; it is merged through `sdlc/run task {a.task}`.', ok=False)
    plat = platform()
    branch = f'confirm/{PLAN_ID}-{a.task}'
    cwt = os.path.join(ROOT, '.sdlc', 'worktrees', f'confirm-{a.task}')
    title = f"{PLAN_ID}/{a.task}: {t['title']}"
    rerun = f'sdlc/run confirm {a.task}'
    st = load_state(a.task)
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', cwt], check=False)
        sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", None, f'confirm — {a.task} (resumed)', rerun)
        _confirm_done(a.task, st, cr, sha, 'resumed: the confirm change request')
    if st and 'S6' in st['steps'] or a.task in merged_tasks():
        report(f'nothing: {a.task} is already done.', ok=False)
    if not st:
        report(f'nothing: {a.task} has not been started.',
               nxt=f'`sdlc/run start {a.task}` — checks its dependencies and shows its runbook', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    dod = t.get('definition_of_done') or []
    findings = [f.strip() for f in a.finding or [] if f.strip()]
    print(f"Confirming {a.task}: {t['title']} as {who}.")
    print('Answer y to confirm each item of its definition of done; anything else stops.\n')
    for item in dod:
        if input(f'{item}\n  done? [y/N] ').strip().lower() != 'y':
            report(f'nothing: you did not confirm "{item[:80]}". {a.task} stays open.',
                   nxt=f'finish it, then `{rerun}` again (a finding you logged elsewhere: `--finding "FLC-nnn: …"`)',
                   ok=False)
    print('\nFindings:' + (''.join(f'\n  - {f}' for f in findings) if findings else ' none (add them with --finding "…")'))
    if input(f'\nConfirm {a.task} done? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not confirmed. {a.task} stays open.', ok=False)
    now = datetime.datetime.now(datetime.timezone.utc)
    if a.minutes:   # before the usage entries are copied, so this entry goes with them
        sh([sys.executable, os.path.join(ROOT, 'sdlc', 'tools', 'usage_log.py'), 'human', '--subject',
            f'{PLAN_ID}/{a.task}', '--phase', 'implementation', '--who', who, '--activity', 'human_task',
            '--minutes', str(a.minutes)])
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, cwt, f'{REMOTE}/{BASE}'])
    rel = os.path.join('sdlc', 'reviews', PLAN_ID, a.task, 'human.yaml')
    os.makedirs(os.path.dirname(os.path.join(cwt, rel)), exist_ok=True)
    runbook = glob.glob(os.path.join(os.path.dirname(PLAN_PATH), 'runbooks', f'{a.task}.*'))
    record = {'id': f'CONFIRM-{a.task}', 'type': 'human_task_confirm', 'task': f'{PLAN_ID}/{a.task}',
              'date': now.strftime('%Y-%m-%d'), 'plan_version': PLAN.get('version'),
              'runbook': os.path.relpath(runbook[0], ROOT) if runbook else None,
              'definition_of_done': [{'item': i, 'confirmed': True} for i in dod],
              'findings': findings, 'minutes': a.minutes,
              'human_decision': {'decision': 'done', 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ')}}
    with open(os.path.join(cwt, rel), 'w', encoding='utf-8') as f:
        f.write(f"# {PLAN_ID}/{a.task}, a human task, confirmed done by `sdlc/run confirm`: each item of its definition of "
                f"done confirmed by the person who did it.\n" + yaml.safe_dump(record, sort_keys=False, allow_unicode=True))
    ufiles, moved = _usage_entries(cwt)
    files = [rel] + ufiles
    sh(['git', 'add', *files], cwd=cwt)
    sh(['git', 'commit', '--quiet', '-m', title, '-m', f'Human task confirmed by {who} with sdlc/run confirm.'], cwd=cwt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=cwt)
    body = write_tmp(f"**{who}** confirms {PLAN_ID}/{a.task}, a human task, done ({now:%Y-%m-%d}): every item of its "
                     f"definition of done is confirmed.\n\n" + ''.join(f'- [x] {i}\n' for i in dod) +
                     '\n**Findings:**' + (''.join(f'\n- {f}' for f in findings) if findings else ' none') +
                     '\n\nOpened by `sdlc/run confirm`.\n\nFiles:\n' + ''.join(f'- `{f}`\n' for f in files))
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", cwt, f'confirm — {a.task}', rerun)
    _confirm_done(a.task, st, cr, sha, f"the confirm record and {moved} usage entr{'y' if moved == 1 else 'ies'}")


def _confirm_done(task, st, cr, sha, what):
    st = st or {'task': task, 'plan_version': PLAN.get('version'), 'executor': 'human', 'steps': ['S1']}
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run confirm (human task)', 'commit': sha}
    _records_done(task, st, cr, sha, what)
