#!/usr/bin/env bash
# Sets TEST_ROLE_ARN (in GITHUB_ENV) to the test role of the dev stack (PLAN-001/TASK-12, DES-001 §9), named
# fitness-github-test-dev (TEST_ROLE_NAME in infra/lib/test-role.ts), in the AWS account of the deploy role. The test role may not
# read the stack's outputs, so its ARN is built here. The account id is masked in the log.
# Usage: test-role-arn.sh <deploy role ARN>
set -euo pipefail

account="$(cut -d: -f5 <<<"$1")"
if [[ ! "$account" =~ ^[0-9]{12}$ ]]; then
  echo "::error::The deploy role ARN (vars.AWS_DEPLOY_ROLE_ARN) is not an IAM role ARN."
  exit 1
fi
echo "::add-mask::$account"
echo "TEST_ROLE_ARN=arn:aws:iam::$account:role/fitness-github-test-dev" >> "$GITHUB_ENV"
