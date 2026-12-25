#!/usr/bin/env bash
# Classifies a change from its paths (FLC-032; DES-001 D-12, §10). Reads one path per line on stdin and prints:
#   records  every path is under sdlc/ or adapters/, a Markdown file or .gitignore: nothing to build or deploy
#   tests    every path is a record or under tests/acceptance*/ or tests/acceptance-helper/: the deployed code is unchanged
#   code     any other path, or no path at all
# With --app also (FLC-072):
#   app      every path is a record, a test or under app/ or iosApp/, and at least one is of the app: the stacks are unchanged
# The deploy workflow classifies a push with it (--app), and the release gate classifies the commits between a tagged commit and its
# nearest deployed ancestor. The gate never passes --app: for a release an app change is code. The record paths are the same as pr-pipeline's job `changes`.
set -euo pipefail
app=code
if [ "${1:-}" = --app ]; then app=app; fi
class=records
any=0
while IFS= read -r f || [ -n "$f" ]; do
  [ -n "$f" ] || continue
  any=1
  case "$f" in
    sdlc/*|adapters/*|*.md|.gitignore) ;;
    tests/acceptance/*|tests/acceptance-*/*)   # tests/acceptance-*/ includes tests/acceptance-helper/
      if [ "$class" = records ]; then class=tests; fi ;;
    # A CDK test reads this app file (fitness-web-hosting.test.ts: the privacy notice version); pr-pipeline's job `changes` too.
    app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/auth/SignUpScreen.kt) echo code; exit 0 ;;
    app/*|iosApp/*)
      if [ "$app" = code ]; then echo code; exit 0; fi
      class=app ;;
    *) echo code; exit 0 ;;
  esac
done
if [ "$any" = 0 ]; then echo code; else echo "$class"; fi
