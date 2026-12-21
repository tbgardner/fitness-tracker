---
id: CON
type: constitution
product: "<product or repository name>"
version: 1
status: draft            # draft | in_review | approved | superseded
owner: "<tech lead or architect>"
created: YYYY-MM-DD
updated: YYYY-MM-DD
cadence: flow            # flow | pi — how work is scheduled (§7 P-16, conventions: PI)
planning_wip: 2          # flow only: Briefs between intake and an approved Plan at once
approved_by: null        # tech lead; PM too for §1, §6 and the cadence
approved_at: null
---

# <Product> — Constitution

<!--
The rules that apply to EVERY feature of this product, so they are decided once instead of in every Brief
or Architecture. One constitution per product (repository). Each rule has an ID (P-n) so artifacts can cite it.

- Briefs and Change proposals inherit §1 and §6 (their constraints and NFRs need not repeat them).
- Architectures must follow every rule. An Architecture that needs to break one records a decision with
  `exception_to: CON/P-n` and the reason; the tech lead approves the exception explicitly.
- A rule that is broken repeatedly should be changed here (new version), not excepted again.
- Architecture and Plan list the constitution version they follow in `parents`.
- For an existing product, the first version is extracted from the code base and current practice
  (stage 3 starts here).
-->

## 1. Product context
<!-- What the product is, for whom, and what it must never become. 3–6 sentences. -->
- **P-1:** 

## 2. Platforms and adapters
<!-- The concrete platforms this product uses. The framework core stays platform-agnostic; these choices live here. -->
| Concern | Choice |
|---|---|
| Git platform | <e.g. GitHub / GitLab> |
| Pipeline | <e.g. GitHub Actions / GitLab CI> |
| Tracker | <e.g. Jira / GitHub Issues> |
| Agent runtime(s) | <e.g. Claude Code / GitHub Copilot> |
| Cloud / hosting | |

## 3. Technology stack
- **P-2:** <languages, frameworks, versions policy, e.g. "Kotlin Multiplatform for all clients and backend">
- **P-3:** <allowed and banned libraries; how a new dependency is approved>

## 4. Architecture principles
- **P-4:** <e.g. "Business rules live in one shared module used by every client and the backend">
- **P-5:** <e.g. "Every API is contract-first: OpenAPI written and approved before code">

## 5. Coding standards
- **P-6:** <style, formatting and lint tools; naming; error handling; logging format>

## 6. Baselines inherited by every Change proposal
<!-- Defaults every Change proposal gets without restating them. A Change proposal may tighten them, never loosen them without an exception. -->
- **P-7 Security:** <e.g. data isolation per user, no secrets in code, dependency scanning>
- **P-8 Privacy:** <e.g. GDPR, data region, retention limits>
- **P-9 Accessibility:** <e.g. WCAG 2.1 AA>
- **P-10 Performance and cost:** <e.g. p95 limits, monthly budget, and the monthly budget for paid services in development and tests>
- **P-11 Supported platforms:** <OS and browser versions>

## 7. Quality and delivery
- **P-12 Testing:** <automation target (framework default 95%), coverage expectations, test levels in use>
- **P-13 Review:** <which changes always need human review, in addition to the framework defaults>
- **P-14 Environments:** <e.g. dev and prod; how deployments are approved>
- **P-15 Definition of done:** <applies to every task, on top of its own definition of done>
- **P-16 Cadence:** <the `cadence` in the front matter, and why. `flow`: each Brief goes through the steps when the PM
  approves it, with at most `planning_wip` Briefs in steps 1–4 at once. `pi`: work is scheduled in PI records
  (`sdlc/pi/PI-NNN.yaml`): PI length, sprint length, who attends PI planning, and the client's default for `release`
  (per_milestone | per_pi). Changed only at a PI boundary, or between Briefs in flow.>

## 8. Standing answers
<!-- Answers to questions that come back in every task, so agents apply them instead of stopping (conventions §4).
     They add to or override the framework's list in sdlc/agents/_shared.md §2a: give the framework's id (SA-n) to
     override one, a new id (P-SA-n) to add one. Each says when it applies and what the agent does. Never behaviour,
     limits or messages the Change proposal doesn't state, contract or data-model changes, money, accounts or platform settings. -->
- **P-SA-1:** <when … → the agent …>

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | YYYY-MM-DD | | Initial constitution |
