"""Where the waiting goes (L-030): sums up .sdlc/timings.jsonl, which sdlc/run appends to on every local check, push and
pipeline wait. Local to the checkout (not committed), so it measures one machine's runs.
Usage: timings_report.py [--since YYYY-MM-DD] [--subject PREFIX] [--root <repo>]
  Per phase: local checks, push, pipeline wait (wall clock, from the push or re-run until every check finished).
  Pipeline waits apart for runs whose build jobs ran (a job over a minute) and runs that only checked records.
  Per local check and per pipeline job: runs, total, median, p90 (9 in 10 runs took at most this), slowest, failures.
  A skipped job is counted apart, not as a run: it took no time, and a skipped matrix job has no resolved name.
  Aggregate jobs (run.yaml `aggregate_checks`) are listed apart: they wait for the others.
  Rounds: pipeline waits per subject (a task, an FLC, a bookkeeping change request)."""
import argparse, collections, json, os, sys
from sdlc_lib import find_root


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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--since'); ap.add_argument('--subject'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.getcwd())
    path = os.path.join(root, '.sdlc', 'timings.jsonl')
    rows = []
    if os.path.isfile(path):
        for n, line in enumerate(open(path, encoding='utf-8'), 1):
            try:
                rows.append(json.loads(line))
            except ValueError:
                print(f'warning: line {n} of {path} is not JSON; skipped', file=sys.stderr)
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
