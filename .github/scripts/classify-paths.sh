#!/usr/bin/env bash
# Classifies a change from its paths (FLC-032; DES-001 D-12, §10). Reads one path per line on stdin and prints:
#   records  every path is under sdlc/ or adapters/, a Markdown file or .gitignore: nothing to build or deploy
#   tests    every path is a record or under tests/acceptance*/ or tests/acceptance-helper/: the deployed code is unchanged
#   code     any other path, or no path at all
# The deploy workflow classifies a push with it, and the release gate classifies the commits between a tagged commit and its
# nearest deployed ancestor. The record paths are the same as pr-pipeline's job `changes`.
set -euo pipefail
class=records
any=0
while IFS= read -r f || [ -n "$f" ]; do
  [ -n "$f" ] || continue
  any=1
  case "$f" in
    sdlc/*|adapters/*|*.md|.gitignore) ;;
    tests/acceptance/*|tests/acceptance-*/*) class=tests ;;   # tests/acceptance-*/ includes tests/acceptance-helper/
    *) echo code; exit 0 ;;
  esac
done
if [ "$any" = 0 ]; then echo code; else echo "$class"; fi
