"""Build the context packet for one Plan task (sdlc/agents/context-packet.md).
Usage: build_context.py <PLAN-NNN.yaml> <TASK-n> --role implementation-test|coder|reviewer [-o packet.md] [--allow-draft]
Deterministic: the same inputs give byte-identical output. Exit code 1 if any reference can't be resolved
or an input artifact is not approved."""
import argparse, hashlib, os, re, sys, yaml
from sdlc_lib import (Artifacts, md_section, md_item, json_pointer, refs_closure, dump, sha256,
                      find_root, load_scope, effective_review, all_cases, retired_cases)

ROLES = ('implementation-test', 'coder', 'reviewer')
METHODS = ('get', 'put', 'post', 'delete', 'patch', 'head', 'options')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('plan'); ap.add_argument('task')
    ap.add_argument('--role', required=True, choices=ROLES)
    ap.add_argument('-o', '--out'); ap.add_argument('--allow-draft', action='store_true')
    a = ap.parse_args()

    root = find_root(os.path.dirname(os.path.abspath(a.plan)))
    plan = yaml.safe_load(open(a.plan, encoding='utf-8'))
    tasks = {t['id']: t for t in plan['tasks']}
    if a.task not in tasks:
        sys.exit(f'error: {a.task} not in {plan["id"]}')
    task = tasks[a.task]
    arts = Artifacts(os.path.dirname(os.path.abspath(a.plan)))
    arts.used[os.path.abspath(a.plan)] = plan.get('version')
    errors = []

    # --- input artifacts must be approved at the stated versions
    parents = {p['id']: p['version'] for p in plan['parents']}
    if plan.get('status') != 'approved':
        errors.append(f"{plan['id']} is {plan.get('status')}, not approved")
    for pid, ver in parents.items():
        d = arts.data(pid)
        if d.get('status') != 'approved':
            errors.append(f'{pid} is {d.get("status")}, not approved')
        if d.get('version') != ver:
            errors.append(f'{plan["id"]} expects {pid} v{ver}, found v{d.get("version")}')
    des_id = next(p for p in parents if p.startswith('ARCH-'))
    tst_id = next(p for p in parents if p.startswith('TST-'))
    des = arts.data(des_id); tst = arts.data(tst_id)
    spec_id = next(p['id'] for p in des['parents'] if p['id'].startswith('CP-'))
    contract_file = des['contracts'][0]
    contract = yaml.safe_load(arts.text(contract_file))
    if errors and not a.allow_draft:
        sys.exit('error: ' + '; '.join(errors))
    for e in errors:
        print(f'warning (--allow-draft): {e}', file=sys.stderr)
    errors = []

    included = {}               # key -> section title, so each item appears once
    sections = []

    def add(title, blocks):
        body = []
        for key, label, content in blocks:
            if key in included:
                body.append(f'### {label}\n(included above in "{included[key]}")')
                continue
            included[key] = title
            body.append(f'### {label}\n{content}')
        if body:
            sections.append(f'## {title}\n\n' + '\n\n'.join(body))

    def yaml_block(x):
        return '```yaml\n' + dump(x) + '\n```'

    def contract_slice(pointer):
        out = {pointer: json_pointer(contract, pointer)}
        path = re.fullmatch(r'(/paths/[^/]+)/(' + '|'.join(METHODS) + ')', pointer)
        if path and 'parameters' in json_pointer(contract, path.group(1)):   # shared by the path's operations
            shared = path.group(1) + '/parameters'
            out[shared] = json_pointer(contract, shared)
        for r in refs_closure(contract, list(out.values())):
            out[r] = json_pointer(contract, r[1:])
        return yaml_block(out)

    def op_pointer(op_id):
        for path, item in contract['paths'].items():
            for m in METHODS:
                if isinstance(item.get(m), dict) and item[m].get('operationId') == op_id:
                    return '/paths/' + path.replace('~', '~0').replace('/', '~1') + '/' + m, path
        raise LookupError(f'operation {op_id} not in {contract_file}')

    def resolve(entry):
        """One context entry -> (key, label, content). Raises LookupError if unresolvable.
        The forms below are listed in sdlc_lib.CONTEXT_FORMS, which check_plan.py uses: change both together."""
        e = entry.strip()
        m = re.fullmatch(r'(\S+\.ya?ml)#(/.*)', e)
        if m:
            if m.group(1) != contract_file:
                doc = yaml.safe_load(arts.text(m.group(1)))
                return f'{m.group(1)}#{m.group(2)}', e, yaml_block(json_pointer(doc, m.group(2)))
            return f'{contract_file}#{m.group(2)}', e, contract_slice(m.group(2))
        if re.fullmatch(r'\S+\.(ya?ml|md)', e):
            return e, e, ('```yaml\n' if e.endswith(('yaml', 'yml')) else '') + arts.text(e).rstrip() + \
                ('\n```' if e.endswith(('yaml', 'yml')) else '')
        m = re.fullmatch(r'([A-Z]+-\d+) strategy', e)
        if m:
            return f'{m.group(1)} strategy', e, yaml_block(arts.data(m.group(1))['strategy'])
        m = re.fullmatch(r'([A-Z]+-\d+) cases in (tests|writes_tests)', e)
        if m:
            return f'{m.group(1)} cases in {m.group(2)}', e, None
        m = re.fullmatch(r'([A-Z]+-\d+) §([\d.]+) ([A-Z]+-[\d.]+(?:\.AC-\d+)?)', e)
        if m:
            art, num, item = m.groups()
            text = arts.text(art)
            try:
                content = md_item(md_section(text, num), item)
            except LookupError:
                content = md_item(text, item)
            return f'{art}/{item}', e, content
        m = re.fullmatch(r'([A-Z]+-\d+) §([\d.]+)', e)
        if m:
            return e, e, md_section(arts.text(m.group(1)), m.group(2))
        m = re.fullmatch(r'([A-Z]+-\d+)/([A-Z]+-\d+(?:\.AC-\d+)?)', e)
        if m:
            return e, e, md_item(arts.text(m.group(1)), m.group(2))
        raise LookupError(f'unrecognised context entry: {entry!r}')

    # --- 2. instructions
    cards = []
    for name in ('_shared', a.role):
        p = os.path.join(root, 'sdlc', 'agents', f'{name}.md')
        if not os.path.isfile(p):
            errors.append(f'agent card missing: sdlc/agents/{name}.md'); continue
        cards.append(open(p, encoding='utf-8').read().rstrip())
        arts.used[p] = Artifacts._version(p, cards[-1])
    sections.append('## Instructions\n\n' + '\n\n---\n\n'.join(cards))

    # --- 3. task
    sections.append('## Task\n\n' + yaml_block(task))

    # --- 4. paths
    scope = load_scope(root)
    acc = (scope or {}).get('acceptance_tests', 'tests/acceptance/**')
    protected = (scope or {}).get('protected', ['sdlc/artifacts/**', 'sdlc/templates/**', 'sdlc/tools/**',
                                                'sdlc/agents/**', 'sdlc/conventions.md',
                                                'sdlc/reviews/**', 'sdlc/usage/**'])
    if a.role == 'implementation-test':
        may = [acc]
        if not (task.get('writes_tests') or task.get('retires_tests')) and scope:   # a harness task (L-040)
            may += [f'{g} (harness task: its components)' for g in
                    sorted({g for c in task['components'] for g in (scope['components'].get(c) or {}).get('paths', [])})]
    elif a.role == 'coder':
        if scope:
            may = sorted({g for c in task['components'] for g in (scope['components'].get(c) or {}).get('paths', [])})
            may += [f'{g} (shared: list in the change request)' for g in scope.get('shared_paths', [])]
            may += [f'{g} (may_change: set on the task in the plan)' for g in task.get('may_change', [])]
        else:
            may = ['any path except the read-only ones below (sdlc/scope.yaml does not exist yet; '
                   'a setup task creates it)']
    else:
        may = ['nothing in the repository (write only the review record)']
    read_only = ([acc] if a.role != 'implementation-test' else []) + protected
    mode, why = effective_review(plan, task, scope)
    sections.append('## Paths\n\n' + yaml_block({'may_change': may, 'read_only': read_only,
                                                  'components': task['components'],
                                                  'review_mode': f'{mode} ({why})'}))

    # --- 5. test cases
    cases = {c['id']: c for c in tst['test_cases']}
    blocks = []
    for field in ('writes_tests', 'tests'):
        for cid in task.get(field, []):
            if cid not in cases:
                errors.append(f'{cid} not in {tst_id}'); continue
            blocks.append((f'{tst_id}/{cid}', f'{cid} ({"writes" if field == "writes_tests" else "must pass"})',
                           yaml_block(cases[cid])))
    if task.get('retires_tests'):   # Change proposal rule 10: cases of other Test designs whose AC a later Change proposal supersedes
        others, retired = all_cases(root), retired_cases(root)
        for cid in task['retires_tests']:
            if cid not in others or cid not in retired:
                errors.append(f'{cid} in retires_tests is not a retired case'); continue
            blocks.append((cid, f'{cid} (retire: superseded by {retired[cid]})', yaml_block(others[cid])))
    add('Test cases', blocks)

    # --- 6. architecture items
    impl = task['implements']; blocks = []
    try:
        des_text = arts.text(des_id); spec_text = arts.text(spec_id)
        for d in impl.get('decisions', []):
            blocks.append((f'{des_id}/{d}', f'{des_id}/{d}', md_item(des_text, d)))
        for r in impl.get('rules', []):
            art, item = r.split('/')
            blocks.append((r, r, md_item(spec_text if art == spec_id else arts.text(art), item)))
        for apid in impl.get('access_patterns', []):
            blocks.append((f'{des_id}/{apid}', f'{des_id}/{apid}', md_item(des_text, apid)))
        for op in impl.get('operations', []):
            ptr, _ = op_pointer(op)
            blocks.append((f'op:{op}', f'operation {op} ({contract_file}#{ptr})', contract_slice(ptr)))
    except LookupError as ex:
        errors.append(str(ex))
    add('Architecture items', blocks)

    # --- 7. context
    blocks = []
    for entry in task.get('context', []):
        try:
            key, label, content = resolve(entry)
        except (LookupError, KeyError, ValueError) as ex:
            errors.append(f'context {entry!r}: {ex}'); continue
        if content is not None:
            blocks.append((key, label, content))
    add('Context', blocks)

    if errors:
        sys.exit('error: ' + '\n  '.join([''] + errors))

    # --- 8. sources
    rows = ['| File | Version | SHA-256 |', '|---|---|---|']
    for p in sorted(arts.used):
        rows.append(f'| {os.path.relpath(p, root)} | {arts.used[p] if arts.used[p] is not None else "—"} | {sha256(p)} |')
    sections.append('## Sources\n\n' + '\n'.join(rows))

    body = '\n\n'.join(sections) + '\n'
    h = hashlib.sha256(body.encode('utf-8')).hexdigest()
    header = (f'# Context packet — {plan["id"]}/{task["id"]}: {task["title"]}\n\n'
              f'- plan: {plan["id"]} v{plan["version"]}\n- task: {task["id"]}\n- role: {a.role}\n'
              f'- review_mode: {mode}\n- packet_hash: {h}\n\n')
    out = header + body
    if a.out:
        open(a.out, 'w', encoding='utf-8').write(out)
        print(f'{a.out}: {len(out.splitlines())} lines, packet_hash {h}')
    else:
        sys.stdout.write(out)


if __name__ == '__main__':
    try:
        main()
    except LookupError as ex:   # an input file that is missing altogether
        sys.exit(f'error: {ex}')
