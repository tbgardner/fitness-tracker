#!/usr/bin/env bash
# Pipeline checks of the visual refresh (DES-002 D-10). Runs on every pull request, in the build job.
# Usage: check-visual-refresh.sh size [<distribution folder> [<baseline file>]]
#        check-visual-refresh.sh colours [<repository root>]
#        check-visual-refresh.sh theme [<repository root>]
#        check-visual-refresh.sh ids [<repository root> [<ids file>]]
#        check-visual-refresh.sh screenshots <output folder> [android|ios ...]
# `size` (PLAN-002/TASK-1), `colours` and `theme` (PLAN-002/TASK-14), `ids` (PLAN-002/TASK-15), `screenshots` (PLAN-002/TASK-29).
#
# Store screenshot rules (DES-002 D-11, SPEC-002/US-10.AC-3), the ones `screenshots` checks. Each store has exactly three files
# in <output>/<store>/: calendar.png, log-workout.png, prs.png, all PNG, all portrait, all with the same size, one phone size.
#   android (Google Play, phone): each side 320 to 3840 px, the long side at most 2 times the short side.
#   ios (App Store, iPhone 6.9-inch display): 1260x2736, 1290x2796 or 1320x2868 px.
# These rules were written down from the stores' help pages as known when this task was built, not read from the live pages.
# The PM confirms or corrects them against the live pages in PLAN-002/TASK-32 (and PLAN-001/TASK-57); a change is a change here.
# With no store named, both stores are checked and the output folder may hold nothing else (no web screenshots).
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

check_ids() { # SPEC-002/US-9.AC-7, D-10 check 4: the store ids equal the values recorded in .github/store-ids.txt
  local base="${1:-$root}" file="${2:-${1:-$root}/.github/store-ids.txt}" status=0
  [ -f "$file" ] || { echo "ids: no recorded ids at $file" >&2; return 1; }
  local want_a want_i got_a got_i
  want_a="$(sed -n 's/^android\.applicationId=//p' "$file" | tr -d '[:space:]')"
  want_i="$(sed -n 's/^ios\.PRODUCT_BUNDLE_IDENTIFIER=//p' "$file" | tr -d '[:space:]')"
  [ -n "$want_a" ] && [ -n "$want_i" ] || { echo "ids: $file must record android.applicationId and ios.PRODUCT_BUNDLE_IDENTIFIER" >&2; return 1; }
  got_a="$(sed -n 's/^[[:space:]]*applicationId[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$base/app/build.gradle.kts")"
  if [ -z "$got_a" ] || [ "$(printf '%s\n' "$got_a" | sort -u | wc -l | tr -d ' ')" != 1 ] || [ "$(printf '%s\n' "$got_a" | head -n 1)" != "$want_a" ]; then
    echo "ids: FAIL — Android applicationId is '${got_a:-none}', recorded '$want_a'" >&2; status=1
  fi
  got_i="$(sed -n 's/^[[:space:]]*PRODUCT_BUNDLE_IDENTIFIER[[:space:]]*=[[:space:]]*\([^;]*\);.*/\1/p' "$base/iosApp/iosApp.xcodeproj/project.pbxproj" | tr -d '"' | sort -u)"
  if [ "$got_i" != "$want_i" ]; then
    echo "ids: FAIL — iOS PRODUCT_BUNDLE_IDENTIFIER is '${got_i:-none}', recorded '$want_i'" >&2; status=1
  fi
  [ "$status" = 0 ] && echo "ids: ok — Android $want_a, iOS $want_i, as recorded"
  return "$status"
}

png_size() { # prints "<width> <height>" of a PNG, from its IHDR chunk; fails when the file is not a PNG
  [ "$(head -c 8 "$1" | od -An -tx1 | tr -d ' \n')" = 89504e470d0a1a0a ] || return 1
  [ "$(od -An -c -j12 -N4 "$1" | tr -d ' \n')" = IHDR ] || return 1
  od -An -tu1 -j16 -N8 "$1" | awk 'NF == 8 { print $1 * 16777216 + $2 * 65536 + $3 * 256 + $4, $5 * 16777216 + $6 * 65536 + $7 * 256 + $8 }'
}

size_accepted() { # <store> <width> <height>
  local store="$1" w="$2" h="$3"
  case "$store" in
    android) [ "$w" -ge 320 ] && [ "$w" -le 3840 ] && [ "$h" -ge 320 ] && [ "$h" -le 3840 ] && [ "$h" -le $(( w * 2 )) ] && [ "$w" -le $(( h * 2 )) ] ;;
    ios) case "${w}x${h}" in 1260x2736|1290x2796|1320x2868) return 0 ;; *) return 1 ;; esac ;;
    *) return 1 ;;
  esac
}

check_screenshots() { # SPEC-002/US-10.AC-3, D-11: three screenshots per store, in a size the store accepts; none for the web
  local out="${1:-}"; shift || true
  [ -n "$out" ] && [ -d "$out" ] || { echo "screenshots: no output folder at '${out}'" >&2; return 1; }
  local stores=("$@") status=0 store file name dims w h first want
  if [ "${#stores[@]}" = 0 ]; then
    stores=(android ios)
    local extra
    extra="$(find "$out" -mindepth 1 -maxdepth 1 ! -name android ! -name ios | sort)"
    if [ -n "$extra" ]; then printf '%s\n' "$extra" >&2; echo "screenshots: FAIL — the output holds more than the two store folders (no web screenshots)" >&2; status=1; fi
  fi
  want="$(printf 'calendar.png\nlog-workout.png\nprs.png\n')"
  for store in "${stores[@]}"; do
    case "$store" in android|ios) ;; *) echo "screenshots: unknown store '$store'" >&2; return 2 ;; esac
    if [ ! -d "$out/$store" ]; then echo "screenshots: FAIL — no folder for $store in $out" >&2; status=1; continue; fi
    if [ "$(find "$out/$store" -mindepth 1 -maxdepth 1 -print | sed 's|.*/||' | sort)" != "$want" ] || [ -n "$(find "$out/$store" -mindepth 1 -maxdepth 1 ! -type f)" ]; then
      echo "screenshots: FAIL — $store must hold exactly calendar.png, log-workout.png and prs.png; it holds: $(find "$out/$store" -mindepth 1 -maxdepth 1 -print | sed 's|.*/||' | sort | tr '\n' ' ')" >&2
      status=1; continue
    fi
    first=""
    for name in calendar log-workout prs; do
      file="$out/$store/$name.png"
      if ! dims="$(png_size "$file")" || [ -z "$dims" ]; then echo "screenshots: FAIL — $store/$name.png is not a PNG" >&2; status=1; continue; fi
      read -r w h <<< "$dims"
      if [ "$h" -le "$w" ]; then echo "screenshots: FAIL — $store/$name.png is ${w}x${h}: not portrait" >&2; status=1
      elif ! size_accepted "$store" "$w" "$h"; then echo "screenshots: FAIL — $store/$name.png is ${w}x${h}: not a size the store accepts (rules in this script's header)" >&2; status=1; fi
      if [ -z "$first" ]; then first="${w}x${h}"
      elif [ "$first" != "${w}x${h}" ]; then echo "screenshots: FAIL — $store/$name.png is ${w}x${h}, the others are $first: one phone size per store" >&2; status=1; fi
    done
    [ "$status" = 0 ] && echo "screenshots: ok — $store has calendar, log-workout and prs at $first"
  done
  return "$status"
}

case "${1:-}" in
  screenshots) shift; check_screenshots "$@" ;;
  size) shift; check_size "$@" ;;
  colours) shift; check_colours "$@" ;;
  theme) shift; check_theme "$@" ;;
  ids) shift; check_ids "$@" ;;
  *) echo "usage: $0 size|colours|theme|ids|screenshots [...]" >&2; exit 2 ;;
esac
