#!/usr/bin/env bash
# Prints the Gradle properties for the acceptance tests against dev, from dev-stack.json, the dev stack's configuration that the
# deploy job uploads (PLAN-001/TASK-12). Not secrets.
# - acceptance.<name>=<value>: the tests' DevStack (tests/acceptance/build.gradle.kts).
# - fitness.region, fitness.userPoolId, fitness.appClientId (the mobile app client), fitness.apiUrl, fitness.webUrl: the Android
#   and iOS apps under test are built with the dev stack's values (Q-TASK-6-1, FLC-009, app/build.gradle.kts).
#   With an authDomain (the sign-in address) they also get fitness.authDomain, fitness.redirectUrl (the mobile callback of ARCH-004
#   D-7) and fitness.testProviders=true: a dev build signs in through the stand-in provider (ARCH-004 §3.1, D-8, PLAN-004/TASK-9,
#   TASK-14). The prod build never gets testProviders.
# Usage: ./gradlew ... $(dev-stack-properties.sh dev-stack.json)
set -euo pipefail

jq -r '
  def safe: type == "string" and test("^[A-Za-z0-9_:/.-]+$");
  (to_entries[] | select(.value | safe) | "-Pacceptance.\(.key)=\(.value)"),
  (select(.userPoolId | safe) | "-Pfitness.region=\(.userPoolId | split("_")[0])", "-Pfitness.userPoolId=\(.userPoolId)"),
  (select(.mobileAppClientId | safe) | "-Pfitness.appClientId=\(.mobileAppClientId)"),
  (select(.apiUrl | safe) | "-Pfitness.apiUrl=\(.apiUrl)"),
  (select(.webAppUrl | safe) | "-Pfitness.webUrl=\(.webAppUrl)"),
  (select(.authDomain | safe) | "-Pfitness.authDomain=\(.authDomain)", "-Pfitness.testProviders=true"),
  (select(.mobileRedirectUrl | safe) | "-Pfitness.redirectUrl=\(.mobileRedirectUrl)")
' "$1"
