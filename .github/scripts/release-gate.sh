#!/usr/bin/env bash
# The release gate (FLC-020, FLC-032; DES-001 D-10, §10): a version tag releases to the stores only if, for the tagged commit, the
# deploy workflow's run passed (acceptance tests against dev and the prod deployment) and an iOS end-to-end run on the simulator
# passed (nightly-ios-e2e, the nightly run or one started by hand). A merge that changes only records or acceptance tests deploys
# nothing to prod (FLC-032), so for a tagged commit whose own run deployed nothing the gate takes the nearest ancestor whose run
# deployed to prod, when every commit between them changes only records or acceptance tests (classify-paths.sh) and, for a tagged
# commit that changes acceptance tests, its own acceptance tests passed. Read-only: the GitHub API with github.token and the
# git history. Never prints a secret.
#   gate                                       asks the API about $GITHUB_SHA ($GITHUB_REPOSITORY, GH_TOKEN) and decides. A run started
#                                              by hand (workflow_dispatch) must be on a version tag; its written reason for going
#                                              ahead without a passed iOS run (FLC-037) comes in $OVERRIDE_IOS_E2E, never as text in
#                                              a script.
#   decide <deploy.json> <ios.json> <sha> [<ancestry> [<reason>]]
#                                              decides from two API answers (workflow runs of each workflow); the unit test
#                                              (test-release-gate.sh) feeds it fixture files. The deploy runs carry two fields the
#                                              gate adds from each run's jobs: deployed_prod (the job "Deploy to prod" succeeded)
#                                              and acceptance_passed (the job "Acceptance tests against dev" succeeded).
#                                              <ancestry>: lines "<sha> <records|tests|code>", the tagged commit first, then its
#                                              first-parent ancestors; default: the tagged commit as code.
#                                              <reason>: the iOS override (FLC-037). With a non-empty reason a missing or failed iOS
#                                              run is a warning, and the reason, commit and run link go to $GITHUB_STEP_SUMMARY.
#                                              The deploy-run check has no override.
# Exit 0: both runs passed. Exit 1: the message names what is missing and how to start it.
set -euo pipefail

# passed <runs.json> <sha>: succeeds if a run of that commit concluded success.
passed() {
  jq -e --arg sha "$2" '[.workflow_runs[]? | select(.head_sha == $sha and .conclusion == "success")] | length > 0' "$1" > /dev/null
}

# run_has <runs.json> <sha> <field>: succeeds if a successful run of that commit has the field true.
run_has() {
  jq -e --arg sha "$2" --arg field "$3" \
    '[.workflow_runs[]? | select(.head_sha == $sha and .conclusion == "success" and .[$field] == true)] | length > 0' "$1" > /dev/null
}

# deployed <deploy.json> <sha> <ancestry>: the tagged commit is in prod, by its own run or through its nearest deployed ancestor.
deployed() {
  local deploy="$1" sha="$2" ancestry="$3" first=1 commit class
  while read -r commit class; do
    [ -n "$commit" ] || continue
    if run_has "$deploy" "$commit" deployed_prod; then return 0; fi
    # Anything but records or acceptance tests changes what is deployed, and it has no deploy to prod: nothing before it counts.
    if [ "$class" = code ]; then return 1; fi
    if [ "$first" = 1 ] && [ "$class" = tests ] && ! run_has "$deploy" "$commit" acceptance_passed; then return 1; fi
    first=0
  done < "$ancestry"
  return 1
}

decide() {
  local deploy="${1:?deploy.json}" ios="${2:?ios.json}" sha="${3:?sha}" ancestry="${4:-}" reason="${5:-}" missing=0 own=""
  # One line, no control characters: the reason is free text from the person who started the run (public repository).
  reason="$(printf '%s' "$reason" | tr -d '\000-\037\177')"
  if [ -z "$ancestry" ]; then own="$(mktemp)"; echo "$sha code" > "$own"; ancestry="$own"; fi
  if ! deployed "$deploy" "$sha" "$ancestry"; then
    echo "::error::No passed deploy run that deployed to prod for commit ${sha:0:12} (acceptance tests against dev and the prod deployment), or for the nearest earlier commit that changed code when only records and acceptance tests lie between. Wait for the deploy run to pass, or approve its prod deployment."
    missing=1
  fi
  if ! passed "$ios" "$sha"; then
    if [ -n "$reason" ]; then
      echo "::warning::No passed iOS end-to-end run for commit ${sha:0:12}; the release goes ahead with the iOS override. Reason: ${reason//::/: :}"
      if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
        {
          echo "### iOS end-to-end override"
          echo "The release gate let this release go ahead without a passed iOS end-to-end run."
          echo "- Reason: ${reason}"
          echo "- Commit: ${sha}"
          echo "- Run: ${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:-}/actions/runs/${GITHUB_RUN_ID:-}"
          echo "- Before promoting the iOS build from TestFlight, check it on an iPhone (acceptance demo runbook, Part C) and record the result and this reason in the release record."
        } >> "$GITHUB_STEP_SUMMARY"
      fi
    else
      echo "::error::No passed iOS end-to-end run for commit ${sha:0:12}. Start one with: gh workflow run nightly-ios-e2e.yml --ref main (it tests the newest commit of main), then tag again when it has passed. Or, with the PM's agreement, release without it: gh workflow run release.yml --ref <tag> -f override_ios_e2e=\"<reason>\" (then check the TestFlight build by hand, acceptance demo runbook Part C)."
      missing=1
    fi
  fi
  if [ -n "$own" ]; then rm -f "$own"; fi
  return "$missing"
}

case "${1:?step}" in
  gate)
    # A run started by hand must be on a version tag, so GITHUB_SHA is the tagged commit.
    if [ "${GITHUB_EVENT_NAME:-}" = workflow_dispatch ] && ! [[ "${GITHUB_REF:-}" =~ ^refs/tags/v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
      echo "::error::A manual release run must be started on a version tag: gh workflow run release.yml --ref vMAJOR.MINOR.PATCH -f override_ios_e2e=\"<reason>\"."
      exit 1
    fi
    dir="$(mktemp -d)"
    trap 'rm -rf "$dir"' EXIT
    # The tagged commit and its first-parent ancestors up to the first one that changes code (at most 50), with their class.
    : > "$dir/ancestry"
    echo '{"workflow_runs":[]}' > "$dir/deploy.json"
    for commit in $(git rev-list --first-parent -n 50 "$GITHUB_SHA"); do
      if git rev-parse --verify -q "$commit^" > /dev/null; then
        class="$(git diff --name-only "$commit^" "$commit" | .github/scripts/classify-paths.sh)"
      else
        class=code
      fi
      echo "$commit $class" >> "$dir/ancestry"
      gh api "repos/$GITHUB_REPOSITORY/actions/workflows/deploy.yml/runs?head_sha=$commit&per_page=100" > "$dir/runs.json"
      # Add what each successful run did: its prod deployment and its acceptance tests.
      for id in $(jq -r '.workflow_runs[]? | select(.conclusion == "success") | .id' "$dir/runs.json"); do
        gh api "repos/$GITHUB_REPOSITORY/actions/runs/$id/jobs?per_page=100" > "$dir/jobs.json"
        jq --argjson id "$id" --slurpfile jobs "$dir/jobs.json" '
          .workflow_runs |= map(if .id == $id then . + {
            deployed_prod: ([$jobs[0].jobs[] | select(.name | startswith("Deploy to prod")) | select(.conclusion == "success")] | length > 0),
            acceptance_passed: ([$jobs[0].jobs[] | select(.name | startswith("Acceptance tests against dev")) | select(.conclusion == "success")] | length > 0)
          } else . end)' "$dir/runs.json" > "$dir/runs-enriched.json"
        mv "$dir/runs-enriched.json" "$dir/runs.json"
      done
      jq -s '{workflow_runs: (.[0].workflow_runs + .[1].workflow_runs)}' "$dir/deploy.json" "$dir/runs.json" > "$dir/merged.json"
      mv "$dir/merged.json" "$dir/deploy.json"
      if [ "$class" = code ]; then break; fi
    done
    gh api "repos/$GITHUB_REPOSITORY/actions/workflows/nightly-ios-e2e.yml/runs?head_sha=$GITHUB_SHA&per_page=100" > "$dir/ios.json"
    decide "$dir/deploy.json" "$dir/ios.json" "$GITHUB_SHA" "$dir/ancestry" "${OVERRIDE_IOS_E2E:-}"
    echo "Release gate passed for ${GITHUB_SHA:0:12}."
    ;;
  decide)
    shift
    decide "$@"
    ;;
  *)
    echo "unknown step" >&2; exit 2
    ;;
esac
