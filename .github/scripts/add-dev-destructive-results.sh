#!/usr/bin/env bash
# The seven new-user cases of TST-004 run only in dev-destructive.yml, and deploy.yml's test job skips them. This adds their results from
# the newest dev-destructive run that tested something to the job's own results, so the acceptance gate requires that they passed
# there (TST-004 exit criteria). Without such results the cases stay skipped, and the gate fails.
# Needs GH_TOKEN with actions: read. Prints case ids and numbers only.
# Usage: add-dev-destructive-results.sh <results folder>
set -euo pipefail

scripts="$(cd "$(dirname "$0")" && pwd)"
results="$1"
newest="$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=dev-destructive-results&per_page=100" --jq \
  '[.artifacts[] | select((.expired | not) and .workflow_run.head_branch == "main")] | sort_by(.created_at) | last // empty
   | "\(.id) \(.workflow_run.id) \(.created_at)"')"
if [ -z "$newest" ]; then
  echo "::warning::No dev-destructive results: run dev-destructive.yml. Until then its seven cases count as not passing."
  exit 0
fi
read -r artifact run created <<< "$newest"
echo "Results of dev-destructive run $run, $created:"
folder="$(mktemp -d)"
trap 'rm -rf "$folder"' EXIT
gh api "repos/$GITHUB_REPOSITORY/actions/artifacts/$artifact/zip" > "$folder/results.zip"
unzip -q "$folder/results.zip" -d "$folder/results"
python3 -I "$scripts/check-dev-destructive-results.py" "$folder/results" --add-to "$results"
