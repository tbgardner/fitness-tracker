# SDLC Artifact Conventions (v1.0)

Traceability chain: Goal ← Capability ← User story ← Acceptance criterion ← Test case ← (Architecture item) ← Task ← Executable test ← Change request

Step order: Brief → Change proposal → Test design (cases) and Architecture in parallel → Test design (strategy) → Plan → Implementation → Review → Acceptance → (next Brief). **Release** is its own step, not the end of a Brief: the PM starts it when they decide to ship, and one release ships the accepted milestones of any number of Briefs (Release; L-060). Feedback follows a release.

**Change proposal vs. Feature Spec.** A **Change proposal** (`CP-NNN`) describes one change: what a Brief asks to be built or changed, as stories, acceptance criteria, rules and NFRs. It is approved once and never edited again. A **Feature Spec** (`sdlc/features/<feature>/spec.md`) describes how a feature behaves today, consolidated from the accepted Change proposals; it is the only artifact called a spec. Its **feature folder** holds the rest of the feature's current picture: its test cases, screens and architecture. *A Change proposal changes a Feature Spec.* The **Architecture** (`ARCH-NNN`) is the technical design; the **UX design** (`UXD-NNN`) is how the screens look.

## 0. Platform-agnostic core
This framework must work with any AI agent (Claude Code, GitHub Copilot, others) and any git platform (GitHub, GitLab, others).

- **Core** (this document, `sdlc/templates/`, `sdlc/tools/`): artifact formats, IDs, rules and validators. Plain Markdown, YAML, OpenAPI and Python; never calls or names a specific platform or agent.
- **Adapters** (separate, one per platform): connect the core to
  - a **git platform** — run the pipeline, post review summaries, read approvals, store review records after merge;
  - a **tracker** — sync issues from artifacts (Jira, GitHub Issues, GitLab Issues);
  - an **agent runtime** — deliver the context packet and instructions to the agent.
- **Agent instructions** live as plain Markdown in the repository; each tool gets only a thin pointer file to them (e.g. Claude Code's `CLAUDE.md`, Copilot's instructions file). Tool access goes through MCP where possible.
- **Determinism comes from artifacts and validators, not from the agent**: output from any agent is judged by the same checks.
- Build one adapter set first (GitHub + Claude Code) and add a second (GitLab + Copilot) on a real project to prove portability.

### Neutral terms
| Core term | GitHub | GitLab |
|---|---|---|
| Change request | Pull request | Merge request |
| Pipeline | GitHub Actions workflow | GitLab CI/CD pipeline |
| Approval | Pull request review "Approve" | Merge request approval |
| Protected branch | Branch protection rule | Protected branch |
| Pipeline output | Workflow artifact | Job artifact |
| Platform secret | Encrypted secret | CI/CD variable (masked, protected) |

The core uses only the left column. A product's own Architecture may pick a platform (e.g. ARCH-001 chooses GitHub); that is a product decision, not a framework rule.

Rules every artifact in the pipeline follows. Templates live in `sdlc/templates/`; real artifacts live in `sdlc/artifacts/<feature-slug>/`.

## 1. File format
- Markdown with YAML front matter. Front matter = machine-readable; body = human-readable but with fixed headings and IDs.
- Exception: the Plan (`PLAN-NNN.yaml`) and the Test design (`TST-NNN.yaml`) are pure YAML, because they are consumed mainly by tools and agents. A readable view can be generated from them.
- Fixed headings must not be renamed or reordered (validators and agents look them up by name).
- Guidance lives in `<!-- comments -->` and is removed when the artifact is filled.

## 2. IDs
| Artifact / item | Pattern | Example |
|---|---|---|
| Constitution | `CON` (one per product, `sdlc/constitution.md`) | `CON` v3 |
| Constitution rule | `P-n` (ref `CON/P-n`) | `CON/P-4` |
| Fast-lane change | `FLC-NNN` (`FLC-NNN.yaml`) | `FLC-012` |
| Brief | `BRF-NNN` | `BRF-007` |
| Change proposal | `CP-NNN` | `CP-012` |
| Feature folder (Feature Spec) | no ID: `sdlc/features/<feature>/` (`spec.md`, `tests.yaml`, `ux.md`, `architecture.md`); its items keep their source IDs | `features/logging/spec.md` → `CP-012/US-4.AC-2`; `features/logging/tests.yaml` → `TST-004/TC-4.2.1` |
| UX design | `UXD-NNN` (+ `UXD-NNN-theme.yaml`) | `UXD-002` |
| Architecture | `ARCH-NNN` (+ `ARCH-NNN.openapi.yaml`, `ARCH-NNN-<name>.yaml`) | `ARCH-003` |
| Goal (in brief) | `G-n` | `G-2` |
| Capability (in brief) | `CAP-n` | `CAP-3` |
| Success metric (in brief) | `M-n` | `M-1` |
| User story (in change proposal) | `US-n` | `US-4` |
| Acceptance criterion | `US-n.AC-m` | `US-4.AC-2` |
| Non-functional requirement | `NFR-n` | `NFR-1` |
| Business rule | `BR-n` | `BR-3` |
| Open question | `Q-n` | `Q-5` |
| Component (in architecture) | `COMP-n` | `COMP-2` |
| Decision (in architecture) | `D-n` | `D-4` |
| Access pattern (in architecture) | `AP-n` | `AP-1` |
| Test design | `TST-NNN` (`TST-NNN.yaml`) | `TST-002` |
| Test case (in test design) | `TC-<story>.<AC>.<n>` | `TC-9.3.1` (3rd AC of US-9, case 1) |
| Plan | `PLAN-NNN` (`PLAN-NNN.yaml`) | `PLAN-002` |
| Review record | `REV-<task>-r<n>` (ref `PLAN-NNN/TASK-n/r<n>`) | `REV-TASK-21-r2` |
| Acceptance report | `ACC-<plan number>-<milestone>` | `ACC-001-MS-2` |
| Release record | `REL-NNN` | `REL-001` |
| Feedback report | `FBK-NNN` | `FBK-003` |
| Milestone (in plan) | `MS-n` | `MS-1` |
| Task (in plan) | `TASK-n` | `TASK-14` |
| PI record (`cadence: pi` only) | `PI-NNN` (`sdlc/pi/PI-NNN.yaml`) | `PI-002` |
| Sprint (in PI) | `SPR-n` (ref `PI-NNN/SPR-n`) | `PI-002/SPR-3` |
| PI objective (in PI) | `OBJ-n` | `OBJ-1` |
| Dependency (in PI) | `DEP-n` | `DEP-2` |
| Risk (in PI) | `R-n` | `R-1` |

- Items are referenced across artifacts as `<ARTIFACT-ID>/<ITEM-ID>`, e.g. `BRF-007/G-2`, `CP-012/US-4.AC-2`.
- IDs are never reused or renumbered, even when an item is deleted (mark it `~~removed~~` instead).

### 2a. Anchors and links
The ID is the source of truth; links are the clickable layer on top (renders on GitHub, GitLab, VS Code).
- **Anchor** = ID lowercased, `.` replaced by `-`: `US-4.AC-2` → `us-4-ac-2`, `CAP-3` → `cap-3`.
- **Definitions** carry an explicit anchor in front of the ID:
  - list item: `- <a id="cap-3"></a>**CAP-3** (serves [G-1](#g-1)): …`
  - story heading: `### <a id="us-4"></a>US-4: Log a workout`
  - acceptance criterion: `- <a id="us-4-ac-2"></a>**US-4.AC-2** \`source: brief\``
  - table row: `| <a id="br-2"></a>BR-2 | … |`
- **References** are Markdown links:
  - same artifact: `[BR-2](#br-2)`
  - other artifact: `[BRF-001/CAP-3](BRF-001.md#cap-3)` (relative path; artifacts of one feature share a folder)
- Agents write plain IDs; a linkify script adds anchors and links, and a link checker runs as part of validation. Linkifying is a format-only change and does not create a new version.

## 3. Status lifecycle
`draft` → `in_review` → `approved` → (`superseded`)

- Only `approved` artifacts can be consumed by the next step.
- An `approved` artifact is immutable. Any change = bump `version`, set status back to `in_review`, add a Changelog entry. Downstream artifacts referencing the old version are flagged as stale.
- `approved_by` / `approved_at` are filled only by the human at the gate.

## 3a. New version vs. new artifact
| Situation | Action |
|---|---|
| Same goals; scope, details or constraints change, and the work is not yet delivered | New **version** of the same Brief |
| A new outcome that is independently deliverable and measurable | New **Brief** (`BRF-<next>`) |
| Any change requested after the Brief's work has shipped | New **Brief** |
| A Brief is too big to deliver at once | Same Brief, several **Change proposals**, each with `parents` → that Brief |

- IDs are global counters per artifact type; a Change proposal's number does not need to match its Brief's.
- A Brief that builds on or depends on earlier work lists it in the optional `related` field, e.g. `related: [BRF-001]`. `related` is informational (context for agents and reviewers); `parents` is the binding input link.

## 4. The "ask, don't guess" rule
- An agent must never invent requirements. Anything it cannot trace to an upstream artifact or a PM answer goes into **Open questions**.
- Every acceptance criterion carries a `source`: `brief` (traceable to brief text), `answer:Q-n` (PM answer to the Change proposal's own question), `answer:<ARTIFACT-ID>/Q-n` (PM answer to a question raised by a later step, e.g. `answer:ARCH-001/Q-3`), or `inferred` (agent proposal — must be explicitly accepted by the PM at the gate). Source tags are inline code and stay plain text (no links).
- An artifact cannot move to `approved` while any open question has status `open`.
- A human answers a draft artifact's questions with `sdlc/run answer <ID> --answer "Q-n: …"`: the artifact's authoring agent writes the answer into the question (status `answered`, who and when) and applies it, the checks run, and the draft is merged again. Answers to a task's or a fast-lane record's questions go through `sdlc/run task` and `sdlc/run flc`.
- **Postponed questions (L-052).** In either run mode the human may postpone a task's open question instead of answering it: `sdlc/run task TASK-n --defer Q-…` (the agent's recommended option) or `--defer "Q-…: <answer>"`. The agent goes on with that answer as provisional and lists it under "Decided by the agent (to confirm)"; the task's records add a `deferred` entry to the Brief's digest, and the milestone isn't accepted until it is confirmed or overturned (Acceptance rule 9). An overturn after the merge is a fast-lane change. A question that changes an approved artifact (`changes_artifact`) or needs another component's change (`needs_change_in`) can't be postponed: work would be built on a version nobody approved.
- **Standing answers.** Some questions come back in every product and always get the same answer. `sdlc/agents/_shared.md` §2a lists the framework's standing answers, and the constitution's §8 adds or overrides them per product. An agent in step 5–6 applies the matching standing answer instead of stopping, and lists it for the human to confirm. A standing answer never covers behaviour, a limit or a message the Change proposal doesn't state, a contract or data-model change, or money, accounts and platform settings.

## 5. Gates (this part of the pipeline)
| Step | Produced by | Gate | Approver |
|---|---|---|---|
| Constitution | Tech lead or architect (AI may extract it from an existing code base) | Human | Tech lead; PM for product context, baselines and cadence |
| PI record (`cadence: pi` only) | PM and tech lead at PI planning (AI may draft it from the Briefs and Plans) | Validator + human | PM and tech lead |
| Fast-lane change | AI from an acceptance issue, feedback finding, incident or request | Eligibility validator + human | Tech lead always; PM for small_change and new test cases |
| Brief | PM (AI may assist) | Validator + human | PM / PO |
| Change proposal | AI from approved Brief, PM answers questions | Validator + human | PM / PO |
| UX design | AI from approved Change proposal (mockups on a design canvas), PM answers questions and picks a direction | Validator + human | PM |
| Architecture | AI from approved Change proposal, tech lead answers questions | Validator + human | Tech lead; PM for data files with product content |
| Test design — cases | Test agent from approved Change proposal only (black-box) | Validator + human | PM |
| Test design — strategy | Test agent from approved Architecture | Validator + human | Tech lead |
| Plan | AI from approved Architecture and Test design | Validator + human | Tech lead |
| Review | Pipeline + review agent (+ human if the task says so) | Merge rules below | Tech lead or delegate for human reviews |
| Acceptance | Generated from results and evidence | All cases pass + human | PM per milestone |
| Release (when the PM decides; L-060) | Generated; rollout, rollback and notes written by the release agent | Evidence complete + human | Tech lead and PM |
| Feedback | Generated metrics + agent analysis | Human review | PM and tech lead |

**Autonomous run mode** (`sdlc/run.yaml → autonomy`, orchestrator card: Autonomous mode): for the Briefs it names, the gates of the Architecture, both parts of the Test design, the Plan, their revisions and fast-lane records are "Validator + AI gate": the gate-review agent (`agents/gate-reviewer.md`) approves in the human's place, `approved_by` records it as `AI gate (gate-reviewer@n, <model>)`, its record is committed under `sdlc/reviews/gates/`, and the human can overturn it afterwards from the digest (`sdlc/autonomy/BRF-NNN.yaml`). An overturn is an answer like any other: a new version or a fast-lane change. Each question an artifact's agent answered itself is a digest entry of its own when the AI gate approves the artifact, and the Brief's first task starts only once every digest entry so far is confirmed, or overturned and followed by a new version of its artifact (L-077). The Brief, the Change proposal, the UX design, acceptance, release and feedback gates stay human in every mode, and the gate-review agent hands an artifact to the human (`needs_human`) when it changes an approved Brief, Change proposal or UX design, adds cost, an account, a secret or a platform setting, or touches identity, account deletion or permissions.

**Hands-off run mode** (`mode: hands_off`, orchestrator card: Hands-off mode): the planning gates are those of the autonomous run mode. From the first agent task on, no gate waits for a human: two AI reviewers stand in for a human review (Review rule 3), a deciding agent answers open questions inside the approved documents, and a task no agent may finish is set aside while the others go on. The human confirms the setup tasks before (Plan rule 19), and approves the digest and signs off once, after the last task. Nothing in this mode lets an agent spend money that isn't approved, handle an account or a secret, touch production, delete stored data, or make a test check less than its approved case.

**Parallel Briefs** (`parallel_briefs` in `sdlc/run.yaml`, orchestrator card: Parallel Briefs): hands-off Briefs built at the same time. Each has its own branch, `epic/BRF-NNN`, and these conventions mean that branch where they say "the protected branch", until the finished Brief lands with a merge commit. The gates are those of the hands-off run mode; landing needs the human's word.

## 6. Validation rules

### Brief (`BRF`)
1. Front matter has all required fields; `type: brief`. Every ID in `related` (if present) resolves to an existing Brief.
2. At least 1 goal; every goal has at least 1 metric (`M-n.goal`) with a numeric or yes/no target.
3. At least 1 capability; at least 1 non-goal.
3a. Every capability declares `(serves G-n, …)` or `(enabler)`; every referenced goal exists.
3b. Every goal is served by at least 1 capability.
4. Every metric has: baseline (or `unknown`), target, measurement method.
5. No vague words in goals/metrics (see §7).
6. `status: approved` ⇒ no open questions with status `open`, and `approved_by` set.
7. **Changes to earlier work.** A Brief with `related` also has `changes`: the earlier capabilities (`BRF-NNN/CAP-n`) or Change proposal items (`CP-NNN/BR-n`, `CP-NNN/NFR-n`, `CP-NNN/US-n.AC-m`, as the Feature Specs list them) whose behaviour it changes, or `[]` when it only builds on them. It is the PM's statement of what may change: a later Change proposal may supersede only what it declares (Change proposal rule 10).

8. Rules 1–6 and 9 are checked by `sdlc/tools/check_brief.py`, the vague words as warnings (L-025). An approved Brief gets warnings only: fix them in its next version.
9. **Pace.** Where Briefs run hands-off (`sdlc/run.yaml → autonomy`), the PM chooses for each Brief how it is built, in `pace`, before it is approved; no agent chooses, recommends silently or assumes it. `fast`: few, large tasks (Plan rule 6), one round of tests on dev at the end, a second try for a task set aside, and, where `autonomy.auto_release` is set, production without a human once every test passed, with the digest, the demo and the sign-off afterwards. `standard`: smaller tasks, tests on dev after each milestone, and the PM reads the digest, tries the demo and approves production first. Both run the same tests and reviews before every merge. The choice is no part of what the Brief asks for: `sdlc/run pace` changes it in an approved Brief without a new version (L-104). Without it `sdlc/run approve`, `auto` and `parallel start` stop; a Brief whose tasks had started before this rule counts as `standard`.

### Change proposal (`CP`)
1. Front matter has all required fields; `type: proposal`; `parents` points to an **approved** Brief at the stated version.
2. Coverage: every Brief `CAP-n` is covered by ≥1 user story (Coverage table complete, no empty cells). Goals are covered transitively via the Brief's capability → goal links.
3. Every user story has ≥1 acceptance criterion; every AC uses Given / When / Then.
4. Every AC has a `source`; ACs with `source: inferred` are listed in the Approval checklist.
5. Every NFR has a measurable threshold and a verification method.
6. All IDs unique; all cross-references resolve (every `[…](…#anchor)` link points to an existing anchor).
7. No vague words in ACs/NFRs (see §7).
8. `status: approved` ⇒ no open questions with status `open`, and `approved_by` set.
9. Parent consistency: no answered question or AC may contradict the parent Brief version. If a PM answer changes Brief scope, the Brief gets a new version first and `parents.version` is updated before the Change proposal can be approved.
10. **Superseding earlier items.** An AC, BR or NFR that replaces one of an earlier approved Change proposal carries `supersedes: CP-NNN/<item>` as inline code on its definition line. The earlier Change proposal is never edited; once the later Change proposal is approved, the later item is the source of truth and the earlier one is **superseded**. Every target must be declared in the Brief's `changes` (itself, or a capability its story covers), belong to a Change proposal of a Brief in `related`, and be superseded only once; every `changes` entry must be superseded by an item of the Brief's Change proposals. A retired Change proposal's items, story capabilities and status are read from the register (Retire rule 5). The proposal agent compares every new item with the Feature Specs of the features it touches and with the related Change proposals, so an unmarked change is a question at the Change proposal gate, not a failing test after merge. Checked by `sdlc/tools/check_supersedes.py`.

11. Rules 1–8 and 12 are checked by `sdlc/tools/check_proposal.py`, coverage against the parent Brief included, and the vague words as warnings (L-025); rule 10 by `check_supersedes.py`. Both run in `sdlc-validate.sh` for every Change proposal, so `sdlc/run approve` refuses a Change proposal that fails them. An approved Change proposal gets warnings only: fix them in its next version.
12. **Features.** `features` names the product features whose feature folders the Change proposal changes: existing folder names from `sdlc/features/`, or `new:<name>` (lowercase, hyphens) for a feature without a folder yet; `product` is the folder for what every feature shares. The proposal agent proposes it from the existing Feature Specs; the PM confirms it at the gate (approval checklist). It decides, once and early, where the Change proposal's items go when it is consolidated (Feature Spec rule 2), so two runs never file the same behaviour under different features. **A Change proposal approved before this rule** (framework 0.3.0) has no `features`: the PM adds it in place, in one change request that changes nothing else in the Change proposal but the `features` line, a ticked approval checklist line for it and a changelog row naming the change request. Its `version`, `status` and approval stay, so the artifacts that pin it (Architecture, Test design, UX design, Plan) keep their versions: `features` decides only where the items go, not what they say (L-053).

### Architecture (`ARCH`)
1. Front matter has all required fields; `type: architecture`; `parents` points to an **approved** Change proposal at the stated version; every file in `contracts` and `data_files` exists.
2. The API contract is valid OpenAPI 3.1. Every operation has an `operationId` and a non-empty `x-sdlc-covers` list of `CP-NNN/US-n.AC-m`, and appears in §6.
3. Coverage: every Change proposal AC is covered by at least one operation's `x-sdlc-covers` or by §12; no reference to an AC that doesn't exist.
4. Every Change proposal BR has a row in §7 and every Change proposal NFR a row in §8 with a verification method.
4a. **Paid services in development and tests.** §11.2 lists every paid service that tests, pipeline jobs, agent steps or scripts use before release: what uses it, the billed unit and free allowance, the estimate per run and per month, and the guard that keeps it there (fixed test accounts, a cap, a stand-in). "None" when nothing is paid. The PM approves the spend with the Architecture. Agents use a paid service only as §11.2 lists it; anything else is a blocking question with the estimated cost (`agents/_shared.md` §9a). Why: tests against a service billed per active user spent money every run, and nobody had seen or approved the cost (L-057).
5. Every decision lists at least one alternative and its consequences.
6. No behaviour change: a user-visible technical limit is an Open question until the Change proposal has a new version that includes it (rule 9 of the Change proposal).
7. Data files have their own `status` and `approved_by`; the Architecture can't be approved before its data files are.
7a. **Screen texts.** An Architecture with a user interface names its UI components in the front matter (`ui_components`) and lists in §3.2 the words its screens and its UI and end-to-end tests share: per screen, its name and the visible text or accessibility label of every control, field, heading and fixed line a user sees, with a pattern and an example where the text varies (`"Add set to <exercise name>"`). Texts the Change proposal gives are copied as written; messages stay string resources. Tests are written before the screens (Test design rule 9), so a missing word becomes a guess in a test and a question in a task: §3.2 is complete before approval.
7b. **With a UX design.** When the Change proposal has a UX design, §3.2's screens are the UX design's §3 screens, by the same names; the UX design decides how they look, §3.2 the words on them.
8. `status: approved` ⇒ no open questions with status `open`, and `approved_by` set.
9. Checked by `sdlc/tools/check_architecture.py` plus `checklinks.py`.

### UX design (`UXD`) — template `templates/ux.md`, theme `templates/ux-theme.yaml`
1. **When.** A Change proposal whose stories change what users see on screens has a UX design, drafted with the Architecture (step 3d) and approved by the PM. A product's first UX design shows the PM 2–3 directions on a design canvas and records the one chosen (§2); later ones keep its theme unless the Brief asks for a change. Why: agents build exactly what the artifacts ask for, and without this step nobody asks how the product should look (L-020).
2. Front matter has all required fields; `type: ux`; `parents` points to the **approved** Change proposal at the stated version; `theme` names the theme file next to it; `mockups` has at least one entry with a label and a link the PM can open and comment on.
3. §3 Screens: one row per screen, with the Change proposal stories it serves (each an existing story) and a mockup that `mockups` names; every screen's empty, loading and error states are in §5.
4. **No behaviour change.** The UX design decides how screens look and are laid out, never what the product does: an element the Change proposal doesn't ask for (a statistic, a control, a screen) is an open question for the PM, and accepting it is a new Change proposal version. The words on screens are the Change proposal's and the Architecture's §3.2 (Architecture rule 7a).
5. **Theme.** Every colour, type size, spacing and corner value the screens use comes from the theme file; screen code writes none of its own. Every theme meets the constitution's accessibility baseline: text 4.5:1, controls, focus and meaningful graphics 3:1 (WCAG 2.1), computed by the checker.
6. `status: approved` ⇒ no open questions with status `open`, `approved_by` set, and the theme file approved.
7. Checked by `sdlc/tools/check_ux.py` (run by `sdlc-validate.sh` for every UX design) and `checklinks.py`; approved with `sdlc/run approve UXD-NNN`. `readiness.py` lists a missing or unapproved UX design for a Change proposal of a product with screens.

### Test design (`TST`)
1. Required fields present; `type: test`; `parents` point to an **approved** Change proposal and Architecture at the stated versions.
2. Every Change proposal AC is verified by at least one test case; every `verifies` entry is an existing AC (or NFR).
3. A case's ID matches its first `verifies` entry (`TC-9.3.1` verifies `US-9.AC-3`); IDs unique.
4. Every case has `kind` (positive | negative | boundary) and a `level` defined in `strategy.levels`.
5. Every Change proposal NFR has an entry in `strategy.nfr_approach`.
6. Cases contain concrete data and no expected result the Change proposal doesn't state; gaps are open questions (Change proposal rule 9 applies to their answers).
7. `status: approved` ⇒ both `approvals.cases` (PM) and `approvals.strategy` (tech lead) recorded; no open questions.
7a. A case whose AC is superseded (Change proposal rule 10) is **retired**: it stays in its Test design, is never required again, and its executable test is removed (or rewritten under the new case) by a test task of the later Plan (Plan rule 15). The later Test design writes new cases for the superseding items.
8. Executable acceptance tests are named after their case (`TC-9.3.1 …`). Tests at contract level and above are written by a test agent and may not be changed by implementing agents; a needed change becomes an open question on the Test design.
9. **Test-first:** acceptance tests (contract level and above) are written **before** the implementation they judge, by test tasks in the Plan; implementing tasks depend on them and are done when they pass. UI and end-to-end tests find elements by the visible text and accessibility labels the Change proposal defines and the Architecture lists in §3.2 (Architecture rule 7a), so they can be written before the screens exist. Unit-level cases are written by the implementing agent in the same task.

#### Automation rules
10. **Manual only by exception.** A case with `level: manual` must have a `manual_reason` from this list: `human_judgement` (e.g. screen-reader usability, visual quality), `physical_device_or_service` (real hardware or a third-party service that can't be automated), `legal_requirement` (a human must perform it).
11. **Automation target.** At least 95% of cases are automated (any level except `manual`). A project may set its own value in `strategy.automation_target`. A Test design below its target can only be approved with a written exception from the tech lead in `strategy.automation_exception`.
12. **Evidence, not re-testing.** UI and end-to-end runs save screenshots or short recordings per case, attached to the acceptance report. PM acceptance means reviewing that evidence and trying the milestone demo — not repeating the tests by hand.
13. **No silent decay.** A flaky test may be quarantined for at most 5 working days, with an open issue. While quarantined its case counts as **not passing** for story, milestone and release acceptance.
14. **Paid test levels.** A level that runs against a paid service names it in `strategy.paid_services`, as the Architecture's §11.2 lists it, with the units one run uses. A level against a service §11.2 doesn't list can't be approved. Prefer the level and test data that cost nothing: a local stand-in, the free allowance, fixed accounts reused each run (Architecture rule 4a).

### Plan (`PLAN`)
1. Required fields present; `type: plan`; `parents` point to an **approved** Architecture and an **approved** Test design at the stated versions.
2. Coverage — every item below is referenced by at least one task:
   - every Change proposal AC (`covers`)
   - every API operation and access pattern in the Architecture (`implements`)
   - every Change proposal business rule (`implements.rules`) and NFR (`verifies_nfr`)
   - every Architecture component (`components`)
2a. Every test case is assigned to exactly one implementing task (`tests`) — the task that completes its AC at that level — and, unless unit-level, to the test task that writes it (`writes_tests`). Every case listed exists.
3. No orphans: every task has at least one entry in `covers`, `implements`, `verifies_nfr`, `tests`, `writes_tests` or `harness_for`.
4. Every reference resolves (ACs, operations, APs, rules, decisions, NFRs, components, milestones, tasks).
5. `depends_on` forms no cycle; every task's milestone is the same or later than its dependencies' milestones.
6. `size` is S or M, in a Plan of a hands-off Brief with `pace: fast` also L (several slices of one milestone in one change request, which no human reviews; L-104); `executor` is agent or human.
7. Every AC in a task's `covers` has at least one test case assigned to that task or to a task that depends on it (directly or indirectly); the definition of done requires the task's assigned cases to pass.
7a. Every implementing task with assigned cases above unit level depends on the test task that writes them.
8. Every `context` entry points to an existing artifact section, contract path or Change proposal item.
9. Task progress is never recorded in the plan; changes to scope, order or task contents = new plan version. Neither are sprints or dates: in `cadence: pi` the schedule lives in the PI record (PI rule 2).
10. `status: approved` ⇒ no open questions with status `open`, and `approved_by` set. A gap in the Architecture found while planning is an open question; its answer goes into a new Architecture version first (same as rule 9 of the Change proposal).
11. The readable view `PLAN-NNN.view.md` is generated by `sdlc/tools/render_plan.py` and never edited.
12. Checked by `sdlc/tools/check_plan.py`; the Test design by `sdlc/tools/check_test.py`. Both exit with an error code so pipelines can block on them.
13. Tasks are numbered in the order they can run: TASK-1 first, no task depends on a task with a higher number, parallel tasks numbered consecutively (by wave, then milestone). A new version that renumbers tasks appends `{plan_version, map: {old: new}}` to the plan's `renumbered` list; history keeps its old numbers (merged change-request titles, `sdlc/reviews/<PLAN>/<TASK>/`, usage subjects), and the tools map them through these lists.
14. **Harness first.** For every test level above unit that the Test design's cases use, one task has `harness_for: [<level>]`. It builds that level's driver and support code and proves it with one smoke test that runs the way the level's cases will run (against the walking skeleton, the app's first screen or the deployed service), so a broken harness is found once, before any test is written on it. Every test task that writes cases at that level depends on it, directly or indirectly. For a level whose cases run only against a deployed environment, the harness task also commits a **local stand-in** (a server that serves the app's local build and fakes the services it calls) so that test and implementing tasks can run those cases before review. A plan with no `harness_for` at all, from before this rule, gets a warning.
15. **Retire superseded tests.** Every case retired by the Plan's Change proposal (its AC superseded, Change proposal rule 10) is in the `retires_tests` of exactly one test task of this Plan, written with its Test design (`TST-001/TC-4.10.1`: case ids are unique per Test design only), which removes its executable test or rewrites it under the new case; `retires_tests` holds only such cases. Put the retiring task before the implementing task of the superseding item.
16. **Human tasks have a runbook.** Every task with `executor: human` has `runbooks/<TASK-n>.md` next to the Plan, written with the Plan: its steps, and an **Outputs** table naming everything it produces with the exact name and place another task will use (accounts and app records, environments, secret names, file paths, ids). Its definition of done refers to those Outputs. An agent task that uses them lists the runbook in `context` (`runbooks/TASK-n.md`), so its agent reads the names instead of guessing them. `sdlc/run start` shows the runbook; `check_plan.py` warns when one is missing.
17. **The UX design reaches the screen tasks.** A Plan whose Change proposal has a UX design lists it in `parents` at its approved version, and every agent task that builds a UI component (`ui_components`) has a `context` entry citing it (a section, e.g. `UXD-002 §3`, or its theme file). A Plan whose Architecture has screens and no UX design gets a warning (`check_plan.py`).
18. **No launch in a Plan** (L-060). A Plan ends when its work is accepted, not when it is released: no milestone is a store release or a launch, and no task submits to a store, promotes a build to production, fills store listings or launches. That is the release step (Release), started by the PM when they decide to ship, possibly after several Briefs. A Plan may build what releasing needs (a release pipeline, signing, store records) only where its Architecture decides it, as tasks that cover it like any other. `check_plan.py` warns on a release task that looks like a launch.
19. **Hands-off Plans keep people out of the middle.** In a Plan of a Brief that runs hands-off (`sdlc/run.yaml → autonomy`, orchestrator card: Hands-off mode), every human task says `when`. `setup`: done before any agent starts, so it depends on no agent task and the names of what it creates come from the Architecture; its `verify` lists read-only commands that fail while one of its outputs is missing. `final`: done after the last agent task, in the last milestone, for what needs prod, a real mailbox, a store console or human eyes; no agent task depends on it. No agent task deploys to prod, checks prod or releases. No agent task has a human review, set or by default (Review rule 6): it says `review: two_ai` where a human would review, and `review: ai` where only the first-task rule asks for one. Both kinds have their runbook (rule 16) with the Plan. `check_plan.py` refuses a hands-off Plan that breaks this.

### Task execution (after the Plan is approved)
- An orchestrator picks tasks whose dependencies are merged, assembles the context packet (task + referenced Change proposal items + Architecture sections + contract slices + conventions) and hands it to an implementing agent.
- **Human tasks** (`executor: human`) are done when the person who did them confirms each item of the definition of done with `sdlc/run confirm TASK-n`, listing their findings (each fixed, or logged as a fast-lane change or issue). It merges a confirm record, `sdlc/reviews/<plan>/<task>/human.yaml`, in a change request titled like any task's, so the task counts as merged and its dependents can start.
- **Pipeline and release changes are proven in the pipeline.** A task that changes how the product is built, tested, released or deployed (workflows, pipeline scripts, fastlane, signing, release configuration) adds or extends a pull-request check that runs the changed part on the runners it will run on, without secrets: a linter (`actionlint`), loading the lanes (`fastlane lanes`), installing the dependencies at their locked versions, building the release artifact unsigned or with a throwaway key, a dry run (`validate_only`, `cdk synth`). The versions the runner provides (language runtimes, tools) are pinned in the change: a setup action pinned to a commit, a lockfile. What only a real run with secrets can prove is a definition-of-done item marked *after merge*.
- One task = one branch = one change request. Its title starts with the task reference, e.g. `PLAN-001/TASK-7: Implement listPersonalRecords`.
- A task changes only the paths of its `components` in `sdlc/scope.yaml`, `shared_paths`, and the paths in its optional `may_change` list (owned paths outside its components, never protected or acceptance-test paths), checked by `sdlc/tools/check_change.py`.
- **Nothing to change.** When what an implementing task asks for is already built and only runs the agent can't make (end-to-end cases against dev, a device) can prove it, the agent commits nothing and hands over `no_change`. The task closes with `sdlc/run close` once its cases pass in pipeline runs of the protected branch, after the human approves: a change request titled `PLAN-NNN/TASK-n: <title> (no code change)` merges the close record (`sdlc/reviews/<plan>/<task>/no-change.yaml`) and the usage entries, so the task counts as merged and its cases are required from then on. A case that fails there goes back to the agent with the failure.
- **Harness fixes.** An implementing task may fix a defect in the acceptance-test support code (the `acceptance_support` paths in `sdlc/scope.yaml`) when the defect keeps the task's own cases from running or from proving what they state: a click that never reaches the app, a helper that returns before the action finishes, state that leaks between tests. It never changes a test itself, a case's data or what it asserts: that stays an open question on the Test design. The change request lists each fix under *Harness fixes*, with the cases it unblocks, and its review is human (in the hands-off run mode: two AI reviewers). `check_change.py` checks the paths; `sdlc/run merge` asks for the human approval.
- Executable tests carry their test-case ID in their name, e.g. `TC-9.2.1 PR is the set with the highest weight × reps`, so results map back to test cases and through them to ACs. Where the language doesn't allow dots in names (e.g. Kotlin/JVM method names), the name may start with the underscore form instead, case-insensitive: `tc_9_2_1_prIsHighestWeightTimesReps` counts as `TC-9.2.1`.
- **Case IDs across Test designs (L-041).** A case ID is unique within its Test design only: TC-1.2.1 of TST-002 is not TC-1.2.1 of TST-001. A test of a case whose ID an earlier Test design also has starts its name with its Test design: `TST-002 TC-1.2.1 the login screen is dark` (or `tst_002_tc_1_2_1_…` where names can't hold dots). A bare ID means the earliest Test design that has it, so tests written before a second Test design existed keep their names. Each Plan's gate counts only the tests of its own Test design (`check_cases.py`, and the project's own results filter, such as the fitness tracker's `.github/scripts/scope-results.py`); `check_change.py` requires the prefixed name for such a case.

### Review (`REV`) — template `templates/review.yaml`
1. One record per change request per round; a round reviews exactly one commit. New commits start a new round; a human review of the same commit belongs to the same round.
2. The review agent is never the agent that wrote the code. It gives a verdict with evidence for every AC in the task's `covers`, every case in its `tests`, and every decision and rule the task implements.
3. Merge only when: all `checks` pass; the latest round's `ai_review.outcome` is `approved`; no blocking or major finding is open; every covered AC is `met` and every assigned case `proven`; and, when the task's `review` is `human`, the human decision is `approved` on that same commit. The orchestrator doesn't take the recorded outcome on trust: it applies this rule to the record and keeps the stricter outcome, and a record it can't check (YAML that doesn't parse, a covered AC or assigned case without a verdict) never leads to a merge without a human. In the hands-off run mode, a second review agent's `approved` record on the same commit takes the place of the human decision, and both are kept with the round (`r<n>-first.yaml`, `r<n>.yaml`); an existing acceptance test edited by the change asks for it too.
4. After 3 rounds without approval the outcome is `escalated` and a human takes over: they merge as is (with their approval, a follow-up in a fast-lane change) or grant one more round with a message to the author, a diagnosis or a direction (`sdlc/run task TASK-n --message <file>`). A round after that which isn't approved escalates again. In the hands-off run mode the task starts over once with fresh agents instead, and is then set aside for the human.
5. Storage: while open, rounds are pipeline outputs plus a summary comment on the change request — never committed to its branch (that would create a new commit and void approvals). After merge, an adapter commits closed rounds to the protected branch under `sdlc/reviews/<PLAN>/<TASK>/r<n>.yaml`. Rounds of change requests closed without merging are not kept.
6. Each Plan task has `review: ai | two_ai | human`: one AI reviewer, two AI reviewers and no human, or an AI reviewer and a human. If absent: `human` for tasks of type infra or release, tasks touching identity, account deletion or permissions, and the first implementing task of each milestone (not in the autonomous run mode); `ai` otherwise. `two_ai` belongs to the hands-off run mode, where it takes the place of `human` (Plan rule 19); in any other mode such a task waits for a human.

### Acceptance (`ACC`) — template `templates/acceptance.yaml`
1. One report per milestone, generated after every deployment to the test environment; frozen when the PM signs off.
2. A story is accepted when all its cases pass on the test environment (quarantined = not passing). A milestone is accepted when all its stories are accepted, its NFR checks pass, and the PM signs off.
3. ACs with `source: inferred` are highlighted for the PM: the demo is the first time they are seen working.
4. Every failed case or PM objection is an issue classified as `bug` (code doesn't match the AC → fast-lane fix), `proposal_change` (the AC itself was wrong → new Change proposal version, flowing down through Test design, Architecture and Plan) or `new_brief` (new work the Change proposal never asked for, such as "the app looks too basic" → a candidate Brief with `related` set, as in Feedback rule 3; L-020).
5. **Built by a command.** `sdlc/run accept MS-n` builds `sdlc/releases/ACC-<plan>-MS-n.yaml` (`tools/build_acceptance.py`) from the Plan, the Test design, the review records and the test results and evidence of finished pipeline runs on the protected branch: by default the newest run of each workflow in `run.yaml` → `acceptance.workflows`, or the runs given with `--evidence`. A pull-request run doesn't count. A case stays in the report until the Change proposal that supersedes its AC is consolidated: approval alone retires nothing here (L-102). A case passes only when it ran and every test named after it passed; a case with no result is `not_run`, never passed. A manual case passes on the human confirm record of its task. A task merged before review records were kept is named as such, not as missing.
6. The tool proposes an issue (`source: generated`, with `proposed: bug` for a failing case) for every case, AC or task that keeps a story from being accepted; the PM classifies. Issues the PM writes have no `source`. A regenerated report keeps `pm_signoff`, `demo.clients` and every issue's classification and follow-up.
7. **Sign-off.** `sdlc/run accept MS-n --signoff --clients … [--decision rejected]` refuses `accepted` while a story isn't accepted, an NFR check doesn't pass, a task isn't merged, one of the PM's issues isn't classified or a digest entry waits for confirmation (rule 9); it asks the PM to confirm they tried the demo, writes `pm_signoff` and merges the report in an "Accept PLAN-NNN/MS-n (ACC-…)" change request. An **accepted** report is frozen: the command refuses to rebuild it. A **rejected** sign-off ends a round, not the milestone (L-027): it is kept in `rounds` (decision, approver, notes, runs, stories accepted), the next `sdlc/run accept MS-n` starts the next round, and each round's sign-off merges on its own branch (`accept/ACC-…-MS-n-r<round>`). A release needs the milestone accepted, not a rejected round.
8. **UX review.** When the Plan has a UX design, the report lists its mockups and screens (`ux_review`), and signing off as accepted asks the PM to confirm the screens match it; a screen that doesn't is an issue.
9. **Decisions no human made yet (L-052).** The report lists, under `autonomy`, the Brief's digest entries (`sdlc/autonomy/BRF-NNN.yaml`) still `to_confirm`, read from the protected branch: every entry except those of a task in a later milestone. They are what agents decided and AI gates approved in the autonomous run mode, and the questions the human postponed with `--defer` in either mode. A milestone is accepted only once each is confirmed or overturned (`sdlc/run digest BRF-NNN`); a rejected sign-off doesn't wait for them.
10. **Hands-off run mode.** The milestones' tests run on dev during the implementation (`sdlc/run devtest`), and the PM signs off all milestones at once, after the digest (`sdlc/run signoff BRF-NNN`). A task the PM dropped (`sdlc/run aside TASK-n --drop`, a digest entry of kind `dropped`) and its cases are left out of the report's result and listed in it (`tasks_dropped`).

### Feature — templates `templates/feature/`
1. **What.** One folder per product feature, `sdlc/features/<feature>/`: how the feature works today, the full picture, not copies of the artifacts that changed it. A feature is what users know as one thing (logging workouts, personal records), not an artifacts folder; one Change proposal can touch several features. The folder has no `version` and no gate of its own: it changes in a change request the PM approves, and spec.md's Change log says which Change proposal or fast-lane change changed what. **From a Change proposal's consolidation on, the feature folders are the source of truth for its items, cases, screens and design (L-063)**; the Change proposal, Architectures, UX designs and Test designs it came from are history, retired once nothing needs them (Retire).
   - `spec.md` (the **Feature Spec**): stories, acceptance criteria, business rules, NFRs, out of scope, change log.
   - `tests.yaml`: every current test case of those items, with its id as `TST-NNN/TC-…`; `untested` gives the reason for an acceptance criterion no case verifies. Its cases are copied from the Test designs at consolidation (`build_feature.py --consolidating`), never written by hand; after that a fast-lane change edits them here.
   - `ux.md`: the feature's screens, navigation and states, copied from the UX designs.
   - `architecture.md`: an `## Operations` table (the current operations that cover its items, built when the file is created and rebuilt at each consolidation into the folder) and, under `## Design`, the decisions, screen texts, data and rules of the Architectures that still apply.
   - The folder **`product/`** holds what every feature shares: product-wide rules and NFRs (its spec.md), the direction, theme, states and accessibility (its ux.md), product-wide decisions (its architecture.md), and the copied product files: `theme.yaml`, the theme of the latest consolidated UX design; `openapi.yaml`, the contracts of the consolidated Architectures merged (a later operation on the same method and path replaces the earlier one and keeps its `x-sdlc-covers` that no consolidated Change proposal supersedes, L-101); and each consolidated Architecture's `data_files`, under its name without `ARCH-NNN-` (`ARCH-001-catalogue.yaml` → `catalogue.yaml`). A build or test that needs the contract, the theme or a data file reads it here, never from an artifact folder.
   - **`register.yaml`** (written by `sdlc/run retire`, never by hand): what the tools still need of each retired artifact (type, title, version, status, parents, Brief; a Change proposal's items, features, supersedes and covers; a Test design's case ids; a Plan's milestones; a fast-lane record's resolved questions) and the last commit that has its file.
2. **Copies, not rewrites.** What ux.md and architecture.md take from a UX design, an Architecture or a Change proposal sits under a marker line `<!-- from: REF -->`, where REF is `ID#anchor` (one item), `ID §n` (a section without its heading) or `ID §n "first cell"` (a table row and the rows that continue it). The copy says what the source says when it is made; its links are rewritten to work from the folder. A later artifact that changes a copied part replaces the copy. After consolidation the marker says where the copy came from; it is not compared again.
3. **When.** Once every milestone of the Change proposal's Plan is accepted (Acceptance rule 7), `sdlc/run consolidate CP-NNN` has the proposal agent (consolidation mode, `agents/proposal.md`) consolidate it into exactly the feature folders its `features` names (Change proposal rule 12), runs `build_feature.py --consolidating CP-NNN` and `check_feature.py --consolidating CP-NNN` (one fix round), and opens one change request that the PM approves with `sdlc/run consolidate CP-NNN --approve`. An item that fits none of them, or contradicts a feature folder, is a question for the PM, never a guess. Every item that isn't superseded is added, every item it supersedes (Change proposal rule 10) is replaced by the superseding one, and the Change proposal goes into spec.md's `change_proposals`. A Change proposal whose work isn't accepted yet stays out: a feature folder never describes what isn't there. A Change proposal is **consolidated** when every feature folder its `features` names lists it in `change_proposals`; nothing is written into the approved Change proposal. `sdlc/run status` (readiness) lists every Change proposal that is accepted and not yet consolidated, and `sdlc/run auto` runs the step before it calls a Brief delivered.
4. **Items keep their IDs.** Every acceptance criterion, business rule and NFR is written in spec.md with its full Change proposal ID in bold (`**CP-012/US-4.AC-2**`), in the words its Change proposal uses when it is consolidated (an AC as `Given …, when …, then ….`), and every case keeps its Test design ID, so a Brief's `changes`, a Test design's `verifies` and the tests keep pointing at the same item. Nothing is added that no approved artifact or fast-lane record states; present tense only.
5. **Who reads it.** The PM, when writing a Brief that changes earlier work: its `changes` (Brief rule 7) name Feature Spec items. The proposal, architecture, UX and test design agents, when the Brief has `related`: the folders are the current behaviour, screens, design and tests their work is compared with (Change proposal rule 10). New team members: what the product does, how it looks and how it is built, without reading every artifact. The tools: a case, an item or a contract of a consolidated Change proposal is read here (or in the register), not in its artifacts.
6. **Checked** by `sdlc/tools/check_feature.py`. In `sdlc-validate.sh`, for every folder, the folders themselves: spec.md's front matter; every Change proposal listed approved (its file, or the register) and naming the feature; every item existing in its Change proposal, defined once (in one folder) and not superseded; every case verifying an item of spec.md and not retired, every acceptance criterion verified by a case or given a reason; every `from` marker naming a known artifact of a consolidated Change proposal; the Operations table complete and, for the folder's own items, as `product/openapi.yaml` has it. **With `--consolidating CP-NNN`** (run by `sdlc/run consolidate` and by the pipeline of its "Consolidate CP-NNN into …" change request), also the copies of that Change proposal against their sources, once: every item of it in exactly one folder and worded as it says it; tests.yaml holding its current cases as its Test designs have them; every `from` block from its artifacts resolving to an approved artifact and saying what it says; ux.md copying every UX design screen that shows one of the feature's stories; its contract, theme and data files in `product/`.
7. **Who changes it.** Only a consolidation (rule 3), a fast-lane change (Fast lane rule 7), a retirement (Retire) or a framework upgrade's migration. `sdlc-change-check.sh` refuses a change request that changes `sdlc/features/` under any other title, and `check_change.py` protects it from Plan tasks.

### Retire
1. **What.** What the feature folders own and nothing reads any more is deleted (`git rm`; git keeps every version) by `sdlc/run retire` (`sdlc/tools/retire.py`; L-063), which writes what the tools still need of each file into `sdlc/features/register.yaml` (Feature rule 1) and turns every relative Markdown link under `sdlc/` into a deleted file into plain text (a link-only change, also in approved artifacts; framework files are never touched).
2. **A Brief** is retired as a whole folder (Brief, Change proposals, Architectures, UX designs, Test designs, Plans, fast-lane records, runbooks) once every Change proposal of it is approved and consolidated, every milestone of its Plans is accepted, a released release ships it and every feedback report due after that release is written (Feedback rule 1), no fast-lane record in its folder is still open, the folder holds no other Brief, no file outside `sdlc/` reads a path in the folder (written whole or built from parts) and `run.yaml`'s `plan` is not one of its Plans.
3. **A fast-lane record** in a folder that stays is retired once it is done or rejected and every item it affects belongs to a Change proposal the feature folders own (a record that affects only test cases: their Test design's Change proposal; one that affects nothing: at once). Its changes are in the feature folders, its usage in the ledger.
4. **Automatic.** No human gate: `sdlc/run retire` opens "Retire …", waits for its pipeline and merges it. `sdlc/run auto` runs it whenever something can go, and `sdlc/run status` lists what can. `sdlc/run retire BRF-NNN` says what still stops one Brief.
5. **IDs stay.** A retired artifact keeps its ID: the next free ID counts the register, test names and Briefs' `changes` keep pointing at the same items, and the tools read the register where they read a file before (`brief_of`, supersessions, case ids, a related Brief, a PI's Plans).
6. **Before 0.7.0.** A product's `sdlc/archive/<area>/`, where `sdlc/run archive` (framework 0.4–0.6, L-056) moved a consolidated Brief, is read like `sdlc/artifacts/` until that Brief is retired.

### Release (`REL`) — template `templates/release.yaml`
0. **Its own step** (L-060). A Brief is finished at acceptance and consolidation; releasing is a separate decision of the PM's, often after several Briefs (a new product's first public release, a batch of changes). `sdlc/run release` lists the accepted milestones not released yet; `sdlc/run release --version X.Y.Z [--targets …] [--milestones …]` builds `sdlc/releases/REL-NNN.yaml` for them (`build_release.py`: milestones, Briefs, tasks, evidence from the acceptance reports) and the release agent (`agents/release.md`) writes the rollout steps, rollback and release notes; `--approve` is the gate; after the rollout, `--mark in_progress | released | rolled_back` records how it ended. A milestone is released once a release that isn't rolled back lists it. One release is open at a time. A product whose web and backend reach production on every merge through their own approved pipeline lists only the stores in `targets`. Release work is product-level usage (`sdlc/usage/product.yaml`).
1. Approval requires: signed acceptance reports for every included milestone; NFR checks passing; no quarantined tests (or a written exception); known open issues each accepted by the PM; a rollout runbook; a rollback plan (trigger, steps, data). Checked by `build_release.py --check REL-NNN`, and by `sdlc/run release --approve`.
2. Mobile releases use staged rollout, because store releases can't be pulled back.
3. A smoke test in production follows every deployment; failure triggers the rollback plan.
4. Release notes are generated from the delivered stories, in user language.
5. In `cadence: pi`, the PI record's `release` decides when: `per_milestone` (a release after each accepted milestone) or `per_pi` (one release at the end of the PI with every milestone accepted in it).

### Feedback (`FBK`) — template `templates/feedback.yaml`
1. Produced at agreed intervals after the release that ships a Brief (default: 2 and 6 weeks; the constitution's `feedback_weeks` overrides it); one release can start the feedback of several Briefs. `sdlc/run status` lists every report still to write, per Brief and release, from the date the release was marked `released`, overdue ones first (`build_release.py`; L-061). A report counts for a release when its `brief` matches and its `releases` lists the release.
2. Measures every Brief success metric and every observable NFR against its target, and gives a verdict per Brief goal.
3. Every finding has exactly one outcome: `bug` (fast lane), `proposal_change` (new Change proposal version), `new_brief` (candidate Brief with `related` set), `process` (change to this framework) or `none`.

### Constitution (`CON`) — template `templates/constitution.md`
1. One per product; versioned and approved like any artifact. Rules have IDs `P-n`.
2. Briefs and Change proposals inherit its product context and baselines (§1, §6) without restating them. Its §8 standing answers add to or override the framework's (`agents/_shared.md` §2a) for that product; a Change proposal may tighten a baseline, never loosen it without an exception.
3. Architecture and Plan list the constitution version in `parents` once the product has one. An Architecture that breaks a rule records a decision with `exception_to: CON/P-n`; the exception needs the tech lead's explicit approval.
4. For an existing product, version 1 is extracted from the code base and current practice before the first feature goes through the framework.
5. **Cadence.** The front matter's `cadence` (`flow` | `pi`; `flow` when absent) decides how work is scheduled, and `planning_wip` (flow only) how many Briefs may be between intake and an approved Plan at once. §7 P-16 says why and gives the PI details. A cadence change is a new constitution version, approved by the tech lead and the PM, at a PI boundary or between Briefs.

### PI (`PI`) — template `templates/pi.yaml`
Only for a product with `cadence: pi`. In `flow` there are no PI records: each Brief goes through the steps when the PM approves it, acceptance follows its milestones, and the core rules above are all that apply. Nothing else in this document depends on the cadence.

1. One record per PI in `sdlc/pi/PI-NNN.yaml`, drafted at PI planning, versioned and approved like any artifact. `parents` lists the constitution version that sets `cadence: pi`. Approved by the PM and the tech lead.
2. **The schedule lives only here.** Briefs, Change proposals, Architectures, Test designs and Plans carry no sprints or dates. Moving a milestone to another sprint is a new PI version, never a new Plan version.
3. Sprints are `SPR-1…n`, in order, without overlap. `capacity` gives the human gate hours per sprint for `pm` and `tech_lead` (> 0): approvals, answers to questions, human reviews and demos. That, not agent time, limits what a PI holds.
4. Every objective has text, a `business_value` of 1–10, `committed` (false = stretch) and its Briefs. Its milestones (`PLAN-NNN/MS-n`) belong to those Briefs' Plans. Every milestone in the objectives is scheduled exactly once, and never before an earlier milestone of its Plan (Plan rule 5).
5. **One-sprint lookahead.** Work scheduled in SPR-k starts from artifacts approved by the end of SPR-k-1; during each sprint the humans approve what the next one needs (`sdlc/run status` lists it: `tools/readiness.py`). A Brief with no Plan yet goes in `briefs_ready` with `by: SPR-j`: its Change proposal, Architecture, Test design and Plan are approved by the end of SPR-j, and its milestones go in SPR-j+1 or later. At approval, every milestone in SPR-1 is in an approved Plan.
6. Every Brief of a committed objective has a scheduled milestone or a `briefs_ready` entry.
7. `release` (`per_milestone` | `per_pi`) is the client's choice for this PI (Release rule 5). Acceptance stays per milestone in both.
8. Dependencies (`DEP-n`) have text, an owner, `needed_by` (a sprint) and a status (`open` | `done`). Risks (`R-n`) have text, an owner and a status (`resolved` | `owned` | `accepted` | `mitigated`).
9. `status: approved` ⇒ no open questions with status `open`, an approval from the PM and one from the tech lead in `approved_by` (name, role, date), and an approved constitution.
10. A change during the PI (an objective added or dropped, a milestone moved, a sprint's dates) is a new version, approved by both again. A new Plan version needs no new PI version unless a scheduled milestone no longer exists; the checker fails then.
11. Checked by `sdlc/tools/check_pi.py`, which exits with an error code so pipelines can block on it.

### Fast lane (`FLC`) — template `templates/fastlane.yaml`
1. Types: `bug` (code doesn't match an approved AC, rule or NFR), `small_change` (small edit to existing approved behaviour), `maintenance` (no behaviour change).
2. Eligible only if every check holds: no new story or capability; no new or changed API operation or schema; no data-model change; no new component or decision; no NFR threshold change; no constitution exception; fits one task of size S or M. Otherwise the full path applies.
3. One approval of the FLC record approves every artifact version it lists in `artifact_changes` — the new versions are produced together, instead of one approval round per artifact.
4. A bug fix needs a test case that fails before the fix and passes after. If no existing case catches the bug, the FLC adds one (a test gap) — PM approval required for the new case.
5. The single task follows all Plan task rules (tests, review, scope check) and is reviewed and released like any other task.
6. **Running it.** A record drafted by the fast-lane agent from a task's question is made and merged by `sdlc/run flc TASK-n`. A record written by hand, once approved, is run by `sdlc/run flc FLC-nnn`: the coding agent (the test agent for `type: test`) makes the change on branch `flc/FLC-nnn` inside the record's paths, a change request titled `FLC-nnn/TASK-1: …` opens, its review is human, and `--approve` merges it. `sdlc/run done FLC-nnn` follows once the runs its definition of done names have passed. The artifact versions the record lists (`artifact_changes`) are written in that change request, approved through the record (rule 3); `sdlc/run` checks each one's new version and status. **One change request (L-026):** `sdlc/run flc FLC-nnn` also takes a draft record, on disk only or on the protected branch: it runs the checks of `sdlc/run approve`, asks for the approvals and writes them in, and the approved record becomes the first commit of the task's branch, so record and change are reviewed in one change request with one pipeline. The checks accept the record in that change request only as approved; the agent never edits it. After the merge, the local copy of the record makes way for the merged one. `sdlc/run approve FLC-nnn` still works for a record that should be approved on its own first (for instance when approver and implementer differ).
7. **Items the feature folders own (L-059, L-063).** A consolidated Change proposal's items still describe the product, so a small change to one of them (a name, a message, a limit) goes through the fast lane like any other, but it changes the feature folders, which own them: the record lists the files under `feature_changes` (`{file: sdlc/features/<name>/spec.md, change: "…"}`; spec.md's item and a Change log row naming the record, tests.yaml's case, ux.md, architecture.md or a product file), and the same change request writes them. `artifact_changes` never names a consolidated Change proposal or its Architecture, Test design, UX design or Plan: `sdlc/run flc` refuses it. Its usage still goes to the Brief of the item's Change proposal (Usage rule 3, through the register once retired). A record with `feature_changes` needs the PM and the human gate. Changing what a story does, or more than a few items, is still a new Brief whose Change proposal supersedes the old items (Change proposal rule 10).

### Usage (per Brief) — template `templates/usage.yaml`
1. Usage is measured **per Brief**: the AI usage and human gate time of everything done because a PM asked for that Brief, from intake to the last feedback report, including fast-lane changes traced to it. One append-only ledger per Brief: `sdlc/usage/BRF-NNN.yaml`. Work not caused by a Brief (constitution, framework maintenance, PI planning) goes in `sdlc/usage/product.yaml`.
2. **Measured, never self-reported:** an agent run's entry comes from the runtime's own usage report, converted by an adapter. Agents don't estimate or write their own usage. A phase that ran without logging is listed in `not_measured`. It is never estimated afterwards.
3. **Attribution is mechanical**, following parents up to the Brief: Change proposal → Brief; Architecture and Test design → Change proposal; Plan → Architecture; `PLAN-NNN/TASK-n` and its review rounds → Plan; `ACC-NNN-MS-n` → `PLAN-NNN`; Release → `product` (it ships any Briefs' milestones; L-060); Feedback → its `brief`. A fast-lane change → the Change proposal of the first item in its `affects`; one that affects only test cases → the AC its first case verifies in the Test design; `product` when it affects nothing. A Brief split into several Change proposals collects all of them. `usage_log.py` does this; nobody picks the ledger by hand.
4. Each entry records the phase, the subject (artifact and version, or task and round), the role and card version, the runtime, the tokens per model, the cost with its unit, the duration and the outcome. Costs in different units are never added together; reports total each unit separately.
5. Human gate time (approvals, answering questions, acceptance demos, human tasks) is recorded with `kind: human`, in minutes. It is optional, but every milestone acceptance report and every feedback report shows it next to the AI usage.
6. Storage: like review records, entries from runs on a change request are pipeline outputs, committed to the protected branch by an adapter after merge. Entries for artifact steps (1–4, 7–9) are committed with the artifact's change request. A fast-lane change's entries go with its "Mark FLC-nnn done" change request (`sdlc/run done`), not with its code change request: a commit of usage only must not run the build pipeline again (L-018). The time measurements of `sdlc/run` (`BRF-NNN.timings.jsonl`) go along with a Brief's entries. No agent changes `sdlc/usage/**`.
7. Reports: `usage_report.py BRF-NNN` totals per phase, milestone and task; `timings_report.py BRF-NNN` shows how long each task took, step by step, waiting included. Each acceptance report carries the Brief's usage to date. The last feedback report for a Brief carries its total: the cost of the whole flow from request to monitored feature.

## 7. Vague-word lint list
Flag (not auto-fail) in goals, metrics, ACs and NFRs:
`fast, quick, slow, easy, simple, intuitive, user-friendly, modern, robust, scalable, secure (without a standard), appropriate, reasonable, as needed, etc., and so on, some, many, few, should be able to, support (without a defined behaviour), handle (without a defined outcome), TBD`
