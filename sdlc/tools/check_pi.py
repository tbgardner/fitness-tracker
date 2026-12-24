"""Validate a PI record (conventions: PI) against the constitution, the Briefs and the Plans it names.
Usage: check_pi.py <sdlc/pi/PI-NNN.yaml>
Checks: the constitution says `cadence: pi`; sprints SPR-1..n in order without overlap; capacity and release;
objectives, Briefs and milestones resolve; every milestone of the record is scheduled exactly once, in an objective
whose Briefs include the milestone's Brief, and no earlier than the milestones before it in its Plan; one-sprint
lookahead (a Brief made ready by SPR-k has no milestone before SPR-k+1; at approval every SPR-1 milestone is in an
approved Plan); dependencies, risks, open questions and approvals. Exit code 1 on any error."""
import datetime, os, re, sys, yaml
from sdlc_lib import find_root, find_artifact, front_matter, brief_of, artifact_meta

pi_p = sys.argv[1]
pi = yaml.safe_load(open(pi_p, encoding='utf-8')) or {}
root = find_root(os.path.dirname(os.path.abspath(pi_p)))
err, warn = [], []
num = lambda x: int(str(x).split('-')[1])

# ---------------------------------------------------------------- header
if not re.fullmatch(r'PI-\d{3}', str(pi.get('id', ''))): err.append(f"id must be PI-NNN: {pi.get('id')!r}")
elif os.path.splitext(os.path.basename(pi_p))[0] != pi['id']: err.append(f"file name must be {pi['id']}.yaml")
if pi.get('type') != 'pi': err.append('type must be pi')
if not isinstance(pi.get('version'), int) or pi['version'] < 1: err.append('version must be a whole number ≥ 1')
status = pi.get('status')
if status not in ('draft', 'in_review', 'approved', 'superseded'): err.append(f'unknown status {status!r}')
if pi.get('release') not in ('per_milestone', 'per_pi'): err.append('release must be per_milestone or per_pi')

# ---------------------------------------------------------------- constitution (CON rule 5)
con_p = os.path.join(root, 'sdlc', 'constitution.md')
con = front_matter(open(con_p, encoding='utf-8').read()) if os.path.isfile(con_p) else None
con_parent = next((p for p in pi.get('parents') or [] if p.get('id') == 'CON'), None)
if con is None:
    err.append('sdlc/constitution.md not found: PI mode is set there (cadence: pi)')
else:
    if con.get('cadence', 'flow') != 'pi':
        err.append(f"the constitution says cadence: {con.get('cadence', 'flow')}; a PI record needs cadence: pi")
    if not con_parent: err.append('parents must list CON with the version that sets cadence: pi')
    elif con_parent.get('version') != con.get('version'):
        err.append(f"parents: CON v{con_parent.get('version')}, but the constitution is v{con.get('version')}")
    if status == 'approved' and con.get('status') != 'approved': err.append('the constitution is not approved')

# ---------------------------------------------------------------- sprints and capacity
sprints = pi.get('sprints') or []
order = {}
if not sprints: err.append('no sprints')
prev_end = None
for i, s in enumerate(sprints, 1):
    sid, a, b = s.get('id'), s.get('start'), s.get('end')
    if sid != f'SPR-{i}': err.append(f'sprint {i} must be SPR-{i}, not {sid}')
    order[sid] = i
    if not isinstance(a, datetime.date) or not isinstance(b, datetime.date):
        err.append(f'{sid}: start and end must be dates (YYYY-MM-DD)'); continue
    if a > b: err.append(f'{sid}: starts after it ends')
    if prev_end and a <= prev_end: err.append(f'{sid}: starts on or before the previous sprint ends')
    prev_end = b
last = len(sprints)
cap = pi.get('capacity') or {}
for role in ('pm', 'tech_lead'):
    if not isinstance(cap.get(role), (int, float)) or cap[role] <= 0:
        err.append(f'capacity.{role}: gate hours per sprint, a number > 0')
err += [f'capacity.{r}: a number ≥ 0' for r, v in cap.items() if not isinstance(v, (int, float)) or v < 0]

def sprint_ok(ref, where):
    if ref not in order: err.append(f'{where}: unknown sprint {ref}'); return False
    return True

# ---------------------------------------------------------------- objectives, Briefs, milestones
plans, plan_brief, brief_ok = {}, {}, {}

def load_plan(pid):
    if pid not in plans:
        try:
            try:
                plans[pid] = yaml.safe_load(open(find_artifact(root, pid), encoding='utf-8'))
            except LookupError:   # retired (L-063): the register keeps its milestones
                m = artifact_meta(root, pid)
                plans[pid] = {'id': pid, 'version': m.get('version'), 'status': m.get('status'), 'tasks': [],
                              'milestones': [{'id': x} for x in m.get('milestones') or []]}
            plan_brief[pid] = brief_of(root, pid)
        except (LookupError, OSError) as e:
            plans[pid] = None; err.append(f'{pid}: {e}')
    return plans[pid]

def brief_exists(bid):
    if bid not in brief_ok:
        try: artifact_meta(root, bid); brief_ok[bid] = True
        except LookupError as e: brief_ok[bid] = False; err.append(str(e))
    return brief_ok[bid]

objs, seen_ms, ms_obj = pi.get('objectives') or [], set(), {}
if not objs: err.append('no objectives')
for i, o in enumerate(objs, 1):
    oid = o.get('id')
    if oid != f'OBJ-{i}': err.append(f'objective {i} must be OBJ-{i}, not {oid}')
    if not str(o.get('text') or '').strip(): err.append(f'{oid}: text is empty')
    bv = o.get('business_value')
    if not isinstance(bv, int) or not 1 <= bv <= 10: err.append(f'{oid}: business_value must be 1–10')
    if not isinstance(o.get('committed'), bool): err.append(f'{oid}: committed must be true or false')
    briefs = o.get('briefs') or []
    if not briefs: err.append(f'{oid}: no briefs')
    for b in briefs:
        if not re.fullmatch(r'BRF-\d{3}', str(b)): err.append(f'{oid}: not a Brief id: {b}')
        else: brief_exists(b)
    for m in o.get('milestones') or []:
        mm = re.fullmatch(r'(PLAN-\d{3})/(MS-\d+)', str(m))
        if not mm: err.append(f'{oid}: milestone must be PLAN-NNN/MS-n: {m}'); continue
        if m in seen_ms: err.append(f'{m}: in more than one objective'); continue
        seen_ms.add(m); ms_obj[m] = o
        plan = load_plan(mm.group(1))
        if plan is None: continue
        if mm.group(2) not in [x['id'] for x in plan.get('milestones') or []]:
            err.append(f'{oid}: {m} is not a milestone of {mm.group(1)} v{plan.get("version")}')
        elif plan_brief.get(mm.group(1)) not in briefs:
            err.append(f'{oid}: {m} belongs to {plan_brief.get(mm.group(1))}, which is not in its briefs')

# ---------------------------------------------------------------- schedule
sched = pi.get('schedule') or {}
ms_sprint = {}
for e in sched.get('milestones') or []:
    m, s = e.get('milestone'), e.get('sprint')
    if m in ms_sprint: err.append(f'{m}: scheduled more than once'); continue
    if m not in seen_ms: err.append(f'{m}: scheduled but in no objective'); continue
    if sprint_ok(s, m): ms_sprint[m] = order[s]
err += [f'{m}: in {ms_obj[m]["id"]} but not scheduled' for m in sorted(seen_ms - set(ms_sprint))]

for pid, plan in plans.items():   # Plan rule 5: a milestone is never scheduled before an earlier one of its Plan
    if not plan: continue
    latest = (0, None)
    for x in plan.get('milestones') or []:
        k = ms_sprint.get(f'{pid}/{x["id"]}')
        if k is None: continue
        if k < latest[0]: err.append(f'{pid}/{x["id"]}: scheduled in SPR-{k}, before {latest[1]} (SPR-{latest[0]})')
        else: latest = (k, f'{pid}/{x["id"]}')

ready = {}
for e in sched.get('briefs_ready') or []:
    b, s = e.get('brief'), e.get('by')
    if b in ready: err.append(f'{b}: in briefs_ready more than once'); continue
    if not any(b in (o.get('briefs') or []) for o in objs): err.append(f'{b}: in briefs_ready but in no objective'); continue
    if sprint_ok(s, b):
        ready[b] = order[s]
        if order[s] == last: warn.append(f'{b}: ready by the last sprint, so none of its work fits in this PI')

for m, k in ms_sprint.items():    # one-sprint lookahead
    b = plan_brief.get(m.split('/')[0])
    if b in ready and k <= ready[b]:
        err.append(f'{m}: scheduled in SPR-{k}, but {b} is only ready by the end of SPR-{ready[b]} (lookahead: SPR-{ready[b] + 1} at the earliest)')

for o in objs:                    # every Brief of a committed objective has work in this PI
    if not o.get('committed'): continue
    for b in o.get('briefs') or []:
        has_ms = any(plan_brief.get(m.split('/')[0]) == b for m in ms_sprint)
        if not has_ms and b not in ready:
            err.append(f"{o.get('id')}: {b} has no scheduled milestone and no briefs_ready entry")

# ---------------------------------------------------------------- dependencies, risks, questions
for i, d in enumerate(pi.get('dependencies') or [], 1):
    did = d.get('id')
    if did != f'DEP-{i}': err.append(f'dependency {i} must be DEP-{i}, not {did}')
    if not str(d.get('text') or '').strip() or not str(d.get('owner') or '').strip(): err.append(f'{did}: text and owner are required')
    sprint_ok(d.get('needed_by'), did)
    if d.get('status') not in ('open', 'done'): err.append(f'{did}: status must be open or done')
for i, r in enumerate(pi.get('risks') or [], 1):
    rid = r.get('id')
    if rid != f'R-{i}': err.append(f'risk {i} must be R-{i}, not {rid}')
    if not str(r.get('text') or '').strip() or not str(r.get('owner') or '').strip(): err.append(f'{rid}: text and owner are required')
    if r.get('status') not in ('resolved', 'owned', 'accepted', 'mitigated'):
        err.append(f'{rid}: status must be resolved, owned, accepted or mitigated')

# ---------------------------------------------------------------- approval
if status == 'approved':
    err += [f"open question {q.get('id')}" for q in pi.get('open_questions') or [] if q.get('status') == 'open']
    roles = {a.get('role') for a in pi.get('approved_by') or [] if a.get('name') and a.get('date')}
    err += [f'approved_by: no {r} approval (name, role, date)' for r in ('pm', 'tech_lead') if r not in roles]
    for m, k in ms_sprint.items():   # lookahead for SPR-1: its Plans are approved at PI planning
        p = plans.get(m.split('/')[0])
        if k == 1 and p and p.get('status') != 'approved':
            err.append(f'{m}: in SPR-1, but {p["id"]} is not approved (SPR-1 work is ready at PI planning)')

committed = [o for o in objs if o.get('committed')]
print(f"{pi.get('id')} v{pi.get('version')}: {len(sprints)} sprints, {len(objs)} objectives ({len(committed)} committed), "
      f"{len(ms_sprint)} milestones scheduled, {len(ready)} Briefs to make ready, release {pi.get('release')}")
for w in warn: print(f'warning: {w}')
print('\n'.join(err) if err else 'pi checks passed')
sys.exit(1 if err else 0)
