"""Validate a Plan against its parent Change proposal, Architecture and Test design.
Usage: check_plan.py <PLAN-NNN.yaml> <CP-NNN.md> <ARCH-NNN.md> <ARCH-NNN.openapi.yaml> <TST-NNN.yaml>
Plan rule 13: no task depends on a higher-numbered task (error), numbers run TASK-1..TASK-n (warning),
and the optional `renumbered` history is well formed.
Plan rule 15: every case retired by this Plan's Change proposal (its AC superseded, Change proposal rule 10) is in the `retires_tests` of one
test task, and `retires_tests` holds only such cases.
Plan rule 14: every test level above unit that a test task writes has a `harness_for` task, and every test task writing
cases at that level depends on it (errors); a plan with no `harness_for` at all, from before the rule, gets a warning.
Plan rule 17: a feature with a UX design lists it in parents, and its agent tasks that build UI components cite it in
`context`; an Architecture with UI components and no UX design gets a warning.
Plan rule 19: in a Plan of a Brief that runs hands-off (sdlc/run.yaml → autonomy), every human task is `when: setup` (depends on
no agent task, has its runbook) or `when: final` (no agent task depends on it, in the last milestone), so the agents never wait
for a person once they have started. Its agent tasks say `review: two_ai` where a human would review (Review rule 6).
Exit code 1 on any error."""
import os, re, sys, yaml
from sdlc_lib import FIRST_TASK, REVIEW_MODES, effective_review, brief_pace, run_mode, find_root, load_scope, matches, overlaps, context_form_ok, retired_cases
plan_p, spec_p, des_p, api_p, tst_p = sys.argv[1:6]
plan = yaml.safe_load(open(plan_p)); S, D = open(spec_p).read(), open(des_p).read()
api = yaml.safe_load(open(api_p)); tst = yaml.safe_load(open(tst_p))
sid = re.search(r'^id: (\S+)', S, re.M).group(1)
acs = {f'{sid}/{a}' for a in re.findall(r'<a id="[^"]+"></a>\*\*(US-\d+\.AC-\d+)\*\*', S)}
brs = {f'{sid}/{b}' for b in re.findall(r'<a id="br-\d+"></a>(BR-\d+)', S)}
nfrs = {f'{sid}/{n}' for n in re.findall(r'<a id="nfr-\d+"></a>(NFR-\d+)', S)}
ops = {op['operationId'] for p in api['paths'].values() for op in p.values() if isinstance(op, dict) and 'operationId' in op}
aps = set(re.findall(r'<a id="ap-\d+"></a>(AP-\d+)', D)); comps = set(re.findall(r'<a id="comp-\d+"></a>(COMP-\d+)', D))
decs = set(re.findall(r'<a id="d-\d+"></a>(D-\d+)', D))
cases = {c['id']: c for c in tst['test_cases']}
num = lambda x: int(x.split('-')[1])
tasks = {t['id']: t for t in plan['tasks']}; ms = {m['id']: i for i, m in enumerate(plan['milestones'])}
err, warn, fwd = [], [], False; used = {k: set() for k in ['ac', 'op', 'ap', 'br', 'nfr', 'comp']}
parents = {p['id']: p['version'] for p in plan['parents']}
for art, text in [(re.search(r'^id: (\S+)', D, re.M).group(1), D), (tst['id'], None)]:
    if art not in parents: err.append(f'parents missing {art}')
# dependency closure (who depends on whom, transitively)
def ancestors(n, seen=None):
    seen = set() if seen is None else seen
    for d in tasks[n]['depends_on']:
        if d in tasks and d not in seen: seen.add(d); ancestors(d, seen)
    return seen
dependents = {n: {m for m in tasks if n in ancestors(m)} for n in tasks}
impl_of, writer_of = {}, {}
plan_root = find_root(os.path.dirname(os.path.abspath(plan_p)))
SIZES = ('S', 'M')   # Plan rule 6: L only where no human reviews it and the PM chose the fast pace
if run_mode(plan_root, plan['id']) == 'hands_off' and (brief_pace(plan_root, plan['id']) == 'fast' or plan.get('status') == 'approved'):
    SIZES += ('L',)      # an approved Plan keeps its tasks when the PM changes the pace later
for t in plan['tasks']:
    i = t['implements']; tid = t['id']
    used['ac'] |= set(t['covers']); used['op'] |= set(i['operations']); used['ap'] |= set(i['access_patterns'])
    used['br'] |= set(i['rules']); used['nfr'] |= set(t['verifies_nfr']); used['comp'] |= set(t['components'])
    if not (t['covers'] or any(i.values()) or t['verifies_nfr'] or t.get('tests') or t.get('writes_tests')
            or t.get('harness_for') or t.get('retires_tests')): err.append(f'orphan {tid}')
    if t['size'] not in SIZES or t['executor'] not in ('agent', 'human'): err.append(f'size/executor {tid}')
    for ref, pool, name in [(t['covers'], acs, 'AC'), (i['operations'], ops, 'op'), (i['access_patterns'], aps, 'AP'),
                            (i['rules'], brs, 'BR'), (i['decisions'], decs, 'D'), (t['verifies_nfr'], nfrs, 'NFR'),
                            (t['components'], comps, 'COMP'), (t.get('tests', []) + t.get('writes_tests', []), cases, 'case')]:
        err += [f'{tid}: unknown {name} {r}' for r in ref if r not in pool]
    for c in t.get('tests', []):
        if c in impl_of: err.append(f'{c}: assigned to both {impl_of[c]} and {tid}')
        impl_of[c] = tid
    for c in t.get('writes_tests', []):
        if c in writer_of: err.append(f'{c}: written by both {writer_of[c]} and {tid}')
        writer_of[c] = tid
    for d in t['depends_on']:
        if d not in tasks: err.append(f'{tid}: unknown dep {d}')
        elif ms[tasks[d]['milestone']] > ms[t['milestone']]: err.append(f'{tid}: depends on later milestone {d}')
        elif num(d) > num(tid): err.append(f'{tid}: depends on {d}, which has a higher number'); fwd = True
if sorted(map(num, tasks)) != list(range(1, len(tasks) + 1)):   # Plan rule 13: TASK-1..TASK-n, no gaps
    warn.append(f'task numbers are not TASK-1 … TASK-{len(tasks)} without gaps')
ren = plan.get('renumbered')   # Plan rule 13: renumbering history, old → new per plan version
if ren is not None and not isinstance(ren, list): err.append('renumbered must be a list'); ren = []
last = 0
for r in ren or []:
    mp, v = (r.get('map'), r.get('plan_version')) if isinstance(r, dict) else (None, None)
    if not isinstance(v, int) or not isinstance(mp, dict) or not last < v <= plan['version']:
        err.append(f'renumbered: each entry needs a plan_version (rising, ≤ {plan["version"]}) and a map: {r}'); continue
    last = v; ids = list(mp) + list(mp.values())
    if not all(isinstance(x, str) and re.fullmatch(r'TASK-\d+', x) for x in ids): err.append(f'renumbered v{v}: ids must be TASK-n'); continue
    if len(set(mp.values())) != len(mp) or set(mp) != set(mp.values()) or any(k == x for k, x in mp.items()):
        err.append(f'renumbered v{v}: the map must be a permutation of the renumbered tasks (old → new, each changed)')
    if v == plan['version']:
        err += [f'renumbered v{v}: {x} is not a task of this plan' for x in sorted(set(ids) - set(tasks))]
if ren:   # references must use the current numbers
    err += [f"{q['id']}: affects {x}, not a task of this plan" for q in plan.get('open_questions') or []
            for x in q.get('affects') or [] if x not in tasks]
if any('may_change' in t for t in plan['tasks']):   # extra paths a task may change (conventions: Task execution)
    scope = load_scope(find_root(os.path.dirname(os.path.abspath(plan_p))))
    if not scope: err.append('may_change used but sdlc/scope.yaml does not exist')
    for t in [t for t in plan['tasks'] if 'may_change' in t and scope]:
        mc, tid = t['may_change'], t['id']; comps_ = scope.get('components', {})
        if not isinstance(mc, list) or not all(isinstance(g, str) for g in mc): err.append(f'{tid}: may_change must be a list of strings'); continue
        owned = [g for v in comps_.values() for g in (v or {}).get('paths', [])] + scope.get('shared_paths', [])
        mine = [g for c in t['components'] for g in (comps_.get(c) or {}).get('paths', [])]
        for g in mc:
            if overlaps(g, scope.get('protected', []) + [scope.get('acceptance_tests', 'tests/acceptance/**')]):
                err.append(f'{tid}: may_change {g} matches a protected or acceptance-test path')
            elif not matches(g, owned): err.append(f'{tid}: may_change {g} is not owned by any component or shared_path in sdlc/scope.yaml')
            elif matches(g, mine): warn.append(f'{tid}: may_change {g} is already covered by its components')
# Plan rule 15: retire the tests of superseded acceptance criteria
retired = retired_cases(find_root(os.path.dirname(os.path.abspath(plan_p))), by_proposal=sid)
retirer = {}
for t in plan['tasks']:
    for c in t.get('retires_tests') or []:
        if t['type'] != 'test': err.append(f"{t['id']}: retires_tests on a {t['type']} task; only a test task retires tests")
        if c not in retired: err.append(f"{t['id']}: retires {c}, which {sid} doesn't retire (no AC of it supersedes {c}'s)")
        if c in retirer: err.append(f"{c}: retired by both {retirer[c]} and {t['id']}")
        retirer[c] = t['id']
err += [f'{c}: retired by {retired[c]} but no task has it in retires_tests (Plan rule 15)' for c in sorted(retired) if c not in retirer]
# Plan rule 16: every human task has a runbook that names what it produces
runbooks = os.path.join(os.path.dirname(os.path.abspath(plan_p)), 'runbooks')
warn += [f"{t['id']}: human task with no runbook runbooks/{t['id']}.md (Plan rule 16): its steps and an Outputs table "
         f"with the exact names of what it produces" for t in plan['tasks']
         if t['executor'] == 'human' and not os.path.isfile(os.path.join(runbooks, f"{t['id']}.md"))]
# Plan rule 18: no launch in a Plan; releasing is its own step (L-060). A warning: it reads words, and older Plans have them
LAUNCH = re.compile(r'\b(submit\w*|launch\w*|go(es)? live|live (in|on) (the|both)|promot\w+ .*production|store listings?)\b', re.I)
for m in plan.get('milestones') or []:
    if LAUNCH.search(f"{m.get('name', '')} {m.get('goal', '')}") or re.search(r'\bstore (release|launch)', m.get('name', ''), re.I):
        warn.append(f"{m['id']} ({m.get('name')}) looks like a store release or launch: a Plan ends at acceptance; "
                    f"releasing is its own step, `sdlc/run release`, when the PM decides (Plan rule 18)")
for t in plan['tasks']:
    words = ' '.join([t.get('title') or ''] + [str(d) for d in t.get('definition_of_done') or []])
    if t.get('type') == 'release' and LAUNCH.search(words):
        warn.append(f"{t['id']} ({t.get('title')}) looks like a launch: submitting to the stores, store listings and "
                    f"production rollout are the release step's (`sdlc/run release`), not a Plan task (Plan rule 18)")
# Plan rule 19: in a hands-off run, human work is done before the agents start or after they have finished
for t in plan['tasks']:
    if t.get('when') not in (None, 'setup', 'final'): err.append(f"{t['id']}: when must be setup or final (Plan rule 19)")
    elif t.get('when') and t['executor'] != 'human': err.append(f"{t['id']}: when is for human tasks only (Plan rule 19)")
    if t.get('verify') and (t['executor'] != 'human' or not all(isinstance(c, str) for c in t['verify'])):
        err.append(f"{t['id']}: verify is a human task's list of commands (Plan rule 19)")
    if t.get('review') not in (None, *REVIEW_MODES):
        err.append(f"{t['id']}: review must be one of {', '.join(REVIEW_MODES)} (Review rule 6)")
if run_mode(plan_root, plan['id']) == 'hands_off':
    human = {t['id']: t.get('when') for t in plan['tasks'] if t['executor'] == 'human'}
    last_ms = plan['milestones'][-1]['id']
    for t in plan['tasks']:
        tid, deps = t['id'], [d for d in t['depends_on'] if d in tasks]
        if tid not in human:
            err += [f'{tid}: an agent task depends on {d}, a human task that is not setup (Plan rule 19)' for d in deps
                    if d in human and human[d] != 'setup']
            mode, why = effective_review(plan, t, load_scope(plan_root))
            if mode == 'human':   # nobody would do it: the label says who really reviews the task
                err.append(f"{tid}: its review is human ({why}), but no human reviews a task of a hands-off Plan: set "
                           f"`review: {'ai' if why.startswith(FIRST_TASK) else 'two_ai'}` (Plan rule 19)")
            if t['type'] == 'release':
                err.append(f'{tid}: a release task in a hands-off Plan: agents never touch prod or a store (Plan rule 19)')
            if re.search(r'\b(to|in|on|against) (the )?prod(uction)?\b', f"{t['title']} {' '.join(map(str, t.get('definition_of_done') or []))}", re.I):
                warn.append(f'{tid}: names production; agents never touch prod: move that check to a final human task (Plan rule 19)')
            continue
        if not human[tid]:
            err.append(f'{tid}: a human task needs `when: setup` or `when: final` (Plan rule 19)')
        elif human[tid] == 'setup':
            err += [f'{tid}: a setup task depends on {d}, which is not setup (Plan rule 19)' for d in deps if human.get(d) != 'setup']
            if not t.get('verify'):
                warn.append(f'{tid}: no `verify` command shows that its outputs exist (Plan rule 19)')
        elif t['milestone'] != last_ms:
            err.append(f'{tid}: a final task belongs to the last milestone, {last_ms} (Plan rule 19)')
        if not os.path.isfile(os.path.join(runbooks, f'{tid}.md')):
            err.append(f'{tid}: no runbook runbooks/{tid}.md: the person does it without an agent to ask (Plan rule 19)')
# Plan rule 14: harness first
levels = set((tst.get('strategy') or {}).get('levels') or {})
harness = {t['id']: set(t.get('harness_for') or []) for t in plan['tasks'] if t.get('harness_for')}
for tid, ls in harness.items():
    err += [f'{tid}: harness_for {l} is not a level of {tst["id"]}' for l in sorted(ls - levels)]
written = {}   # level -> test tasks writing cases at it
for t in plan['tasks']:
    for c in t.get('writes_tests', []):
        if c in cases and cases[c]['level'] not in ('unit', 'manual'):
            written.setdefault(cases[c]['level'], set()).add(t['id'])
if not harness:
    if written:
        warn.append(f"no task has harness_for (Plan rule 14): levels {', '.join(sorted(written))} have no harness task")
else:
    for lvl, writers in sorted(written.items()):
        owners = {h for h, ls in harness.items() if lvl in ls}
        if not owners:
            err.append(f'level {lvl}: no task has harness_for: [{lvl}] (Plan rule 14)')
            continue
        for w in sorted(writers, key=num):
            if w not in owners and not owners & ancestors(w):
                err.append(f"{w} writes {lvl} cases but doesn't depend on its harness task ({', '.join(sorted(owners, key=num))})")
for c, cs in cases.items():
    if c not in impl_of: err.append(f'{c}: not assigned to an implementing task')
    if cs['level'] != 'unit':
        if c not in writer_of: err.append(f'{c}: no test task writes it')
        elif c in impl_of and writer_of[c] not in ancestors(impl_of[c]): err.append(f'{impl_of[c]} must depend on {writer_of[c]} (writes {c})')
    elif c in writer_of: err.append(f'{c}: unit case should be written by its implementing task')
for t in plan['tasks']:   # rule 7: every covered AC is proven here or in a dependent task
    for ac in t['covers']:
        owners = {impl_of[c] for c, cs in cases.items() if cs['verifies'][0] == ac and c in impl_of}
        if not owners & ({t['id']} | dependents[t['id']]): err.append(f"{t['id']}: covers {ac} but no case for it is proven here or later")
for name, pool in [('ac', acs), ('op', ops), ('ap', aps), ('br', brs), ('nfr', nfrs), ('comp', comps)]:
    err += [f'not covered: {x}' for x in sorted(pool - used[name])]
# context entries build_context.py can't resolve stop the task at S1 (PLAN-001/TASK-17 in v11-v14)
for t in tasks.values():
    err += [f"{t['id']}: context {c!r} has no form build_context.py resolves (sdlc_lib.CONTEXT_FORMS)"
            for c in t.get('context') or [] if not context_form_ok(c)]
state = {}
def visit(n, path):
    if state.get(n) == 1: err.append('cycle: ' + ' → '.join(path + [n])); return
    if state.get(n) == 2: return
    state[n] = 1
    for d in tasks[n]['depends_on']:
        if d in tasks: visit(d, path + [n])
    state[n] = 2
for n in tasks: visit(n, [])
if plan['status'] == 'approved':
    err += [f"open question {q['id']}" for q in plan.get('open_questions', []) if q['status'] == 'open']
# Plan rule 17 (L-029): a feature with screens has an approved UX design; its Plan lists it in parents, and every agent task
# that builds a UI component cites it (a UXD section or its theme file) in `context`. A Plan from before the UX step whose
# Architecture has UI components and no UX design gets a warning.
dfm = re.match(r'---\n(.*?)\n---\n', D, re.S)
ui = set((yaml.safe_load(dfm.group(1)) or {}).get('ui_components') or []) if dfm else set()
fdir = os.path.dirname(os.path.abspath(plan_p))
uxds = []
for f in sorted(os.listdir(fdir)):
    m = re.fullmatch(r'(UXD-\d+)\.md', f)
    if m:
        ut = open(os.path.join(fdir, f), encoding='utf-8').read()
        um = re.match(r'---\n(.*?)\n---\n', ut, re.S)
        ufm = yaml.safe_load(um.group(1)) if um else {}
        if any(p.get('id') == sid for p in ufm.get('parents') or []):
            uxds.append((m.group(1), ufm))
has_screens = bool(ui) or bool(re.search(r'^### 3\.2 Screen (texts|labels)\b', D, re.M))   # older Architectures: §3.2 only
if has_screens and not uxds:
    warn.append(f"the Architecture has screens ({', '.join(sorted(ui)) or '§3.2 Screen texts'}) but {sid} has no UX design "
                f"(Plan rule 17): how the screens look is left to the coding agents (L-020)")
for uid, ufm in uxds:
    if uid not in parents:
        err.append(f'parents missing {uid} (the UX design of {sid}, Plan rule 17)')
    elif parents[uid] != ufm.get('version') or ufm.get('status') != 'approved':
        err.append(f"parent {uid} v{parents[uid]} is not its approved version (it is v{ufm.get('version')}, {ufm.get('status')})")
    for t in plan['tasks']:
        if t['executor'] == 'agent' and set(t['components']) & ui and not t.get('writes_tests') and \
                not any(str(c).startswith(uid) for c in t.get('context') or []):
            err.append(f"{t['id']}: builds {', '.join(sorted(set(t['components']) & ui))} but its context cites no {uid} section or theme")
print(f"{len(tasks)} tasks ({sum(t['executor'] == 'human' for t in tasks.values())} human, "
      f"{sum(bool(t.get('writes_tests')) for t in tasks.values())} test-writing); cases assigned {len(impl_of)}/{len(cases)}; "
      f"ACs {len(used['ac'] & acs)}/{len(acs)}, ops {len(used['op'] & ops)}/{len(ops)}, APs {len(used['ap'] & aps)}/{len(aps)}, "
      f"BRs {len(used['br'] & brs)}/{len(brs)}, NFRs {len(used['nfr'] & nfrs)}/{len(nfrs)}, COMPs {len(used['comp'] & comps)}/{len(comps)}")
if fwd: err.append('to fix: renumber the tasks in run order (TASK-1 first, by wave, then milestone) in a new plan version, '
                   'and append {plan_version, map: {old: new}} to `renumbered` (conventions: Plan rule 13)')
for w in warn: print(f'warning: {w}')
print('\n'.join(err) if err else 'plan checks passed')
sys.exit(1 if err else 0)
