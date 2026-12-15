#!/usr/bin/env bash
# Pipeline checks of the visual refresh (DES-002 D-10). Runs on every pull request, in the build job.
# Usage: check-visual-refresh.sh size [<distribution folder> [<baseline file>]]
#        check-visual-refresh.sh colours [<repository root>]
#        check-visual-refresh.sh theme [<repository root>]
# `size` (PLAN-002/TASK-1), `colours` and `theme` (PLAN-002/TASK-14); `store ids` is added by a later task.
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

# A colour literal in Kotlin: Color(0x…), Color(r, g, b), Color.White, Color.Black, Color.Transparent, …
colour_pattern='\bColor\(|\bColor\.(White|Black|Red|Green|Blue|Yellow|Cyan|Magenta|Gray|LightGray|DarkGray|Transparent|Unspecified)\b'

check_colours() { # SPEC-002/NFR-3, BR-3: no colour literal in app/src/** outside ui/theme/ (the count is of lines)
  local base="${1:-$root}"
  [ -d "$base/app/src" ] || { echo "colours: no app/src under $base" >&2; return 1; }
  local hits count
  hits="$(grep -rnE --include='*.kt' "$colour_pattern" "$base/app/src" | grep -v '/ui/theme/' || true)"
  if [ -z "$hits" ]; then count=0; else count="$(printf '%s\n' "$hits" | wc -l | tr -d ' ')"; fi
  if [ "$count" -gt 0 ]; then
    printf '%s\n' "$hits" >&2
    echo "colours: FAIL — $count colour values written in screen code outside the theme (ui/theme/)" >&2
    return 1
  fi
  echo "colours: ok — 0 colour values written in screen code outside the theme"
}

check_theme() { # DES-002 D-2, D-3: the generated files equal a fresh generation; the web page background is the theme's
  local base="${1:-$root}" status=0
  python3 "$here/generate-theme.py" --check --root "$base" || status=1
  local bg html="$base/app/src/wasmJsMain/resources/index.html"
  bg="$(sed -n 's/^[[:space:]]*background:[[:space:]]*"\(#[0-9A-Fa-f]\{6\}\)".*/\1/p' "$base/sdlc/artifacts/visual-refresh/UXD-002-theme.yaml" | head -n 1)"
  [ -f "$html" ] || { echo "theme: no index.html at $html" >&2; return 1; }
  if ! grep -qiE "background(-color)?:[[:space:]]*${bg}[[:space:];}]" "$html"; then
    echo "theme: FAIL — index.html has no background equal to the theme's background $bg" >&2; status=1
  fi
  if ! grep -qiE 'color-scheme:[[:space:]]*dark' "$html"; then
    echo "theme: FAIL — index.html has no color-scheme: dark" >&2; status=1
  fi
  [ "$status" = 0 ] && echo "theme: ok — generated files equal a fresh generation; index.html background is $bg, color-scheme dark"
  return "$status"
}

case "${1:-}" in
  size) shift; check_size "$@" ;;
  colours) shift; check_colours "$@" ;;
  theme) shift; check_theme "$@" ;;
  *) echo "usage: $0 size|colours|theme [...]" >&2; exit 2 ;;
esac
