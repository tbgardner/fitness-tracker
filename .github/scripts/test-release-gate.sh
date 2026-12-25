#!/usr/bin/env bash
# Unit test of the release gate's decision (FLC-020): passing and failing API answers from fixture files.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
fx=fixtures/release-gate
sha=1111111111111111111111111111111111111111
fail=0

expect() { # <expected exit> <deploy fixture> <ios fixture> <message part or ''> [<ancestry fixture>]
  local want="$1" out got ancestry=()
  if [ -n "${5:-}" ]; then ancestry=("$fx/$5"); fi
  out="$(./release-gate.sh decide "$fx/$2" "$fx/$3" "$sha" ${ancestry[@]+"${ancestry[@]}"} 2>&1)"; got=$?
  if [ "$got" != "$want" ] || { [ -n "$4" ] && ! grep -q -- "$4" <<< "$out"; }; then
    echo "FAIL: deploy=$2 ios=$3 ancestry=${5:-}: exit $got (want $want), output: $out"; fail=1
  else
    echo "ok: deploy=$2 ios=$3 ancestry=${5:-} -> $want"
  fi
}

expect 0 passed.json passed.json ''
expect 1 failed.json passed.json 'No passed deploy run'
expect 1 none.json passed.json 'No passed deploy run'
expect 1 passed.json failed.json 'nightly-ios-e2e.yml --ref main'
expect 1 passed.json none.json 'No passed iOS end-to-end run'
expect 1 passed.json running-or-other-commit.json 'No passed iOS end-to-end run'
expect 1 running-or-other-commit.json running-or-other-commit.json 'No passed deploy run'
# FLC-032: a merge of records or acceptance tests deploys nothing; the gate looks for the nearest deployed ancestor.
# the run of the tagged commit passed but never deployed to prod (its prod deployment waits for approval)
expect 1 deploy-code-no-prod.json passed.json 'No passed deploy run' ancestry-code.txt
expect 0 deploy-records-then-prod.json passed.json '' ancestry-records.txt
expect 0 deploy-tests-then-prod.json passed.json '' ancestry-tests.txt
expect 1 deploy-tests-acceptance-failed.json passed.json 'No passed deploy run' ancestry-tests.txt
expect 1 deploy-ancestor-failed.json passed.json 'No passed deploy run' ancestry-records.txt
expect 1 deploy-code-between.json passed.json 'No passed deploy run' ancestry-code-between.txt
expect 1 deploy-records-then-prod.json passed.json 'No passed deploy run' ancestry-short.txt
expect 1 deploy-records-then-prod.json passed.json 'No passed deploy run'
expect 1 deploy-records-then-prod.json none.json 'No passed iOS end-to-end run' ancestry-records.txt
out="$(./release-gate.sh decide "$fx/none.json" "$fx/none.json" "$sha" 2>&1)"
if ! { grep -q 'deploy run' <<< "$out" && grep -q 'iOS end-to-end' <<< "$out"; }; then echo "FAIL: both missing must name both"; fail=1; fi
# FLC-037: the iOS override. expect_override <expected exit> <deploy> <ios> <reason> <message part or ''>
summary="$(mktemp)"
expect_override() {
  local want="$1" out got
  : > "$summary"
  out="$(GITHUB_STEP_SUMMARY="$summary" GITHUB_REPOSITORY=o/r GITHUB_RUN_ID=7 ./release-gate.sh decide "$fx/$2" "$fx/$3" "$sha" "" "$4" 2>&1)"; got=$?
  if [ "$got" != "$want" ] || { [ -n "$5" ] && ! grep -q -- "$5" <<< "$out"; }; then
    echo "FAIL: override deploy=$2 ios=$3 reason='$4': exit $got (want $want), output: $out"; fail=1
  else
    echo "ok: override deploy=$2 ios=$3 reason='$4' -> $want"
  fi
}
expect_override 0 passed.json failed.json 'simulator broken' '::warning::.*simulator broken'
if ! { grep -q 'simulator broken' "$summary" && grep -q "$sha" "$summary" && grep -q 'actions/runs/7' "$summary"; }; then
  echo "FAIL: summary lacks reason, commit or run link"; fail=1
fi
expect_override 0 passed.json none.json 'simulator broken' '::warning::'
expect_override 1 failed.json failed.json 'simulator broken' 'No passed deploy run'
expect_override 1 none.json passed.json 'simulator broken' 'No passed deploy run'
expect_override 1 passed.json failed.json '' 'release.yml --ref'
expect_override 1 passed.json none.json '' 'override_ios_e2e'
expect_override 0 passed.json passed.json 'unneeded' ''
rm -f "$summary"
# The path classes the deploy workflow and the gate share (FLC-032).
classify() { # <expected class> <paths, newline separated> [--app]
  local got
  got="$(printf '%s' "$2" | ./classify-paths.sh ${3:+"$3"})"
  if [ "$got" != "$1" ]; then echo "FAIL: classify ${3:-} '$2': $got (want $1)"; fail=1; else echo "ok: classify ${3:-} -> $1"; fi
}
classify records $'sdlc/artifacts/x.yaml\nREADME.md\n.gitignore\nadapters/a.py'
classify tests $'sdlc/x.yaml\ntests/acceptance/src/a.kt\ntests/acceptance-android/b.kt\ntests/acceptance-helper/c.kt'
classify code $'tests/acceptance/a.kt\nbackend/a.kt'
classify code '.github/workflows/deploy.yml'
classify code 'tests/unit/a.kt'
classify code ''
# FLC-072: only the deploy workflow (--app) tells an app change from code; for the gate it stays code.
classify code 'app/src/a.kt'
classify code $'sdlc/x.yaml\niosApp/a.swift'
classify app 'app/src/a.kt' --app
classify app $'app/src/a.kt\ntests/acceptance/a.kt\nsdlc/x.yaml' --app
classify app $'tests/acceptance/a.kt\niosApp/a.swift' --app
classify code $'app/src/a.kt\nshared/src/a.kt' --app
classify code $'app/src/a.kt\nbackend/a.kt' --app
classify code $'app/src/a.kt\ninfra/lib/a.ts' --app
classify code $'app/src/a.kt\nweb/privacy/index.html' --app
classify code $'app/src/a.kt\n.github/workflows/deploy.yml' --app
classify code 'app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/auth/SignUpScreen.kt' --app
classify tests $'sdlc/x.yaml\ntests/acceptance/a.kt' --app
classify records 'README.md' --app
classify code '' --app
exit "$fail"
