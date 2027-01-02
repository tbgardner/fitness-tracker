"""Where the time goes (L-030, L-094), from what sdlc/run measures: every agent run, local check, push, pipeline wait, wait
after a merge and test run on dev.

Usage: timings_report.py BRF-NNN [--root <repo>]
  How long each task of a Brief took, step by step, from sdlc/usage/BRF-NNN.timings.jsonl (committed with the usage entries)
  and what this checkout has measured since. A task's fast-lane changes and revisions are its time too. Total: the time in
  which at least one step ran, so steps that overlap count once, and the total can be less than its columns together.
  First to last: from the task's first step to its last, pauses and other tasks in between included.
  Test runs of a whole milestone (on dev, and local ones before them) are listed apart: a run tests all of its tasks at once.

Usage: timings_report.py [--since YYYY-MM-DD] [--subject PREFIX] [--root <repo>]
  Sums up .sdlc/timings.jsonl: local to the checkout (not committed), so it measures one machine's runs.
  Per phase: local checks, push, pipeline wait (wall clock, from the push or re-run until every check finished).
  Pipeline waits apart for runs whose build jobs ran (a job over a minute) and runs that only checked records.
  Per local check and per pipeline job: runs, total, median, p90 (9 in 10 runs took at most this), slowest, failures.
  A skipped job is counted apart, not as a run: it took no time, and a skipped matrix job has no resolved name.
  Aggregate jobs (run.yaml `aggregate_checks`) are listed apart: they wait for the others.
  Rounds: pipeline waits per subject (a task, an FLC, a bookkeeping change request)."""
import argparse, collections, datetime, json, os, re, sys, yaml
from sdlc_lib import find_artifact, find_root
from usage_report import task_mapper


def fmt(sec):
    h, rest = divmod(int(round(sec)), 3600)
    m, s = divmod(rest, 60)
    return f'{h}h{m:02d}m' if h else f'{m}m{s:02d}s'


SKIPPED = ('skipped', 'neutral')


def pct(secs, q):
    """The q-th percentile (0..1) of [secs], nearest rank: q of the runs took at most this."""
    xs = sorted(secs)
    return xs[max(0, min(len(xs) - 1, -(-int(q * 100) * len(xs) // 100) - 1))]


def table(title, rows):
    print(f'\n{title}\n')
    print('| | Runs | Total | Median | p90 | Slowest | Failed | Skipped |\n|---|---:|---:|---:|---:|---:|---:|---:|')
    ran = {k: [r for r in v if r.get('result') not in SKIPPED and r['seconds'] >= 0] for k, v in rows.items()}
    for name, xs in sorted(ran.items(), key=lambda kv: -sum(r['seconds'] for r in kv[1])):
        skipped = len(rows[name]) - len(xs)
        if not xs:
            continue
        secs = [r['seconds'] for r in xs]
        failed = sum(1 for r in xs if r.get('result') not in (None, 'pass', 'success'))
        print(f'| {name} | {len(xs)} | {fmt(sum(secs))} | {fmt(pct(secs, .5))} | {fmt(pct(secs, .9))} | {fmt(max(secs))} | '
              f'{failed} | {skipped} |')


def load(path):
    rows = []
    if os.path.isfile(path):
        for n, line in enumerate(open(path, encoding='utf-8'), 1):
            try:
                rows.append(json.loads(line))
            except ValueError:
                print(f'warning: line {n} of {path} is not JSON; skipped', file=sys.stderr)
    return rows


STEPS = ('Implementation', 'Review', 'Fixing', 'Questions and plan changes', 'Extra changes', 'Local checks', 'Pipeline', 'After the merge')
WORK = {'implementation': 'Implementation', 'review': 'Review', 'fix': 'Fixing', 'fastlane': 'Extra changes'}


def step_of(r):
    """The column a measurement belongs to, or None (a pipeline's single jobs run inside its wait)."""
    if r['phase'] == 'agent':
        return 'Questions and plan changes' if r['name'] == 'decider' else WORK.get(r.get('work'), 'Questions and plan changes')
    if r['phase'] == 'pipeline_wait':   # bookkeeping of what is merged already
        return 'After the merge' if str(r['subject']).startswith(('Records: ', 'Mark ')) else 'Pipeline'
    return {'local_check': 'Local checks', 'push': 'Local checks', 'branch_wait': 'After the merge'}.get(r['phase'])


def span(r):
    end = datetime.datetime.fromisoformat(r['at'].replace('Z', '+00:00')).timestamp()
    return end - r['seconds'], end


def busy(rows):
    """Seconds in which at least one of the measurements ran."""
    total, upto = 0, 0
    for start, end in sorted(map(span, rows)):
        total += max(0, end - max(start, upto))
        upto = max(upto, end)
    return total


def brief_report(root, brief):
    rel = os.path.join('sdlc', 'usage', f'{brief}.timings.jsonl')
    rows, seen = [], set()
    for r in load(os.path.join(root, rel)) + load(os.path.join(root, '.sdlc', 'timings.jsonl')):
        key = json.dumps(r, sort_keys=True)
        if r.get('brief') == brief and r['phase'] != 'pipeline_job' and key not in seen:
            seen.add(key); rows.append(r)
    if not rows:
        print(f'No timings of {brief} yet: sdlc/run measures them, and commits them to {rel} with the usage entries.')
        return
    current, tasks, rest, dev = task_mapper(root), collections.defaultdict(list), [], collections.defaultdict(list)
    for r in rows:
        if re.search(r'/MS-\d+(?:,MS-\d+)*$', str(r['subject'])):   # a milestone's own: its test runs on dev, and local ones before them
            dev[r['subject'], 'dev' if r['phase'] == 'dev_tests' else r['name']].append(r)
        elif r.get('task'):
            tasks[current(r['task'], r['at'])].append(r)
        else:
            rest.append(r)
    titles = {}
    for pid in {t.split('/')[0] for t in tasks}:
        try:
            plan = yaml.safe_load(open(find_artifact(root, pid), encoding='utf-8'))
            titles.update({f"{pid}/{t['id']}": t.get('title') or '' for t in plan['tasks']})
        except LookupError:   # retired
            pass

    def line(name, xs, extra=''):
        by = collections.defaultdict(float)
        for r in xs:
            by[step_of(r)] += r['seconds']
        return f'| {name} | ' + ' | '.join(fmt(by[s]) if by[s] else '—' for s in STEPS) + f' | {fmt(busy(xs))} |{extra}'

    ends = sorted(r['at'] for r in rows)
    print(f'# Time per task — {brief} ({ends[0][:10]} to {ends[-1][:10]})\n')
    if tasks:
        print(f"| Task | {' | '.join(STEPS)} | Total | First to last |\n|---|{'---:|' * (len(STEPS) + 2)}")
        for t in sorted(tasks, key=lambda x: (x.split('/')[0], int(x.split('-')[-1]))):
            xs = tasks[t]
            title = titles.get(t, '')
            title = title if len(title) <= 60 else title[:59].rstrip() + '…'
            first, last = min(span(r)[0] for r in xs), max(span(r)[1] for r in xs)
            print(line(f"{t} {title}".strip().replace('|', '/'), xs, f' {fmt(last - first)} |'))
        every = [r for xs in tasks.values() for r in xs]
        print(line(f'**All {len(tasks)} tasks**', every, ' |'))
    if rest:
        print(f'\n## Outside the tasks\n\nDrafting, approving and bookkeeping of the Brief itself: {fmt(busy(rest))}, '
              f"of which agents {fmt(sum(r['seconds'] for r in rest if r['phase'] == 'agent'))}.")
    if dev:
        print('\n## Tests of a whole milestone\n\n| Milestone | Where | Runs | Failed | Total | Average | Longest |\n|---|---|---:|---:|---:|---:|---:|')
        for (ms, where), xs in sorted(dev.items()):
            secs = [r['seconds'] for r in xs]
            print(f"| {ms} | {where} | {len(xs)} | {sum(r.get('result') == 'fail' for r in xs)} | {fmt(sum(secs))} | "
                  f'{fmt(sum(secs) / len(secs))} | {fmt(max(secs))} |')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('brief', nargs='?', help='BRF-NNN: the time per task and step of this Brief')
    ap.add_argument('--since'); ap.add_argument('--subject'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    if a.brief:
        if not re.fullmatch(r'BRF-\d{3}', a.brief) or a.since or a.subject:
            ap.error('give a Brief (BRF-NNN) alone, or --since and --subject without one')
        return brief_report(root, a.brief)
    path = os.path.join(root, '.sdlc', 'timings.jsonl')
    rows = load(path)
    rows = [r for r in rows if (not a.since or r['at'][:10] >= a.since)
            and (not a.subject or str(r['subject']).startswith(a.subject))]
    if not rows:
        print(f'No timings in {os.path.relpath(path, root)} yet: sdlc/run writes them from its next local check or pipeline wait.')
        return
    print(f"# Timings {rows[0]['at'][:10]} to {rows[-1]['at'][:10]} ({len(rows)} measurements)")
    phases = collections.OrderedDict((k, []) for k in ('local_check', 'push', 'pipeline_wait'))
    for r in rows:
        if r['phase'] in phases:
            phases[r['phase']].append(r['seconds'])
    total = sum(sum(v) for v in phases.values()) or 1
    print('\n| Phase | Count | Total | Share | Average |\n|---|---:|---:|---:|---:|')
    for k, v in phases.items():
        if v:
            print(f'| {k.replace("_", " ")} | {len(v)} | {fmt(sum(v))} | {100 * sum(v) / total:.0f}% | {fmt(sum(v) / len(v))} |')
    built = {r.get('number') for r in rows if r['phase'] == 'pipeline_job' and not r.get('aggregate')
             and r.get('result') not in SKIPPED and r['seconds'] > 60}
    split = {'build jobs ran': [], 'records and framework only': []}
    for r in rows:
        if r['phase'] == 'pipeline_wait':
            split['build jobs ran' if str(r['name']).lstrip('#').isdigit() and int(str(r['name']).lstrip('#')) in built
                  else 'records and framework only'].append(r['seconds'])
    if any(split.values()):
        print('\n## Pipeline waits\n\n| | Waits | Total | Median | p90 | Longest |\n|---|---:|---:|---:|---:|---:|')
        for k, v in split.items():
            if v:
                print(f'| {k} | {len(v)} | {fmt(sum(v))} | {fmt(pct(v, .5))} | {fmt(pct(v, .9))} | {fmt(max(v))} |')
    by = collections.defaultdict(list)
    for r in rows:
        if r['phase'] == 'local_check':
            by[r['name']].append(r)
    if by:
        table('## Local checks', by)
    jobs, agg = collections.defaultdict(list), collections.defaultdict(list)
    for r in rows:
        if r['phase'] == 'pipeline_job':
            (agg if r.get('aggregate') else jobs)[r['name']].append(r)
    if jobs:
        table('## Pipeline jobs (run time on the runner)', jobs)
    if agg:
        table('## Aggregate checks (wait for the jobs above)', agg)
    waits = collections.Counter(str(r['subject']) for r in rows if r['phase'] == 'pipeline_wait')
    if waits:
        n = list(waits.values())
        print(f'\n## Rounds\n\n{len(n)} subjects, {sum(n)} pipeline waits, {sum(n) / len(n):.1f} per subject; most: ' +
              ', '.join(f'{s} ({c})' for s, c in waits.most_common(5)))


if __name__ == '__main__':
    main()
