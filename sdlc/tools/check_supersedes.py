"""Check a Change proposal's changes to earlier Change proposals (conventions: Brief rule 7, Change proposal rule 10).
Usage: check_supersedes.py <CP-NNN.md> [--root <repository root>]

A Brief that changes behaviour an earlier Brief delivered lists, in `changes`, the earlier capabilities
(BRF-NNN/CAP-n) or Change proposal items (CP-NNN/BR-n, CP-NNN/NFR-n, CP-NNN/US-n.AC-m) it changes. Each of its Change proposals
marks the acceptance criterion, business rule or NFR that replaces an earlier one with
`supersedes: CP-NNN/<item>` (inline code on the item's definition line). Checks:
  1. The Brief has `changes` when it has `related` (an empty list: it builds on them without changing them).
  2. Every `supersedes` target exists in an approved Change proposal of a Brief in `related`, and that Change proposal isn't this one.
  3. Every target is declared: the item itself is in `changes`, or (an AC, or a BR through its 'Applies to' stories)
     its story covers a capability in `changes`. An undeclared change is an error: the PM hasn't asked for it.
  4. No item is superseded by two approved Change proposals.
  5. Every `changes` entry is superseded by at least one item of the Brief's Change proposals (error once this Change proposal is in_review
     or approved; a warning while it is a draft).
Exit code 1 on any error."""
import argparse, os, re, sys
from sdlc_lib import (find_root, find_artifact, front_matter, proposal_items, story_caps, all_proposals, supersessions,
                      CP_ITEM)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('proposal'); ap.add_argument('--root')
    a = ap.parse_args()
    root = os.path.abspath(a.root) if a.root else find_root(os.path.dirname(os.path.abspath(a.proposal)))
    text = open(a.proposal, encoding='utf-8').read()
    fm = front_matter(text)
    sid = fm.get('id')
    err, warn = [], []
    briefs = [p['id'] for p in fm.get('parents') or [] if str(p.get('id', '')).startswith('BRF-')]
    if not briefs:
        sys.exit(f'error: {sid} has no Brief in parents')
    brief_id = briefs[0]
    brief = front_matter(open(find_artifact(root, brief_id), encoding='utf-8').read())
    related = brief.get('related') or []
    changes = brief.get('changes')
    if related and changes is None:
        err.append(f'{brief_id} has `related` but no `changes`: list what it changes in them, or `changes: []` (Brief rule 7)')
    changes = changes or []
    specs = all_proposals(root)
    # earlier Change proposals reachable from the related Briefs
    earlier = {s for s, (_, f, _) in specs.items()
               if any(p.get('id') in related for p in f.get('parents') or [])}

    for c in changes:
        if not (re.fullmatch(r'BRF-\d+/CAP-\d+', c) or CP_ITEM.fullmatch(c)):
            err.append(f'{brief_id} changes {c}: not a BRF-NNN/CAP-n or a CP-NNN item')
        elif c.startswith('BRF-') and c.split('/')[0] not in related:
            err.append(f'{brief_id} changes {c}, but {c.split("/")[0]} is not in its `related`')
        elif c.startswith('CP-') and c.split('/')[0] not in earlier:
            err.append(f'{brief_id} changes {c}, but {c.split("/")[0]} is not a Change proposal of a Brief in its `related`')

    others = supersessions(root)   # approved Change proposals only
    mine = {}
    for iid, it in proposal_items(text).items():
        for old in it['supersedes']:
            m = CP_ITEM.fullmatch(old)
            where = f'{sid}/{iid} supersedes {old}'
            if not m:
                err.append(f'{where}: not a CP-NNN/<US-n.AC-m | BR-n | NFR-n> reference'); continue
            osid, oitem = m.groups()
            if osid == sid:
                err.append(f'{where}: an item of the same Change proposal; change it in a new version instead'); continue
            if osid not in specs:
                err.append(f'{where}: {osid} does not exist'); continue
            _, ofm, otext = specs[osid]
            if ofm.get('status') != 'approved':
                err.append(f'{where}: {osid} is {ofm.get("status")}, not approved')
            if osid not in earlier:
                err.append(f'{where}: {osid} is not a Change proposal of a Brief in {brief_id}\'s `related` ({", ".join(related) or "none"})')
            oitems = proposal_items(otext)
            if oitem not in oitems:
                err.append(f'{where}: {oitem} is not defined in {osid}'); continue
            caps = story_caps(otext)
            stories = [oitems[oitem]['story']] if oitem.startswith('US-') else oitems[oitem]['stories']
            via = sorted({c for s in stories for c in caps.get(s, [])} & set(changes))
            if old not in changes and not via:
                err.append(f'{where}: an undeclared change. {brief_id} lists neither {old} nor a capability its story covers '
                           f'({", ".join(sorted({c for s in stories for c in caps.get(s, [])})) or "none"}) in `changes`')
            if others.get(old) and others[old].split('/')[0] != sid:
                err.append(f'{where}: already superseded by {others[old]}')
            mine[old] = (f'{sid}/{iid}', via)

    # 5. every declared change is made by one of the Brief's Change proposals
    sibling = {old for s, (_, f, t) in specs.items() if s != sid
               and any(p.get('id') == brief_id for p in f.get('parents') or [])
               for it in proposal_items(t).values() for old in it['supersedes']}
    done = set(mine) | sibling
    for c in changes:
        hit = c in done or any(c in v for _, v in mine.values())
        if not hit and c.startswith('BRF-'):
            for old in sibling:
                m = CP_ITEM.fullmatch(old)
                if m and m.group(1) in specs:
                    o = proposal_items(specs[m.group(1)][2]).get(m.group(2)) or {}
                    st = [o.get('story')] if o.get('story') else o.get('stories') or []
                    if any(c in story_caps(specs[m.group(1)][2]).get(s, []) for s in st):
                        hit = True
        if not hit:
            msg = f'{brief_id} changes {c}, but no item of its Change proposals supersedes anything it covers'
            (err if fm.get('status') in ('in_review', 'approved') else warn).append(msg)

    print(f'{sid} ({brief_id}): related {", ".join(related) or "none"}; changes {", ".join(changes) or "none"}; '
          f'{len(mine)} item(s) superseded' + ''.join(f'\n  {o} -> {n[0]}' for o, n in sorted(mine.items())))
    for w in warn:
        print(f'warning: {w}')
    print('\n'.join(err) if err else 'supersede checks passed')
    sys.exit(1 if err else 0)


if __name__ == '__main__':
    main()
