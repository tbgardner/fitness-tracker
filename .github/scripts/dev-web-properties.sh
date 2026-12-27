#!/usr/bin/env bash
# Prints the testProviders build property of the deployed dev web app (ARCH-004 §10, §10.2; TST-004 e2e strategy). Dev's web app is
# built with testProviders on for the automated tests, unless the run sets dev_web_real_providers for the manual real-account
# checks (PLAN-004/TASK-39). Prod never gets it. Usage: REAL_PROVIDERS=<true|false|empty> dev-web-properties.sh
set -euo pipefail

if [ "${REAL_PROVIDERS:-}" = true ]; then
  exit 0
fi
echo "-Pfitness.testProviders=true"
