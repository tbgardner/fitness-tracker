"""Validate a Change proposal against its parent Brief (conventions: Change proposal rules 1–8, vague-word list §7).
Usage: check_proposal.py <CP-NNN.md> [--root <repository root>]

Checks:
  1. Front matter: `type: proposal`; `parents` names a Brief that exists, at its current version (and approved, once this
     Change proposal is in_review or approved).
  2. Coverage: every capability of the Brief has a row in §3 with at least one story; every row names an existing
     capability and existing stories (a range "US-1 … US-11" counts as every story in it); every story covers at least
     one capability, and the row of each capability it covers lists it.
  3. Every story has at least one acceptance criterion, numbered under its own story; every criterion has Given,
     When and Then.
  4. Every criterion has a `source` (brief, inferred, answer:Q-n or answer:<ARTIFACT>/Q-n); every inferred criterion is
     listed in the §9 Approval checklist.
  5. Every NFR has a threshold and a verification method.
  6. IDs unique (stories, criteria, business rules, NFRs); every business rule applies to at least one existing story.
  7. Vague words in criteria and NFRs (warnings, as the list says: flag, not auto-fail).
  8. `status: approved` ⇒ no open question and `approved_by` set.
Changes to earlier Change proposals (Change proposal rule 10) are checked by check_supersedes.py.
An approved Change proposal only gets warnings: the rules came after it, so fix them in its next version.
Exit code 1 on any error."""
import argparse, os, re, sys
from collections import Counter
from sdlc_lib import find_root, find_artifact, front_matter, story_caps, feature_specs, FEATURE_NAME
from md_rules import plain, section, rows, open_questions, vague, empty, report

AC_DEF = re.compile(r'^\s*-\s*<a id="us-\d+-ac-\d+"></a>\*\*(US-(\d+)\.AC-\d+)\*\*(.*)$')
STORY = re.compile(r'^###\s+<a id="us-\d+"></a>(US-(\d+))\b')
SOURCE = re.compile(r'^(brief|inferred|answer:(?:[A-Z]+-\d+/)?Q-[A-Z0-9-]+)$')


def expand(cell):
    """Story ids in a coverage cell; 'US-1 … US-11' (or '...') is every story from 1 to 11."""
    out = []
    for a, b in re.findall(r'US-(\d+)\s*(?:…|\.\.\.)\s*US-(\d+)', cell):
        out += [f'US-{i}' for i in range(int(a), int(b) + 1)]
    return out + re.findall(r'\bUS-\d+\b', cell)


def criteria(text):
    """US-n.AC-m -> {'story': enclosing story, 'head': definition line, 'body': its lines}."""
    out, cur, story, dups = {}, None, None, []
    for line in text.split('\n'):
        s = STORY.match(line)
        if s:
            story, cur = s.group(1), None; continue
        m = AC_DEF.match(line)
        if m:
            if m.group(1) in out:
                dups.append(m.group(1))
            cur = out[m.group(1)] = {'story': story, 'head': m.group(3), 'body': ''}; continue
        if cur is not None:
            if line.startswith((' ', '\t')) and line.strip():
                cur['body'] += line + '\n'
            elif line.strip():
                cur = None
    return out, dups


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('proposal'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.dirname(os.path.abspath(a.proposal)))
    text = open(a.proposal, encoding='utf-8').read()
    fm = front_matter(text); sid = fm.get('id', os.path.basename(a.proposal)[:-3])
    status = fm.get('status')
    err, warn = [], []

    # 1. parent Brief
    if fm.get('type') != 'proposal':
        err.append(f'{sid}: `type` is {fm.get("type")!r}, not proposal')
    parents = [p for p in fm.get('parents') or [] if str(p.get('id', '')).startswith('BRF-')]
    brief_caps = []
    if not parents:
        err.append(f'{sid}: `parents` names no Brief (rule 1)')
    else:
        bid, bver = parents[0]['id'], parents[0].get('version')
        try:
            btext = open(find_artifact(root, bid), encoding='utf-8').read()
            bfm = front_matter(btext)
            brief_caps = re.findall(r'<a id="cap-\d+"></a>\*\*(CAP-\d+)\*\*', btext)
            if bfm.get('version') != bver:
                (err if status in ('in_review', 'approved') else warn).append(
                    f'{sid}: parent {bid} v{bver}, but {bid} is v{bfm.get("version")} (rule 1)')
            if bfm.get('status') != 'approved':
                (err if status in ('in_review', 'approved') else warn).append(
                    f'{sid}: parent {bid} is {bfm.get("status")}, not approved (rule 1)')
        except LookupError as e:
            err.append(f'{sid}: {e}')
            bid = parents[0]['id']

    # stories and criteria
    stories = [m.group(1) for m in map(STORY.match, text.split('\n')) if m]
    for s, n in Counter(stories).items():
        if n > 1:
            err.append(f'{sid}/{s}: defined {n} times (rule 6)')
    acs, dups = criteria(text)
    for d in dups:
        err.append(f'{sid}/{d}: defined more than once (rule 6)')

    # 2. coverage
    table = {}
    for line in section(text, 'Coverage').split('\n'):
        if line.lstrip().startswith('|') and re.search(r'BRF-\d+/CAP-\d+', line):
            cells = [plain(c).strip() for c in line.strip().strip('|').split('|')]
            for cap in re.findall(r'BRF-\d+/(CAP-\d+)', cells[0]):
                table.setdefault(cap, set()).update(expand(cells[1] if len(cells) > 1 else ''))
    for cap in brief_caps:
        if not table.get(cap):
            err.append(f'{sid}: {bid}/{cap} has no story in the §3 Coverage table (rule 2)')
    for cap, ss in sorted(table.items()):
        if brief_caps and cap not in brief_caps:
            err.append(f'{sid}: the Coverage table names {bid}/{cap}, which the Brief does not define (rule 2)')
        for s in sorted(ss - set(stories)):
            err.append(f'{sid}: the Coverage row of {cap} names {s}, which is not a story (rule 2)')
    covers = story_caps(text)
    for s in stories:
        cs = [c.split('/')[1] for c in covers.get(s, [])]
        if not cs:
            err.append(f'{sid}/{s}: covers no capability (no "**Covers:**" line with BRF-NNN/CAP-n) (rule 2)')
        for c in cs:
            if s not in table.get(c, set()):
                err.append(f'{sid}/{s}: covers {c}, but the Coverage row of {c} doesn\'t list it (rule 2)')

    # 3, 4. criteria
    for s in stories:
        if not any(v['story'] == s for v in acs.values()):
            err.append(f'{sid}/{s}: no acceptance criterion (rule 3)')
    inferred = []
    for ac, v in acs.items():
        if v['story'] != ac.split('.')[0]:
            err.append(f'{sid}/{ac}: defined under {v["story"]}, not under its own story (rule 6)')
        for kw in ('Given', 'When', 'Then'):
            if f'**{kw}**' not in v['body']:
                err.append(f'{sid}/{ac}: no **{kw}** (rule 3)')
        src = re.search(r'`source:\s*([^`]+)`', v['head'])
        if not src:
            err.append(f'{sid}/{ac}: no `source` (rule 4)')
        else:
            for one in [x.strip() for x in src.group(1).split(',')]:
                if not SOURCE.match(one):
                    err.append(f'{sid}/{ac}: source "{one}" is not brief, inferred, answer:Q-n or answer:<ARTIFACT>/Q-n (rule 4)')
                if one == 'inferred':
                    inferred.append(ac)
        for w in vague(v['body']):
            warn.append(f'{sid}/{ac}: vague word "{w}" (§7)')
    checklist = section(text, 'Approval checklist')
    line = next((l for l in checklist.split('\n') if 'inferred' in l), '')
    listed = set(re.findall(r'\bUS-\d+\.AC-\d+\b', plain(line)))
    missing = [ac for ac in inferred if ac not in listed]
    if missing:
        (err if status in ('in_review', 'approved') else warn).append(
            f'{sid}: inferred criteria not listed in the §9 Approval checklist: {", ".join(missing)} (rule 4)')
    for ac in sorted(listed - set(inferred)):
        warn.append(f'{sid}: the Approval checklist lists {ac} as inferred, but its source isn\'t inferred')

    # 5, 6. NFRs and business rules
    nfrs = rows(section(text, 'Non-functional requirements'), 'nfr-')
    for s, n in Counter(c[0].split()[-1] for c in nfrs).items():
        if n > 1:
            err.append(f'{sid}/{s}: defined {n} times (rule 6)')
    for c in nfrs:
        nid = c[0].split()[-1]
        if len(c) < 5:
            err.append(f'{sid}/{nid}: the NFR row needs 5 cells (ID, Category, Requirement, Threshold, Verification)'); continue
        if empty(c[3]):
            err.append(f'{sid}/{nid}: no measurable threshold (rule 5)')
        if empty(c[4]):
            err.append(f'{sid}/{nid}: no verification method (rule 5)')
        for w in vague(c[2] + ' ' + c[3]):
            warn.append(f'{sid}/{nid}: vague word "{w}" (§7)')
    brs = rows(section(text, 'Business rules'), 'br-')
    for s, n in Counter(c[0].split()[-1] for c in brs).items():
        if n > 1:
            err.append(f'{sid}/{s}: defined {n} times (rule 6)')
    for c in brs:
        rid = c[0].split()[-1]
        applies = expand(c[2]) if len(c) > 2 else []
        if not applies:
            err.append(f'{sid}/{rid}: applies to no story (rule 6)')
        for s in applies:
            if s not in stories:
                err.append(f'{sid}/{rid}: applies to {s}, which is not a story (rule 6)')

    # 12. features: which Feature Specs this Change proposal changes (conventions: Change proposal rule 12)
    feats = fm.get('features')
    if not isinstance(feats, list) or not feats:
        err.append(f'{sid}: `features` names no feature: list the Feature Specs it changes, e.g. [logging] or '
                   f'[new:personal-records] (rule 12)')
    else:
        known = feature_specs(root)
        for f in feats:
            m = FEATURE_NAME.match(str(f).strip())
            if not m:
                err.append(f'{sid}: feature {f!r} is not a name like logging or new:personal-records (rule 12)')
            elif not m.group(1) and m.group(2) not in known:
                err.append(f'{sid}: feature {m.group(2)} has no feature folder (sdlc/features/{m.group(2)}/spec.md); '
                           f'write new:{m.group(2)} for a new feature (rule 12)')

    # 8. approval
    if status == 'approved':
        oq = open_questions(text)
        if oq:
            err.append(f'{sid}: approved with open questions {", ".join(oq)} (rule 8)')
        if not fm.get('approved_by'):
            err.append(f'{sid}: approved without `approved_by` (rule 8)')

    sys.exit(report(sid, err, warn, status == 'approved'))


if __name__ == '__main__':
    main()
