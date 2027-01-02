"""Validate a Brief (conventions: Brief rules 1–7, vague-word list §7).
Usage: check_brief.py <BRF-NNN.md> [--root <repository root>]

Checks:
  1. Front matter: `type: brief`; every Brief in `related` exists; `changes` present when `related` is (rule 7).
  2. At least one goal G-n; every goal has at least one metric M-n in §5.
  3. At least one capability and at least one non-goal.
  3a. Every capability says `(serves G-n, …)` or `(enabler)`; every goal it names exists.
  3b. Every goal is served by at least one capability.
  4. Every metric has a baseline (or `unknown`), a target and a measurement method.
  5. Vague words in goals and metrics (warnings, as the list says: flag, not auto-fail).
  5a. `pace` is fast or standard; missing is a warning where Briefs run hands-off (rule 9).
  6. `status: approved` ⇒ no open question and `approved_by` set.
An approved Brief only gets warnings: the rules came after it, so fix them in its next version.
Exit code 1 on any error."""
import argparse, os, re, sys, yaml
from sdlc_lib import find_root, PACES, front_matter, artifact_meta
from md_rules import plain, section, rows, open_questions, vague, empty, report


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('brief'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.dirname(os.path.abspath(a.brief)))
    text = open(a.brief, encoding='utf-8').read()
    fm = front_matter(text); bid = fm.get('id', os.path.basename(a.brief)[:-3])
    err, warn = [], []

    if fm.get('type') != 'brief':
        err.append(f'{bid}: `type` is {fm.get("type")!r}, not brief')
    related = fm.get('related') or []
    for r in related:
        try:
            artifact_meta(root, r)   # a file, or the register once retired (L-063)
        except LookupError:
            err.append(f'{bid}: related {r} does not exist (rule 1)')
    if related and fm.get('changes') is None:
        err.append(f'{bid}: has `related` but no `changes`; list what it changes in them, or `changes: []` (rule 7)')

    run_yaml = os.path.join(root, 'sdlc', 'run.yaml')
    cfg = (yaml.safe_load(open(run_yaml, encoding='utf-8')) if os.path.isfile(run_yaml) else None) or {}
    if fm.get('pace') and fm['pace'] not in PACES:
        err.append(f'{bid}: `pace` is {fm["pace"]!r}, not fast or standard (rule 9)')
    elif not fm.get('pace') and (cfg.get('autonomy') or {}).get('mode') == 'hands_off':
        warn.append(f'{bid}: no `pace`: ask the PM to choose, fast or standard, before the approval (rule 9)')

    goals = dict(re.findall(r'<a id="g-\d+"></a>\*\*(G-\d+):?\*\*:?\s*(.*)', text))
    if not goals:
        err.append(f'{bid}: no goal G-n in §3 (rule 2)')

    metrics = rows(section(text, 'Success metrics'), 'm-')
    served_by_metric = set()
    for c in metrics:
        mid = c[0].split()[-1]
        if len(c) < 6:
            err.append(f'{bid}/{mid}: the metrics row needs 6 cells (ID, Goal, Metric, Baseline, Target, How measured)'); continue
        gs = re.findall(r'\bG-\d+\b', c[1])
        if not gs:
            warn.append(f'{bid}/{mid}: serves no goal')
        for g in gs:
            if g not in goals:
                err.append(f'{bid}/{mid}: names {g}, which is not a goal')
            served_by_metric.add(g)
        for name, cell in (('metric', c[2]), ('baseline (or "unknown")', c[3]), ('target', c[4]), ('measurement method', c[5])):
            if empty(cell) and not (name.startswith('baseline') and plain(cell).strip().lower() == 'n/a'):
                err.append(f'{bid}/{mid}: no {name} (rule 4)')
        for w in vague(c[2] + ' ' + c[4]):
            warn.append(f'{bid}/{mid}: vague word "{w}" (§7)')
    for g, t in goals.items():
        if g not in served_by_metric:
            err.append(f'{bid}/{g}: no metric in §5 measures it (rule 2)')
        for w in vague(t):
            warn.append(f'{bid}/{g}: vague word "{w}" (§7)')

    caps = re.findall(r'<a id="cap-\d+"></a>\*\*(CAP-\d+)\*\*\s*(\([^)]*\))?', plain_keep_anchors(text))
    if not caps:
        err.append(f'{bid}: no capability CAP-n in §6 (rule 3)')
    served = set()
    for cid, tag in caps:
        t = (tag or '').strip('()').strip()
        if t.lower() == 'enabler':
            continue
        gs = re.findall(r'\bG-\d+\b', t)
        if not t.lower().startswith('serves') or not gs:
            err.append(f'{bid}/{cid}: says neither "(serves G-n, …)" nor "(enabler)" (rule 3a)'); continue
        for g in gs:
            if g not in goals:
                err.append(f'{bid}/{cid}: serves {g}, which is not a goal (rule 3a)')
            served.add(g)
    for g in goals:
        if g not in served:
            err.append(f'{bid}/{g}: no capability serves it (rule 3b)')

    non_goals = [l for l in section(text, 'Non-goals').split('\n')
                 if l.lstrip().startswith('- ') and plain(l).strip()[2:].strip()]
    if not non_goals:
        err.append(f'{bid}: no non-goal in §4 (rule 3)')

    if fm.get('status') == 'approved':
        oq = open_questions(text)
        if oq:
            err.append(f'{bid}: approved with open questions {", ".join(oq)} (rule 6)')
        if not fm.get('approved_by'):
            err.append(f'{bid}: approved without `approved_by` (rule 6)')

    sys.exit(report(bid, err, warn, fm.get('status') == 'approved'))


def plain_keep_anchors(text):
    """Links removed but <a id> anchors kept, so capability lines can be read with their tag."""
    return re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', re.sub(r'<!--.*?-->', '', text, flags=re.S))


if __name__ == '__main__':
    main()
