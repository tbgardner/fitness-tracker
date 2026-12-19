---
type: feature_spec
feature: <feature-name>         # file name: sdlc/features/<feature-name>.md; a product feature, not an artifacts folder
title: "<Feature name>"
status: live                    # live | deprecated
owner: "<PM name>"
updated: YYYY-MM-DD
change_proposals: [CP-000]      # every Change proposal applied here, oldest first
---

# <Feature name> — Feature Spec

<!--
AGENT INSTRUCTIONS (delete when filled)
- The Feature Spec says how the feature behaves TODAY. It is the only artifact called a spec. A Change proposal (CP)
  describes a change; once that change is accepted, its items are consolidated here (conventions: Feature Spec).
  Rule of thumb: a CP changes a Feature Spec.
- Source of truth: the approved Change proposals in `change_proposals`. Add nothing that isn't in one of them.
- Every item keeps the ID it has in its Change proposal, written in full (`CP-001/US-1.AC-2`), so Briefs (`changes`),
  Test designs and tests keep pointing at the same thing. An item superseded by a later CP is replaced by the
  superseding item: remove the old one and add the new one with its own ID.
- Present tense, current behaviour only: no "will", no plans, no history outside §8.
-->

## 1. Purpose
<!-- One or two sentences: what the feature is for and who uses it. -->

## 2. Stories and acceptance criteria
<!-- Grouped by story, with the story's current wording. One definition line per AC, its ID in bold. -->

### <Story title> (CP-000/US-1)
As a <user type>, I want <capability>, so that <benefit>.

- **CP-000/US-1.AC-1**: Given <state>, when <action>, then <observable outcome>.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-000/BR-1** | | CP-000/US-1 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-000/NFR-1** | | | |

## 5. Out of scope
<!-- What the feature deliberately does not do today, from the Change proposals' Out of scope sections. -->
-

## 6. Interfaces
<!-- The contracts that implement it: Architecture operations and data files, e.g. `ARCH-001.openapi.yaml#/paths/~1workouts`. -->
-

## 7. Tests
<!-- The Test designs whose cases verify these items, e.g. "TST-001: TC-1.1.1–TC-1.4.2". -->
-

## 8. Change log
<!-- One line per Change proposal applied, newest last: `YYYY-MM-DD CP-000 (BRF-000): what changed.` -->
-
