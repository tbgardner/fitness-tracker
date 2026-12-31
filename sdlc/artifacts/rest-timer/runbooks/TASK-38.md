# PLAN-006/TASK-38 — runbook: try the result on phones, time the alert, deploy to production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-006): the Outputs table is filled in; 10 of 10 rests on each phone alert at most 2 seconds after the end; logging one exercise with 3 sets takes at most 45 seconds, the rests left out; the daily AWS costs show no new service and no rise that would take the product over $10 a month; TC-8.1.2 is green in the production run.

## Steps
1. **Builds for the phones:** install builds of this Brief's branch that talk to dev on the Samsung and the iPhone.
2. **Demo on dev**, on both phones and in a desktop browser. Turn "Rest timer" on, continue after the explanation and allow notifications. On the Samsung also choose "Allow alerts on time" if the line is shown. Finish a set of Back Squat: 3:00 runs. Try "−15", "+15", restart and skip, change the rest time to 2:00, and see it in the browser with the same account.
3. **With the app open:** let a rest of 0:15 end. The row flashes, the phone vibrates once, no sound. Then on Calendar: "Rest over" is there and opens the workout.
4. **Ten rests on each phone (TC-5.1.1):** set the rest time of Back Squat to 1:00. Finish a set, lock the phone, and film it next to a clock with seconds until the alert comes. Ten times on the Samsung, ten times on the iPhone, with the checklist `tests/acceptance/src/manual/TST-006-TC-5.1.1.md`. Tap one alert on each phone, once with Fiare closed: the workout opens.
5. **Time the logging (CP-006/NFR-2)** on one phone with the timer on: one exercise with 3 sets, three times, the rests left out by choosing skip.
6. **Log a real workout** with the timer on, then open it from the calendar: the times between the sets are right.
7. **Screen reader** (VoiceOver or TalkBack): the switch, a rest time, the four buttons of the row and "Rest over" are read as words, and the countdown is not read by itself.
8. **AWS costs so far (CP-006/NFR-6):** in the AWS console, open Cost Explorer with daily costs by service, from two weeks before this Brief's first deployment to dev until yesterday. Expected: no new service, and no rise that would take the product over $10 a month. No waiting for the monthly bill: this Brief adds no AWS resource and an estimated $0.02 a month at most (ARCH-006 §11).
9. **Production**, once this Brief is on main: `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests. Then open `https://fiare.app/privacy`: it names the rest settings, and has the new date. If the home page (BRF-007) went to production before, its text is still there.
10. **New test builds** for TestFlight and Play. Builds from before this change can't open a workout with set times (ARCH-006 §13).
11. `sdlc/run --plan PLAN-006 confirm TASK-38`.

## Outputs
| What | Name | Where |
|---|---|---|
| Demo on dev, Samsung, iPhone and browser | 2026-12-30, builds of cb8b9448: works, with the app open and with the phone locked. Finding: on the iPhone the rest starts only when another field is tapped, because its number keyboard has no "Done" key; left to BRF-010 by the PM | this table |
| Ten rests on the Samsung | 2026-12-30, Android 17: 10 of 10 at most 2 s after the end; single delays not written down | tests/acceptance/src/manual/TST-006-TC-5.1.1.md |
| Ten rests on the iPhone | 2026-12-30, iOS 27.2.1: 10 of 10 at most 2 s after the end; single delays not written down | tests/acceptance/src/manual/TST-006-TC-5.1.1.md |
| Times of logging 3 sets | 20, 19 and 20 s (2026-12-30; which phone was not written down) | this table |
| Real workout with the timer | 2026-12-30: the saved workout shows 0:51, 0:53, 3:38 and 2:56 since the set before, which is right | this table |
| Screen-reader pass | 2026-12-30: works, no findings | this table |
| Production deployment | run 52795670127 of 7d86f67c, live 2026-12-31 01:20 (Bucharest), TC-8.1.2 green. fiare.app/privacy names the rest settings, is dated 2026-12-28 and still has the home page's change (web sign-in kept for at most 30 days), checked 2026-12-31 | this table |
| New test builds | 1.3.0 (9), release run 52914049390, 2026-12-31; the PM tried it on both phones: works | TestFlight, Play testing |
| AWS costs since the first deployment to dev | before (22 to 27 December): $0.62 to $3.80 a day; after: $1.37 on 28 December, $2.79 on 29 December. No new service; nearly all of it is Cognito, for the tests' sign-ups | this table |
