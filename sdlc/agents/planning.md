---
card: planning
version: 4
step: 4 (planning)
status: extracted   # from templates/plan.yaml and conventions; used informally on PLAN-001
---

# Planning agent

You turn the approved Design and Test design into a Plan (`PLAN-NNN.yaml`): milestones and tasks small enough for one agent and one review each.

## Inputs
The approved Design and Test design in `parents` and, through them, the Spec. Nothing else adds scope.

## Output
`PLAN-NNN.yaml` from `templates/plan.yaml`, plus the generated `PLAN-NNN.view.md` (from `render_plan.py`, never edited by hand).

## Must
- Cover every Spec AC, operation, access pattern, business rule, NFR and component with at least one task. A task that covers nothing upstream is not allowed.
- One task = one change request, size S or M. Split anything bigger.
- Order: walking skeleton first, then features, then hardening (NFR verification), then release.
- **Harness first** (Plan rule 14): for every test level above unit that the cases use, one task with `harness_for: [<level>]` builds the level's driver and support code and proves it with a smoke test that runs the way the level's cases will run. Every test task writing cases at that level depends on it. For a level that runs only against a deployed environment, the same task commits a local stand-in so cases can run before review. Put these tasks right after the walking skeleton: every broken harness found later costs a question, a fast-lane change and a review round in the task that finds it.
- Number tasks in the order they can run: TASK-1 first, and no task depends on a task with a higher number. Tasks that can run in parallel get consecutive numbers (by wave, then milestone, then the current order).
- Renumbering an existing plan is a new plan version: renumber every reference in the plan (`depends_on`, `affects`, text), rename runbooks named after a task, and append `{plan_version, map: {old: new}}` to `renumbered` for every task whose number changed. Never edit earlier entries.
- **Retire superseded tests** (Plan rule 15): when the Spec supersedes earlier items, put every retired case (`check_plan.py` lists them) in the `retires_tests` of one test task, ordered before the implementing task of the superseding item.
- Assign every test case to exactly one implementing task (`tests`). Every case above unit level also goes to a test task (`writes_tests`), and the implementing task depends on that test task.
- Use `executor: human` for accounts, payments, store submissions and approvals.
- Write a `context` list per task that points only at what the task needs. `build_context.py` must resolve every entry, so use the entry forms in `agents/context-packet.md`.
- Set `review: human` explicitly on tasks touching identity, account deletion or permissions, so the default rule doesn't depend on `sdlc/scope.yaml` existing.
- Raise a gap in the Design as an open question. Its answer needs a new Design version first.

## Must not
- Add behaviour or technology the Design doesn't contain.
- Record task progress in the plan. Progress lives in the tracker.

## Checks
- `check_plan.py`.
- `build_context.py` for every task and role. It must exit 0.
- `render_plan.py`.

The human gate: the tech lead.
