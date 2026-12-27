"""Report a Brief's usage (conventions: Usage rule 7).
Usage: usage_report.py <BRF-NNN | product> [--root <repo>] [--format md|yaml]
Totals per phase (runs, tokens, cost per unit, agent time, human minutes), per milestone and per task for
implementation and review, review rounds, and the phases that were not measured. Task subjects keep the number
they were logged under; per task they are grouped under the current number through the plan's `renumbered` maps
(Plan rule 13: a renumbering applies to entries logged before its commit reached the checked-out branch). Costs in different units are
never added together. Checks every entry: valid fields (an entry without them is left out of the totals), and
its subject really belongs to this Brief.
Exit code 1 if any entry is invalid or misfiled."""
import argparse, datetime, os, re, sys, yaml
from collections import defaultdict
from sdlc_lib import brief_of, find_root, find_artifact, PHASES, map_task_id, renumberings, renumbering_commits
from usage_log import validate, ledger_path


def fmt_cost(costs):
    return ', '.join(f'{v:.2f} {u}' for u, v in sorted(costs.items())) or '—'


def task_mapper(root):
    """current_task(subject, at): PLAN-NNN/TASK-n as logged at `at` -> PLAN-NNN/TASK-m under the plan's current numbering."""
    plans = {}

    def current_task(subject, at):
        plan_id, tid = subject.split('/')
        if plan_id not in plans:
            try:
                pp = find_artifact(root, plan_id)
                pl = yaml.safe_load(open(pp, encoding='utf-8'))
                plans[plan_id] = (pl, renumbering_commits(root, pp, pl) if renumberings(pl) else {})
            except LookupError:
                plans[plan_id] = None
        if not plans[plan_id]:
            return subject
        pl, commits = plans[plan_id]
        t = datetime.datetime.fromisoformat(str(at).replace('Z', '+00:00')).timestamp() if at else 0
        vs = {r['plan_version'] for r in renumberings(pl) if r['plan_version'] not in commits or t < commits[r['plan_version']][1]}
        return f'{plan_id}/{map_task_id(pl, tid, vs)}'
    return current_task


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('brief'); ap.add_argument('--root'); ap.add_argument('--format', choices=('md', 'yaml'), default='md')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    brief = None if a.brief == 'product' else a.brief
    p = ledger_path(root, brief)
    if not os.path.isfile(p):
        sys.exit(f'error: no ledger at {os.path.relpath(p, root)}')
    led = yaml.safe_load(open(p, encoding='utf-8')) or {}
    entries = led.get('entries') or []
    err = []

    def blank():
        return {'runs': 0, 'input': 0, 'output': 0, 'cache_read': 0, 'cache_write': 0, 'cost': defaultdict(float),
                'agent_s': 0, 'human_min': 0.0, 'failed': 0}
    by_phase = defaultdict(blank); by_task = defaultdict(blank); total = blank()
    rounds = defaultdict(int)
    owners = {}
    current_task = task_mapper(root)

    for i, e in enumerate(entries, 1):
        where = f"entry {i} ({e.get('phase')}, {e.get('subject')})"
        if e.get('kind') not in ('agent', 'human'):
            err.append(f'{where}: kind must be agent or human'); continue
        wrong = validate(e)
        if wrong:   # named, and left out of the totals
            err += [f'{where}: {x}' for x in wrong]; continue
        try:
            subject = str(e['subject'])
            if subject not in owners:   # a task has many entries, and following its parents reads whole Plans
                owners[subject] = brief_of(root, subject)
            owner = owners[subject]
            if owner != brief:
                err.append(f"{where}: belongs to {owner or 'product'}, not {brief or 'product'}")
        except LookupError as ex:
            err.append(f'{where}: {ex}')
        buckets = [by_phase[e.get('phase')], total]
        m = re.fullmatch(r'(PLAN-\d+/TASK-\d+)', str(e.get('subject', '')).split()[0])
        if m:
            key = current_task(m.group(1), e.get('at'))
            buckets.append(by_task[key])
            if e.get('phase') == 'review' and e.get('round'):
                rounds[key] = max(rounds[key], e['round'])
        for b in buckets:
            if e['kind'] == 'agent':
                b['runs'] += 1
                for u in (e.get('models') or {}).values():
                    for k in ('input', 'output', 'cache_read', 'cache_write'):
                        b[k] += int(u.get(k) or 0)
                b['cost'][e.get('unit')] += float(e.get('cost') or 0)
                b['agent_s'] += int(e.get('duration_s') or 0)
                b['failed'] += e.get('outcome') != 'done'
            else:
                b['human_min'] += float(e.get('minutes') or 0)

    # milestones, from the plans the tasks belong to
    by_ms = defaultdict(blank)
    for task, b in by_task.items():
        plan_id, tid = task.split('/')
        try:
            plan = yaml.safe_load(open(find_artifact(root, plan_id), encoding='utf-8'))
            ms = next((t['milestone'] for t in plan['tasks'] if t['id'] == tid), '?')
        except LookupError:
            ms = '?'
        tgt = by_ms[f'{plan_id}/{ms}']
        for k in ('runs', 'input', 'output', 'cache_read', 'cache_write', 'agent_s', 'human_min', 'failed'):
            tgt[k] += b[k]
        for u, v in b['cost'].items():
            tgt['cost'][u] += v

    def row(name, b):
        return (f"| {name} | {b['runs']} | {b['input']:,} | {b['output']:,} | {b['cache_read']:,} | "
                f"{fmt_cost(b['cost'])} | {b['agent_s'] / 60:.0f} | {b['human_min']:.0f} |")

    def plain(b):
        return {'runs': b['runs'], 'failed_runs': b['failed'],
                'tokens': {k: b[k] for k in ('input', 'output', 'cache_read', 'cache_write')},
                'cost': {u: round(v, 4) for u, v in sorted(b['cost'].items())},
                'agent_minutes': round(b['agent_s'] / 60, 1), 'human_minutes': round(b['human_min'], 1)}

    nm = led.get('not_measured') or []
    if a.format == 'yaml':
        out = {'brief': brief or 'product', 'not_measured': nm, 'total': plain(total),
               'phases': {ph: plain(by_phase[ph]) for ph in PHASES if ph in by_phase},
               'milestones': {k: plain(v) for k, v in sorted(by_ms.items())},
               'review_rounds': dict(sorted(rounds.items()))}
        print(yaml.safe_dump(out, sort_keys=False, allow_unicode=True).rstrip())
    else:
        head = '| {} | Runs | Input tok | Output tok | Cache read | Cost | Agent min | Human min |\n|---|---|---|---|---|---|---|---|'
        print(f"# Usage — {brief or 'product'}{': ' + led['title'] if led.get('title') else ''}\n")
        print(f"{len(entries)} entries. Costs are totalled per unit, never across units.\n")
        if nm:
            print(f"**Not measured** (done before logging started): {', '.join(nm)}\n")
        print('## By phase\n'); print(head.format('Phase'))
        for ph in PHASES:
            if ph in by_phase:
                print(row(ph, by_phase[ph]))
        print(row('**Total**', total))
        if by_ms:
            print('\n## Implementation and review by milestone\n'); print(head.format('Milestone'))
            for k in sorted(by_ms):
                print(row(k, by_ms[k]))
        if by_task:
            print('\n## By task\n'); print(head.format('Task'))
            for k in sorted(by_task, key=lambda x: (x.split('/')[0], int(x.split('-')[-1]))):
                print(row(k + (f' (r{rounds[k]})' if rounds.get(k) else ''), by_task[k]))
    if err:
        print('\n'.join(['', 'Errors:'] + err), file=sys.stderr)
    sys.exit(1 if err else 0)


if __name__ == '__main__':
    main()
