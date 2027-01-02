#!/usr/bin/env bash
# FLC-168: the ui tests run in several jobs, each leaving out the classes of the others. Fails when a test class of src/ui has no
# result in any of them, or when a test of the ui harness itself (*SmokeTest) failed (FLC-164). Prints class names and counts only.
# Usage: ui-results-complete.sh <folder with the downloaded results> [folder of the ui test sources]
set -euo pipefail

results="$1"
root="$(cd "$(dirname "$0")/../.." && pwd)"
sources="${2:-$root/tests/acceptance/src/ui/kotlin}"

found="$(mktemp -d)"; trap 'rm -rf "$found"' EXIT
n=0
while IFS= read -r file; do
  n=$((n + 1)); mkdir "$found/$n"; cp "$file" "$found/$n/"
done < <(find "$results" -path '*wasmJsBrowserTest*' -name '*.xml')

missing=0; classes=0
while IFS= read -r source; do
  class="$(sed -nE 's/^(internal )?class ([A-Za-z0-9_]+).*/\2/p' "$source" | head -1)"
  [ -n "$class" ] || continue
  classes=$((classes + 1))
  if ! grep -rqE "<testcase [^>]*classname=\"([^\"]*\.)?${class}[\".]" "$found"; then
    echo "::error::no result of the ui test class $class"; missing=$((missing + 1))
  fi
done < <(grep -rlE '^[[:space:]]*@Test([^A-Za-z]|$)' "$sources" --include='*.kt' | sort)
echo "$classes ui test class(es), $missing without a result, $n result file(s)"
[ "$classes" -gt 0 ] && [ "$missing" -eq 0 ]

smoke="$found/smoke"; mkdir "$smoke"
i=0
while IFS= read -r file; do
  i=$((i + 1)); cp "$file" "$smoke/$i-$(basename "$file")"
done < <(find "$found" -mindepth 2 -path "$smoke" -prune -o -name '*SmokeTest*.xml' -print)
"$root/.github/scripts/require-passing.sh" "$smoke" SmokeTest
