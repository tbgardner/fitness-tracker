#!/usr/bin/env bash
# Fixture test of check-secrets.sh (ARCH-004 D-9): each of the four patterns fails the script, clean files pass.
# Fixtures are assembled from text pieces at run time in a temporary repository: no real key, and no pattern in this file.
set -uo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
n=0
expect() { # <expected exit> <label> <file content> [<second file content>]
  local want="$1" label="$2" r out got
  n=$((n + 1)); r="$tmp/r$n"
  mkdir -p "$r"; git -C "$r" init -q
  printf '%s\n' "$3" > "$r/a.txt"
  [ -n "${4:-}" ] && printf '%s\n' "$4" > "$r/b.txt"
  git -C "$r" add -A
  out="$("$here/check-secrets.sh" "$r" 2>&1)"; got=$?
  if [ "$got" != "$want" ]; then echo "FAIL: $label: exit $got (want $want): $out"; fail=1; else echo "ok: $label"; fi
  if [ "$want" = 1 ]; then case "$out" in *"$3"*) echo "FAIL: $label: output repeats the secret"; fail=1 ;; esac; fi
}
dashes="-----"
filler="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
expect 1 "PEM private-key header" "${dashes}BEGIN PRIVATE KEY${dashes}"
expect 1 "PEM RSA private-key header" "${dashes}BEGIN RSA PRIVATE KEY${dashes}"
expect 1 "Google client secret" "clientSecret: GOCSPX-${filler}"
expect 1 "JWT" "token=eyJ${filler}.eyJ${filler}.${filler}"
expect 1 "Apple key id next to a private key" '{"keyId": "ABCDE12345", "privateKey": "'"${filler}${filler}"'"}'
expect 1 "Apple key id and private key in a YAML file" "keyId: ABCDE12345
privateKey: ${filler}${filler}"
expect 0 "PEM public-key header passes" "${dashes}BEGIN PUBLIC KEY${dashes}"
expect 0 "Google client secret prefix alone passes" "the prefix GOCSPX- is documented"
expect 0 "JWT header alone passes" "eyJ${filler}"
expect 0 "key id without a private key passes" '{"keyId": "ABCDE12345"}'
expect 0 "private key by name only passes" '{"privateKey": "<set in Secrets Manager>"}'
expect 0 "key id and private key in two files pass" '{"keyId": "ABCDE12345"}' "privateKey: ${filler}${filler}"
expect 0 "clean file passes" "val x = 1"
r="$tmp/untracked"; mkdir -p "$r"; git -C "$r" init -q; echo ok > "$r/a.txt"; git -C "$r" add -A
printf '%s\n' "${dashes}BEGIN PRIVATE KEY${dashes}" > "$r/new.txt"
if "$here/check-secrets.sh" "$r" > /dev/null 2>&1; then echo "ok: untracked file is ignored"; else echo "FAIL: untracked file scanned"; fail=1; fi
exit "$fail"
