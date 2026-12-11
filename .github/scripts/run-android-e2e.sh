#!/usr/bin/env bash
# Runs the e2e level on the running Android emulator, one Gradle run per module:
#   :acceptance-android           tests inside the app's process (PLAN-001/TASK-12, Q-TASK-12-1)
#   :acceptance-android-blackbox  tests in their own process that drive the app with UiAutomator (FLC-002, Q-TASK-16-3)
# CI logs are public (DES-001 D-12, §9): AGP prints every failed instrumentation test with its stack trace, which could hold a
# test user's email or a code (REV-TASK-12-r1 F-1). So Gradle's output goes to a log file under each module's build/ (uploaded
# with the results, like the JUnit XML that holds the same failures), and the console shows only the names of the failed tests.
# Failing tests don't fail this script: check_cases.py is the gate on the results. A module with test sources whose run writes
# no results does fail it. A module without test sources yet is skipped (AGP fails a connected run that finds no tests).
# The tests save the screen a case ended on (and, in the blackbox module, the screen and accessibility tree of a failing step) to
# /data/local/tmp/fitness-e2e-screens on the emulator, as the shell user, so the files outlive the uninstalled app; this script
# pulls them into each module's build/e2e-screens/ for the uploaded results (FLC-016).
# Usage: run-android-e2e.sh <Gradle properties...>
# Environment: GRADLE (default: the repository's gradlew; set only to test this script).
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
gradle="${GRADLE:-$root/gradlew}"

# <Gradle project> <test source folder under tests/acceptance/src>
modules=(
  "acceptance-android e2eAndroid"
  "acceptance-android-blackbox e2eAndroidBlackbox"
)

screens_on_device="/data/local/tmp/fitness-e2e-screens"
adb="${ADB:-adb}"

status=0
for entry in "${modules[@]}"; do
  read -r project sources <<< "$entry"
  dir="$root/tests/$project"
  results="$dir/build/outputs/androidTest-results/connected"
  log="$dir/build/e2e-android-gradle.log"
  screens="$dir/build/e2e-screens"
  rm -rf "$results" "$screens"
  mkdir -p "$(dirname "$log")" "$screens"
  "$adb" shell rm -rf "$screens_on_device" > /dev/null 2>&1 || true

  if [ -z "$(find "$root/tests/acceptance/src/$sources" -name '*.kt' 2>/dev/null | head -n 1)" ]; then
    echo ":$project: no tests yet (tests/acceptance/src/$sources is empty); skipped."
    continue
  fi

  echo "Running :$project on the emulator; Gradle's output goes to ${log#"$root"/}."
  "$gradle" -p "$root" ":$project:connectedDebugAndroidTest" "$@" > "$log" 2>&1
  gradle_status=$?
  "$adb" pull "$screens_on_device/." "$screens/" > /dev/null 2>&1 || echo ":$project: no screens to pull."

  if [ -n "$(find "$results" -name '*.xml' 2>/dev/null | head -n 1)" ]; then
    # Test names only (they name cases, never data): no failure messages, no output.
    python3 - "$results" "$project" <<'PY'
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
print(f":{sys.argv[2]}: {total} Android e2e tests, {failed} failed; check_cases.py decides whether that fails the job.")
PY
  else
    echo ":$project wrote no results (Gradle exit code $gradle_status); see ${log#"$root"/} in the uploaded results."
    status=1
  fi
done
exit $status
