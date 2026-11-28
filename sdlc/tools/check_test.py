"""Validate a Test design against its parent Spec.
Usage: check_test.py <TST-NNN.yaml> <SPEC-NNN.md>
Checks: every Spec AC has a test case; every `verifies` entry exists; IDs unique and matching their first AC;
kind and level valid; every Spec NFR has a strategy entry. Reports the share of automated cases.
Exit code 1 on any error, so pipelines can block on it."""
import re, sys, yaml
from collections import Counter
tst_p, spec_p = sys.argv[1:3]
t = yaml.safe_load(open(tst_p)); S = open(spec_p).read()
spec_id = re.search(r'^id: (\S+)', S, re.M).group(1)
acs = {f'{spec_id}/{a}' for a in re.findall(r'<a id="[^"]+"></a>\*\*(US-\d+\.AC-\d+)\*\*', S)}
nfrs = {f'{spec_id}/{n}' for n in re.findall(r'<a id="nfr-\d+"></a>(NFR-\d+)', S)}
levels = set(t['strategy']['levels']); cases = t['test_cases']; err = []
ids = [c['id'] for c in cases]
err += [f'duplicate id {i}' for i in sorted({i for i in ids if ids.count(i) > 1})]
covered = set()
for c in cases:
    for v in c['verifies']:
        if v not in acs | nfrs: err.append(f"{c['id']}: verifies unknown {v}")
        covered.add(v)
    if c.get('kind') not in ('positive', 'negative', 'boundary'): err.append(f"{c['id']}: bad kind")
    if c.get('level') not in levels: err.append(f"{c['id']}: level {c.get('level')} not in strategy")
    if c.get('level') == 'manual' and not c.get('manual_reason'): err.append(f"{c['id']}: manual without manual_reason")
    m = re.match(r'TC-(\d+)\.(\d+)\.\d+$', c['id'])
    if not m or c['verifies'][0] != f'{spec_id}/US-{m[1]}.AC-{m[2]}': err.append(f"{c['id']}: id doesn't match {c['verifies'][0]}")
err += [f'AC without test case: {a}' for a in sorted(acs - covered)]
err += [f'NFR without strategy entry: {n}' for n in sorted(nfrs - set(t['strategy'].get('nfr_approach', {})))]
err += [f"open question: {q['id']}" for q in t.get('open_questions', []) if q['status'] == 'open' and t['status'] == 'approved']
auto = sum(c.get('level') != 'manual' for c in cases)
target = t['strategy'].get('automation_target', 95)
manual_reasons = {'human_judgement', 'physical_device_or_service', 'legal_requirement'}
err += [f"{c['id']}: manual_reason must be one of {sorted(manual_reasons)}" for c in cases if c.get('level') == 'manual' and c.get('manual_reason') and c['manual_reason'] not in manual_reasons]
if cases and 100 * auto / len(cases) < target and not t['strategy'].get('automation_exception'):
    err.append(f'automation {100*auto/len(cases):.0f}% below target {target}% without automation_exception')
print(f"{len(cases)} cases, ACs covered {len(covered & acs)}/{len(acs)}, automated {auto}/{len(cases)} ({100*auto//max(len(cases),1)}%)")
print('levels:', dict(Counter(c.get('level') for c in cases)))
print('\n'.join(err) if err else 'test design checks passed')
sys.exit(1 if err else 0)
