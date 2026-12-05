#!/usr/bin/env bash
# FLC-002 definition-of-done checks on the CI emulator (throwaway branch only, never merged). Runs inside the emulator runner.
# A. am kill after Home: the process ends, the activity record stays, opening again gives a new process.
# B. am instrument (app-process module :acceptance-android) after Home: does it force-stop the app and drop its activity?
# C. am instrument (self-instrumenting :acceptance-android-blackbox) after Home: the app is left alone.
# D. run-android-e2e.sh: the probe tests run; the console output never holds the failure message.
set -uo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
app=io.github.tbgardner.fitness
out="$root/flc-002-evidence"; mkdir -p "$out"

pidof_app() { adb shell pidof "$app" | tr -d '\r'; }
records() { adb shell dumpsys activity activities | grep -c "ActivityRecord{.*$app/" || true; }
stopped() { adb shell dumpsys package "$app" | grep -o 'stopped=[a-z]*' | head -n 1 | tr -d '\r'; }
launch() { adb shell monkey -p "$app" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 6; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 3; }
record_detail() { adb shell dumpsys activity activities | grep -A40 "ActivityRecord{.*$app/" | grep -E -o 'haveState=[a-z]+|icicle=[^ ]+|app=[^ ]+|state=[A-Z_]+' | sort -u | tr '\n' ' '; }
instr() { adb shell pm list instrumentation | tr -d '\r' | grep "$1" | grep "(target=$2)" | head -n 1 | sed 's/^instrumentation://; s/ (target=.*//'; }

adb install -r -t "$root/app/build/outputs/apk/debug/app-debug.apk" > /dev/null
adb install -r -t "$root/tests/acceptance-android/build/outputs/apk/debug/acceptance-android-debug.apk" > /dev/null
adb install -r -t "$root/tests/acceptance-android-blackbox/build/outputs/apk/debug/acceptance-android-blackbox-debug.apk" > /dev/null
adb shell pm list instrumentation | tr -d '\r' | grep -i fitness

{
  echo "## A. am kill after Home"
  launch; p1=$(pidof_app); home
  echo "before: pid=$p1 records=$(records) $(stopped)"
  adb shell am kill "$app"; sleep 3
  echo "after am kill: pid='$(pidof_app)' records=$(records) $(stopped) detail: $(record_detail)"
  launch
  echo "opened again: pid=$(pidof_app) records=$(records)"

  echo "## B. am instrument of :acceptance-android (targets the app) after Home"
  ia=$(instr fitness.acceptance.android/ "$app")
  echo "instrumentation: $ia"
  launch; p1=$(pidof_app); home
  echo "before: pid=$p1 records=$(records) $(stopped)"
  adb shell am instrument -w -e package no.such.pkg "$ia" > /dev/null 2>&1
  sleep 3
  echo "after am instrument: pid='$(pidof_app)' records=$(records) $(stopped) detail: $(record_detail)"

  echo "## C. am instrument of :acceptance-android-blackbox (self-instrumenting) after Home"
  adb shell am force-stop "$app"; sleep 1
  ib=$(adb shell pm list instrumentation | tr -d '\r' | grep blackbox | head -n 1 | sed 's/^instrumentation://; s/ (target=.*//')
  echo "instrumentation: $ib ($(adb shell pm list instrumentation | tr -d '\r' | grep blackbox | grep -o '(target=[^)]*)'))"
  launch; p1=$(pidof_app); home
  echo "before: pid=$p1 records=$(records) $(stopped)"
  adb shell am instrument -w -e package no.such.pkg "$ib" > /dev/null 2>&1
  sleep 3
  echo "after am instrument: pid='$(pidof_app)' records=$(records) $(stopped)"
} 2>&1 | tee "$out/premise.txt"

echo "## D. run-android-e2e.sh (e2eAndroid moved aside: its tests need dev and the helper)"
mv "$root/tests/acceptance/src/e2eAndroid" /tmp/e2eAndroid-aside
bash "$root/.github/scripts/run-android-e2e.sh" 2>&1 | tee "$out/console.txt"
status=${PIPESTATUS[0]}
mv /tmp/e2eAndroid-aside "$root/tests/acceptance/src/e2eAndroid"
echo "run-android-e2e.sh exit code: $status"
if grep -q FLC002-MARKER "$out/console.txt"; then echo "MARKER IN CONSOLE OUTPUT"; exit 1; fi
echo "marker absent from the console output"
grep -rl FLC002-MARKER "$root/tests/acceptance-android-blackbox/build" 2>/dev/null | sed "s#$root/##" | sed 's/^/marker present in: /'
exit "$status"
