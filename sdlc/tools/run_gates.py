"""sdlc/run's artifact gates (sdlc/tools/run.py): `approve` (the human gate, or the AI gate with --agent), `answer` (a
human's answers to a draft artifact's open questions) and `draft` (steps 2–4: the step's agent drafts the Brief's next
artifact)."""
import datetime, glob, hashlib, os, re, subprocess, sys, tempfile, yaml
from sdlc_lib import brief_of
from run_core import (AI_GATE_TYPES, AUTO, BASE, BRIEF, CFG, GATE_DIR, GATE_FOR, GATE_ROLE, LANDED, PARALLEL, PLAN_PATH, REMOTE, ROOT,
    _auto_save, _auto_state, _digest_add, _finish_bookkeeping, _reset_usage, _usage_entries, ai_gate_allowed,
    autonomy_for, brief_branch, card_version, hands_off_for, platform, report, run_agent, sh, write_tmp)


# ---------------------------------------------------------------- approve (human gate for artifacts)
ART_DIR = os.path.dirname(PLAN_PATH)


def _artifact_file(aid, root=None):
    """The artifact's file in `root` (default: this checkout): the Plan's folder first, then any feature folder under
    sdlc/artifacts/ (a Brief of another feature, e.g. sdlc/artifacts/visual-refresh/BRF-003.md), then sdlc/archive/ (framework
    0.4–0.6, until its Briefs retire; L-063);
    `CON` is the product constitution, sdlc/constitution.md (L-022)."""
    root = root or ROOT
    if aid == 'CON':
        p = os.path.join(root, 'sdlc', 'constitution.md')
        return p if os.path.isfile(p) else None
    for ext in ('.md', '.yaml'):
        p = os.path.join(root, os.path.relpath(ART_DIR, ROOT), aid + ext)
        if os.path.isfile(p):
            return p
    for base in ('artifacts', 'archive'):   # an archived Brief's artifact, e.g. one a fast-lane record changes (L-059)
        hits = sorted(p for ext in ('.md', '.yaml')
                      for p in glob.glob(os.path.join(root, 'sdlc', base, '**', aid + ext), recursive=True))
        if hits:
            return hits[0] if len(hits) == 1 else None
    return None


def _artifact_meta(path):
    text = open(path, encoding='utf-8').read()
    if path.endswith('.md'):
        m = re.match(r'---\n(.*?)\n---\n', text, re.S)
        return (yaml.safe_load(m.group(1)) if m else {}), text
    return yaml.safe_load(text), text


def _open_questions(meta, text, path):
    if path.endswith('.yaml'):
        return [q.get('id') for q in meta.get('open_questions') or [] if str(q.get('status', '')).strip() == 'open']
    return re.findall(r'^\|\s*<a id="(q-\d+)"></a>Q-\d+\s*\|.*\|\s*open\s*\|', text, re.M)


def _agent_answers(meta, text, path):
    """[(question id, question, answer)] of the questions the drafting agent answered itself in the autonomous run mode
    ("Decided by the agent (to confirm): …", step_context.py), from an artifact's Open questions."""
    if path.endswith('.yaml'):
        rows = [(q.get('id'), q.get('question'), q.get('answer')) for q in meta.get('open_questions') or []]
    else:
        rows = []
        for line in re.findall(r'^\|\s*<a id="q-\d+"></a>Q-\d+\s*\|.*\|\s*$', text, re.M):
            cells = [c.strip().replace('\\|', '|') for c in re.split(r'(?<!\\)\|', line)[1:-1]]
            rows.append((re.sub(r'<[^>]*>', '', cells[0]), cells[1], cells[-1]))
    plain = lambda x: re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', re.sub(r'\s+', ' ', str(x or ''))).strip()   # no relative links
    return [(str(q).strip(), plain(question), plain(answer)) for q, question, answer in rows
            if re.match(r'\W*decided by the agent\b', str(answer or ''), re.I)]


def _approval_problems(meta, text, path, root):
    """Why an artifact can't be approved yet: open questions, parents not approved (read from `root`'s copy), failing
    sdlc validators (run in `root`, a checkout or worktree). [] when it can be."""
    problems = []
    oq = _open_questions(meta, text, path)
    if oq:
        problems.append(f"open questions: {', '.join(oq)}")
    for par in meta.get('parents') or []:
        pp = _artifact_file(par['id'], root)
        if not pp:
            continue
        pm, _ = _artifact_meta(pp)
        if pm.get('version') != par['version'] or pm.get('status') != 'approved':
            problems.append(f"parent {par['id']} v{par['version']} is not approved "
                            f"(it is v{pm.get('version')}, {pm.get('status')}): approve it first")
    if str(meta.get('id')).startswith('BRF-') and AUTO.get('mode') == 'hands_off' and not meta.get('pace'):
        problems.append(f"how {meta['id']} is built is not chosen: `sdlc/run pace {meta['id']} fast` or `standard` (Brief rule 9)")
    v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=root, capture_output=True, text=True)
    if v.returncode != 0:
        tail = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('::')][-6:]
        problems.append('the sdlc validators fail (sdlc/ci/sdlc-validate.sh):\n               ' +
                        '\n               '.join(tail))
    return problems


def _approved_text(aid, rel, meta, text, who, today, parts=None):
    """The human gate, interactive: asks the approver to confirm each approval-checklist item and the approval, then
    returns the artifact's text with the approval written in (status, approver, date; `parts` for a two-part
    approval such as a Test design). Stops the command if anything isn't confirmed."""
    version, status = meta.get('version'), meta.get('status')
    print(f"Approving {aid} v{version} ({rel}) as {who}." + (f" Part(s): {', '.join(parts)}." if parts else ''))
    print('Read it first. Every checklist item must be true; answer y to tick it, anything else stops.\n')
    new = text
    for n_item, line in enumerate(re.findall(r'^- \[ \] .*$', text, re.M), 1):
        ans = _ask(f'{line[6:]}\n  ticked? [y/N] ', n_item).strip().lower()
        if ans != 'y':
            report(f'nothing: you did not confirm "{line[6:][:80]}". {aid} stays {status}.', ok=False)
        new = new.replace(line, '- [x] ' + line[6:], 1)
    if _ask(f'\nApprove {aid} v{version} now? [y/N] ').strip().lower() != 'y':
        report(f'nothing: not approved. {aid} stays {status}.', ok=False)
    if parts:
        for part in parts:
            new, n = re.subn(rf'^(\s*{part}:\s*)\{{\s*by:\s*null,\s*at:\s*null\s*\}}',
                             rf'\g<1>{{ by: "{who}", at: {today} }}', new, count=1, flags=re.M)
            if not n:
                report(f'nothing: could not find the approvals.{part} field in {rel}.', ok=False)
        approvals = yaml.safe_load(new)['approvals']
        if all((v or {}).get('by') for v in approvals.values()):
            new = re.sub(r'^status:\s*\S+', 'status: approved', new, count=1, flags=re.M)
    else:
        new = re.sub(r'^status:\s*\S+', 'status: approved', new, count=1, flags=re.M)
        new = re.sub(r'^approved_by:.*$', f'approved_by: "{who}"', new, count=1, flags=re.M)
        new = re.sub(r'^approved_at:.*$', f'approved_at: {today}', new, count=1, flags=re.M)
    return new


def cmd_approve(a):
    """Approve a draft artifact (Brief, Change proposal, Architecture, Test design, Plan, UX design, fast-lane record, CON) in one
    change request; with --agent, the gate-review agent approves it in the human's place (the AI gate).

    Before: the artifact exists under sdlc/artifacts/ and isn't approved yet (for a two-part artifact, the part isn't),
    it has no approval problems (checks and approval checklist), and your copy equals the protected branch's. --agent
    needs an artifact type that allows an AI gate and the autonomous run mode on for its Brief.
    Changes: on branch approve/<ID>-vN (its own worktree), sets the approval in the artifact (and a UX design's theme
    file, and a Plan's readable view), plus the gate agent's record and usage with --agent. Commits, pushes, opens
    "Approve <ID> vN", waits for the pipeline, merges it and pulls when you are on the protected branch. If that change
    request is already open (an earlier failed pipeline), it resumes: waits for the pipeline and merges.
    Stops: on a failed pipeline, waiting for your decision (the change request stays open). After the merge, waits for
    your next command."""
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.', ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    version, status = meta.get('version'), meta.get('status')
    plat = platform()
    prefix = f"approve/{a.artifact}-v{version}"
    cr = next((c for c in plat.list_change_requests() if c['branch'] == prefix or c['branch'].startswith(prefix + '-')), None)
    if cr:   # resume after a failed pipeline
        sh(['git', 'worktree', 'remove', '--force', os.path.join(ROOT, '.sdlc', 'worktrees', cr['branch'].replace('/', '-'))],
           check=False)
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'approve — {a.artifact} (resumed)',
                                  f'sdlc/run approve {a.artifact}')
        report(f"approve — {cr['title']}: merged to {BASE} ({sha[:7]}, {cr['url']}).",
               nxt='run `git pull`; then approve the next artifact, or `sdlc/run status`', waiting='your next command')
    two_part = isinstance(meta.get('approvals'), dict)
    if status == 'approved' and not two_part:
        report(f'nothing: {a.artifact} v{version} is already approved.', ok=False)
    if two_part:
        parts = [a.part] if a.part else [k for k, v in meta['approvals'].items() if not (v or {}).get('by')]
        if not parts:
            report(f'nothing: every part of {a.artifact} v{version} is already approved.', ok=False)
    if a.agent and not ai_gate_allowed(a.artifact):
        kind = a.artifact.split('-')[0]
        report(f'nothing: {a.artifact} has a human gate: ' +
               (f'{kind} gates are always human' if kind not in AI_GATE_TYPES else
                f'{kind} is in autonomy.human_gates' if kind in (AUTO.get('human_gates') or []) else
                f'the autonomous run mode is not on for its Brief (sdlc/run.yaml → autonomy)') + '.',
               nxt=f'`sdlc/run approve {a.artifact} --as "Name (role)"`', ok=False)
    problems = _approval_problems(meta, text, path, ROOT)
    if problems:
        report(f'nothing: {a.artifact} v{version} can\'t be approved yet.', found=problems, ok=False)

    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    today = datetime.date.today().isoformat()
    if not a.agent:
        new = _approved_text(a.artifact, rel, meta, text, who, today, parts if two_part else None)

    what = f"{a.artifact} v{version}" + (f" ({', '.join(parts)})" if two_part else '')
    branch = f"approve/{a.artifact}-v{version}" + (f"-{'-'.join(parts)}" if two_part else '')
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    target = os.path.join(wt, rel)
    if open(target, encoding='utf-8').read() != text:
        sh(['git', 'worktree', 'remove', '--force', wt])
        report(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy. Run `git pull` and try again.', ok=False)
    extra = []
    if a.agent:   # the AI gate (orchestrator card: Autonomous mode): the gate-review agent judges the copy on BASE
        try:
            new, extra, who = _gate_approve(a.artifact, rel, wt, meta, text, today, parts if two_part else None)
            extra += _usage_entries(wt)[0]   # the gate run's usage goes with its approval (L-018)
        except SystemExit:
            sh(['git', 'worktree', 'remove', '--force', wt], check=False)
            sh(['git', 'branch', '-D', branch], check=False)
            raise
    with open(target, 'w', encoding='utf-8') as f:
        f.write(new)
    if a.artifact.startswith('UXD-') and meta.get('theme'):   # UX design rule 6: the theme is approved with it (L-038)
        trel = os.path.join(os.path.dirname(rel), str(meta['theme']))
        tpath = os.path.join(wt, trel)
        if not os.path.isfile(tpath):
            sh(['git', 'worktree', 'remove', '--force', wt], check=False)
            report(f"nothing: {a.artifact}'s theme file {trel} is not on {BASE}.", ok=False)
        tt = open(tpath, encoding='utf-8').read()
        tt = re.sub(r'^status:[^\n]*$', 'status: approved', tt, count=1, flags=re.M)
        tt = re.sub(r'^approved_by:[^\n]*$', f'approved_by: "{who}"', tt, count=1, flags=re.M)
        with open(tpath, 'w', encoding='utf-8') as f:
            f.write(tt)
        extra.append(trel)
    sh(['git', 'add', rel, *extra], cwd=wt)
    view = target[:-len('.yaml')] + '.view.md' if target.endswith('.yaml') else None
    if view and os.path.isfile(view):   # a plan's readable view shows its status: regenerate it
        sh([sys.executable, os.path.join(wt, 'sdlc', 'tools', 'render_plan.py'), target], cwd=wt)
        sh(['git', 'add', os.path.relpath(view, wt)], cwd=wt)
    how = 'sdlc/run approve --agent (AI gate, autonomous run mode)' if a.agent else 'sdlc/run approve'
    sh(['git', 'commit', '--quiet', '-m', f'Approve {what}', '-m', f'Approved by {who} on {today} with {how}.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    body = write_tmp((f"**{who}** approves **{what}** ({today}) in the autonomous run mode: the gate-review agent's record "
                      f"is `{extra[0]}`, and the approval is listed in the Brief's digest for the human to confirm or "
                      f"overturn (`sdlc/run digest`).\n\n" if a.agent else
                      f"**{who}** approves **{what}** ({today}), with every approval-checklist item confirmed.\n\n") +
                     f"Opened by `sdlc/run approve`.\n")
    cr = plat.open_change_request(branch, BASE, f'Approve {what}', body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"Approve {what} (#{cr['number']})", wt, f'approve — {what}',
                              f'sdlc/run approve {a.artifact}' + (' --agent' if a.agent else ''))
    if a.agent:
        _reset_usage()
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f"approve — {what} is approved by {who} and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           nxt='run `git pull`; then approve the next artifact, or `sdlc/run status`',
           waiting='your next command')
PACE_MEANS = {
    'fast': 'few, large tasks; tests on dev once, at the end; a task set aside gets a second try; and where autonomy.auto_release is set, '
            'production without your approval once every test passed, so that you read the decisions and try it afterwards',
    'standard': 'smaller tasks; tests on dev after each milestone; you read the decisions, try it on dev and approve production first'}


def cmd_pace(a):
    """The PM's choice for a Brief that runs hands-off (Brief rule 9): `fast` or `standard`. Without one: what it is and what both mean.

    Changes: `pace` in the Brief's front matter, in a change request of its own, merged. Its version and approval stay: how a Brief is
    built is no part of what it asks for.
    Stops: always."""
    path = _artifact_file(a.brief) if re.fullmatch(r'BRF-\d{3}', a.brief) else None
    if not path:
        report(f'nothing: no Brief {a.brief} under sdlc/artifacts/.', ok=False)
    meta, rel = _artifact_meta(path)[0], os.path.relpath(path, ROOT)
    both = [f'{k}: {v}' for k, v in PACE_MEANS.items()]
    if not a.pace:
        report(f"{a.brief}: {meta.get('pace') or 'not chosen yet'}.", found=both, nxt=f'`sdlc/run pace {a.brief} fast` or `standard`')
    if meta.get('pace') == a.pace:
        report(f'nothing: {a.brief} is {a.pace} already.')
    branch = f'pace/{a.brief}-{a.pace}-{datetime.datetime.now():%Y%m%d-%H%M%S}'
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    with open(os.path.join(wt, rel), encoding='utf-8') as f:
        text = f.read()
    _, front, body = text.split('---\n', 2)
    front, n = re.subn(r'^pace:.*$', f'pace: {a.pace}', front, count=1, flags=re.M)
    with open(os.path.join(wt, rel), 'w', encoding='utf-8') as f:
        f.write('---\n' + (front if n else front + f'pace: {a.pace}\n') + '---\n' + body)
    what = f'{a.brief}: {a.pace} pace'
    sh(['git', 'add', rel], cwd=wt)
    sh(['git', 'commit', '--quiet', '-m', what, '-m', f'The PM\'s choice (Brief rule 9): {PACE_MEANS[a.pace]}.'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    plat, msg = platform(), write_tmp(f'The PM\'s choice of how {a.brief} is built (Brief rule 9).\n\n**{a.pace}**: {PACE_MEANS[a.pace]}.\n')
    cr = plat.open_change_request(branch, BASE, what, msg)
    os.unlink(msg)
    _finish_bookkeeping(plat, cr, f"{what} (#{cr['number']})", wt, f'pace — {a.brief}', f'sdlc/run pace {a.brief} {a.pace}')
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f'{a.brief} is {a.pace}: {PACE_MEANS[a.pace]}.', nxt=f'`sdlc/run status`')


_GATE = None   # while the AI gate approves: {'items': {n: bool}, 'approve': bool}; otherwise the human answers (input)


def _ask(prompt, n=None):
    """input() at the human gate; the AI gate's verdict while _GATE is set (n: the checklist item's number)."""
    if _GATE is None:
        return input(prompt)
    ok = _GATE['approve'] if n is None else bool(_GATE['items'].get(n))
    print(prompt + ('y' if ok else 'n') + '   (AI gate)')
    return 'y' if ok else 'n'


# ---- the AI gate
def _snapshot(wt):
    """The worktree's files as a git tree, committed or not (.sdlc/ aside), without touching its index: what a gate agent
    changed is the difference between two of them, also when an earlier approval in it isn't committed yet (L-067)."""
    with tempfile.TemporaryDirectory() as d:
        env = {**os.environ, 'GIT_INDEX_FILE': os.path.join(d, 'index')}
        for args in (['read-tree', 'HEAD'], ['add', '-A'],
                     ['rm', '-rq', '--cached', '--ignore-unmatch', '.sdlc'], ['write-tree']):
            p = subprocess.run(['git', *args], cwd=wt, env=env, capture_output=True, text=True, check=True)
    return p.stdout.strip()


HANDS_OFF_GATE = """
**Hands-off mode.** This gate stands inside a task that agents finish without a human (orchestrator card: Hands-off mode).
How identity, permissions, infrastructure or email work, or an existing test, is no reason for `needs_human` here: judge it
yourself, with the greatest care, and approve or ask for changes. `needs_human` is only for what no agent may decide: spending
money beyond the approved cost, an account or a secret, touching production, deleting or migrating stored data, a change to
the approved Brief, Change proposal or UX design, or a test that would check less than its approved case.
"""
SECOND_GATE = """
**You are the second reviewer** of this version, because {why}. Another gate reviewer approved it; judge it again on your own,
and look hardest at security, at stored data that could be deleted or exposed, at cost, and at any existing test it changes:
compare it with its approved case and with what it checked before. One that checks less is a `blocking` finding.
"""


def _undo(wt, head, before):
    """Put worktree `wt` back to commit `head` and the files of snapshot `before`, whatever an agent that should only read
    changed. Returns the changed files."""
    dirty = sh(['git', 'diff', '--name-only', '--no-renames', before, _snapshot(wt)], cwd=wt).stdout.splitlines()
    if not dirty and sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip() != head:
        dirty = ['(a commit)']   # it would merge with the approval (L-064)
    if dirty:   # back to the files the agent was given, uncommitted ones too
        sh(['git', 'reset', '--quiet', '--hard', head], cwd=wt)
        sh(['git', 'clean', '-fdq', '--exclude=.sdlc'], cwd=wt)
        sh(['git', 'restore', f'--source={before}', '--worktree', '--', '.'], cwd=wt)
    return dirty


def _gate(aid, rel, wt, meta, text, parts=None, subject=None, second=None):
    """One AI gate round on `rel` in worktree `wt`: the gate-review agent writes its record (and nothing else). Returns
    (record, local record path, checklist items, {n: verdict}). A record that breaks the card's rules counts as
    `needs_human`."""
    kind = aid.split('-')[0]
    card, tmpl, phase, stands = GATE_FOR[kind]
    if kind == 'TST':
        stands = 'pm' if parts == ['cases'] else 'tech_lead' if parts == ['strategy'] else 'tech_lead_and_pm'
    version = meta.get('version', 1)
    sfx = f"-{'-'.join(parts)}" if parts else ''
    os.makedirs(GATE_DIR, exist_ok=True)
    rnd = len(glob.glob(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}-r*.yaml'))) + 1
    name = f'{aid}-v{version}{sfx}-r{rnd}.yaml'
    out_rel = os.path.join('.sdlc', 'gate', name)   # inside the worktree; .sdlc/ is ignored by git
    os.makedirs(os.path.join(wt, '.sdlc', 'gate'), exist_ok=True)
    items = [l[6:] for l in re.findall(r'^- \[ \] .*$', text, re.M)]
    parents = [f"{p['id']} v{p.get('version')}: `{os.path.relpath(_artifact_file(p['id'], wt) or p['id'], wt)}`"
               for p in meta.get('parents') or []]
    earlier = sorted(glob.glob(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}-r*.yaml')))
    note = (HANDS_OFF_GATE + '\n' if '/TASK-' in str(subject) and hands_off_for(subject) else '') + \
        (SECOND_GATE.format(why=second) + '\n' if second else '')
    packet = f"""# Gate packet — {aid} v{version}{(' (' + ', '.join(parts) + ')') if parts else ''}

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/{GATE_ROLE}.md`. You are the AI gate of the autonomous
run mode, standing in for: {stands}.

- artifact: `{rel}` ({aid}, version {version}, status {meta.get('status')}){(', approving the part(s): ' + ', '.join(parts)) if parts else ''}
- author's role card: `sdlc/agents/{card}.md`; template: `sdlc/templates/{tmpl}`; rules: `sdlc/conventions.md`
  (the {kind} rules, and the Gates table)
- parents: {'; '.join(parents) or '-'}
- constitution: `sdlc/constitution.md`; components that always need human review: `sdlc/scope.yaml`
{f"- its change: run `git diff {REMOTE}/{BASE}...HEAD` in your checkout (a fast-lane record and its change are judged together)" if kind == 'FLC' else ''}
- validators: `sdlc/run` ran them on this version and they passed (open questions, parents, sdlc-validate.sh)
- earlier gate rounds of this version: {', '.join('`' + os.path.relpath(e, ROOT) + '`' for e in earlier) or 'none'}

{note}Approval checklist, numbered (copy each item into your record's `checklist`, in this order):
{chr(10).join(f'{i}. {t}' for i, t in enumerate(items, 1)) or '(this artifact has no checklist items: judge it on the rules)'}

Write your gate record to `{out_rel}` (relative to your working directory), filled per `sdlc/templates/gate.yaml`, with
id `GATE-{aid}-v{version}{sfx}-r{rnd}`, round {rnd}. Change no other file, commit nothing. End with one line:
`outcome: approve | changes_requested | needs_human`.
"""
    pfile = write_tmp(packet)
    h = hashlib.sha256(packet.encode('utf-8')).hexdigest()
    head, before = sh(['git', 'rev-parse', 'HEAD'], cwd=wt).stdout.strip(), _snapshot(wt)
    run_agent({'worktree': wt}, aid, phase, f'{GATE_ROLE}@{card_version(GATE_ROLE)}', f'gate-{name[:-5]}', packet=pfile,
              packet_hash=h, subject=subject or aid, step=f'AI gate — {aid} v{version}',
              rerun='the same command')
    os.unlink(pfile)
    problems = []
    dirty = _undo(wt, head, before)
    if dirty:
        problems.append('the gate agent changed files: ' + ', '.join(dirty[:5]))
    rec_path = os.path.join(wt, out_rel)
    try:
        rec = yaml.safe_load(open(rec_path, encoding='utf-8')) if os.path.isfile(rec_path) else None
    except yaml.YAMLError:
        rec = None
    if not isinstance(rec, dict) or rec.get('outcome') not in ('approve', 'changes_requested', 'needs_human'):
        problems.append('no valid gate record (outcome approve | changes_requested | needs_human)')
        rec = rec if isinstance(rec, dict) else {}
    verdicts = {}
    for c in rec.get('checklist') or []:
        if isinstance(c, dict) and str(c.get('n', '')).isdigit():
            verdicts[int(c['n'])] = c.get('verdict') is True
    heavy = [f for f in rec.get('findings') or [] if isinstance(f, dict) and f.get('severity') in ('blocking', 'major')]
    if rec.get('outcome') == 'approve':
        if any(not verdicts.get(i) for i in range(1, len(items) + 1)):
            problems.append('approve with a checklist item not ticked (or missing)')
        if heavy:
            problems.append(f'approve with {len(heavy)} blocking or major finding(s)')
    if problems:
        rec = {**rec, 'outcome': 'needs_human', 'needs_human': {'who': stands, 'decide': '; '.join(problems)}}
    local = os.path.join(GATE_DIR, name)
    with open(local, 'w', encoding='utf-8') as f:
        f.write(yaml.safe_dump(rec, sort_keys=False, allow_unicode=True, width=120))
    with open(os.path.join(GATE_DIR, f'{aid}-v{version}{sfx}.last.yaml'), 'w', encoding='utf-8') as f:
        yaml.safe_dump({'outcome': rec['outcome'], 'round': rnd, 'record': os.path.relpath(local, ROOT)}, f)
    return rec, local, items, verdicts


def _gate_findings_text(rec):
    out = [f"{f.get('id', '?')} [{f.get('severity', '?')}] {f.get('where', '')}: {f.get('text', '')}" +
           (f" — fix: {f['fix']}" if f.get('fix') else '') for f in rec.get('findings') or [] if isinstance(f, dict)]
    if rec.get('needs_human'):
        out.append(f"needs {rec['needs_human'].get('who')}: {rec['needs_human'].get('decide')}")
    return out


def _gate_approve(aid, rel, wt, meta, text, today, parts=None, subject=None, write=True, second=None, risk=None):
    """The AI gate in the human's place: one gate round, then the approval written as the human's would be (`write`).
    `second`: why a second gate reviewer must approve it as well (hands-off mode); `risk`: what the digest marks it with.
    Returns (new text or None, files to commit relative to wt, approver). Stops the command unless the gate approves."""
    global _GATE
    brief = ai_gate_allowed(aid, subject)
    if not brief:
        report(f'nothing: {aid} has a human gate here.', ok=False)
    records = []
    for why in [None] + ([second] if second else []):
        rec, local, items, verdicts = _gate(aid, rel, wt, meta, text, parts, subject, why)
        records.append(local)
        if rec['outcome'] != 'approve':
            break
    version = meta.get('version', 1)
    if rec['outcome'] != 'approve':
        report(f"nothing: the AI gate did not approve {aid} v{version}: {rec['outcome']}.",
               found=[rec.get('summary') or '(no summary)'] + _gate_findings_text(rec) +
                     [f'gate record: {os.path.relpath(local, ROOT)}'],
               nxt=('the drafting agent fixes the findings: `sdlc/run auto` does it (at most autonomy.max_gate_rounds), '
                    'or `sdlc/run draft <step> <Brief> --findings ' + os.path.relpath(local, ROOT) + '`'
                    if rec['outcome'] == 'changes_requested' else
                    f"decide it yourself: `sdlc/run approve {aid}` (or answer what it asks)"),
               waiting='the author\'s fix' if rec['outcome'] == 'changes_requested' else 'your decision', ok=False)
    model = (CFG.get('models') or {}).get(GATE_ROLE) or 'default model'
    who = f'AI gate ({GATE_ROLE}@{card_version(GATE_ROLE)}, {model})'
    new = None
    if write:
        _GATE = {'items': verdicts, 'approve': True}
        try:
            new = _approved_text(aid, rel, meta, text, who, today, parts)
        finally:
            _GATE = None
    gate_rels = [os.path.join('sdlc', 'reviews', 'gates', os.path.basename(p)) for p in records]
    gate_rel = gate_rels[-1]
    for r, p in zip(gate_rels, records):
        os.makedirs(os.path.dirname(os.path.join(wt, r)), exist_ok=True)
        with open(os.path.join(wt, r), 'w', encoding='utf-8') as f:
            f.write(open(p, encoding='utf-8').read())
    # The questions its agent answered itself are decisions of their own: nobody finds them inside "approved" (L-077). One
    # that an earlier part or version already put in the digest isn't asked twice, unless the human overturned it.
    dig_path = os.path.join(wt, 'sdlc', 'autonomy', f'{brief}.yaml')
    known = (yaml.safe_load(open(dig_path, encoding='utf-8')) if os.path.isfile(dig_path) else None) or {}
    asked = {(re.sub(r' v\d+ ', ' ', str(e.get('subject'))), e.get('text')) for e in known.get('entries') or []
             if e.get('status') != 'overturned'}
    answers = [{'kind': 'decision', 'link': rel, 'subject': f'{aid} v{version} ({q})', 'text': f'{question} — {answer}'}
               for q, question, answer in _agent_answers(meta, text, rel) if (f'{aid} ({q})', f'{question} — {answer}') not in asked]
    dig = _digest_add(wt, brief, answers + [{
        'kind': 'gate_approval', 'link': gate_rel,
        'subject': f"{aid} v{version}" + (f" ({', '.join(parts)})" if parts else ''),
        **({'risk': risk} if risk else {}),
        **({'task': str(subject).split('/')[1]} if '/TASK-' in str(subject) else {}),
        'text': f"approved by {'two AI reviewers' if second else 'the AI gate'} in place of the {GATE_FOR[aid.split('-')[0]][3]}: {rec.get('summary') or ''}"}])
    return new, gate_rels + [dig], who


# ---- draft: steps 2–4 by their agents
STEP_KIND = {'proposal': 'CP', 'architecture': 'ARCH', 'test-design': 'TST', 'plan': 'PLAN'}
STEP_ROLE = {'proposal': 'proposal', 'architecture': 'architecture', 'test-design': 'test-design', 'plan': 'planning'}
STEP_PHASE = {'proposal': 'proposal', 'architecture': 'architecture', 'test-design': 'test_design', 'plan': 'planning'}
ART_RE = re.compile(r'^(CP|ARCH|TST|UXD|PLAN)-(\d{3})\.(md|yaml)$')


def _chain(brief, root=None):
    """The Brief's artifacts, following `parents`: {'BRF': (id, meta), 'CP': …, 'ARCH', 'TST', 'UXD', 'PLAN'} (the
    highest number when there are several; missing types are absent)."""
    root = root or ROOT
    arts = {}
    for p in glob.glob(os.path.join(root, 'sdlc', 'artifacts', '**', '*.*'), recursive=True):
        m = ART_RE.match(os.path.basename(p))
        if m:
            arts[os.path.basename(p).rsplit('.', 1)[0]] = _artifact_meta(p)[0] or {}
    bp = _artifact_file(brief, root)
    out = {'BRF': (brief, _artifact_meta(bp)[0] if bp else {})}

    def child(kind, parent):
        ids = [i for i, m in arts.items() if i.startswith(kind + '-') and
               parent in [str(p.get('id')) for p in m.get('parents') or [] if isinstance(p, dict)]]
        return max(ids, key=lambda i: int(i.split('-')[1])) if ids else None
    spec = child('CP', brief)
    if spec:
        out['CP'] = (spec, arts[spec])
        for kind in ('ARCH', 'TST', 'UXD'):
            c = child(kind, spec)
            if c:
                out[kind] = (c, arts[c])
        if 'ARCH' in out:
            plan = child('PLAN', out['ARCH'][0])
            if plan:
                out['PLAN'] = (plan, arts[plan])
    return out


def _next_id(kind, root=None):
    from sdlc_lib import register
    nums = [int(ART_RE.match(os.path.basename(p)).group(2))
            for d in ('artifacts', 'archive')   # IDs stay unique across archived Briefs (L-056)
            for p in glob.glob(os.path.join(root or ROOT, 'sdlc', d, '**', f'{kind}-*.*'), recursive=True)
            if ART_RE.match(os.path.basename(p))]
    nums += [int(i.split('-')[1]) for i in register(root or ROOT) if re.fullmatch(rf'{kind}-\d+', i)]   # retired (L-063)
    own = int(BRIEF[4:]) if BRIEF else None   # a parallel Brief's artifacts take its number: the other's drafts can't be seen from here
    return f'{kind}-{own if own and own not in nums else max(nums or [0]) + 1:03d}'


def _beside(step):
    """For the steps that say what gets built where: the Briefs built at the same time, each with its branch (step_context.py)."""
    if not BRIEF or LANDED or step not in ('architecture', 'plan'):
        return []
    return [x for b in PARALLEL if b != BRIEF and
            sh(['git', 'fetch', '--quiet', REMOTE, brief_branch(b)], check=False).returncode == 0
            for x in ('--beside', f'{b}={REMOTE}/{brief_branch(b)}')]


def _approved(meta, part=None):
    if part:
        return bool(((meta.get('approvals') or {}).get(part) or {}).get('by'))
    return meta.get('status') == 'approved'


def _draft_checks(step, target, folder, wt, chain, part=None):
    """The step's checker, links and (for a Plan) the validators, in worktree `wt`. Returns a list of failures."""
    tools = os.path.join(wt, 'sdlc', 'tools')
    d = os.path.join(wt, folder)
    spec = chain.get('CP', (None,))[0]
    cmds = []
    if step == 'proposal':
        cmds = [['check_proposal.py', f'{d}/{target}.md', '--root', wt], ['check_supersedes.py', f'{d}/{target}.md']]
    elif step == 'architecture':
        cat = sorted(p for p in glob.glob(f'{d}/{target}-*.yaml') if not p.endswith('.openapi.yaml'))
        cmds = [['check_architecture.py', f'{d}/{target}.md', f'{d}/{spec}.md', f'{d}/{target}.openapi.yaml', *cat]]
    elif step == 'test-design':
        cmds = [['check_test.py', f'{d}/{target}.yaml', f'{d}/{spec}.md'] + (['--part', 'cases'] if part == 'cases' else [])]
    elif step == 'plan':
        des, tst = chain['ARCH'][0], chain['TST'][0]
        cmds = [['check_plan.py', f'{d}/{target}.yaml', f'{d}/{spec}.md', f'{d}/{des}.md', f'{d}/{des}.openapi.yaml',
                 f'{d}/{tst}.yaml'], ['render_plan.py', f'{d}/{target}.yaml']]
    fails = []
    for c in cmds:
        p = subprocess.run([sys.executable, os.path.join(tools, c[0]), *c[1:]], cwd=d, capture_output=True, text=True)
        if p.returncode != 0:
            fails.append(f"{c[0]}: " + ' | '.join([l for l in (p.stdout + p.stderr).splitlines() if l.strip()][-8:]))
    mds = sorted(glob.glob(f'{d}/*.md'))
    for md in mds:   # agents write plain IDs; linkify adds anchors and links (format only)
        if os.path.basename(md).startswith(target):
            subprocess.run([sys.executable, os.path.join(tools, 'linkify.py'), md], cwd=d, capture_output=True, text=True)
    p = subprocess.run([sys.executable, os.path.join(tools, 'checklinks.py'), *mds], cwd=d, capture_output=True, text=True)
    if p.stdout.strip() != 'all links resolve':
        fails.append('checklinks.py: ' + ' | '.join(p.stdout.splitlines()[:8]))
    if step == 'plan':
        v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
        if v.returncode != 0:
            fails.append('sdlc-validate.sh: ' + ' | '.join([l for l in (v.stdout + v.stderr).splitlines()
                                                             if l.strip() and not l.startswith('::')][-8:]))
    return fails


def cmd_draft(a):
    """Steps 2–4 by their agents: draft (or complete, or fix after a gate round) the Brief's next artifact, check it, and
    merge it as `status: draft`. The gate follows: the PM's for a Change proposal, `approve --agent` for the others in the
    autonomous run mode, the human's otherwise."""
    bpath = _artifact_file(a.brief)
    if not bpath:
        report(f'nothing: no Brief {a.brief} under sdlc/artifacts/.', ok=False)
    bmeta, _ = _artifact_meta(bpath)
    if bmeta.get('status') != 'approved':
        report(f"nothing: {a.brief} is {bmeta.get('status')}; drafting starts from an approved Brief.",
               nxt=f'`sdlc/run approve {a.brief} --as "Name (PM)"`', ok=False)
    folder = os.path.relpath(os.path.dirname(bpath), ROOT)
    ch = _chain(a.brief)
    kind = STEP_KIND[a.step]
    part = a.part if a.step == 'test-design' else None
    if a.step == 'test-design' and not part:
        part = 'strategy' if kind in ch and _approved(ch[kind][1], 'cases') else 'cases'

    def need(k, part_=None):
        if k not in ch or not _approved(ch[k][1], part_):
            report(f"nothing: {a.step}{' ' + part if part else ''} needs an approved {k} for {a.brief}" +
                   (f" ({ch[k][0]} is {ch[k][1].get('status')})." if k in ch else ' (there is none yet).'), ok=False)
        return ch[k][0]
    parents, context = [], []
    if a.step != 'proposal':
        parents.append(need('CP'))
    if a.step == 'architecture' and 'UXD' in ch:
        context.append(ch['UXD'][0])
    if part == 'strategy':
        parents.append(need('ARCH'))
    if a.step == 'plan':
        parents = [need('ARCH'), need('TST')] + ([need('UXD')] if 'UXD' in ch else [])
        context.append(ch['CP'][0])
    existing = ch.get(kind)
    if a.findings or part == 'strategy':
        if not existing:
            report(f'nothing: {a.brief} has no {kind} to {"fix" if a.findings else "complete"}.', ok=False)
        target = existing[0]
        if _approved(existing[1], part) and not a.findings:
            report(f'nothing: {target}' + (f' ({part})' if part else '') + ' is already approved.', ok=False)
    elif existing:
        report(f"nothing: {a.brief} already has {existing[0]} ({existing[1].get('status')}).",
               nxt=(f'its gate: `sdlc/run approve {existing[0]}' + (' --agent`' if ai_gate_allowed(existing[0]) else '`') +
                    f', or `--findings FILE` to have the agent fix a gate round') if existing[1].get('status') != 'approved'
               else None, ok=False)
    else:
        target = _next_id(kind)
    version = (existing[1].get('version') if existing else 1) or 1
    autonomous = bool(autonomy_for(a.brief))
    rnd = len(glob.glob(os.path.join(GATE_DIR, f'{target}-v{version}*-r*.yaml'))) if a.findings else 0
    branch = f"draft/{target}-v{version}" + (f'-{part}' if part else '') + (f'-fix{rnd}' if a.findings else '')
    plat = platform()
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'draft — {target}',
                                  f'sdlc/run draft {a.step} {a.brief}')
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        report(f"draft — {target}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=_draft_next(target, part))
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])
    packet = os.path.join(ROOT, '.sdlc', 'packets', f'{target}-{a.step}' + (f'-{part}' if part else '') + '.md')
    os.makedirs(os.path.dirname(packet), exist_ok=True)
    args = [sys.executable, os.path.join(wt, 'sdlc', 'tools', 'step_context.py'), a.step, a.brief, '--target', target,
            '--root', wt, '-o', packet] + (['--part', part] if part else []) + \
        (['--parents', *parents] if parents else []) + (['--context', *context] if context else []) + \
        (['--autonomous'] if autonomous else []) + (['--hands-off'] if hands_off_for(a.brief) else []) + _beside(a.step) + \
        (['--findings', os.path.abspath(a.findings)] if a.findings else [])
    out = sh(args, cwd=wt, check=False)
    if out.returncode != 0:
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'nothing: step_context.py could not build the packet for {target}.',
               found=[l for l in (out.stderr + out.stdout).splitlines() if l.strip()][-6:], ok=False)
    phash = re.search(r'packet_hash (\w+)', out.stdout).group(1)
    if a.dry_run:
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'dry run: the {STEP_ROLE[a.step]} agent would get {os.path.relpath(packet, ROOT)} (hash {phash[:12]}…) and '
               f'write {target} in {folder}/.', ok=True)
    role = STEP_ROLE[a.step]
    rerun = f'sdlc/run draft {a.step} {a.brief}' + (f' --part {part}' if part else '')
    st = {'worktree': wt}
    s = run_agent(st, target, STEP_PHASE[a.step], f'{role}@{card_version(role)}', f'draft-{a.step}', packet=packet,
                  packet_hash=phash, subject=a.brief, step=f'draft — {target}', rerun=rerun)
    result = (s or {}).get('result') or ''
    status = re.search(r'^\s*status:\s*(done|blocked)', result, re.M)
    if status and status.group(1) == 'blocked':
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'draft — {target}: the {role} agent is blocked.', found=[result.strip()[-1500:]], ok=False)
    for attempt in (1, 2):
        stray = _drop_stray(wt, folder)
        if stray:
            print(f"draft: not committed (not artifact files): {', '.join(stray)}", flush=True)
        sh(['git', 'add', '-A', folder], cwd=wt)
        outside = [l for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines() if l.strip()
                   and not l[3:].startswith(folder + '/')]
        outside += [f for f in sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.splitlines()
                    if f and not f.startswith(folder + '/')]
        if outside:
            sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
            report(f'nothing: the {role} agent changed files outside {folder}/ — not merged.', found=outside[:10], ok=False)
        fails = _draft_checks(a.step, target, folder, wt, {**ch, kind: (target, {})}, part)
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'draft — {target}: the checks still fail; the draft is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there and `sdlc/run ship` it, or run `{rerun}` again', ok=False)
        msg = write_tmp('The checks fail on your draft. Fix every failure below, run the checks again, commit, and end '
                        'with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, target, STEP_PHASE[a.step], f'{role}@{card_version(role)}', f'draft-{a.step}-fix',
                      resume=s['session_id'], message=msg, subject=a.brief, step=f'draft — {target} (checks)', rerun=rerun)
        os.unlink(msg)
    sh(['git', 'add', '-A', folder], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'{target}: links and generated view (sdlc/run draft)'], cwd=wt)
    if not sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.strip():
        sh(['git', 'worktree', 'remove', '--force', wt]); sh(['git', 'branch', '-D', branch], check=False)
        report(f'nothing: the {role} agent wrote nothing for {target}.', found=[result.strip()[-800:]], ok=False)
    ufiles, _ = _usage_entries(wt)   # the drafting runs' usage goes with the draft, as with approvals (L-018)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{target}: usage of the drafting runs'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    title = (f"Draft {target} v{version} ({a.step}{' ' + part if part else ''}) for {a.brief}" +
             (f': gate findings, round {rnd}' if a.findings else ''))
    body = write_tmp(f"The {role} agent drafted **{target}** v{version}{' (' + part + ')' if part else ''} for {a.brief} "
                     f"(`sdlc/run draft`; packet hash {phash[:12]}…). Status stays `draft`: its gate comes next.\n\n"
                     f"Agent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'draft — {target}', rerun)
    sh(['git', 'branch', '-D', branch], check=False)
    _reset_usage()
    m = re.search(r'-r(\d+)(?:\.findings\.md|\.yaml)$', a.findings or '')
    if m and autonomy_for(a.brief):   # the fix of gate round n is done: `auto` gates it next (L-039)
        ast = _auto_state(a.brief)
        key = f"{target}-v{version}" + (f'-{part}' if part else '')
        ast.setdefault('fixed', {})[key] = max(int(m.group(1)), int((ast.get('fixed') or {}).get(key, 0)))
        _auto_save(a.brief, ast)
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    report(f"draft — {target} v{version}{' (' + part + ')' if part else ''} drafted and merged to {BASE} as a draft "
           f"({sha[:7]}, {cr['url']}).", nxt=_draft_next(target, part), waiting='its gate')


def _draft_next(target, part=None):
    if target.startswith('CP-'):
        return f'the PM reads it, answers its open questions and approves it: `sdlc/run approve {target} --as "Name (PM)"`'
    gate = ' --agent' if ai_gate_allowed(target) else ''
    return f"its gate: `sdlc/run approve {target}{gate}" + (f' --part {part}' if part else '') + '`'



# ---------------------------------------------------------------- answer: a human's answers to a draft artifact's questions
# artifact type → (author's role card, usage phase)
AUTHOR = {'BRF': ('intake', 'intake'), 'CP': ('proposal', 'proposal'), 'ARCH': ('architecture', 'architecture'),
          'TST': ('test-design', 'test_design'), 'PLAN': ('planning', 'planning'), 'UXD': ('ux', 'ux'),
          'CON': ('constitution', 'constitution')}


def _open_qids(path):
    meta, text = _artifact_meta(path)
    return [q.upper() for q in _open_questions(meta, text, path)]


ARTIFACT_FILE = re.compile(r'^[A-Z]+-\d{3}(?:[.-][\w.-]*)?\.(?:md|yaml)$|^runbooks/[\w.-]+\.(?:md|yaml)$')


def _drop_stray(wt, folder):
    """Remove files in `folder` of worktree `wt` that aren't artifact files (an agent's `sed -i -E` backup such as
    TST-002.yaml-E, editor files), whether new or committed by the agent on this branch. Returns their names."""
    base = os.path.join(wt, folder)
    stray = [os.path.relpath(p, base) for p in glob.glob(os.path.join(base, '**', '*'), recursive=True)
             if os.path.isfile(p) and not ARTIFACT_FILE.match(os.path.relpath(p, base))]
    for f in stray:
        tracked = sh(['git', 'ls-files', '--error-unmatch', os.path.join(folder, f)], cwd=wt, check=False).returncode == 0
        on_base = sh(['git', 'cat-file', '-e', f'{REMOTE}/{BASE}:{os.path.join(folder, f)}'], cwd=wt, check=False).returncode == 0
        if on_base:
            continue   # already on the protected branch: not this run's to remove
        if tracked:
            sh(['git', 'rm', '--quiet', '--cached', os.path.join(folder, f)], cwd=wt)
        os.unlink(os.path.join(base, f))
    return stray


def _artifact_checks(aid, rel, wt):
    """The checker of the artifact's type, links and the sdlc validators, in worktree `wt`. Returns failures."""
    kind = aid.split('-')[0]
    tools = os.path.join(wt, 'sdlc', 'tools')
    path = os.path.join(wt, rel)
    d = os.path.dirname(path)
    meta, _ = _artifact_meta(path)
    par = {str(p.get('id')).split('-')[0]: str(p.get('id')) for p in meta.get('parents') or [] if isinstance(p, dict)}

    def spec_of(x):
        m = _artifact_meta(os.path.join(d, x + ('.md' if x.startswith(('ARCH', 'CP', 'UXD')) else '.yaml')))[0]
        return next(str(p['id']) for p in m.get('parents') or [] if str(p.get('id')).startswith('CP-'))
    cmds = []
    if kind == 'BRF':
        cmds = [['check_brief.py', path, '--root', wt]]
    elif kind == 'CP':
        cmds = [['check_proposal.py', path, '--root', wt], ['check_supersedes.py', path, '--root', wt]]
    elif kind == 'ARCH':
        cat = sorted(p for p in glob.glob(f'{d}/{aid}-*.yaml') if not p.endswith('.openapi.yaml'))
        cmds = [['check_architecture.py', path, f"{d}/{par['CP']}.md", f'{d}/{aid}.openapi.yaml', *cat]]
    elif kind == 'TST':
        cmds = [['check_test.py', path, f"{d}/{par['CP']}.md"] +
                ([] if ((meta.get('approvals') or {}).get('cases') or {}).get('by') else ['--part', 'cases'])]
    elif kind == 'UXD':
        cmds = [['check_ux.py', path, f"{d}/{par['CP']}.md"]]
    elif kind == 'PLAN':
        des, tst = par['ARCH'], par['TST']
        cmds = [['check_plan.py', path, f'{d}/{spec_of(tst)}.md', f'{d}/{des}.md', f'{d}/{des}.openapi.yaml',
                 f'{d}/{tst}.yaml'], ['render_plan.py', path]]
    fails = []
    for c in cmds:
        p = subprocess.run([sys.executable, os.path.join(tools, c[0]), *c[1:]], cwd=d, capture_output=True, text=True)
        if p.returncode != 0:
            fails.append(f"{c[0]}: " + ' | '.join([l for l in (p.stdout + p.stderr).splitlines() if l.strip()][-8:]))
    if path.endswith('.md'):   # agents write plain IDs; linkify adds anchors and links (format only)
        subprocess.run([sys.executable, os.path.join(tools, 'linkify.py'), path], cwd=d, capture_output=True, text=True)
        p = subprocess.run([sys.executable, os.path.join(tools, 'checklinks.py'), path], cwd=d, capture_output=True,
                           text=True)
        if p.stdout.strip() != 'all links resolve':
            fails.append('checklinks.py: ' + ' | '.join(p.stdout.splitlines()[:8]))
    v = subprocess.run(['bash', 'sdlc/ci/sdlc-validate.sh'], cwd=wt, capture_output=True, text=True)
    if v.returncode != 0:
        fails.append('sdlc-validate.sh: ' + ' | '.join([l for l in (v.stdout + v.stderr).splitlines()
                                                         if l.strip() and not l.startswith('::')][-8:]))
    return fails


def cmd_answer(a):
    """A human's answers to the open questions of a draft artifact: its authoring agent writes them in and applies them
    (the items they change, their sources), the checks run, and the draft is merged again. Approval stays a separate step."""
    kind = a.artifact.split('-')[0]
    if kind == 'FLC':
        report(f'nothing: a fast-lane record\'s questions are answered with `sdlc/run flc TASK-n --answer "Q-…: …"`.', ok=False)
    if kind not in AUTHOR:
        report(f'nothing: {a.artifact}: `sdlc/run answer` takes a Brief, Change proposal, Architecture, Test design, Plan, UX design or the '
               f'constitution (CON). A task\'s questions: `sdlc/run task TASK-n --answer …`.', ok=False)
    path = _artifact_file(a.artifact)
    if not path:
        report(f'nothing: no artifact {a.artifact} under sdlc/artifacts/ (CON: sdlc/constitution.md), or more than one.',
               ok=False)
    meta, text = _artifact_meta(path)
    rel = os.path.relpath(path, ROOT)
    version = meta.get('version', 1)
    if meta.get('status') == 'approved':
        report(f'nothing: {a.artifact} v{version} is approved, and an approved artifact never changes (conventions §3).',
               nxt=('a new version through `sdlc/run revise TASK-n` (an answer to a task\'s question), or by its owner\'s '
                    'step' if kind in ('ARCH', 'TST', 'PLAN') else 'a new version by its owner\'s step (the PM\'s, for a '
                    'Brief or Change proposal)'), ok=False)
    open_q = _open_qids(path)
    if not open_q:
        report(f'nothing: {a.artifact} v{version} has no open questions.',
               nxt=f'its gate: `sdlc/run approve {a.artifact}' + (' --agent' if ai_gate_allowed(a.artifact) else '') + '`',
               ok=False)
    answers = {}
    for x in a.answer or []:
        m = re.match(r'\s*(Q-\d+)\s*:\s*(.+)$', x, re.S | re.I)
        if not m:
            report(f'nothing: an answer is "Q-n: your answer", not {x!r}.', ok=False)
        answers[m.group(1).upper()] = m.group(2).strip()
    if a.accept_recommendations:
        skip = {x.strip().upper() for x in (a.except_ or '').split(',') if x.strip()}
        for q in open_q:
            if q not in answers and q not in skip:
                answers[q] = 'Accepted as recommended in the question (the option it recommends, as written).'
    if not answers:
        report(f'nothing: no answers given. Open in {a.artifact}: {", ".join(open_q)}.',
               nxt=f'`sdlc/run answer {a.artifact} --answer "Q-1: …" [--answer …]`, or --accept-recommendations '
                   f'[--except Q-n,…]', ok=False)
    unknown = [q for q in answers if q not in open_q]
    if unknown:
        report(f"nothing: {', '.join(unknown)} {'is' if len(unknown) == 1 else 'are'} not open in {a.artifact} "
               f"(open: {', '.join(open_q)}).", ok=False)
    who = a.as_ or sh(['git', 'config', 'user.name'], check=False).stdout.strip() or os.environ.get('USER', 'human')
    today = datetime.date.today().isoformat()
    card, phase = AUTHOR[kind]
    ids = sorted(answers, key=lambda q: int(q[2:]))
    branch = f"answer/{a.artifact}-v{version}-{'-'.join(q.lower() for q in ids)}"
    plat = platform()
    cr = plat.find_change_request(branch)
    if cr:   # resume after a failed pipeline
        sha = _finish_bookkeeping(plat, cr, f"{cr['title']} (#{cr['number']})", None, f'answer — {a.artifact}',
                                  f'sdlc/run answer {a.artifact}')
        if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
            sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
        report(f"answer — {a.artifact}: merged to {BASE} ({sha[:7]}, {cr['url']}).", nxt=_answer_next(a.artifact))
    wt = os.path.join(ROOT, '.sdlc', 'worktrees', branch.replace('/', '-'))
    sh(['git', 'fetch', '--quiet', REMOTE, BASE])
    if os.path.isdir(wt):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
    sh(['git', 'worktree', 'add', '-B', branch, wt, f'{REMOTE}/{BASE}'])

    def drop(done, found=None, nxt=None):
        sh(['git', 'worktree', 'remove', '--force', wt], check=False)
        sh(['git', 'branch', '-D', branch], check=False)
        report(done, found=found, nxt=nxt, ok=False)
    if open(os.path.join(wt, rel), encoding='utf-8').read() != text:
        drop(f'nothing: {rel} on {REMOTE}/{BASE} differs from your copy.', nxt='`git pull`, then run this again')
    template = {'BRF': 'brief.md', 'CP': 'proposal.md', 'ARCH': 'architecture.md', 'TST': 'test.yaml', 'PLAN': 'plan.yaml',
                'UXD': 'ux.md', 'CON': 'constitution.md'}[kind]
    parents = '; '.join(f"{p['id']} v{p.get('version')}: `{os.path.relpath(_artifact_file(p['id'], wt) or p['id'], wt)}`"
                        for p in meta.get('parents') or [] if isinstance(p, dict)) or '-'
    folder = os.path.dirname(rel) if kind != 'CON' else None
    scope = f'inside `{folder}/`' if folder else f'in `{rel}` only'
    ux_note = ("\n- An answer that changes how a screen looks (a mockup, the theme's values) can't be applied here: the "
               "mockups are on a design canvas. Leave that question open and list it under `needs_ux_step`.\n"
               if kind == 'UXD' else '')
    packet = f"""# Answer packet — {a.artifact} v{version} (draft)

Read and follow, in order: `sdlc/agents/_shared.md`, `sdlc/agents/{card}.md`. You are the {card} agent: the author of
`{rel}`. The human ({who}) has answered some of its open questions. Apply them.

- the artifact: `{rel}` ({a.artifact}, version {version}, status {meta.get('status')}); template `sdlc/templates/{template}`;
  rules `sdlc/conventions.md`
- its parents: {parents}

## The answers ({who}, {today})

{chr(10).join(f'- **{q}:** {answers[q]}' for q in ids)}

## What to do

- For each answered question: set its status to `answered` and write the answer into its Answer field, in the human's
  words (shortened only where it says "as recommended": then write out the option the question recommended), followed
  by "({who}, {today})". Keep the question's text.
- Apply each answer where it belongs, as your role card says: the items it changes or settles (for a Change proposal, the
  acceptance criteria, rules and NFRs it affects, with `source: answer:Q-n`; for a Brief, the goals, capabilities,
  non-goals and metrics it settles, with *(proposed)* removed where the answer confirms a proposal; for an Architecture, Test
  design or Plan, the sections, cases or tasks it affects), the Coverage table and the approval checklist if they
  change.
- An answer that raises a new question: add it to Open questions (next free ID), status `open`, with your
  recommendation. Don't guess.
- Change nothing an answer doesn't touch. The artifact stays a draft at version {version}: no new version, no
  Changelog row unless its template asks for one per draft change.
- Questions not answered here stay open.{ux_note}
- Write plain IDs (links are added later), {scope}. Run the artifact's checker yourself and fix what it finds.
  Commit with a message starting "{a.artifact}: answers to {', '.join(ids)}"; don't push.

## Hand-over (end your run with exactly this block)

```
status: done | blocked
applied: [<question IDs you applied>]
new_questions: [<IDs you added>]
needs_ux_step: [<IDs, UX design only>]
notes: <one or two lines>
```
"""
    pfile = write_tmp(packet)
    h = hashlib.sha256(packet.encode('utf-8')).hexdigest()
    if a.dry_run:
        print(packet)
        os.unlink(pfile)
        drop(f'dry run: the {card} agent would get the packet above.', nxt=None)
    try:
        subject = brief_of(ROOT, a.artifact) or a.artifact
    except LookupError:
        subject = a.artifact
    if kind == 'CON':
        subject = 'CON'
    rerun = f'sdlc/run answer {a.artifact}'
    st = {'worktree': wt}
    s = run_agent(st, a.artifact, phase, f'{card}@{card_version(card)}', 'answer', packet=pfile, packet_hash=h,
                  subject=subject, step=f'answer — {a.artifact}', rerun=rerun)
    os.unlink(pfile)
    result = (s or {}).get('result') or ''
    if re.search(r'^\s*status:\s*blocked', result, re.M):
        drop(f'answer — {a.artifact}: the {card} agent is blocked.', found=[result.strip()[-1500:]])
    for attempt in (1, 2):
        if folder:
            stray = _drop_stray(wt, folder)
            if stray:
                print(f"answer: not committed (not artifact files): {', '.join(stray)}", flush=True)
        outside = [l[3:] for l in sh(['git', 'status', '--porcelain'], cwd=wt).stdout.splitlines() if l.strip()]
        outside += sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.splitlines()
        outside = sorted({f for f in outside if f and not (f == rel if kind == 'CON' else f.startswith(folder + '/'))})
        if outside:
            drop(f'nothing: the {card} agent changed files outside {folder or rel} — not merged.', found=outside[:10])
        fails = _artifact_checks(a.artifact, rel, wt)
        still = [q for q in _open_qids(os.path.join(wt, rel)) if q in answers]
        if kind == 'UXD':   # answers that need the canvas stay open on purpose
            ux = re.search(r'needs_ux_step:\s*\[(.*?)\]', result)
            still = [q for q in still if q not in re.findall(r'Q-\d+', ux.group(1) if ux else '')]
        if still:
            fails.append(f"still open after your answers: {', '.join(still)}")
        if not fails:
            break
        if attempt == 2 or not (s or {}).get('session_id'):
            report(f'answer — {a.artifact}: the checks still fail; the change is in {os.path.relpath(wt, ROOT)} (not merged).',
                   found=fails, nxt=f'fix it there and `sdlc/run ship` it, or run `{rerun} …` again', ok=False)
        msg = write_tmp('The checks fail after your change. Fix every failure below, run the checks again, commit, and '
                        'end with the hand-over block.\n\n' + '\n'.join(f'- {f}' for f in fails))
        s = run_agent(st, a.artifact, phase, f'{card}@{card_version(card)}', 'answer-fix', resume=s['session_id'],
                      message=msg, subject=subject, step=f'answer — {a.artifact} (checks)', rerun=rerun)
        os.unlink(msg)
        result = (s or {}).get('result') or result
    sh(['git', 'add', '-A', folder or rel], cwd=wt)
    if sh(['git', 'status', '--porcelain'], cwd=wt).stdout.strip():
        sh(['git', 'commit', '--quiet', '-m', f'{a.artifact}: links and generated view (sdlc/run answer)'], cwd=wt)
    if not sh(['git', 'diff', '--name-only', '--no-renames', f'{REMOTE}/{BASE}...HEAD'], cwd=wt).stdout.strip():
        drop(f'nothing: the {card} agent changed nothing in {a.artifact}.', found=[result.strip()[-800:]])
    ufiles, _ = _usage_entries(wt)
    if ufiles:
        sh(['git', 'add', *ufiles], cwd=wt)
        sh(['git', 'commit', '--quiet', '-m', f'{a.artifact}: usage of the answer run'], cwd=wt)
    sh(['git', 'push', '--quiet', '-u', REMOTE, branch], cwd=wt)
    title = f"Answer {', '.join(ids)} in {a.artifact} v{version}"
    body = write_tmp(f"**{who}** answers {', '.join(ids)} in **{a.artifact}** v{version} (draft); the {card} agent applied "
                     f"them (`sdlc/run answer`). Approval is a separate step.\n\n" +
                     '\n'.join(f'- **{q}:** {answers[q]}' for q in ids) +
                     f"\n\nAgent's hand-over:\n\n```\n{result.strip()[-1500:]}\n```\n")
    cr = plat.open_change_request(branch, BASE, title, body)
    os.unlink(body)
    sha = _finish_bookkeeping(plat, cr, f"{title} (#{cr['number']})", wt, f'answer — {a.artifact}', rerun)
    sh(['git', 'branch', '-D', branch], check=False)
    _reset_usage()
    if sh(['git', 'rev-parse', '--abbrev-ref', 'HEAD']).stdout.strip() == BASE:
        sh(['git', 'pull', '--ff-only', '--quiet', REMOTE, BASE], check=False)
    left = _open_qids(path) if os.path.isfile(path) else []
    report(f"answer — {', '.join(ids)} applied to {a.artifact} v{version} and merged to {BASE} ({sha[:7]}, {cr['url']}).",
           found=([f"still open: {', '.join(left)}"] if left else []) +
                 [f"agent's notes: {m.group(1).strip()}" for m in [re.search(r'^\s*notes:\s*(.+)$', result, re.M)] if m],
           nxt=_answer_next(a.artifact, left), waiting='your next command')


def _answer_next(aid, left=None):
    if left:
        return f'`sdlc/run answer {aid} --answer "{left[0]}: …"` for the rest; then its gate'
    brief = autonomy_for(aid) if aid != 'CON' else None
    gate = f"read it, then `sdlc/run approve {aid}" + (' --agent`' if ai_gate_allowed(aid) else ' --as "Name (role)"`')
    return gate + (f'; then `sdlc/run auto {brief}`' if brief else '')
