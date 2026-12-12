#!/usr/bin/env bash
# The release gate (FLC-020; DES-001 D-10, §10): a version tag releases to the stores only if, for the tagged commit, the deploy
# workflow's run passed (acceptance tests against dev and the prod deployment) and an iOS end-to-end run on the simulator passed
# (nightly-ios-e2e, the nightly run or one started by hand). Read-only: the GitHub API with github.token. Never prints a secret.
#   gate                                       asks the API about $GITHUB_SHA ($GITHUB_REPOSITORY, GH_TOKEN) and decides
#   decide <deploy.json> <ios.json> <sha>      decides from two API answers (workflow runs of each workflow); the unit test
#                                              (test-release-gate.sh) feeds it fixture files
# Exit 0: both runs passed. Exit 1: the message names what is missing and how to start it.
set -euo pipefail

# passed <runs.json> <sha>: succeeds if a run of that commit concluded success.
passed() {
  jq -e --arg sha "$2" '[.workflow_runs[]? | select(.head_sha == $sha and .conclusion == "success")] | length > 0' "$1" > /dev/null
}

decide() {
  local deploy="${1:?deploy.json}" ios="${2:?ios.json}" sha="${3:?sha}" missing=0
  if ! passed "$deploy" "$sha"; then
    echo "::error::No passed deploy run for commit ${sha:0:12} (acceptance tests against dev and the prod deployment). Wait for the deploy run of that commit to pass, or approve its prod deployment."
    missing=1
  fi
  if ! passed "$ios" "$sha"; then
    echo "::error::No passed iOS end-to-end run for commit ${sha:0:12}. Start one with: gh workflow run nightly-ios-e2e.yml --ref main (it tests the newest commit of main), then tag again when it has passed."
    missing=1
  fi
  return "$missing"
}

case "${1:?step}" in
  gate)
    dir="$(mktemp -d)"
    trap 'rm -rf "$dir"' EXIT
    for workflow in deploy:deploy.yml ios:nightly-ios-e2e.yml; do
      gh api "repos/$GITHUB_REPOSITORY/actions/workflows/${workflow#*:}/runs?head_sha=$GITHUB_SHA&per_page=100" > "$dir/${workflow%%:*}.json"
    done
    decide "$dir/deploy.json" "$dir/ios.json" "$GITHUB_SHA"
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
