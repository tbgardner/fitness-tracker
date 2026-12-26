#!/usr/bin/env bash
# Secret scan (PLAN-004/TASK-36; ARCH-004 D-9, CP-004/NFR-2): fails when a tracked file holds
#   1. a PEM private-key header,
#   2. a Google client secret (GOCSPX-...),
#   3. an Apple key id next to a private key (a keyId of 10 capitals/digits and a privateKey value in one file),
#   4. a JWT (three base64url parts, the first two starting like JSON "{").
# Usage: check-secrets.sh [<repository root>]   (default: the current directory). Reads only files git tracks.
# Prints the file and the pattern, never the matched text.
set -uo pipefail
root="${1:-.}"
cd "$root" || { echo "check-secrets: cannot enter $root" >&2; exit 2; }
git rev-parse --is-inside-work-tree > /dev/null 2>&1 || { echo "check-secrets: $root is not a git work tree" >&2; exit 2; }

pem='-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----'
google='GOCSPX-[A-Za-z0-9_-]{20,}'
jwt='eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}'
apple_id='["'"'"']?keyId["'"'"']?[[:space:]]*[:=][[:space:]]*["'"'"']?[A-Z0-9]{10}["'"'"']?([^A-Za-z0-9]|$)'
apple_key='["'"'"']?privateKey["'"'"']?[[:space:]]*[:=][[:space:]]*["'"'"']?[^[:space:]"'"'"']{20,}'

found=0
report() { echo "check-secrets: $2 in tracked file: $1"; found=1; }
while IFS= read -r -d '' f; do
  [ -f "$f" ] || continue
  grep -Iq . "$f" 2> /dev/null || continue   # empty or binary
  grep -Eq -e "$pem" -- "$f" && report "$f" "PEM private-key header"
  grep -Eq -e "$google" -- "$f" && report "$f" "Google client secret"
  grep -Eq -e "$jwt" -- "$f" && report "$f" "JWT"
  if grep -Eq -e "$apple_id" -- "$f" && grep -Eq -e "$apple_key" -- "$f"; then report "$f" "Apple key id next to a private key"; fi
done < <(git ls-files -z)

[ "$found" = 0 ] && echo "check-secrets: no secret found"
exit "$found"
