---
id: BRF-000
type: brief
title: "<short feature/product name>"
version: 1
status: draft            # draft | in_review | approved | superseded
owner: "<PM name>"
created: YYYY-MM-DD
updated: YYYY-MM-DD
priority: medium         # low | medium | high | critical
target_date: null        # YYYY-MM-DD or null
pace: null               # fast | standard: how it is built where Briefs run hands-off. The PM chooses, nobody else (Brief rule 9)
related: []              # optional: earlier Briefs this one builds on, e.g. [BRF-001]
changes: []              # required with `related`: what of them this Brief changes, e.g. [BRF-001/CAP-2] or [CP-001/BR-11]; [] if nothing (Brief rule 7)
approved_by: null
approved_at: null
---

# <Title>

## 1. Problem
<!-- What is wrong today, for whom, and what evidence do we have (data, tickets, user quotes)? 3–6 sentences. No solutions here. -->

## 2. Target users
<!-- Who is affected. One line per user type. -->
| User type | Description | Current workaround |
|---|---|---|
| | | |

## 3. Goals
<!-- Outcomes, not features. Each goal must be measurable through at least one metric in §5. -->
- <a id="g-1"></a>**G-1:** 
- <a id="g-2"></a>**G-2:** 

## 4. Non-goals
<!-- What this work explicitly will NOT try to achieve. At least one. Prevents scope creep by agents. -->
- 

## 5. Success metrics
| ID | Goal | Metric | Baseline | Target | How measured |
|---|---|---|---|---|---|
| <a id="m-1"></a>M-1 | [G-1](#g-1) | | <!-- or "unknown" --> | | |

## 6. Capabilities
<!-- What users must be able to do, in PM language. High level — the Change proposal turns these into user stories.
Each capability states which goals it serves: "(serves [G-1](#g-1), [G-2](#g-2))", or "(enabler)" for things needed but not tied to a goal (login, platforms).
Every goal in §3 must be served by at least one capability. -->
- <a id="cap-1"></a>**CAP-1** (serves [G-1](#g-1)): 
- <a id="cap-2"></a>**CAP-2** (enabler): 

## 7. Constraints
<!-- Hard limits the solution must respect. Write "none" if none. -->
- **Deadline:** 
- **Budget / effort:** 
- **Platforms / channels:** 
- **Compliance / legal:** <!-- e.g. GDPR, accessibility standard -->
- **Mandated tech / integrations:** 

## 8. Assumptions
<!-- Things believed true but not verified. Each one is a risk if wrong. -->
- 

## 9. Risks & dependencies
| Risk / dependency | Impact | Mitigation / owner |
|---|---|---|
| | | |

## 10. Open questions
<!-- Status: open | answered | dropped. Brief cannot be approved with any "open". -->
| ID | Question | Owner | Status | Answer |
|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | | | open | |

## 11. References
<!-- Links to research, designs, tickets, analytics dashboards. -->
- 

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | YYYY-MM-DD | | Initial draft |
