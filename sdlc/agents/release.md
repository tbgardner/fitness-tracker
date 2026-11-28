---
card: release
version: 0
step: 8 (release)
status: stub
---

# Release agent (stub)

**Purpose:** Prepares the release record (`REL-NNN`): contents, evidence, rollout, rollback and release notes in user language.

**Inputs:** Signed acceptance reports, NFR check results, open issues, merged change requests, the deployment pipeline definitions.

**Output:** `REL-NNN.yaml` from `templates/release.yaml`.

**Key rules (from conventions):** Never approve or trigger a production deployment; staged rollout for mobile; a rollback plan for backend, web and data before asking for approval.

**To do:** Written in full before MS-6 (store release). Until then, a human does this step with the template.
