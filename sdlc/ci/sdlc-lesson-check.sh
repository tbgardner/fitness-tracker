#!/usr/bin/env bash
# Lessons rule (sdlc/README.md: Improving the framework): a change request that changes framework files adds an
# entry to the Log of sdlc/LESSONS.md, or one of its commits says `Lesson: none — <reason>`.
# Usage: sdlc-lesson-check.sh <base ref>
set -euo pipefail

base="$1"
root="$(cd "$(dirname "$0")/../.." && pwd)"
export PYTHONDONTWRITEBYTECODE=1
tmp="${RUNNER_TEMP:-$(mktemp -d)}"

git -C "$root" -c core.quotePath=false diff --name-only --no-renames "$base"...HEAD > "$tmp/lesson-changed.txt"
git -C "$root" log --format=%B "$base"..HEAD > "$tmp/lesson-messages.txt"
git -C "$root" show "$base:sdlc/LESSONS.md" > "$tmp/lesson-base.md" 2>/dev/null || : > "$tmp/lesson-base.md"
python3 "$root/sdlc/tools/check_lessons.py" "$root/sdlc/LESSONS.md" --base "$tmp/lesson-base.md" \
  --changed "$tmp/lesson-changed.txt" --messages "$tmp/lesson-messages.txt"
