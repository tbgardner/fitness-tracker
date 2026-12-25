# BRF-005 on an epic branch — how it is run, updated and merged

BRF-005 is built on the branch `epic/BRF-005` while BRF-004 is built on `main` (Tiberiu, 2026-12-25). Production and dev get
nothing of BRF-005 until the epic is merged. It is also the trial for building several Briefs at once: write what goes wrong into
the table at the end.

Two files differ from `main` on this branch: `sdlc/run.yaml` (its `base`, `plan` and `briefs`, and no tests on dev) and
`.github/workflows/pr-pipeline.yml` (it also runs for `epic/**`).

## 1. Before the first agent task
1. Wait until PLAN-004/TASK-17 is merged into `main`. PLAN-005/TASK-2 needs PLAN-004/TASK-15, and TASK-17 rewrites the shared API models.
2. Bring `main` into the epic (part 2).
3. On the Mac, make a second copy of the repository. The two runs keep their state and their locks in `.sdlc/`, so they can't share one.
   ```
   cd ~/Projects
   git clone -b epic/BRF-005 https://github.com/tbgardner/fitness-tracker.git fitness-tracker-brf-005
   cp fitness-tracker/local.properties fitness-tracker-brf-005/ 2>/dev/null || true
   cd fitness-tracker-brf-005
   sdlc/run confirm TASK-1
   sdlc/run auto BRF-005
   ```
   `auto` stops once before the first agent task, for the planning decisions.
4. Never run a BRF-005 command in `~/Projects/fitness-tracker`, or a BRF-004 command in the second copy.

## 2. Bring main into the epic
Do it before the first task, after each milestone of PLAN-005, and when a task needs something that is new on `main`.
1. Let the BRF-005 run stop between two tasks. No pull request into the epic may be open.
2. On a new branch from `epic/BRF-005`: `git merge origin/main`. Keep the epic's `sdlc/run.yaml` and its `pr-pipeline.yml` trigger.
3. Check that no `FLC-nnn` or `L-nnn` number was given on both sides: `git log --format=%s origin/main` and `ls sdlc/artifacts/*/FLC-*.yaml`.
4. Open a pull request into `epic/BRF-005` and merge it with a **merge commit**, so that the next update starts from here.
5. `git pull` in the second copy, then `sdlc/run auto BRF-005`.

## 3. Merge the epic into main
Do it when every agent task of PLAN-005 is merged into the epic, and sign-in is on production.
1. Bring `main` into the epic once more.
2. Take `main`'s `sdlc/run.yaml` and `pr-pipeline.yml` back: `git checkout origin/main -- sdlc/run.yaml .github/workflows/pr-pipeline.yml`.
3. Open the pull request from `epic/BRF-005` into `main`. Merge it with a **merge commit, never a squash**: `sdlc/run` and the
   acceptance gate read the finished tasks from the commit titles on `main`. The rule "Require linear history" of `main` refuses a merge commit,
   so the owner switches it off for this one merge and on again afterwards.
4. On `main`, set `briefs` to BRF-005 and `plan` to PLAN-005. The `dev_tests` there run the integration and e2e cases for the first time.
5. Then come TASK-35 (demo, production, test builds) and the sign-off, from `main`.

## What went wrong
| Date | What happened | What the framework should do about it |
|---|---|---|
