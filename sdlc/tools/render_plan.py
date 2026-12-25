"""Render a readable Markdown view of a PLAN-NNN.yaml. Usage: render_plan.py <PLAN-NNN.yaml>
Writes <PLAN-NNN>.view.md next to it. The view is generated: never edit it by hand."""
import sys, os, yaml
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sdlc_lib import effective_review
src = sys.argv[1]
p = yaml.safe_load(open(src))
tasks = {t['id']: t for t in p['tasks']}

# waves: a task's wave = 1 + highest wave among its dependencies (tasks in one wave can run in parallel)
wave = {}
def w(n):
    if n not in wave:
        wave[n] = 1 + max((w(d) for d in tasks[n]['depends_on']), default=0)
    return wave[n]
for n in tasks: w(n)

out = [f"# {p['id']} v{p['version']} — {p['title']}", '',
       f"> Generated from `{os.path.basename(src)}` — do not edit. Status: **{p['status']}**. Parent: "
       + ', '.join(f"{x['id']} v{x['version']}" for x in p['parents']) + '.', '',
       f"**{len(tasks)} tasks** — {sum(t['executor']=='agent' for t in tasks.values())} agent, "
       f"{sum(t['executor']=='human' for t in tasks.values())} human — in {max(wave.values())} waves "
       "(tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults "
       "(human for infra, release and the first implementing task of a milestone); `none` for human tasks."
       + (" `two_ai`: two AI reviewers, no human." if any(t.get('review') == 'two_ai' for t in tasks.values()) else ''), '']
for m in p['milestones']:
    ts = [t for t in p['tasks'] if t['milestone'] == m['id']]
    out += [f"## {m['id']}: {m['name']}", '', m['goal'], '',
            '| Task | Title | Who | Size | Review | Wave | Depends on | ACs |', '|---|---|---|---|---|---|---|---|']
    for t in ts:
        out.append(f"| {t['id']} | {t['title']} | {t['executor']} | {t['size']} | {effective_review(p, t, None)[0]} | {wave[t['id']]} | "
                   f"{', '.join(t['depends_on']) or '—'} | {len(t['covers'])} |")
    out.append('')
qs = [q for q in p.get('open_questions', []) if q['status'] == 'open']
if qs:
    out += ['## Open questions', ''] + [f"- **{q['id']}** ({', '.join(q['affects'])}): {' '.join(q['question'].split())}" for q in qs] + ['']
dst = os.path.splitext(src)[0] + '.view.md'
open(dst, 'w').write('\n'.join(out))
print('wrote', dst)
