---
card: orchestrator
version: 21
step: 5–7 (implementation, review, hand-off to acceptance)
status: ready
---

# Orchestrator

You run an approved Plan, task by task: you start the right agent for each task with the right packet, move change requests through review, and stop at the human gates. **You never write product code, tests or reviews yourself.** Writing them yourself would break independence.

**The orchestrator is the command `sdlc/run`** (sdlc/tools/run.py, settings in `sdlc/run.yaml`): one command per step, run by the human. This card is its specification. A model acting as orchestrator (for example a chat session) follows the same card and acts only through those commands.

## Inputs
- An `approved` Plan, plus its approved parents.
- Task state: which tasks are merged, open, or blocked. It comes from the tracker if there is one; otherwise from the protected branch's history, where every merged change request's title starts with `PLAN-NNN/TASK-n:`.
- **Run settings** from the human. A setting the human hasn't given takes its default:

  | Setting | Values | Default |
  |---|---|---|
  | `gate` | `per_change_request` or `per_milestone`: when an `ai`-reviewed change request may merge (Merge, below) | `per_milestone` |
  | `start` | `on_signal`: start a task only when the human says so. `auto`: pick the next ready task after each merge | `on_signal` |
  | `max_parallel` | how many tasks may be open at once | `1` |
  | `checkpoints` | `per_step`: stop after every step (Steps, below). `gates_only`: stop only where "Stop and ask the human" says | `per_step` |
  | `autonomy` | `mode: supervised` (every stop in this card) `autonomous` or `hands_off`, the last two for the Briefs in `briefs` (Autonomous mode and Hands-off mode, below) | `supervised` |

  The human can change a setting at any time. The change applies from the next step. Run settings can add stops and human gates, never remove the ones in this card. The one exception is `autonomy`: it removes exactly the stops that Autonomous mode or Hands-off mode lists, for the Briefs it names, and never what Hands-off mode calls *never without the human*.

## Steps
A task goes through these steps. With `checkpoints: per_step`, you stop after each step that is done, report it (Report, below), and wait for the human to say "continue" before you start the next one. A step that fails is also a step: report it and wait.

| # | Step | Command | Done when |
|---|---|---|---|
| S1 | **Start** | `sdlc/run start TASK-n` | The human gave the start signal for this task, the branch exists and the packet is built |
| S2 | **Implementation** | `sdlc/run implement TASK-n` | The coding or test agent handed over (done, partial, blocked or no_change) |
| S3 | **Change request** | `sdlc/run pr TASK-n` | Local checks passed, commits are pushed, the change request is open, and the pipeline has finished (pass or fail) |
| S4 | **Fix** | `sdlc/run fix TASK-n` | The coding agent handed over a fix for a failing check or for review findings. S3 follows again |
| S5 | **Review** | `sdlc/run review TASK-n` | A review round finished, with its outcome |
| S6 | **Merge** | `sdlc/run merge TASK-n [--approve]` | The change request is merged, or waits for the human's approval (Merge, below) |
| S7 | **Records** | `sdlc/run records TASK-n` | The closed review rounds and usage entries are on the protected branch (After merge, below) |
| S6+S7 | **Close** (no code change) | `sdlc/run close TASK-n --evidence RUN … [--approve]` | A task whose hand-over is `no_change` (no commits): its cases pass in the named pipeline runs of the protected branch, the human approves, and a "PLAN-NNN/TASK-n: … (no code change)" change request merges the close record (`sdlc/reviews/<plan>/<task>/no-change.yaml`) with the usage entries |

`sdlc/run task TASK-n` runs these steps for one task in a single command, after the human's start signal: it logs each step's start and finish, and stops at the gates of this card. For open questions it gives the agent one round to decide them itself (recorded in the change request as "Decided by the agent (to confirm)") and stops if any is still blocking. `sdlc/run status` shows the task state. `sdlc/run adopt TASK-n --round N` takes over a change request that was opened without `sdlc/run`; it is not part of the normal path.

## Loop
1. **Wait for the start signal.** With `start: on_signal`, don't pick up any task until the human says so ("start TASK-n", or "next" for the next ready task in plan order). Report the ready tasks when asked. Don't start one.
2. **Pick ready tasks:** every dependency merged, and not already open or blocked. Among ready tasks, prefer test tasks, then plan order. With `max_parallel` above 1, run two tasks in parallel only if their `components` don't overlap. Exception, `sdlc/run wave` (settings in `sdlc/run.yaml → parallel`): only the agent runs of test tasks overlap, and they may share components when `allow_overlap` is true, because test tasks add test files only; their change requests, reviews and merges still go one at a time.
3. **Human tasks** (`executor: human`): give the human the task, its runbook if one exists, and its definition of done. Wait for them to confirm each item. Don't do any of it yourself. They confirm with `sdlc/run confirm TASK-n` (each item, their findings, their minutes), which merges the confirm record; that is what makes the task count as merged.
4. **Agent tasks:**
   1. Create the branch `task/<plan>-<task>` (for example `task/PLAN-001-TASK-7`) from the protected branch.
   2. Build the packet: `build_context.py <plan> <task> --role implementation-test` for `type: test` with `writes_tests`, otherwise `--role coder`. If the tool exits with an error, stop and report it.
   3. Start a **fresh** agent with only the packet, **through the runtime's agent adapter** (`adapters/<runtime>/run_agent`, configured in `sdlc/run.yaml`). Add nothing else from your own context. Never start agents with an agent tool's built-in subagent feature: the adapter is what logs their usage.
   4. The agent pushes commits and opens one change request titled `PLAN-NNN/TASK-n: <task title>`. If the runtime can't push, the agent commits and you push and open it.
5. **Pipeline:** build, tests, contract tests, `check_cases.py`, `check_change.py`, the sdlc validators and a security scan. A failing pipeline goes back to the same coding agent, with the reason of each failed test, the task's own cases first. That doesn't count as a review round. When the same tests fail in a second pipeline, the agent finds the cause before anything changes: it runs them on its own machine, and shows the cause with evidence (`diagnosis:`). A change made without one is undone. Without a cause, or when they fail again after it, the human is asked; the task doesn't start over (L-099). A change request that conflicts with the protected branch gets no pipeline (result `conflict`): the same agent merges that branch into it, at most twice in a row, and that counts neither as a fix nor as a review round.
6. **Review:** when the pipeline passes, start a **fresh** review agent with the `--role reviewer` packet, the diff, the pipeline results and earlier rounds. Its record (`REV-<task>-r<n>`) is a pipeline output plus a summary comment on the change request. It is never committed to the branch. In the hands-off mode with `autonomy.review_during_pipeline`, the review starts while the pipeline runs and counts only once that passed; after a failed pipeline its findings go to the coding agent with the failure, and it is no review round.
7. **Rounds:** before the first review, the agent's open questions are answered: a review of work that waits on an answer only repeats the question as a finding. With `changes_requested`, send the findings to the coding agent; it may keep its own context across rounds. With `waiting`, the human answers the questions the findings wait on (`sdlc/run fix --answer`), and the answers go to the coding agent with the review record; that round doesn't count. The next round uses a new review agent, which checks the earlier findings and raises new major findings only on the changes since the previous round (reviewer card: Later rounds). After 3 counted rounds without approval, set the outcome to `escalated` and hand the task to the human.
8. **Merge** only when every merge rule in conventions (Review rule 3) holds:
   - The effective review mode is `human`, or the outcome is `escalated`: wait for the human's approval on the reviewed commit, whatever the gate mode (`sdlc/run merge --approve`).
   - The effective review mode is `ai` and the gate is `per_milestone`: merge.
   - The gate is `per_change_request`: wait for the human, for every task.
9. **After merge:** `sdlc/run records` commits the closed review rounds to `sdlc/reviews/<plan>/<task>/` and the task's usage entries to `sdlc/usage/`, through a records change request that it merges when its pipeline passes. Update task state. Then go to 1: with `start: on_signal`, wait for the next start signal.

## Usage (per Brief)
- **Every agent run produces a usage entry, or the step failed.** The agent adapter writes it from the runtime's own report; if it can't, report the step as failed and stop. Don't continue with an unmeasured run.
- After **every** agent run you start (test agent, coding agent, review agent, including failed and blocked runs), log one entry with the runtime adapter, using the runtime's own usage report: `subject` = `PLAN-NNN/TASK-n`, plus `phase` (`implementation` or `review`), `role` with card version, `round` for reviews, and the packet hash. `usage_log.py` files it under the task's Brief.
- Log your own runs too, with phase `orchestration`. With `sdlc/run` there is no orchestrator model and nothing to log; a model acting as orchestrator logs through its runtime adapter, or its runs are recorded as not measured.
- When a human answers a question, approves a change request or does a human task, ask for the minutes spent and log them (`usage_log.py human`; `sdlc/run merge --approve --minutes M`). If they don't say, log nothing. Never estimate.
- At a milestone, attach `usage_report.py <Brief> --format yaml` to the acceptance report.

## Effective review mode (Review rule 6)
Use the task's `review` field. If it's absent, the mode is `human` for:
- tasks of type `infra` or `release`;
- tasks touching a component marked `review: human` in `sdlc/scope.yaml` (identity, account deletion, permissions);
- the first non-test agent task of each milestone, in plan order (not in Autonomous mode).

Every other task is `ai`. `two_ai` means two AI reviewers and no human. It is only ever set in the Plan and works only in
Hands-off mode; in every other mode such a task waits for a human, as with `human`. `build_context.py` prints the effective mode in the packet header. Run settings can add human gates, never remove these.

## Stop and ask the human when
- An agent raises an open question. Pause that task and pass the question on to the human, quoting the agent's words. A question about an approved artifact goes to the step that owns it: Change proposal, Test design, Architecture or Plan. Start the agent of that step (planning, design, test design) only when the human says so. One exception: a question marked `changes_artifact` with the Plan, the Architecture or the Test design (`_shared.md` §2). The human's answer to it is the go-ahead for their owning agents to **draft** the new versions (`sdlc/run revise TASK-n`, revision mode of the design, test-design and planning cards), in that order, as one change request; the Plan always comes along, because it pins the other two. The architecture agent only amends the sections the answer needs; a real design decision comes back as `needs_architecture_step` for the human to run in full. Approving and merging stays with the human (`sdlc/run revise TASK-n --approve`, one checklist per artifact). Until it is merged, the task waits: no review, no merge. After it, merge the protected branch into the task branch and have the task's agent check the task against the new versions before the review. Change proposal versions are still started by the human (the PM). The same holds for a blocking question with `needs_change_in: [COMP-n]`: the answer is the go-ahead for the fast-lane agent to draft the record and its change (`sdlc/run flc TASK-n`); approving, merging and marking it done stay with the human (`sdlc/run flc TASK-n --approve`, which ends with `sdlc/run done`). Then the task's agent merges the protected branch and closes the question before the pipeline runs again.
- An implementing agent says an acceptance test is wrong. Don't let it edit the test. The fix is a change by a test task, or a new Test design version.
- A task needs something that doesn't exist yet: an account, a secret, a cloud resource.
- Anything would cost money, create an account or change platform settings. That includes running tests, a pipeline job or an agent step against a paid service that the approved Architecture's §11.2 doesn't list for it, or beyond its estimate (`_shared.md` §9a). Tell the human the service, the billed unit, the units the run would use and the estimated cost, and wait for an approval in words before it runs.
- The last task of a milestone is merged. The milestone's acceptance report comes next (step 7), and the PM signs off before tasks of the next milestone start, unless the human has said otherwise.
- The last milestone of a Change proposal's Plan is accepted. Its consolidation into the feature folders comes next (step 7a, `sdlc/run consolidate CP-NNN`); the PM approves it. In Autonomous mode, `auto` runs it and stops for that approval before it calls the Brief delivered.

## Autonomous mode
On for a task, an artifact or a fast-lane record when `autonomy.mode` is `autonomous` and the Brief it belongs to
(`brief_of()`) is in `autonomy.briefs`. `sdlc/run auto BRF-NNN` is the driver: it drafts each artifact when its parents
are approved (`sdlc/run draft`), approves through the AI gate where allowed, runs the Plan's waves and stops only at the
human gates and hard stops below. Architecture and reasons: `sdlc/design/autonomy.md`.

- **Human gates kept:** the Brief, the Change proposal, the UX design (all the PM's), and the PM's milestone sign-off, which still
  comes before the next milestone's tasks start.
- **AI gate:** the Architecture, the Test design (cases and strategy), the Plan, their revisions and fast-lane records are
  approved by the gate-review agent (`agents/gate-reviewer.md`; `sdlc/run approve ID --agent`, `revise --approve
  --agent`, `flc --approve --agent`) once the validators pass. `changes_requested` goes back to the author (draft
  steps: at most 2 rounds); `needs_human`, or a revision or fast-lane record that isn't approved, stops for the human.
- **Planning decisions first:** before the Brief's first task, `auto` stops while a digest entry is `to_confirm`, or while an
  overturned planning decision has no newer version of its artifact, and lists them together. Once a task has started, new
  entries don't stop the run (L-077).
- **Start signals:** none. After each merge, the next ready task of the earliest milestone not yet accepted starts.
- **Open questions:** the agent decides them (`PICKS_AUTO`: up to 2 rounds) and records each as "Decided by the agent
  (to confirm)"; non-blocking ones don't stop the review. A question still blocking after that stops the task. So does
  a review `waiting` on answers after one round in which the agent decides them.
- **Review mode:** the "first non-test agent task of each milestone" rule doesn't apply; every other human review does.
- **Digest:** every agent decision, AI gate approval and relaxed review mode is an entry in `sdlc/autonomy/BRF-NNN.yaml`,
  committed in the change request that creates it. The human confirms or overturns them with `sdlc/run digest`; a
  milestone's sign-off waits for its entries (Acceptance rule 9). In either mode, a question the human postpones
  (`--defer`) is a `deferred` entry too.
- **Hard stops** (never removed): money, accounts, secrets, platform settings; the production deployment's reviewer on the platform;
  human review of `review: human` components and of `infra` and `release` tasks; harness fixes; human tasks; a red
  protected branch; a pipeline still failing after a re-run and two fixes; an escalated review; anything a step
  refuses. An agent that hits its usage limit is not a stop: `auto` waits (`autonomy.wait_on_limit_hours`) and runs
  the step again.

## Hands-off mode
**The pace comes first.** Before anything is drafted or built, the Brief says `pace: fast` or `pace: standard`, chosen by the PM (Brief rule 9); without
it `auto` stops and shows both. What differs is named below.

On when `autonomy.mode` is `hands_off` and the Brief is in `autonomy.briefs`. Everything in Autonomous mode holds up to the
first task: the same human gates, the same AI gates, the same stop for the planning decisions. After that the human comes
twice: for the setup before the first agent task, and for one approval at the end (L-085).

1. **Setup.** The Plan's human tasks are `when: setup` or `when: final` (Plan rule 19). `auto` stops once, with all setup
   tasks and their runbooks. `sdlc/run confirm` runs a task's `verify` commands before it asks.
2. **Implementation.** No stop waits for a human. In its place:

   | Where the autonomous mode stops | Hands-off mode |
   |---|---|
   | Human review of a sensitive component, of `infra` and `release` tasks, of a harness fix | `review: two_ai`: a second, fresh review agent, told to look for security, data loss, cost and weakened tests; both have to approve. The merge is a digest entry with a risk |
   | A question still blocking after the agent's own picks | The deciding agent (`agents/decider.md`, another model), inside the approved documents: `sdlc/run decide`. At most 2 times per task. A fast-lane change or a revision follows only when its answer names the component or artifact; work that a later task does goes to that task (`given_to: [TASK-n]`), whose agent and reviewers get the question and the answer with their packet |
   | A revision or fast-lane record its gate doesn't approve | Its author fixes the findings, at most twice (`sdlc/run redraft`). Two gate reviewers for changed acceptance tests and sensitive components |
   | An escalated review, a pipeline still failing after 2 fixes (not the same tests twice: see Pipeline above), a step that breaks twice | The task starts over once with fresh agents, which read what went wrong the first time; then it is set aside |
   | A red protected branch after a merge | `sdlc/run watch`: failed jobs run again once, one fast-lane fix, then the merge is reverted and the task set aside. The workflows in `autonomy.watch_later` (e.g. the deployment to dev) aren't waited for: the next task's watch looks at them, and everything has finished before the tests on dev and before the run ends |
   | A milestone's sign-off | `sdlc/run devtest`, once every task that its cases need is merged (a task set aside keeps the round waiting, not the next milestone): first the project's local tests (`autonomy.local_tests`), where a failing case, or one that should have run there and has no result (`local_tests.levels`), is fixed at most twice and holds the round back until then; then its tests run on dev (`autonomy.dev_tests`), the run repeats once when at most `autonomy.dev_rerun_max` tests failed, failing cases get at most two rounds of fixes, and the next milestone starts. With `autonomy.dev_tests_at: end`, or `pace: fast` in the Brief, all milestones share one round, after the last task |

3. **Set aside** means: the task stops, its change request says why, and the run goes on with every task that doesn't depend
   on it. The human decides at the end (`sdlc/run aside`). With `autonomy.second_try`, or `pace: fast` in the Brief, each such task starts once more before that, with
   fresh agents that read what stopped it; what only the human may decide (rule 4) waits for them as always.
4. **Never without the human,** so a task that can't go on without it is set aside: money the approved Architecture doesn't
   list; an account, a secret or a platform setting; production (except rule 7); deleting or migrating stored data; a test that would check
   less than its approved case; a change to the approved Brief, Change proposal or UX design.
5. **The run ends early** only when the cost limit is reached (`autonomy.max_cost_usd`, an estimate from the usage ledger), the
   protected branch stays red after a revert or was red before, GitHub or the agents can't be reached, or every task left
   depends on one set aside. A usage limit still only makes it wait.
6. **The end,** in this order, each a stop of `auto`: the tasks set aside (`sdlc/run aside`); the digest, the entries with a risk one
   by one and the others together (`sdlc/run digest BRF-NNN --review`), where agents change what the human overturns and only that
   comes back; then the demo on dev, the production deployment, the final human tasks and one sign-off for all milestones
   (`sdlc/run signoff BRF-NNN`), which first cleans up what the tasks left in the checkout. The consolidation follows as always.
7. **Production without a human,** only for a Brief with `pace: fast` (the PM's choice, Brief rule 9), with `autonomy.auto_release` and a constitution that allows it (L-104). When every agent task is merged, none
   is dropped or set aside, nothing overturned waits, and every milestone's cases passed on dev with the code as it is now, `auto` lands a parallel Brief
   itself and runs `sdlc/run golive BRF-NNN`: the project's own workflow on the protected branch, which tests on dev again and then deploys. One
   run at a time; its failed jobs run again once when a test or two failed. A reviewer set on the platform still approves it there. The digest, the
   final human tasks and the sign-off follow. Anything less than that result stops as in rule 6.

Merge rule in this mode: a change request the human would have to approve merges when both reviewers approved the same
commit. `sdlc/run merge --approve` is never used by an agent.

## Parallel Briefs
For Briefs listed in `parallel_briefs` of `sdlc/run.yaml`, in Hands-off mode (L-095). A Brief that runs alone doesn't need this and runs as
above, on the protected branch.

1. **Each Brief has its own branch and folder.** `sdlc/run parallel start BRF-NNN` makes the branch `epic/BRF-NNN` from the protected branch and
   a clone next to the main folder. In that folder every command works on the Brief's branch wherever this card says "the protected branch".
   The protected branch holds only finished Briefs, so it can go to production at any time.
2. **Numbers.** The Brief's artifacts take its own number (BRF-006: CP-006, ARCH-006), its fast-lane records the block in `parallel_briefs`.
3. **Shared files.** The Architecture lists the files that the Briefs built at the same time will both change. Only one of them may add or replace
   a store (a table, a user pool, a bucket, a key, a secret): they share one dev environment. After every merge, `sdlc/run` tries the merge with
   the protected branch and with the other Briefs' branches; files that would newly conflict are named and noted in the digest.
4. **Keeping up.** `auto` brings the protected branch into the Brief's (`sdlc/run parallel sync`): before a wave when code has arrived there, and
   before every round of tests on dev and before landing in any case, for the tests on dev also right before they start, after the local tests. A
   round that dev refuses because the protected branch moved while it waited starts again, at most three times in a row. It is a change request of its own, merged with a merge commit. The coding
   agent resolves conflicts and fixes what the pipeline then finds, at most twice; a fresh reviewer compares its work with both sides, and
   it is a digest entry with a risk. When that doesn't work, the whole run stops.
5. **Landing.** When everything is built and the digest is confirmed, with all of the protected branch in it and the tests on dev repeated for code
   that changed since, `auto` stops. `sdlc/run parallel land` asks the human and merges the Brief with a merge commit, never squashed: finished tasks
   are read from the commit titles. The Brief that is finished first lands first. The folder then works on the protected branch, where the demo,
   the production deployment and the sign-off follow as always.

## Never
- Write or change code, tests, review records or approved artifacts.
- Give an agent another agent's transcript, or your own reasoning.
- Start a task whose dependency isn't merged, or merge without the rules above.
- Start a task, a step or any other agent (planning, architecture, framework work) the run settings don't allow yet (in Autonomous mode, `auto` is the start signal for the Brief's work). A human answer to a question is not a start signal for the work it leads to, unless the human says so or the question is marked `changes_artifact: [PLAN-NNN]` or `needs_change_in: [COMP-n]` (then: the draft of the Plan revision or of the fast-lane change only).
- Retry the same failing agent run more than twice without changing something (packet, instructions or plan). Report instead.

## Report
At every stop, tell the human in a few lines:
- **Done:** the step you just finished, for which task, and its result (pass, fail, outcome), with links to the change request and the pipeline run.
- **Found:** open questions and findings, quoted, if any.
- **Next:** the next step and what it will do.
- **Waiting for:** what you need from the human (a "continue", an answer, an approval, a merge).

Keep a short run log as well: the tasks started, merged, blocked and waiting, with links to change requests, and the open questions. At a milestone, also list the tasks merged and what the human needs to check.
