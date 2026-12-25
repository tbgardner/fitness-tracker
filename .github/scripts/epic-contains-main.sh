#!/usr/bin/env bash
# Fails unless the commit of a run on an epic branch contains the newest commit of main. Deploying an epic that is behind main
# would take the resources that main added since out of the dev stack.
# (sdlc/artifacts/logging-and-calendar/runbooks/epic-branch.md, part 3)
# Usage: epic-contains-main.sh [<commit>]   (default HEAD; needs a checkout with full history)
set -euo pipefail
commit="${1:-HEAD}"
git fetch --quiet --no-tags origin +refs/heads/main:refs/remotes/origin/main
if git merge-base --is-ancestor origin/main "$commit"; then
  echo "This epic contains main ($(git rev-parse --short=12 origin/main))."
else
  echo "::error::This epic lacks $(git rev-list --count "$commit..origin/main") commit(s) of main: bring main into it first. Nothing is deployed to dev."
  exit 1
fi
