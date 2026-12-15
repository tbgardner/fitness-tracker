#!/usr/bin/env bash
# Unit test of the size check (DES-002 D-10): fixture distributions just below and just above 110% of a baseline.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
expect() { # <expected exit> <label> <command...>
  local want="$1" label="$2"; shift 2
  local out got; out="$("$@" 2>&1)"; got=$?
  if [ "$got" != "$want" ]; then echo "FAIL: $label: exit $got (want $want): $out"; fail=1; else echo "ok: $label"; fi
}
mkdir -p "$tmp/a/sub" "$tmp/b/sub" "$tmp/c/sub"
echo 1000 > "$tmp/baseline.txt"
head -c 600 /dev/zero > "$tmp/a/x.bin"; head -c 500 /dev/zero > "$tmp/a/sub/y.bin"   # 1100 = exactly 110%
head -c 600 /dev/zero > "$tmp/b/x.bin"; head -c 501 /dev/zero > "$tmp/b/sub/y.bin"   # 1101 = just above
head -c 900 /dev/zero > "$tmp/c/x.bin"                                                # below the baseline
expect 0 "exactly 110% passes" ./check-visual-refresh.sh size "$tmp/a" "$tmp/baseline.txt"
expect 1 "just above 110% fails" ./check-visual-refresh.sh size "$tmp/b" "$tmp/baseline.txt"
expect 0 "below the baseline passes" ./check-visual-refresh.sh size "$tmp/c" "$tmp/baseline.txt"
expect 1 "missing distribution fails" ./check-visual-refresh.sh size "$tmp/none" "$tmp/baseline.txt"
echo abc > "$tmp/bad.txt"
expect 1 "bad baseline fails" ./check-visual-refresh.sh size "$tmp/a" "$tmp/bad.txt"
exit "$fail"
