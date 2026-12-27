#!/usr/bin/env bash
# check-cdk-diff.py for a pull request. Dev may hold the deployment of another Brief's branch (dev-turn.sh), with a table or bucket
# that this branch never had: the diff then shows it as removed, though the pull request doesn't remove it. So when the check
# fails, the stacks of the branch it goes into are built too, and only what they have can be removed by it.
# Usage: check-stored-data.sh <cdk diff output> <commit of the branch it goes into>
set -euo pipefail
diff="$1"; base="$2"
check=(.github/scripts/check-cdk-diff.py "$diff" --approved sdlc/approved-infra-changes.txt)
if "${check[@]}"; then exit 0; fi
grep -q 'fitness-dev' "$diff" || exit 1
echo "Once more, against the stacks of the branch it goes into (${base:0:12})."
work="$(mktemp -d)"
git cat-file -e "$base^{commit}" 2> /dev/null || git fetch --quiet --depth=1 origin "$base"
git worktree add --quiet --detach "$work/base" "$base"
(cd "$work/base/infra" && npm ci --silent && npx cdk synth --quiet --output "$work/out")
"${check[@]}" --base "$work/out"
