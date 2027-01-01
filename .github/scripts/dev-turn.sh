#!/usr/bin/env bash
# Briefs built at the same time, each on its branch epic/BRF-nnn, and main share one dev environment: they take turns. A turn is one
# run of deploy.yml: its deployment to dev, and in a manual run also the tests on dev after it.
#   dev-turn.sh wait    before the deployment: waits until no run of another branch has a turn, and none that started earlier still
#                       waits for one. "Earlier" is created_at, then the run id, so two runs never wait for each other. Then says
#                       (switch=true or false in GITHUB_OUTPUT) whether another branch deployed to dev last.
#   dev-turn.sh check   before the tests: fails when dev holds, or is getting, another branch's deployment. That happens when failed
#                       jobs run again after the turn has passed on: the tests would judge the wrong code.
#   dev-turn.sh tests   before the tests of another workflow (release-matrix.yml): waits until no deployment of this branch to dev is still
#                       to come, then does the same as `check`. Without it the first tests ran against what dev held before (FLC-170).
# A manual run whose tests failed keeps its turn for five more minutes: `sdlc/run` starts its failed jobs again once.
# Runs of the same branch are not looked at: the concurrency groups in deploy.yml order them, as before. It never cancels a run, and an
# answer it can't read never counts as free. Prints only run links (public repository).
# Needs GH_TOKEN (actions: read) and the runner's GITHUB_REPOSITORY, GITHUB_RUN_ID and GITHUB_REF_NAME.
# The job names below are the `name:` of the jobs in deploy.yml: change them together.
# POLL_SECONDS (60), TIMEOUT_SECONDS (20400) and NOW are for the script test.
set -euo pipefail

mode="${1:-}"
poll="${POLL_SECONDS:-60}"
timeout="${TIMEOUT_SECONDS:-20400}"
api="repos/$GITHUB_REPOSITORY/actions"
grace=300

# The turn of a run, from its jobs: waiting (not deployed yet), active, or over.
# shellcheck disable=SC2016  # jq's variables, not the shell's
turn='
  def job(name): [.jobs[] | select(.name | startswith(name))][0];
  job("Deploy to dev") as $deploy | job("Acceptance tests against dev") as $tests
  | if $deploy == null then "waiting"
    elif $deploy.status == "in_progress" then "active"
    elif $deploy.status != "completed" then "waiting"
    elif $event == "workflow_dispatch" and $deploy.conclusion == "success" and ($tests == null or $tests.status != "completed") then "active"
    else "over" end'

holder=""

# find_holder: sets holder to the link of a run that is in the way, or to nothing. Fails when an answer can't be read.
find_holder() {
  local created runs others id url event earlier jobs state
  holder=""
  created="$(gh api "$api/runs/$GITHUB_RUN_ID" | jq -er '.created_at')" || return 1
  runs="$(gh api "$api/workflows/deploy.yml/runs?per_page=100")" || return 1
  others="$(jq -r --arg created "$created" --argjson id "$GITHUB_RUN_ID" --arg branch "$GITHUB_REF_NAME" --argjson grace "$grace" \
    --argjson now "${NOW:-$(date +%s)}" '
    .workflow_runs | sort_by(.created_at, .id)[] | select(.head_branch != $branch)
    | (.status == "completed" and .event == "workflow_dispatch" and .conclusion == "failure"
       and (.updated_at | fromdateiso8601) + $grace > $now) as $again
    | select(.status != "completed" or $again)
    | "\(.id) \(.html_url) \(if $again then "again" else .event end) \([.created_at, .id] < [$created, $id])"' <<< "$runs")" || return 1
  while read -r id url event earlier; do
    [ -n "$id" ] || continue
    if [ "$event" = again ]; then
      [ "$mode" != wait ] || { holder="$url"; return 0; }
      continue
    fi
    jobs="$(gh api "$api/runs/$id/jobs?per_page=100" < /dev/null)" || return 1
    state="$(jq -er --arg event "$event" "$turn" <<< "$jobs")" || return 1
    if [ "$state" = active ] || { [ "$state" = waiting ] && [ "$earlier" = true ] && [ "$mode" = wait ]; }; then holder="$url"; return 0; fi
  done <<< "$others"
}

# find_own: sets holder to the link of a run of this branch that has not finished its deployment to dev yet, or to nothing.
find_own() {
  local runs own id url event jobs state
  holder=""
  runs="$(gh api "$api/workflows/deploy.yml/runs?per_page=100")" || return 1
  own="$(jq -r --arg branch "$GITHUB_REF_NAME" '
    .workflow_runs[] | select(.head_branch == $branch and .status != "completed") | "\(.id) \(.html_url) \(.event)"' <<< "$runs")" || return 1
  while read -r id url event; do
    [ -n "$id" ] || continue
    jobs="$(gh api "$api/runs/$id/jobs?per_page=100" < /dev/null)" || return 1
    state="$(jq -er --arg event "$event" "$turn" <<< "$jobs")" || return 1
    if [ "$state" != over ]; then holder="$url"; return 0; fi
  done <<< "$own"
}

# The branch that deployed to dev last: deploy-dev uploads dev-stack as its last step. Empty when unknown.
on_dev() {
  gh api "$api/artifacts?name=dev-stack&per_page=1" | jq -r '.artifacts[0].workflow_run.head_branch // empty'
}

case "$mode" in
  check|tests)
    SECONDS=0
    while [ "$mode" = tests ]; do
      if find_own; then
        [ -n "$holder" ] || break
        waiting_for="the run $holder, which still deploys this branch to dev"
      else
        waiting_for="a readable answer of the GitHub API about this branch's runs"
      fi
      if [ "$SECONDS" -ge "$timeout" ]; then
        echo "::error::Gave up after $((timeout / 60)) minutes of waiting for $waiting_for. Start this job again when it has finished."
        exit 1
      fi
      echo "Waiting for $waiting_for (${SECONDS}s so far)."
      sleep "$poll"
    done
    find_holder || { echo "::error::The GitHub API gave no readable answer about the other runs."; exit 1; }
    branch="$(on_dev)" || branch=""
    if [ -n "$holder" ] || [ "$branch" != "$GITHUB_REF_NAME" ]; then
      echo "::error::Dev belongs to ${holder:-"${branch:-an unknown branch}"} now, so these tests would judge the wrong code. Start a new run of this branch."
      exit 1
    fi
    echo "Dev holds $GITHUB_REF_NAME." ;;
  wait)
    SECONDS=0
    while true; do
      if find_holder; then
        [ -n "$holder" ] || break
        waiting_for="the run $holder of another branch, whose turn on dev is not over"
      else
        waiting_for="a readable answer of the GitHub API about the other runs"
      fi
      if [ "$SECONDS" -ge "$timeout" ]; then
        echo "::error::Gave up after $((timeout / 60)) minutes of waiting for $waiting_for. Start this run again when it has finished."
        exit 1
      fi
      echo "Waiting for $waiting_for (${SECONDS}s so far)."
      sleep "$poll"
    done
    branch="$(on_dev)" || branch=""
    if [ "$branch" = "$GITHUB_REF_NAME" ]; then switch=false; else switch=true; fi
    echo "switch=$switch" >> "${GITHUB_OUTPUT:-/dev/null}"
    echo "Dev is free. It holds ${branch:-an unknown branch} (another branch than this one: $switch)." ;;
  *)
    echo "usage: dev-turn.sh wait|check|tests" >&2; exit 2 ;;
esac
