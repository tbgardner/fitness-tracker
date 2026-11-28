---
card: fastlane
version: 0
step: — (fast lane)
status: stub
---

# Fast-lane agent (stub)

**Purpose:** Turns a small bug, change or maintenance item into one fast-lane record (`FLC-NNN`) with its single task, when every eligibility check holds.

**Inputs:** The origin (acceptance issue, feedback finding, incident or request) and the approved artifacts it touches.

**Output:** `FLC-NNN.yaml` from `templates/fastlane.yaml`; its task then runs through the orchestrator like any Plan task.

**Key rules (from conventions):** Fill eligibility honestly and use the full path when any check fails; a bug fix needs a case that fails before the fix.

**To do:** Written in full when the first acceptance issue or bug arrives. Needs `check_fastlane.py` (to build). Until then, a human does this step with the template.
