"""Shared helpers for the sdlc tools: load artifacts, extract Markdown sections and items, match path globs.
Plain Python 3.9+ and PyYAML; no platform-specific code."""
import glob, hashlib, os, re, subprocess, yaml


def anchor(item_id):
    """US-4.AC-2 -> us-4-ac-2 (conventions §2a)."""
    return item_id.lower().replace('.', '-')


def sha256(path):
    with open(path, 'rb') as f:
        return hashlib.sha256(f.read()).hexdigest()


def front_matter(text):
    m = re.match(r'^---\n(.*?)\n---\n', text, re.S)
    return yaml.safe_load(m.group(1)) if m else {}


class Artifacts:
    """Artifacts of one feature folder, looked up by ID (<ID>.md, then <ID>.yaml) or by file name."""

    def __init__(self, folder):
        self.folder = folder
        self.used = {}                     # path -> version, for the Sources section

    def path(self, ref):
        cands = [ref] if ref.endswith(('.md', '.yaml', '.yml')) else [f'{ref}.md', f'{ref}.yaml']
        for cand in cands:
            p = os.path.join(self.folder, cand)
            if os.path.isfile(p):
                return p
        raise LookupError(f'artifact or file not found: {ref} (in {self.folder})')

    def text(self, ref):
        p = self.path(ref)
        t = open(p, encoding='utf-8').read()
        self.used[p] = self._version(p, t)
        return t

    def data(self, ref):
        t = self.text(ref)
        p = self.path(ref)
        return front_matter(t) if p.endswith('.md') else yaml.safe_load(t)

    @staticmethod
    def _version(p, t):
        d = front_matter(t) if p.endswith('.md') else (yaml.safe_load(t) or {})
        if isinstance(d, dict):
            if 'version' in d:
                return d['version']
            if isinstance(d.get('info'), dict):
                return d['info'].get('version')
        return None


HEADING = re.compile(r'^(#{1,6})\s')
FENCE = re.compile(r'^\s*(?:[-*]\s+)?(`{3,}|~{3,})')


def _levels(lines):
    """Heading level of each line, 0 for one that is no heading; a `# comment` in a fenced code block is none."""
    out, fence = [], None
    for line in lines:
        f = FENCE.match(line)
        if fence:
            if f and f.group(1).startswith(fence) and line.strip() == f.group(1):
                fence = None
            out.append(0)
        elif f:
            fence = f.group(1)
            out.append(0)
        else:
            h = HEADING.match(line)
            out.append(len(h.group(1)) if h else 0)
    return out


def _block(lines, levels, i):
    """The heading at line i with everything under it, down to the next heading of the same or a higher level."""
    end = next((j for j in range(i + 1, len(lines)) if 0 < levels[j] <= levels[i]), len(lines))
    return '\n'.join(lines[i:end]).rstrip()


def md_section(text, number):
    """Section whose heading starts with `number` (e.g. '5.3' or '3'), down to the next heading of same or higher level."""
    lines = text.split('\n')
    levels = _levels(lines)
    pat = re.compile(r'^(#{1,6})\s+' + re.escape(number) + r'\.?(\s|$)')
    for i, line in enumerate(lines):
        if levels[i] and pat.match(line):
            return _block(lines, levels, i)
    raise LookupError(f'section §{number} not found')


def md_item(text, item_id):
    """Definition of an item by its anchor: a heading block, a table row with the table header, or a list item with its sub-lines."""
    lines = text.split('\n')
    levels = _levels(lines)
    tag = f'<a id="{anchor(item_id)}"></a>'
    for i, line in enumerate(lines):
        if tag not in line:
            continue
        if levels[i]:
            return _block(lines, levels, i)
        if line.lstrip().startswith('|'):
            start = i
            while start > 0 and lines[start - 1].lstrip().startswith('|'):
                start -= 1
            header = lines[start:start + 2]
            return '\n'.join(header + ([line] if i >= start + 2 else [])).rstrip()
        stripped = line.lstrip()
        if stripped.startswith(('- ', '* ')):
            indent = len(line) - len(stripped)
            out = [line]
            for nxt in lines[i + 1:]:
                if nxt.strip() and (len(nxt) - len(nxt.lstrip())) <= indent:   # a blank line doesn't end the item
                    break
                out.append(nxt)
            return '\n'.join(out).rstrip()
        return line
    raise LookupError(f'item {item_id} not found')


def json_pointer(doc, pointer):
    node = doc
    for part in [p for p in pointer.lstrip('/').split('/') if p != ''] if pointer not in ('', '/') else []:
        part = part.replace('~1', '/').replace('~0', '~')
        if isinstance(node, list):
            node = node[int(part)]
        elif isinstance(node, dict) and part in node:
            node = node[part]
        else:
            raise LookupError(f'JSON pointer not found: {pointer}')
    return node


def refs_closure(doc, node):
    """All internal $refs reachable from node, transitively; sorted for determinism."""
    seen, todo = set(), [node]
    while todo:
        n = todo.pop()
        if isinstance(n, dict):
            for k, v in n.items():
                if k == '$ref' and isinstance(v, str) and v.startswith('#/') and v not in seen:
                    seen.add(v)
                    todo.append(json_pointer(doc, v[1:]))
                else:
                    todo.append(v)
        elif isinstance(n, list):
            todo.extend(n)
    return sorted(seen)


def dump(data):
    return yaml.safe_dump(data, sort_keys=False, allow_unicode=True, width=120).rstrip()


def glob_re(glob):
    """Path glob with ** support -> compiled regex (POSIX paths, relative to the repository root)."""
    out, i = '', 0
    while i < len(glob):
        if glob.startswith('**/', i):
            out += '(?:.*/)?'; i += 3
        elif glob.startswith('**', i):
            out += '.*'; i += 2
        elif glob[i] == '*':
            out += '[^/]*'; i += 1
        elif glob[i] == '?':
            out += '[^/]'; i += 1
        else:
            out += re.escape(glob[i]); i += 1
    return re.compile(out + r'\Z')


def matches(path, globs):
    return any(glob_re(g).match(path) for g in globs)


def overlaps(glob, globs):
    """True if a path or glob may share a path with any of globs (either one matches the other's text)."""
    return any(glob_re(g).match(glob) or glob_re(glob).match(g) for g in globs)


CASE = re.compile(r'\b(TC-\d+\.\d+\.\d+)\b')                     # TC-4.4.1 anywhere in a test name
CASE_US = re.compile(r'(?i)tc_(\d+)_(\d+)_(\d+)(?!\d)')           # tc_4_4_1 at the start, where names can't hold dots


def case_in_name(name):
    """Case ID a test name carries, normalised to TC-x.y.z, or None (conventions: Task execution)."""
    m = CASE.match(name.strip()) or CASE.search(name)
    if m:
        return m.group(1)
    m = CASE_US.match(name.strip())
    return 'TC-' + '.'.join(m.groups()) if m else None


TST_CASE = re.compile(r'\b(TST-\d{3})[ /:_]+(TC-\d+\.\d+\.\d+)\b')        # TST-002 TC-1.2.1 (L-041)
TST_CASE_US = re.compile(r'(?i)\btst_(\d{3})_tc_(\d+)_(\d+)_(\d+)(?!\d)')      # tst_002_tc_1_2_1


def case_ref_in_name(name):
    """(Test design id or None, case id) that a test name carries, or None. A name starts with its Test design
    (`TST-002 TC-1.2.1 …`, or `tst_002_tc_1_2_1_…`) when its case ID also exists in an earlier Test design; a bare
    ID means the Test design that defined it first (conventions: Task execution; L-041)."""
    s = name.strip()
    m = TST_CASE.search(s)
    if m:
        return m.group(1), m.group(2)
    m = TST_CASE_US.search(s)
    if m:
        return f'TST-{m.group(1)}', 'TC-' + '.'.join(m.groups()[1:])
    c = case_in_name(s)
    return (None, c) if c else None


ARTIFACT_DIRS = ('artifacts', 'archive')   # sdlc/archive/: where `sdlc/run archive` (0.4–0.6, L-056) moved a Brief;
                                            # read like sdlc/artifacts/ until `sdlc/run retire` deletes it (L-063)


def artifact_tops(root):
    """The folders that hold artifact files: sdlc/artifacts/ and sdlc/archive/ (left by framework 0.4–0.6)."""
    return [os.path.join(root, 'sdlc', d) for d in ARTIFACT_DIRS]


# ---------------------------------------------------------------- the register of retired artifacts (L-063)
REGISTER = os.path.join('sdlc', 'features', 'register.yaml')


def register(root):
    """ID -> entry of every retired artifact (`sdlc/features/register.yaml`, written by `sdlc/run retire`): what the
    tools still need of an artifact whose file is gone (type, title, version, status, parents, brief, and per kind:
    a Change proposal's items, features, supersedes and covers, a Test design's case ids, a Plan's milestones)."""
    p = os.path.join(root, REGISTER)
    if not os.path.isfile(p):
        return {}
    return {str(k): (v or {}) for k, v in ((yaml.safe_load(open(p, encoding='utf-8')) or {}).get('retired') or {}).items()}


def artifact_meta(root, art_id):
    """Front matter (or YAML) of an artifact by ID: its file if it has one, else its register entry (with `retired`
    true and `parents` as [{'id': …}]). Raises LookupError when neither has it."""
    try:
        p = find_artifact(root, art_id)
    except LookupError:
        e = register(root).get(art_id)
        if e is None:
            raise
        out = dict(e)
        out['parents'] = [{'id': x} for x in e.get('parents') or []]
        out['retired'] = True
        return out
    t = open(p, encoding='utf-8').read()
    return (front_matter(t) if p.endswith('.md') else yaml.safe_load(t)) or {}


def known_ids(root):
    """Every artifact ID with a file under sdlc/artifacts/, sdlc/archive/ or sdlc/releases/, or in the register."""
    out = set(register(root))
    for base in ('artifacts', 'archive', 'releases'):
        for _, _, files in os.walk(os.path.join(root, 'sdlc', base)):
            out |= {m.group(1) for f in files for m in [re.fullmatch(r'([A-Z]+-\d+)\.(?:md|yaml)', f)] if m}
    return out


def owned_cps(root):
    """Change proposals the feature folders own: every one some sdlc/features/*/spec.md lists in `change_proposals`.
    From its consolidation on, the folders are the source of truth for its items, cases, screens and design (L-063)."""
    cps = set()
    for p in glob.glob(os.path.join(root, 'sdlc', 'features', '*', 'spec.md')):
        cps |= {str(c) for c in (front_matter(open(p, encoding='utf-8').read()) or {}).get('change_proposals') or []}
    return cps


def feature_cases(root):
    """'TST-NNN/TC-…' -> case, from every feature folder's tests.yaml: the current cases of the owned Change proposals."""
    out = {}
    for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'features', '*', 'tests.yaml'))):
        for c in (yaml.safe_load(open(p, encoding='utf-8')) or {}).get('cases') or []:
            if isinstance(c, dict) and c.get('id'):
                out.setdefault(str(c['id']), {k: v for k, v in c.items() if k != 'id'})
    return out


def test_design_cases(root):
    """{TST id: set of case ids} of every Test design under sdlc/artifacts/ and sdlc/archive/, of the feature folders'
    tests.yaml, and of the register (a retired Test design's case ids)."""
    out = {}
    for p in [p for top in artifact_tops(root) for p in glob.glob(os.path.join(top, '*', 'TST-*.yaml'))]:
        d = yaml.safe_load(open(p, encoding='utf-8')) or {}
        out[str(d.get('id') or os.path.basename(p)[:-5])] = {c['id'] for c in d.get('test_cases') or []}
    for ref in feature_cases(root):
        tst, _, cid = ref.partition('/')
        out.setdefault(tst, set()).add(cid)
    for aid, e in register(root).items():
        if aid.startswith('TST-'):
            out.setdefault(aid, set()).update(str(c) for c in e.get('cases') or [])
    return out


def first_design(root):
    """{case id: the lowest-numbered Test design that has it}: what a bare case ID in a test name means."""
    out = {}
    for tst, ids in sorted(test_design_cases(root).items()):
        for c in ids:
            out.setdefault(c, tst)
    return out


def resolve_case(ref, first):
    """(Test design, case id) of a case_ref_in_name() result: a bare ID resolves to its first Test design (or None)."""
    tst, cid = ref
    return (tst or first.get(cid), cid)


def needs_prefix(root, tst_id):
    """Case ids of `tst_id` that an earlier Test design also has: their tests' names must carry `tst_id`."""
    first = first_design(root)
    return {c for c in test_design_cases(root).get(tst_id, set()) if first.get(c) != tst_id}


def case_source_re(case_id, tst=None):
    """Regex finding a case ID in test source text, in the dotted form or the underscore form (tc_4_4_1). With `tst`,
    only the form that carries the Test design (TST-002 TC-1.2.1, tst_002_tc_1_2_1), for an ID an earlier Test design
    also has (L-041)."""
    if tst:
        us = f'tst_{tst[4:]}_tc_' + case_id[3:].replace('.', '_')
        return re.compile(r'(?<![\w.])' + re.escape(tst) + r'[ /:_]+' + re.escape(case_id) + r'(?!\.?\d)|(?i:(?<![\w.])'
                          + re.escape(us) + r'(?!\d))')
    us = 'tc_' + case_id[3:].replace('.', '_')
    return re.compile(r'(?<![\w.])' + re.escape(case_id) + r'(?!\.?\d)|(?i:(?<![\w.])' + re.escape(us) + r'(?!\d))')


def find_root(start):
    """Repository root = nearest ancestor folder containing sdlc/conventions.md."""
    d = os.path.abspath(start)
    while True:
        if os.path.isfile(os.path.join(d, 'sdlc', 'conventions.md')):
            return d
        parent = os.path.dirname(d)
        if parent == d:
            raise LookupError('repository root not found (no sdlc/conventions.md above the plan)')
        d = parent


def load_scope(root):
    p = os.path.join(root, 'sdlc', 'scope.yaml')
    return yaml.safe_load(open(p)) if os.path.isfile(p) else None


REVIEW_MODES = ('ai', 'two_ai', 'human')   # the values of a Plan task's `review` (Review rule 6)
FIRST_TASK = 'first implementing task of '


def effective_review(plan, task, scope):
    """Review rule 6. Returns (mode, reason). For `two_ai` the reason is what the task would need a human for without it."""
    if task['executor'] == 'human':
        return 'none', 'human task: the human confirms its definition of done'
    if task.get('review') == 'two_ai':
        mode, why = effective_review(plan, {**task, 'review': None}, scope)
        return 'two_ai', why if mode == 'human' and not why.startswith(FIRST_TASK) else 'the Plan asks for two AI reviewers'
    if task.get('review'):
        return task['review'], 'set in the plan'
    if task['type'] in ('infra', 'release'):
        return 'human', f"type {task['type']}"
    if scope:
        sensitive = [c for c in task['components'] if (scope.get('components', {}).get(c) or {}).get('review') == 'human']
        if sensitive:
            return 'human', 'touches ' + ', '.join(sensitive) + ' (review: human in sdlc/scope.yaml)'
    firsts = {}
    for t in plan['tasks']:
        if t['executor'] == 'agent' and t['type'] != 'test':
            firsts.setdefault(t['milestone'], t['id'])
    if firsts.get(task['milestone']) == task['id']:
        return 'human', f"{FIRST_TASK}{task['milestone']}"
    if not scope:
        return 'ai', 'default; unverified for identity/deletion/permissions because sdlc/scope.yaml does not exist yet'
    return 'ai', 'default'


# ---------------------------------------------------------------- task renumbering (conventions: Plan rule 13)
# A merge taken back by the hands-off run (sdlc/run watch), or by hand with `git revert`: the title it undoes
REVERT_RE = re.compile(r'^Revert "?(.+?)"?(?:\s+\(#\d+\))?\s*$')
TASK_TITLE = re.compile(r'^(PLAN-\d{3})/(TASK-\d+):\s*(.*?)(?:\s+\(#\d+\))?\s*$')   # change-request title


def renumberings(plan):
    """The plan's `renumbered` entries, oldest first."""
    return sorted(plan.get('renumbered') or [], key=lambda r: r['plan_version'])


def map_task_id(plan, tid, versions=None):
    """Old task id -> current id, through each renumbering in order (only those in `versions`, if given)."""
    for r in renumberings(plan):
        if versions is None or r['plan_version'] in versions:
            tid = (r.get('map') or {}).get(tid, tid)
    return tid


def renumbering_commits(root, plan_path, plan, ref='HEAD'):
    """plan_version -> (commit, committer time) of the first commit on `ref` whose plan file carries that
    renumbering. A renumbering that isn't on `ref` yet is left out: everything on `ref` predates it."""
    want = {r['plan_version'] for r in renumberings(plan)}
    rel = os.path.relpath(plan_path, root).replace(os.sep, '/')
    out = {}
    if not want:
        return out
    log = subprocess.run(['git', 'log', '--reverse', '--format=%H %ct', ref, '--', rel], cwd=root,
                         capture_output=True, text=True)
    for line in log.stdout.splitlines():
        sha, ct = line.split()
        shown = subprocess.run(['git', 'show', f'{sha}:{rel}'], cwd=root, capture_output=True, text=True)
        if shown.returncode != 0:
            continue
        old = yaml.safe_load(shown.stdout) or {}
        for r in old.get('renumbered') or []:
            if r.get('plan_version') in want and r['plan_version'] not in out:
                out[r['plan_version']] = (sha, int(ct))
        if len(out) == len(want):
            break
    return out


def merged_from_log(plan, titles):
    """The tasks merged according to the protected branch's titles, newest first (`git log --format=%s`). A task whose merge
    was reverted since isn't merged: its tests went with it."""
    done, undone = set(), set()
    for title in titles:
        back = REVERT_RE.match(title.strip())
        tid = task_from_title(plan, back.group(1) if back else title)[0]
        if back and tid and tid not in done:
            undone.add(tid)
        elif tid and tid not in undone:
            done.add(tid)
    return done


def task_from_title(plan, title):
    """Task of an open change request titled 'PLAN-NNN/TASK-n: <task title>' -> (current id, warning or None).
    The number is mapped only when the title text matches the mapped task's title and not TASK-n's own title;
    the latest renumberings are tried first, so a title written between two renumberings maps once."""
    m = TASK_TITLE.match(title.strip())
    if not m or m.group(1) != plan['id']:
        return None, None
    tid, text = m.group(2), m.group(3)
    titles = {t['id']: t['title'] for t in plan['tasks']}
    vs = [r['plan_version'] for r in renumberings(plan)]
    for k in range(len(vs), -1, -1):            # no map, the last map, the last two, ... all maps
        cand = map_task_id(plan, tid, set(vs[k:]))
        if titles.get(cand) == text:
            return cand, (None if cand == tid else
                          f'title uses {tid}, renumbered to {cand} in {plan["id"]} v{vs[-1]}')
    if tid not in titles and map_task_id(plan, tid) in titles:
        return map_task_id(plan, tid), f'{tid} is not in {plan["id"]} v{plan.get("version")}; renumbered to {map_task_id(plan, tid)}'
    return tid, None


def case_owners(plan):
    impl, writer = {}, {}
    for t in plan['tasks']:
        for c in t.get('tests', []):
            impl[c] = t['id']
        for c in t.get('writes_tests', []):
            writer[c] = t['id']
    return impl, writer


# ---------------------------------------------------------------- usage attribution (conventions: Usage rule 3)
PHASES = ('intake', 'proposal', 'test_design', 'architecture', 'ux', 'planning', 'orchestration', 'implementation', 'review',
          'acceptance', 'release', 'feedback', 'fastlane', 'constitution', 'framework')


def run_mode(root, subject):
    """How the Brief of `subject` runs (sdlc/run.yaml → autonomy): `supervised`, `autonomous` or `hands_off`."""
    p = os.path.join(root, 'sdlc', 'run.yaml')
    cfg = (yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None) or {}
    auto = cfg.get('autonomy') or {}
    mode = str(auto.get('mode') or 'supervised')
    briefs = list(auto.get('briefs') or []) + (list(cfg.get('parallel_briefs') or {}) if mode == 'hands_off' else [])   # those need no entry
    try:
        return mode if mode in ('autonomous', 'hands_off') and brief_of(root, subject) in briefs else 'supervised'
    except LookupError:
        return 'supervised'


PACES = ('fast', 'standard')   # Brief rule 9


def brief_pace(root, subject):
    """How the Brief of `subject` is built hands-off: `fast` or `standard`, the PM's choice in its front matter (Brief rule 9); None
    without one."""
    try:
        brief = brief_of(root, subject)
        said = artifact_meta(root, brief).get('pace') if brief else None
    except LookupError:
        return None
    return said if said in PACES else None


def setup_and_final(plan):
    """(setup, final): the ids of a Plan's human tasks done before the agents start, and of those done after the last agent
    task (Plan rule 19), from each task's `when`."""
    human = [t for t in plan.get('tasks') or [] if t.get('executor') == 'human']
    return [t['id'] for t in human if t.get('when') == 'setup'], [t['id'] for t in human if t.get('when') != 'setup']


def dropped_tasks(root, plan_id):
    """The Plan's tasks that the human left out of the Brief at the end of a hands-off run (`sdlc/run aside --drop`): the
    `dropped` entries of the digests in sdlc/autonomy/."""
    out = set()
    folder = os.path.join(root, 'sdlc', 'autonomy')
    for f in sorted(os.listdir(folder)) if os.path.isdir(folder) else []:
        if f.endswith('.yaml'):
            for e in (yaml.safe_load(open(os.path.join(folder, f), encoding='utf-8')) or {}).get('entries') or []:
                m = re.fullmatch(rf'{re.escape(plan_id)}/(TASK-\d+)', str(e.get('subject') or ''))
                if m and e.get('kind') == 'dropped':
                    out.add(m.group(1))
    return out


def find_artifact(root, art_id):
    """Path of an artifact file by ID under sdlc/artifacts/, sdlc/archive/ or sdlc/releases/ (<ID>.md or <ID>.yaml). A
    retired artifact has no file: `artifact_meta` reads its register entry."""
    hits = []
    for base in ('artifacts', 'archive', 'releases'):
        top = os.path.join(root, 'sdlc', base)
        for d, _, files in os.walk(top):
            for ext in ('.md', '.yaml'):
                if f'{art_id}{ext}' in files:
                    hits.append(os.path.join(d, f'{art_id}{ext}'))
    if not hits:
        raise LookupError(f'artifact {art_id} not found under sdlc/artifacts or sdlc/releases')
    if len(hits) > 1:
        raise LookupError(f'artifact {art_id} found more than once: {hits}')
    return hits[0]


def _load(path):
    t = open(path, encoding='utf-8').read()
    return front_matter(t) if path.endswith('.md') else (yaml.safe_load(t) or {})


def _parent(data, prefix):
    for p in data.get('parents', []) or []:
        if str(p.get('id', '')).startswith(prefix):
            return p['id']
    return None


def _case_verifies(root, case_id):
    """The first item a test case verifies (CP-NNN/US-n.AC-m), from the feature folders' tests.yaml, then the Test
    designs under sdlc/artifacts/, or None."""
    for ref, c in feature_cases(root).items():
        if ref.split('/')[-1] == case_id and c.get('verifies'):
            return c['verifies'][0]
    for path in [p for top in artifact_tops(root) for p in glob.glob(os.path.join(top, '**', 'TST-*.yaml'), recursive=True)]:
        d = yaml.safe_load(open(path, encoding='utf-8')) or {}
        for c in d.get('test_cases') or []:
            if c.get('id') == case_id and c.get('verifies'):
                return c['verifies'][0]
    return None


def brief_of(root, subject, _seen=None):
    """Brief ID that a subject belongs to, or None for product-level work (constitution, framework).
    subject: 'CP-001 v2', 'PLAN-001/TASK-7', 'ACC-001-MS-1', 'REL-001', 'FBK-002', 'FLC-003', 'CON', 'framework'."""
    seen = _seen or set()
    s = subject.strip().split()[0]
    if s in seen:
        raise LookupError(f'cycle while attributing {subject}')
    seen.add(s)
    if s in ('CON', 'framework', 'product') or s.startswith('CON/'):
        return None
    if re.fullmatch(r'REL-\d+(?:/.*)?', s):   # a release is its own step, shipping any Briefs' milestones (L-060)
        return None
    m = re.fullmatch(r'(PLAN-\d+)/TASK-\d+', s)
    if m:
        return brief_of(root, m.group(1), seen)
    m = re.fullmatch(r'ACC-(\d+)-MS-\d+', s)
    if m:
        return brief_of(root, f'PLAN-{m.group(1)}', seen)
    m = re.fullmatch(r'(CP|UXD|ARCH|TST|PLAN|BRF|FBK|FLC)-\d+(?:/.*)?', s)
    if not m:
        raise LookupError(f'unrecognised subject: {subject!r}')
    art = s.split('/')[0]
    kind = m.group(1)
    if kind == 'BRF':
        artifact_meta(root, art)
        return art
    d = artifact_meta(root, art)
    if d.get('retired') and d.get('brief'):   # the register keeps what retire worked out (L-063)
        return d['brief']
    if kind == 'CP':
        nxt = _parent(d, 'BRF-')
    elif kind in ('ARCH', 'TST', 'UXD'):
        nxt = _parent(d, 'CP-')
    elif kind == 'PLAN':
        nxt = _parent(d, 'ARCH-')
    elif kind == 'FBK':
        nxt = d.get('brief')
    else:  # FLC
        aff = d.get('affects') or {}
        items = [x for k in ('acceptance_criteria', 'rules', 'nfrs') for x in (aff.get(k) or [])]
        if not items and aff.get('test_cases'):   # a test-only change (FLC-021): the AC its first case verifies
            ac = _case_verifies(root, str(aff['test_cases'][0]).split('/')[-1])
            if not ac:
                raise LookupError(f'{art}: affects only test case {aff["test_cases"][0]}, which no Test design defines')
            items = [ac]
        if not items:
            return None
        nxt = items[0].split('/')[0]
    if not nxt:
        raise LookupError(f'{art}: no parent to follow')
    return brief_of(root, nxt, seen)


# The context entry forms build_context.py resolves (keep in step with its resolve()): a contract or YAML pointer, a file in
# the artifacts folder, a Test design's strategy or cases, a Markdown section (optionally one item in it), or one item.
CONTEXT_FORMS = (
    r'\S+\.ya?ml#/.*',
    r'\S+\.(ya?ml|md)',
    r'[A-Z]+-\d+ strategy',
    r'[A-Z]+-\d+ cases in (tests|writes_tests)',
    r'[A-Z]+-\d+ §[\d.]+ [A-Z]+-[\d.]+(?:\.AC-\d+)?',
    r'[A-Z]+-\d+ §[\d.]+',
    r'[A-Z]+-\d+/[A-Z]+-\d+(?:\.AC-\d+)?',
)


def context_form_ok(entry):
    """True when build_context.py can resolve a context entry of this form (it still checks that the target exists)."""
    return any(re.fullmatch(f, entry.strip()) for f in CONTEXT_FORMS)


# ---------------------------------------------------------------- changes to earlier Change proposals (conventions: Change proposal rule 10)
SUPERSEDES = re.compile(r'`supersedes:\s*([^`]+)`')
ITEM_DEF = re.compile(r'<a id="[^"]+"></a>\**((?:US-\d+\.AC-\d+)|(?:BR-\d+)|(?:NFR-\d+))\b')
CP_ITEM = re.compile(r'(CP-\d+)/((?:US-\d+\.AC-\d+)|(?:BR-\d+)|(?:NFR-\d+))$')


def _plain(text):
    return re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', text)


def proposal_items(text):
    """Item definitions of a Change proposal: id -> {'line', 'story' (US-n for an AC), 'stories' (a BR's 'Applies to'),
    'supersedes' [CP-NNN/ITEM, ...]}."""
    items, story = {}, None
    for line in text.split('\n'):
        h = re.match(r'^###\s+<a id="us-\d+"></a>(US-\d+)\b', line)
        if h:
            story = h.group(1)
        m = ITEM_DEF.search(line)
        if not m:
            continue
        iid = m.group(1)
        sup = [s.strip() for g in SUPERSEDES.findall(line) for s in g.split(',') if s.strip()]
        items[iid] = {'line': line, 'story': iid.split('.')[0] if iid.startswith('US-') else None,
                      'stories': re.findall(r'\bUS-\d+\b', _plain(line)) if iid.startswith('BR-') else [],
                      'supersedes': sup}
    return items


def story_caps(text):
    """US-n -> [BRF-NNN/CAP-m] from each story's '**Covers:**' line."""
    out, story = {}, None
    for line in text.split('\n'):
        h = re.match(r'^###\s+<a id="us-\d+"></a>(US-\d+)\b', line)
        if h:
            story = h.group(1)
        if story and line.lstrip().startswith('- **Covers:**'):
            out[story] = re.findall(r'\bBRF-\d+/CAP-\d+\b', _plain(line))
    return out


def all_proposals(root):
    """CP id -> (path, front matter, text) for every Change proposal file under sdlc/artifacts/ and sdlc/archive/. A
    retired one has no text: `proposal_metas` and `supersessions` read its register entry."""
    out = {}
    for d, _, files in (w for top in artifact_tops(root) for w in os.walk(top)):
        for f in files:
            m = re.fullmatch(r'(CP-\d+)\.md', f)
            if m:
                p = os.path.join(d, f)
                t = open(p, encoding='utf-8').read()
                out[m.group(1)] = (p, front_matter(t), t)
    return out


def proposal_metas(root):
    """CP id -> front matter of every Change proposal: its file, else its register entry (retired, L-063)."""
    out = {cp: fm for cp, (_, fm, _) in all_proposals(root).items()}
    for aid in register(root):
        if aid.startswith('CP-') and aid not in out:
            out[aid] = artifact_meta(root, aid)
    return out


def proposal_view(root, cp):
    """(front matter, items as proposal_items gives them, story -> capabilities as story_caps gives them) of a Change
    proposal: from its file, else from its register entry (retired, L-063). None when it is neither."""
    props = all_proposals(root)
    if cp in props:
        return props[cp][1], proposal_items(props[cp][2]), story_caps(props[cp][2])
    e = register(root).get(cp)
    if e is None:
        return None
    sup = e.get('supersedes') or {}
    items = {str(i): {'line': '', 'story': str(i).split('.')[0] if str(i).startswith('US-') else None,
                      'stories': [str(x) for x in st or []], 'supersedes': [str(x) for x in sup.get(i) or []]}
             for i, st in (e.get('items') or {}).items()}
    return artifact_meta(root, cp), items, {str(k): [str(x) for x in v or []] for k, v in (e.get('covers') or {}).items()}


def proposal_item_ids(root, cp):
    """The item ids (US-n.AC-m, BR-n, NFR-n) a Change proposal defines: from its file, else its register entry."""
    v = proposal_view(root, cp)
    return set(v[1]) if v else set()


def register_entry(root, path):
    """What the register keeps of an artifact file about to be retired (L-063): id -> entry."""
    t = open(path, encoding='utf-8').read()
    d = (front_matter(t) if path.endswith('.md') else yaml.safe_load(t)) or {}
    aid = str(d.get('id') or os.path.splitext(os.path.basename(path))[0])
    e = {'type': d.get('type'), 'title': d.get('title'), 'version': d.get('version'), 'status': d.get('status'),
         'parents': [str(p.get('id')) for p in d.get('parents') or [] if isinstance(p, dict) and p.get('id')],
         'path': os.path.relpath(path, root).replace(os.sep, '/')}
    try:
        e['brief'] = brief_of(root, aid)
    except LookupError:
        e['brief'] = None
    kind = aid.split('-')[0]
    if kind == 'CP':
        items = proposal_items(t)
        e['features'] = [str(f) for f in d.get('features') or []]
        e['items'] = {i: it['stories'] for i, it in items.items()}
        e['supersedes'] = {i: it['supersedes'] for i, it in items.items() if it['supersedes']}
        e['covers'] = story_caps(t)
    elif kind == 'TST':
        e['cases'] = [str(c.get('id')) for c in d.get('test_cases') or [] if isinstance(c, dict)]
    elif kind == 'PLAN':
        e['milestones'] = [str(m.get('id')) for m in d.get('milestones') or [] if isinstance(m, dict)]
    elif kind == 'BRF':
        e['related'] = [str(r) for r in d.get('related') or []]
    elif kind == 'FLC':
        e['resolves_questions'] = [str(q) for q in d.get('resolves_questions') or []]
    return aid, {k: v for k, v in e.items() if v not in (None, [], {})}


def supersessions(root, approved_only=True):
    """Earlier item -> superseding item, from the `supersedes:` tags of (approved) Change proposals, and the register's
    record of a retired one's: {'CP-001/US-4.AC-10': 'CP-002/US-1.AC-1', ...}."""
    out = {}
    for sid, (_, fm, text) in sorted(all_proposals(root).items()):
        if approved_only and fm.get('status') != 'approved':
            continue
        for iid, it in proposal_items(text).items():
            for old in it['supersedes']:
                out.setdefault(old, f'{sid}/{iid}')
    for sid, e in sorted(register(root).items()):
        if sid.startswith('CP-') and sid not in all_proposals(root):
            for iid, olds in (e.get('supersedes') or {}).items():
                for old in olds or []:
                    out.setdefault(str(old), f'{sid}/{iid}')
    return out


def all_cases(root):
    """'TST-NNN/TC-x.y.z' -> case, for every Test design file under sdlc/artifacts/ and sdlc/archive/, with a feature
    folder's copy in place of the file's once its Change proposal is consolidated: the folder owns it, and a fast-lane
    change edits it there (L-063). Case ids are unique per Test design only."""
    out = {}
    for d, _, files in (w for top in artifact_tops(root) for w in os.walk(top)):
        for f in files:
            m = re.fullmatch(r'(TST-\d+)\.yaml', f)
            if m:
                for c in (yaml.safe_load(open(os.path.join(d, f), encoding='utf-8')) or {}).get('test_cases') or []:
                    out[f"{m.group(1)}/{c['id']}"] = c
    for ref, c in feature_cases(root).items():
        row = {'id': ref.split('/', 1)[1]}
        row.update(c)
        out[ref] = row
    return out


def retired_cases(root, by_proposal=None):
    """Cases whose first `verifies` item is superseded by an approved Change proposal (only by `by_proposal`, if given):
    'TST-NNN/TC-x.y.z' -> superseding item."""
    sup = supersessions(root)
    return {ref: sup[c['verifies'][0]] for ref, c in all_cases(root).items()
            if c.get('verifies') and c['verifies'][0] in sup
            and (by_proposal is None or sup[c['verifies'][0]].startswith(by_proposal + '/'))}


# ---------------------------------------------------------------- Feature Specs (conventions: Feature Spec)
FEATURE_NAME = re.compile(r'^(new:)?([a-z0-9]+(?:-[a-z0-9]+)*)$')


def proposal_features(meta):
    """The feature names a Change proposal's `features` maps it to, without the `new:` mark: ['logging', …]."""
    out = []
    for f in meta.get('features') or []:
        m = FEATURE_NAME.match(str(f).strip())
        if m:
            out.append(m.group(2))
    return out


def feature_specs(root):
    """Feature name -> front matter of the spec.md of every feature folder under sdlc/features/ (L-054)."""
    out = {}
    for p in sorted(glob.glob(os.path.join(root, 'sdlc', 'features', '*', 'spec.md'))):
        out[os.path.basename(os.path.dirname(p))] = front_matter(open(p, encoding='utf-8').read()) or {}
    return out


def proposal_plans(root, cp):
    """(plan id, plan) of every Plan whose Architecture's parent is Change proposal `cp`."""
    out = []
    for d, _, files in (w for top in artifact_tops(root) for w in os.walk(top)):
        for f in sorted(files):
            if not re.fullmatch(r'PLAN-\d+\.yaml', f):
                continue
            plan = yaml.safe_load(open(os.path.join(d, f), encoding='utf-8')) or {}
            arch = next((p['id'] for p in plan.get('parents') or [] if str(p.get('id', '')).startswith('ARCH-')), None)
            try:
                ameta = front_matter(open(find_artifact(root, arch), encoding='utf-8').read()) if arch else {}
            except LookupError:
                ameta = {}
            if cp in [p.get('id') for p in (ameta or {}).get('parents') or []]:
                out.append((plan.get('id', f[:-5]), plan))
    return out


def milestones_not_accepted(root, plan_id, plan):
    """The Plan's milestones without an accepted acceptance report (sdlc/releases/ACC-<plan number>-MS-n.yaml)."""
    left = []
    for ms in plan.get('milestones') or []:
        p = os.path.join(root, 'sdlc', 'releases', f"ACC-{plan_id.split('-', 1)[1]}-{ms['id']}.yaml")
        doc = yaml.safe_load(open(p, encoding='utf-8')) if os.path.isfile(p) else None
        if ((doc or {}).get('pm_signoff') or {}).get('decision') != 'accepted':
            left.append(f"{plan_id}/{ms['id']}")
    return left


def consolidation(root, cp, meta=None):
    """Where Change proposal `cp` stands on its way into the Feature Specs:
    {'features': names it maps to, 'pending': names whose Feature Spec doesn't list it yet, 'plans': its Plan ids,
     'not_accepted': milestones still to accept}. Consolidated when it has features and nothing is pending."""
    if meta is None:
        meta = front_matter(open(find_artifact(root, cp), encoding='utf-8').read()) or {}
    names = proposal_features(meta)
    specs = feature_specs(root)
    pending = [n for n in names if cp not in [str(c) for c in (specs.get(n) or {}).get('change_proposals') or []]]
    plans = proposal_plans(root, cp)
    return {'features': names, 'pending': pending, 'plans': [p for p, _ in plans],
            'not_accepted': [m for p, pl in plans for m in milestones_not_accepted(root, p, pl)]}
