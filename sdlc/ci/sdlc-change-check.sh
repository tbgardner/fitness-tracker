#!/usr/bin/env bash
# Scope check for a change request (conventions: Task execution, Review rule 3): when the title starts with
# "PLAN-NNN/TASK-n:", run check_change.py for that task against the files changed since the base branch.
# Usage: sdlc-change-check.sh "<change request title>" <base ref>
set -euo pipefail

title="$1"; base="$2"
root="$(cd "$(dirname "$0")/../.." && pwd)"
export PYTHONDONTWRITEBYTECODE=1
tmp="${RUNNER_TEMP:-$(mktemp -d)}"

if [[ ! "$title" =~ ^(PLAN-[0-9]{3})/(TASK-[0-9]+): ]]; then
  echo "Title does not start with PLAN-NNN/TASK-n: — no Plan task to check this change against."
  exit 0
fi
plan_id="${BASH_REMATCH[1]}"; task="${BASH_REMATCH[2]}"
plans=("$root"/sdlc/artifacts/*/"$plan_id".yaml)
if [[ ! -f "${plans[0]}" ]]; then
  echo "::error::$plan_id not found under sdlc/artifacts/"; exit 1
fi
git -C "$root" diff --name-only "$base"...HEAD > "$tmp/changed.txt"
python3 "$root/sdlc/tools/check_change.py" "${plans[0]}" "$task" --changed "$tmp/changed.txt" --repo "$root" --title "$title"
