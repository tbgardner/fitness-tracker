#!/usr/bin/env bash
# Runs the CDK unit test files that have a test named after a test case (TC-1.5.2, TST-003 TC-1.5.2). The acceptance gate requires
# those cases on every code change, also when the change skips the other CDK unit tests (L-043). Fails when a test fails.
set -euo pipefail
cd "$(dirname "$0")"

files=()
while IFS= read -r f; do files+=("$f"); done < <(grep -rlE "(describe|test|it|\))\(['\"\`](TST-[0-9]{3} )?TC-[0-9]" test --include='*.test.ts' | sort)
if [ "${#files[@]}" -eq 0 ]; then
  echo "No CDK unit test is named after a test case."
  exit 0
fi
npx jest --ci --runTestsByPath "${files[@]}"
