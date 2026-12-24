#!/usr/bin/env bash
# Prints the commit a pull request's changes are measured against.
# On pull_request events actions/checkout checks out the PR's merge commit: the PR head merged into the base branch as
# it is now. github.event.pull_request.base.sha is not updated when the base branch moves, so a diff against it also
# counts the base branch's newer commits as the PR's changes (PLAN-001/TASK-18: run.py, README.md, TST-001 and PLAN-001
# from #74 and #75 reported as TASK-18's). The merge commit's first parent is the base branch commit it was built on.
# A GitLab merge request pipeline without merged results (`detached`) checks out the branch itself. Its last commit can be
# a merge too, of main into the branch, whose first parent is the branch's own earlier work: the base given is right there.
# Usage: pr-base.sh <github.event.pull_request.base.sha>   (falls back to it when HEAD is not the platform's merge commit)
set -euo pipefail
if [ "${CI_MERGE_REQUEST_EVENT_TYPE:-}" != detached ] && [ "$(git rev-list --parents -n 1 HEAD | wc -w)" -eq 3 ]; then
  git rev-parse HEAD^1
else
  echo "$1"
fi
