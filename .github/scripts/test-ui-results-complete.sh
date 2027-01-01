#!/usr/bin/env bash
# Script test of ui-results-complete.sh on a small source tree and hand-made results.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
expect() { # <expected exit> <label>
  local out got; out="$(./ui-results-complete.sh "$tmp/results" "$tmp/src" 2>&1)"; got=$?
  if [ "$got" != "$1" ]; then echo "FAIL: $2: exit $got (want $1): $out"; fail=1; else echo "ok: $2"; fi
}
source_of() { mkdir -p "$tmp/src"; printf 'package a.b\n\nclass %s {\n    @Test\n    fun x() = Unit\n}\n' "$1" > "$tmp/src/$1.kt"; }
result_of() { # <part> <class> <failures>
  local dir="$tmp/results/test-results-kotlin-ui-$1/build/test-results/wasmJsBrowserTest"; mkdir -p "$dir"
  printf '<?xml version="1.0"?>\n<testsuite name="a.b.%s" tests="1" skipped="0" failures="%s" errors="0">\n  <testcase name="x" classname="a.b.%s" time="0"/>\n</testsuite>\n' \
    "$2" "$3" "$2" > "$dir/TEST-a.b.$2.xml"
}

source_of LoginUiTest; source_of LoginUiTestOfMore; source_of HarnessSmokeTest
printf 'package a.b\n\nclass Screens\n' > "$tmp/src/Screens.kt"   # no tests: needs no result
mkdir -p "$tmp/results"
expect 1 "no results at all"
result_of 1 LoginUiTest 0; result_of 3 HarnessSmokeTest 0
expect 1 "a class whose name only starts like another's has no result"
result_of 2 LoginUiTestOfMore 1
expect 0 "every class ran; a failing case is check_cases.py's"
result_of 3 HarnessSmokeTest 1
expect 1 "a test of the harness failed"
rm -r "$tmp/results/test-results-kotlin-ui-3"
expect 1 "the harness's tests are missing"
exit $fail
