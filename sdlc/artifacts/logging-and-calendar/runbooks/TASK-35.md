# PLAN-005/TASK-35 — runbook: try the result, time it, accept production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-005): the Outputs table is filled in, and logging one exercise with 3 sets takes at most 45 seconds on a phone.

## Steps
1. **Demo on dev**, on an iPhone, an Android phone and a desktop browser. Start a workout with Pull-Up and Lat Pulldown, mark a drop, close the app and come back: "Continue workout" opens it. Save it: the calendar is back at once and shows the sets.
2. Switch to flight mode and save another workout: the day says "Not saved". Switch the connection on and choose "Try again": the workout is there once.
3. **Time it** as in runbooks/TASK-1.md, three times, on the same phone.
   Then **log a real workout** the way you train: enter each set right after you did it, lock the phone or use another app in the rests, and close the app once in the middle. Expected after up to an hour: every set is still there, and the next empty set is ready without "Add set".
4. **Screen reader** (VoiceOver or TalkBack): the picker's cards, a drop, "Saving workout…" and "Not saved" are read as words.
5. **Earlier data:** open a workout with Weighted Pull-Up from before the change. It says Pull-Up, with the same sets.
6. **Production:** `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests. Look at step 5 again on production.
7. **Test builds:** make new Android and iPhone test builds. The ones from before this change can't show the exercise list any more (ARCH-005 §13).
8. In Cost Explorer, daily costs by service, once one full day after the production deployment is shown (from 2026-12-29): no new service, and at the daily costs shown the product stays within $10 a month. Changed 2026-12-28 by the PM's decision: no waiting for the monthly bill; the AWS budget alerts watch from then on.
9. `sdlc/run --plan PLAN-005 confirm TASK-35`.

## Outputs
| What | Name | Where |
|---|---|---|
| Times in seconds, next to those of TASK-1 | 21.25, 19.56, 20.20 (median 20.20; TASK-1: 23.42, 16.61, 16.70, median 16.70); limit 45 | 2026-12-27, iPhone 17 Pro Max, dev build of 7c78ccd |
| iPhone, Android and browser demo | iPhone, 2026-12-27: steps 1, 2 and 5 passed (continued after closing the app, "Not saved" and "Try again", Weighted Pull-Up now Pull-Up with its sets); Samsung SM-S928B and browser (dev.fiare.app), 2026-12-27: steps 1 and 5 passed | this table |
| Real workout, logged set by set | 2026-12-27, iPhone, entered after the training instead of during it: 2 sets, a break of 40 minutes, the app closed and opened again, "Continue workout", 1 more set. All sets were there; no findings. The PM accepted this as the real workout on 2026-12-27 | this table |
| Screen-reader pass | 2026-12-27, VoiceOver on the iPhone: works correctly, no findings | this table |
| Production deployment | 2026-12-27, 23:27 UTC, commit 95d69fe, approved by the PM: https://github.com/tbgardner/fitness-tracker/actions/runs/52155082980; the e2e-prod checks passed | this table |
| New test builds | 2026-12-28, version 1.2.0, build 8 for Android and iPhone, from the same commit: https://github.com/tbgardner/fitness-tracker/actions/runs/52247172300 | Play internal testing, TestFlight |
| Daily AWS costs after the deployment | read 2026-12-29 for 2026-12-28, the first full day: $1.37 in all, no new service. $1.23 of it are test accounts (Cognito $1.18) and web cache clearing at deployments ($0.05), $0.04 Cost Explorer; the rest is $0.10. The product without tests and deployments: about $5.50 a month, with the domain's fee spread over the year; test rounds come on top | this table |
