# PLAN-002/TASK-30 — runbook: check that behaviour, the shared module and the web size are unchanged

Executor: human (Tiberiu, tech lead). Depends on TASK-27 (the last screen change).
Definition of done (PLAN-002): the Outputs below are filled in, each with its pipeline run; the pull-request pipeline and the post-deployment run on dev pass.

## Steps
1. Open the newest green pull-request pipeline run and post-deployment run of main that contain TASK-27 (Actions, branch main).
2. Shared module: in the pull-request run, the shared module's unit tests pass and its Kover coverage is 100%; `git log` shows no change to COMP-1's paths or to ARCH-001.openapi.yaml since PLAN-002 started, and the contract tests pass.
3. Accessibility: the ui and browser e2e runs report 0 accessibility scan violations, and TC-2.1.1 (navigation entries at least 48 dp) passes.
4. Web size: the size step of `check-visual-refresh.sh` reports the web distribution at most 110% of `.github/web-size-baseline.txt`.
5. A failure goes back to the task that caused it, as a fast-lane change or issue. Then `sdlc/run confirm TASK-30`.

## Outputs
| What | Name | Where |
|---|---|---|
| Shared module unchanged | unit tests, coverage, run link | `sdlc/run confirm TASK-30` record |
| Accessibility | violations count, run link | `sdlc/run confirm TASK-30` record |
| Web size | size against 110% of the baseline, run link | `sdlc/run confirm TASK-30` record |
