#!/usr/bin/env bash
# Script test of dev-stack-properties.sh (PLAN-004/TASK-9): with an authDomain in dev-stack.json the app builds get
# fitness.authDomain and fitness.testProviders=true; without one they get neither.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
base='"userPoolId":"eu-central-1_Abc123","mobileAppClientId":"m1","webAppClientId":"w1","apiUrl":"https://api.example.com","webAppUrl":"https://dev.example.com","appUrl":"https://dev.example.com/app/"'
echo "{$base,\"authDomain\":\"auth.dev.example.com\"}" > "$tmp/with.json"
echo "{$base}" > "$tmp/without.json"
echo "{$base}" | jq 'del(.appUrl)' > "$tmp/noapp.json"
with="$(./dev-stack-properties.sh "$tmp/with.json")"
without="$(./dev-stack-properties.sh "$tmp/without.json")"
noapp="$(./dev-stack-properties.sh "$tmp/noapp.json")"
check() { # <label> <text> <pattern> <want: yes|no>
  if grep -qxF -- "$3" <<<"$2"; then got=yes; else got=no; fi
  if [ "$got" != "$4" ]; then echo "FAIL: $1"; fail=1; else echo "ok: $1"; fi
}
check "authDomain gives fitness.authDomain" "$with" "-Pfitness.authDomain=auth.dev.example.com" yes
check "authDomain gives testProviders" "$with" "-Pfitness.testProviders=true" yes
check "authDomain gives acceptance.authDomain" "$with" "-Pacceptance.authDomain=auth.dev.example.com" yes
check "no authDomain, no fitness.authDomain" "$without" "-Pfitness.authDomain=auth.dev.example.com" no
check "no authDomain, no testProviders" "$without" "-Pfitness.testProviders=true" no
check "the other settings stay" "$without" "-Pfitness.apiUrl=https://api.example.com" yes
check "appUrl gives acceptance.appUrl" "$with" "-Pacceptance.appUrl=https://dev.example.com/app/" yes
check "webAppUrl still gives fitness.webUrl, without a path" "$with" "-Pfitness.webUrl=https://dev.example.com" yes
check "no appUrl, no acceptance.appUrl" "$noapp" "-Pacceptance.appUrl=https://dev.example.com/app/" no
check "no appUrl, the other settings stay" "$noapp" "-Pfitness.apiUrl=https://api.example.com" yes
exit "$fail"
