#!/usr/bin/env bash
# PLAN-003/TASK-5: fail when a JUnit result folder has no tests, or a failure or error. Gradle's test tasks of the acceptance module
# never fail the build on a failing test (tests/acceptance/build.gradle.kts); this makes a step that must be green fail.
# Prints counts only, no test output.
# Usage: require-passing.sh <folder of JUnit XML files> [name filter, a substring of the file name]
set -euo pipefail

folder="$1"
filter="${2:-}"
tests=0; bad=0; files=0
shopt -s nullglob
for file in "$folder"/*"$filter"*.xml; do
  files=$((files + 1))
  header="$(grep -m1 '<testsuite ' "$file")"
  t="$(sed -E 's/.* tests="([0-9]+)".*/\1/' <<<"$header")"
  f="$(sed -E 's/.* failures="([0-9]+)".*/\1/' <<<"$header")"
  e="$(sed -E 's/.* errors="([0-9]+)".*/\1/' <<<"$header")"
  tests=$((tests + t)); bad=$((bad + f + e))
done
echo "$files result file(s): $tests test(s), $bad failed"
[ "$files" -gt 0 ] && [ "$tests" -gt 0 ] && [ "$bad" -eq 0 ]
