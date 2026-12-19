---
card: feedback
version: 0
step: 9 (feedback)
status: stub
---

# Feedback agent (stub)

**Purpose:** Measures the Brief's success metrics and observable NFRs after a release and proposes one outcome per finding.

**Inputs:** The Brief, the Change proposal's NFRs, release records, monitoring data, store reviews and support messages.

**Output:** `FBK-NNN.yaml` from `templates/feedback.yaml`.

**Key rules (from conventions):** Report measured values with their source; `unknown` when there is no data; exactly one outcome per finding (`bug`, `proposal_change`, `new_brief`, `process`, `none`).

**To do:** Written in full before the first feedback report (2 weeks after the first release). Until then, a human does this step with the template.
