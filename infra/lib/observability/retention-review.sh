#!/usr/bin/env bash
# Review of a deployed environment after an account was deleted (SPEC-001/US-3.AC-3, NFR-8; DES-001 §8). See README.md here.
# Reads only. Usage: retention-review.sh <dev|prod>; it asks for the deleted account's email and its custom exercise's name.
set -euo pipefail

env=${1:?usage: retention-review.sh <dev|prod>}
export AWS_REGION=eu-central-1 AWS_PAGER=''
read -rp 'Email of the deleted account: ' email
read -rp 'Name of its custom exercise: ' exercise
[ -n "$email" ] && [ -n "$exercise" ] || { echo 'Both are needed.'; exit 2; }

failed=0
fail() { echo "FAIL $*"; failed=1; }

days=$(aws dynamodb describe-continuous-backups --table-name "fitness-$env" --output text \
  --query 'ContinuousBackupsDescription.PointInTimeRecoveryDescription.RecoveryPeriodInDays')
echo "Backup window of fitness-$env: $days days"
[[ $days =~ ^[0-9]+$ ]] && [ "$days" -le 28 ] || fail "backup window of fitness-$env: $days"

# The stack's own groups, the API access log and any group Lambda created itself.
groups=()
for prefix in "fitness-$env-" "/aws/vendedlogs/fitness-$env/" "/aws/lambda/fitness-$env-"; do
  found=$(aws logs describe-log-groups --log-group-name-prefix "$prefix" --output text \
    --query 'logGroups[].[logGroupName, retentionInDays]')
  while read -r name retention; do
    [ -n "$name" ] && [ "$name" != None ] || continue
    groups+=("$name")
    echo "Log group $name: $retention days"
    [[ $retention =~ ^[0-9]+$ ]] && [ "$retention" -le 14 ] || fail "retention of $name: $retention"
  done <<<"$found"
done
[ ${#groups[@]} -gt 0 ] || { echo "No log groups found for $env."; exit 2; }

# The events are searched here, as plain text: a CloudWatch filter pattern matches terms and can miss text inside a line.
# They are not printed. A deletion's own log line must be among them, or the search proves nothing.
deletions=0
for group in "${groups[@]}"; do
  messages=$(aws logs filter-log-events --log-group-name "$group" --query 'events[].[message]' --output text)
  # matches <grep options> <text>: the number of lines of this group that hold the text.
  matches() { grep -c "$@" <<<"$messages" || true; }
  report() { [ "$1" -eq 0 ] || fail "$1 lines in $group match $2"; }
  report "$(matches -iF -e "$email")" 'the email'
  report "$(matches -iF -e "$exercise")" 'the exercise name'
  report "$(matches -F -e @)" @
  for field in weightKg reps exerciseId exerciseName confirmEmail; do
    report "$(matches -wF -e "$field")" "$field"
  done
  deletions=$((deletions + $(matches -F -e deleteAccount)))
done
[ "$deletions" -gt 0 ] || fail 'no deleteAccount line in the logs, so the deletion was not checked'

# CloudTrail's event history records Cognito calls for 90 days; it must not name the account.
events=$(aws cloudtrail lookup-events --lookup-attributes AttributeKey=EventSource,AttributeValue=cognito-idp.amazonaws.com \
  --start-time $(($(date +%s) - 86400)) --query 'Events[].CloudTrailEvent' --output text)
[ -n "$events" ] || fail 'no Cognito events in the last day, so nothing was checked'
! grep -qiF -- "$email" <<<"$events" || fail 'CloudTrail event history holds the email'

[ "$failed" -eq 0 ] && echo 'PASS: retention within limits, no email or workout data found.'
exit "$failed"
