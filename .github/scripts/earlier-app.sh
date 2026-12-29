#!/usr/bin/env bash
# The earlier Android app for the dev tests (PLAN-007/TASK-19, ARCH-007 D-6): the debug app built from the commit in
# .github/earlier-app-commit.txt with the dev settings (the -Pfitness.* properties of dev-stack-properties.sh).
#   earlier-app.sh commit                       prints the fixed commit
#   earlier-app.sh build <folder> [-P...]       leaves <folder>/earlier-app-debug.apk; if it is already there (restored from the cache),
#                                               nothing is built
# The build runs in a separate git worktree, so the working tree under test is not touched. The workflow caches <folder> under a key
# made of the commit and the properties, so a second run takes the app from the cache. Properties hold no secrets (dev stack values).
# Environment: GRADLE_TASK (default :app:assembleDebug), EARLIER_APP_COMMIT_FILE; set them only to test this script.
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
commit_file="${EARLIER_APP_COMMIT_FILE:-$root/.github/earlier-app-commit.txt}"

commit="$({ grep -v '^[[:space:]]*#' "$commit_file" || true; } | { grep -v '^[[:space:]]*$' || true; } | head -n 1 | tr -d '[:space:]')"
if ! [[ "$commit" =~ ^[0-9a-f]{40}$ ]]; then echo "earlier-app.sh: no full commit in $commit_file" >&2; exit 2; fi

case "${1:-}" in
  commit) echo "$commit" ;;
  build)
    out="${2:?usage: earlier-app.sh build <folder> [-P...]}"
    shift 2
    mkdir -p "$out"
    apk="$out/earlier-app-debug.apk"
    if [ -f "$apk" ]; then echo "The earlier app is in the cache ($apk); not built again."; exit 0; fi
    git -C "$root" cat-file -e "$commit^{commit}" 2> /dev/null || { echo "earlier-app.sh: commit $commit is not in this clone (fetch the full history)." >&2; exit 1; }
    tree="$(mktemp -d)"
    trap 'git -C "$root" worktree remove --force "$tree" > /dev/null 2>&1 || rm -rf "$tree"' EXIT
    git -C "$root" worktree add --detach "$tree" "$commit" > /dev/null
    echo "Building the earlier app from ${commit:0:8}."
    (cd "$tree" && ./gradlew "${GRADLE_TASK:-:app:assembleDebug}" "$@")
    built="$(find "$tree/app/build/outputs/apk/debug" -name '*.apk' 2> /dev/null | head -n 1)"
    [ -n "$built" ] || { echo "earlier-app.sh: the build wrote no debug APK." >&2; exit 1; }
    cp "$built" "$apk"
    echo "Kept $apk."
    ;;
  *) echo "usage: earlier-app.sh commit | build <folder> [-P...]" >&2; exit 2 ;;
esac
