#!/usr/bin/env bash
# Script test of dev-turn.sh against a faked gh, which answers from files: self.json (this run, 200 on epic/BRF-006), runs.json,
# jobs-<run id>.json and artifacts.json. After <n> queries of the runs (file `busy`) runs.done.json counts instead, so a wait can end.
# No network, no token.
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
  repos/o/r/actions/workflows/deploy.yml/runs\?*)
    if [ -f "$FAKE/busy" ] && [ "$(grep -c "/runs?" "$FAKE/calls")" -gt "$(cat "$FAKE/busy")" ]; then cat "$FAKE/runs.done.json"; else cat "$FAKE/runs.json"; fi ;;
  repos/o/r/actions/runs/*/jobs\?*) id="${2#repos/o/r/actions/runs/}"; cat "$FAKE/jobs-${id%%/*}.json" ;;
  repos/o/r/actions/artifacts\?name=dev-stack*) cat "$FAKE/artifacts.json" ;;
  *) echo "unexpected gh call: $*" >&2; exit 1 ;;
esac
FAKE
chmod +x "$tmp/bin/gh"

at=2026-12-28T10:00:00Z; before=2026-12-28T09:00:00Z; after=2026-12-28T11:00:00Z; now=$(jq -n '"2026-12-28T12:00:00Z" | fromdateiso8601')
new() { # <branch dev holds>
  FAKE="$(mktemp -d "$tmp/case.XXXXXX")"; export FAKE
  : > "$FAKE/out"
  echo "{\"id\":200,\"created_at\":\"$at\"}" > "$FAKE/self.json"
  echo "{\"artifacts\":[{\"workflow_run\":{\"head_branch\":\"$1\"}}]}" > "$FAKE/artifacts.json"
  runs
}
run() { # <id> <branch> <event> <status> <created_at> [<conclusion> <updated_at>]
  echo "{\"id\":$1,\"head_branch\":\"$2\",\"event\":\"$3\",\"status\":\"$4\",\"created_at\":\"$5\",\"conclusion\":\"${6:-}\",\"updated_at\":\"${7:-$5}\",\"html_url\":\"https://example.com/runs/$1\"}"
}
runs() { local IFS=,; echo "{\"workflow_runs\":[$*]}" > "$FAKE/runs.json"; }
jobs() { # <run id> <deploy status> <deploy conclusion> [<tests status>]
  local list="{\"name\":\"Which parts changed\",\"status\":\"completed\",\"conclusion\":\"success\"}"
  [ "$2" = none ] || list="$list,{\"name\":\"Deploy to dev\",\"status\":\"$2\",\"conclusion\":\"$3\"}"
  [ -z "${4:-}" ] || list="$list,{\"name\":\"Acceptance tests against dev (integration, e2e)\",\"status\":\"$4\"}"
  echo "{\"jobs\":[$list]}" > "$FAKE/jobs-$1.json"
}
expect() { # <label> <mode> <expected exit> <time-out in seconds> <text in the output or in GITHUB_OUTPUT>
  local out got
  : > "$FAKE/calls"
  out="$(PATH="$tmp/bin:$PATH" GITHUB_REPOSITORY=o/r GITHUB_RUN_ID=200 GITHUB_REF_NAME=epic/BRF-006 GITHUB_OUTPUT="$FAKE/out" NOW="$now" \
    POLL_SECONDS=1 TIMEOUT_SECONDS="$4" "$here/dev-turn.sh" "$2" 2>&1)"; got=$?
  if [ "$got" != "$3" ] || ! grep -qF -- "$5" <<< "$out $(cat "$FAKE/out")"; then
    echo "FAIL: $1: exit $got (want $3), output: $out"; fail=1
  else
    echo "ok: $1"
  fi
}
d=workflow_dispatch

new epic/BRF-006
expect "nobody else: free, dev holds this branch" wait 0 0 "switch=false"
expect "the tests may run" check 0 0 "Dev holds epic/BRF-006."
new main
expect "main deployed last: the branch changes" wait 0 0 "switch=true"
expect "the tests may not run on main's deployment" check 1 0 "Dev belongs to main now"
new epic/BRF-007; runs "$(run 100 epic/BRF-007 $d in_progress $before)"; jobs 100 completed success in_progress
expect "an earlier run whose tests run has its turn" wait 1 0 "https://example.com/runs/100 of another branch"
runs "$(run 300 epic/BRF-007 $d in_progress $after)"; jobs 300 completed success
expect "so has a later one that already deployed (its tests are not listed yet)" wait 1 0 "runs/300"
jobs 300 in_progress ""
expect "so has a later one that deploys" wait 1 0 "runs/300"
expect "and the tests of this one may not run then" check 1 0 "runs/300"
jobs 300 queued ""
expect "a later one that still waits is behind this one" wait 0 0 "Dev is free"
runs "$(run 100 epic/BRF-007 $d in_progress $before)"; jobs 100 none ""
expect "an earlier one that still builds or waits comes first" wait 1 0 "runs/100"
jobs 100 completed failure
expect "its deployment failed: its turn is over" wait 0 0 "Dev is free"
runs "$(run 100 main $d waiting $before)"; jobs 100 completed success completed
expect "it only waits for the prod approval: its turn is over" wait 0 0 "Dev is free"
runs "$(run 100 main push in_progress $before)"; jobs 100 completed success
expect "a push has no tests: its turn ends with the deployment" wait 0 0 "Dev is free"
jobs 100 completed skipped
expect "a push of records deploys nothing" wait 0 0 "Dev is free"
runs "$(run 199 main push in_progress $at)"; jobs 199 queued ""
expect "created in the same second, lower id: comes first" wait 1 0 "runs/199"
runs "$(run 201 main push in_progress $at)"; jobs 201 queued ""
expect "created in the same second, higher id: comes later" wait 0 0 "Dev is free"
runs "$(run 100 epic/BRF-006 $d in_progress $before)"; jobs 100 completed success in_progress
expect "a run of the same branch is not looked at" wait 0 0 "Dev is free"
runs "$(run 100 epic/BRF-007 $d completed $before failure 2026-12-28T11:58:00Z)"
expect "failed two minutes ago: its failed jobs may run again" wait 1 0 "runs/100"
runs "$(run 100 epic/BRF-007 $d completed $before failure 2026-12-28T11:50:00Z)"
expect "failed ten minutes ago: its turn is over" wait 0 0 "Dev is free"
runs "$(run 100 epic/BRF-007 $d completed $before success 2026-12-28T11:59:00Z)"
expect "passed: its turn is over at once" wait 0 0 "Dev is free"
runs "$(run 100 epic/BRF-007 $d in_progress $before)"; jobs 100 completed success in_progress
echo 2 > "$FAKE/busy"; echo '{"workflow_runs":[]}' > "$FAKE/runs.done.json"
expect "it waits, then goes on" wait 0 30 "Waiting for the run https://example.com/runs/100"
new main; echo "not json" > "$FAKE/runs.json"
expect "an unreadable answer never counts as free" wait 1 0 "a readable answer of the GitHub API"
expect "nor for the tests" check 1 0 "no readable answer"
new main; runs "$(run 100 epic/BRF-007 $d in_progress $before)"
expect "a failed job query never counts as free" wait 1 0 "a readable answer of the GitHub API"
new epic/BRF-006
expect "tests of another workflow: no deployment to come, dev holds this branch" tests 0 0 "Dev holds epic/BRF-006."
runs "$(run 100 epic/BRF-006 push in_progress $before)"; jobs 100 none ""
expect "this branch's deployment is still to come" tests 1 0 "runs/100, which still deploys this branch"
jobs 100 in_progress ""
expect "or runs" tests 1 0 "runs/100, which still deploys this branch"
echo 1 > "$FAKE/busy"; echo '{"workflow_runs":[]}' > "$FAKE/runs.done.json"
expect "they wait for it, then go on" tests 0 30 "Dev holds epic/BRF-006."
rm "$FAKE/busy"; jobs 100 completed skipped
expect "a push of records deploys nothing" tests 0 0 "Dev holds epic/BRF-006."
new main
expect "dev holds another branch: they don't run" tests 1 0 "Dev belongs to main now"
echo "not json" > "$FAKE/runs.json"
expect "an unreadable answer never counts as deployed" tests 1 0 "a readable answer of the GitHub API"
exit "$fail"
