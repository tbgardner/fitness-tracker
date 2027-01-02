"""sdlc/run's parallel Briefs (sdlc/tools/run.py; orchestrator card: Parallel Briefs; L-095): several Briefs built at the same
time, each on its own branch `epic/BRF-nnn` and in its own folder, while the protected branch holds only finished ones.
`parallel start` makes the branch and the folder, `parallel sync` brings the protected branch in (a hands-off `auto` runs it when
it is due), `parallel land` merges the finished Brief. note_clashes warns early about files that will conflict."""
import glob, hashlib, os, re, shlex, shutil, yaml
from run_core import (BASE, BRIEF, BRIEF_FILE, CFG, HALT, LANDED, MAIN, PARALLEL, REMOTE, ROOT, _auto_save, _auto_state,
    _await_head, _wait_pipeline, brief_branch, card_version, conflicted, failure_logs, flc_block, main_news, pend_digest, platform, progress,
    report, run_agent, runner_only, sh, write_tmp)
from sdlc_lib import PACES

LAND = 'sdlc/run parallel land'
FIXES = 2     # how often an agent may repair what bringing the protected branch in broke


def brief_folder(brief):
    """The folder of a parallel Brief, next to the main one."""
    return f'{ROOT}-{brief.lower()}'


def to_paste(brief):
    """What starts a parallel Brief's run from anywhere, as one line of its own to copy."""
    return f'paste this line:\n\ncd {shlex.quote(brief_folder(brief))} && sdlc/run auto {brief}\n'


def _has(ref):
    return sh(['git', 'rev-parse', '--verify', '--quiet', f'{ref}^{{commit}}'], check=False).returncode == 0


def _fetch(branch):
    """Whether `branch` exists on the remote; its remote-tracking branch is up to date then."""
    return sh(['git', 'fetch', '--quiet', REMOTE, f'+refs/heads/{branch}:refs/remotes/{REMOTE}/{branch}'], check=False).returncode == 0


def _landing_title(brief):
    return re.compile(rf'^Land {brief}\b')


def landed_commit(brief):
    """The merge that brought the Brief to the protected branch, or None."""
    log = sh(['git', 'log', '--first-parent', f'{REMOTE}/{MAIN}', '--format=%H %s']).stdout.splitlines()
    return next((l.split(' ', 1)[0] for l in log if _landing_title(brief).match(l.split(' ', 1)[-1])), None)


# ---------------------------------------------------------------- start
def _on_main(path):
    p = sh(['git', 'show', f'{REMOTE}/{MAIN}:{path}'], check=False)
    return p.stdout if p.returncode == 0 else None


def _not_ready(brief):
    """What keeps the Brief from starting, read from the protected branch: its own branch is made from that."""
    cfg = yaml.safe_load(_on_main('sdlc/run.yaml') or '') or {}
    entry = (cfg.get('parallel_briefs') or {}).get(brief)
    if entry is None:
        return [f'{brief} is not in parallel_briefs of sdlc/run.yaml on {MAIN}: add `{brief}: {{ flc: 100-149 }}` there (a block of '
                f'fast-lane numbers that nobody else uses) and merge it']
    out = []
    if sh(['git', 'merge-tree', '--write-tree', 'HEAD', 'HEAD'], check=False).returncode != 0:
        out.append('this git is too old: parallel Briefs need version 2.38 or newer')
    if str((cfg.get('autonomy') or {}).get('mode')) != 'hands_off':
        out.append(f'autonomy.mode in sdlc/run.yaml on {MAIN} is not hands_off: parallel Briefs run in that mode only')
    mine = flc_block(brief)
    if not mine:
        out.append(f'{brief} has no block of fast-lane numbers (parallel_briefs → {brief} → flc: 100-149)')
    for other in PARALLEL:
        theirs = flc_block(other)
        if other != brief and mine and theirs and set(mine) & set(theirs):
            out.append(f'the fast-lane numbers of {brief} and {other} overlap: give each its own block')
    names = sh(['git', 'ls-tree', '-r', '--name-only', f'{REMOTE}/{MAIN}', 'sdlc']).stdout.splitlines()
    if mine and not _has(f'{REMOTE}/{brief_branch(brief)}'):
        used = sorted({m.group(0) for n in names if (m := re.search(r'\bFLC-(\d+)', n)) and int(m.group(1)) in mine})
        if used:
            out.append(f"{', '.join(used)} on {MAIN} lie in the block of {brief}: choose numbers that nobody has used")
    path = next((n for n in names if re.fullmatch(rf'sdlc/artifacts/[^/]+/{brief}\.md', n)), None)
    front = re.match(r'---\n(.*?)\n---\n', _on_main(path) or '', re.S) if path else None
    status = (yaml.safe_load(front.group(1)) or {}).get('status') if front else None
    if status != 'approved':
        out.append(f"{brief} is {status or 'not there'} on {MAIN}: a Brief is approved before it gets a branch")
    elif (yaml.safe_load(front.group(1)) or {}).get('pace') not in PACES:
        out.append(f'how {brief} is built is not chosen: `sdlc/run pace {brief} fast` or `standard` (Brief rule 9)')
    return out


def _start(brief):
    if BRIEF:
        report(f'nothing: this is the folder of {BRIEF}; a parallel Brief is started from the main one.', ok=False)
    if not re.fullmatch(r'BRF-\d{3}', brief or ''):
        report('nothing: say which Brief: `sdlc/run parallel start BRF-nnn`.', ok=False)
    sh(['git', 'fetch', '--quiet', '--prune', REMOTE])
    if landed_commit(brief):
        report(f'nothing: {brief} is on {MAIN} already.', ok=False)
    why = _not_ready(brief)
    if why:
        report(f'nothing: {brief} can\'t start beside the others yet.', found=why, nxt=f'`sdlc/run parallel start {brief}` again', ok=False,
               plan=False)
    branch, folder = brief_branch(brief), brief_folder(brief)
    url = sh(['git', 'remote', 'get-url', REMOTE]).stdout.strip()
    if os.path.isdir(folder) and os.listdir(folder):
        there = sh(['git', 'remote', 'get-url', REMOTE], cwd=folder, check=False).stdout.strip()
        at = sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD'], cwd=folder, check=False).stdout.strip()
        top = sh(['git', 'rev-parse', '--show-toplevel'], cwd=folder, check=False).stdout.strip()
        if there != url or at != branch or os.path.realpath(top or '/') != os.path.realpath(folder):
            report(f'nothing: {folder} exists and is something else.', nxt='move it away, then run this again', ok=False)
        found = ['the folder was there already']
    else:
        if not _has(f'{REMOTE}/{branch}'):
            sh(['git', 'push', '--quiet', REMOTE, f'{REMOTE}/{MAIN}:refs/heads/{branch}'])
        progress(f'Cloning into {folder} …')
        sh(['git', 'clone', '--quiet', '--origin', REMOTE, '--branch', branch, url, folder])
        found = []
    for key in ('user.name', 'user.email'):
        mine = sh(['git', 'config', '--local', '--get', key], check=False).stdout.strip()
        if mine:
            sh(['git', 'config', key, mine], cwd=folder)
    for rel in CFG.get('parallel_copy') or []:
        src, dst = os.path.realpath(os.path.join(ROOT, rel)), os.path.join(folder, rel)
        if not src.startswith(os.path.realpath(ROOT) + os.sep) or not os.path.isfile(src):
            found.append(f'{rel} (parallel_copy) is no file in this folder: not copied')
        elif not os.path.exists(dst):
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(src, dst)
            found.append(f'copied {rel}')
    mark = os.path.join(folder, os.path.relpath(BRIEF_FILE, ROOT))
    if not os.path.exists(mark):   # it may say that the Brief has landed
        os.makedirs(os.path.dirname(mark), exist_ok=True)
        with open(mark, 'w', encoding='utf-8') as f:
            f.write(brief + '\n')
    report(f'{brief} has its own branch {branch} and folder {folder}.', found=found,
           nxt=f'every command for {brief} runs there; to start its run, {to_paste(brief)}', plan=False)


# ---------------------------------------------------------------- clashes: files that both sides changed and git can't merge
def _clash(ours, theirs):
    """The files in which merging the two commits would conflict, records under sdlc/ aside; [] also when git can't tell."""
    p = sh(['git', 'merge-tree', '--write-tree', '--name-only', '--no-messages', ours, theirs], check=False)
    return sorted({f for f in p.stdout.splitlines()[1:] if f and not f.startswith('sdlc/')}) if p.returncode == 1 else []


def _beside(brief):
    """{other parallel Brief: its branch on the remote} of those being built now."""
    return {b: f'{REMOTE}/{brief_branch(b)}' for b in PARALLEL if b != brief and _fetch(brief_branch(b))}


def clashes(brief):
    """{the protected branch or another parallel Brief: the files that would conflict with it now}."""
    mine = f'{REMOTE}/{brief_branch(brief)}'
    refs = {MAIN: f'{REMOTE}/{MAIN}', **_beside(brief)}
    return {name: files for name, ref in refs.items() if (files := _clash(mine, ref))}


def note_clashes():
    """After a merge into a parallel Brief's branch: say which files would now conflict with the protected branch or with another
    Brief, once each, here and in the digest. A warning, so it never stops the step it follows."""
    if not BRIEF or LANDED:
        return
    try:
        sh(['git', 'fetch', '--quiet', REMOTE, MAIN, BASE])
        now, st = clashes(BRIEF), _auto_state(BRIEF)
        before, st['clashes'] = st.get('clashes') or {}, now
        _auto_save(BRIEF, st)
        for name, files in now.items():
            new = [f for f in files if f not in (before.get(name) or [])]
            if new:
                said = f"{BRIEF} and {name} now change the same lines in {', '.join(new)}"
                progress(f'Clash: {said}; whichever is merged second has to resolve that.')
                pend_digest(BRIEF, [{'kind': 'clash', 'subject': BRIEF, 'text': said, 'status': 'noted'}])
    except Exception as e:
        progress(f'(clashes with the other branches not checked: {e})')


# ---------------------------------------------------------------- sync: the protected branch into the Brief's
def _open_conflicts(wt):
    return sh(['git', 'diff', '--name-only', '--diff-filter=U'], cwd=wt).stdout.split('\n')[:-1]


def _in_head(wt, ref):
    return sh(['git', 'merge-base', '--is-ancestor', ref, 'HEAD'], cwd=wt, check=False).returncode == 0


def _merge_in(wt, ref):
    """Merge `ref` into the worktree's branch; returns the files in conflict (the merge is then still open)."""
    if _in_head(wt, ref):
        return []
    p = sh(['git', 'merge', '--no-ff', '--no-edit', '-m', f'Merge {ref} into {BASE}', ref], cwd=wt, check=False)
    files = _open_conflicts(wt) if p.returncode != 0 else []
    if p.returncode != 0 and not files:
        raise RuntimeError(f'git could not merge {ref}: ' + (p.stderr or p.stdout).strip()[-400:])
    return files


def _unfinished(wt, refs, files):
    """What the agent left undone: open conflicts, markers in `files`, uncommitted files, a merge that is gone."""
    out = [f'{f} is still in conflict' for f in _open_conflicts(wt)]
    for f in files:
        p = os.path.join(wt, f)
        if os.path.isfile(p) and re.search(r'^(<{7} |>{7} )', open(p, encoding='utf-8', errors='replace').read(), re.M):
            out.append(f'{f} still has conflict markers')
    left = sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines()
    if left and not out:
        out.append(f"not committed: {', '.join(l[3:] for l in left[:10])}")
    return out + [f'{r} is not part of the branch any more: merge it, never rebase or squash' for r in refs if not out and not _in_head(wt, r)]


def _by_hand(wt, main_sha):
    """The files in which the branch isn't what git alone makes of the two sides: a conflict resolved, or a repair after it."""
    tree = sh(['git', 'merge-tree', '--write-tree', '--no-messages', f'{REMOTE}/{BASE}', main_sha], cwd=wt, check=False).stdout.split('\n')[0]
    return sorted(sh(['git', 'diff', '--name-only', tree, 'HEAD'], cwd=wt).stdout.splitlines())


def _packet(role, wt, what):
    shared, card = (open(os.path.join(wt, 'sdlc', 'agents', f), encoding='utf-8').read().rstrip() for f in ('_shared.md', f'{role}.md'))
    return f"""# Context packet — {MAIN} into {BASE}

## Instructions

{shared}

---

{card}

## This run

This is no task of a Plan. {BRIEF} is built on `{BASE}` while other work reached `{MAIN}`; you are in a worktree of the branch that brings
`{REMOTE}/{MAIN}` into `{BASE}`. Where your role card speaks of a task, its scope or its report, the text below counts instead.

- what {BRIEF} wants: its artifacts, `grep -rl {BRIEF} sdlc/artifacts/` finds the folder
- what came from {MAIN}: `git log --first-parent {REMOTE}/{BASE}..{REMOTE}/{MAIN}`; the Briefs and fast-lane records it names are under `sdlc/`
- which component owns which path: `sdlc/scope.yaml`; the constitution: `sdlc/constitution.md`

{what}
"""


def _agent(wt, role, phase, what, out_name):
    text = _packet(role, wt, what)
    path = write_tmp(text)
    try:
        s = run_agent({'worktree': wt}, f'sync-{BRIEF}', phase, f'{role}@{card_version(role)}', out_name, packet=path,
                      packet_hash=hashlib.sha256(text.encode('utf-8')).hexdigest(), subject=BRIEF, step=f'sync — {BRIEF}',
                      rerun=f'sdlc/run parallel sync {BRIEF}')
    finally:
        os.unlink(path)
    return (s or {}).get('result') or ''


KEEP = ('Both sides must keep working: what the other side built stays, and so does what this Brief built. Never take one side of a file as '
        'a whole unless the other changed nothing that matters, and never weaken or delete a test. In `sdlc/features/`, keep the lines of '
        'both sides and write none of your own. Commit your work; don\'t rebase, don\'t '
        'push.')


def _repair(wt, refs, files, what):
    """The coding agent resolves conflicts or fixes the merged code, with one more try when it leaves something undone. Returns
    what is still undone."""
    left = []
    for n in range(2):
        _agent(wt, 'coder', 'implementation', what + (('\n\nYour last try left this undone:\n' + '\n'.join(f'- {x}' for x in left)) if left else ''), 'sync')
        if os.path.isfile(sh(['git', 'rev-parse', '--path-format=absolute', '--git-path', 'MERGE_HEAD'], cwd=wt).stdout.strip()) \
                and not _open_conflicts(wt):
            sh(['git', 'commit', '--quiet', '--no-edit'], cwd=wt, check=False)   # resolved and added, only not concluded
        left = _unfinished(wt, refs, files)
        if not left:
            return []
    return left


def _findings(text):
    """(whether the review can be read, its findings) from its `verdict:` line and the bullets below it."""
    said = re.findall(r'^\s*[*`]*verdict:[*`\s]*(ok|problems)\b', text, re.M | re.I)
    if not said:
        return False, []
    if said[-1].lower() == 'ok':
        return True, []
    tail = re.split(r'verdict:', text, flags=re.I)[-1]
    return True, [m.strip() for m in re.findall(r'^\s*[-*]\s+(.+)$', tail, re.M)] or ['the reviewer sees problems but names none']


def _review(wt, files):
    """A fresh reviewer looks at what an agent did in the merge. Returns its findings; [] when the merge is right."""
    head = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip()
    ask = f"""An agent merged `{REMOTE}/{MAIN}` into `{BASE}` and had to change code by hand, because git could not merge it or because the pipeline failed
afterwards. The pipeline passes now. Check that nothing was lost: for every file below, compare the result with both sides
(`git diff {REMOTE}/{BASE} HEAD -- <file>`, `git diff {REMOTE}/{MAIN} HEAD -- <file>`; `git log --first-parent {REMOTE}/{BASE}..HEAD` shows what was done).

{chr(10).join(f'- `{f}`' for f in files)}

A finding is something that one side built and that is gone, broken or doubled, or a test that checks less than before. Style is none.
You only read: write no review record and change no file. End with exactly this block, no other text after it:

verdict: ok        (or: problems)
- <file>: <what is lost or broken>        (one line per finding, only with `problems`)"""
    for _ in range(2):
        text = _agent(wt, 'reviewer', 'review', ask, 'sync-review')
        sh(['git', 'reset', '--quiet', '--hard', head], cwd=wt)
        sh(['git', 'clean', '-fdq'], cwd=wt)
        read, found = _findings(text)
        if read:
            return found
    return ['the review of the merge could not be read twice']


def _stop(cr, why, found, wt=None):
    """The run can't go on without the protected branch, so all of it stops. A change request stays open: the next sync resumes it."""
    if wt and not cr:   # nothing pushed: what the agent did is only here
        found = found + [f'the merge as it is: {os.path.relpath(wt, ROOT)}']
    report(f'sync — {BRIEF}: {why}', found=found + ([cr['url']] if cr else []),
           nxt=(f"finish it on the branch `{cr['branch']}` and push; then `sdlc/run auto {BRIEF}`: it resumes and merges" if cr else
                f'`git merge {REMOTE}/{MAIN}` on a branch from {BASE}, or run `sdlc/run auto {BRIEF}` again for a new try'),
           waiting='you', code=HALT)


def _sync(brief):
    if not BRIEF or LANDED or brief not in (None, BRIEF):
        report('nothing: only the folder of a parallel Brief that has not landed takes the protected branch in.', ok=False)
    if not main_news():
        report(f'sync — {BRIEF}: {BASE} holds all of {MAIN} already.')
    plat, branch, title = platform(), f'sync/{BRIEF}', f'Bring {MAIN} into {BASE}'
    refs = [f'{REMOTE}/{BASE}', f'{REMOTE}/{MAIN}']
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', f'sync-{BRIEF}')
    cr = plat.find_change_request(branch)
    if cr and not _fetch(branch):
        cr = None
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'prune'], check=False)
    sh(['git', 'worktree', 'add', '--quiet', '-B', branch, wt, f'{REMOTE}/{branch}' if cr else refs[0]])
    main_sha = sh(['git', 'rev-parse', refs[1]]).stdout.strip()
    for ref in refs:
        try:
            files = _merge_in(wt, ref)
        except RuntimeError as e:
            _stop(cr, str(e), [], wt)
        if files:
            progress(f"{ref} conflicts with {BRIEF} in {', '.join(files)}; an agent resolves it.")
            left = _repair(wt, [r for r in refs if r == ref or _in_head(wt, r)], files,
                           f'`git merge {ref}` is under way in this worktree and stopped at conflicts in:\n\n' + '\n'.join(f'- `{f}`' for f in files) +
                           f'\n\nResolve every one, run the checks of the parts you touched, `git add` them and conclude the merge with `git commit`. {KEEP}')
            if left:
                _stop(cr, f'the conflicts with {ref} are not resolved after two tries.', left, wt)
    fixes, rerun = 0, False
    while True:
        sh(['git', 'push', '--quiet', *([] if cr else ['--force']), '-u', REMOTE, branch], cwd=wt)
        by_hand = _by_hand(wt, main_sha)
        if not cr:
            body = write_tmp(f'`{MAIN}` moved on while {BRIEF} is built; this brings it into `{BASE}` with a merge commit.\n\n' +
                             (f"An agent resolved conflicts in: {', '.join(by_hand)}.\n\n" if by_hand else '') +
                             'Opened by `sdlc/run parallel sync`.\n')
            cr = plat.open_change_request(branch, BASE, title, body)
            os.unlink(body)
        cr = {**cr, **_await_head(plat, cr['number'], sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip())}
        progress(f"sync — {BRIEF}: {cr['url']} — waiting for the pipeline…")
        passed, checks = _wait_pipeline(plat, cr['number'], BRIEF)
        bad = [f'{n}: {r}' for n, r, _ in checks if r not in ('success', 'skipped', 'neutral')]
        if passed:
            bad = _review(wt, by_hand) if by_hand else []
            if not bad:
                break
            what = 'A reviewer compared the merge with both sides and found:\n\n' + '\n'.join(f'- {x}' for x in bad)
        elif conflicted(checks):
            _stop(cr, f'{BASE} moved while its pipeline waited.', [f'`sdlc/run parallel sync {BRIEF}` takes that in'])
        elif runner_only(checks) and not rerun:
            rerun = True
            progress('Only runner problems; the failed jobs run again once.')
            plat.rerun_failed_jobs(cr['number'])
            continue
        else:
            what = f"`{MAIN}` and `{BASE}` are merged, but the pipeline fails:\n\n{failure_logs(plat, cr['number'])[-20000:]}"
        if fixes == FIXES:
            _stop(cr, f'{MAIN} is merged in, but it still fails after {FIXES} fixes.', bad)
        fixes += 1
        left = _repair(wt, refs[:1] + [main_sha], [], f'{what}\n\nFind the cause, fix it and run the checks of the parts you touched. {KEEP}')
        if left:
            _stop(cr, 'an agent could not repair the merge.', left)
    sha = plat.merge_change_request(cr['number'], f"{title} (#{cr['number']})", cr['sha'], method='merge')
    sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'branch', '-D', branch], check=False)
    sh(['git', 'fetch', '--quiet', REMOTE, MAIN, BASE])
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    if by_hand:
        pend_digest(BRIEF, [{'kind': 'sync', 'subject': BRIEF, 'link': cr['url'], 'risk': 'merge conflict',
                             'text': f"{MAIN} was brought into {BASE}; git could not do it alone, so an agent changed "
                                     f"{', '.join(by_hand)}; a reviewer found nothing lost"}])
    note_clashes()
    report(f'sync — {BRIEF}: {MAIN} is in {BASE} ({sha[:7]}, {cr["url"]}).',
           found=[f"by an agent: {', '.join(by_hand)}"] if by_hand else [], nxt=f'`sdlc/run auto {BRIEF}`')


# ---------------------------------------------------------------- land: the finished Brief into the protected branch
def _landed():
    """This folder works on the protected branch from now on: the demo, the production deployment and the sign-off follow there."""
    sh(['git', 'fetch', '--quiet', REMOTE, MAIN])
    own = sh(['git', 'rev-list', f'{REMOTE}/{MAIN}..{MAIN}'], check=False).stdout.strip() if _has(MAIN) else ''
    if own:
        report(f'{BRIEF} is on {MAIN}, but this folder\'s own {MAIN} has commits that are nowhere else.',
               nxt=f'push or delete them, then `{LAND}` again', ok=False)
    sh(['git', 'checkout', '--quiet', '-B', MAIN, f'{REMOTE}/{MAIN}'])
    with open(BRIEF_FILE, 'w', encoding='utf-8') as f:
        f.write(f'{BRIEF} landed\n')
    report(f'{BRIEF} is on {MAIN}; this folder works on {MAIN} now.',
           found=['the other parallel Briefs take it in by themselves at their next step'] if len(PARALLEL) > 1 else [],
           nxt=f'`sdlc/run auto {BRIEF}` here: the demo, the production deployment and the sign-off; after that this folder can go, and '
               f'{BRIEF} out of parallel_briefs in sdlc/run.yaml')


def _land(brief, by_agent=False):
    from run_auto import _auto_next   # what is left to do is `auto`'s knowledge, and it comes after this module
    if not BRIEF or brief not in (None, BRIEF):
        report('nothing: a parallel Brief lands from its own folder.', ok=False)
    if LANDED:
        report(f'nothing: {BRIEF} is on {MAIN} already.', nxt=f'`sdlc/run auto {BRIEF}`')
    sh(['git', 'fetch', '--quiet', REMOTE, MAIN])
    if landed_commit(BRIEF):   # merged by hand, or this command was interrupted
        _landed()
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() != BASE:
        report(f'nothing: `{LAND}` runs from {BASE}.', nxt=f'`git checkout {BASE}`', ok=False)
    sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE])
    nx = _auto_next(BRIEF)
    alone = nx[0] == 'run' and nx[2][:2] == ['parallel', 'land']   # autonomy.auto_release: nobody is asked
    if not alone and (nx[0] != 'stop' or LAND not in str(nx[3])):
        report(f'nothing: {BRIEF} is not ready to land. Next: {nx[1]}', found=nx[2] if nx[0] == 'stop' else [],
               nxt=(nx[3] if nx[0] == 'stop' else None) or f'`sdlc/run auto {BRIEF}`', ok=False)
    found = [] if alone else nx[2]
    for line in found:
        print(f'  {line}')
    if not (alone and by_agent) and input(f'\nMerge {BRIEF} into {MAIN}? [y/N] ').strip().lower() != 'y':
        report(f'nothing: {BRIEF} stays on {BASE}.', ok=False)
    path = next(iter(glob.glob(os.path.join(ROOT, 'sdlc', 'artifacts', '*', f'{BRIEF}.md'))), None)
    front = re.match(r'---\n(.*?)\n---\n', open(path, encoding='utf-8').read(), re.S) if path else None
    name = (yaml.safe_load(front.group(1)) or {}).get('title') if front else None
    title, plat = f'Land {BRIEF}: {name or "finished"}', platform()
    cr = plat.find_change_request(BASE)
    if not cr:
        body = write_tmp(f'{BRIEF} is finished: every task is merged into `{BASE}`, and it holds all of `{MAIN}`.\n\n' +
                         '\n'.join(f'- {l}' for l in found or ['every case passes on dev']) + f'\n\n**Merge it with a merge commit, never squashed**: `sdlc/run` reads the finished '
                         f'tasks from the commit titles.\n\nOpened by `{LAND}`.\n')
        cr = plat.open_change_request(BASE, MAIN, title, body)
        os.unlink(body)
    cr = {**cr, **_await_head(plat, cr['number'], sh(['git', 'rev-parse', f'{REMOTE}/{BASE}']).stdout.strip())}
    progress(f"land — {BRIEF}: {cr['url']} — waiting for the pipeline…")
    passed, checks = _wait_pipeline(plat, cr['number'], BRIEF)
    again = f'`{LAND}` again: it goes on from here'
    if not passed and not conflicted(checks):
        report(f"{BRIEF} is not merged: the pipeline of {cr['url']} failed.", found=[f'{n}: {r}' for n, r, _ in checks if r not in ('success', 'skipped', 'neutral')],
               nxt=f"`sdlc/run rerun {cr['number']}` for a runner problem, else a fast-lane change on {BASE}; then {again}", ok=False)
    if main_news():
        report(f'{BRIEF} is not merged: {MAIN} moved on in the meantime.', nxt=f'`sdlc/run auto {BRIEF}`: it brings that in and tests it; then {again}', ok=by_agent)
    try:
        plat.merge_change_request(cr['number'], f"{title} (#{cr['number']})", cr['sha'], method='merge')
    except RuntimeError as e:
        report(f"{BRIEF} is not merged: the platform refused the merge commit of {cr['url']}.", found=[str(e)[-400:]],
               nxt=f'if a rule on {MAIN} asks for a linear history or allows only squash merges, switch that off; then {again}', ok=False)
    _landed()


# ---------------------------------------------------------------- the overview
def _overview():
    if not PARALLEL:
        report('No Brief runs in parallel (sdlc/run.yaml → parallel_briefs).')
    sh(['git', 'fetch', '--quiet', '--prune', REMOTE])
    found = []
    for b in PARALLEL:
        ref = f'{REMOTE}/{brief_branch(b)}'
        if landed_commit(b):
            found.append(f'{b}: on {MAIN}')
        elif not _has(ref):
            found.append(f'{b}: not started (`sdlc/run parallel start {b}`)')
        else:
            n = lambda span: len(sh(['git', 'rev-list', '--first-parent', span]).stdout.split())
            found.append(f'{b}: on {brief_branch(b)}, {n(f"{REMOTE}/{MAIN}..{ref}")} merge(s) ahead of {MAIN}, {n(f"{ref}..{REMOTE}/{MAIN}")} behind')
            found += [f"{b} and {name} would conflict in {', '.join(files)}" for name, files in clashes(b).items()]
    report(f'Parallel Briefs{f"; this is the folder of {BRIEF}" if BRIEF else ""}:', found=found)


def cmd_parallel(a):
    """Several Briefs at once: `start` gives one its branch and folder, `sync` takes the protected branch in, `land` merges the
    finished one; without a word, an overview.

    Stops: always. `sync` ends with exit code 5, which stops the whole run, when the merge can't be made to work."""
    {'start': _start, 'sync': _sync, 'land': lambda b: _land(b, getattr(a, 'by_agent', False)), None: lambda _: _overview()}[a.what](a.brief)
