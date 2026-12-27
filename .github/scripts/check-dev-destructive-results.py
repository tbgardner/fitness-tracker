"""PLAN-004/TASK-38 (TST-004 exit criteria): the seven dev-destructive cases each ran and passed.
Usage: check-dev-destructive-results.py <results folder>
A case that is missing, failed, errored or was skipped fails the check. A skipped case matters most: a new-user case skips itself
when fewer units are left under the stand-in's cap than it needs, and a job that skipped them all proved nothing.
Tests are found by the case id in their name (tst_004_tc_3_4_1 is TC-3.4.1). Prints case ids only: no codes, tokens or emails."""
import os, sys
import xml.etree.ElementTree as ET

CASES = ['TC-3.4.1', 'TC-3.4.2', 'TC-5.5.1', 'TC-6.3.2', 'TC-6.4.1', 'TC-6.5.1', 'TC-7.2.1']
prefix = {c: 'tst_004_tc_' + c[3:].replace('.', '_') for c in CASES}

found = {c: [] for c in CASES}
for d, _, files in sorted(os.walk(sys.argv[1])):
    for f in sorted(files):
        if not f.endswith('.xml'):
            continue
        for tc in ET.parse(os.path.join(d, f)).getroot().iter('testcase'):
            name = tc.get('name', '').lower()
            for case in CASES:
                # The id ends at a non-digit boundary: tst_004_tc_6_4_1 must not match tst_004_tc_6_4_10.
                i = name.find(prefix[case])
                if i < 0:
                    continue
                rest = name[i + len(prefix[case]):]
                if rest[:1].isdigit():
                    continue
                state = 'passed'
                for tag, st in (('failure', 'failed'), ('error', 'failed'), ('skipped', 'skipped')):
                    if tc.find(tag) is not None:
                        state = st
                        break
                found[case].append(state)

bad = []
for case in CASES:
    states = found[case]
    verdict = 'not run' if not states else ('passed' if all(s == 'passed' for s in states) else ', '.join(sorted(set(states))))
    print(f'{case}: {verdict}')
    if verdict != 'passed':
        bad.append(case)
print('all seven cases passed' if not bad else 'not passed: ' + ', '.join(bad))
sys.exit(1 if bad else 0)
