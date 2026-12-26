#!/usr/bin/env bash
# Writes the stack configuration file of one environment (dev-stack.json or prod-stack.json): the stack's outputs, already picked
# out of the CDK outputs file by the deploy step, plus the redirect addresses of infra/lib/config.ts (ARCH-004 D-7, §3.1).
# Not secrets. Tested in the pull request by test-stack-config.sh.
# Usage: stack-config.sh <dev|prod> <stack-outputs.json> <out.json>   (run from the repository root)
set -euo pipefail

environment="${1:?dev|prod}"
outputs="${2:?stack-outputs.json}"
out="${3:?out.json}"
case "$environment" in
  dev | prod) ;;
  *) echo "unknown environment: $environment" >&2; exit 2 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
(cd infra && npx ts-node --prefer-ts-exts bin/app-redirects.ts "$environment") > "$tmp/redirects.json"
jq -s 'add' "$outputs" "$tmp/redirects.json" > "$out"
