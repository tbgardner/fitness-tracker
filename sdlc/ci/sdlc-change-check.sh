#!/usr/bin/env bash
# Scope check for a change request (conventions: Task execution, Review rule 3): when the title starts with
# "PLAN-NNN/TASK-n:", run check_change.py for that task against the files changed since the base branch. Any change
# request: only a consolidation, a fast-lane change, a retirement or a framework upgrade changes sdlc/features/ (L-063).
# Usage: sdlc-change-check.sh "<change request title>" <base ref>
set -euo pipefail

title="$1"; base="$2"
# GitLab writes a merge request's draft state into its title, and marking it ready starts no new pipeline
while [[ "$title" =~ ^(\[Draft\]|\(Draft\)|Draft:)[[:space:]]*(.*)$ ]]; do title="${BASH_REMATCH[2]}"; done
root="$(cd "$(dirname "$0")/../.." && pwd)"
export PYTHONDONTWRITEBYTECODE=1
tmp="${RUNNER_TEMP:-$(mktemp -d)}"

changed() {  # changed [<path>...]: the paths this change request changes, a moved file at both its paths, unquoted
  git -C "$root" -c core.quotePath=false diff --name-only --no-renames "$base"...HEAD -- "$@"
}

# Feature folders (conventions: Feature rule 7; L-063): the source of truth for every consolidated Change proposal, so
# only the steps that own them change them: a consolidation (its copies compared with their sources here), a fast-lane
# change (sdlc/run flc checks the files its record lists), a retirement, or a framework upgrade's migration.
between='^(Land BRF-[0-9]{3}: |Bring [^ ]+ into epic/BRF-[0-9]{3})'   # the change requests of `sdlc/run parallel land` and `sync`
changed sdlc/features > "$tmp/features.txt"
if [[ -s "$tmp/features.txt" ]]; then
  if [[ "$title" =~ ^Consolidate\ (CP-[0-9]{3})\  ]]; then
    python3 "$root/sdlc/tools/check_feature.py" --consolidating "${BASH_REMATCH[1]}" --root "$root"
  elif [[ "$title" =~ ^FLC-[0-9]{3}/TASK-1: || "$title" =~ ^Retire\  ]] \
       || { [[ ! "$title" =~ $between ]] && changed sdlc/framework.lock.yaml | grep -q .; }; then
    echo "sdlc/features/ changed by a step that owns it: ok"
  elif [[ "$title" =~ $between ]]; then
    # Parallel Briefs (L-095): it brings changes that passed this check on their own branch, so the newest one of every file counts
    while IFS= read -r file; do
      last="$(git -C "$root" log -1 --no-merges --format='%H %s' "$base..HEAD" -- "$file")"
      step="${last#* }"
      if [[ -z "$last" ]] || { [[ ! "$step" =~ ^(FLC-[0-9]{3}/TASK-1:|Consolidate\ CP-[0-9]{3}\ |Retire\ ) ]] \
           && ! git -C "$root" show --format= --name-only "${last%% *}" | grep -qx sdlc/framework.lock.yaml; }; then
        echo "::error::$file was last changed by \"${step:-the merge itself, by hand}\", which may not change the feature folders (conventions: Feature rule 7; L-063)"
        exit 1
      fi
      echo "$file: $step"
    done < "$tmp/features.txt"
  else
    echo "::error::this change request changes the feature folders ($(tr '\n' ' ' < "$tmp/features.txt")), but only a"\
         "consolidation (\"Consolidate CP-NNN into …\"), a fast-lane change (\"FLC-NNN/TASK-1: …\"), a retirement"\
         "(\"Retire …\") or a framework upgrade may (conventions: Feature rule 7; L-063)"
    exit 1
  fi
fi

if [[ ! "$title" =~ ^(PLAN-[0-9]{3})/(TASK-[0-9]+): ]]; then
  echo "Title does not start with PLAN-NNN/TASK-n: — no Plan task to check this change against."
  exit 0
fi
plan_id="${BASH_REMATCH[1]}"; task="${BASH_REMATCH[2]}"
plans=("$root"/sdlc/artifacts/*/"$plan_id".yaml)
if [[ ! -f "${plans[0]}" ]]; then
  echo "::error::$plan_id not found under sdlc/artifacts/"; exit 1
fi
changed > "$tmp/changed.txt"
python3 "$root/sdlc/tools/check_change.py" "${plans[0]}" "$task" --changed "$tmp/changed.txt" --repo "$root" --title "$title"
