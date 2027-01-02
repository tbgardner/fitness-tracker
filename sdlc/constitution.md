---
id: CON
type: constitution
product: "fitness-tracker"
version: 5
status: in_review          # draft | in_review | approved | superseded
owner: "Tiberiu (tech lead)"
created: 2026-12-13
updated: 2027-01-02
cadence: flow            # flow | pi — how work is scheduled (§7 P-16, conventions: PI)
planning_wip: 2          # flow only: Briefs between intake and an approved Plan at once (Q-1: kept at 2)
approved_by: null
approved_at: null
---

# fitness-tracker — Constitution

> Version 1, extracted by the AI (constitution agent) from the code base and from BRF-001, CP-001 v5 and ARCH-001, as conventions Constitution rule 4 asks for an existing product. Every rule states what is true today and cites where it shows; proposals for change are open questions (§9), not rules. Feature-specific decisions stay in ARCH-001.

## 1. Product context
- **P-1:** A multi-user strength-training tracker: lifters log workouts set by set, see their previous performance while logging, a calendar coloured by muscle group and a PR per exercise, from Android, iOS and the web (BRF-001 §1, §6). Sign-up is open, so the users are third parties whose personal data the product holds (BRF-001 §7). It is online-only (ARCH-001 §2). Workout data is always stored as structured data that a future AI service can read, never as free text only (BRF-001 §7 "Future-proofing"). It must never become a product that shares or sells users' data, or that keeps it outside the EU (P-8).

## 2. Platforms and adapters
| Concern | Choice |
|---|---|
| Git platform | GitHub, public repository on the free plan (ARCH-001/D-12; `infra/lib/config.ts`) |
| Pipeline | GitHub Actions (`.github/workflows/`: pr-pipeline, deploy, release, release-matrix, nightly-ios-e2e, dev-pool-pins) |
| Tracker | GitHub Issues, in this repository ([Q-2](#q-2)); no tracker sync is built yet, so issues are opened and linked by hand |
| Agent runtime(s) | Claude Code (`sdlc/run.yaml` → `adapters/claude-code/run_agent.py`); models per role in `sdlc/run.yaml` |
| Cloud / hosting | AWS, region eu-central-1 (`infra/lib/config.ts`); mobile apps through Google Play and the Apple App Store (ARCH-001/D-10) |

## 3. Technology stack
- **P-2:** Kotlin end to end: Kotlin Multiplatform for the shared module, Compose Multiplatform for the Android, iOS and web (Wasm) clients, Kotlin/JVM 21 for the backend on AWS Lambda; infrastructure in AWS CDK with TypeScript (BRF-001 §7; ARCH-001 §3, D-2, D-3, D-9; `settings.gradle.kts`). Every library and plugin version is pinned in one catalog, `gradle/libs.versions.toml`, and AWS infrastructure is defined only in CDK (ARCH-001/D-9).
- **P-3:** A new dependency enters through the task that needs it: it is added to `gradle/libs.versions.toml` (or `infra/package.json`) with a comment naming the Plan task or fast-lane change and the Architecture section that calls for it, as every entry added under PLAN-001 has, and its review checks it. No library is banned today. Once a month, one fast-lane maintenance change (`type: maintenance`) updates the pinned versions in `gradle/libs.versions.toml` and `infra/package.json` to their latest stable releases; it is done when the pull-request pipeline is green, and the tech lead reviews it. A version that breaks the build stays pinned, with a comment saying why ([Q-4](#q-4)).

## 4. Architecture principles
- **P-4:** Every business rule is implemented once, in the shared module, and used by every client and by the backend; clients validate for quick feedback, the backend validates again and decides (ARCH-001/D-1).
- **P-5:** Every API is contract-first: the OpenAPI document is written and approved in the Architecture before any code, and contract tests check every request and response against it (ARCH-001 §6, `ARCH-001.openapi.yaml`; TST-001 strategy "contract").
- **P-17:** Serverless and pay-per-use on AWS: no always-on servers or databases (BRF-001 §7; ARCH-001/D-3, D-5). Derived views are computed from current data, never stored as snapshots (ARCH-001/D-6).
- **P-18:** Every repository path belongs to one Architecture component in `sdlc/scope.yaml`, and a change stays inside its task's components (`check_change.py`).

## 5. Coding standards
- **P-6:** UTF-8, LF line endings, 4-space indent (2 for YAML, JSON and TypeScript), as in `.editorconfig`. Kotlin follows ktlint with the `intellij_idea` style, maximum line length 140, Composable functions exempt from the function-naming rule (`.editorconfig`); Android lint runs too. Both run in the pipeline (`./gradlew ktlintCheck :app:lintDebug`, `.github/workflows/pr-pipeline.yml`). Code that implements an artifact item names it in a comment (`// PLAN-001/TASK-11 … CP-001/BR-4`). Logs carry the request id and user id and never passwords, tokens, codes or email addresses (CP-001/NFR-8; ARCH-001 §9, public CI logs).

## 6. Baselines inherited by every Change proposal
- **P-7 Security:** Sign-in through a managed identity service; HTTPS only; every API call authorised against the owning user, with 0 cross-user data access in the automated isolation tests (CP-001/NFR-2). No secrets in the code base: deployments reach AWS through GitHub OIDC roles, and store keys live in GitHub encrypted secrets available only to the release workflow (ARCH-001 §9). Pull-request code can never deploy and never reaches dev data (ARCH-001/D-12). Verified by: the isolation tests, CDK assertion tests on roles (`infra/test/`) and a security review.
- **P-8 Privacy:** GDPR applies. All user data is stored and processed in AWS eu-central-1: 100% of resources there (CP-001/NFR-3; `infra/lib/config.ts`). A versioned privacy notice whose acceptance is recorded, and account deletion that removes the user's data (BRF-001 §7; CP-001/US-3). Verified by: infrastructure assertions and review of the privacy notice.
- **P-9 Accessibility:** The web app meets WCAG 2.1 AA; mobile touch targets are at least 48 dp; information shown by colour is also given without colour (CP-001/NFR-7). Every control has a name that screen readers and the tests can read, an icon without words included; messages are announced, larger text set on the device and reduced motion are respected, as today. Behaviour that exists only for screen readers, on top of this, is not added: for example, a message that goes away by itself doesn't stay longer for them, also where WCAG 2.1 success criterion 2.2.1 would ask for it. Verified by: an automated accessibility scan in every UI test run, plus one manual screen-reader review per store release, over the screens changed since the last one, as a step of the release record's `rollout.steps`; a Brief's Plan has no screen-reader review of its own. Since version 4, for Briefs whose Change proposal is approved after it; earlier ones, BRF-010 included, stay as approved ([Q-5](#q-5)).
- **P-10 Performance and cost:** API p95 < 500 ms at the expected load (CP-001/NFR-1); AWS running cost of the whole product ≤ $10 / month at that load, with a budget alert at 80% (CP-001/NFR-4; `infra/lib/observability/budget-stack.ts`); backend availability ≥ 99.5% monthly (CP-001/NFR-5). Every Architecture shows its cost estimate stays inside the budget. Verified by: load test, AWS Budgets and the monthly Cost Explorer review, CloudWatch monitoring.
- **P-11 Supported platforms:** Android 8.0+, iOS 16+, and the latest 2 versions of Chrome, Safari, Firefox and Edge (CP-001/NFR-6). Verified by: the device and browser test matrix (`.github/workflows/release-matrix.yml`).

## 7. Quality and delivery
- **P-12 Testing:** Test levels unit, contract, integration, ui, e2e, infra and manual, as TST-001's strategy defines them. At least 95% of test cases automated (framework default; TST-001 sets no other target). The shared module's validators and calculations keep 100% line and branch coverage (`shared/build.gradle.kts`, Kover `verify`; ARCH-001 §10). Acceptance tests at contract level and above are written before the code they judge (conventions: Test design rule 9).
- **P-13 Review:** On top of the framework's defaults (conventions: Review rule 6), every change to identity (COMP-4) and email (COMP-9) is reviewed by a human (`sdlc/scope.yaml`). In a Brief that runs hands-off (`sdlc/run.yaml` → `autonomy.mode: hands_off`), two independent review agents, who both have to approve, take the human's place in both cases, and the PM and tech lead read each such change in the Brief's digest: before the production deployment, or after it in a Brief whose PM chose `pace: fast` (conventions: Brief rule 9). In every mode, a change that deletes, replaces or stops protecting a table, user pool, bucket, key or secret, or that changes the account-wide stack, does not merge until the tech lead has approved it in `sdlc/approved-infra-changes.txt` (`.github/scripts/check-cdk-diff.py`, in the pull-request pipeline). The reviewer agent runs on a different model from the coding agent (`sdlc/run.yaml` → `models`).
- **P-14 Environments:** `dev` and `prod`, as separate CDK stacks plus an account-level budget stack (ARCH-001/D-9, §10). A merge to `main` that changes code deploys to dev, then the integration and end-to-end tests run against dev; a merge that changes only records (`sdlc/`, `adapters/`, Markdown files, `.gitignore`) deploys nothing, and one that changes only acceptance tests runs those tests against the dev deployment already there (FLC-032). Prod deploys from `main` only, after those tests passed and the tech lead approved the run in the GitHub environment `prod`. One exception to that approval (it changes ARCH-001/D-12): a Brief whose PM chose `pace: fast` goes to prod by itself (`autonomy.auto_release` in `sdlc/run.yaml`), once all its tasks are merged, none was left out, every automated test case passed on dev, and the same run has tested `main` on dev again; the digest, the demo and the sign-off follow. An emergency run despite failing tests needs a written reason (ARCH-001/D-12). Store releases are built by the release workflow from a version tag whose deploy and iOS end-to-end runs passed; promotion to store production is manual (ARCH-001/D-10).
- **P-15 Definition of done:** On top of each task's own definition of done: the pull-request pipeline is green (build of the JVM, Android and wasmJs targets; the iOS jobs run when the pipeline is started by hand (FLC-035), ktlint and Android lint, unit and contract tests, `cdk synth` and diff, the sdlc artifact validators and the acceptance gate, `.github/workflows/pr-pipeline.yml`), and the task's assigned cases pass (conventions: Plan rule 7).
- **P-16 Cadence:** `flow`. Each Brief goes through the steps when the PM approves it, with at most `planning_wip` = 2 Briefs between intake and an approved Plan at once (the framework's default). It fits one PM and one tech lead (the same person on BRF-001) with no client PI to plan around. Kept at 2 by the PM and tech lead ([Q-1](#q-1)).

## 8. Standing answers
- None yet: the framework's SA-1 … SA-7 (`sdlc/agents/_shared.md` §2a) apply unchanged.

## 9. Open questions
| ID | Question | Owner | Status | Answer |
|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | Cadence `flow` with `planning_wip: 2`: BRF-002 (own domain) and BRF-003 (visual refresh) would then fill both planning slots, and any next Brief waits until one of them has an approved Plan. Keep 2, or change it? | PM, tech lead | answered | Keep 2 (Tiberiu, PM and tech lead, 2026-12-13) |
| <a id="q-2"></a>Q-2 | Tracker: none today. Keep it that way, or use GitHub Issues (for example for acceptance issues and feedback findings)? | Tech lead | answered | GitHub Issues (Tiberiu, 2026-12-13); §2 updated |
| <a id="q-3"></a>Q-3 | The product has no visual baseline (LESSONS.md L-020). Proposed: once BRF-003's theme is approved, a new version adds a P-rule "every screen takes its colours, type and shapes from the approved theme", checked in the pipeline. Agree? | PM, tech lead | answered | Yes (Tiberiu, 2026-12-13): the rule is added in the constitution version that follows BRF-003's approved theme |
| <a id="q-4"></a>Q-4 | No library is banned and there is no update policy for pinned versions. Add one (for example a monthly dependency update as a fast-lane maintenance change), or leave it to each task? | Tech lead | answered | A monthly dependency update as one fast-lane maintenance change, reviewed by the tech lead; no ban list for now (Tiberiu, 2026-12-13); P-3 updated |
| <a id="q-5"></a>Q-5 | Loosen the accessibility baseline (P-9) for future Briefs: no more behaviour only for screen readers, and the manual screen-reader review once per store release instead of in every Brief? Names of controls, touch size, contrast, text size and reduced motion stay. | PM, tech lead | answered | Yes (Tiberiu, 2027-01-01); BRF-010 stays as approved; P-9 updated |

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-13 | AI (constitution agent) | Initial constitution, extracted from the code base, BRF-001, CP-001 v5 and ARCH-001 |
| 2 | 2026-12-14 | Claude (chat), for the tech lead | FLC-035: P-15: build of the JVM, Android and wasmJs targets; the iOS jobs run when the pipeline is started by hand. Approved by the tech lead (§7). v1 was approved on 2026-12-13 |
| 3 | 2026-12-24 | Claude (chat), for the tech lead | P-13: two review agents instead of a human for identity and email in a hands-off Brief; a pipeline check for changes that delete stored data. v2 was approved on 2026-12-14, through FLC-035 |
| 4 | 2027-01-01 | Claude (chat), for the tech lead and PM | P-9: no new behaviour only for screen readers, and one manual screen-reader review per store release instead of one per Brief; what stays is named ([Q-5](#q-5)). Approved by the tech lead and PM on 2027-01-01. v3 was approved on 2026-12-24 |
| 5 | 2027-01-02 | Claude (project thread), for the tech lead and PM | P-13 and P-14: a Brief whose PM chose the fast pace goes to production without the tech lead's approval of the run once every automated test passed, and its digest is read afterwards. Every other Brief as before. v4 was approved on 2027-01-01 |
