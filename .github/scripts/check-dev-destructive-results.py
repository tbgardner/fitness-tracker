"""PLAN-004/TASK-38 (TST-004 exit criteria): the seven dev-destructive cases each ran and passed.
Usage: check-dev-destructive-results.py <results folder>
       check-dev-destructive-results.py <results folder> --add-to <results folder of deploy.yml's test job>
A case that is missing, failed, errored or was skipped fails the check. A skipped case matters most: a new-user case skips itself
when fewer units are left under the stand-in's cap than it needs, and a job that skipped them all proved nothing.
Tests are found by the case id in their name (tst_004_tc_3_4_1 is TC-3.4.1). Prints case ids only: no codes, tokens or emails.
With --add-to it checks nothing: it copies the seven cases' results to <that folder>/dev-destructive/ and takes out the skipped tests of
the cases it copied, because deploy.yml's job skips them on purpose. The acceptance gate then judges these results: a failed or
skipped case still fails it, and a case with no result here keeps its skipped test, which fails it too."""
import os, sys
import xml.etree.ElementTree as ET

CASES = ['TC-3.4.1', 'TC-3.4.2', 'TC-5.5.1', 'TC-6.3.2', 'TC-6.4.1', 'TC-6.5.1', 'TC-7.2.1']
prefix = {c: 'tst_004_tc_' + c[3:].replace('.', '_') for c in CASES}

STATES = {'failure': 'failed', 'error': 'failed', 'skipped': 'skipped'}


def case_of(test):
    """The dev-destructive case a test is named after, or None. tst_004_tc_6_4_1 must not match tst_004_tc_6_4_10."""
    name = test.get('name', '').lower()
    for case, start in prefix.items():
        i = name.find(start)
        if i >= 0 and not name[i + len(start):][:1].isdigit():
            return case
    return None


def state_of(test):
    return next((state for tag, state in STATES.items() if test.find(tag) is not None), 'passed')


def result_files(folder):
    for d, _, files in sorted(os.walk(folder)):
        for f in sorted(files):
            if f.endswith('.xml'):
                yield os.path.join(d, f)


def add_to(source, target):
    copied = ET.Element('testsuite', name='dev-destructive')
    for path in result_files(source):
        copied.extend(tc for tc in ET.parse(path).getroot().iter('testcase') if case_of(tc))
    cases = {case_of(tc) for tc in copied}
    for path in result_files(target):
        tree, removed = ET.parse(path), False
        for parent in tree.getroot().iter():
            for tc in [c for c in parent if c.tag == 'testcase' and case_of(c) in cases and state_of(c) == 'skipped']:
                parent.remove(tc)
                removed = True
        if removed:
            tree.write(path, encoding='utf-8')
    if cases:
        os.makedirs(os.path.join(target, 'dev-destructive'), exist_ok=True)
        ET.ElementTree(copied).write(os.path.join(target, 'dev-destructive', 'results.xml'), encoding='utf-8')
    for case in CASES:
        states = sorted({state_of(tc) for tc in copied if case_of(tc) == case})
        print(f"{case}: {', '.join(states) or 'no result'}")


if len(sys.argv) == 4 and sys.argv[2] == '--add-to':
    add_to(sys.argv[1], sys.argv[3])
    sys.exit(0)

found = {c: [] for c in CASES}
for path in result_files(sys.argv[1]):
    for tc in ET.parse(path).getroot().iter('testcase'):
        if case_of(tc):
            found[case_of(tc)].append(state_of(tc))

bad = []
for case in CASES:
    states = found[case]
    verdict = 'not run' if not states else ('passed' if all(s == 'passed' for s in states) else ', '.join(sorted(set(states))))
    print(f'{case}: {verdict}')
    if verdict != 'passed':
        bad.append(case)
print('all seven cases passed' if not bad else 'not passed: ' + ', '.join(bad))
sys.exit(1 if bad else 0)
