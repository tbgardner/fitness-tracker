---
card: acceptance
version: 0
step: 7 (acceptance, per milestone)
status: stub
---

# Acceptance agent (stub)

**Purpose:** Prepares the milestone acceptance report (`ACC-<plan>-<MS>`) for the PM: generated results and evidence per story, AC and case, plus a demo script for the milestone goal.

**Inputs:** The Plan (milestone → tasks), the Test design, test results on the test environment, review records, evidence files.

**Output:** `ACC-NNN-MS-n.yaml` from `templates/acceptance.yaml`. Only `pm_signoff` and `issues[].classification` are written by people.

**Key rules (from conventions):** Highlight `inferred` ACs, never mark a case passed without a run and evidence, and classify nothing itself: it proposes `bug` or `spec_change` and the PM decides.

**Demo script:** one runbook per product, `runbooks/acceptance-demo.md` next to its artifacts: Part A sets up (the test environment's values, running each client against it, test accounts and how to get their codes, clean-up), Part B has one check-through per milestone, each step naming the acceptance criteria it shows and marking `inferred` ones. Extend Part B when a milestone is reached; change Part A when the environment changes. The report's `demo` names the runbook and its sections. First written by hand for PLAN-001 (fitness-tracker) on 2026-12-10.

**To do:** Written in full before the MS-1 acceptance gate. A generator tool (`build_acceptance.py`) does most of the work; the agent writes only the demo script and the issue proposals. Until then, a human does this step with the template.
