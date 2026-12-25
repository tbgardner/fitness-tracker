#!/usr/bin/env bash
# Writes the stack configuration file of one environment (dev-stack.json or prod-stack.json) from the CDK outputs file and the
# redirect addresses of infra/lib/config.ts (ARCH-004 D-7, §3.1). Not secrets. Tested in the pull request by test-stack-config.sh.
# Usage: stack-config.sh <dev|prod> <cdk-outputs.json> <out.json>   (run from the repository root)
set -euo pipefail

environment="${1:?dev|prod}"
outputs="${2:?cdk-outputs.json}"
out="${3:?out.json}"
case "$environment" in
  dev) fields='{userPoolId: .UserPoolId, mobileAppClientId: .MobileAppClientId, webAppClientId: .WebAppClientId, apiUrl: .ApiUrl, webAppUrl: .WebAppUrl, authDomain: .AuthDomain, testProviderUrl: .TestProviderUrl}' ;;
  prod) fields='{userPoolId: .UserPoolId, mobileAppClientId: .MobileAppClientId, apiUrl: .ApiUrl, webAppUrl: .WebAppUrl, authDomain: .AuthDomain}' ;;
  *) echo "unknown environment: $environment" >&2; exit 2 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
jq --arg stack "fitness-$environment" ".[\$stack] | $fields" "$outputs" > "$tmp/outputs.json"
(cd infra && npx ts-node --prefer-ts-exts bin/app-redirects.ts "$environment") > "$tmp/redirects.json"
jq -s 'add' "$tmp/outputs.json" "$tmp/redirects.json" > "$out"
