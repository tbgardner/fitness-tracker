---
id: CP-000
type: proposal
title: "<same name as the brief, or a sub-scope of it>"
version: 1
status: draft            # draft | in_review | approved | superseded
parents:
  - id: BRF-000
    version: 1           # must be an approved version
features: [<feature-name>]   # the feature folders (sdlc/features/<name>/) this changes; new:<name> for a feature without one
owner: "<PM name>"       # human accountable for approval
drafted_by: "<agent or person>"
created: YYYY-MM-DD
updated: YYYY-MM-DD
approved_by: null
approved_at: null
---

# <Title> — Change proposal

<!--
AGENT INSTRUCTIONS (delete when filled)
- Input: the approved Brief referenced in `parents`. Nothing else is a source of requirements.
- `features`: propose the features this changes, from the folder names in sdlc/features/ (new:<name> for a feature
  without a folder yet; product for what every feature shares). The PM confirms them at the gate; after acceptance its items go exactly there (rule 12).
- Do not invent behaviour. If the Brief does not say it, either add an Open question
  or write the AC with `source: inferred` so the PM must accept it explicitly.
- Every Brief CAP-n must appear in the Coverage table. Goals are covered transitively
  through the Brief's capability → goal links, so they are not mapped here.
- Acceptance criteria must be testable: concrete inputs, concrete observable outcomes.
- If the Brief has `related`: compare every AC, BR and NFR with the approved Change proposals of those Briefs. An item that
  replaces an earlier one carries `supersedes: CP-NNN/<item>` (inline code) on its definition line, e.g.
  `- <a id="us-1-ac-1"></a>**US-1.AC-1** `source: brief` `supersedes: CP-001/US-4.AC-10``. Only what the Brief lists
  in `changes` may be superseded; any other contradiction is an Open question for the PM (Change proposal rule 10).
-->

## 1. Summary
<!-- 2–4 sentences: what will be built and for whom. -->

## 2. Glossary
<!-- Domain terms with one fixed meaning. Agents in later steps must use these exact words (names of entities, states, roles). -->
| Term | Definition |
|---|---|
| | |

## 3. Coverage
<!-- Every capability from the Brief → the stories that deliver it. No empty cells. -->
| Brief capability | Stories |
|---|---|
| [BRF-000/CAP-1](BRF-000.md#cap-1) | [US-1](#us-1) |
| [BRF-000/CAP-2](BRF-000.md#cap-2) | [US-1](#us-1) |

## 4. User stories

### <a id="us-1"></a>US-1: <short title>
- **Covers:** [BRF-000/CAP-1](BRF-000.md#cap-1)
- **Priority:** must <!-- must | should | could -->
- **Story:** As a <user type from Brief §2>, I want <capability>, so that <benefit>.

**Acceptance criteria**

- <a id="us-1-ac-1"></a>**US-1.AC-1** `source: brief`
  - **Given** <precondition / state>
  - **When** <action / event>
  - **Then** <observable outcome>
- <a id="us-1-ac-2"></a>**US-1.AC-2** `source: inferred`
  - **Given** 
  - **When** 
  - **Then** 

**Edge cases & errors**
<!-- Empty input, permissions, limits, concurrency, network failure… each must map to an AC above or be listed as out of scope. -->
- 

<!-- Copy the US block for each story. -->

## 5. Business rules
<!-- Rules that apply across stories (calculations, limits, state transitions). Reference them from ACs. -->
| ID | Rule | Applies to |
|---|---|---|
| <a id="br-1"></a>BR-1 | | [US-1](#us-1) |

## 6. Non-functional requirements
| ID | Category | Requirement | Threshold | Verification |
|---|---|---|---|---|
| <a id="nfr-1"></a>NFR-1 | performance | | <!-- e.g. p95 < 300 ms at 50 rps --> | <!-- load test / audit / review --> |
<!-- Categories: performance, availability, security, privacy, accessibility, compatibility, observability, localisation -->

## 7. Out of scope
<!-- Explicit exclusions, including Brief non-goals and edge cases deliberately not handled. -->
- 

## 8. Open questions
<!-- Status: open | answered | dropped. Change proposal cannot be approved with any "open". When answered, update the affected ACs with `source: answer:Q-n`. -->
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | | | [US-1](#us-1) | open | |

## 9. Approval checklist
<!-- Filled by the human at the gate. -->
- [ ] Coverage table complete and correct
- [ ] All `source: inferred` ACs reviewed and accepted: <!-- list IDs -->
- [ ] Every business rule is exercised by at least one acceptance criterion (a rule no criterion tests is never proven)
- [ ] Out of scope agreed
- [ ] `features` names the right features (the feature folders this changes once it is accepted)
- [ ] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | YYYY-MM-DD | | Initial draft from BRF-000 v1 |
