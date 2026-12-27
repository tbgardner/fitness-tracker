#!/usr/bin/env bash
# FLC-078 (TST-004 test_data): the fixed provider accounts in dev are one set for every run, so two runs that reset them must not
# overlap. This script waits until no earlier run of the other workflow holds them. An unfinished earlier run holds them while:
#   deploy.yml          (manual runs only, FLC-054) its job acceptance-dev is not completed
#   release-matrix.yml  its jobs e2e-browser and e2e-android are not all completed
# A job the run doesn't list yet is still to come, so it counts as not completed. "Earlier" is created_at, then the run id: only the
# later run waits, so two runs never wait for each other. Runs of the same workflow are not checked: their concurrency groups
# (release-matrix, acceptance-dev) already exclude each other, and waiting for a run queued behind our own group would never end.
# It never cancels a run. An API answer it can't read counts as "still held". Prints only run links (public repository).
# Needs GH_TOKEN (actions: read) and the runner's GITHUB_REPOSITORY, GITHUB_RUN_ID and GITHUB_WORKFLOW_REF.
# The job names below are the `name:` of those jobs: change them together.
# Usage: wait-for-dev-accounts.sh   (POLL_SECONDS, default 60, and TIMEOUT_SECONDS, default 7200, are for the script test)
# Exit 0: the accounts are free. Exit 1: still held after the time-out. Exit 2: called from another workflow.
set -euo pipefail

poll="${POLL_SECONDS:-60}"
timeout="${TIMEOUT_SECONDS:-7200}"
api="repos/$GITHUB_REPOSITORY/actions"

# holds: a jq filter on a run's jobs; true while the run holds the accounts.
case "$GITHUB_WORKFLOW_REF" in
  */release-matrix.yml@*)
    other=deploy.yml
    query="event=workflow_dispatch&per_page=100"
    holds='[.jobs[] | select(.name | startswith("Acceptance tests against dev"))]
      | length == 0 or any(.[]; .status != "completed")'
    ;;
  */deploy.yml@*)
    other=release-matrix.yml
    query="per_page=100"
    holds='[.jobs[] | select(.name | startswith("e2e in ") or startswith("e2e on the Android emulator"))]
      | (any(.[]; .name | startswith("e2e on the Android emulator")) | not) or any(.[]; .status != "completed")'
    ;;
  *)
    echo "::error::wait-for-dev-accounts.sh knows only deploy.yml and release-matrix.yml, not $GITHUB_WORKFLOW_REF."
    exit 2
    ;;
esac

created=""
holder=""   # the link of the run that holds the accounts; empty when they are free

# find_holder: sets holder. Fails when an API answer can't be read.
find_holder() {
  local runs earlier id url jobs held
  holder=""
  if [ -z "$created" ]; then
    created="$(gh api "$api/runs/$GITHUB_RUN_ID" | jq -er '.created_at')" || { created=""; return 1; }
  fi
  runs="$(gh api "$api/workflows/$other/runs?$query")" || return 1
  earlier="$(jq -r --arg created "$created" --argjson id "$GITHUB_RUN_ID" '
    .workflow_runs | sort_by(.created_at, .id)[]
    | select(.status != "completed" and [.created_at, .id] < [$created, $id]) | "\(.id) \(.html_url)"' <<< "$runs")" || return 1
  while read -r id url; do
    [ -n "$id" ] || continue
    jobs="$(gh api "$api/runs/$id/jobs?per_page=100" < /dev/null)" || return 1
    held="$(jq -r "$holds" <<< "$jobs")" || return 1
    case "$held" in
      true) holder="$url"; return 0 ;;
      false) ;;
      *) return 1 ;;
    esac
  done <<< "$earlier"
}

SECONDS=0
while true; do
  if find_holder; then
    if [ -z "$holder" ]; then
      echo "No earlier $other run holds the shared dev accounts."
      exit 0
    fi
    waiting_for="the earlier $other run $holder, which holds the shared dev accounts"
  else
    waiting_for="a readable answer of the GitHub API about the earlier $other runs"
  fi
  if [ "$SECONDS" -ge "$timeout" ]; then
    echo "::error::Gave up after $((timeout / 60)) minutes of waiting for $waiting_for. Start this run again when it has finished."
    exit 1
  fi
  echo "Waiting for $waiting_for (${SECONDS}s so far)."
  sleep "$poll"
done
