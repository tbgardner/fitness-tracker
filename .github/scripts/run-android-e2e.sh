#!/usr/bin/env bash
# Runs the e2e level on the running Android emulator (tests/acceptance-android, PLAN-001/TASK-12, Q-TASK-12-1).
# CI logs are public (DES-001 D-12, §9): AGP prints every failed instrumentation test with its stack trace, which could hold a
# test user's email or a code (REV-TASK-12-r1 F-1). So Gradle's output goes to a log file under build/ (uploaded with the
# results, like the JUnit XML that holds the same failures), and the console shows only the names of the failed tests.
# Failing tests don't fail this script: check_cases.py is the gate on the results. A run that writes no results does fail it.
# Usage: run-android-e2e.sh <Gradle properties...>
# Environment: GRADLE (default: the repository's gradlew; set only to test this script).
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
gradle="${GRADLE:-$root/gradlew}"
results="$root/tests/acceptance-android/build/outputs/androidTest-results/connected"
log="$root/tests/acceptance-android/build/e2e-android-gradle.log"
rm -rf "$results"
mkdir -p "$(dirname "$log")"

echo "Running the Android e2e level; Gradle's output goes to ${log#"$root"/}."
"$gradle" -p "$root" :acceptance-android:connectedDebugAndroidTest "$@" > "$log" 2>&1
status=$?

if [ -n "$(find "$results" -name '*.xml' 2>/dev/null | head -n 1)" ]; then
  # Test names only (they name cases, never data): no failure messages, no output.
  python3 - "$results" <<'PY'
import os, sys
import xml.etree.ElementTree as ET
total = failed = 0
for d, _, files in os.walk(sys.argv[1]):
    for f in sorted(files):
        if not f.endswith('.xml'):
            continue
        for tc in ET.parse(os.path.join(d, f)).getroot().iter('testcase'):
            total += 1
            if tc.find('failure') is not None or tc.find('error') is not None:
                failed += 1
                print(f"FAILED {tc.get('classname', '')} > {tc.get('name', '')}")
print(f"{total} Android e2e tests, {failed} failed; check_cases.py decides whether that fails the job.")
PY
  exit 0
fi
if [ -z "$(find "$root/tests/acceptance/src/e2eAndroid" -name '*.kt' 2>/dev/null | head -n 1)" ]; then
  echo "No Android e2e tests yet (Gradle exit code $status)."
  exit 0
fi
echo "The Android e2e run wrote no results (Gradle exit code $status); see ${log#"$root"/} in the uploaded results."
exit 1
