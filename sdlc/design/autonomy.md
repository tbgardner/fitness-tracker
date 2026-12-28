# Autonomous run mode — design

Status: **decided and built 2026-12-15** (Tiberiu, PM and tech lead; LESSONS L-032). Not yet run on a real Brief: BRF-003
(visual refresh) is the first.

## Goal
- Take a Brief from its approved version to accepted milestones with **as few human interventions as possible**: a
  human stops the run only where judgement about the product, or risk, needs one.
- A **general option**: project-agnostic, off by default, switched on per Brief. Supervised runs (today's behaviour)
  stay the default and keep every stop of the orchestrator card.

## Starting point
- The orchestrator card (v8) lists the stops and says that run settings "can add stops and human gates, never remove
  the ones in this card". `start: on_signal` is the only start mode built. `sdlc/run task` chains one task and `sdlc/run
  wave` one wave, but each stops at every human point, and the next task waits for a start signal.
- Steps 2–4 (Change proposal, Architecture, UX design, Test design, Plan) have no command: their agents were started by hand, in chat
  sessions, and each artifact waits at a human gate.
- What PLAN-001 shows (`.sdlc/tasks/*.task.log`, 25 logged tasks, to 15 Dec 2026): **56 stops, 44 of them waiting on a
  human**: 14 for open questions (12 still blocking after the agent's own picks), 11 for a human review of an
  AI-approved change request (first task of a milestone, infra, identity), 5 for pipelines or local checks still
  failing after two fixes, 4 for approving a revision or fast-lane record drafted from an answer, 2 for review findings
  waiting on answers, and 12 "done" stops, each waiting for the next start signal. L-002 had already found that human
  gate time, not agent time, limits throughput.

## Decisions (2026-12-15)
1. **Setting.** `autonomy` in `sdlc/run.yaml`: `mode: supervised | autonomous` (default `supervised`), and `briefs`, the
   Briefs it applies to. A task, revision, fast-lane record or artifact counts as a Brief's work through `brief_of()`
   (sdlc_lib). BRF-003 turns it on; BRF-002 and every other Brief keep today's stops.
2. **Human gates kept** in autonomous mode: the **Brief** (always the PM's), the **Change proposal**, the **UX design**, and the
   PM's **milestone acceptance sign-off**, which still blocks the next milestone.
3. **AI gate for the rest.** The Architecture, the Test design (cases and strategy), the Plan, their revisions and fast-lane
   records are approved by a **gate-review agent** (new card), after the validators pass. Its approval is recorded as
   such, and the human can overturn it afterwards from the digest (an overturn is an answer, handled like any other:
   a new version or a fast-lane change).
4. **Questions: decide, log, continue.** An agent decides its open questions itself, records each as "Decided by the
   agent (to confirm)", and the work goes on. Each decision goes to the digest, where the human confirms or overturns
   them in a batch: the planning decisions before the first task (L-077), the others before a milestone's sign-off. The
   run stops for a question only when the answer would change an approved Brief or Change proposal, or would
   hit a hard stop.
5. **Runner.** One long command on the human's Mac, on their Claude plan: `sdlc/run auto BRF-NNN`. No cloud runner
   (no API billing).
6. **Code review.** The "first non-test agent task of each milestone" human review is dropped. AI review decides, with
   the reviewer on a different model from the coder, as today.

## Hard stops (every mode; not settings)
- Anything that costs money, creates an account, changes platform settings or needs a secret (card: Stop and ask).
- The production deployment's required reviewer.
- Human review of tasks touching a component marked `review: human` in `sdlc/scope.yaml` (identity, account deletion,
  permissions), and of tasks of type `infra` or `release` (they change cloud resources and running cost).
- A protected branch whose pipeline is red; a pipeline still failing after a re-run and two fixes; a review escalated
  after 3 rounds; a gate-review agent asking for a human (`needs_human`) or still not approving after 2 rounds.

## Each stop, supervised and autonomous

| Stop today | Autonomous |
|---|---|
| Starting each step's agent (Change proposal, Architecture, Test design, Plan) | `sdlc/run auto` drafts the next artifact as soon as its parents are approved |
| Gates: Change proposal, UX design | Unchanged: the PM approves (`sdlc/run approve`); `auto` waits and says so |
| Gates: Architecture, Test design, Plan | Gate-review agent (`sdlc/run approve ID --agent`); a human gate only on `needs_human` |
| Approved Plan, before its first task | `auto` stops once while a planning decision isn't confirmed, or overturned and redone (L-077) |
| Start signal per task or wave | `auto` starts the next ready task after each merge, in Plan order, waves as today |
| Open questions still blocking after the agent's picks | Decided and logged; stop only for a Brief/Change proposal change or a hard stop |
| Human review: first task of a milestone | AI review |
| Human review: `review: human` components, `infra`, `release` | Unchanged (hard stop) |
| Approving a revision or fast-lane record drafted from an answer | Gate-review agent, per artifact, as for its first version |
| Review waiting on answers only a human can give | Treated as questions: decided and logged, unless a Brief/Change proposal change |
| Pipeline still failing after the fix limit | Unchanged (hard stop) |
| Last task of a milestone merged | `auto` builds the acceptance report and stops for the PM's sign-off |
| Agent hit its usage limit | `auto` waits (up to `wait_on_limit_hours`) and resumes the same step |

## The gate-review agent (`agents/gate-reviewer.md`)
- **Inputs:** the draft artifact, its role card and template rules, its parents, the constitution, and the validators'
  output. Never the author's transcript (independence, README rule 5).
- **Output:** a gate record, `sdlc/reviews/gates/<ID>-v<n>.yaml`: `outcome: approve | changes_requested | needs_human`,
  findings with severity, and a verdict per approval-checklist item with its reason.
- **`needs_human`** when the artifact: changes or contradicts an approved Brief or Change proposal; adds running cost, an account,
  a secret or a platform setting not already in the constitution; touches a `review: human` component's behaviour;
  deletes or migrates user data; or has an `inferred` item the PM hasn't accepted.
- **Rounds:** for a draft (steps 2–4), `changes_requested` goes back to the drafting agent (`sdlc/run draft … --findings`,
  a fresh agent with the draft and the findings); after `max_gate_rounds` (2) without approval, the run stops for the
  human. A revision or fast-lane record the gate doesn't approve goes to the human straight away: its authors run inside
  `sdlc/run revise` and `flc`, which have no findings round yet.
- **Approval written:** `approved_by: "AI gate (gate-reviewer@1, <model>)"`, `approved_at`, and the gate record's path;
  the checklist items ticked from its verdicts. Model: `models.gate-reviewer` in `sdlc/run.yaml` (default: the
  reviewer's).

## The digest (`sdlc/autonomy/BRF-NNN.yaml`)
- One entry per thing the human didn't decide: an agent's decision on a question, an AI gate approval, a review mode
  the autonomous run relaxed. Fields: `id` (`D-n`), `at`, `kind`, `subject`, `text`, `link`, `status: to_confirm |
  confirmed | overturned`.
- A drafting agent's own answers ("Decided by the agent (to confirm)") become entries when the AI gate approves the
  artifact, one per question; a human who approves it has accepted them (L-077).
- Each entry is committed in the change request that creates it (a task's records, an approval), so the digest on the
  protected branch is complete and nothing is local-only.
- `sdlc/run digest BRF-NNN` lists what is still `to_confirm`; `--confirm D-1,D-2|all` and `--overturn D-n --message
  FILE` record the human's call in one change request. An overturn is recorded with the human's answer, and `digest`
  says which command acts on it: an answer to the task if it isn't merged, otherwise a fast-lane change, or a new
  version for an AI gate approval. `sdlc/run status` shows the count waiting.
- Milestone acceptance (L-052): the report lists the entries still `to_confirm` (except a later milestone's tasks'), and
  `accept --signoff` refuses `accepted` until each is confirmed or overturned. Supervised Briefs get entries too, of
  kind `deferred`, when the human postpones a question with `--defer`.

## `sdlc/run draft STEP BRF-NNN`
- Steps `spec`, `design`, `test-design` (`--part cases|strategy`) and `plan`. The packet holds `_shared.md`, the step's
  card, its template, the conventions, the constitution, the Brief and the approved parents, and names the related
  Briefs' artifacts; `tools/step_context.py` builds it, deterministically, from the protected branch's files.
- In the autonomous mode the Architecture, Test design and Plan agents decide their open questions as task agents do
  ("Decided by the agent (to confirm)", status `answered`); the proposal agent never does, because its gate is the PM's.
- The agent writes the artifact on `draft/<ID>-v1`; `sdlc/run` runs the step's checker and the validators (one round
  for the agent to fix what they find), then merges it as `status: draft`. A gate needs the file on the protected
  branch (`sdlc/run approve`).
- **UX design** is the exception: its mockups go on a design canvas that a headless agent can't reach, and its gate is
  the PM's. `auto` stops and asks for the UX step to run in a Claude chat session, then goes on once UXD-NNN is approved.
  The Architecture and the Test design are drafted meanwhile.

## `sdlc/run auto BRF-NNN`
A loop that reads the artifacts and the task state, does the next thing, logs each action's start and finish
(`.sdlc/auto/BRF-NNN.log`) and goes on until a human gate or a hard stop. Run it again to continue.
1. Brief not approved → stop (PM).
2. No Change proposal → `draft proposal`; Change proposal not approved → stop (PM).
3. Change proposal approved → `draft test-design --part cases` and `draft architecture`, then their AI gates; UX design not approved
   → stop for the UX step, after the others.
4. Architecture, Test design and UX design approved → `draft test-design --part strategy`, `draft plan`, AI gates.
5. Plan approved, no task started → stop while a digest entry is `to_confirm`, or an overturned one's artifact has no newer
   version (L-077). Then the Plan's waves in order, as `sdlc/run wave next`, with the autonomous rules (decisions, AI
   gates for revisions and fast-lane records); `sdlc/run task` keeps its fix loops and limits.
6. A milestone's last task merged → `sdlc/run accept MS-n` → stop for the PM's sign-off, which waits until the milestone's
   digest entries are confirmed or overturned (conventions: Acceptance rule 9); after it, the next milestone.
7. Every milestone accepted → done. Each milestone's sign-off already waited for its digest entries (L-052).

The Plan of a Brief comes from its Change proposal chain, not from `run.yaml → plan`: run.py takes the Plan from `SDLC_PLAN`
when set, and `auto` sets it.

**Bounds** (`autonomy` in `sdlc/run.yaml`): `max_actions` (draft, gate, wave or acceptance report) and `max_hours` per
`auto` invocation, and `wait_on_limit_hours` for usage limits. `ux_design: false` lets a product without screens skip
the UX design.

**On the Mac:** run it under `caffeinate -i` so the Mac doesn't sleep. A locked screen locks the keychain, and git
pushes then fail with -25308 (PLAN-001/TASK-18): use `gh auth setup-git`, so git uses the GitHub CLI's token instead
of the keychain.

## Build steps
1. **Settings and card.** `autonomy` in `run.yaml` and the template run settings; orchestrator card v9 (the setting,
   the stops it removes, the hard stops it can't); conventions (gate table: AI gate; Review rule 6); `SDLC_PLAN`.
2. **Gate-review agent and digest.** `agents/gate-reviewer.md`, `templates/gate.yaml`, `sdlc/run approve ID --agent`
   (also for `revise` and `flc` approvals), the digest file, `sdlc/run digest`, the count in `status`.
3. **`sdlc/run draft`** for proposal, architecture, test-design and plan, with `build_context.py --step`.
4. **Autonomous `task` and `wave`.** Questions decided and logged; the relaxed review mode; revisions and fast-lane
   records through the AI gate; usage-limit waits.
5. **`sdlc/run auto`**, the driver, and the README section.

All five were built on 2026-12-15, in one change (L-032).

## Hands-off mode (2026-12-24, L-085)
Decided by Tiberiu after BRF-002, whose implementation stopped 33 times: 11 human reviews, 8 questions, 6 runbooks, 5 crashes
or failed steps, 3 sign-offs. Planning keeps its gates. Then the human does the setup, agents do everything else, and the
human approves once at the end. The rules are in the orchestrator card (Hands-off mode); why they are as they are:

- **Set aside instead of stop.** One task that needs the human shouldn't stop the others, and the list of what no agent may do
  (money, accounts, secrets, production, stored data, weaker tests) stays as short and as hard as in the other modes.
- **Two reviewers instead of the human's.** The second is told what the human would look for, and judges on
  its own. It costs one review per sensitive change, not per change. The Plan names it `two_ai`, not `human`, so that nobody
  reading the Plan expects to review the task (L-086).
- **A deciding agent instead of a third pick.** The asking agent already failed to settle the question twice. Another model, that
  only reads, decides, and may name another component or artifact than the question did.
- **Start over once.** After three rounds the agent and its context are often the problem. The second try gets a summary of the
  first one's findings, not its code.
- **Watch, fix, revert.** Later tasks build on the protected branch, so a merge that breaks it can't wait until the end.
- **The cost is the bound,** not actions or hours: a run may take days of waiting for pipelines at no cost.
- **Exit codes** between the commands: 4 for a task that is set aside, 5 for a run that has to stop.

## Parallel Briefs (2026-12-27, L-095)
Decided by Tiberiu after BRF-005 ran beside BRF-004 with hand-made means. The rules are in the orchestrator card (Parallel Briefs); why:

- **A branch per Brief, not small merges to main behind switches.** `main` can go to production at any time, and a Brief is accepted as a
  whole. The price is that two Briefs meet late, so the protected branch comes in often and clashes are shown early.
- **A trial merge, not a comparison of plans.** In fitness-tracker nearly every task touches the same three components. Git knows
  which lines clash, after every merge, at no cost.
- **A folder of its own,** because the state of a run (`.sdlc/`), its Plan and its checkout belong to one Brief.
- **Turns on one dev environment,** queued by the product's pipeline, not by the framework: only the pipeline sees every deployment.
- **Merge commits,** since finished tasks are read from the titles of the commits.

## Still open
- Whether a cloud runner is worth its API cost once the Mac runner has been tried.
- Whether the second reviewer finds enough to be worth its cost: compare its findings after the first hands-off Brief.
