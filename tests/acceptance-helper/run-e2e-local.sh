#!/usr/bin/env bash
# The e2e tests that can run without dev, before a round of the acceptance tests against dev: the browser level and the Android level,
# one after the other, against the local stand-in. See README.md.
#   tests/acceptance-helper/run-e2e-local.sh [--web | --android] [folder for the JUnit results]
# Prints "FAILED <class> > <test>" for each failed test and the totals; copies the JUnit XML to the folder, when one is given, without
# the cases that need dev (dev-only-cases.txt).
# Exit code: 0 every test passed; 1 every level ran and a test failed; 2 a level could not run, whatever the other one found: a case
# without a result says nothing then. `sdlc/run devtest` holds the dev round back for a missing result only after 0 or 1.
# It leaves nothing running, also when it is stopped (SIGTERM, Ctrl-C).
set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../.." && pwd)"

web=1
android=1
copy_to=""
for argument in "$@"; do
  case "$argument" in
    --web) android="" ;;
    --android) web="" ;;
    -*) echo "unknown option $argument" >&2; exit 2 ;;
    *) copy_to="$argument" ;;
  esac
done
if [[ -z "$web$android" ]]; then echo "--web and --android exclude each other; leave both out to run both" >&2; exit 2; fi
if [[ -n "$copy_to" ]]; then
  mkdir -p "$copy_to" || exit 2
  copy_to="$(cd "$copy_to" && pwd)"
fi

group=""
stop() {
  trap '' TERM INT HUP
  if [[ -n "$group" ]]; then
    kill -TERM -- "-$group" 2>/dev/null
    wait "$group" 2>/dev/null
  fi
  exit 2
}
trap stop TERM INT HUP

# Runs one level in a process group of its own, so that stopping this script also stops what the level started.
level() {
  set -m
  "$@" &
  group=$!
  set +m
  wait "$group"
  local status=$?
  group=""
  return "$status"
}

could_not_run=""
parts=()
if [[ -n "$web" ]]; then
  results="$root/tests/acceptance/build/test-results/e2eBrowserTest"
  rm -rf "$results"
  level "$here/run-browser-e2e-local.sh" || could_not_run=1
  parts+=("web=$results")
fi
if [[ -n "$android" ]]; then
  for module in acceptance-android acceptance-android-blackbox; do
    rm -rf "$root/tests/$module/build/outputs/androidTest-results/connected"
    parts+=("$module=$root/tests/$module/build/outputs/androidTest-results/connected")
  done
  level "$here/run-android-e2e-local.sh" || could_not_run=1
fi

echo
python3 "$here/local_results.py" "$here/dev-only-cases.txt" "$copy_to" "${parts[@]}"
status=$?
if [[ -n "$could_not_run" ]]; then status=2; fi
exit "$status"
