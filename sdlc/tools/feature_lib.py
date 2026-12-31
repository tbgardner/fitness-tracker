"""Feature folders (conventions: Feature): what check_feature.py and build_feature.py share.

A feature folder `sdlc/features/<feature>/` holds the current picture of one product feature, and from a Change
proposal's consolidation on it is the source of truth for that Change proposal's items (L-063):
  spec.md          stories, acceptance criteria, business rules and NFRs (items keep their Change proposal IDs)
  tests.yaml       the current test cases of those items, copied from the Test designs at consolidation
  ux.md            its screens, states and navigation, copied from the UX designs (`<!-- from: … -->` blocks)
  architecture.md  the operations that implement it, plus the Architecture parts that still apply (`from` blocks)
The folder `product/` is a feature folder too, for what every feature shares; it also holds `theme.yaml`,
`openapi.yaml` and the Architectures' data files, the current theme, API contract and data, merged in at consolidation.
A copy is compared with its source once, when it is made (`--consolidating CP-NNN`); after that a fast-lane change edits
the folder, and the source is history."""
import copy, glob, os, re
import yaml
from sdlc_lib import (all_cases, all_proposals, anchor, artifact_tops, front_matter, md_item, md_section,
                      proposal_items, supersessions, HEADING)

PRODUCT = 'product'
FILES = ('spec.md', 'tests.yaml', 'ux.md', 'architecture.md')
ITEM = re.compile(r'\*\*(CP-\d+/(?:US-\d+\.AC-\d+|BR-\d+|NFR-\d+))\*\*')
MARKER = re.compile(r'^<!--\s*from:\s*(.+?)\s*-->\s*$')
REF = re.compile(r'^(?P<id>(?:ARCH|UXD|TST|CP)-\d+)\s*(?:#(?P<anchor>[\w.-]+)|§(?P<sec>[\d.]+)(?:\s+"(?P<row>.+)")?)$')


def features_dir(root):
    return os.path.join(root, 'sdlc', 'features')


def feature_names(root):
    d = features_dir(root)
    return sorted(n for n in os.listdir(d) if os.path.isfile(os.path.join(d, n, 'spec.md'))) if os.path.isdir(d) else []


def read(path):
    return open(path, encoding='utf-8').read() if os.path.isfile(path) else None


def words(text):
    """Text reduced for a wording comparison: no links, no `CP-NNN/` before an item reference (a copy qualifies the
    Change proposal's own references), lower case, letters and digits only."""
    text = re.sub(r'\bCP-\d+/', '', re.sub(r'\[([^\]]*)\]\([^)]*\)', r'\1', text or ''))
    return re.sub(r'[^0-9a-z]+', ' ', text.lower()).strip()


def item_texts(cp_text):
    """Item -> the parts of its wording in a Change proposal: an AC's Given, When and Then; a BR's rule; an NFR's
    category, requirement, threshold and verification."""
    out, lines = {}, (cp_text or '').split('\n')
    for i, line in enumerate(lines):
        m = re.search(r'<a id="[^"]+"></a>\**((?:US-\d+\.AC-\d+)|(?:BR-\d+)|(?:NFR-\d+))\b', line)
        if not m:
            continue
        iid = m.group(1)
        if iid.startswith('US-'):
            parts = []
            for nxt in lines[i + 1:]:
                g = re.match(r'^\s+- \*\*(Given|When|Then)\*\*\s+(.*)$', nxt)
                if not g:
                    break
                parts.append(g.group(2))
            out[iid] = parts
        elif line.lstrip().startswith('|'):
            cells = [c.strip() for c in line.strip().strip('|').split('|')]
            out[iid] = cells[1:2] if iid.startswith('BR-') else cells[1:]
    return out


def wording_differs(spec_line, parts, ordered=True):
    """True when a spec.md line doesn't say each part of its Change proposal item (in order, when `ordered`: an AC's
    Given, When, Then; an NFR's table cells may come in another order)."""
    have, pos = words(spec_line), 0
    for part in parts:
        w = words(part)
        if not w:
            continue
        at = have.find(w, pos if ordered else 0)
        if at < 0:
            return True
        if ordered:
            pos = at + len(w)
    return False


def spec_lines(text):
    """Item -> its definition line in a spec.md (comments left out)."""
    out = {}
    for line in re.sub(r'<!--.*?-->', '', text or '', flags=re.S).split('\n'):
        m = ITEM.search(line)
        if m and m.group(1) not in out:
            out[m.group(1)] = line[m.end():]
    return out


def spec_items(text):
    """Items defined in a spec.md, in order (duplicates kept), comments left out."""
    return ITEM.findall(re.sub(r'<!--.*?-->', '', text or '', flags=re.S))


def _artifacts(root, kind):
    """id -> (path, data) of every artifact of a kind (ARCH, TST, UXD) under sdlc/artifacts/."""
    out = {}
    for d, _, files in (w for top in artifact_tops(root) for w in os.walk(top)):
        for f in sorted(files):
            m = re.fullmatch(rf'({kind}-\d+)\.(md|yaml)', f)
            if not m:
                continue
            p = os.path.join(d, f)
            t = open(p, encoding='utf-8').read()
            out[m.group(1)] = (p, front_matter(t) if f.endswith('.md') else (yaml.safe_load(t) or {}))
    return out


def sources(root, cps):
    """The approved ARCH, TST and UXD artifacts whose parent Change proposal is one of `cps`, in the order of `cps`:
    {'ARCH': [(id, path, data)], 'TST': [...], 'UXD': [...]}."""
    out = {}
    for kind in ('ARCH', 'TST', 'UXD'):
        rows = []
        for aid, (p, data) in _artifacts(root, kind).items():
            parent = next((x.get('id') for x in data.get('parents') or [] if str(x.get('id', '')).startswith('CP-')), None)
            if parent in cps and data.get('status') == 'approved':
                rows.append((cps.index(parent), aid, p, data))
        out[kind] = [(aid, p, data) for _, aid, p, data in sorted(rows)]
    return out


def parent_cp(data):
    return next((x.get('id') for x in data.get('parents') or [] if str(x.get('id', '')).startswith('CP-')), None)


def contract(path, data):
    """The API contract of an Architecture (its first `contracts` file), or None."""
    files = data.get('contracts') or []
    p = os.path.join(os.path.dirname(path), files[0]) if files else None
    return yaml.safe_load(open(p, encoding='utf-8')) if p and os.path.isfile(p) else None


def contract_operations(doc):
    """operationId -> {'id', 'method', 'path', 'covers'} of an API contract."""
    out = {}
    for route, ops in ((doc or {}).get('paths') or {}).items():
        for method, op in (ops or {}).items():
            if isinstance(op, dict) and op.get('operationId'):
                out[op['operationId']] = {'id': op['operationId'], 'method': method.upper(), 'path': route,
                                          'covers': [str(c) for c in op.get('x-sdlc-covers') or []]}
    return out


def current_operations(root):
    """The operations of the current API contract, `product/openapi.yaml` (the source of truth once consolidated,
    L-063); without that file, those of the consolidated Change proposals' Architectures."""
    p = os.path.join(features_dir(root), PRODUCT, 'openapi.yaml')
    if os.path.isfile(p):
        return contract_operations(yaml.safe_load(open(p, encoding='utf-8')) or {})
    return contract_operations(product_contract(root))


def consolidated_supersessions(root):
    """Earlier item -> superseding item, for the supersessions a feature folder already shows: only those whose
    superseding Change proposal is consolidated (listed by a feature folder). An approved Change proposal changes the
    feature folders at `sdlc/run consolidate`, after its milestones are accepted, not at its approval (L-062)."""
    cps = set(consolidated_cps(root))
    return {old: new for old, new in supersessions(root).items() if new.split('/', 1)[0] in cps}


def current_cases(root, cps):
    """'TST-NNN/TC-…' -> case of the approved Test designs of `cps`, without the retired ones (every item it verifies is
    superseded by a consolidated Change proposal)."""
    sup = consolidated_supersessions(root)
    out = {}
    for tid, p, data in sources(root, cps)['TST']:
        for c in data.get('test_cases') or []:
            if c.get('verifies') and all(v in sup for v in c['verifies']):
                continue
            out[f'{tid}/{c["id"]}'] = c
    return out


def build_tests(root, name, spec_text, old=None, cp=None):
    """The tests.yaml of a feature. Without `old`: every current case of its Change proposals' Test designs that
    verifies an item of its spec.md, in Test design order. With `old` and `cp` (consolidating `cp`, L-063): the cases
    already there, less those that verify no item of spec.md any more or only superseded items, then `cp`'s current
    cases of spec.md's items, in place of an older copy. With `old` alone: the cases already there, unchanged (the
    folder owns them). `untested` keeps the reasons already written for ACs no case verifies."""
    fm = front_matter(spec_text) or {}
    cps = [str(c) for c in fm.get('change_proposals') or []]
    items = set(spec_items(spec_text))

    def row(ref, c):
        r = {'id': ref}
        r.update({k: v for k, v in c.items() if k != 'id'})
        return r
    if old is None:
        cases = [row(ref, c) for ref, c in current_cases(root, cps).items() if items & set(c.get('verifies') or [])]
    else:
        cases = [c for c in old.get('cases') or [] if isinstance(c, dict)]
        if cp:
            sup = consolidated_supersessions(root)
            new = {ref: c for ref, c in current_cases(root, [cp]).items() if items & set(c.get('verifies') or [])}
            cases = [c for c in cases if c.get('id') not in new and items & set(c.get('verifies') or [])
                     and not all(v in sup for v in c.get('verifies') or [])]
            cases += [row(ref, c) for ref, c in new.items()]
    verified = {v for c in cases for v in c.get('verifies') or []}
    reasons = {u.get('item'): u.get('reason') for u in (old or {}).get('untested') or [] if isinstance(u, dict)}
    untested = [{'item': i, 'reason': reasons.get(i) or ''} for i in spec_items(spec_text)
                if '.AC-' in i and i not in verified]
    doc = {'feature': name, 'change_proposals': cps, 'cases': cases}
    if untested:
        doc['untested'] = untested
    return doc


# ------------------------------------------------------------------ copied blocks in ux.md and architecture.md
def plain(text):
    """Text compared between a copy and its source: no anchors, link targets, heading marks, table headers and rules,
    or repeated spaces (a copied table row may bring its table's header)."""
    out = []
    lines = text.split('\n')
    lines = [l for i, l in enumerate(lines)
             if not (i + 1 < len(lines) and re.fullmatch(r'\s*\|?\s*:?-{3,}.*', lines[i + 1]))]
    for line in lines:
        line = re.sub(r'<a id="[^"]*"></a>', '', line)
        line = re.sub(r'\[([^\]]*)\]\([^)]*\)', r'\1', line)
        line = re.sub(r'^#{1,6}\s+', '', line.strip())
        if re.fullmatch(r'\|?\s*:?-{3,}.*', line) or not line:
            continue
        out.append(re.sub(r'\s+', ' ', line).strip())
    return '\n'.join(out)


def relink(text, src_path, dest_dir):
    """Links of text copied from `src_path`, rewritten to work from `dest_dir` (a feature folder)."""
    def rep(m):
        label, target = m.group(1), m.group(2)
        if re.match(r'^[a-z]+:', target):
            return m.group(0)
        file, _, frag = target.partition('#')
        abs_t = os.path.normpath(os.path.join(os.path.dirname(src_path), file)) if file else src_path
        rel = os.path.relpath(abs_t, dest_dir)
        return f'[{label}]({rel}{"#" + frag if frag else ""})'
    return re.sub(r'\[([^\]]*)\]\(([^)\s]+)\)', rep, text)


def blocks(text):
    """(line number, ref, copied text) of every `<!-- from: REF -->` block: the lines after the marker, up to the next
    marker, the next `##` heading or the end."""
    lines, out, cur = (text or '').split('\n'), [], None
    for i, line in enumerate(lines, 1):
        m = MARKER.match(line)
        if m or re.match(r'^##\s', line):
            if cur:
                out.append(cur)
            cur = (i, m.group(1), []) if m else None
            continue
        if cur:
            cur[2].append(line)
    if cur:
        out.append(cur)
    return [(n, ref, '\n'.join(body).strip()) for n, ref, body in out]


def section_rows(section, first):
    """The table rows of a section whose first cell is `first`, with the rows after it whose first cell is empty."""
    rows, take = [], False
    for line in section.split('\n'):
        if not line.lstrip().startswith('|'):
            take = False
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if cells[0] == first:
            take = True
        elif cells[0]:
            take = False
        if take:
            rows.append(line)
    return '\n'.join(rows)


def resolve(root, ref, dest_dir=None):
    """(source text of a `from` reference, artifact id) or raises LookupError; with dest_dir, its links rewritten to
    work from there."""
    text, aid, path = _resolve(root, ref)
    return (relink(text, path, dest_dir) if dest_dir else text), aid


def _resolve(root, ref):
    m = REF.match(ref.strip())
    if not m:
        raise LookupError(f'"{ref}" is not ID#anchor, ID §n or ID §n "first cell"')
    aid = m.group('id')
    from sdlc_lib import find_artifact
    path = find_artifact(root, aid)
    text = open(path, encoding='utf-8').read()
    if m.group('anchor'):
        return md_item(text, m.group('anchor')), aid, path
    sec = md_section(text, m.group('sec'))
    if m.group('row'):
        rows = section_rows(sec, m.group('row'))
        if not rows:
            raise LookupError(f'{aid} §{m.group("sec")} has no row "{m.group("row")}"')
        return rows, aid, path
    return (sec.split('\n', 1)[1] if '\n' in sec else '').strip(), aid, path


def ux_screens(root, cps, stories):
    """(UXD id, screen name) of every §3 row of the UX designs of `cps` whose Stories cell names one of `stories`
    (CP-NNN/US-n)."""
    out = []
    for uid, p, data in sources(root, cps)['UXD']:
        cp = parent_cp(data)
        try:
            sec = md_section(open(p, encoding='utf-8').read(), '3')
        except LookupError:
            continue
        for line in sec.split('\n'):
            cells = [c.strip() for c in line.strip().strip('|').split('|')] if line.lstrip().startswith('|') else []
            if len(cells) < 2 or cells[0] in ('Screen', '') or set(cells[0]) <= set('-: '):
                continue
            named = {f'{cp}/{s}' for s in re.findall(r'\bUS-\d+\b', cells[1])}
            if named & stories:
                out.append((uid, cells[0]))
    return out


def operations_table(ops, items):
    """The rows of an `## Operations` table: the operations that cover one of `items`."""
    rows = [f"| `{o['id']}` | `{o['method']} {o['path']}` | {', '.join(o['covers'])} |" for o in ops.values()
            if set(o['covers']) & items]
    return '\n'.join(['| Operation | Method and path | Covers |', '|---|---|---|'] + (rows or ['| — | — | — |']))


def with_operations(text, table):
    """An architecture.md with `table` in place of the one in its `## Operations` section (what else the section says
    stays), or None when it has no such section."""
    lines = text.split('\n')
    start = next((i for i, l in enumerate(lines) if re.match(r'^##\s+(\d+\.\s*)?Operations\b', l)), None)
    if start is None:
        return None
    end = next((i for i in range(start + 1, len(lines)) if re.match(r'^##\s', lines[i])), len(lines))
    first = next((i for i in range(start + 1, end) if lines[i].lstrip().startswith('|')), None)
    if first is None:
        return '\n'.join(lines[:start + 1] + table.split('\n') + lines[start + 1:])
    last = first
    while last < end and lines[last].lstrip().startswith('|'):
        last += 1
    return '\n'.join(lines[:first] + table.split('\n') + lines[last:])


def ops_table(text):
    """operationId -> (method, path, covers) from the `## Operations` table of an architecture.md."""
    out, inside = {}, False
    for line in (text or '').split('\n'):
        if re.match(r'^##\s', line):
            inside = bool(re.match(r'^##\s+(\d+\.\s*)?Operations\b', line))
            continue
        if not inside or not line.lstrip().startswith('|'):
            continue
        cells = [c.strip().strip('`').strip() for c in line.strip().strip('|').split('|')]
        if len(cells) < 3 or cells[0] in ('Operation', 'operationId', '—') or set(cells[0]) <= set('-: '):
            continue
        mp = cells[1].split(None, 1)
        out[cells[0]] = (mp[0].upper() if mp else '', mp[1] if len(mp) > 1 else '',
                         sorted(x.strip() for x in re.split(r'[,\s]+', cells[2].replace('`', '')) if x.strip()))
    return out


# ------------------------------------------------------------------ product files
def consolidated_cps(root):
    """Every Change proposal some feature folder lists, by number."""
    cps = set()
    for n in feature_names(root):
        cps |= {str(c) for c in (front_matter(read(os.path.join(features_dir(root), n, 'spec.md'))) or {})
                .get('change_proposals') or []}
    return sorted(cps)


def product_theme(root, cps=None):
    """The theme of the latest approved UX design of the consolidated Change proposals (or of `cps`): (UXD id, theme
    data) or None."""
    cps = consolidated_cps(root) if cps is None else cps
    best = None
    for uid, p, data in sources(root, cps)['UXD']:
        f = data.get('theme')
        tp = os.path.join(os.path.dirname(p), f) if f else None
        if tp and os.path.isfile(tp):
            best = (uid, yaml.safe_load(open(tp, encoding='utf-8')))
    return best


def product_contract(root, cps=None, base=None):
    """The current API contract: the contracts of the consolidated Change proposals' Architectures (or of `cps`) merged
    in order into `base` (the contract already there, when consolidating one Change proposal, L-063); a later operation
    on the same method and path, or a later component of the same name, replaces the earlier one, but keeps the earlier
    one's `x-sdlc-covers` that no consolidated Change proposal supersedes: an Architecture names only its own Change
    proposal's items (L-101). The header (openapi, info, servers, …) is the latest contract's that has paths. None
    without any path."""
    cps = consolidated_cps(root) if cps is None else cps
    sup = consolidated_supersessions(root)
    merged, header = {'paths': {}, 'components': {}}, None
    if base:
        for route, ops in (base.get('paths') or {}).items():
            merged['paths'][route] = copy.deepcopy(ops or {})
        for sect, entries in (base.get('components') or {}).items():
            merged['components'][sect] = copy.deepcopy(entries or {})
        header = {k: v for k, v in base.items() if k not in ('paths', 'components')}
    for aid, p, data in sources(root, cps)['ARCH']:
        doc = contract(p, data) or {}
        for route, ops in (doc.get('paths') or {}).items():
            there = merged['paths'].setdefault(route, {})
            for method, op in copy.deepcopy(ops or {}).items():
                old = there.get(method)
                if isinstance(op, dict) and isinstance(old, dict):
                    own = op.get('x-sdlc-covers') or []
                    kept = [c for c in old.get('x-sdlc-covers') or [] if c not in own and str(c) not in sup]
                    if kept:
                        op['x-sdlc-covers'] = kept + own
                there[method] = op
        for sect, entries in (doc.get('components') or {}).items():
            merged['components'].setdefault(sect, {}).update(copy.deepcopy(entries or {}))
        if doc.get('paths'):
            header = {k: v for k, v in doc.items() if k not in ('paths', 'components')}
    if not merged['paths']:
        return None
    out = dict(header or {})
    out['paths'] = merged['paths']
    if merged['components']:
        out['components'] = merged['components']
    return out


def data_name(arch_id, fname):
    """The name of an Architecture's data file in `product/`: ARCH-001-catalogue.yaml -> catalogue.yaml."""
    return re.sub(r'^' + re.escape(arch_id) + r'-', '', os.path.basename(fname))


def product_data(root, cps=None):
    """name in product/ -> (ARCH id, data) of the `data_files` of the consolidated Change proposals' Architectures (or of
    `cps`); a later Architecture's file of the same name replaces the earlier one."""
    cps = consolidated_cps(root) if cps is None else cps
    out = {}
    for aid, p, data in sources(root, cps)['ARCH']:
        for f in data.get('data_files') or []:
            fp = os.path.join(os.path.dirname(p), str(f))
            if os.path.isfile(fp):
                out[data_name(aid, f)] = (aid, yaml.safe_load(open(fp, encoding='utf-8')))
    return out
