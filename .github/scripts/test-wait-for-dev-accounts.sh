#!/usr/bin/env bash
# Script test of wait-for-dev-accounts.sh (FLC-078) against a faked gh: a later run waits for an earlier one that holds the shared
# dev accounts, an earlier run doesn't wait for a later one, and the time-out fails and names the run. No network, no token.
# The fake answers from files: self.json (this run), runs.json (the other workflow's runs), jobs-<run id>.json. After the first
# <n> job queries (file `busy`) it answers jobs-<run id>.done.json instead, so a wait can end. It logs every call.
set -uo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
mkdir "$tmp/bin"
cat > "$tmp/bin/gh" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$FAKE/calls"
[ "$1" = api ] && [ "$#" = 2 ] || { echo "unexpected gh call: $*" >&2; exit 1; }
case "$2" in
  repos/o/r/actions/runs/200) cat "$FAKE/self.json" ;;
  repos/o/r/actions/workflows/*/runs\?*) cat "$FAKE/runs.json" ;;
  repos/o/r/actions/runs/*/jobs\?*)
    id="${2#repos/o/r/actions/runs/}"; id="${id%%/*}"
    asked="$(grep -c "/jobs?" "$FAKE/calls")"
    if [ -f "$FAKE/busy" ] && [ "$asked" -gt "$(cat "$FAKE/busy")" ]; then cat "$FAKE/jobs-$id.done.json"; else cat "$FAKE/jobs-$id.json"; fi ;;
  *) echo "unexpected gh call: $*" >&2; exit 1 ;;
esac
FAKE
chmod +x "$tmp/bin/gh"

at=2026-12-26T10:00:00Z; before=2026-12-26T09:00:00Z; after=2026-12-26T11:00:00Z
new() { # a new scenario: this run is 200, created at $at
  FAKE="$(mktemp -d "$tmp/case.XXXXXX")"; export FAKE
  echo "{\"id\":200,\"created_at\":\"$at\"}" > "$FAKE/self.json"
  : > "$FAKE/calls"
}
runs() { # <id> <status> <created_at> ...
  local list=""
  while [ "$#" -gt 0 ]; do
    list="$list${list:+,}{\"id\":$1,\"status\":\"$2\",\"created_at\":\"$3\",\"html_url\":\"https://example.com/runs/$1\"}"; shift 3
  done
  echo "{\"workflow_runs\":[$list]}" > "$FAKE/runs.json"
}
jobs() { # <file name without .json> <job name> <status> ...
  local file="$1" list=""; shift
  while [ "$#" -gt 0 ]; do list="$list${list:+,}{\"name\":\"$1\",\"status\":\"$2\"}"; shift 2; done
  echo "{\"jobs\":[$list]}" > "$FAKE/$file.json"
}
expect() { # <label> <workflow of this run> <expected exit> <time-out in seconds> <text in the output> [<text in the calls>]
  local out got
  out="$(PATH="$tmp/bin:$PATH" GITHUB_REPOSITORY=o/r GITHUB_RUN_ID=200 GITHUB_WORKFLOW_REF="o/r/.github/workflows/$2@refs/heads/main" \
    POLL_SECONDS=1 TIMEOUT_SECONDS="$4" "$here/wait-for-dev-accounts.sh" 2>&1)"; got=$?
  if [ "$got" != "$3" ] || ! grep -qF -- "$5" <<< "$out" || { [ -n "${6:-}" ] && ! grep -qF -- "$6" "$FAKE/calls"; }; then
    echo "FAIL: $1: exit $got (want $3), output: $out, calls: $(cat "$FAKE/calls")"; fail=1
  elif grep -qi "cancel" "$FAKE/calls"; then
    echo "FAIL: $1: it cancelled a run"; fail=1
  else
    echo "ok: $1"
  fi
}
acc="Acceptance tests against dev (integration, e2e)"
web="e2e in chromium, utc+2, against dev"
android="e2e on the Android emulator, API 26, against dev"
ios="e2e on the iOS simulator, iOS 16, against dev"
free="holds the shared dev accounts."

# A release-matrix run (200) and the manual deploy runs.
new; runs
expect "no other run: free" release-matrix.yml 0 0 "No earlier deploy.yml run $free" "workflows/deploy.yml/runs?event=workflow_dispatch"
new; runs 100 in_progress "$before"; jobs jobs-100 "$acc" in_progress; jobs jobs-100.done "$acc" completed; echo 2 > "$FAKE/busy"
expect "an earlier deploy run whose tests run: waits, then goes on" release-matrix.yml 0 30 "Waiting for the earlier deploy.yml run https://example.com/runs/100"
expect "the same run once its tests are completed: free" release-matrix.yml 0 0 "No earlier deploy.yml run $free"
new; runs 100 in_progress "$before"; jobs jobs-100 "$acc" in_progress
expect "the time-out fails and names the run" release-matrix.yml 1 1 "::error::Gave up after 0 minutes of waiting for the earlier deploy.yml run https://example.com/runs/100"
new; runs 100 queued "$before"; jobs jobs-100 "$acc" queued
expect "queued tests of an earlier deploy run hold the accounts" release-matrix.yml 1 0 "runs/100"
new; runs 100 in_progress "$before"; jobs jobs-100 "Deploy to dev" in_progress
expect "an earlier deploy run that hasn't reached its tests holds the accounts" release-matrix.yml 1 0 "runs/100"
new; runs 100 waiting "$before"; jobs jobs-100 "$acc" completed "Deploy to prod" waiting
expect "an earlier deploy run that waits only for the prod approval: free" release-matrix.yml 0 0 "$free"
new; runs 300 in_progress "$after"; jobs jobs-300 "$acc" in_progress
expect "a later deploy run: doesn't wait" release-matrix.yml 0 0 "$free"
new; runs 100 completed "$before"; jobs jobs-100 "Deploy to dev" completed
expect "a completed earlier run: free" release-matrix.yml 0 0 "$free"
new; runs 201 in_progress "$at"; jobs jobs-201 "$acc" in_progress
expect "created in the same second, higher id: doesn't wait" release-matrix.yml 0 0 "$free"
new; runs 199 in_progress "$at"; jobs jobs-199 "$acc" in_progress
expect "created in the same second, lower id: waits" release-matrix.yml 1 0 "runs/199"
new; runs 110 waiting "$before" 100 in_progress "$before"; jobs jobs-110 "$acc" completed; jobs jobs-100 "$acc" in_progress
expect "one of two earlier runs holds the accounts" release-matrix.yml 1 0 "runs/100"

# A manual deploy run (200) and the release-matrix runs.
new; runs 100 in_progress "$before"; jobs jobs-100 "$web" in_progress "$android" queued
expect "an earlier release matrix in its browser legs holds the accounts" deploy.yml 1 0 "the earlier release-matrix.yml run https://example.com/runs/100" "workflows/release-matrix.yml/runs?"
new; runs 100 in_progress "$before"; jobs jobs-100 "$web" completed
expect "an earlier release matrix whose Android legs are still to come holds the accounts" deploy.yml 1 0 "runs/100"
new; runs 100 in_progress "$before"; jobs jobs-100 "$web" completed "$android" in_progress
expect "an earlier release matrix in its Android legs holds the accounts" deploy.yml 1 0 "runs/100"
new; runs 100 in_progress "$before"; jobs jobs-100 "$web" completed "$android" completed "$ios" in_progress
expect "an earlier release matrix with only iOS left: free" deploy.yml 0 0 "$free"
new; runs 300 in_progress "$after"; jobs jobs-300 "$web" in_progress
expect "a later release matrix: doesn't wait" deploy.yml 0 0 "$free"

# Answers it can't read, and a workflow it doesn't know.
new; echo "not json" > "$FAKE/runs.json"
expect "an unreadable answer never counts as free" deploy.yml 1 0 "a readable answer of the GitHub API"
new; runs 100 in_progress "$before"
expect "a failed job query never counts as free" deploy.yml 1 0 "a readable answer of the GitHub API"
new; runs
expect "another workflow is refused" nightly-ios-e2e.yml 2 0 "knows only deploy.yml and release-matrix.yml"
exit "$fail"
