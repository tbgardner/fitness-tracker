#!/usr/bin/env bash
# Script test of earlier-app.sh (PLAN-007/TASK-19): the commit comes from the one file, an APK already in the folder (the cache)
# is not built again, and a missing or short commit is refused.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
check() { if [ "$2" = "$3" ]; then echo "ok: $1"; else echo "FAIL: $1 (got '$2', want '$3')"; fail=1; fi; }

want="$(grep -v '^[[:space:]]*#' ../earlier-app-commit.txt | grep -v '^[[:space:]]*$')"
check "commit is read from the file" "$(./earlier-app.sh commit)" "$want"

mkdir "$tmp/cache"; : > "$tmp/cache/earlier-app-debug.apk"
out="$(GRADLE_TASK=:no-such ./earlier-app.sh build "$tmp/cache" -Pfitness.apiUrl=x 2>&1)"; rc=$?
check "a cached app is not built again (exit)" "$rc" "0"
check "a cached app is not built again (message)" "$(grep -c 'in the cache' <<<"$out")" "1"

echo "# only a comment" > "$tmp/bad.txt"
EARLIER_APP_COMMIT_FILE="$tmp/bad.txt" ./earlier-app.sh commit > /dev/null 2>&1; check "no commit is refused" "$?" "2"
echo "abc123" > "$tmp/short.txt"
EARLIER_APP_COMMIT_FILE="$tmp/short.txt" ./earlier-app.sh commit > /dev/null 2>&1; check "a short commit is refused" "$?" "2"
exit "$fail"
