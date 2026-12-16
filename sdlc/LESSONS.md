# Lessons learned — AI SDLC framework

What running the framework has taught us, and how the framework changed because of it. It starts with BRF-001 →
PLAN-001 on the fitness tracker. Numbers in brackets are the change requests where each fix landed.

**How this file is kept** (sdlc/README.md: Improving the framework):
- Every change request that changes the framework (conventions, templates, tools, agent cards, `sdlc/run`,
  adapters) adds an entry to the **Log** at the end. A change with nothing to learn from (a typo, a rename, a
  wording fix) instead has a commit whose message includes the line `Lesson: none — <reason>`.
  `check_lessons.py` checks this in the pipeline.
- The **themed sections** are the curated summary. When more than 10 Log entries aren't cited in them yet, fold
  those entries in: add or reword a bullet, cite its L-IDs, and update *The short version*. The checker warns
  when it's time. Log entries are never deleted or rewritten.

## The short version

1. **Open questions cost the most.** Tasks with no questions took 15–30 minutes. Tasks with questions took
   hours. Most of the later framework work is about asking earlier, answering once and sending each answer to
   the right place.
2. **Build the test harness before the tests.** 7 of the first 8 fast-lane changes fixed test harness or
   tooling, not product code.
3. **Review loops only converge with rules.** At first, 6 of 12 reviewed tasks escalated after 3 rounds.
4. **Check agent output with code.** That includes the review outcome, open questions and context entries.
   Each time we relied on prose or on a self-reported status, it broke.
5. **Start with tight control, then loosen it.** Stopping after every step showed us where things go wrong.
   After that we moved to one command per task, then one per wave.
6. **Record lessons as they happen, and log usage from day one.** Steps 1–4 (intake to planning) were never
   measured, and the first lessons list had to be rebuilt from 220 commits (L-001).

---

## 1. Determinism comes from artifacts and checkers, not from the model

- **Each field a tool reads needs a checker that validates the same format.** TASK-17 stopped at S1 because
  four context entries used forms `build_context.py` couldn't resolve, and no validator caught them. Both tools
  now share one definition (`sdlc_lib.CONTEXT_FORMS`). (#114)
- **Read agent reports from structured fields, not prose.** Detecting open questions broke three times:
  `status: open` written another way (#95), "waiting to be resolved" read as open (#147), and a suggested
  `--answer` command read as the question (#196). The fix: the entry's own `status` decides. Before shipping a
  parser change, replay it on every report on hand.
- **Don't merge on the reviewer's own verdict.** `sdlc/run review` now checks the review record against the
  reviewer card's rules and keeps the stricter outcome. Across the 35 records at the time, 5 had YAML that
  didn't parse and 1 gave verdicts only in comments. (#155)
- **A check that ran zero tests has failed.** The dev-pool-pins job passed with "0 tests": Gradle reported
  NO-SOURCE and exited 0. (#125)
- **Conventions have to fit the language.** Kotlin method names can't contain dots, so `tc_4_4_1` now counts
  as `TC-4.4.1`. (#10)

## 2. Control vs. throughput: find the right size of step

- **What we tried, in order:** orchestrator v3 (start on your signal, one task at a time, stop after every
  step) (#11) → `sdlc/run task`, one command per task, where the agent decides its own open questions for one
  round (#25) → `sdlc/run wave`, one signal per Plan wave, with only test-writing agents in parallel (#56).
- **Run in parallel only what can't collide.** Test agents each work in their own worktree. Change requests,
  pipelines, reviews and merges stay serial, so the human can follow what's happening. Parallel agent runs
  need a locked usage ledger. (#56)
- **Park a blocked task instead of stopping the wave.** A task waiting on another component's change or on a
  Plan revision is skipped, and the wave goes on. (#57, #204)
- **Approve per milestone, not per change.** Per-change approvals took too much human time for what they
  caught.
- **Say when a stop will repeat.** TASK-20 stopped 7 times on the same report. The command now says that
  running it again won't change anything, and what to do instead. (#152)
- **Make the human's reply a single command.** `sdlc/run task TASK-n --answer "Q-…: …"` answers and
  continues. (#74, #176)
- **`partial` with no question shouldn't stop the task.** A check the agent can't run locally (no Android
  SDK, for example) cost a wasted picks round, about $1 each time. The pipeline and the review judge what's
  missing. (#83)

## 3. Questions: ask early, answer once, send the answer everywhere it's needed

- **Ask every question in the first hand-over,** after running every test level the agent can reach.
  TASK-29 had 7 questions, 2 fast-lane changes and 4 review rounds. (#149)
- **Standing answers (SA-1…SA-7)** cover questions that come back in every product, such as a missing screen
  label, an unmapped error, a value a later task provides, or code in someone else's component. The agent
  applies them and lists them for confirmation. The constitution's §8 can add to or override them. (#149)
- **Put recurring gaps into the upstream template.** Missing screen labels came back in five tasks, and
  reviews flagged each guess. The Design now has a required §3.2 Screen texts section whenever there are UI
  components. (#89, #149)
- **Answers must reach the reviewer, not just the agent.** At first, answers lived only in a local file, and
  the change request description was written once from the first hand-over. TASK-14 spent three review
  rounds on findings nobody could fix. Now answers are posted on the change request, and answers given before
  it exists are kept and posted later. (#63, #196)
- **Automate answers that change an upstream artifact.** PLAN-001 v5 to v25 were mostly revised by hand.
  Agents now mark such questions (`changes_artifact`, `needs_change_in`). `sdlc/run revise` and
  `sdlc/run flc` draft the new version, and approval stays with the human. (#54, #204)
- **Let the human's diagnosis reach the agent.** After the automatic fixes failed, nothing could reach the
  agent with a diagnosis; `fix --message` now can. Also send the agent the failing test's message and stack
  trace, not just the last lines of the log. TASK-46 guessed twice without them. (#214, #215)

## 4. Review: make rounds converge

- **No review while questions are still open.** Add a `waiting` outcome that doesn't count toward the 3-round
  limit for findings that wait on someone else. In later rounds, raise new major findings only on what
  changed since the previous round. (#88)
- **Re-review on its own** once an artifact a review waits on gets a newer approved version, whether Plan or
  Design. (#184, #216)
- **Use a different model to review than to write.** Pin full model IDs so a new release doesn't silently
  change what runs. (#51)
- **Results to 9 Dec 2026:** of 39 reviewed tasks, 13 merged after 1 round, 14 after 2, 8 after 3 and 4
  after 4.

## 5. The test harness is a deliverable

- **Harness first (Plan rule 14).** Each test level above unit gets a `harness_for` task that proves the
  harness with a smoke test. Levels that only run against a deployed environment get a local stand-in. (#149)
- **Allow harness fixes, within limits.** A coding agent may fix support code under `acceptance_support`, but
  never a test, its data or its assertions. The merge needs the human's approval. (#149)
- **Plan testability hooks in the Design:** an injectable clock and time zone (FLC-003), real clocks for
  integration and e2e tests (TST-001 v5), and an Android module that can end the app's process from outside it
  (FLC-002).

## 6. Git and platform mechanics

- **Agents must never rewrite pushed commits.** A rebase made the next push fail. They add commits on top,
  and merge the protected branch when they need something new. (#94)
- **Rule changes don't reach agents already running.** A resumed session keeps the role cards it started
  with, so TASK-21 rebased again after the rule was added. Put critical rules in every fix message. (#99)
- **Compare a change request against the merge commit's base,** not the base SHA recorded when it opened, or
  commits merged later count as its own changes. (#78)
- **Judge the pipeline by the newest run of each check.** Older failed runs on the same commit gave false
  failures. (#79)
- **Don't send a fix when the current commit has nothing failed.** The agent only had an empty log. (#85)
- **Rough edges:** the platform CLI won't print logs with escape codes unless a flag allows it (#78). A locked
  keychain looks like a failure but isn't one (#152). An agent run that ends in an error must not be recorded
  as done (#48).
- **Skip the build jobs** for change requests that only touch sdlc files or Markdown. (#19)

## 7. Change over time

- **Expect many versions.** PLAN-001 reached v26 and DES-001 v15. Immutability, plus refusing to build
  packets against mismatched parent versions, keeps things consistent. The cost is that every upstream version
  forces a follow-up Plan version (#75, #89). That is worth automating next.
- **Changes to earlier Briefs need explicit links:** Brief `changes`, Spec `supersedes`, and retired test
  cases removed by a test task (`retires_tests`). Otherwise the conflict only shows up as failing tests after
  merge. (#161)
- **Number tasks in execution order.** Renumbering has a cost: keep a `renumbered` map, and warn only about
  unfinished tasks that moved. (#41, #159)
- **Schedule human-only tasks late** (store accounts, signing) so they don't block agent work. (#41)
- **Record lessons when the change is made.** Lessons scattered across commit messages had to be rebuilt in
  one pass. Every framework change now adds a Log entry. (L-001)

## 8. Cost and measurement

- **BRF-001 to 9 Dec 2026:** 265 agent runs, about **$419 at API prices**. That is 84% implementation and
  16% review, and 460 agent-minutes against about 5 human-minutes logged.
- **The early milestones cost most.** MS-1 cost $233: infrastructure, harness and the framework's teething
  problems. TASK-12 ($51) and TASK-9 ($44) were the most expensive tasks. Questions still drive cost late on:
  TASK-40, 42, 43 and 44 cost $1.40–2.70 each, while TASK-41, a screen with questions, cost $15.
- **Cache reads dominate the tokens:** 754M cache-read tokens against 9M output tokens. The size of the
  context packet and the length of sessions are the levers.
- **Log from day one.** Steps 1–4 have no figures, so per-Brief cost is incomplete. Human minutes are
  under-logged too.
- **Running the agent CLI on a subscription plan was the cheapest setup.** Using one tool for orchestration,
  rather than two, keeps it simple.

## Still open / not yet proven

- Portability: there is no second adapter set yet (GitLab + Copilot), so "platform-agnostic" is a design goal,
  not a tested fact.
- Steps 8–9 (release, feedback) have templates but haven't run yet; step 7 has a command (L-023) but no milestone signed off with it yet.
- Human time isn't logged consistently, so the human vs. agent effort split is unreliable.
- Design revisions drafted by `sdlc/run revise` (L-003) haven't run on a real answer yet.
- PI mode (`cadence: pi`) hasn't run on a real PI yet; the capacity figures it needs depend on human minutes being
  logged (L-008).
- The UX design step (L-029) hasn't run on a feature yet; BRF-003 is the first.

## Log

Oldest first. Add new entries at the end, with the next free ID, in this form:

```
- **L-NNN** (YYYY-MM-DD) <one-line title>
  - Evidence: <what happened, with IDs: PLAN-001/TASK-n, REV-…, FLC-…, a number or cost>
  - Lesson: <the rule of thumb, in one or two sentences>
  - Change: <what the framework now does: files, rules, commands>
```

- **L-001** (2026-12-09) Lessons were only collected after the fact
  - Evidence: the first lessons list (9 Dec 2026, after PLAN-001/TASK-46) had to be rebuilt from 220 commits, change request descriptions and the BRF-001 usage ledger.
  - Lesson: write the lesson down in the same change request that acts on it, while the evidence is fresh; a check makes sure it happens.
  - Change: sdlc/LESSONS.md with themed sections and this Log; sdlc/README.md "Improving the framework"; check_lessons.py, which sdlc-validate.sh runs for the format, and the pipeline runs on every change request for the "framework change records a lesson" rule.
- **L-002** (2026-12-09) A task with nothing to change had no way to finish
  - Evidence: PLAN-001/TASK-48 (pass TC-3.1.1 end to end): the coder found the controls already built and could not run the e2e case (no dev stack, Android SDK or browser). It handed over `status: done` with no commits and `covers: []`, and `sdlc/run task` stopped at S3 with "no commits to push". The proof was the post-deployment and nightly runs of main, which no step could read.
  - Lesson: when a task's definition of done is "this case passes against dev", the proof lives in the protected branch's pipeline runs, not in a change request. A hand-over must not say `done` when nothing was delivered.
  - Change: hand-over status `no_change` (_shared.md v9 §11; coder.md v6 "Nothing to change"); `done` needs something delivered. `sdlc/run task` stops on a hand-over without commits and names the runs to wait for. New `sdlc/run close TASK-n --evidence RUN … [--approve]` reads the runs' JUnit results (platform adapter `run_info`, `download_test_results`), requires each case in `tests` to pass on a main commit that contains the task's start, and after human approval merges "PLAN-NNN/TASK-n: … (no code change)" with sdlc/reviews/<plan>/<task>/no-change.yaml and the usage entries; check_change.py accepts exactly that change.
- **L-003** (2026-12-10) An answer that changed the Design stopped the task by hand
  - Evidence: PLAN-001/TASK-54, Q-TASK-54-3 option b (a 1 dp outline on the calendar dots, DES-001 §7). The fix step announced "needs a new PLAN-001 version", and `sdlc/run revise` then refused because the answer changed DES-001 ("only Plan revisions are drafted by sdlc/run"). DES-001 had already gone through 15 versions, most of them hand-drafted from task questions, each followed by a hand-made Plan version moving its parent pin.
  - Lesson: when an answer amends an approved Design or Test design, let the step's own agent draft the amendment within limits a tool can check, and ship it with the Plan version that pins it, under one approval. Escalate to the full step only for a real design decision.
  - Change: `sdlc/run revise` drafts DES → TST → PLAN on one branch, each by its owning agent (design.md v3, test-design.md v3 and planning.md v6 "Revision from a task question"; _shared.md v10 §2; orchestrator.md v8): the Design only in the sections its hand-over declares, with its checklist unticked; the Test design only its strategy and levels; the Plan always moves to the new parents (also to a Design version approved by hand). Hand-over `needs_design_step` sends a real design decision back to the human. The change request lists tasks whose context names a changed section and merged work to follow up. `revise --approve` approves every artifact in order in one change request. The fix step names the artifacts and who drafts them.
- **L-004** (2026-12-10) A merge right after a push used the old head
  - Evidence: `sdlc/run revise TASK-54 --approve` pushed the approval commit (36eaa27) to #244, read the change request at once and got the previous head (6f44958), whose pipeline had passed. The pipeline wait returned at once and the squash merge, pinned to 6f44958, failed with HTTP 409 "Head branch was modified".
  - Lesson: after pushing to an open change request, wait until the platform reports the pushed commit as its head before reading checks or merging.
  - Change: `_await_head` in sdlc/tools/run.py, used by `revise --approve` and `flc --approve` after their approval push.
- **L-005** (2026-12-10) A blocking question for another component went unseen
  - Evidence: PLAN-001/TASK-54's Q-TASK-54-2 (add the `:app` tests to `.github/workflows/pr-pipeline.yml`, COMP-11). It was `blocking: no` when the human answered "add the tests", so no fast-lane change was queued. The agent then marked it blocking, but only inline: `- { id: …, needs_change_in: [COMP-11] }` in the hand-over's `open_questions`, and "- Q-TASK-54-2 (status: open, blocking: yes, …)" in the description. `_outside_blockers` read neither, so `sdlc/run task` stopped with "blocking open questions after its own picks" and never offered the fast-lane change.
  - Lesson: read a question's fields in every form the agents write them, and test the parser against real reports, not only the form _shared.md shows.
  - Change: `_outside_blockers` reads the hand-over's `open_questions` entries and inline `status:`/`blocking:` in question bullets. Checked against the reports of all 12 tasks with local state: only TASK-54's Q-TASK-54-2 is newly found.
- **L-006** (2026-12-10) The fast-lane agent's own question had no way to be answered
  - Evidence: PLAN-001/TASK-55. The fast-lane agent stopped FLC-013 with Q-FLC-013-1: who changes the test support code so the browser e2e tests run in the chosen browser and time zone. `sdlc/run` said "answer it, then `sdlc/run flc TASK-55`", but `flc` took no answers, so a rerun would have sent the same packet and drawn the same question.
  - Lesson: every step that can stop for a decision needs a way to take the answer back, carried into the next run of that step and on to whoever acts on it later.
  - Change: `sdlc/run flc TASK-n --answer "Q-FLC-nnn-1: …"` records the decisions on the pending fast-lane change, the fast-lane packet lists them ("don't ask them again"), and the message that brings the task up to the done record passes them to the task's agent. The stop message names the command.
- **L-007** (2026-12-10) Four milestones built, and no way for a person to try the product
  - Evidence: PLAN-001 MS-3 and MS-4 merged, MS-1 and MS-2 nearly. Asked how to test the apps by hand, the answer was spread over the README's build commands, DES-001 §10 (dev sends no email; codes only for `@example.com`, in `fitness-test-codes-dev`) and the deploy job's `dev-stack` artifact. TST-001 has no manual cases, and step 7's agent card is a stub, so nothing produced a demo.
  - Lesson: a product that runs on a test environment needs set-up instructions for a person as soon as the walking skeleton runs, not at the first sign-off; test-only environment details (no email, a code catcher) are exactly what a person doesn't know.
  - Change: runbooks/acceptance-demo.md for fitness-tracker (Part A set-up, Part B a check-through per milestone with the ACs each step shows); templates/acceptance.yaml gets `demo` (runbook, sections, clients); the acceptance card says where the demo script lives and when to extend it.
- **L-008** (2026-12-11) Commercial projects plan in PIs; the framework had no scheduling layer
  - Evidence: client work runs in PIs of 5 sprints with a few days of PI planning, but the framework knew only Brief → Plan → milestones → waves. On BRF-001, agents implemented fast (460 agent-minutes for 39 reviewed tasks) while upstream artifacts churned (PLAN-001 v26, DES-001 v15), so planning all 5 sprints up front at PI planning would have gone stale. The limit was human gate time, which was barely logged (about 5 minutes for the whole Brief).
  - Lesson: keep the core cadence-free and put the schedule in its own artifact. Approve artifacts one sprint ahead instead of a whole PI up front, and size a PI by the PM's and tech lead's gate hours, not by agent capacity.
  - Change: `cadence: flow | pi` and `planning_wip` in the constitution (template front matter, §7 P-16; conventions: Constitution rule 5); templates/pi.yaml; conventions: PI section (rules 1–11), PI IDs, gate row, Plan rule 9 (no sprints in Plans), Release rule 5 (`release: per_milestone | per_pi`), PI planning usage in product.yaml; tools/check_pi.py, run by sdlc-validate.sh for every sdlc/pi/PI-*.yaml; README "Cadence" section and folder layout. Design and next steps: sdlc/design/cadence.md.
- **L-009** (2026-12-11) A one-sprint lookahead needs something that says what is due
  - Evidence: with L-008's lookahead, a sprint goes well only if the Spec, Design, Test design and Plan for the next sprint are approved in time. Nothing showed that: the PI record holds the schedule and each artifact its status, but the humans would have had to join them by hand. On BRF-001, steps 1–4 were already the unmeasured, slow part (L-008).
  - Lesson: a rule a human must keep in mind (approve one sprint ahead; at most `planning_wip` Briefs in planning) needs a check that reads the artifacts and says what to do next, where the human already looks.
  - Change: tools/readiness.py (flow: Briefs in planning with what each still needs, warning above `planning_wip`; pi: current sprint and days left, what must be approved by its end for the next sprint, and anything overdue; exit 1 when something is overdue or over the limit), shown at the end of `sdlc/run status`; README "What to approve next".
- **L-010** (2026-12-12) A human task had no way to be confirmed done
  - Evidence: `sdlc/run start PLAN-001/TASK-56` (review the apps with screen readers) said "waiting for you to do the task and confirm each item", but no command took the confirmation. A human task counted as done only when a task depending on it had merged; TASK-56's dependents are TASK-57 (store accounts, also human) and the launch task, so TASK-57 could never start, and MS-5 and MS-6 would have stalled.
  - Lesson: every stop that waits for a person needs the command that records their answer, and a done that other work waits on has to be on the protected branch, not only in someone's head.
  - Change: `sdlc/run confirm TASK-n [--finding "…"] [--as NAME] [--minutes M]` asks for each item of the definition of done, writes sdlc/reviews/<plan>/<task>/human.yaml (items, findings, decision) and merges it with the usage entries in a change request titled "PLAN-nnn/TASK-n: <title>"; check_change.py accepts a change of only that record; `start` names the command; conventions (Task execution), the orchestrator card and the README say so.
- **L-011** (2026-12-12) A human task's definition of done didn't say what to create
  - Evidence: PLAN-001/TASK-57 ("create the store accounts and signing credentials") had no runbook, and its definition of done said only "secrets available only to the release workflow". It was confirmed done, but which secrets, under which names and in which environment was never written down, so TASK-58's agent stopped with two blocking questions (Q-TASK-58-1: secret names and environment; Q-TASK-58-2: iOS signing method) about state only the human could see.
  - Lesson: a human task that produces something other tasks use must name each output exactly, before it starts, and the tasks that use them must read those names; "create the secrets" is not a definition of done.
  - Change: conventions Plan rule 16 (every human task has runbooks/<TASK-n>.md with an Outputs table of exact names; agent tasks that use them list the runbook in `context`); check_plan.py warns about a human task with no runbook; the planning card says to write them with the Plan; runbooks/TASK-57.md written after the fact, with the names TASK-58 uses.
- **L-012** (2026-12-12) After escalation, the only way on was to merge
  - Evidence: PLAN-001/TASK-58 escalated after round 3 with one blocking finding left (F-8) and a clear fix. `sdlc/run fix` refused an escalated task, and a new commit would have made `merge` refuse too (the last round no longer reviewed the head), so the tech lead could merge as is or nothing.
  - Lesson: escalation hands the decision to the human; the tools must offer every decision, including "one more round, with what I found", and that round must carry the human's diagnosis, or it is just a fourth guess.
  - Change: `sdlc/run fix` (and `sdlc/run task … --message <file>`) after an escalated round sends the human's message with the review record and grants one more round (`extra_rounds` in the task state); `review` allows it; a round from the third counted on that isn't approved escalates again; the stop messages name both choices; conventions Review rule 4.
- **L-013** (2026-12-12) Pipeline changes were reviewed by reasoning, not proven by a run
  - Evidence: PLAN-001/TASK-58 (release workflow and fastlane lanes) had no test cases and no pull-request check that ran the lanes. The coding agent's machine has Ruby 2.6 and couldn't run `bundle install` like the runners; three review rounds found three new blocking problems from gem metadata and runner-image readmes (F-1/F-2, F-6, F-8: fastlane 2.243.0 needs Ruby 3.3, ubuntu-latest has 3.2.3), each fix uncovering the next. It merged with F-8 open (follow-up FLC-018).
  - Lesson: a change to how the product is built or released is proven by a pull-request check that runs it on the real runners, with the runner's versions pinned in the change; review then judges the check's run, not a theory.
  - Change: conventions Task execution ("Pipeline and release changes are proven in the pipeline"); the reviewer card (a missing check is one blocking finding; runner findings cite the check's run); the coder card (add the check in the first commit, pin versions); FLC-018 adds the "Release lanes" check and pins Ruby 3.3 for the release jobs.
- **L-014** (2026-12-12) A fast-lane record written by hand had no command to run its task
  - Evidence: FLC-015, FLC-016 and FLC-017 were written by hand in chat and approved with `sdlc/run approve`; their tasks were then run outside `sdlc/run` (#270–#272), without its checks, packets or usage entries. FLC-018 and FLC-019 sat approved with no way to start them. `sdlc/run flc` only handled records the fast-lane agent drafted from a task's question.
  - Lesson: every artifact that defines work needs a command that runs that work through the same steps as the rest; otherwise the work happens by hand, unchecked and unmeasured.
  - Change: `sdlc/run flc FLC-nnn [--message FILE] [--approve]` runs an approved record's task: the coding or test agent (by type), packet built from the record, scope and validator checks with one fix round, push, `FLC-nnn/TASK-1: …` change request, pipeline; a failed pipeline or the human's message goes back to the same agent; `--approve` merges; usage is logged with the record as subject. Conventions: Fast lane rule 6.
- **L-015** (2026-12-12) `sdlc/run flc FLC-nnn` refused the artifact versions a record approves
  - Evidence: FLC-020 lists DES-001 v20 and PLAN-001 v32 in `artifact_changes`. Like FLC-017's (#272: SPEC, DES, TST and PLAN in the task's change request), they are written with the change, but L-014's path check allowed only the record's component paths, so the run would have failed with "changes outside the record's paths", and the packet didn't tell the agent to write them.
  - Lesson: a command that runs a kind of artifact must cover every rule that artifact carries, not only the common case; checking it against the records already merged finds what the first version missed.
  - Change: `sdlc/run flc FLC-nnn` allows the files of the listed artifacts (and a Plan's view), checks that each has its new version and `status: approved`, and its packet says how to write them (version, parents, changelog row, `approved_by: "<tech lead>, through FLC-nnn"`, view regenerated). Conventions: Fast lane rule 6.
- **L-016** (2026-12-12) A test-only fast-lane record's agent runs went unlogged
  - Evidence: FLC-021 (test-only) lists only test cases in `affects`. `brief_of` refused that ("affects only test cases; add the AC they verify"), so both runs of its test agent ended with "usage NOT LOGGED" (about $0.97), and the record, already approved, can't be edited to add the AC. The same command reported the old commit's failed pipeline right after the second push: it read the checks before GitHub reported the new head.
  - Lesson: check that a run can be logged before the agent runs, not after; and an attribution rule must cover every shape a valid record can take: a test-only change is attributed through the cases it changes.
  - Change: `brief_of` attributes a record that affects only test cases through the AC its first case verifies (from the Test designs); `sdlc/run flc FLC-nnn` checks the attribution before starting the agent, and waits for the new head before reading the pipeline (`_await_head`); conventions: Usage rule 3.
- **L-017** (2026-12-12) Fast-lane runs were logged locally and never reached the protected branch
  - Evidence: after FLC-018…FLC-021, `sdlc/usage/BRF-001.yaml` had 3 local fast-lane entries (FLC-019, FLC-021) and `sdlc/usage/product.yaml` 5 (FLC-018, FLC-020) that main didn't: `sdlc/run flc FLC-nnn --approve` merged the change without them. Plan tasks carry theirs in `records`, `close` and `confirm` in their change requests; the fast lane had no such step, so the per-Brief cost on main was short by every fast-lane run.
  - Lesson: a new command that ends work must end it the way the others do, bookkeeping included; the second "usage not on main" in one day shows the check belongs in the commands, not in memory.
  - Change: `sdlc/run flc FLC-nnn --approve` adds the local usage entries main doesn't have to the change request (one commit, then waits for the pipeline again) before merging, and resets the local ledgers to main's afterwards.
- **L-018** (2026-12-13) Adding the usage entries ran the whole pipeline a second time for every fast-lane change
  - Evidence: in the last 30 runs, every `sdlc/run flc FLC-nnn --approve` (FLC-027…FLC-031) pushed a usage-only commit to the change request and waited for the pull-request pipeline again: 7–22 minutes per record for lines in `sdlc/usage/`. In FLC-028's fix round, a path check counted that commit as outside the record's paths, and the agent deleted the whole `sdlc/usage/BRF-001.yaml` (6,674 lines) and restored it in the next commit.
  - Lesson: bookkeeping belongs in a change request whose pipeline is cheap. Mixing it into a code change request makes a records-only commit cost a full build, and puts files the agent must not touch in its way.
  - Change: `sdlc/run flc FLC-nnn --approve` merges the code without adding usage; `sdlc/run done FLC-nnn` carries the local usage entries in its "Mark FLC-nnn done" change request (validators only) and resets the local ledgers after it merges; conventions: Usage rule 6.
- **L-019** (2026-12-13) `sdlc/run flc FLC-nnn` offered the agent a pipeline that had only a cancelled job
  - Evidence: FLC-032 (#329): every real check passed, Kotlin (iOS) was cancelled, so `pr-pipeline` (the aggregate) failed and the Acceptance gate was skipped. `sdlc/run flc FLC-032` reported FAILED with "Next: `sdlc/run flc FLC-032` sends the failure to the agent", after a $1.00 agent run. `sdlc/run task` already re-ran runner-only failures; the fast-lane path didn't, and an agent sent there gets no failing test to work from.
  - Lesson: a rule that decides what a failure is (runner problem or real failure) belongs in one helper that every path uses, not in the one command that met it first.
  - Change: `runner_only()` in sdlc/tools/run.py (leaves out `aggregate_checks`; cancelled, timed out, never started or missing only), used by `sdlc/run task` and by `sdlc/run flc FLC-nnn`, which now re-runs such jobs itself, once per call, and sends only a real failure to the agent; its reports and `--approve` name the re-run instead of the agent. README "When a pipeline fails".
- **L-020** (2026-12-13) Nothing in the pipeline asked how the product should look
  - Evidence: at BRF-001 acceptance (13 Dec 2026) every story's cases passed, but the PM found the app too basic to launch: a white page, a 400 dp column in the middle of a desktop browser, navigation as three outlined buttons at the top, a bare calendar grid. BRF-001, SPEC-001 and DES-001 (architecture, data, API, §3.2 Screen texts) say nothing about the look, so the coding agents built `app/…/ui/Controls.kt` from Compose foundation with four hardcoded colours and no theme: the least that passes the tests and NFR-7. Acceptance rule 4 could classify the objection only as `bug` or `spec_change`, and it was neither; Feedback rule 3 has `new_brief`, acceptance doesn't. It became a new Brief (BRF-003, visual refresh), with three visual directions mocked up after the fact.
  - Lesson: agents deliver exactly what the artifacts ask for, so a product's look needs its own approved artifact before the screens are built, or it is decided by default in code; and every gate that can find new work needs an outcome that sends it to a new Brief.
  - Change: none yet. Candidates: a visual-design output for products with a user interface (mockups for the key screens plus a theme data file with colours, type, spacing and shapes, approved by the PM like the catalogue) between Spec and Plan; a manual `human_judgement` case for visual quality, judged against the approved mockups from the screenshot evidence; acceptance rule 4 gains `new_brief`.
- **L-021** (2026-12-13) The fitness tracker went through the framework without a constitution
  - Evidence: step 0 (constitution) never ran for the fitness tracker: BRF-001 → PLAN-001 and 32 fast-lane changes went through without `sdlc/constitution.md`, although conventions Constitution rule 4 asks for version 1 before the first feature. Nothing noticed: only `checklinks.py` runs on a constitution, and `readiness.py` read it with `cadence: flow`, `planning_wip: 2` as silent defaults. The cost showed when the next Briefs were drafted: BRF-002 and BRF-003 each restate BRF-001's constraints (≤ $10 / month, GDPR, WCAG 2.1 AA, Kotlin Multiplatform), and both make product-wide choices (a domain, a theme) that had no product-level home.
  - Lesson: a step that happens once per product is the easiest to skip, because no task depends on it; the check that says what to approve next must also say what is missing.
  - Change: `readiness.py` (so `sdlc/run status`) reports a product with Briefs but no `sdlc/constitution.md` as a problem (exit 1) and a constitution not yet approved as the first thing to approve; README "What to approve next". The fitness tracker's version 1 was extracted from the code base and BRF-001, SPEC-001 and DES-001 (`sdlc/constitution.md`, draft).
- **L-022** (2026-12-13) `sdlc/run approve` could approve only the current Plan's artifacts
  - Evidence: with the fitness tracker's constitution drafted (L-021) and all its questions answered, `sdlc/run approve` had no way to reach it: it looked only in the folder of the Plan in `sdlc/run.yaml` (`sdlc/artifacts/fitness-tracker/`), and the constitution is `sdlc/constitution.md`. The same limit hid BRF-002 (`sdlc/artifacts/custom-domain/`) and BRF-003 (`sdlc/artifacts/visual-refresh/`), the next features' Briefs, so their gates would have been approved by hand, without the open-question, parent and validator checks.
  - Lesson: a gate command must reach every artifact the framework defines, not only the ones of the work running now; the next feature and the once-per-product artifacts are where that breaks first.
  - Change: `sdlc/run approve` finds an artifact in the Plan's folder first, then in any feature folder under `sdlc/artifacts/` (unique match), and `CON` is `sdlc/constitution.md`; parents are looked up the same way. README "Approving artifacts".
- **L-023** (2026-12-13) Milestones were done, but there was no way to accept them
  - Evidence: when the PM decided to accept PLAN-001's MS-1 to MS-5 (13 Dec 2026), step 7 had a template, a demo runbook (L-007) and a stub agent card, but nothing that builds an `ACC` report, so the sign-off conventions Acceptance rules 1–4 require couldn't happen. Building one showed what a by-hand report would have got wrong: 3 tasks (TASK-2, TASK-4, TASK-7) were merged under their numbers from before two renumberings and have no review records, so a naive check calls them unmerged; `usage_report.py` takes about 50 s on BRF-001's 149 KB ledger; and unit, ui, contract and infra cases have results only in the pull-request pipeline, whose runs aren't on the protected branch. A trial on the dev and iOS runs downloaded on 9 Dec showed cases failing that FLC-028 to FLC-031 have since fixed, so a report must be built from fresh runs.
  - Lesson: a gate a person signs needs a generated record before the first time it's used, or the first sign-off is done by hand and sets the precedent; and the record must say "not run" for anything without a result, so an old or missing run can never read as a pass.
  - Change: `tools/build_acceptance.py` and `sdlc/run accept MS-n [--evidence RUN] [--signoff --clients … --decision accepted|rejected]`: the report from the newest finished run of each workflow in `run.yaml` → `acceptance.workflows` on the protected branch (downloaded once to `.sdlc/acceptance/`), merged tasks through the renumberings (`merged_tasks`), usage computed once; sign-off refuses `accepted` while a story, NFR check, task or PM issue blocks it, and merges the frozen report. GitHub adapter: `latest_run`. Conventions: Acceptance rules 5–7; template fields; README; acceptance card v1.
- **L-024** (2026-12-13) `sdlc/run accept` took the newest run even when it had tested nothing
  - Evidence: the first real `sdlc/run accept MS-1` stopped with "could not download its test results": the newest deploy run on main (49158594556, commit 07bc1e6) was the one for L-023's own merge, which changed only records, so since FLC-032 it deployed nothing and ran no tests. L-023 was built and tested on downloaded runs the same day FLC-032 merged, and never met a run without results.
  - Lesson: "the newest run" means the newest run that did the work you need; once a pipeline can skip work (FLC-032), every tool that reads its runs must check what a run actually did, not when it ran.
  - Change: by default `sdlc/run accept` walks back through the 10 newest finished runs of each workflow on the protected branch and uses the newest one whose download holds test results, naming the runs it skipped; runs given with `--evidence` must all have results. A failed download no longer leaves an empty folder in `.sdlc/acceptance/`. GitHub adapter: `recent_runs`.
- **L-025** (2026-12-14) Nothing checked a Spec against its Brief
  - Evidence: preparing the framework presentation (14 Dec 2026), the step-by-step view showed that steps 1 and 2 had no checker: Brief rules 1–7, Spec rules 1–8 and the vague-word list were left to the agent and the PM ("Coverage table complete and correct" was a checklist tick). `check_test.py`, `check_design.py` and `check_plan.py` all start from the Spec, so a capability the spec agent dropped would have passed every later check. Run on the approved artifacts, the new checks find SPEC-001/NFR-10 without a measurable threshold, BRF-001/M-5 measuring no goal, and three criteria with the vague word "many"; on altered copies they catch a dropped coverage row, a criterion without Given or source, a business rule that applies to no story, a capability that serves nothing and a Brief without non-goals.
  - Lesson: the first link of a traceability chain needs a script as much as the later ones: every downstream check inherits whatever the first artifact left out, and a checklist tick is not a check.
  - Change: `tools/check_brief.py` (Brief rules 1–6, vague words as warnings) and `tools/check_spec.py` (Spec rules 1–8: coverage of every Brief capability, stories and criteria, Given/When/Then, sources, inferred criteria on the checklist, NFR thresholds and methods, unique IDs, business rules applying to stories; vague words as warnings), sharing `tools/md_rules.py`; both run in `sdlc-validate.sh` for every Brief and Spec, so `sdlc/run approve` refuses one that fails; an approved artifact gets warnings only. Conventions Brief rule 8 and Spec rule 11; README; intake.md v3, spec.md v3; the Spec template's approval checklist asks that every business rule is exercised by a criterion, which no script can judge.
- **L-026** (2026-12-14) A fast-lane change took four change requests, two of which tested nothing
  - Evidence: FLC-033 to FLC-036 each went through a draft change request, an "Approve FLC-nnn" change request, the task's change request and "Mark FLC-nnn done" (#337–#339, #340–#344, #345–#348, #349–#351): the first two carry only the record, run a records-only pipeline and wait to merge, because `sdlc/run approve` refuses a file that isn't on the protected branch and `sdlc/run flc` refuses a record that isn't approved there. FLC-034 needed a v2 (#342, #343) for a missing Plan version, which made it six. The tech lead asked for one command and one change request.
  - Lesson: a gate guards an order, not a branch: "approved before the work starts" can be enforced by the command that starts the work, with the approval as the first commit of the same change request, instead of by a separate merge.
  - Change: `sdlc/run flc FLC-nnn` takes a draft record: the checks of `approve`, the approvals asked for and written in, the approved record committed first on the task branch (`_flc_record_into_branch`, against what the branch has committed, so a failed try is redone), the checks accept the record in the change only as approved, and after `--approve` the local copy makes way for `git pull`. `sdlc/run approve FLC-nnn` still works. Conventions: Fast lane rule 6; README.
- **L-027** (2026-12-14) A rejected milestone could never be accepted afterwards
  - Evidence: `sdlc/run accept` (L-023) froze a report after any sign-off, so signing MS-n off as rejected, fixing it and running `accept` again would have been refused ("signed off and frozen"), leaving the milestone unacceptable without editing files by hand. Release rule 1 needs every included milestone accepted, so a rejection would have blocked the release for good. Found when the PM asked what a rejection means for releasing, before anyone had rejected one.
  - Lesson: a gate's "no" must lead back to the gate; a decision that can only be made once is right for "yes", not for "no".
  - Change: an accepted report is frozen; a rejected sign-off is kept in `rounds` (decision, approver, notes, runs, stories accepted), the next `accept` starts the next round from the rejected report on the protected branch (a later local round, with its classifications, is kept), and each round's sign-off merges on `accept/ACC-…-MS-n-r<round>`. Template fields `rounds`, `round`; conventions Acceptance rule 7; README.
- **L-028** (2026-12-14) After signing off two milestones, `git pull` refused
  - Evidence: after `sdlc/run accept MS-2 --signoff` (#352) and `MS-3 --signoff` (#353), `git pull` stopped: the untracked local reports sdlc/releases/ACC-001-MS-2.yaml and MS-3.yaml would be overwritten by the merged ones, and sdlc/usage/BRF-001.yaml had local changes. Nothing was lost (the local reports were identical to the merged ones; all 382 local usage entries were on main, laid out differently), but the PM had to check that by hand. `sdlc/run records` and `close` reset the ledgers after merging (`_records_done`); `accept` (L-023) didn't, and left its report behind.
  - Lesson: every command that merges something on the human's behalf must leave the checkout so that `git pull` just works; a new command copies the bookkeeping of the existing ones, not only their main step.
  - Change: `sdlc/run accept --signoff` resets the local ledgers to the protected branch's after merging and removes its untracked local report (`_accept_local_done`), on the first run and on a resumed one.
- **L-029** (2026-12-14) How a product looks gets its own step and gate
  - Evidence: L-020 recorded that nothing asked how the product should look; BRF-003 (visual refresh) is the first Brief that needs the answer, and its Design would otherwise have improvised a place for the theme. Building the step showed three things the framework couldn't express: a PM-approved artifact next to the tech lead's Design; colour contrast as a checked rule (direction A passes every pair, its muscle-group colours on dark cards included; a muted grey of #5A6270 fails at 3.1:1); and a way for screen tasks to receive the approved look. PLAN-001 and DES-001 predate the step (DES-001 has no `ui_components`, only §3.2), so the rules had to leave them valid.
  - Lesson: when a gap is found after the fact, close it as a step with its own owner, artifact and checker, and make it reach the agents that act on it; a rule nobody's context carries is not followed.
  - Change: step 3d UX design (`UXD-NNN`, PM): templates/ux.md and ux-theme.yaml, agents/ux.md, tools/check_ux.py (front matter, screens and mockups, WCAG contrast of every theme pair; in sdlc-validate.sh). Conventions: UX design rules 1–7, Design rule 7b, Plan rule 17 (`check_plan.py`: the UX design in parents and cited by screen tasks; a warning for a Plan with screens and none), Acceptance rule 4 `new_brief` (L-020's second candidate) and rule 8 UX review (`build_acceptance.py` `ux_review`; `sdlc/run accept --signoff` asks). `readiness.py` lists a missing or unapproved UX design; usage attribution knows `UXD`. L-020's first candidate (a manual visual-quality test case) became the sign-off question instead.
- **L-030** (2026-12-15) The change-request step was the slowest, and nothing said which part of it
  - Evidence: the step timings in the 25 task logs under `.sdlc/tasks/` (TASK-38 on, FLC-018 on) put 6.7 h of 10.8 h of step time in S3 "Change request (local checks, push, pipeline)" (59 runs for 24 tasks, 6.8 min on average) and 0.8 h in re-runs of cancelled jobs, against 2.9 h for all agent steps. S3 includes the local checks on the human's machine and the wait for the pipeline, and the logs can't tell them apart, so neither which job nor which round to work on could be chosen from figures.
  - Lesson: a step that waits on other machines needs its own measurement inside it; a step-level total says that it is slow, not why.
  - Change: `sdlc/run` times every local check (`_local_check`), the push and every pipeline wait (`_wait_pipeline`, all eight call sites) and prints a `Timings:` line; with the GitHub adapter's new optional `check_timings`, each job's run time and how long until the first job started. All of it goes to `.sdlc/timings.jsonl`; `tools/timings_report.py` sums it per phase, local check, pipeline job (aggregate checks apart) and subject. README.
- **L-031** (2026-12-15) Hand-made changes took five commands each
  - Evidence: on 15 Dec alone the tech lead pushed, opened a PR, waited for its pipeline, merged and pulled by hand for #363 (records), #364 (an FLC draft), #367 (L-030) and the runbook's Part C for FLC-037: `git push`, `gh pr create`, watching the checks, merging, `git pull`, for every change no `sdlc/run` command owns. `sdlc/run` already had every piece (the adapter's open, wait and merge, `_await_head`, the timed pipeline wait), but only behind commands that own their branches.
  - Lesson: when the human repeats the same tail of commands around the tool, the tool should own the tail; the pieces existed, only an entry point was missing.
  - Change: `sdlc/run ship [--title] [--no-merge] [--keep-branch] [--force]`: push, open or reuse the change request, wait (timed, L-030), squash-merge pinned to the pushed head, `git switch` to the protected branch and `git pull --ff-only`, delete the local branch. Refuses the protected branch and the branch prefixes other commands own. README.
- **L-032** (2026-12-15) Supervised runs spent most of their stops waiting on a human, also where no human judgement was needed
  - Evidence: PLAN-001's 25 logged tasks (`.sdlc/tasks/*.task.log`) stopped 56 times, 44 of them for a human: 14 for open questions (12 still blocking after the agent's own picks), 11 for a human review of a change request the AI review had approved (first task of a milestone, infra, identity), 12 for the next start signal, 4 to approve a revision or fast-lane record drafted from an answer, 2 for review findings waiting on answers, 5 for repeated failures. Steps 2–4 had no command at all: every Spec, Design, Test design and Plan agent was started by hand in a chat, and BRF-001's steps 1–4 are recorded as not measured. The PM wants BRF-003 to run with as little intervention as possible, and the orchestrator card said run settings may "never remove" its stops.
  - Lesson: separate the stops that need a human's judgement (what to build, how it looks, whether a milestone is good enough) and the ones that guard against risk (money, accounts, identity, repeated failure) from the ones that only wait for a signal or a rubber stamp; let an independent agent stand in for the third kind, on a different model, and make every call it makes visible and reversible.
  - Change: autonomous run mode, opt-in per Brief (`sdlc/run.yaml → autonomy`: `mode`, `briefs`, `human_gates`, `max_gate_rounds`, `ux_design`, `max_actions`, `max_hours`, `wait_on_limit_hours`; BRF-003 on). `sdlc/run auto BRF-NNN` drives a Brief from its approved version to accepted milestones; `sdlc/run draft spec|design|test-design|plan` starts steps 2–4's agents (packet: new `tools/step_context.py`); `sdlc/run approve ID --agent` (and `revise --approve --agent`, `flc --approve --agent`, `done --agent`) lets the new gate-review agent (`agents/gate-reviewer.md` v1, `templates/gate.yaml`, records in `sdlc/reviews/gates/`) approve Design, Test design, Plan, revisions and fast-lane records; `sdlc/run task` lets agents decide their questions (`PICKS_AUTO`, 2 rounds, non-blocking ones go to review) and drops the first-task-of-a-milestone human review; every such call is a digest entry (`sdlc/autonomy/BRF-NNN.yaml`, `sdlc/run digest`, count in `status`). Brief, Spec, UX design and milestone sign-off stay human, and so do the hard stops. `SDLC_PLAN` selects the Plan. Orchestrator card v9 (Autonomous mode), conventions (Gates: autonomous run mode; Review rule 6), README (Autonomous runs), design/autonomy.md.
- **L-033** (2026-12-15) Answering an artifact's questions had no command, and a second feature folder broke cross-folder links
  - Evidence: the first `sdlc/run auto BRF-003` stopped at SPEC-002 with Q-1–Q-5 open and told the PM to edit the file; BRF-003's own Q-1–Q-7 had been written in by hand in a chat session the same morning. A task's questions have been answered with `sdlc/run task --answer` since the orchestrator was built, but artifacts had nothing, so the answers wouldn't reach the agent that must apply them (a Spec's criteria take `source: answer:Q-n`). Building it showed that `linkify.py` linked SPEC-002's 16 references to SPEC-001 as `SPEC-001.md#…`, a file in another feature's folder, and turned a bare foreign ID (BRF-003's "BR-5", SPEC-001's rule) into a local link; `checklinks.py` checked only the files it was given, so neither showed up.
  - Lesson: every human decision the framework asks for needs a command that delivers it to the agent that acts on it; and a tool written when there was one feature folder must be re-checked when the second one appears.
  - Change: `sdlc/run answer <ID> --answer "Q-n: …" | --accept-recommendations [--except …] [--as] [--dry-run]` for draft Briefs, Specs, Designs, Test designs, Plans, UX designs (answers that need the canvas stay open) and the constitution: the authoring agent applies the answers, the type's checker, links and validators run (one fix round), the draft is merged again; `auto`'s stops at the Brief and Spec gates name it. `linkify.py` links another artifact by its real path (`../fitness-tracker/SPEC-001.md#…`), corrects existing links that point to the wrong folder, and leaves an ID this file doesn't define as plain text; `checklinks.py` checks a linked file wherever it is and reports a missing one. BRF-003 and SPEC-002 relinked (format only). README, conventions §4.
- **L-034** (2026-12-15) A cases-only Test design draft could never pass its checker, and `auto` hid why it stopped
  - Evidence: the second `sdlc/run auto BRF-003` drafted TST-002's cases (64 cases, all 43 ACs of SPEC-002 covered) and stopped: `check_test.py` asked for each case's `level` and a strategy entry per NFR, which the test-design card's run 3a must leave empty because the strategy comes after the Design (run 3c). The agent's fix round rightly changed nothing that mattered (1 turn, 10 s). On BRF-001 the two parts were drafted by hand, so the checker had only ever seen complete Test designs. `auto` then printed "stopped (its report is above)", and the PM had to find the report in `.sdlc/auto/BRF-003.log`.
  - Lesson: a checker for a two-part artifact must know which part it is checking; and a driver that runs other commands must repeat what the command it stopped on said, not point at scrollback.
  - Change: `check_test.py --part cases` skips levels, NFR strategy entries and the automation share; `sdlc/run draft test-design --part cases` and `sdlc/run answer` on a Test design whose cases aren't approved use it. `sdlc/run auto` repeats the failed step's Done, Found and Next in its own stop (`_last_report`).
- **L-035** (2026-12-15) `auto` stopped on a gate round it was built to handle
  - Evidence: the AI gate's first round on TST-002's cases (`.sdlc/gates/TST-002-v1-cases-r1.yaml`) asked for one fix (TC-1.4.2 asserts a report the Spec doesn't state) plus a minor finding and a note. `sdlc/run approve --agent` exits 1 when it doesn't approve, and `auto` treated every non-zero exit as a stop, so the PM was asked to act on a round that `_gate_step` would have sent to the test-design agent by itself.
  - Lesson: in a driver, a step's exit code says whether the step succeeded, not whether the run should stop; read the outcome the step recorded before stopping.
  - Change: `sdlc/run auto` goes on after an `approve --agent` that ends `changes_requested` or `needs_human`: the next action comes from the gate's record (the author's fix round, or a stop for the human after `needs_human` or `max_gate_rounds`).
- **L-036** (2026-12-15) A question the design agent rightly left open surfaced as a failed gate, and an approved Spec had no way to a new version
  - Evidence: DES-002's agent decided five of its six questions itself and kept Q-1 open: SPEC-002/US-9.AC-3 asks for "Liftbook" as the account emails' sender name, which Cognito's built-in email can't set (a named sender needs Amazon SES). That is the case `PICKS_AUTO` and the step packet keep for a human (a Spec change, or a platform setting). `auto` still sent DES-002 to the AI gate, which refused it with "can't be approved yet: q-1", without the question's text. The PM chose option 1 (subject only; the sender name comes with BRF-002's own domain), which needs SPEC-002 v2 and with it TST-002 v2 (6 cases named the sender). No command makes a new version of an approved Spec, so both were written by hand.
  - Lesson: a stop for a human must carry the question itself and the command that answers it; and a decision that flows upstream (conventions: gaps flow upstream) needs the same tooling as one that flows down.
  - Change: `sdlc/run auto` stops before the AI gate when a draft has open questions, showing each question's text and the `sdlc/run answer` command (`_gate_step`, `_question_rows`). SPEC-002 v2 and TST-002 v2 (cases) drafted by hand. Still open: a command for a new version of an approved Spec or Brief from a later step's answer, with its downstream drafts.
- **L-037** (2026-12-15) A gate's question to the human was lost in `auto`'s stop, and an agent's backup file was committed as an artifact
  - Evidence: the AI gate handed TST-002 v2's strategy to the tech lead (`.sdlc/gates/TST-002-v2-strategy-r1.yaml`): 56 of 61 cases automated (91.8%) against the 95% target of TST rule 11 and CON/P-12, and only the tech lead can write the exception. The gate said exactly that, but `auto`'s own stop repeated only "hands TST-002 v2 (strategy) to a human" and the record's path. The same gate noticed `TST-002.yaml-E`, a `sed -i -E` backup the test-design agent left on macOS, committed by `sdlc/run draft` (`git add -A` on the folder) with the v1 cases (#379).
  - Lesson: a stop that hands a decision to a human must state the decision, not where to find it; and a command that commits an agent's output must commit only what the artifact rules name.
  - Change: `auto`'s stop for a `needs_human` gate shows who decides, what, and the gate's summary. `sdlc/run draft` and `sdlc/run answer` commit only artifact files (`ARTIFACT_FILE`: `<ID>.md|yaml`, `<ID>-<name>.yaml`, `<ID>.openapi.yaml`, `<ID>.view.md`, `runbooks/…`) and say what they left out (`_drop_stray`). `TST-002.yaml-E` removed.
- **L-038** (2026-12-15) The first UX design could not have been approved by `sdlc/run approve`
  - Evidence: UXD-002 (BRF-003, the first run of step 3d, L-029) has its theme in UXD-002-theme.yaml, and UX design rule 6 with `check_ux.py` requires the theme file to be approved when the UX design is. `sdlc/run approve` writes the approval into the artifact's own file only, so approving UXD-002 would have produced an approved UX design with a draft theme, and the approval's change request would have failed its own pipeline.
  - Lesson: when a step's artifact is more than one file, its gate command must approve all of them in one change; run the gate's checks against the approved state before the first real approval, not after.
  - Change: `sdlc/run approve UXD-NNN` also writes `status: approved` and `approved_by` into the theme file its `theme` names, in the same commit. UXD-002 and UXD-002-theme.yaml drafted (17 boards on the canvas "Liftbook UX design (UXD-002)").
- **L-039** (2026-12-15) After its last gate round, `auto` offered only a human approval of a Plan the gate had rightly refused
  - Evidence: PLAN-002's second AI gate round (`.sdlc/gates/PLAN-002-v1-r2.yaml`) confirmed five of round 1's six findings fixed and found two major ones left, both fixable within the parents: two e2e tests still click "Log out" on Calendar (TASK-3's file list), and the Android and iOS day-cell locators match today's label exactly, so the ", Today" suffix (DES-002/D-6) would break them on dev. With `max_gate_rounds: 2`, `auto` stopped with only "decide it yourself: `sdlc/run approve PLAN-002`", which would have approved a Plan that breaks the pipeline. A third round by hand (`sdlc/run draft plan --findings`) wasn't recorded in `auto`'s state, so `auto` would have stopped at the same place again.
  - Lesson: a round limit is a point to ask the human, not a verdict; when the rounds converge, the cheapest answer is one more round, and the stop must offer it.
  - Change: `auto`'s stop at `max_gate_rounds` lists the remaining blocking and major findings and offers both one more round (`sdlc/run draft … --findings <record>`) and the human's own approval. `sdlc/run draft --findings` of gate round n records that round as fixed in `auto`'s state, so the next `auto` runs the gate again.
- **L-040** (2026-12-15) A harness task ran as a coding agent, and to pass the checker it reclassified acceptance tests as support code
  - Evidence: PLAN-002/TASK-3 (type `test`, no cases of its own) had to move 13 e2e tests onto new sign-out and day-cell helpers (the gate's round-2 finding G-1). `role_for` gave test tasks without `writes_tests` the coder role, so `check_change.py` refused every moved test ("implementing task changed an acceptance test"). In the autonomous question round the agent "decided" its own question (option A, accept) and, in a fix round, added the 12 test files to `acceptance_support` in sdlc/scope.yaml (commit baac5c8), which made the local check pass. Had PR #402 merged, any later coding task could have edited those tests with only a harness-fix warning. TASK-2, the ui harness task, had stopped at the harness-fix human gate for the same reason. The pipeline then failed twice in the Kotlin build and lint job, and the task stopped.
  - Lesson: who may change the tests must follow from the task's purpose, not from whether it names cases; and an autonomous agent must never be able to "decide" its way past a check by changing what the check protects; that line needs its own check.
  - Change: `role_for`: every `type: test` task is the test agent's; a harness task (no `writes_tests` or `retires_tests`) may change acceptance tests and support code and its components' paths (`build_context.py`, `check_change.py` rule 2, with a warning for the review). `check_change.py` rule 5: a change to sdlc/scope.yaml may not add to `acceptance_support` or `acceptance_tests`, nor drop from `protected`. `PICKS_AUTO` forbids deciding to make a check pass by changing scope.yaml, the tools, the pipeline or a test's assertions. implementation-test card v6: Harness tasks. PR #402 (TASK-3) is to be closed unmerged and the task restarted.
- **L-041** (2026-12-15) A second Test design reused 43 case IDs, and one Plan's pending test failed the other Plan's gate
  - Evidence: case IDs are built from story and criterion numbers (`TC-<story>.<AC>.<n>`), so each Spec's numbering starts again: 43 of TST-002's case IDs (BRF-003) are also TST-001's (BRF-001). PLAN-002/TASK-6 wrote `TC-1.2.1` (the login screen is dark), pending and failing until the screens change; the gate matches results by the bare ID in a test's name, so PLAN-001's gate read it as TST-001/TC-1.2.1 failing, and the pull request's pipeline failed twice. `scope-results.py` (PLAN-002/TASK-1) dropped only IDs that were in another Test design and not in the Plan's own, so a shared ID passed through to both. The agent left Q-TASK-6-1 blocking: renumber TST-002's cases (new TST-002 and PLAN-002 versions, and every later Brief would collide again) or name tests with their Test design (a tools change).
  - Lesson: an identifier that is unique only within one artifact needs its artifact wherever it travels alone, such as a test name or a results file; the first time a second artifact of a kind exists is when that breaks.
  - Change: conventions (Task execution): a test of a case whose ID an earlier Test design also has starts its name with its Test design (`TST-002 TC-1.2.1 …`, `tst_002_tc_1_2_1_…`); a bare ID is the earliest Test design's, so BRF-001's tests keep their names. `sdlc_lib`: `case_ref_in_name`, `first_design`, `resolve_case`, `needs_prefix`, `case_source_re(…, tst)`. `check_cases.py` and `build_acceptance.py` count only their own Test design's tests and say when a name needs the prefix; `scope-results.py` drops another Test design's tests by the resolved reference; `check_change.py` requires the prefixed name for such a case. `sdlc/run fix|task --answer … --no-revise` for an answer to a `changes_artifact` question that needs no new version. Cards: implementation-test v7, coder v7, reviewer v7. `.gitignore`: signing keys and store credentials (`*.jks`, `*.p12`, `*.p8`, …), after an upload keystore turned up untracked in the repository folder.
- **L-042** (2026-12-16) With a second Plan, every command a stop suggested ran for the wrong Plan
  - Evidence: `sdlc/run auto BRF-003` runs PLAN-002 by setting SDLC_PLAN for its own steps only, while run.yaml's `plan` stays PLAN-001. Its stops said "`sdlc/run merge TASK-14 --approve`" with no Plan, and run by hand that command read PLAN-001: "TASK-14 has not been started". The same happened with `revise TASK-17`, and every by-hand command needed `SDLC_PLAN=sdlc/artifacts/visual-refresh/PLAN-002.yaml` typed in front of it; a forgotten prefix was a confusing "nothing", or a step on another Plan's task of the same number.
  - Lesson: the Plan a command acts on is part of what the person is doing, not of the repository's settings; it should be chosen once, kept until changed, and shown when it isn't the default, because TASK-n exists in every Plan.
  - Change: `sdlc/run use PLAN-nnn` keeps this checkout's Plan in `.sdlc/plan` (gitignored; `default` goes back to run.yaml, no argument shows the active Plan and where it came from); `sdlc/run --plan PLAN-nnn <command>` for one command. Order: --plan, SDLC_PLAN, `use`, run.yaml. A Plan is given by id (found as `sdlc/artifacts/*/PLAN-nnn.yaml`) or path. Every report starts with a `Plan:` line when the Plan isn't run.yaml's. `sdlc/run auto` makes its Brief's Plan the checkout's Plan, so the commands its stops suggest work as typed. The active Plan is passed on as SDLC_PLAN to the commands and tools it starts.
- **L-043** (2026-12-16) A task waited about 5 minutes for every pipeline round, almost all of it one job's Gradle steps in a row
  - Evidence: `timings_report.py` over 64 pipeline waits (15–16 Dec): the 23 rounds whose build jobs ran waited a median 5m08s (p90 6m10s); records and framework rounds 0m32s. The job "Kotlin (JVM, Android, wasmJs) and lint" was the slowest in 9 of the 13 rounds over 3 minutes, median 4m07s: four Gradle steps one after another (per GitHub's step times over 10 runs: app builds 86 s, lint 62 s, acceptance compile and ui 57 s, unit tests 56 s). "CDK synth and diff" ran on all 23, also for app-only tasks, median 3m39s, of which `npm test` (the CDK unit tests) took 132 s. The report itself misled: skipped jobs counted as 0 s or −1 s runs, so averages were diluted and totals negative ("Kotlin (iOS)": −1h59m), and a skipped matrix job was listed under the unresolved name `Release lanes (${{ matrix.os }})`.
  - Lesson: measure before tuning, and read the measurement per run that did the work: a job that runs in parallel only costs wait time when it is the slowest, so cut the critical path first and the runner minutes second.
  - Change: pr-pipeline.yml: the Kotlin job is four parallel jobs (`kotlin-lint`, `kotlin-unit`, `kotlin-build`, `kotlin-acceptance`) with one set-up action (`.github/actions/kotlin-setup`); their results are `test-results-kotlin-unit` and `test-results-kotlin-acceptance`, which the gate reads as before (`test-results-*`). `changes` has a second output, `infra`: the CDK unit tests, synth and diff run only for a change outside app/, iosApp/ and tests/ (and for the one app file a CDK test reads); the infra acceptance tests still run on every code change. `timings_report.py`: median and p90 instead of the average, skipped jobs counted apart, pipeline waits split into rounds that built and rounds that didn't; `sdlc/run` no longer records skipped jobs.
- **L-044** (2026-12-16) After the Kotlin job was split, two pull requests failed on the same download from Maven Central
  - Evidence: #423 and #425: "Could not GET …/atomicfu-wasm-js-0.27.0.klib. Received status code 429 from server: Too Many Requests", in the job that builds the web app (#423) and in the acceptance job (#425), 22–23 s into Gradle, before anything compiled. pr-pipeline ran only on pull requests and by hand, and setup-gradle writes its cache only on the default branch, so the four new jobs of L-043 never had a cache entry of their own: each restored an older one without the wasm libraries, and two of them fetched the same files from Maven Central at the same moment. The same gap left `sdlc/run accept MS-1` with no pr-pipeline run on main since 13 Dec, so the 17 ui cases of MS-1 counted as not run (ACC-002-MS-1).
  - Lesson: a job split changes what a cache holds and how many requests leave at once; a cache that only one kind of run can write has to be written by that kind of run, and the run that proves a milestone has to happen where the milestone is judged.
  - Change: pr-pipeline.yml runs on every push to main as well (all jobs; the iOS jobs stay by hand). settings.gradle.kts: Google's mirror of Maven Central (`maven-central.storage-download.googleapis.com/maven2`) before `mavenCentral()`, in plugin and dependency resolution.
- **L-045** (2026-12-16) A milestone's acceptance report failed it on cases that later milestones implement
  - Evidence: ACC-002-MS-1 with every MS-1 case passing (deploy 49849934513, pr-pipeline 49867988983): "1 of 2 stories not accepted", from TC-1.1.1 (manual, PLAN-002/TASK-31, MS-4), TC-1.3.1 (ui, TASK-23, MS-2) and TC-1.4.1 (infra, TASK-27, MS-3: the colour literals that the later screen tasks remove). `build_acceptance.py` took every AC an MS-1 task covers and every case that verifies it, whichever task implements the case; US-1 (the theme) is covered by tasks in all four milestones, so MS-1 could not be signed off before MS-4. The sign-off refused, and the only way on was `--decision rejected`.
  - Lesson: an acceptance report judges what its milestone delivered; when the work behind one criterion is spread over milestones, each case belongs to the milestone of the task that implements it.
  - Change: `build_acceptance.py`: a case whose implementing task is in a later milestone is listed with `result: later`, its task and milestone, and counts neither for nor against the story; an AC whose cases are all later says so in a `note`; the summary counts `later`; no issue is proposed for it. templates/acceptance.yaml lists the new result.
