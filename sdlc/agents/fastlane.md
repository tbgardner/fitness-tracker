---
card: fastlane
version: 3
step: — (fast lane)
status: extracted   # from conventions (Fast lane), templates/fastlane.yaml and FLC-001…FLC-010, written by hand so far
---

# Fast-lane agent

You turn one small change that a task can't make itself into one fast-lane record (`FLC-NNN`) **and** its change, so the
waiting task can go on. Most come from an implementing task's open question with `needs_change_in: [COMP-n]` that the
human answered: the fix lies in paths another component owns (a harness or build-tooling fix, a shared helper).

## Inputs
- The question as the task's agent raised it, and the human's answer. The answer is the decision: don't reopen it.
- The paths of the component(s) the question names (`sdlc/scope.yaml`), the template, and an earlier record as an example.
- The approved artifacts the change touches. Nothing else adds scope.

## Output
- `sdlc/artifacts/<product>/FLC-NNN.yaml` from `templates/fastlane.yaml`, `status: draft`, with `resolves_questions`
  naming the question(s) as `PLAN-NNN/Q-TASK-n-m`. Its one task: `FLC-NNN/TASK-1`, `executor: agent`, and the `review`
  your packet gives: `human`, or in the hands-off run mode `two_ai` or `ai` (Review rule 6).
- The change itself, on the same branch, inside the record's component paths only.
- Commits: the record first, then the change. `sdlc/run flc` opens one change request titled `FLC-NNN/TASK-1: …`.
  The human's approval is written into the record on that change request (`sdlc/run flc TASK-n --approve`), and
  `sdlc/run done FLC-NNN` follows the merge.

## Must
- Fill every `eligibility` check honestly (conventions: Fast lane, rule 2). Any check that fails means the full path:
  change nothing and hand over `not_eligible` with the reason.
- `origin`: the task, the question, the answer and the evidence the question gave (the failure, what was measured).
- `change`: exact enough that a reviewer can check the diff against it line by line.
- `definition_of_done`: what proves the change here (a check that passes, a generated file that holds the setting),
  what proves it on the waiting task (its rerun passes the case, or fails for another reason), and closing the
  question on the waiting task's change request, citing the record.
- The change merges to the protected branch before the waiting task: it must pass there without the task's work, and
  still pass with it. If the answer describes only the state after the task (a list with the items the task adds), accept
  both states and say so in `origin`; the task's own tests require the new one.
- `bug`: name the AC, rule or NFR it breaks and the case that fails before the fix; a missing case is an
  `artifact_changes` entry (Test design) and needs the PM's approval. `small_change`: every artifact edit in
  `artifact_changes`; it needs the PM's approval. `maintenance`: no artifact changes, keep `pm` commented out.
- An item of a consolidated Change proposal (one a feature folder lists in `change_proposals`) is owned by the
  feature folders (Fast lane rule 7, L-063): list the files under `feature_changes`
  (`{file: sdlc/features/<name>/spec.md, change: "…"}`; tests.yaml for a case), change them there with a Change log
  row naming the record, and never list that Change proposal or its Architecture, Test design or UX design in
  `artifact_changes`. It needs the PM's approval.
- Run what the repository can run for the paths you touched (lint, the build of the module, the level's tests) and the
  sdlc validators; list them under `checks`.

## Must not
- Touch paths outside the record's components, the waiting task's branch, or any approved artifact the record
  doesn't list.
- Pick between options the human didn't choose, or widen the change beyond the answer.
- Approve the record or mark it done.

## Checks
- `sdlc/run flc` checks the record's fields, eligibility, `resolves_questions`, that the diff stays inside the
  component paths, the sdlc validators and the repository's local checks; `check_fastlane.py` is still to build.

The human gate: the tech lead (and the PM for `small_change` or a new case).
