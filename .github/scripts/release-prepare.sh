#!/usr/bin/env bash
# Steps of the release workflow (PLAN-001/TASK-58, .github/workflows/release.yml). Never prints a secret.
#   check-main                      fails unless the tagged commit is on main (a release comes from main only, DES-001 §10)
#   prod-run                        writes run_id=<the newest prod deployment's run> to $GITHUB_OUTPUT
#   gradle-properties <stack.json>  writes ~/.gradle/gradle.properties: the version of the tag, the build number and the prod
#                                   stack's configuration (fitness.*, app/build.gradle.kts); sets VERSION_NAME, BUILD_NUMBER
#   install-fastlane                installs the gems of fastlane/Gemfile into $RUNNER_TEMP; sets GEM_HOME, BUNDLE_GEMFILE, BUNDLE_PATH
set -euo pipefail

case "${1:?step}" in
  check-main)
    git fetch --no-tags origin main
    if ! git merge-base --is-ancestor "$GITHUB_SHA" origin/main; then
      echo "::error::The tag $GITHUB_REF_NAME is not on main."; exit 1
    fi
    ;;
  prod-run)
    run_id="$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=prod-stack&per_page=1" --jq '.artifacts[0].workflow_run.id // empty')"
    if [ -z "$run_id" ]; then echo "::error::No prod-stack artifact: deploy to prod first."; exit 1; fi
    echo "run_id=$run_id" >> "$GITHUB_OUTPUT"
    ;;
  gradle-properties)
    stack="${2:?stack.json}"
    version="${GITHUB_REF_NAME#v}"
    if ! [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then echo "::error::The tag is not vMAJOR.MINOR.PATCH."; exit 1; fi
    mkdir -p "$HOME/.gradle"
    jq -r --arg version "$version" --arg build "$GITHUB_RUN_NUMBER" '
      def safe: type == "string" and test("^[A-Za-z0-9_:/.-]+$");
      "fitness.versionName=\($version)",
      "fitness.versionCode=\($build)",
      (select(.userPoolId | safe) | "fitness.region=\(.userPoolId | split("_")[0])", "fitness.userPoolId=\(.userPoolId)"),
      (select(.mobileAppClientId | safe) | "fitness.appClientId=\(.mobileAppClientId)"),
      (select(.apiUrl | safe) | "fitness.apiUrl=\(.apiUrl)"),
      (select(.webAppUrl | safe) | "fitness.webUrl=\(.webAppUrl)")
    ' "$stack" >> "$HOME/.gradle/gradle.properties"
    for key in userPoolId appClientId apiUrl; do
      grep -q "^fitness\.$key=" "$HOME/.gradle/gradle.properties" || { echo "::error::$key is missing from the prod stack configuration."; exit 1; }
    done
    { echo "VERSION_NAME=$version"; echo "BUILD_NUMBER=$GITHUB_RUN_NUMBER"; } >> "$GITHUB_ENV"
    ;;
  install-fastlane)
    # A user gem home: the system Ruby's gem folder may not be writable on ubuntu-latest (REV-TASK-58-r2 F-7).
    export GEM_HOME="$RUNNER_TEMP/gems" BUNDLE_GEMFILE="$GITHUB_WORKSPACE/fastlane/Gemfile" BUNDLE_PATH="$RUNNER_TEMP/bundle"
    export PATH="$GEM_HOME/bin:$PATH"
    gem install bundler --no-document
    bundle install
    { echo "GEM_HOME=$GEM_HOME"; echo "BUNDLE_GEMFILE=$BUNDLE_GEMFILE"; echo "BUNDLE_PATH=$BUNDLE_PATH"; } >> "$GITHUB_ENV"
    echo "$GEM_HOME/bin" >> "$GITHUB_PATH"
    ;;
  *)
    echo "unknown step" >&2; exit 2
    ;;
esac
