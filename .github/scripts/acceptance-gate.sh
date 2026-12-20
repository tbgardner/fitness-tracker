#!/usr/bin/env bash
# Gate on the test results per test case (PLAN-001/TASK-12; Test design rules 8, 9, 13): runs check_cases.py for every Plan in
# sdlc/artifacts/ and sdlc/archive/ (an archived Brief's cases stay required) on the JUnit results in one folder. A case is required when its implementing task is merged (a title in the git
# history of LOG_REF) or is the current change request's task (TITLE); a failing test of any other case is PENDING, not an error.
# check_cases.py prints case ids and test names only: no codes, tokens or email addresses.
# Usage: acceptance-gate.sh <results folder> <level...>
# Environment: LOG_REF  git ref whose history lists the merged change request titles (default HEAD)
#              TITLE    the change request title, "PLAN-NNN/TASK-n: ..." (pull requests only; adds --current TASK-n)
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
results="$1"; shift
export PYTHONDONTWRITEBYTECODE=1

titles="$(mktemp)"
git -C "$root" log --format=%s "${LOG_REF:-HEAD}" > "$titles"

current_plan=''; current_task=''
if [[ "${TITLE:-}" =~ ^(PLAN-[0-9]{3})/(TASK-[0-9]+): ]]; then
  current_plan="${BASH_REMATCH[1]}"; current_task="${BASH_REMATCH[2]}"
fi

mkdir -p "$results"
echo "JUnit result files: $(find "$results" -name '*.xml' | wc -l | tr -d ' ')"

status=0
shopt -s nullglob
for plan in "$root"/sdlc/artifacts/*/PLAN-*.yaml "$root"/sdlc/archive/*/PLAN-*.yaml; do
  current=()
  if [ "$(basename "$plan" .yaml)" = "$current_plan" ]; then current=(--current "$current_task"); fi
  echo "::group::$(basename "$plan" .yaml): cases at levels $*"
  # Each Plan sees only the tests of its own cases and of cases in no Test design (Q-TASK-1-1).
  scoped="$(mktemp -d)"
  python3 "$root/.github/scripts/scope-results.py" "$plan" "$results" "$scoped"
  if python3 "$root/sdlc/tools/check_cases.py" "$plan" --results "$scoped" --git-log "$titles" \
      ${current[@]+"${current[@]}"} --levels "$@" --quarantine "$root/tests/quarantine.yaml"; then
    echo "::endgroup::"
  else
    echo "::endgroup::"; echo "::error::$(basename "$plan" .yaml): case checks failed (levels $*)"; status=1
  fi
  rm -rf "$scoped"
done
rm -f "$titles"
exit $status
