#!/usr/bin/env bash
# Script test of remove-typed-text.py: the texts that UiAutomator logs are removed, everything else stays.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
check() { # <label> <command...>
  local label="$1"; shift
  if "$@" > /dev/null 2>&1; then echo "ok: $label"; else echo "FAIL: $label"; fail=1; fi
}
mkdir -p "$tmp/results/device"
log="$tmp/results/device/logcat-case.txt"
printf '%s\n' \
  "12-27 07:00:00.100  10  20 D UiObject2: Setting text to 'typed-one'." \
  "12-27 07:00:00.200  10  20 D UiDevice: Executing shell command: input text typed-two" \
  "12-27 07:00:00.300  10  20 D UiDevice: Executing shell command: input keyboard text typed-three" \
  "12-27 07:00:00.400  10  20 D UiDevice: Executing shell command: input keyevent KEYCODE_BACK" > "$log"
printf 'Setting text to "typed-four"\r\nkept\n' > "$tmp/gradle.log"
printf 'input text of a picture\n' > "$tmp/results/screen.png"
./remove-typed-text.py "$tmp/results" "$tmp/gradle.log" "$tmp/missing" > "$tmp/out"
check "no typed text is left" bash -c "! grep -rq typed- '$tmp/results' '$tmp/gradle.log'"
check "the lines stay" test "$(grep -c '(removed)' "$log")" = 3
check "other commands stay" grep -q 'input keyevent KEYCODE_BACK' "$log"
check "the next line stays" grep -q '^kept' "$tmp/gradle.log"
check "other files stay" grep -q 'of a picture' "$tmp/results/screen.png"
check "the count is printed" grep -qx 'Typed texts removed from the logs: 4.' "$tmp/out"
./remove-typed-text.py "$tmp/results" > "$tmp/out"
check "a second run finds nothing" grep -qx 'Typed texts removed from the logs: 0.' "$tmp/out"
exit $fail
