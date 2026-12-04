#!/usr/bin/env bash
# Runs the infra level of the acceptance tests, tests/acceptance/src/infra (PLAN-001/TASK-12, TST-001 levels: infra).
# 1. Type-checks the suite: a compile error fails this script.
# 2. Runs it with jest and writes JUnit results to tests/acceptance/build/test-results/infra/.
# Failing tests don't fail this script: check_cases.py is the gate on the results (a test of a case whose implementing task is
# not merged may fail). A jest run that writes no results does fail it.
set -uo pipefail
cd "$(dirname "$0")"

suite=../tests/acceptance/src/infra
results=../tests/acceptance/build/test-results/infra
rm -rf "$results"

if [ -z "$(find "$suite" -name '*.ts' 2>/dev/null | head -n 1)" ]; then
  echo "No infra acceptance tests in $suite yet."
  exit 0
fi

npx tsc -p tsconfig.acceptance.json || { echo "The infra acceptance tests don't compile."; exit 1; }

npx jest -c jest.acceptance.config.js --ci
status=$?
if [ -s "$results/TEST-infra.xml" ]; then
  [ "$status" -eq 0 ] || echo "Some infra acceptance tests failed; check_cases.py decides whether that fails the pipeline."
  exit 0
fi
echo "jest wrote no results (exit code $status)."
exit 1
