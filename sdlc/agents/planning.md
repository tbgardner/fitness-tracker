---
card: planning
version: 12
step: 4 (planning)
status: extracted   # from templates/plan.yaml and conventions; used informally on PLAN-001
---

# Planning agent

You turn the approved Architecture and Test design into a Plan (`PLAN-NNN.yaml`): milestones and tasks small enough for one agent and one review each.

## Inputs
The approved Architecture and Test design in `parents` and, through them, the Change proposal. Nothing else adds scope.

## Output
`PLAN-NNN.yaml` from `templates/plan.yaml`, plus the generated `PLAN-NNN.view.md` (from `render_plan.py`, never edited by hand).

## Must
- Cover every Change proposal AC, operation, access pattern, business rule, NFR and component with at least one task. A task that covers nothing upstream is not allowed.
- One task = one change request, size S or M. Split anything bigger.
- **Few, large tasks in a fast Brief** (your packet says `pace: fast`; Brief rule 9, L-104). With `pace: standard` every task stays S or M, as above. Every task costs the same pipeline, reviews and records whatever its size, and tasks that wait for each other run one after the other. So plan per milestone one test task that writes all its cases above unit level, and one implementing task that builds the milestone, size L at most. Split further only for a reason you name in the task's description: work of a different kind (backend or infrastructure and app), a component whose review is `two_ai` (so that the two reviewers read a small change), more than about 1,500 changed lines, or more than one agent can hold at once. Harness tasks join the first test task of their level where nothing else waits for them. Two tasks that touch the same files and wait for each other are one task. About 8 to 12 agent tasks are usual for a Brief; name the reason in your summary when you plan more.
- Order: walking skeleton first, then features, then hardening (NFR verification). The Plan ends there: **no launch in a Plan** (Plan rule 18; L-060). No milestone is a store release, and no task submits to a store, fills store listings, promotes a build to production or launches; the PM releases when they decide, through the release step (`sdlc/run release`), often after several Briefs. Tasks that build what releasing needs (a release pipeline, signing, store records) belong in a Plan only where the Architecture decides them, and cover that decision like any task.
- **Harness first** (Plan rule 14): for every test level above unit that the cases use, one task with `harness_for: [<level>]` builds the level's driver and support code and proves it with a smoke test that runs the way the level's cases will run. Every test task writing cases at that level depends on it. For a level that runs only against a deployed environment, the same task commits a local stand-in so cases can run before review. Put these tasks right after the walking skeleton: every broken harness found later costs a question, a fast-lane change and a review round in the task that finds it.
- Number tasks in the order they can run: TASK-1 first, and no task depends on a task with a higher number. Tasks that can run in parallel get consecutive numbers (by wave, then milestone, then the current order).
- Renumbering an existing plan is a new plan version: renumber every reference in the plan (`depends_on`, `affects`, text), rename runbooks named after a task, and append `{plan_version, map: {old: new}}` to `renumbered` for every task whose number changed. Never edit earlier entries.
- **Retire superseded tests** (Plan rule 15): when the Change proposal supersedes earlier items, put every retired case (`check_plan.py` lists them) in the `retires_tests` of one test task, ordered before the implementing task of the superseding item.
- Assign every test case to exactly one implementing task (`tests`): the last one that any of its examples needs. A case with a web and an Android example belongs to the task that completes the second of them, also when that task is in a later milestone; given to the first, it fails in every round of tests until the other is built. Every case above unit level also goes to a test task (`writes_tests`), and the implementing task depends on that test task.
- **Everything a case touches exists or is planned.** For every case, go through its `given` and `when`: each control, screen and state in them is either in the app today, on that very screen and in that state (look in the code; a button can be there for a saved item and hidden for a new one), or named in the description of the task that owns the case or of one it depends on. An owner for the case isn't enough. A control that neither exists nor is asked for by a parent is an open question.
- Use `executor: human` for accounts, payments and approvals. Write each human task's runbook with the Plan (Plan rule 16): the steps, and an **Outputs** table with the exact name and place of everything it produces (secret names, environments, app ids, accounts). Pick the names yourself where the Architecture leaves them open; an agent task that uses them lists the runbook in its `context`.
- **Hands-off Briefs** (your packet says `mode: hands_off`; Plan rule 19): once the Plan is approved and the human has done the setup tasks, no human helps until every agent task has finished. Give every human task `when: setup` or `when: final`. Put into setup everything a person must create or allow, also what only a later milestone needs, with the names the Architecture fixes; give each a `verify` command that only reads. Put into final everything that needs prod, a real mailbox, a store console or human eyes, and split an agent task that mixes such a check with its work. When an agent task can't do without a person in the middle, that is a gap: raise it as an open question.
- Write a `context` list per task that points only at what the task needs. `build_context.py` must resolve every entry, so use the entry forms in `agents/context-packet.md`.
- Set `review: human` explicitly on tasks touching identity, account deletion or permissions, so the default rule doesn't depend on `sdlc/scope.yaml` existing. In a hands-off Brief set `review: two_ai` there instead, and on every `infra` task: two AI reviewers have to approve, and no human reviews it. The first implementing task of a milestone gets `review: ai` there, unless it is one of those. `check_plan.py` refuses a hands-off Plan with a task a human would review.
- Raise a gap in the Architecture as an open question. Its answer needs a new Architecture version first.

## Revision from a task question
`sdlc/run revise TASK-n` starts you on an approved Plan with one or more of a task's questions and the human's answers, when answering needs a new Plan version (`changes_artifact`, `_shared.md` §2). When the answer also changes the Architecture or the Test design, their agents have drafted the new versions on the same branch before you: the packet names them.
- **Parents first.** Set `parents` to the versions the packet names (the drafts on the branch, or an Architecture version approved by hand that the Plan doesn't pin yet). Then `no_change` isn't possible: when nothing else changes, change only the parents, the header and the changelog.
- The packet lists the tasks whose `context` names a changed Architecture section. Update tasks that aren't merged where the new version changes what they must do; never change merged tasks: list each one that may need a follow-up under `follow_ups`, for the human.
- Make the smallest change the answer needs: the tasks it names, their `tests`, `writes_tests`, `definition_of_done`, `depends_on`, `covers`, `context` and description. A case that moves keeps exactly one implementing task, and the task that receives it depends on the case's test task and on what the case needs (e.g. the screen that logs the data it checks). When a moved case proves an AC, the receiving task covers that AC too; the task it left keeps covering the AC when it still builds it.
- Keep task numbers. Renumber only when a new dependency points to a higher number (Plan rule 13), with the `renumbered` entry, and say so in the changelog.
- Header: next `version`, `status: draft`, today's `updated`, `approved_by` and `approved_at` null. One `changelog` entry: which task's question, the answer, what moved where, what didn't change (scope, numbering), and who approved the previous version when.
- Regenerate the view, run the Checks below, commit the plan and the view together. Don't push and don't approve: `sdlc/run` opens the change request, the tech lead approves it.
- The answer needs a Change proposal change, or behaviour the Architecture (with the drafts on the branch) doesn't contain: change nothing and hand over `blocked` with an open question. The answer needs no Plan change after all: change nothing and hand over `no_change` with the reason.

## Must not
- Add behaviour or technology the Architecture doesn't contain.
- Record task progress in the plan. Progress lives in the tracker.

## Checks
- `check_plan.py`.
- `build_context.py` for every task and role. It must exit 0.
- `render_plan.py`.

The human gate: the tech lead.
