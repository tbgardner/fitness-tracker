#!/usr/bin/env bash
# FLC-047 (TST-001 test_data: Monthly cap): prints the month's count of sign-ups in the dev user pool, the dev code catcher's
# counter (item PK SIGNUPS, SK yyyy-MM in UTC, in fitness-test-codes-dev; DES-001 §10), against the cap. Numbers only: never an
# email. Needs the test role's credentials (dynamodb:Query on the code table). Never fails the job.
# Usage: test-sign-ups.sh <label> [cap, default 9000]
set -uo pipefail

label="${1:-now}"
cap="${2:-9000}"
month="$(date -u +%Y-%m)"
count="$(aws dynamodb query --table-name fitness-test-codes-dev \
  --key-condition-expression 'PK = :pk AND SK = :month' \
  --expression-attribute-values "{\":pk\":{\"S\":\"SIGNUPS\"},\":month\":{\"S\":\"$month\"}}" \
  --consistent-read --query 'Items[0].count.N' --output text 2>/dev/null)"
if [ -z "$count" ] || [ "$count" = "None" ]; then count=0; fi
if ! [[ "$count" =~ ^[0-9]+$ ]]; then
  echo "Test sign-ups in dev, $month ($label): could not be read"
  exit 0
fi
line="Test sign-ups in dev, $month ($label): $count of $cap"
echo "$line"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "- $line" >> "$GITHUB_STEP_SUMMARY"; fi
if [ "$count" -ge "$cap" ]; then
  echo "::warning::Monthly test sign-up cap reached ($count/$cap): tests that need a new user are skipped, so the acceptance gate fails until next month (or an emergency override, D-12)."
fi
exit 0
