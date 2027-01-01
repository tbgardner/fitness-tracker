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
# Two additions (FLC-043), both of which never fail the job and print nothing of the log:
#  - Before the first module, the script waits for the emulator to finish its start-up work (see wait_for_emulator), because an
#    emulator resumed from a snapshot can still be running its BOOT_COMPLETED receivers while the first test runs, and the first
#    test of the Android level saw its activity destroyed and created again in the middle (deploy run 50254499633).
#  - While a module's tests run, Android's event log (logcat -b events: activity, window and configuration events only) is
#    recorded to event-log.txt in that module's build/e2e-screens/, which the workflows upload, so that an activity restart can be
#    explained. The file holds events only (no app output, no test data).
# Usage: run-android-e2e.sh <Gradle properties...>
# Environment: MODULES (default: both; one of the names above runs only that module: deploy.yml runs them in two jobs),
#   EARLIER_APP_APK (default: empty, nothing happens; the earlier app's APK, which is put on the device at
#   /data/local/tmp/earlier-app-debug.apk before the blackbox module's tests: PLAN-007/TASK-20, FLC-152),
#   GRADLE (default: the repository's gradlew), ADB (default: adb), EMULATOR_WAIT_LIMIT (seconds, default 120);
#   set these last three only to test this script.
set -uo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
gradle="${GRADLE:-$root/gradlew}"

# <Gradle project> <test source folder under tests/acceptance/src>
modules=(
  "acceptance-android e2eAndroid"
  "acceptance-android-blackbox e2eAndroidBlackbox"
)

if [ -n "${MODULES:-}" ]; then
  chosen=()
  for entry in "${modules[@]}"; do if [ "${entry%% *}" = "$MODULES" ]; then chosen+=("$entry"); fi; done
  if [ "${#chosen[@]}" = 0 ]; then echo "run-android-e2e.sh: no module $MODULES" >&2; exit 2; fi
  modules=("${chosen[@]}")
fi

screens_on_device="/data/local/tmp/fitness-e2e-screens"
adb="${ADB:-adb}"


# Waits until the emulator has finished its start-up work: sys.boot_completed is 1, the package manager answers, and the activity
# manager's broadcast queues are idle (am wait-for-broadcast-idle), so the BOOT_COMPLETED receivers have run. One limit for the
# whole wait. At the limit, or when this Android version has no such command (the release matrix runs API 26), it says so and
# goes on: the wait never fails the job.
wait_for_emulator() {
  local limit="${EMULATOR_WAIT_LIMIT:-120}" start=$SECONDS
  local deadline=$((SECONDS + limit))
  echo "Waiting up to ${limit}s for the emulator to finish its start-up."
  until [ "$("$adb" shell getprop sys.boot_completed 2> /dev/null | tr -d '\r\n ')" = "1" ] \
    && "$adb" shell pm path android 2> /dev/null | grep -q '^package:'; do
    if [ "$SECONDS" -ge "$deadline" ]; then
      echo "Emulator start-up wait: limit of ${limit}s reached (boot or package manager not ready); going on with the tests."
      return 0
    fi
    sleep 1
  done
  local out="${TMPDIR:-/tmp}/e2e-wait.$$"
  ( "$adb" shell am wait-for-broadcast-idle > "$out" 2>&1; echo $? >> "$out.status" ) &
  local pid=$!
  while [ ! -f "$out.status" ]; do
    if [ "$SECONDS" -ge "$deadline" ]; then
      kill "$pid" 2> /dev/null
      wait "$pid" 2> /dev/null
      echo "Emulator start-up wait: limit of ${limit}s reached (broadcast queues not idle); going on with the tests."
      rm -f "$out" "$out.status"
      return 0
    fi
    sleep 1
  done
  local rc
  rc="$(tail -n 1 "$out.status")"
  if [ "$rc" != "0" ] || grep -qiE 'unknown command|error|usage:' "$out"; then
    echo "Emulator start-up wait: this Android version does not support am wait-for-broadcast-idle; going on with the tests."
  else
    echo "Emulator start-up wait: finished after $((SECONDS - start))s."
  fi
  rm -f "$out" "$out.status"
  return 0
}

recorder_pid=""
raw_events=""
start_event_log() {
  raw_events="$1"
  "$adb" logcat -b events -v threadtime > "$raw_events" 2> /dev/null &
  recorder_pid=$!
}
# Stops the recording and keeps only the activity (am_), window (wm_) and configuration_changed events.
# logcat's threadtime format pads a short tag to 8 characters ("I am_anr  : ...", "I am_kill : ..."), so the colon may follow
# spaces.
stop_event_log() {
  local target="$1"
  if [ -n "$recorder_pid" ]; then
    kill "$recorder_pid" 2> /dev/null
    wait "$recorder_pid" 2> /dev/null
    recorder_pid=""
  fi
  if [ -f "$raw_events" ]; then
    { grep -E ' (am_|wm_)[A-Za-z0-9_]* *: | configuration_changed *: ' "$raw_events" > "$target"; } 2> /dev/null || true
    rm -f "$raw_events"
  fi
  return 0
}
trap '[ -n "$recorder_pid" ] && kill "$recorder_pid" 2> /dev/null; [ -n "$raw_events" ] && rm -f "$raw_events"' EXIT

waited=0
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

  if [ "$waited" = 0 ]; then
    waited=1
    wait_for_emulator
    # FLC-165: some emulator images (API 26) have Google's test app "WebView Browser Tester" next to Chrome. It opens web addresses
    # too, so Android asked "Open with" at every sign-in. A phone doesn't have it. Does nothing where it isn't installed.
    "$adb" shell pm disable-user --user 0 org.chromium.webview_shell > /dev/null 2>&1 || true
    # FLC-170: Android 8 doesn't let the shell user switch the Wi-Fi, which the tests without a connection need (before Android 11 they
    # switch the radios themselves, PhoneControl.setAirplaneMode). Google's emulator images without the Play Store allow root.
    sdk="$("$adb" shell getprop ro.build.version.sdk 2> /dev/null | tr -d '\r\n ')"
    if [ "${sdk:-99}" -lt 30 ]; then
      "$adb" root > /dev/null 2>&1 || true
      "$adb" wait-for-device
      if [ "$("$adb" shell id -u 2> /dev/null | tr -d '\r\n ')" = 0 ]; then
        echo "The tests' shell is root: this Android version needs it to switch the Wi-Fi."
      else
        echo "The tests' shell is not root: the tests without a connection will fail on this Android version."
      fi
    fi
  fi

  # The earlier app for the cases of an app that was not updated. If it is missing, the tests still run: the results show which fail.
  if [ "$project" = "acceptance-android-blackbox" ] && [ -n "${EARLIER_APP_APK:-}" ]; then
    if [ ! -f "$EARLIER_APP_APK" ] || ! "$adb" push "$EARLIER_APP_APK" /data/local/tmp/earlier-app-debug.apk > /dev/null 2>&1; then
      echo ":$project: the earlier app could not be put on the device"
      status=1
    fi
  fi

  echo "Running :$project on the emulator; Gradle's output goes to ${log#"$root"/}."
  start_event_log "$dir/build/e2e-events-raw.txt"
  "$gradle" -p "$root" ":$project:connectedDebugAndroidTest" "$@" > "$log" 2>&1
  gradle_status=$?
  stop_event_log "$screens/event-log.txt"
  # The logs are uploaded: without the texts that the tests typed. Logs that can't be cleaned are not kept.
  "$root/.github/scripts/remove-typed-text.py" "$dir/build/outputs/androidTest-results" "$log" \
    || { echo ":$project: the logs could not be cleaned; deleting the results."; rm -rf "$dir/build/outputs/androidTest-results" "$log"; }
  "$adb" pull "$screens_on_device/." "$screens/" > /dev/null 2>&1 || echo ":$project: no screens to pull."

  if [ -n "$(find "$results" -name '*.xml' 2>/dev/null | head -n 1)" ]; then
    # Test names only (they name cases, never data): no failure messages, no output. Of a message, only the words of a time limit (FLC-163).
    python3 - "$results" "$project" <<'PY'
import os, re, sys
import xml.etree.ElementTree as ET
total = failed = 0
for d, _, files in os.walk(sys.argv[1]):
    for f in sorted(files):
        if not f.endswith('.xml'):
            continue
        for tc in ET.parse(os.path.join(d, f)).getroot().iter('testcase'):
            total += 1
            bad = tc.findall('failure') + tc.findall('error')
            if bad:
                failed += 1
                text = ' '.join(f"{b.get('message') or ''} {b.text or ''}" for b in bad)
                limit = re.search(r'Timed out waiting for [0-9]+ ms|still not satisfied after [0-9]+ ms', text)
                print(f"FAILED {tc.get('classname', '')} > {tc.get('name', '')}" + (f": {limit.group(0)}" if limit else ''))
print(f":{sys.argv[2]}: {total} Android e2e tests, {failed} failed; check_cases.py decides whether that fails the job.")
PY
  else
    echo ":$project wrote no results (Gradle exit code $gradle_status); see ${log#"$root"/} in the uploaded results."
    status=1
  fi
done
exit $status
