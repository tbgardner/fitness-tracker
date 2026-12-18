#!/usr/bin/env bash
# Copies the three store screenshots of one platform's e2e run into the store screenshots pipeline output (DES-002 D-11,
# SPEC-002/US-10.AC-1, US-10.AC-3), then checks them: check-visual-refresh.sh screenshots <output> <store>.
# The screenshots are the evidence the e2e case TC-10.2.1 already saves (Test design rule 12), under their screen's name:
#   <evidence>/TC-10.2.1/<store>-calendar-with-edited-workout.png            -> <output>/<store>/calendar.png
#   <evidence>/TC-10.2.1/<store>-previous-performance-with-edited-set.png    -> <output>/<store>/log-workout.png (with previous performance)
#   <evidence>/TC-10.2.1/<store>-pr-dashboard-with-edited-pr.png             -> <output>/<store>/prs.png
# Usage: collect-store-screenshots.sh android|ios <evidence folder> <output folder>
# The web e2e run is never an input: the web app is not in the stores.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
store="${1:-}"; evidence="${2:-}"; out="${3:-}"
case "$store" in android|ios) ;; *) echo "usage: $0 android|ios <evidence folder> <output folder>" >&2; exit 2 ;; esac
[ -n "$evidence" ] && [ -n "$out" ] || { echo "usage: $0 android|ios <evidence folder> <output folder>" >&2; exit 2; }
[ -d "$evidence" ] || { echo "collect: no evidence folder at $evidence: did the $store e2e run save its screenshots?" >&2; exit 1; }
rm -rf "${out:?}/$store"; mkdir -p "$out/$store"
status=0
for pair in calendar:calendar-with-edited-workout log-workout:previous-performance-with-edited-set prs:pr-dashboard-with-edited-pr; do
  screen="${pair%%:*}"; source_name="$store-${pair#*:}.png"
  if [ -f "$evidence/TC-10.2.1/$source_name" ]; then
    cp "$evidence/TC-10.2.1/$source_name" "$out/$store/$screen.png"
  else
    echo "collect: FAIL — no $evidence/TC-10.2.1/$source_name for the $screen screenshot" >&2; status=1
  fi
done
[ "$status" = 0 ] || exit 1
"$here/check-visual-refresh.sh" screenshots "$out" "$store"
