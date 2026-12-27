# BRF-005 on an epic branch — how it is run, updated and merged

BRF-005 is built on the branch `epic/BRF-005` while BRF-004 is built on `main` (Tiberiu, 2026-12-25). Production gets nothing of
BRF-005 until the epic is merged. Dev gets it only when the epic takes a turn (part 3). It is also the trial for building several Briefs at once: write what goes wrong into
the table at the end.

Three files differ from `main` on this branch: `sdlc/run.yaml` (its `base`, `plan` and `briefs`, and no automatic tests on dev),
`.github/workflows/pr-pipeline.yml` (it also runs for `epic/**`) and `.github/workflows/deploy.yml` (part 3).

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
2. On a new branch from `epic/BRF-005`: `git merge origin/main`. Keep the epic's `sdlc/run.yaml` and its lines about `epic/**` in the two workflows.
3. Check that no `FLC-nnn` or `L-nnn` number was given on both sides: `git log --format=%s origin/main` and `ls sdlc/artifacts/*/FLC-*.yaml`.
4. Open a pull request into `epic/BRF-005` and merge it with a **merge commit**, so that the next update starts from here.
5. `git pull` in the second copy, then `sdlc/run auto BRF-005`.

## 3. Take a turn on dev
18 of the 89 cases need dev: 13 at integration and 5 at e2e level. There is one dev environment, so the epic takes a turn after MS-1
(the backend) and again before it is merged. A turn takes about an hour.

Once, before the first turn: in GitHub, **Settings → Environments → dev → Deployment branches and tags**, add the branch rule
`epic/*`. Leave `prod` as it is.

1. Let the sign-in run stop between two tasks, and merge nothing into `main` during the turn: a merge deploys `main` over the epic.
2. Bring `main` into the epic (part 2). The deployment refuses an epic that lacks a commit of `main`, because it would take
   sign-in's new AWS resources out of dev.
3. `gh workflow run deploy.yml --ref epic/BRF-005 -f deploy_prod=false`. It deploys the epic to dev and runs the tests. The job for
   production runs only from `main`, whatever is ticked.
4. Read the results of the 18 cases. A failing one is fixed on the epic, and the turn is repeated.
5. Put dev back with `gh workflow run deploy.yml --ref main -f deploy_prod=false`, then start the sign-in run again.

## 4. Merge the epic into main
Do it when every agent task of PLAN-005 is merged into the epic, and sign-in is on production.
1. Bring `main` into the epic once more, and take the last turn on dev.
2. Take `main`'s run settings and workflows back: `git checkout origin/main -- sdlc/run.yaml .github/workflows`. Delete
   `.github/scripts/epic-contains-main.sh` and the two fixtures `epic-*.json`, unless the framework keeps epic branches by then.
3. Open the pull request from `epic/BRF-005` into `main`. Merge it with a **merge commit, never a squash**: `sdlc/run` and the
   acceptance gate read the finished tasks from the commit titles on `main`. The rule "Require linear history" of `main` refuses a merge commit,
   so the owner switches it off for this one merge and on again afterwards.
4. On `main`, set `briefs` to BRF-005 and `plan` to PLAN-005. The `dev_tests` there run each milestone's cases on dev again, for the acceptance.
5. Then come TASK-35 (demo, production, test builds) and the sign-off, from `main`.

## What went wrong
| Date | What happened | What the framework should do about it |
|---|---|---|
| 2026-12-25 | The check for deleted stored data failed on the epic's own pull request: sign-in's TASK-4 had put new resources on dev, and the epic, one commit behind `main`, seemed to delete them. Now the pipeline brings `main` in before it makes the diff. | On a branch that isn't `main`, compare the AWS changes with `main` brought in |
| 2026-12-26 | The check "Change stays inside its Plan task" refused the pull request that brought `main` in: a fast-lane change on `main` (FLC-072) had changed a feature folder, which an ordinary pull request may not. Now a pull request that brings `main` into an epic is compared with `main`. | Compare an update of a Brief's branch with `main`, not with the branch |
| 2026-12-27 | Both sides gave out FLC-076, FLC-077 and FLC-078. The epic's three records were renumbered to FLC-089, FLC-090 and FLC-091 (with their reviews and mentions). The commit titles on the epic and the Change log row of `sdlc/features/look-and-brand/spec.md` keep the old number, FLC-078: only a step that owns the feature folders may change that row. | Give each Brief's branch its own range of numbers |
| 2026-12-27 | The check of the feature folders refused the pull request that brought `main` in again: compared with `main`, the epic's own fast-lane change (FLC-091) of a feature file showed up. Now a feature file may equal either side. The pull request that lands the epic on `main` will meet the same check. | When a Brief's branch is updated or merged, check only what neither side had |
