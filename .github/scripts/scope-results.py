"""Copy JUnit results for one Plan's gate run, without the tests of another Plan's cases (PLAN-002/TASK-1, Q-TASK-1-1).
Usage: scope-results.py <PLAN-NNN.yaml> <results folder> <output folder>
check_cases.py reports a test named after a case that is not in the Plan's Test design. With two Plans sharing one results
folder, the other Plan's tests would all be reported. A testcase is dropped here only when its case id is in another Test design
of sdlc/artifacts/ or sdlc/archive/ and not in this Plan's; an id in no Test design is kept, so the gate still reports it."""
import glob, os, shutil, sys, yaml
import xml.etree.ElementTree as ET

root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(root, 'sdlc', 'tools'))
from sdlc_lib import case_ref_in_name, first_design, resolve_case  # noqa: E402

plan_file, src, out = sys.argv[1:4]
plan = yaml.safe_load(open(plan_file, encoding='utf-8'))
own_tst = next(p['id'] for p in plan['parents'] if p['id'].startswith('TST-'))


def case_ids(path):
    return {c['id'] for c in (yaml.safe_load(open(path, encoding='utf-8')) or {}).get('test_cases', [])}


first = first_design(root)   # a bare case id is the first Test design's; TST-002 TC-1.2.1 names its own (L-041)


def foreign(name):
    ref = case_ref_in_name(name)
    if not ref:
        return False
    tst, _ = resolve_case(ref, first)
    return tst is not None and tst != own_tst

shutil.rmtree(out, ignore_errors=True)
for d, _, files in os.walk(src):
    for name in files:
        if not name.endswith('.xml'):
            continue
        dest = os.path.join(out, os.path.relpath(os.path.join(d, name), src))
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        tree = ET.parse(os.path.join(d, name))
        for parent in tree.getroot().iter():
            for tc in [c for c in parent if c.tag == 'testcase' and foreign(c.get('name', ''))]:
                parent.remove(tc)
        tree.write(dest, encoding='utf-8')
