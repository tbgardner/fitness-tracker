#!/usr/bin/env python3
"""Sums up a local e2e run (run-e2e-local.sh) and copies its JUnit results.

Usage: local_results.py <dev-only-cases.txt> <copy to: a folder, or ""> <name>=<results folder>...
Prints a line "FAILED <class> > <test name>" for each failed test (names only) and the totals of each part. The dev-only cases are
left out of the copies and the totals. Exit code: 0 every test passed, 1 a test failed, 2 a part has no results.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

CASE = re.compile(r"^(?:tst_(\d+)_)?tc_(\d+)_(\d+)_(\d+)", re.IGNORECASE)


def case_of(test_name):
    """TST-004/TC-1.2.1 for tst_004_tc_1_2_1_..., or None for a test without a case (a smoke test)."""
    match = CASE.match(test_name)
    if not match:
        return None
    design, *numbers = match.groups()
    return f"TST-{design or '001'}/TC-{'.'.join(numbers)}"


def read_dev_only(path):
    with open(path, encoding="utf-8") as file:
        return {line.split()[0] for line in file if line.strip() and not line.startswith("#")}


def drop(suite, dev_only):
    """Removes the dev-only tests from a <testsuite> and counts it again. Returns the removed cases."""
    removed = []
    for test in list(suite.findall("testcase")):
        case = case_of(test.get("name", ""))
        if case in dev_only:
            suite.remove(test)
            removed.append(case)
    if removed:
        tests = suite.findall("testcase")
        suite.set("tests", str(len(tests)))
        for attribute, tag in (("failures", "failure"), ("errors", "error"), ("skipped", "skipped")):
            suite.set(attribute, str(sum(test.find(tag) is not None for test in tests)))
    return removed


def main(dev_only_file, copy_to, parts):
    dev_only = read_dev_only(dev_only_file)
    status = 0
    for part in parts:
        name, folder = part.split("=", 1)
        total = failed = skipped = 0
        left_out = set()
        for directory, _, files in os.walk(folder):
            for file in sorted(files):
                if not file.endswith(".xml"):
                    continue
                path = os.path.join(directory, file)
                try:
                    tree = ET.parse(path)
                except ET.ParseError:
                    print(f"{name}: {file} is not complete; left out.")
                    continue
                suites = list(tree.getroot().iter("testsuite"))
                for suite in suites:
                    left_out.update(drop(suite, dev_only))
                tests = [test for suite in suites for test in suite.findall("testcase")]
                for test in tests:
                    total += 1
                    skipped += test.find("skipped") is not None
                    if test.find("failure") is not None or test.find("error") is not None:
                        failed += 1
                        print(f"FAILED {test.get('classname', '')} > {test.get('name', '')}")
                if copy_to and tests:
                    target = os.path.join(copy_to, name, os.path.relpath(path, folder))
                    os.makedirs(os.path.dirname(target), exist_ok=True)
                    tree.write(target, encoding="utf-8", xml_declaration=True)
        for case in sorted(left_out):
            print(f"DEV ONLY {case}: not counted ({name}).")
        if total == 0:
            print(f"{name}: no results; the tests could not run.")
            status = 2
        else:
            print(f"{name}: {total} tests, {failed} failed, {skipped} skipped.")
            if failed and status == 0:   # 2 (a part has no results) stays
                status = 1
    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2], sys.argv[3:]))
