#!/usr/bin/env bash
# Fails a part of the dev tests (deploy.yml, job acceptance-dev-tests) when a required case failed in it, so that "re-run failed jobs"
# repeats that part and not the others. The gate itself is the job acceptance-dev, which judges the results of all parts together: a
# part can't tell whether a case without a result, or one that was skipped, has its result in another part. So this script reads the
# gate's answer and counts only the cases with a failed test. Prints case ids and test names only.
# Usage: dev-tests-part.sh <results folder> <level...>   (GATE, default acceptance-gate.sh, is for the script test)
set -uo pipefail

gate="${GATE:-$(dirname "$0")/acceptance-gate.sh}"
answer="$("$gate" "$@" 2>&1)"
code=$?
if [ -z "$(find "$1" -name '*.xml' 2> /dev/null | head -n 1)" ]; then echo "::error::This part wrote no test results."; exit 1; fi
if [ "$code" = 0 ]; then echo "No required case failed."; exit 0; fi
failed="$(grep -E 'required .* and not passing: .*\[fail\]' <<< "$answer")"
if [ -n "$failed" ]; then echo "$failed"; echo "::error::Required cases failed in this part."; exit 1; fi
# A gate that broke gives no summary line: never read that as "nothing failed".
if ! grep -q 'required cases .* passing' <<< "$answer"; then echo "::error::The gate gave no answer:"; echo "$answer"; exit 1; fi
echo "No required case failed in this part; the job \"Acceptance tests against dev\" judges all parts together."
