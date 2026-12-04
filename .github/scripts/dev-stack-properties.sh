#!/usr/bin/env bash
# Prints the Gradle properties acceptance.<name>=<value> for the acceptance tests against dev (tests/acceptance/build.gradle.kts),
# from dev-stack.json, the dev stack's configuration that the deploy job uploads (PLAN-001/TASK-12). Not secrets.
# Usage: ./gradlew ... $(dev-stack-properties.sh dev-stack.json)
set -euo pipefail

jq -r 'to_entries[] | select(.value | type == "string" and test("^[A-Za-z0-9_:/.-]+$")) | "-Pacceptance.\(.key)=\(.value)"' "$1"
