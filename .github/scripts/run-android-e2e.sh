#!/usr/bin/env bash
# Runs the e2e level on the running Android emulator (tests/acceptance-android, PLAN-001/TASK-12, Q-TASK-12-1).
# Failing tests don't fail this script: check_cases.py is the gate on the results. A run that writes no results does fail it.
# Usage: run-android-e2e.sh <Gradle properties...>
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
results="$root/tests/acceptance-android/build/outputs/androidTest-results/connected"
rm -rf "$results"

"$root/gradlew" -p "$root" :acceptance-android:connectedDebugAndroidTest "$@"
status=$?
if [ -n "$(find "$results" -name '*.xml' 2>/dev/null | head -n 1)" ]; then
  [ "$status" -eq 0 ] || echo "Some Android e2e tests failed; check_cases.py decides whether that fails the job."
  exit 0
fi
if [ -z "$(find "$root/tests/acceptance/src/e2eAndroid" -name '*.kt' 2>/dev/null | head -n 1)" ]; then
  echo "No Android e2e tests yet."
  exit 0
fi
echo "The Android e2e run wrote no results (exit code $status)."
exit 1
