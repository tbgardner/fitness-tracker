"""Every test named after a test case in a JUnit results folder passed (FLC-055).
Usage: ran-cases-pass.py <results folder> [--may-skip <case> ...]    a case as in its test's name: tst_004_tc_5_5_1
For a gate that runs one client of a level shared by several (the iOS run of the e2e level): which e2e cases have an iOS test is not
recorded anywhere, so check_cases.py would report every browser- or Android-only case as "no test is named after it". Those cases
are required by the gates that run them (deploy.yml). Here a test that ran must pass; a skipped test counts as not passing, unless its
case is named with --may-skip (the release matrix's new-user cases, which only the dev-destructive job runs; FLC-165).
Prints case ids and test names only: no codes, tokens or email addresses."""
import os, sys
import xml.etree.ElementTree as ET

root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(root, 'sdlc', 'tools'))
from sdlc_lib import case_ref_in_name  # noqa: E402

src, options = sys.argv[1], sys.argv[2:]
if options and options[0] != '--may-skip':
    sys.exit(f'unknown option {options[0]}')
may_skip = {case_ref_in_name(c) for c in options[1:]}
ran, bad = 0, []
for d, _, files in sorted(os.walk(src)):
    for f in sorted(files):
        if not f.endswith('.xml'):
            continue
        for tc in ET.parse(os.path.join(d, f)).getroot().iter('testcase'):
            name = tc.get('name', '')
            if not case_ref_in_name(name):
                continue
            ran += 1
            for tag, st in (('failure', 'fail'), ('error', 'fail'), ('skipped', 'skip')):
                if tc.find(tag) is not None:
                    if st == 'skip' and case_ref_in_name(name) in may_skip:
                        ran -= 1
                        print(f'skipped on purpose: {name}')
                        break
                    bad.append(f'{name} [{st}]')
                    break
print(f'tests named after a case: {ran} ran, {ran - len(bad)} passed')
print('\n'.join(bad) if bad else ('all passed' if ran else 'no test named after a case ran'))
sys.exit(1 if bad or ran == 0 else 0)
