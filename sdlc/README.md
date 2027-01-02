# AI SDLC framework

A spec-driven way to take a product request from a PM to running, measured software, with AI agents doing
most of the work and humans approving at the points that matter.

**Core idea:** every step consumes approved artifacts and produces new ones that a machine can check.
Determinism comes from the artifacts, IDs and validators — not from the AI. Any agent (Claude Code, Copilot, …)
on any git platform (GitHub, GitLab, …) is judged by the same checks.

Detailed rules: [`conventions.md`](conventions.md) (v1.0). Templates: [`templates/`](templates/). Tools: [`tools/`](tools/). Agent instructions: [`agents/`](agents/).

## The steps

| # | Step | Artifact | Template | Written by | Gate (approver) | Checker |
|---|---|---|---|---|---|---|
| 0 | Constitution (once per product) | `CON` | `constitution.md` | Tech lead / AI extraction | Tech lead, PM | — |
| — | PI planning (only with `cadence: pi`) | `PI` | `pi.yaml` | PM + tech lead, AI drafts | PM, tech lead | `check_pi.py` |
| 1 | Intake | Brief `BRF` | `brief.md` | PM, AI assists | PM | `check_brief.py` |
| 2 | Change proposal | Change proposal `CP` | `proposal.md` | Proposal agent | PM | `check_proposal.py`, `check_supersedes.py` |
| 3a | Test design — cases | `TST` | `test.yaml` | Test agent (Change proposal only) | PM | `check_test.py` |
| 3b | Architecture (parallel with 3a) | `ARCH` + OpenAPI + data files | `architecture.md` | Architecture agent | Tech lead (+ PM for data files) | `check_architecture.py` |
| 3d | UX design (with 3b; products with screens) | `UXD` + theme file + mockups | `ux.md`, `ux-theme.yaml` | UX agent | PM | `check_ux.py` |
| 3c | Test design — strategy | `TST` | `test.yaml` | Test agent | Tech lead | `check_test.py` |
| 4 | Planning | `PLAN` (+ generated view) | `plan.yaml` | Planning agent | Tech lead | `check_plan.py`, `render_plan.py` |
| 2–4 | AI gate (autonomous mode only) | `GATE` record per round | `gate.yaml` | Gate-review agent | Stands in for the tech lead (and the PM for Test design cases) | `sdlc/run approve --agent` |
| 5–6 | Decisions (hands-off mode only) | digest entries | — | Deciding agent | The human, at the end of the Brief | `sdlc/run decide` |
| 5 | Implementation | Code + tests per task | — | Orchestrator; test agent (acceptance tests first), coding agent | Review step | `build_context.py`, `check_change.py`, `check_cases.py`, pipeline |
| 6 | Review | `REV` per round | `review.yaml` | Pipeline + review agent (+ human) | Merge rules | outcome check in `sdlc/run review`, merge rules in `sdlc/run merge` |
| 7 | Acceptance | `ACC` per milestone | `acceptance.yaml` | Generated (`sdlc/run accept`) | PM | `build_acceptance.py` |
| 7a | Feature folder (after a Change proposal's milestones are accepted); the source of truth from then on (L-063) | `sdlc/features/<feature>/` | `feature/` | Proposal agent (consolidation mode, `sdlc/run consolidate`) + `build_feature.py --consolidating` | PM | `check_feature.py --consolidating` |
| 9a | Retire (once released and its feedback written; automatic) | `sdlc/features/register.yaml` | — | `sdlc/run retire` | — (no gate) | `retire.py` |
| 8 | Release (its own step, when the PM decides; L-060) | `REL` | `release.yaml` | Generated (`sdlc/run release`) + release agent | Tech lead, PM | `build_release.py` |
| 9 | Feedback | `FBK` | `feedback.yaml` | Generated + agent | PM, tech lead | (to build) |
| — | Fast lane (small changes) | `FLC` | `fastlane.yaml` | Agent | Tech lead (+ PM) | (to build) |
| all | Usage, per Brief | `sdlc/usage/BRF-NNN.yaml` | `usage.yaml` | Adapter (from the runtime's own figures) + approvers' minutes | — | `usage_log.py`, `usage_report.py` |

Every artifact also passes `linkify.py` / `checklinks.py` (Markdown) where relevant.

## Cadence: flow or PI planning

The constitution's `cadence` picks how work is scheduled (conventions: Constitution rule 5, PI). The steps above are the
same in both; only the scheduling layer differs.
- **`flow`** (default): each Brief goes through steps 1–4 as soon as the PM approves it, with at most `planning_wip`
  Briefs between intake and an approved Plan at once. Implementation starts from an approved Plan.
- **`pi`**: a short PI planning event writes a PI record (`sdlc/pi/PI-NNN.yaml`): objectives, sprints, which milestone
  is done in which sprint, dependencies, risks, and the PM's and tech lead's gate hours per sprint. Only SPR-1's
  artifacts are approved at PI planning; during each sprint the humans approve what the next sprint needs (one-sprint
  lookahead). The client picks `release: per_milestone | per_pi`. The schedule never goes into a Plan, so moving work
  between sprints doesn't create Plan versions.

**What to approve next:** `sdlc/run status` ends with the readiness check (also `python3 sdlc/tools/readiness.py
[--date D] [--pi PI-NNN]`). In `pi` it shows the current sprint and its days left, what must be approved by the end of
it for the next sprint (each Plan, Change proposal, Architecture and Test design that isn't approved yet), and anything **overdue**. In
`flow` it lists the Briefs in planning with what each still needs, and warns above `planning_wip`. In both, it first
says when the product has Briefs but no `sdlc/constitution.md`, or a constitution that isn't approved yet. It exits 1
when something is overdue or over the limit, or the constitution is missing.

Background and the next build steps (wave gating by sprint, gate-load report): [`design/cadence.md`](design/cadence.md).

## Rules that hold everywhere

1. **Traceability:** Goal ← Capability ← Story ← Acceptance criterion ← Test case ← Task ← Executable test ← Change request. Every item has a stable ID; every step declares what upstream items it covers, so gaps and orphans are found by scripts.
2. **Ask, don't guess:** agents raise open questions instead of inventing behaviour; AI-proposed criteria are tagged `inferred` and accepted explicitly.
3. **Immutability:** approved artifacts are never edited; changes create a new version, and downstream artifacts on the old version are flagged.
4. **Gaps flow upstream:** a gap found in a later step is answered in a new version of the earlier artifact first.
5. **Independence:** the agent that writes code never writes the acceptance tests that judge it, and never reviews its own work.
6. **Automation:** ≥ 95% of test cases automated; manual only by exception; PM acceptance reviews evidence instead of re-testing.
7. **Platform-agnostic core:** this folder never depends on a specific agent or git platform; adapters connect it to them.

## Names: Change proposal, Feature Spec, Architecture
- **Change proposal** (`CP-NNN`): what one Brief changes. Once approved it is never edited: a later change is a new version or a new Change proposal.
- **Feature Spec** (`sdlc/features/<feature>/spec.md`): how a feature behaves today, consolidated from accepted Change
  proposals. The only artifact called a spec. *A Change proposal changes a Feature Spec.* Its **feature folder** also
  holds the feature's current test cases (`tests.yaml`), screens (`ux.md`) and architecture (`architecture.md`);
  `sdlc/features/product/` holds what every feature shares, with the current theme and API contract.
- **Architecture** (`ARCH-NNN`): the technical design (components, decisions, data, API contract). **UX design**
  (`UXD-NNN`): how the screens look. **Test design** (`TST-NNN`): the test cases and strategy.
- A **change request** is still the neutral word for a pull or merge request.

Earlier releases called the Change proposal a Spec (`SPEC-NNN`) and the Architecture a Design (`DES-NNN`) (L-050).

## Changing earlier work
A Brief that changes what an earlier Brief delivered lists it in `related` and declares what it changes in `changes` (Brief rule 7). Its Change proposal marks each replacing item with `supersedes: CP-NNN/<item>` (Change proposal rule 10). `check_supersedes.py` rejects an undeclared or unmarked change. Once the Change proposal is approved, the later item is the source of truth: the earlier cases are retired, so `check_cases.py` stops requiring them. A test task of the new Plan removes or rewrites their tests (`retires_tests`, Plan rule 15). Once its milestones are accepted, the Feature Specs it touches replace the old items with the new ones (conventions: Feature Spec).

## Improving the framework

The framework changes as we run it. Each change records what taught us to make it, in [`LESSONS.md`](LESSONS.md):

1. **Every change request that changes the framework adds a Log entry** to `LESSONS.md`. The framework is `conventions.md`, `README.md`, `templates/`, `tools/`, `agents/`, `ci/`, `run`, `framework`, `adapters/` and the `sdlc` skill. The entry is `L-NNN` (next free number) with the date, a title, and `Evidence` (what happened, with IDs and numbers), `Lesson` (the rule of thumb) and `Change` (what the framework now does).
2. **A change with nothing to learn from** (a typo, a rename, a wording fix) has, instead, a commit whose message has the line `Lesson: none — <reason>`.
3. **Fold the Log into the themed sections** when more than 10 entries aren't cited there yet: add or reword a bullet citing the L-IDs, and update *The short version*. Log entries are never deleted or rewritten.
4. **Anyone can raise a lesson.** Recurring stops, repeated questions, escalated reviews and costly tasks in the usage report are the usual sources. A lesson without a framework change yet goes in the Log too, with `Change: none yet` and a line under *Still open*.

`check_lessons.py` checks the Log's form (run by `sdlc-validate.sh`, so also locally) and, on every change request, that a framework change adds an entry or says `Lesson: none`.

## Framework releases: one framework, many products

The framework lives in its own repository, [tbgardner/sdlc-framework](https://github.com/tbgardner/sdlc-framework); `framework.yaml` there lists the files it owns. Each product repository holds a copy of one tagged release at the same paths, and `sdlc/framework.lock.yaml` records the release and a checksum per file.

- **Change the framework in its own repository**, with its lesson in `LESSONS.md` as above, and release it as a tag (`v0.2.0`). Never edit the framework's files in a product: `sdlc/framework check` (run by `sdlc-validate.sh`) fails on a local edit.
- **Bring a release into a product:** `sdlc/framework upgrade v0.2.0` replaces the framework's files, removes the ones the release dropped and rewrites the lock. Review the diff, run the validators and merge it as one change request. Each product upgrades when it is ready.
- **First install** (from the product's root): clone the framework at a tag, then `python3 <checkout>/sdlc/tools/framework.py install --from <checkout>`. Then write the product's own files: `sdlc/constitution.md`, `sdlc/scope.yaml` and `sdlc/run.yaml` (templates in `templates/`), and a pipeline that runs `sdlc/ci/sdlc-validate.sh`.
- `sdlc/framework status` shows the installed release.
- **Upgrading from a release with Specs and Designs** (L-050): after `sdlc/framework upgrade`, run
  `python3 sdlc/tools/migrate_names.py` (a dry run), then again with `--apply`. It renames the product's `SPEC-NNN` and
  `DES-NNN` files to `CP-NNN` and `ARCH-NNN` and rewrites their IDs, types, roles and usage phases in the product's own
  files under `sdlc/`; files outside `sdlc/` that name the old IDs are listed, not changed. Merge it as one change
  request with the upgrade.

## Folder layout (in a product repository)

```
sdlc/
  constitution.md          includes `cadence: flow | pi`
  scope.yaml               component → paths map (template: templates/scope.yaml)
  artifacts/<feature>/     BRF, CP, TST, ARCH (+ .openapi.yaml, data files), UXD, PLAN (+ view), FLC
  features/<feature>/      one folder per product feature, how it works today and the source of truth once a
                           Change proposal is consolidated: spec.md, tests.yaml, ux.md, architecture.md; product/
                           for what every feature shares (+ theme.yaml, openapi.yaml, data files)
  features/register.yaml   what the tools still need of retired artifacts (`sdlc/run retire`)
  pi/                      PI records (cadence: pi only)
  reviews/<PLAN>/<TASK>/   review records, written after merge
  reviews/gates/           AI gate records (autonomous run mode)
  autonomy/                one digest per Brief: what agents decided and AI gates approved, questions postponed
  releases/                REL, ACC, FBK
  usage/                   one usage ledger per Brief (+ product.yaml), and its measured times (BRF-NNN.timings.jsonl)
  run.yaml                 settings for sdlc/run (template: templates/run.yaml)
  framework.lock.yaml      the framework release installed here, and a checksum per file
  templates/  tools/  agents/  ci/  design/  conventions.md  README.md  run  framework   (the framework itself)
  LESSONS.md               what running the framework taught us, and the change each lesson led to (framework's)
adapters/                  agent runtime and git platform adapters (framework's)
.claude/skills/sdlc/       the `sdlc` skill for the Claude Code mode (framework's)
.claude/settings.json      the product's own Claude Code settings: the usage hooks (adapters/claude-code/settings.example.json)
```

## Two ways to drive the steps

The steps, artifacts, IDs, checkers and human gates are the same either way; what differs is who moves the work along.

- **`sdlc/run` (the orchestrator command, below):** one command per step, worktrees, parallel test agents, waves,
  pipelines waited on and fixed, an autonomous mode. Built for a product with many tasks and several agents at once.
- **Claude Code mode:** Claude Code itself plays each step's role from its card, guided by the `sdlc` skill
  ([`.claude/skills/sdlc/SKILL.md`](../.claude/skills/sdlc/SKILL.md), installed with the framework): "draft the Change proposal for
  BRF-001", "implement TASK-3", "review TASK-3 in a fresh session". It runs the step's checkers, opens a change request
  per step and waits for the human's approval there. The pipeline runs every checker (`sdlc/ci/sdlc-validate.sh`), so
  the guarantees don't depend on the driver. Usage comes from Claude Code's own session log:
  `adapters/claude-code/session_usage.py begin|end` around each step, with the hooks of
  [`settings.example.json`](../adapters/claude-code/settings.example.json) copied into the product's
  `.claude/settings.json`. Suits a small product with one person as PM and tech lead.

A product picks one per Brief; `sdlc/run status` and `readiness.py` read the same artifacts in both.

## Running a Plan: `sdlc/run`

The orchestrator is a command. Each call does **one step**, prints **Done / Found / Next / Waiting for**, and stops. Nothing runs on its own. Settings are in `sdlc/run.yaml`: the plan, run settings, adapters, a model per role and the local checks.

**One-time setup on the machine:** a signed-in agent CLI (Claude Code: `claude`, then `/login`) and a signed-in platform CLI (GitHub: `gh auth login`). Also the project's build tools (JDK 21, Node), and Python 3 with PyYAML.

**One task, normal path:**
```bash
sdlc/run status                  # what is ready, and what the humans must approve next (readiness check)
sdlc/run start TASK-n            # S1 branch, worktree (.sdlc/worktrees/PLAN-nnn-TASK-n), context packet
sdlc/run implement TASK-n        # S2 coding or test agent (usage logged); read its hand-over
sdlc/run pr TASK-n               # S3 local checks → push → change request → waits for the pipeline
sdlc/run review TASK-n           # S5 fresh review agent (usage logged); summary posted on the change request
sdlc/run merge TASK-n            # S6 merges if the rules allow; human review: add --approve [--minutes M]
sdlc/run records TASK-n          # S7 review rounds + usage entries merged to main; then `git pull`
sdlc/run close TASK-n --evidence RUN [--approve]   # no-change task (hand-over no_change): its cases pass in main's runs
```
**Hands-off: one command per task.** `sdlc/run task TASK-n` runs the steps above in order, with the fix loops, and logs when each step starts and finishes (also to `.sdlc/tasks/<plan>-<task>.task.log`). It stops only for:
- open questions that are still blocking after **one round** in which the agent decides them itself (its picks are listed in the change request under "Decided by the agent (to confirm)");
- your review and approval (human review mode or escalation);
- a pipeline that still fails after a re-run of cancelled jobs and two fixes, or a change request that still conflicts with the protected branch after its agent merged that branch twice;
- anything a step refuses.

**Shipping a change made by hand.** For a branch you made yourself (a framework fix, a runbook, a record), `sdlc/run ship` pushes it, opens its change request (title: the commit's subject, or `--title`; body: the commit messages) or uses the one already open, waits for the pipeline, squash-merges it, switches to the protected branch and pulls, and deletes the local branch. A failed pipeline leaves the change request open: fix, commit and run `sdlc/run ship` again. `--no-merge` stops after the pipeline, for a review first. It refuses the protected branch and branches an `sdlc/run` command made (`task/`, `flc/`, `approve/`, …), whose own command merges them and does the bookkeeping. Uncommitted changes are not shipped and stay in your checkout (L-031).

**Where the time goes.** `sdlc/run` times every agent run, local check, push, pipeline wait, wait after a merge and test run on dev, and appends them to `.sdlc/timings.jsonl`; a pipeline wait also prints a `Timings:` line (slowest job, how long until the first job started) (L-030). With a Brief's usage entries, its measurements are committed too, to `sdlc/usage/BRF-NNN.timings.jsonl` (a pipeline's single jobs stay local) (L-094).
- `python3 sdlc/tools/timings_report.py BRF-NNN`: how long each task took: implementation, review, fixing, questions and plan changes, extra (fast-lane) changes, local checks, pipeline, after the merge; and the test runs on dev per milestone.
- `python3 sdlc/tools/timings_report.py [--since YYYY-MM-DD] [--subject TASK-]`: this checkout's local checks and pipelines, per check, per job and per subject (pipeline rounds).

Run the same command again to continue from where it stopped. Every agent run is logged in the usage ledger as usual.

**Hands-off: one command per wave.** `sdlc/run wave N` (or `sdlc/run wave next`) is one start signal for every ready agent task of a Plan wave (the Wave column of the Plan view). Try it first with `--dry-run`.
- **Test tasks in groups:** up to `parallel.max` test tasks at a time (`sdlc/run.yaml → parallel`; also capped by `max_parallel` minus the tasks open outside the wave) get `start` one after another, then `implement` for the whole group at once. Each agent works in its own worktree; the usage ledger is locked, so every run keeps its entry. Output per agent: `.sdlc/tasks/<plan>-<task>.wave-implement.log`.
- **Then one task at a time:** `sdlc/run task` finishes each started task, then the next group starts; other tasks run with `sdlc/run task` alone. Change requests, pipelines, reviews, merges and records never overlap. Open tasks go first. After each task it runs `git pull --ff-only` when the checkout is on the protected branch.
- **Parks** a task whose open blocking question needs another component's change (an FLC not yet `done`): it is skipped and the wave goes on with the others; it still holds a `max_parallel` slot. The next `sdlc/run wave N` continues it once the FLC is done.
- **Stops** where `sdlc/run task` stops for anything else; run the same command again to continue. Human tasks are listed, never started; tasks with unmerged dependencies are listed as blocked. Options: `--tasks TASK-a,TASK-b`, `--no-parallel`. Log: `.sdlc/tasks/<plan>-wave-<N>.log`.

**Review outcome check:** `sdlc/run review` applies the reviewer card's rule to the review record and keeps the stricter outcome. An `approved` or `waiting` record becomes `changes_requested` when it has any of these:
- an open blocking or major finding (not waiting, not resolved);
- a failed check;
- a negative AC, case or architecture verdict.

The coding agent gets the reasons with the findings. A record it can't check, because the YAML doesn't parse or a verdict is missing, makes an `approved` or `waiting` round `escalated` to you. The change request comment and the committed record (`outcome_check`) show the check whenever it changed the outcome.

**Loops:** a failed local check, a failed pipeline or `changes_requested` → `sdlc/run fix TASK-n` (the same agent gets the failure or the findings) → `sdlc/run pr` → `sdlc/run review` again. If round 3 isn't approved, it's `escalated`, and you decide and merge with `--approve`.

**Stops for you:** the agent's open questions (listed under *Found*; answer them with `sdlc/run task TASK-n --answer "Q-TASK-n-1: option a"`, one `--answer` per question: it sends the answers to the agent, then goes on through pr, review and merge; `sdlc/run fix TASK-n --answer …` alone does only the fix step), human review mode, escalation, human tasks (`start` shows the runbook and definition of done; when you're done, `sdlc/run confirm TASK-n [--finding "…"] [--minutes M]` confirms each item and merges the confirm record, so the tasks after it can start).

**Only `implement`, `fix`, `review`, `revise` and `flc` start agents and cost tokens.** Every agent goes through `adapters/<runtime>/run_agent`, which writes the usage entry; a run without one counts as a failed step. `sdlc/run.yaml → models` picks a model per role.

**Answering an artifact's questions:** `sdlc/run answer CP-002 --answer "Q-1: option 2" [--answer …]` (or `--accept-recommendations [--except Q-4]`, which takes the option each question recommends) gives your answers to the artifact's authoring agent: the intake agent for a Brief, the spec, design, test-design, planning, UX or constitution agent for the others. It writes each answer into its question (status `answered`, your name and the date) and applies it where it belongs, for a Change proposal with `source: answer:Q-n` on the criteria it changes. The artifact's checker, the links and the validators run, with one round for the agent to fix what they find, and it is merged again as a draft. Drafts only: an approved artifact gets a new version instead (`revise`, or its owner's step). A UX design answer that changes a mockup stays open for the UX step, which needs the design canvas. A task's questions are still answered with `sdlc/run task TASK-n --answer`, a fast-lane record's with `sdlc/run flc TASK-n --answer`.

**Approving artifacts (the human gates):** `sdlc/run approve CP-001 [--as "Name (role)"]` checks that the artifact has no open questions, that its parents are approved and that the validators pass. It then asks you to confirm each approval-checklist item, writes `status: approved`, the approver and the date, and merges an "Approve …" change request. Approve in order: Change proposal → Architecture → Test design (`--part cases` / `--part strategy`, or both) → Plan. Tasks start only from an approved Plan. It finds an artifact in any feature folder under `sdlc/artifacts/` (a Brief of another feature too), and `sdlc/run approve CON` approves the constitution (`sdlc/constitution.md`; give both roles with `--as "Name (tech lead, PM)"` when one person holds them). Like every artifact, the file must be merged to the protected branch first.

**Accepting a milestone (step 7):** `sdlc/run accept MS-n` builds the acceptance report `sdlc/releases/ACC-<plan>-MS-n.yaml` (not committed) from the newest finished run on the protected branch of each workflow in `run.yaml` → `acceptance.workflows` (or the runs you give with `--evidence`). It lists per story, AC and case the result and the evidence, the NFR checks, the inferred ACs to look at, the demo runbook's sections, and a proposed issue for everything that keeps a story from being accepted. A workflow that runs only on pull requests has to be started on the protected branch first, or its cases count as not run. Try the demo, classify your own objections in `issues`, then `sdlc/run accept MS-n --signoff --clients web,android,ios [--decision rejected] [--notes "…"] [--minutes M]` records your decision and merges the report; once accepted it's frozen; a rejected sign-off is kept as a round in the report's history, and the next `accept` starts a new round. Signing off as accepted also waits for every digest entry still `to_confirm` (agents' decisions and AI gate approvals in the autonomous mode, questions you postponed in either mode): the report lists them, and `sdlc/run digest BRF-NNN` confirms or overturns them (L-052).

**Updating the feature folders (step 7a):** once every milestone of a Change proposal's Plan is accepted, `sdlc/run consolidate CP-NNN` has the proposal agent fold it into exactly the feature folders its `features` names (Change proposal rule 12: proposed by the agent, confirmed by the PM at the Change proposal's gate): the stories, rules and NFRs into each `spec.md`, the screens and design that apply into `ux.md` and `architecture.md`, copied under `from` markers. `build_feature.py --consolidating CP-NNN` then copies its cases into each folder's `tests.yaml` (dropping the ones it retires), writes a new `architecture.md`'s Operations table and merges its contract, theme and data files into `product/`, and `check_feature.py --consolidating CP-NNN` compares every copy of it with its source (items worded as it says them, cases as its Test designs have them, blocks equal to their sources, every acceptance criterion verified), with one round for the agent to fix what it finds, before "Consolidate CP-NNN into …" opens; its pipeline runs the same comparison. That is the only time the copies are compared: from the merge on, the feature folders are the source of truth for the Change proposal's items (L-063), a fast-lane change edits them there (`feature_changes`, Fast lane rule 7), and only a consolidation, a fast-lane change, a retirement or a framework upgrade may change `sdlc/features/`. An item that fits none of them, or contradicts a feature folder, stops it with a question instead of a guess. Read the diff, then `sdlc/run consolidate CP-NNN --approve --as "Name (PM)"` merges it. `sdlc/run status` lists every delivered Change proposal not yet consolidated, and `sdlc/run auto` runs this step before it calls a Brief delivered. A Change proposal approved before framework 0.3.0 has no `features`: the PM adds it in place, without a new version (Change proposal rule 12), before the first `consolidate`.

**Retiring what the feature folders own (L-063):** once a Brief is consolidated, released and every feedback report due after its release is written, its artifacts are history, and so is a done fast-lane record whose items the feature folders own. `sdlc/run retire` deletes them (`git rm`; git keeps every version), keeps what the tools still need in `sdlc/features/register.yaml` and turns links to them into plain text, then merges "Retire …" once its pipeline passes: there is no human gate, and `sdlc/run auto` runs it whenever something can go (`sdlc/run status` lists it). `sdlc/run retire BRF-NNN --dry-run` says what still stops a Brief: an open milestone, a Change proposal not consolidated, no release or a feedback report due, an open fast-lane record, a file outside `sdlc/` reading the folder, or `run.yaml`'s `plan`. IDs stay taken, and the tools read the register where they read a file before (conventions: Retire). A product's `sdlc/archive/` from framework 0.4–0.6 is read like `sdlc/artifacts/` until its Briefs retire.

**Cleaning up after a Brief (L-087):** `sdlc/run cleanup` commits the records that merged tasks still owe, then removes the worktrees and local branches of the Plan's merged and dropped tasks. It keeps, and names, what holds files not committed or commits never pushed. `sdlc/run auto` runs it before it calls a Brief delivered, `sdlc/run signoff` before the acceptance reports; for another Plan, `sdlc/run --plan PLAN-NNN cleanup` (first with `--dry-run`). `auto` also commits missing records as soon as it sees them, and stops at its start when an older folder or branch stands in the way of a task.

**Releasing (step 8, its own step; L-060):** a Brief is finished when its milestones are accepted and it is consolidated; whether and when to ship is a separate decision, often after several Briefs (a new product's first public release). Plans never hold a store release or a launch (Plan rule 18). `sdlc/run release` (and `sdlc/run status`) lists the accepted milestones not released yet and the open release. When you decide to ship, `sdlc/run release --version 1.0.0 [--targets android,ios] [--milestones PLAN-001/MS-1,…]` builds `sdlc/releases/REL-NNN.yaml` from every accepted milestone not released yet, of any Plans and Briefs (`build_release.py`: milestones, Briefs, tasks, NFR checks, open issues and quarantined tests from the acceptance reports); the release agent writes the rollout runbook, the rollback and the release notes; "Release REL-NNN (1.0.0)" opens. Nothing is deployed or submitted. `sdlc/run release REL-NNN --approve [--accept-issues] --as "Name (role)"` is the gate: it refuses while anything in Release rule 1 is missing (`build_release.py --check REL-NNN`), then records the approval and merges. You follow `rollout.steps`, then `sdlc/run release REL-NNN --mark released [--smoke RUN]` (or `in_progress` during a staged rollout, `rolled_back`) records how it ended; a rolled-back release's milestones are free for the next one. One release is open at a time. Once released, `sdlc/run status` lists the feedback reports due (step 9) for each Brief it shipped, 2 and 6 weeks later. A product whose web and backend reach production on every merge through their own approved pipeline lists only the stores in `--targets`.

**When an answer changes the Plan, the Architecture or the Test design:** an agent marks a question whose answer needs new versions with `changes_artifact: [ARCH-001, PLAN-001]` (agents/_shared.md §2). Your answer (`sdlc/run task TASK-n --answer …`; add `--revise` for a question the agent didn't mark, which means the Plan) queues the revision, and the fix step says which artifacts it needs. `sdlc/run revise TASK-n` (run by `sdlc/run task` on its own) has each owning agent draft its next version, in order, on one branch in its own worktree: the architecture agent amends the Architecture (only the sections the answer needs, declared in its hand-over), the test-design agent the Test design's strategy and levels (when asked for, never a case's given/when/then), then the planning agent the Plan, which always moves to the new parents because it pins them. Each stage is checked before the next starts (only its own files changed; header draft at the next version; the Architecture changed only its declared sections and its approval checklist is unticked; the Test design kept every case's PM part; the Plan pins the new versions; sdlc validators; the context packets of the changed tasks and of TASK-n), with one round for the agent to fix what the checks find. The result is one "Revise ARCH-001 to vN and PLAN-001 to vM (answer to TASK-n's Q-…)" change request, which also lists the tasks whose context names a changed Architecture section and the merged work that may need a follow-up. The task waits: review and merge refuse. You review the diff, then `sdlc/run revise TASK-n --approve` confirms each artifact's approval checklist in order (Architecture, Test design strategy, Plan), adds the approvals to the same change request, merges it and pulls. The next `sdlc/run task TASK-n` merges main into the task branch, has the agent check the task against the new versions, and goes on with pr, review and merge. When the architecture agent finds that the answer needs a real design decision (a new screen, component, operation or data change), it changes nothing and hands over `needs_architecture_step`: run the architecture step yourself and approve it with `sdlc/run approve ARCH-001`; the next `sdlc/run task TASK-n` then has the planning agent move the Plan to it. A Change proposal or Brief change still goes to the PM's step first. `--dry-run` prints the first agent's packet. In a wave, a task waiting for your approval of a revision is parked like one waiting for an FLC.

**When an answer needs another component's change:** a blocking question with `needs_change_in: [COMP-n]` stops the task (Found names it). Your answer queues a fast-lane change. `sdlc/run flc TASK-n` (run by `sdlc/run task` on its own) has the fast-lane agent write the FLC record and make its change in the component's paths, in its own worktree; `sdlc/run` checks the record (fields, eligibility, `resolves_questions`), that the diff stays inside those paths, the validators and the local checks, and opens one `FLC-NNN/TASK-1: …` change request. You review it, then `sdlc/run flc TASK-n --approve` writes your approval into the record (and the PM's, for a small_change), merges it once the pipeline passes, pulls and runs `sdlc/run done FLC-NNN`. The next `sdlc/run task TASK-n` has the task's agent merge main and close the question, then goes on. `--dry-run` prints the packet. A record you write by hand works as before.

**Finishing a fast-lane change:** `sdlc/run done FLC-006 [--cr N]` marks an approved fast-lane record done once its code is merged. It finds the merged change request titled `FLC-006/TASK-1: …` (or uses `--cr N`), asks you to confirm the record's definition of done (items that can only follow it, such as closing its questions or a run after the waiting task merges, are checked later), writes `status: done` with the merge reference (`done 2026-12-07: #139 merged (abc1234)`), and merges a "Mark FLC-006 done" change request. Only a done record resolves the questions in its `resolves_questions`, so tasks parked on them can go on. The command prints the `sdlc/run fix … --answer` line for each of them. A record that is already done, here or on the protected branch, is left as it is, and that is no error.

**A fast-lane change in one change request:** write the record (`FLC-nnn.yaml`, `status: draft`) and run `sdlc/run flc FLC-nnn`. It checks the record like `sdlc/run approve`, asks for your approval, and opens one change request with the approved record as its first commit and the agent's change after it; `sdlc/run flc FLC-nnn --approve` merges both. Then `sdlc/run done FLC-nnn` once its runs have passed. No separate draft or approval change requests.

**When a pipeline fails:** on a task's change request, a real failure → `sdlc/run fix TASK-n`; a cancelled or abandoned job (runner problem) → `sdlc/run rerun TASK-n`; a conflict with the protected branch (result `conflict`: no pipeline ran) → `sdlc/run fix TASK-n`, and the agent merges that branch into the change. On a fast-lane record's change request, `sdlc/run flc FLC-nnn` re-runs cancelled jobs itself and sends only a real failure to the agent. On an approval or records change request → `sdlc/run rerun <number>`, then run the same `approve` / `records` command again: it resumes, waits and merges.

**Taking over a change request opened without `sdlc/run`** (not part of the normal path): `sdlc/run adopt TASK-n --round N`, where N is the number of review rounds already done.

## Autonomous runs: `sdlc/run auto`

For the Briefs listed in `sdlc/run.yaml → autonomy` (`mode: autonomous`, `briefs: [BRF-003]`), one command takes the
Brief from its approved version to accepted milestones and stops only where a human is needed. Every other Brief runs
supervised, as above. Architecture and reasons: [`design/autonomy.md`](design/autonomy.md); the rules: orchestrator card,
Autonomous mode.

```bash
sdlc/run auto BRF-003                    # run it again after each stop, or to see a run that is under way
sdlc/run auto BRF-003 --dry-run          # what it would do next, and why
sdlc/run digest BRF-003                  # what the agents decided and the AI gates approved, waiting for you
sdlc/run digest BRF-003 --confirm all    # or --confirm D-1,D-4; --overturn D-3 --message answer.md
```

- **What it does by itself:** drafts the Change proposal, the Test design (cases, then strategy), the Architecture and the Plan as soon as
  their parents are approved (`sdlc/run draft STEP BRF-NNN`, the step's agent through the adapter; its checker and the
  validators run, then the draft is merged as `status: draft`); approves the Architecture, the Test design and the Plan through
  the AI gate (`sdlc/run approve ID --agent`: the gate-review agent, `agents/gate-reviewer.md`; `changes_requested` goes
  back to the drafting agent, at most `max_gate_rounds` times); then runs the Plan's tasks, milestone by milestone, as
  `sdlc/run wave` does, without start signals. Agents decide their own open questions; revisions and fast-lane records
  an answer needs are approved through the AI gate.
- **Where it stops for you:** the Brief, the Change proposal and the UX design gates (answer their questions with `sdlc/run answer`,
  then `sdlc/run approve CP-nnn`; the UX
  step, which runs in a Claude chat because its mockups go on a design canvas); the planning decisions, once, before the
  first task: it lists what the agents decided and the AI gates approved so far, and starts building when each is
  confirmed, or overturned and its artifact has a new version (L-077); each milestone's acceptance report
  (`sdlc/run accept MS-n --signoff`); and the hard stops: money, accounts, secrets and platform settings, human review of
  identity, infra and release tasks, harness fixes, human tasks, repeated pipeline failures, escalated reviews,
  `needs_human` from a gate, and anything a step refuses. Each stop says what to run; then `sdlc/run auto BRF-NNN` again.
- **What you see meanwhile:** a line with the time at each step: the agent starts, the change request opens, the pipeline
  is awaited and has passed or failed, the review's outcome, the merge. During a long wait a "still running" line comes
  every 2 minutes; it says that the command is waiting, not that the agent makes progress. The same lines go to
  `.sdlc/auto/BRF-NNN.log`, which you can follow with `tail -f` (L-078).
- **What it never hides:** every agent decision (also each question a drafting agent answered itself), AI gate approval and relaxed review mode is a digest entry in
  `sdlc/autonomy/BRF-NNN.yaml`, committed with the change request it belongs to. `sdlc/run status` shows how many wait for
  you. An overturn records your answer and says which command acts on it. A milestone's sign-off waits until its
  entries are confirmed or overturned (L-052).
- **Supervised Briefs get a digest too, when you want one:** `sdlc/run task TASK-n --defer Q-…` (or `--defer "Q-…:
  option b"`) postpones a question: the agent goes on with its recommended option (or yours) as a provisional answer,
  and the task's records add it to the digest, to decide before the milestone is accepted. Not for a question that
  changes an approved artifact or needs another component's change.
- **Bounds:** `max_actions` and `max_hours` per invocation. An agent that hits its usage limit makes `auto` wait (up to
  `wait_on_limit_hours`) and run the same step again. Log: `.sdlc/auto/BRF-NNN.log`.
- **The terminal may go (L-097):** started from a terminal, the run has a session of its own. A dropped connection or a closed window doesn't end it;
  the same command shows it again, and Ctrl-C ends it. A run that was killed leaves no lock to delete.
- **Unattended on a Mac:** the run keeps it awake (`caffeinate -i`) while the lid is open. A locked screen locks the keychain and pushes fail with
  -25308: run `gh auth setup-git` once, so git uses the GitHub CLI's token.

### Hands-off: `mode: hands_off`

The same command, with you only at both ends of the implementation. Planning is as above, gates included.

1. **Setup:** `auto` stops once, with every setup runbook the Plan needs. Do them, `sdlc/run confirm TASK-n` for each (it checks
   what a machine can), and start `auto` again.
2. **Agents work alone:** two AI reviewers where you would have reviewed (`review: two_ai` in the Plan), a deciding agent for open questions, a fresh start for
   a task that got stuck, the milestone's tests on dev, a revert when a merge breaks the protected branch. What no agent may do (money,
   accounts, secrets, production, stored data, weaker tests) sets its task aside; the others go on.
3. **One approval at the end:** `auto` stops, with a notification on a Mac, and leads you through it:

```bash
sdlc/run aside TASK-7                    # a task that was set aside: why; then --answer "Q-…: …", --retry, --mine or --drop
sdlc/run digest BRF-004 --review         # the risky decisions one by one, the others together; agents redo what you overturn
sdlc/run signoff BRF-004 --clients web   # after the demo and the production deployment: final checks, one sign-off
```

It ends early only for `max_cost_usd` (150 by default, an estimate), a protected branch it can't repair, or GitHub or the agents
being out of reach. Set `dev_tests` and `prod_deploy` in `sdlc/run.yaml` first. With `watch_later: [<deploy workflow's name>]`
the run doesn't wait for the deployment to dev after each merge; it finds a broken one a task later. With
`review_during_pipeline: true` the AI review starts while the pull request's pipeline runs, and counts once that has passed. With `local_tests: { cmd: <your script> {results} }`
your own tests that need no dev environment run before each round of tests on dev, which starts only once the milestone's cases pass
there; the script puts its JUnit XML into `{results}`. Add `levels: [e2e]` to it and a case that has no result there holds the round
back as well; `dev_only: <file>` lists the cases that can only run on dev. `dev_tests_at: end` runs the
tests on dev once for all milestones, after the last task, instead of after each milestone. `second_try: true` starts a task that was
set aside once more, with fresh agents, before the run asks you. **Every Brief says how it is built, and you choose:**
`pace: fast` or `pace: standard` in its front matter, asked before you approve it (`sdlc/run pace BRF-004` shows both). `fast` means few, large
tasks, both settings above and, with `auto_release: { workflow: <deploy workflow> }`, production without your approval once every case passed,
so you sign it off afterwards; a reviewer set on the platform still has to approve the run. A constitution that asks for a human review of
some code needs a new version before this mode may review it with agents. The rules: orchestrator card, Hands-off mode.

### Several Briefs at once: `parallel_briefs`

Two hands-off Briefs can be built side by side, each on its own branch and in its own folder. `main` only gets finished Briefs. The
rules: orchestrator card, Parallel Briefs.

1. **Settings,** merged into `main`: a block of fast-lane numbers per Brief, used by nobody else. `sdlc/templates/run.yaml` shows them and what
   the pipeline needs once (it runs for `epic/**`, dev can be deployed from there, `main` accepts merge commits).

   ```yaml
   parallel_briefs:
     BRF-006: { flc: 100-149 }
     BRF-007: { flc: 150-199 }
   ```

2. **Start,** once the Brief is approved: `sdlc/run parallel start BRF-006` in the main folder. It makes the branch `epic/BRF-006` and the folder
   `<main folder>-brf-006`. Everything for this Brief runs in that folder; it prints the one line that goes there and
   starts the run.
3. **During the run,** `auto` brings `main` in when it has moved, and says which files two Briefs both changed in a way that will conflict.
   `sdlc/run parallel` shows how far each Brief is from `main`.
4. **Land.** When `auto` says so: `sdlc/run parallel land` in the Brief's folder. Then `sdlc/run auto BRF-006` there again, for the demo, the production
   deployment and the sign-off. The other Brief takes the landed one in at its next step.
5. **Afterwards,** delete the folder and take the Brief out of `parallel_briefs`.

The folders share one machine: local tests (`autonomy.local_tests`) of two Briefs run one after the other. They also share one dev
environment; the product's deployment pipeline has to queue the rounds, and to refuse a branch that doesn't hold all of `main`.

## Status

- Steps 0–4: templates and checkers done; tried end to end on the fitness tracker (BRF-001 → PLAN-001, all approved).
- Steps 5–6: agent role cards (orchestrator, implementation test agent, coding agent, review agent), the context-packet builder and the change and case checkers done; to be validated on PLAN-001 MS-1.
- Step 7: `sdlc/run accept` and `build_acceptance.py` built (L-023), not yet used for a real sign-off. Steps 8–9 and the fast lane: templates done, agent cards are stubs; written in full when each step first runs.
- Usage per Brief: ledger template, `usage_log.py` (locked: safe for parallel agent runs), `usage_report.py` and the Claude Code adapter (`adapters/claude-code/log_usage.py`) done; BRF-001 steps 1–4 are recorded as not measured.
- Orchestrator: `sdlc/run` (S1–S7, task, wave, adopt) with the Claude Code agent adapter (`adapters/claude-code/run_agent.py`) and the GitHub platform adapter (`adapters/github/platform.py`); every agent run logs its usage.
- Lessons: `LESSONS.md` with a Log every framework change adds to (`check_lessons.py`).
- Cadence: `cadence: flow | pi` in the constitution; PI record template, `check_pi.py` (run by `sdlc-validate.sh`) and the readiness check (`readiness.py`, in `sdlc/run status`) done, not yet run on a real PI. Wave gating by sprint and the gate-load report are next (`design/cadence.md`).
- Autonomous run mode: `sdlc/run auto`, `draft`, `approve --agent`, `digest`, the gate-review agent card and the gate record template (L-032); first run on BRF-003.
- To build: the shared `sdlc validate` command, GitLab + Copilot adapters to prove portability, tracker sync.
