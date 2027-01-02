"""sdlc/run commands that finish work outside the task path (sdlc/tools/run.py): `ship` (a branch made by hand), `accept`
(a milestone's acceptance report), `consolidate` (an accepted Change proposal into its feature folders), `retire` (what the feature folders own and nothing reads any more), `release` (step 8: a release record, its approval and how it ended),
`close` (a task that needs no code change) and `confirm` (a human task)."""
import datetime, glob, hashlib, os, re, subprocess, sys, tempfile, time, yaml
from run_core import (BASE, CFG, PLAN, PLAN_ID, PLAN_PATH, REMOTE, ROOT, _await_head, _finish_bookkeeping, _timing,
    _reset_usage, _usage_entries, _wait_pipeline, card_version, changed_paths, git_hint, hands_off_for, load_state,
    merged_tasks, need_state, need_task, pend_digest, platform, progress, report, run_agent, save_state, sh, write_tmp)
from run_gates import _artifact_file, _artifact_meta
from sdlc_lib import consolidation, feature_specs, front_matter
from run_questions import _agent_status
from run_steps import _records_done
from run_worktrees import drop_worktree, worktree_path


# ---------------------------------------------------------------- ship (L-031)
OWNED_BRANCHES = (('task/', 'sdlc/run task TASK-n'), ('flc/', 'sdlc/run flc FLC-nnn'), ('records/PLAN-', 'sdlc/run records TASK-n'),
                  ('close/', 'sdlc/run close TASK-n'), ('confirm/', 'sdlc/run confirm TASK-n'), ('approve/', 'sdlc/run approve ARTIFACT'),
                  ('done/', 'sdlc/run done FLC-nnn'), ('revise/', 'sdlc/run revise TASK-n'), ('accept/', 'sdlc/run accept MS-n'),
                  ('draft/', 'sdlc/run draft STEP BRF-nnn'), ('pace/', 'sdlc/run pace BRF-nnn'), ('digest/', 'sdlc/run digest BRF-nnn'),
                  ('answer/', 'sdlc/run answer ARTIFACT'), ('consolidate/', 'sdlc/run consolidate CP-nnn'),
                  ('revert/', 'sdlc/run watch TASK-n'), ('retire/', 'sdlc/run retire'), ('release/', 'sdlc/run release'))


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

    progress(f"{cr['url']} — waiting for the pipeline…")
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
    elif os.path.isfile(local):   # a later round: the rejected report was pulled, and this round changed it (L-069)
        sh(['git', 'checkout', 'HEAD', '--', rel], check=False)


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
               nxt='a change after sign-off is a new issue: a fast-lane change or a new Change proposal version', ok=False)
    plat = platform()
    signed = next((c for c in plat.list_change_requests() if str(c.get('branch', '')).startswith(f'accept/{acc_id}-r')), None)
    if signed:   # signed off, then its pipeline failed: resume before anything is built or asked again (L-069)
        verb = 'Accept' if a.decision == 'accepted' else 'Reject'
        if not a.signoff or not signed['title'].startswith(verb):
            report(f"nothing: {signed['url']} is open: {signed['title']}.",
                   nxt=f"the same sign-off again (`--signoff`, with the same decision) merges it once its pipeline passes; to "
                       f"decide otherwise, close it first", waiting='your decision', ok=False)
        sha = _finish_bookkeeping(plat, signed, f"{signed['title']} (#{signed['number']})", None,
                                  f'accept — {acc_id} (resumed)', f'sdlc/run accept {ms} --signoff' +
                                  ('' if a.decision == 'accepted' else ' --decision rejected'))
        _accept_local_done(rel)
        report(f"accept — {signed['title']}: merged to {BASE} ({sha[:7]}, {signed['url']}).", nxt='run `git pull`')
    if not all(hasattr(plat, f) for f in ('run_info', 'download_test_results')):
        report(f'nothing: the platform adapter ({CFG["adapters"]["platform"]}) has no run_info / '
               f'download_test_results, which `accept` needs to read the runs.', ok=False)
    runs, problems, notes = _accept_runs(plat, a.evidence, ms)
    if problems or not runs:
        report(f'accept — {ms}: no report; these runs can\'t be used.', found=problems or notes or ['no runs'],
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
    digest = None   # the protected branch's digest, as `sdlc/run digest` reads it (L-052)
    try:
        dbrief = ba.brief_of(ROOT, PLAN_ID)
    except LookupError:
        dbrief = None
    if dbrief:
        shown = sh(['git', 'show', f'{REMOTE}/{BASE}:sdlc/autonomy/{dbrief}.yaml'], check=False)
        digest = (yaml.safe_load(shown.stdout) or {}) if shown.returncode == 0 else {}
    doc = ba.build(PLAN_PATH, ms, merged_tasks(), runs, previous, q, ROOT, usage, digest=digest)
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
    aut = doc.get('autonomy') or {}
    if aut.get('to_confirm'):
        lines.append(f"decisions to confirm before sign-off ({aut['digest']}, `sdlc/run digest "
                     f"{os.path.splitext(os.path.basename(aut['digest']))[0]}`):")
        lines += [f"  {e['id']} {e['kind']}: {e['subject']}" for e in aut['to_confirm']][:40]
    if not a.signoff:
        demo = doc['demo']
        report(f"accept — {ms}: {rel} generated (not committed)" +
               (f", round {doc['round']} (round(s) {', '.join(str(r['round']) for r in doc['rounds'])} rejected)" if doc['rounds'] else '') + '.',
               found=lines + ([f"demo: {demo['runbook']}, sections: {'; '.join(demo['sections'])}"] if demo['runbook']
                              else ['no demo runbook (runbooks/acceptance-demo.md next to the Plan)']),
               nxt=(("confirm or overturn the decisions above (`sdlc/run digest`), then " if aut.get('to_confirm') else '') +
                    f"read the report and try the demo; classify your own objections in its `issues` (bug | "
                    f"proposal_change | new_brief), then `sdlc/run accept {ms} {ev} --signoff --clients web,android,ios "
                    f"[--decision rejected] [--notes \"…\"] [--as NAME] [--minutes M]`"),
               waiting='your review')
    decision = a.decision
    blockers = ba.signoff_problems(doc, decision)
    if blockers:
        report(f'accept — {ms}: not signed off as {decision}.', found=blockers + lines,
               nxt=(('decisions waiting in the digest: `sdlc/run digest` (--confirm, or --overturn with your answer); '
                     if aut.get('to_confirm') else '') + 'a failing case is a bug (fast lane) or a wrong AC (new Change proposal version): classify it, fix it, then run '
                    f'`sdlc/run accept {ms}` again; or sign off with `--decision rejected`'),
               waiting='your decision', ok=False)
    if not a.clients:
        report(f'nothing: say where you tried the demo: `--clients web,android,ios` (any of them).', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    print('\n'.join(lines))
    if getattr(a, 'yes', False):   # asked once for the whole Brief (`sdlc/run signoff`)
        if not hands_off_for(PLAN_ID):
            report('nothing: --yes belongs to `sdlc/run signoff`, in the hands-off run mode.', ok=False)
        return _accept_signed(a, plat, doc, ms, rel, acc_id, decision, who, lines)
    if input(f"\nYou tried {doc['demo'].get('runbook') or 'the demo'} ({'; '.join(doc['demo']['sections'])}) on "
             f"{a.clients}? [y/N] ").strip().lower() != 'y':
        report(f'nothing: try the demo first. {acc_id} is not signed off.', ok=False)
    ux = doc.get('ux_review')
    if ux and decision == 'accepted' and input(
            f"The screens ({', '.join(ux['screens'])}) match the approved UX design {ux['ux_design']} "
            f"({'; '.join(m.get('link', '') for m in ux['mockups'])})? [y/N] ").strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off. A screen that doesn\'t match is an issue: add it to `issues` and '
               f'classify it (bug | proposal_change | new_brief), or sign off with `--decision rejected`.', ok=False)
    if input(f'Sign off {ms} as {decision}, as {who}? [y/N] ').strip().lower() != 'y':
        report(f'nothing: {acc_id} is not signed off.', ok=False)
    _accept_signed(a, plat, doc, ms, rel, acc_id, decision, who, lines)


def _accept_signed(a, plat, doc, ms, rel, acc_id, decision, who, lines):
    """Write the PM's decision into the report and merge it."""
    import build_acceptance as ba
    local = os.path.join(ROOT, rel)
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
                              f'sdlc/run accept {ms} --signoff' + ('' if decision == 'accepted' else ' --decision rejected'))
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
    cwt = worktree_path(a.task, 'close')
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
    base = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    agent = getattr(a, 'agent', False)
    if agent:   # hands-off mode: the tests on dev are the proof, and nobody approves it before the digest
        import run_handsoff
        brief = hands_off_for(f'{PLAN_ID}/{a.task}')
        if not brief or not run_handsoff._dev_workflows():
            report('nothing: --agent needs the hands-off run mode and autonomy.dev_tests (sdlc/run.yaml).', ok=False)
        infos = run_handsoff.dev_runs(plat, brief)
        a.evidence, a.approve = [r['id'] for r in infos], True
        a.as_ = a.as_ or 'the hands-off run (sdlc/run close --agent)'
        first = infos[0].get('head_sha') or ''
        if sh(['git', 'diff', '--quiet', first, base, '--', '.', ':!sdlc'], check=False).returncode == 0:
            base = first   # only records changed since these runs' commit
    if not a.evidence:
        report(f'nothing: give the pipeline runs that prove {a.task}: `--evidence <run link or id>`, once per run.',
               ok=False)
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
    if agent:
        pend_digest(brief, [{'kind': 'no_change', 'subject': f'{PLAN_ID}/{a.task}', 'link': cr['url'], 'risk': 'unsettled question',
                             'text': f"closed without a change: its agent found it already built, and {', '.join(t.get('tests') or [])} "
                                     f"pass on dev"}])
    _close_done(a.task, st, cr, sha, f"the close record and {moved} usage entr{'y' if moved == 1 else 'ies'}")


def _close_done(task, st, cr, sha, what):
    st['steps'].append('S6'); st['merged'] = {'by': 'sdlc/run close (no code change)', 'commit': sha}
    if st.get('branch'):
        drop_worktree(st['worktree'], st['branch'])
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
    cwt = worktree_path(a.task, 'confirm')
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
    if not st and hands_off_for(f'{PLAN_ID}/{a.task}'):   # setup and final checks need no start signal
        missing = [d for d in t.get('depends_on') or [] if d not in merged_tasks()]
        if missing:
            report(f"nothing: {a.task} depends on {', '.join(missing)}, not done yet.", ok=False)
        st = {'task': a.task, 'plan_version': PLAN.get('version'), 'executor': 'human', 'steps': ['S1']}
        save_state(a.task, st)
    if not st:
        report(f'nothing: {a.task} has not been started.',
               nxt=f'`sdlc/run start {a.task}` — checks its dependencies and shows its runbook', ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    dod = t.get('definition_of_done') or []
    findings = [f.strip() for f in a.finding or [] if f.strip()]
    failed = []
    for cmd in t.get('verify') or []:   # what a machine can check of a human's work (Plan rule 19)
        p = sh(cmd, check=False) if isinstance(cmd, list) else subprocess.run(['bash', '-c', cmd], cwd=ROOT, capture_output=True, text=True)
        print(f"Check: {cmd}: {'pass' if p.returncode == 0 else 'FAIL'}", flush=True)
        if p.returncode != 0:
            failed.append(f"{cmd}: {((p.stderr or p.stdout).strip().splitlines() or ['no output'])[-1][:200]}")
    if failed:
        report(f'nothing: {a.task} is not done yet: {len(failed)} of its checks fail.', found=failed, nxt=f'`{rerun}` once they pass', ok=False)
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


# ---------------------------------------------------------------- consolidate (step 7a: feature folders; L-051, L-054)
def _consolidate_packet(cp, cmeta, crel, names, specs, plans):
    """The proposal agent's packet for consolidation mode: what to read and which files it may change."""
    folder = os.path.dirname(crel)
    related = sorted({os.path.relpath(p, ROOT) for p in glob.glob(os.path.join(ROOT, folder, '*'))
                      if re.match(r'(ARCH|TST|UXD)-\d+', os.path.basename(p)) and not p.endswith('.view.md')})
    files = '\n'.join(f"- `sdlc/features/{n}/`" + ('' if n in specs else ' (new: start from `sdlc/templates/feature/`)')
                      for n in names)
    folders = ' '.join(f'sdlc/features/{n}' for n in names)
    return f"""# Consolidate {cp} into its feature folders

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/proposal.md` (section *Consolidation mode*), the
Feature rules in `sdlc/conventions.md` (Feature; Change proposal rules 10 and 12).

Every milestone of {', '.join(plans)} is accepted, so {cp} v{cmeta.get('version')} (`{crel}`) is delivered. Fold it
into exactly these feature folders, the ones its `features` names, and change nothing outside them (the product
files `sdlc/features/product/theme.yaml` and `openapi.yaml` are built, not written):

{files}

Sources: `{crel}`, and for ux.md and architecture.md also {', '.join(f'`{r}`' for r in related) or 'its folder'}.
What each folder already holds is the feature today: change it only where {cp} changes it.

- spec.md: add every AC, BR and NFR of {cp} that isn't superseded, with its full ID in bold (`**{cp}/US-1.AC-1**`);
  replace every item it supersedes (its `supersedes:` tags) with the superseding one. Put {cp} in
  `change_proposals`, set `updated` to today, add a Change log line.
- ux.md and architecture.md: copy, under `from` markers, the screens, navigation, states, decisions and rules of
  {cp}'s UX design and Architecture that apply to the feature, and replace the copies they change. Don't rewrite a
  copied part: the check compares it with its source.
- Then build and check: `python3 sdlc/tools/build_feature.py {folders} --product --consolidating {cp}` (tests.yaml, the Operations
  table, the required screens of a new ux.md, the product files) and
  `python3 sdlc/tools/check_feature.py --consolidating {cp}`. Every item of {cp} must end up in exactly one folder, every acceptance
  criterion verified by a case or given a reason in `untested`.
- An item that fits none of these features, or a contradiction with what a feature folder says: don't guess. Change
  nothing and hand over `blocked` with the question for the PM.

Commit your changes in one commit titled "Consolidate {cp} into {', '.join(names)}". Don't push. End with:

```yaml
hand_over:
  status: done            # done | blocked
  question: null          # for blocked: what the PM must decide
```
"""


def cmd_consolidate(a):
    """Step 7a (conventions: Feature): consolidate an accepted Change proposal into the feature folders its
    `features` names, by the proposal agent; --approve: the PM approves and merges it.

    Before: the Change proposal is approved, names its features (rule 12), every milestone of its Plan(s) is accepted,
    and not every named feature folder lists it yet.
    Changes: on branch consolidate/<CP> (its own worktree), the agent writes the folder sdlc/features/<name>/ of each
    named feature; build_feature.py --consolidating copies in its cases, contract, theme and data, then
    check_feature.py --consolidating compares every copy of it with its source, once (L-063), with one round for the
    agent to fix what it finds. From the merge on, the feature folders own its items. Commits the usage
    entries, pushes, opens "Consolidate <CP> into <features>" and waits for its pipeline.
    Stops: for the PM's review of the change request (then `--approve`), a blocked agent, failing checks, or a failed
    pipeline. --approve confirms, merges and pulls."""
    cp = a.proposal.upper()
    path = _artifact_file(cp)
    if not path or not cp.startswith('CP-'):
        report(f'nothing: no Change proposal {cp} under sdlc/artifacts/.', ok=False)
    cmeta, _ = _artifact_meta(path)
    crel = os.path.relpath(path, ROOT)
    branch = f'consolidate/{cp}'
    rerun = f'sdlc/run consolidate {cp}'
    plat = platform()
    cr = plat.find_change_request(branch)
    if cr:
        if not a.approve:
            report(f"consolidate — {cp}: {cr['url']} is open for the PM's review.",
                   nxt=f'read the diff of the feature folders; then `{rerun} --approve --as "Name (PM)"`, or comment and close it '
                       f'and run `{rerun}` again', waiting="the PM's approval", ok=False)
        who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
        if not a.yes and input(f"Do the feature folders in {cr['url']} describe what {cp} delivered, and nothing more? "
                               f"[y/N] ").strip().lower() not in ('y', 'yes'):
            report(f'consolidate — {cp}: not approved; {cr["url"]} stays open.', ok=False)
        title = f"{cr['title']} (#{cr['number']}), approved by {who}"
        sha = _finish_bookkeeping(plat, cr, title, None, f'consolidate — {cp}', f'{rerun} --approve')
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        report(f"consolidate — {cp} is in its feature folders, approved by {who} and merged to {BASE} ({sha[:7]}, "
               f"{cr['url']}). The feature folders own its items from now on (L-063).",
               nxt='run `git pull`; then `sdlc/run retire` (fast-lane records it made history go; `sdlc/run auto` runs it '
                   'by itself)', waiting='your next command')
    if a.approve:
        report(f'nothing: no consolidation change request for {cp} is open.', nxt=f'`{rerun}` drafts one', ok=False)
    if cmeta.get('status') != 'approved':
        report(f"nothing: {cp} is {cmeta.get('status')}; only an approved Change proposal is consolidated.", ok=False)
    c = consolidation(ROOT, cp, cmeta)
    if not c['features']:
        report(f'nothing: {cp} names no `features` (Change proposal rule 12), so where its items go is not decided.',
               nxt=f'a new version of {cp} with `features`, approved by the PM; or, for a Change proposal approved before '
                   f'rule 12, the PM adds `features` in place (Change proposal rule 12; L-053)',
               ok=False)
    if not c['plans']:
        report(f'nothing: {cp} has no Plan yet, so nothing of it is delivered.', ok=False)
    if c['not_accepted']:
        report(f"nothing: {cp}'s work isn't accepted yet: the feature folders describe only what is delivered.",
               found=[f'not accepted: {m}' for m in c['not_accepted']], nxt='`sdlc/run accept MS-n` for each', ok=False)
    if not c['pending']:
        report(f"nothing: {cp} is already in every feature folder it names ({', '.join(c['features'])}).", ok=True)
    specs = feature_specs(ROOT)
    packet_text = _consolidate_packet(cp, cmeta, crel, c['features'], specs, c['plans'])
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{cp}-consolidate.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    with open(packet, 'w', encoding='utf-8') as f:
        f.write(packet_text)
    phash = hashlib.sha256(packet_text.encode()).hexdigest()
    if a.dry_run:
        report(f"dry run: the proposal agent would get {os.path.relpath(packet, ROOT)} and write "
               f"{', '.join(f'sdlc/features/{n}.md' for n in c['features'])}.", ok=True)
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])

    def drop(why, found=None, nxt=None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(f'consolidate — {cp}: {why}', found=found, nxt=nxt, ok=False)
    st = {'worktree': wt}
    role = f'proposal@{card_version("proposal")}'
    s = run_agent(st, cp, 'proposal', role, 'consolidate', packet=packet, packet_hash=phash, subject=cp,
                  step=f'consolidate — {cp}', rerun=rerun)
    result = (s or {}).get('result') or ''
    if re.search(r'^\s*status:\s*blocked', result, re.M):
        drop('the proposal agent is blocked: a question for the PM.', found=[result.strip()[-1500:]],
             nxt=f'answer it (a new version of {cp}, or its `features`, or a feature folder fixed by hand); then `{rerun}`')
    allowed_dirs = tuple(f'sdlc/features/{n}/' for n in c['features'])
    import feature_lib
    product_files = {'sdlc/features/product/theme.yaml', 'sdlc/features/product/openapi.yaml'} | \
        {f'sdlc/features/product/{n}' for n in feature_lib.product_data(ROOT, [cp])}
    tools = os.path.join(wt, 'sdlc', 'tools')
    for attempt in (1, 2):
        sh(['git', 'add', '-A', 'sdlc/features'], cwd=wt)
        changed = set(sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}'], cwd=wt).stdout.split()) | \
            {l[3:] for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines() if l.strip()}
        outside = sorted(f for f in changed if not f.startswith(allowed_dirs) and f not in product_files)
        if outside:
            drop('the agent changed files outside the feature folders its `features` names — not merged.',
                 found=outside[:10])
        fails = []
        present = [n for n in c['features'] if os.path.isfile(os.path.join(wt, 'sdlc', 'features', n, 'spec.md'))]
        fails += [f'sdlc/features/{n}/spec.md is missing' for n in c['features'] if n not in present]
        if present:   # the copied parts are built, not written (L-054)
            sh([sys.executable, os.path.join(tools, 'build_feature.py'),
                *[os.path.join(wt, 'sdlc', 'features', n) for n in present], '--product', '--consolidating', cp,
                '--root', wt], cwd=wt, check=False)   # its copies, compared with their sources once (L-063)
            p = sh([sys.executable, os.path.join(tools, 'check_feature.py'), '--consolidating', cp, '--root', wt], cwd=wt,
                   check=False)
            if p.returncode != 0:
                fails += [l for l in p.stdout.splitlines() if l.strip() and not l.startswith('warning')][:12]
        for n in present:
            fp = os.path.join(wt, 'sdlc', 'features', n, 'spec.md')
            if cp not in [str(x) for x in (front_matter(open(fp, encoding='utf-8').read()) or {})
                          .get('change_proposals') or []]:
                fails.append(f'{n}: `change_proposals` does not list {cp}')
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'consolidate — {cp}: the checks still fail; the work is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there, commit, and `sdlc/run ship --no-merge --force` it from there, or run '
                                    f'`{rerun}` again', ok=False)
        msg = write_tmp('The checks fail on your feature folders. Fix every failure below, run the checks again, commit, '
                        'and end with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, cp, 'proposal', role, 'consolidate-fix', resume=s['session_id'], message=msg, subject=cp,
                      step=f'consolidate — {cp} (checks)', rerun=rerun)
        os.unlink(msg)
    sh(['git', 'add', '-A', 'sdlc/features'], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'Consolidate {cp} into {", ".join(c["features"])}'], cwd=wt)
    if not sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.strip():
        drop('the agent wrote nothing.', found=[result.strip()[-800:]])
    ufiles, _ = _usage_entries(wt)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{cp}: usage of the consolidation run'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    title = f"Consolidate {cp} into {', '.join(c['features'])}"
    body = write_tmp(f"The proposal agent consolidated **{cp}** v{cmeta.get('version')} into the feature folders its "
                     f"`features` names, now that every milestone of {', '.join(c['plans'])} is accepted "
                     f"(`sdlc/run consolidate`; packet hash {phash[:12]}…).\n\nThe PM reviews the diff and approves with "
                     f"`{rerun} --approve`.\n\nAgent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    _reset_usage()
    passed, checks = _wait_pipeline(plat, cr['number'], f"{title} (#{cr['number']})")
    report(f"consolidate — {cp}: {cr['url']} is open" + ('' if passed else ', but its pipeline failed') + '.',
           found=[f'{r:8} {n}' for n, r, _ in checks] if not passed else None,
           nxt=(f'the PM reads the diff, then `{rerun} --approve --as "Name (PM)"`' if passed else
                f"`sdlc/run rerun {cr['number']}` for a runner problem; a failing check: fix it on {branch}"),
           waiting="the PM's approval" if passed else 'your decision', ok=False)


# ---------------------------------------------------------------- retire (what the feature folders own; L-063)
def cmd_retire(a):
    """Retire every Brief and fast-lane record that nothing needs any more (conventions: Retire; L-063), or the Briefs
    named: a Brief once it is consolidated, released and its feedback reports are written; a done fast-lane record once
    the feature folders own every item it affects. Automatic: no human gate (`sdlc/run auto` runs it too).

    Changes: on branch retire/<date> (its own worktree), retire.py writes the register entries, deletes the files and
    unlinks the Markdown links to them; check_feature.py and checklinks.py must pass. Opens "Retire …", waits for its
    pipeline and merges it. A pipeline that fails leaves the change request open."""
    import retire
    briefs = [b.upper() for b in a.briefs or []]
    rerun = 'sdlc/run retire' + ''.join(f' {b}' for b in briefs)
    plat = platform()
    open_cr = next((c for c in plat.list_change_requests() if str(c.get('branch', '')).startswith('retire/')), None)
    if open_cr:
        sha = _finish_bookkeeping(plat, open_cr, f"{open_cr['title']} (#{open_cr['number']})", None, 'retire', rerun)
        report(f"retire — {open_cr['title']}: merged to {BASE} ({sha[:7]}, {open_cr['url']}).", nxt='run `git pull`',
               waiting='your next command')
    folders, records, waiting = retire.plan(ROOT, briefs or None)
    found = [f'{b} waits: {w}' for b, why in waiting.items() for w in why] if briefs else \
        [f'{b} waits: {why[0]}' + (f' (+{len(why) - 1} more)' if len(why) > 1 else '') for b, why in waiting.items()]
    if not folders and not records:
        report('nothing to retire.', found=found or None, ok=not briefs)
    what = [os.path.relpath(f, ROOT) + '/' for f in folders] + [os.path.relpath(r, ROOT) for r in records]
    if a.dry_run:
        report(f"dry run: would retire {len(what)} folder(s) and record(s).", found=what + found, ok=True)
    branch = f"retire/{datetime.date.today().isoformat()}"
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    wf, wr, _ = retire.plan(wt, briefs or None)
    ids, changed = retire.apply(wt, wf, wr)
    tools = os.path.join(wt, 'sdlc', 'tools')
    fails = []
    if glob.glob(os.path.join(wt, 'sdlc', 'features', '*', 'spec.md')):
        p = sh([sys.executable, os.path.join(tools, 'check_feature.py'), '--root', wt], cwd=wt, check=False)
        fails += [l for l in p.stdout.splitlines() if l.strip() and not l.startswith('warning')] if p.returncode else []
    mds = [os.path.join(wt, f) for f in changed]
    if mds:
        p = sh([sys.executable, os.path.join(tools, 'checklinks.py'), *mds], cwd=wt, check=False)
        fails += p.stdout.splitlines()[-10:] if p.stdout.strip() != 'all links resolve' else []
    if fails:
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report('retire: the checks fail without the retired files — nothing changed.', found=fails[:12], ok=False)
    sh(['git', 'add', '-A', 'sdlc'], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'Retire {len(ids)} artifact(s): ' + ', '.join(what)[:200]], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    names = [b for b in (briefs or retire.all_briefs(ROOT)) if retire.brief_folder(ROOT, b) in folders]
    title = 'Retire ' + (', '.join(names) if names else '') + \
        (' and ' if names and wr else '') + (f'{len(wr)} fast-lane record(s)' if wr else '')
    body = write_tmp(f"The feature folders own what these artifacts described, and nothing reads them any more "
                     f"(`sdlc/run retire`; conventions: Retire; L-063): {len(ids)} artifact(s) deleted, their register "
                     f"entries written to `sdlc/features/register.yaml`, links to them unlinked in {len(changed)} file(s). "
                     f"Git keeps every version.\n\n" + '\n'.join(f'- `{w}`' for w in what) + '\n')
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, 'retire', rerun)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f"retire — {title}: merged to {BASE} ({sha[:7]}, {cr['url']}).", found=found or None,
           nxt='run `git pull`', waiting='your next command')


# ---------------------------------------------------------------- release (step 8, its own step; L-060)
HUMAN_ACCEPTS = ('accepted_by', 'exception', 'NFR check')   # build_release problems only a human can clear


def _who(a):
    return a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')


def _release_worktree(branch, start):
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, start])
    return wt


def _release_save(path, rel, why):
    with open(path, 'w', encoding='utf-8') as f:
        f.write(f"# {rel['id']}, a release record (conventions: Release; templates/release.yaml). {why}\n"
                + yaml.safe_dump(rel, sort_keys=False, allow_unicode=True, width=120))


def _release_packet(rid, rrel):
    return f"""# Write the rollout, rollback and release notes of {rid}

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/release.md`, the Release rules in `sdlc/conventions.md`.

The record is `{rrel}`. Its targets, milestones, briefs, contents and evidence are generated by
`sdlc/tools/build_release.py`: leave them as they are. Fill in what the card's Output lists, run
`python3 sdlc/tools/build_release.py --check {rid}`, commit the record alone in one commit titled
"{rid}: rollout, rollback and release notes", don't push, and end with the card's hand-over block.
"""


def cmd_release(a):
    """Step 8 (conventions: Release; L-060): a release is its own step, started when the PM decides, not the end of a
    Brief. One release ships the accepted milestones of any number of Plans and Briefs.

    `sdlc/run release`: what is accepted and not released yet, and the open release.
    `--version X.Y.Z [--targets …] [--milestones …]`: on branch release/<REL> (its own worktree) build_release.py
      writes the record's generated parts; the release agent writes rollout, rollback and release notes; the check
      runs with one fix round; opens "Release <REL> (<version>)" and waits for its pipeline.
    `REL-nnn --approve [--accept-issues]`: the PM and tech lead approve: nothing in Release rule 1 may be left
      (build_release.py --check), then status approved, approvals.release, merged.
    `REL-nnn --mark in_progress|released|rolled_back`: the person releasing records how the rollout went; merged."""
    import build_release as br
    rid = (a.release or '').upper()
    if not rid:
        if not a.version:
            lines = br.status_lines(ROOT)
            report('release — ' + ('the state of releases:' if lines else
                                   'nothing accepted is waiting for a release, and no release is open.'),
                   found=[l.strip() for l in lines[1:]],
                   nxt='`sdlc/run release --version X.Y.Z [--targets android,ios]` when you decide to ship' if lines else None,
                   ok=True)
        _release_draft(a, br, platform())
    plat = platform()
    if not re.fullmatch(r'REL-\d+', rid):
        report(f'nothing: {rid} is not a release record id (REL-nnn).', ok=False)
    if a.approve:
        _release_approve(a, br, plat, rid)
    if a.mark:
        _release_mark(a, br, plat, rid)
    report(f'nothing: say what to do with {rid}: --approve or --mark STATUS.', ok=False)


def _release_draft(a, br, plat):
    targets = [t.strip() for t in (a.targets or 'android,ios').split(',') if t.strip()]
    want = [m.strip() for m in a.milestones.split(',')] if a.milestones else None
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    commit = sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip()
    try:
        rel = br.build(ROOT, a.version, targets, want, commit=commit)
    except ValueError as e:
        report(f'nothing: no release — {e}.', ok=False)
    rid = rel['id']
    branch, rerun = f'release/{rid}', f'sdlc/run release {rid}'
    cr = plat.find_change_request(branch)
    if cr:
        report(f"release — {rid}: {cr['url']} is open for approval.", nxt=f'read it; then `{rerun} --approve`',
               waiting='the approval of the PM and the tech lead', ok=False)
    found = [f"ships {', '.join(rel['milestones'])}", f"briefs: {', '.join(rel['briefs']) or '—'}",
             f"targets: {', '.join(rel['targets'])}", f"{len(rel['contents']['tasks'])} task(s)"]
    if a.dry_run:
        report(f"dry run: would draft {rid} ({rel['version']}).", found=found, ok=True)
    wt = _release_worktree(branch, f'{REMOTE}/{BASE}')
    rrel = os.path.join('sdlc', 'releases', f'{rid}.yaml')
    os.makedirs(os.path.join(wt, 'sdlc', 'releases'), exist_ok=True)
    _release_save(os.path.join(wt, rrel), rel, 'Generated by `sdlc/run release`; rollout, rollback and notes by the release agent.')
    sh(['git', 'add', rrel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f"{rid} ({rel['version']}): generated parts"], cwd=wt)

    def drop(why, found=None, nxt=None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(f'release — {rid}: {why}', found=found, nxt=nxt, ok=False)
    text = _release_packet(rid, rrel)
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{rid}-release.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    with open(packet, 'w', encoding='utf-8') as f:
        f.write(text)
    st = {'worktree': wt}
    role = f'release@{card_version("release")}'
    s = run_agent(st, rid, 'release', role, 'release', packet=packet, packet_hash=hashlib.sha256(text.encode()).hexdigest(),
                  subject=rid, step=f'release — {rid}', rerun=f'sdlc/run release --version {a.version}')
    result = (s or {}).get('result') or ''
    if re.search(r'^\s*status:\s*blocked', result, re.M):
        drop('the release agent is blocked: a question for the PM or tech lead.', found=[result.strip()[-1500:]],
             nxt=f'answer it (a runbook, an account, a decision); then `sdlc/run release --version {a.version}` again')
    for attempt in (1, 2):
        sh(['git', 'add', '-A'], cwd=wt)
        changed = set(sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}'], cwd=wt).stdout.split())
        outside = sorted(f for f in changed if f != rrel)
        if outside:
            drop('the agent changed files other than the release record — not merged.', found=outside[:10])
        p = sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'build_release.py'), '--check', rid, '--root', wt],
               cwd=wt, check=False)
        fails = [l[2:] for l in p.stdout.splitlines() if l.startswith('- ') and not any(h in l for h in HUMAN_ACCEPTS)]
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'release — {rid}: the check still fails; the work is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there, commit, and `sdlc/run ship --no-merge --force` it from there, or run `sdlc/run release '
                                    f'--version {a.version}` again', ok=False)
        msg = write_tmp('The release check fails on your record. Fix every failure below, run the check again, commit, '
                        'and end with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, rid, 'release', role, 'release-fix', resume=s['session_id'], message=msg, subject=rid,
                      step=f'release — {rid} (check)', rerun=f'sdlc/run release --version {a.version}')
        os.unlink(msg)
    sh(['git', 'add', rrel], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'{rid}: rollout, rollback and release notes'], cwd=wt)
    ufiles, _ = _usage_entries(wt)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{rid}: usage of the release agent'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    p = sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'build_release.py'), '--check', rid, '--root', wt],
           cwd=wt, check=False)
    human = [l[2:] for l in p.stdout.splitlines() if l.startswith('- ')]
    title = f"Release {rid} ({rel['version']})"
    body = write_tmp(f"**{rid}** ({rel['version']}, {', '.join(rel['targets'])}) ships {', '.join(rel['milestones'])} "
                     f"({', '.join(rel['briefs']) or 'no Brief'}). The generated parts come from `build_release.py`; the "
                     f"release agent wrote the rollout, rollback and release notes (`sdlc/run release`).\n\n"
                     + ('**For the approvers to accept first:**\n' + ''.join(f'- {h}\n' for h in human) + '\n' if human else '')
                     + f"Nothing is deployed or submitted by this change request. The PM and the tech lead approve with "
                     f"`sdlc/run release {rid} --approve`; then the person releasing follows `rollout.steps`."
                     f"\n\nAgent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    _reset_usage()
    passed, checks = _wait_pipeline(plat, cr['number'], f"{title} (#{cr['number']})")
    report(f"release — {rid}: {cr['url']} is open" + ('' if passed else ', but its pipeline failed') + '.',
           found=(human if passed else [f'{r:8} {n}' for n, r, _ in checks]),
           nxt=(f'read it; then `sdlc/run release {rid} --approve --as "Name (role)"`'
                + (' (with --accept-issues for the open issues you ship on purpose)' if any('accepted_by' in h for h in human) else '')
                if passed else f"`sdlc/run rerun {cr['number']}`"),
           waiting='the approval of the PM and the tech lead', ok=False)


def _release_approve(a, br, plat, rid):
    branch, rerun = f'release/{rid}', f'sdlc/run release {rid}'
    cr = plat.find_change_request(branch)
    if not cr:
        report(f'nothing: no release change request for {rid} is open.', nxt='`sdlc/run release --version X.Y.Z` drafts one',
               ok=False)
    who = _who(a)
    sh(['git', 'fetch', '--quiet', REMOTE, branch])
    wt = _release_worktree(branch, f'{REMOTE}/{branch}')
    path = os.path.join(wt, 'sdlc', 'releases', f'{rid}.yaml')
    rel = yaml.safe_load(open(path, encoding='utf-8')) or {}
    if ((rel.get('approvals') or {}).get('release') or {}).get('by'):   # approved, merge failed earlier: resume
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", wt, f'release — {rid}', f'{rerun} --approve')
        report(f'release — {rid} is approved and merged ({sha[:7]}).', nxt=f"follow its rollout.steps; then `{rerun} --mark released`",
               waiting='the rollout')
    if a.accept_issues:
        for i in (rel.get('evidence') or {}).get('open_issues') or []:
            i['accepted_by'] = i.get('accepted_by') or who
    why = br.approval_problems(wt, rel)
    if why:
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        report(f"nothing: {rid} can't be approved yet (Release rule 1).", found=why,
               nxt=f'fix them on {branch} (an exception or acceptance by hand, or `--accept-issues`), then `{rerun} --approve`',
               ok=False)
    if not a.yes and input(f"Approve {rid} ({rel.get('version')}): ship {', '.join(rel.get('milestones') or [])} to "
                           f"{', '.join(rel.get('targets') or [])}? [y/N] ").strip().lower() not in ('y', 'yes'):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        report(f'release — {rid}: not approved; {cr["url"]} stays open.', ok=False)
    now = datetime.datetime.now(datetime.timezone.utc)
    rel['status'] = 'approved'
    rel['approvals'] = {'release': {'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ')}}
    _release_save(path, rel, f'Approved by {who} with `sdlc/run release --approve`.')
    sh(['git', 'add', path], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', f'{rid}: approved by {who}'], cwd=wt)
    sh(['git', 'push', '--quiet', REMOTE, branch], cwd=wt)
    cr = _await_head(plat, cr['number'], sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())
    sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']}), approved by {who}", wt, f'release — {rid}',
                              f'{rerun} --approve')
    report(f"release — {rid} ({rel.get('version')}) is approved by {who} and merged to {BASE} ({sha[:7]}).",
           nxt=f'follow its rollout.steps (nothing is deployed or submitted yet); then `{rerun} --mark released` '
               f'(or `--mark in_progress` while a staged rollout runs, `--mark rolled_back`)',
           waiting='the rollout')


MARKS = {'approved': ('in_progress', 'released', 'rolled_back'), 'in_progress': ('released', 'rolled_back'),
         'released': ('rolled_back',)}


def _release_mark(a, br, plat, rid):
    branch, rerun = f'release/{rid}-{a.mark}', f'sdlc/run release {rid} --mark {a.mark}'
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'release — {rid}', rerun)
        report(f"release — {rid} is {a.mark} ({sha[:7]}).", nxt='run `git pull`', waiting='your next command')
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    wt = _release_worktree(branch, f'{REMOTE}/{BASE}')
    path = os.path.join(wt, 'sdlc', 'releases', f'{rid}.yaml')

    def stop(why, nxt=None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(why, nxt=nxt, ok=False)
    if not os.path.isfile(path):
        stop(f'nothing: {rid} is not on {BASE}.', nxt='`sdlc/run release --version X.Y.Z` drafts a release')
    rel = yaml.safe_load(open(path, encoding='utf-8')) or {}
    st = rel.get('status')
    if a.mark not in MARKS.get(st, ()):
        stop(f"nothing: {rid} is {st}; it can't become {a.mark}" +
             (f" (from {st}: {', '.join(MARKS[st])})" if st in MARKS else ' (approve it first)' if st == 'planned' else '') + '.')
    who = _who(a)
    now = datetime.datetime.now(datetime.timezone.utc)
    rel['status'] = a.mark
    if a.smoke:
        rel.setdefault('rollout', {})['smoke_test'] = {'status': 'pass', 'run': a.smoke}
    rel['history'] = (rel.get('history') or []) + [{'status': a.mark, 'by': who, 'at': now.strftime('%Y-%m-%dT%H:%M:%SZ'),
                                                    'notes': a.notes or ''}]
    _release_save(path, rel, f'{a.mark} as recorded by {who} with `sdlc/run release --mark`.')
    sh(['git', 'add', path], cwd=wt)
    title = f"{rid} ({rel.get('version')}): {a.mark.replace('_', ' ')}"
    sh(['git', 'commit', '--quiet', '-m', title], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp(f"**{who}** records that {rid} ({rel.get('version')}) is **{a.mark}** ({now:%Y-%m-%d})."
                     + (f"\n\n{a.notes}" if a.notes else '') + '\n\nOpened by `sdlc/run release --mark`.\n')
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'release — {rid}', rerun)
    nxt = ('the milestones it shipped are free for the next release (`sdlc/run release`)' if a.mark == 'rolled_back'
           else f'`{rid}` waits for `--mark released` or `--mark rolled_back`' if a.mark == 'in_progress'
           else 'feedback on each Brief it shipped is due 2 and 6 weeks from today: `sdlc/run status` lists the reports (conventions: Feedback)')
    report(f"release — {rid} is {a.mark}, recorded by {who} and merged ({sha[:7]}).", nxt=nxt, waiting='your next command')
