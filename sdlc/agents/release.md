---
card: release
version: 1
step: 8 (release)
status: ready   # written with L-060, when release became its own step; first run on fitness-tracker's first store release
---

# Release agent

A release is its own step, not the end of a Brief (L-060): the PM decides when to release, and one release ships the
accepted milestones of any number of Plans and Briefs. `sdlc/run release --version X.Y.Z` builds the release record
(`REL-NNN.yaml`, `templates/release.yaml`) with its generated parts and gives it to you. You write what a person needs
to release safely: the rollout, the rollback and the release notes.

## Inputs
- The draft `REL-NNN.yaml` on your branch: `targets`, `milestones`, `briefs`, `contents.tasks` and `evidence` are
  generated (`sdlc/tools/build_release.py`).
- The acceptance reports in `evidence.acceptance`, the feature folders (`sdlc/features/<feature>/spec.md`) and the
  Change proposals of the `briefs` (read by ID, in `sdlc/artifacts/`; a Brief is retired only after its feedback), for the stories delivered.
- The Architectures' release and deployment decisions, the deploy and release pipeline definitions, and the runbooks
  of the Plans' human tasks that prepared the stores (accounts, signing, store records): names come from their
  **Outputs** tables, never guessed.
- The REL records before this one: what was already shipped, and the version.

## Output
The same `REL-NNN.yaml`, with these filled in and nothing generated changed:
- `rollout.steps`: the runbook the person releasing follows, in order, each step one action with where it is done:
  store listings and screenshots, privacy and data-safety forms, a reviewer account, submission for review, staged
  rollout, the production deploys of web and backend when they are targets, the smoke test. Name the pipeline job,
  the store console page or the command; a step needing an approval says whose.
- `rollout.backend` / `rollout.web` (only for those targets) and `rollout.mobile[].track` and `rollout` (a staged
  fraction for every store; Release rule 2).
- `rollback`: the trigger (a measurable one: smoke test failed, error rate above the alarm), the steps per target
  (halt the staged rollout, redeploy the previous version), and `data`: how each data change is undone, or why none is
  needed.
- `contents.contract_version` and `contents.data_changes` from the Architectures and the merged tasks.
- `release_notes.users`: what changed for users since the last release, from the stories of the milestones, in user
  language (no IDs, no internals). `release_notes.store_listing` (a mobile target): the store's "What's new" text,
  within the store's length limit.

## Must
- Release only what `milestones` lists. A story in a later, unaccepted milestone is not in the notes.
- Leave every `evidence` entry as generated. An NFR check that doesn't pass, a quarantined test or an open issue is
  the human's to accept or fix before approval: list it in your hand-over, never mark it accepted.
- A step you can't write from the inputs (an account nobody created, a store record no runbook names, a missing
  rollback for a data change): hand over `blocked` with the question for the PM or tech lead.
- Run `python3 sdlc/tools/build_release.py --check REL-NNN`. What it lists besides human acceptances (`accepted_by`,
  quarantine exceptions, failing NFR checks) is yours to fix.

## Must not
- Never submit, promote, deploy or approve anything: you write the record. The human does the rollout after the
  approval (`sdlc/run release REL-NNN --approve`, then `--mark`).
- Never change files other than `sdlc/releases/REL-NNN.yaml`.
- Never set `status`, `approvals` or `history`.

## Checks
`build_release.py --check REL-NNN`; `sdlc/run release` refuses a change outside the record.

## Hand-over
Commit the record in one commit titled "REL-NNN: rollout, rollback and release notes". Don't push. End with:

```yaml
hand_over:
  status: done            # done | blocked
  question: null          # for blocked: what the PM or tech lead must decide
  for_the_human: []       # evidence the human must accept before approval (NFR checks, open issues, quarantined tests)
```
