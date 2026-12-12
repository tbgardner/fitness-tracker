#!/usr/bin/env bash
# Unit test of the release gate's decision (FLC-020): passing and failing API answers from fixture files.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
fx=fixtures/release-gate
sha=1111111111111111111111111111111111111111
fail=0

expect() { # <expected exit> <deploy fixture> <ios fixture> <message part or ''>
  local want="$1" out got
  out="$(./release-gate.sh decide "$fx/$2" "$fx/$3" "$sha" 2>&1)"; got=$?
  if [ "$got" != "$want" ] || { [ -n "$4" ] && ! grep -q -- "$4" <<< "$out"; }; then
    echo "FAIL: deploy=$2 ios=$3: exit $got (want $want), output: $out"; fail=1
  else
    echo "ok: deploy=$2 ios=$3 -> $want"
  fi
}

expect 0 passed.json passed.json ''
expect 1 failed.json passed.json 'No passed deploy run'
expect 1 none.json passed.json 'No passed deploy run'
expect 1 passed.json failed.json 'nightly-ios-e2e.yml --ref main'
expect 1 passed.json none.json 'No passed iOS end-to-end run'
expect 1 passed.json running-or-other-commit.json 'No passed iOS end-to-end run'
expect 1 running-or-other-commit.json running-or-other-commit.json 'No passed deploy run'
out="$(./release-gate.sh decide "$fx/none.json" "$fx/none.json" "$sha" 2>&1)"
if ! { grep -q 'deploy run' <<< "$out" && grep -q 'iOS end-to-end' <<< "$out"; }; then echo "FAIL: both missing must name both"; fail=1; fi
exit "$fail"
