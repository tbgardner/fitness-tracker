#!/usr/bin/env bash
# PLAN-004/TASK-38 (ARCH-004 D-8, §11.2; TST-004 test_data): the dev-destructive job reads the stand-in's count of billed Cognito
# users this month before it starts. The count is the number of items under PK `TESTPROVIDER#<yyyy-MM>` (UTC month) in the dev data
# table (AP-7): a `SEEN#` unit for the first sign-in of an account id, a `DELETED#` unit for each deletion of a test user. The stand-in
# refuses a sign-in past the cap of 45. One run of the job needs 6 units (six new-user ids), so it does not start with fewer left.
# The test role may Query this key (as StandInUsage in tests/acceptance does). Prints numbers only. Needs the test role's credentials.
# Usage: dev-destructive-count.sh check    reads the count; exit 1 when fewer than 6 units are left, or when the count can't be read
#        dev-destructive-count.sh report   reads it and prints it (after the run); never fails
# Environment (for the script test): MONTH overrides the UTC month, as yyyy-MM.
set -uo pipefail

mode="${1:-check}"
cap=45
needed=6
table=fitness-dev
month="${MONTH:-$(date -u +%Y-%m)}"

summary() {
  echo "$1"
  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "- $1" >> "$GITHUB_STEP_SUMMARY"; fi
}

count="$(aws dynamodb query --table-name "$table" \
  --key-condition-expression 'PK = :pk' \
  --expression-attribute-values "{\":pk\":{\"S\":\"TESTPROVIDER#$month\"}}" \
  --select COUNT --consistent-read --query 'Count' --output text 2>/dev/null)"
if ! [[ "$count" =~ ^[0-9]+$ ]]; then
  if [ "$mode" = report ]; then
    echo "Stand-in count of billed users, $month: could not be read"
    exit 0
  fi
  echo "::error::The stand-in's count of billed users for $month could not be read, so the run does not start (ARCH-004 D-8)."
  exit 1
fi

left=$((cap - count))
summary "Stand-in count of billed users, $month ($mode): $count of $cap, $left units left"
if [ "$mode" = check ] && [ "$left" -lt "$needed" ]; then
  echo "::error::Only $left units are left of the stand-in's monthly cap of $cap (a run needs $needed): the dev-destructive job does not start (ARCH-004 D-8, §11.2)."
  exit 1
fi
exit 0
