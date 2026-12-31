"""Every test named after a test case in a JUnit results folder passed (FLC-055).
Usage: ran-cases-pass.py <results folder> [--new-user-cases-may-skip]
For a gate that runs one client of a level shared by several (the iOS run of the e2e level): which e2e cases have an iOS test is not
recorded anywhere, so check_cases.py would report every browser- or Android-only case as "no test is named after it". Those cases
are required by the gates that run them (deploy.yml). Here a test that ran must pass; a skipped test counts as not passing. With
--new-user-cases-may-skip (the release matrix's browsers; FLC-165), NEW_USER_CASES may be skipped: only dev-destructive.yml runs them.
Prints case ids and test names only: no codes, tokens or email addresses."""
import os, sys
import xml.etree.ElementTree as ET

root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(root, 'sdlc', 'tools'))
from sdlc_lib import case_ref_in_name  # noqa: E402

NEW_USER_CASES = ('tst_004_tc_5_5_1', 'tst_004_tc_6_4_1')   # the browser tests of the e2e level that need a new user

src, options = sys.argv[1], sys.argv[2:]
if options not in ([], ['--new-user-cases-may-skip']):
    sys.exit(f'unknown options {options}')
may_skip = {case_ref_in_name(c) for c in NEW_USER_CASES} if options else set()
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
