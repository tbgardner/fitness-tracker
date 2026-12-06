#!/usr/bin/env bash
# Starts the acceptance helper (tests/acceptance-helper/server, PLAN-001/TASK-12, Q-TASK-12-3) in the background on the runner's
# loopback address, with the AWS credentials of the test role already in the environment, and waits until it listens.
# It also gets the mobile app client id and the API address from dev-stack.json, for logWorkout (FLC-004).
# The helper prints only the address it listens on and, for a failed request, the error's class: no codes, tokens or emails.
# Usage: start-acceptance-helper.sh <dev-stack.json>
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
log="${RUNNER_TEMP:-/tmp}/acceptance-helper.log"
user_pool_id="$(jq -r '.userPoolId // empty' "$1")"
if [ -z "$user_pool_id" ]; then echo "::error::dev-stack.json has no userPoolId"; exit 1; fi

# logWorkout (FLC-004) signs in as the test user with the mobile app client and calls the API; without these it is off.
app_client_id="$(jq -r '.mobileAppClientId // empty' "$1")"
api_url="$(jq -r '.apiUrl // empty' "$1")"

"$root/gradlew" -p "$root" --quiet :acceptance-helper-server:installDist
ACCEPTANCE_USER_POOL_ID="$user_pool_id" ACCEPTANCE_APP_CLIENT_ID="$app_client_id" ACCEPTANCE_API_URL="$api_url" nohup \
  "$root/tests/acceptance-helper/server/build/install/acceptance-helper-server/bin/acceptance-helper-server" > "$log" 2>&1 &

for _ in $(seq 1 60); do
  if grep -q 'acceptance helper listening' "$log"; then grep 'acceptance helper listening' "$log"; exit 0; fi
  sleep 1
done
echo "::error::The acceptance helper did not start."
cat "$log"
exit 1
