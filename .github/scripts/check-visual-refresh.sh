#!/usr/bin/env bash
# Pipeline checks of the visual refresh (DES-002 D-10). Runs on every pull request, in the build job.
# Usage: check-visual-refresh.sh size [<distribution folder> [<baseline file>]]
# Only the `size` check exists so far (PLAN-002/TASK-1); the other checks are added by later tasks.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"

# Total size in bytes of all files under a folder. Portable: no `du` or `stat` flags.
dist_size() {
  find "$1" -type f -exec wc -c {} + | awk '$2 != "total" || NF != 2 { s += $1 } END { print s + 0 }'
}

check_size() { # SPEC-002/NFR-4: the web distribution is at most 110% of the baseline
  local dist="${1:-$root/app/build/dist/wasmJs/productionExecutable}"
  local baseline_file="${2:-$root/.github/web-size-baseline.txt}"
  [ -d "$dist" ] || { echo "size: no distribution folder at $dist (run :app:wasmJsBrowserDistribution first)" >&2; return 1; }
  [ -f "$baseline_file" ] || { echo "size: no baseline file at $baseline_file" >&2; return 1; }
  local baseline actual limit
  baseline="$(tr -d '[:space:]' < "$baseline_file")"
  case "$baseline" in ''|*[!0-9]*) echo "size: the baseline must be a number of bytes, got '$baseline'" >&2; return 1 ;; esac
  actual="$(dist_size "$dist")"
  limit=$(( baseline * 110 / 100 ))
  if [ "$actual" -gt "$limit" ]; then
    echo "size: FAIL — the web distribution is $actual bytes, above the limit $limit (110% of the baseline $baseline)" >&2
    return 1
  fi
  echo "size: ok — $actual bytes, limit $limit (110% of the baseline $baseline)"
}

case "${1:-}" in
  size) shift; check_size "$@" ;;
  *) echo "usage: $0 size [<distribution folder> [<baseline file>]]" >&2; exit 2 ;;
esac
