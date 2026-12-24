#!/usr/bin/env bash
# Runs the sdlc artifact validators (ARCH-001 §10, last pipeline step) for every Plan in sdlc/artifacts/.
# For each PLAN-NNN.yaml it follows the parents (Architecture, Test design → Change proposal) and runs check_architecture, check_test,
# check_plan and checklinks, then checks that the generated plan view is up to date (conventions: Plan rule 11).
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
tools="$root/sdlc/tools"
export PYTHONDONTWRITEBYTECODE=1
status=0

parent() {  # parent <yaml-or-md file> <ID prefix> -> parent id, e.g. ARCH-001
  python3 - "$1" "$2" <<'PY'
import re, sys, yaml
text = open(sys.argv[1], encoding='utf-8').read()
m = re.match(r'---\n(.*?)\n---\n', text, re.S)
data = yaml.safe_load(m.group(1) if m else text)
found = [p['id'] for p in data.get('parents') or [] if str(p.get('id')).startswith(sys.argv[2])]
if not found:
    sys.exit(f'{sys.argv[1]}: no {sys.argv[2]} parent')
print(found[0])
PY
}

# shellcheck disable=SC2329  # called through run()
checklinks() {  # checklinks.py prints the broken links but always exits 0
  local out
  out="$(python3 "$tools/checklinks.py" "$@")"
  echo "$out"
  [ "$out" = 'all links resolve' ]
}

run() {  # run <label> <command...>
  echo "::group::$1"
  if "${@:2}"; then echo "::endgroup::"; else echo "::endgroup::"; echo "::error::$1 failed"; status=1; fi
}

# shellcheck disable=SC2329  # called through run()
view_is_current() {  # view_is_current <plan> <view>: the view is committed, and the same as a fresh one
  python3 "$tools/render_plan.py" "$1" && git -C "$root" ls-files --error-unmatch -- "$2" > /dev/null \
    && git -C "$root" diff --exit-code -- "$2"
}

no_parent() {  # no_parent <file>: its checks need a parent it doesn't name; the other files' checks still run
  echo "::error::$(basename "$1"): its checks could not run, a parent is missing"; status=1
}

shopt -s nullglob
for plan in "$root"/sdlc/artifacts/*/PLAN-*.yaml; do
  dir="$(dirname "$plan")"
  { des="$(parent "$plan" ARCH-)" && tst="$(parent "$plan" TST-)" && prop="$(parent "$dir/$tst.yaml" CP-)"; } \
    || { no_parent "$plan"; continue; }
  catalogue=("$dir/$des"-*.yaml)
  cd "$dir"
  run "$des architecture checks" python3 "$tools/check_architecture.py" "$des.md" "$prop.md" "$des.openapi.yaml" "${catalogue[@]##*/}"
  run "$tst test design checks" python3 "$tools/check_test.py" "$tst.yaml" "$prop.md"
  run "$(basename "$plan" .yaml) plan checks" python3 "$tools/check_plan.py" "$(basename "$plan")" "$prop.md" "$des.md" "$des.openapi.yaml" "$tst.yaml"
  docs=(*.md runbooks/*.md)
  run "links in $(basename "$dir")" checklinks "${docs[@]}"
  view="${plan%.yaml}.view.md"
  run "$(basename "$view") is up to date" view_is_current "$plan" "$view"
  cd "$root"
done
# Brief rules 1–7 and Change proposal rules 1–8, for every Brief and Change proposal (also those without a Plan yet; L-025)
for brief in "$root"/sdlc/artifacts/*/BRF-*.md; do
  run "$(basename "$brief" .md) brief checks" python3 "$tools/check_brief.py" "$brief"
done
for prop in "$root"/sdlc/artifacts/*/CP-*.md; do
  run "$(basename "$prop" .md) change proposal checks" python3 "$tools/check_proposal.py" "$prop"
done
# UX design rules 1–7 (L-029), for every UX design, against its parent Change proposal in the same folder
for ux in "$root"/sdlc/artifacts/*/UXD-*.md; do
  uxprop="$(parent "$ux" CP-)" || { no_parent "$ux"; continue; }
  run "$(basename "$ux" .md) ux checks" python3 "$tools/check_ux.py" "$ux" "$(dirname "$ux")/$uxprop.md"
done
# Change proposal rule 10: changes to earlier Change proposals, for every Change proposal (also those without a Plan yet)
for prop in "$root"/sdlc/artifacts/*/CP-*.md; do
  run "$(basename "$prop" .md) changes to earlier Change proposals" python3 "$tools/check_supersedes.py" "$prop"
done
# Feature folders (conventions: Feature): how each feature works today, consolidated from accepted Change proposals
if compgen -G "$root/sdlc/features/*/spec.md" > /dev/null; then
  run "feature folders" python3 "$tools/check_feature.py" --root "$root"
fi
# Release records (conventions: Release; L-060): their form; approval is checked by `sdlc/run release --approve`
if compgen -G "$root/sdlc/releases/REL-*.yaml" > /dev/null; then
  run "release records" python3 "$tools/build_release.py" --check-all --root "$root"
fi
# PI records (conventions: PI), only with cadence: pi
for pi in "$root"/sdlc/pi/PI-*.yaml; do
  run "$(basename "$pi" .yaml) PI checks" python3 "$tools/check_pi.py" "$pi"
done
# Framework lessons: the Log's form (sdlc/README.md: Improving the framework)
run "LESSONS.md log" python3 "$tools/check_lessons.py" "$root/sdlc/LESSONS.md"
# The installed framework release is unchanged (sdlc/README.md: Framework releases); nothing to check without a lock
run "framework files match sdlc/framework.lock.yaml" python3 "$tools/framework.py" --repo "$root" check
exit $status
