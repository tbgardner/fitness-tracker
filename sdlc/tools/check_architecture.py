"""Validate an Architecture artifact set against its parent Change proposal.
Usage: check_architecture.py <ARCH-NNN.md> <CP-NNN.md> <ARCH-NNN.openapi.yaml> [<catalogue.yaml>]
Checks: OpenAPI validity; every Change proposal AC covered by an operation's x-sdlc-covers or the
Architecture's 'covered outside the API' table; every BR and NFR addressed in the Architecture;
every operationId listed in the Architecture; with `ui_components` in the front matter (Architecture rule 7a), each one a
component and §3.2 Screen texts a table with at least one filled row per screen; catalogue ids unique, groups valid,
secondary != main, names unique (case-insensitive), every muscle group present.
Exit code 1 on any error."""
import re, sys, yaml
from openapi_spec_validator import validate

des_p, spec_p, api_p = sys.argv[1:4]
cat_p = sys.argv[4] if len(sys.argv) > 4 else None
des, spec = open(des_p).read(), open(spec_p).read()
spec_id = re.search(r'^id: (\S+)', spec, re.M).group(1)
api = yaml.safe_load(open(api_p))
errors, plain = [], lambda s: re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', s)
des_plain = plain(des)

try:
    validate(api)
except Exception as e:
    errors.append(f'OpenAPI invalid: {str(e).splitlines()[0]}')

def defined(prefix):
    return sorted(set(re.findall(rf'\b({prefix}-\d+(?:\.AC-\d+)?)\b', re.sub(r'<a id="[^"]+"></a>', '', plain(spec)))))

acs = [a for a in defined('US') if '.AC-' in a]
covered_api = {c.split('/')[-1] for p in api['paths'].values() for op in p.values()
               if isinstance(op, dict) for c in op.get('x-sdlc-covers', [])}
outside = re.search(r'## 12\..*?(?=\n## )', des_plain, re.S)
covered_out = set(re.findall(rf'{spec_id}/(US-\d+\.AC-\d+)', outside.group(0))) if outside else set()
for ac in acs:
    if ac not in covered_api | covered_out:
        errors.append(f'AC not covered: {ac}')
for ac in covered_api | covered_out:
    if ac not in acs:
        errors.append(f'Covers unknown AC: {ac}')
for item in defined('BR') + defined('NFR'):
    if f'{spec_id}/{item}' not in des_plain:
        errors.append(f'Not addressed in architecture: {item}')
for p in api['paths'].values():
    for op in p.values():
        if isinstance(op, dict) and 'operationId' in op:
            if not op.get('x-sdlc-covers'):
                errors.append(f"Operation without x-sdlc-covers: {op['operationId']}")
            if op['operationId'] not in des_plain:
                errors.append(f"Operation missing from architecture §6: {op['operationId']}")

# Architecture rule 7a: screen texts for a product with a user interface
front = yaml.safe_load(re.match(r'---\n(.*?)\n---\n', des, re.S).group(1)) or {}
ui = front.get('ui_components') or []
if ui:
    comps = set(re.findall(r'<a id="comp-\d+"></a>(COMP-\d+)', des))
    errors += [f'ui_components: {c} is not a component in §3' for c in ui if c not in comps]
    sec = re.search(r'^### 3\.2 Screen (?:texts|labels)\b.*?$(.*?)(?=^##)', des_plain, re.M | re.S)
    rows = [[c.strip() for c in l.strip().strip('|').split('|')] for l in (sec.group(1) if sec else '').splitlines()
            if l.strip().startswith('|') and not re.match(r'^\|[-\s|:]+\|$', l.strip())][1:]
    if not sec:
        errors.append('ui_components is set but §3.2 Screen texts is missing (Architecture rule 7a)')
    elif not any(len(r) >= 3 and r[1] and r[2] for r in rows):
        errors.append('§3.2 Screen texts has no filled row (Architecture rule 7a)')
    else:
        errors += [f'§3.2 Screen texts: row {i} has an empty control or text: {" | ".join(r)}'
                   for i, r in enumerate(rows, 1) if len(r) < 3 or not r[2]]
    print(f'screen texts: {len(rows)} rows for {", ".join(ui)}')

if cat_p:
    groups = {'chest', 'back', 'legs', 'shoulders', 'arms', 'core'}
    ex = yaml.safe_load(open(cat_p))['exercises']
    ids, names = [e['id'] for e in ex], [e['name'].lower() for e in ex]
    for dup in {i for i in ids if ids.count(i) > 1} | {n for n in names if names.count(n) > 1}:
        errors.append(f'Catalogue duplicate: {dup}')
    for e in ex:
        if e['main'] not in groups or e.get('secondary') not in groups | {None}:
            errors.append(f"Catalogue bad muscle group: {e['id']}")
        if e.get('secondary') == e['main']:
            errors.append(f"Catalogue secondary == main: {e['id']}")
    for g in groups - {e['main'] for e in ex}:
        errors.append(f'Catalogue has no exercise for: {g}')
    print(f'catalogue: {len(ex)} exercises')

print(f'{len(acs)} ACs, {len(covered_api & set(acs))} via API, {len(covered_out - covered_api)} outside API only')
print('\n'.join(errors) if errors else 'architecture checks passed')
sys.exit(1 if errors else 0)
