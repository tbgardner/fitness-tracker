---
id: ARCH-000
type: architecture
title: "<same name as the Change proposal>"
version: 1
status: draft            # draft | in_review | approved | superseded
parents:
  - id: CP-000
    version: 1           # must be an approved version
contracts:
  - ARCH-000.openapi.yaml # API contract; add event/schema contracts if any
data_files: []           # e.g. ARCH-000-catalogue.yaml (seed/reference data)
ui_components: []        # components that show screens, e.g. [COMP-2, COMP-3]; non-empty ⇒ §3.2 Screen texts required (Architecture rule 7a)
owner: "<tech lead>"     # human accountable for approval
drafted_by: "<agent or person>"
created: YYYY-MM-DD
updated: YYYY-MM-DD
approved_by: null
approved_at: null
---

# <Title> — Architecture

<!--
AGENT INSTRUCTIONS (delete when filled)
- Input: the approved Change proposal in `parents` (and, through it, the Brief's constraints). For an
  existing system, also the codebase context artifact.
- Do not change behaviour. If a technical limit is visible to users (a maximum, an error,
  a delay), raise an Open question: accepting it needs a new Change proposal version (conventions rule 9).
- Every Change proposal AC must be covered by an API operation (`x-sdlc-covers`) or by §12.
- Every decision lists at least one alternative and its consequences.
- Write plain IDs; run sdlc/tools/linkify.py, checklinks.py and check_architecture.py before review.
-->

## 1. Summary
<!-- 3–5 sentences: overall shape of the solution and the estimated running cost. -->

## 2. Inputs and constraints
<!-- Parent Change proposal version; Brief constraints carried forward; usage assumptions behind NFR numbers. -->
- 

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | | | |

### 3.1 Public interfaces between components
<!-- Optional: interfaces other components or the acceptance tests compile against (a client library's surface, events). -->

### 3.2 Screen texts
<!-- Required when `ui_components` is not empty (Architecture rule 7a); otherwise write "No user interface."
     The words the screens and their UI and end-to-end tests share. Go through every story with a screen in it. Per
     screen: its name, and the visible text or accessibility label of every control, field, heading and fixed line.
     Copy texts the Change proposal gives as written and mark them (Change proposal). Where text varies, give the pattern and an example.
     Messages that explain errors and rules are string resources, not listed here. -->
| Screen | Control | Text |
|---|---|---|
| | | |

## 4. Decisions
<!-- One block per decision. Decisions with impact beyond this feature are later promoted to repository-wide ADRs. -->

### <a id="d-1"></a>D-1: <decision title>
- **Decision:** 
- **Alternatives:** 
- **Consequences:** 

## 5. Data model

### 5.1 Entities
<!-- Every Change proposal glossary entity appears here. -->
| Entity | Fields | Notes |
|---|---|---|
| | | |

### 5.2 Storage design
<!-- Tables/collections, keys, indexes. -->

### 5.3 Access patterns
<!-- Every read/write the API needs, and exactly how storage serves it. -->
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | | | <operationId> |

## 6. API contract
<!-- Full contract in the file listed in `contracts`. Summary table: one row per operationId. -->
| Operation | Method and path | Main stories |
|---|---|---|
| | | [CP-000/US-1](CP-000.md#us-1) |

## 7. Business rule enforcement
<!-- One row per Change proposal BR. -->
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-000/BR-1](CP-000.md#br-1) | [COMP-1](#comp-1) | |

## 8. Non-functional requirements
<!-- One row per Change proposal NFR. -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-000/NFR-1](CP-000.md#nfr-1) | | |

## 9. Security
- 

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| | | |

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| | | |

### 11.2 Paid services in development and tests
<!-- Every paid service that tests, pipeline jobs, agent steps or scripts use before release (Architecture rule 4a).
Agents use only what is listed here, within its estimate (`agents/_shared.md` §9a). Write "None" if nothing is paid. -->
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| | <e.g. e2e tests in the deploy job> | <e.g. per monthly active user, 10,000 free> | | <e.g. fixed test accounts, monthly cap> |

## 12. Acceptance criteria covered outside the API
<!-- ACs handled by client-only logic, a managed service, or configuration. -->
| Acceptance criteria | Covered by |
|---|---|
| [CP-000/US-1.AC-1](CP-000.md#us-1-ac-1) | [COMP-1](#comp-1) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| | | |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | | | | open | |

## 15. Approval checklist
- [ ] Decisions accepted (tech lead)
- [ ] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [ ] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [ ] Every business rule and NFR has an implementation and verification (§7, §8)
- [ ] Cost estimate within the Change proposal's cost NFR
- [ ] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [ ] Data files approved by their owner (e.g. PM for product content)
- [ ] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | YYYY-MM-DD | | Initial draft from CP-000 v1 |
