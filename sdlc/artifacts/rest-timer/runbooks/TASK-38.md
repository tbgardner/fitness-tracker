# PLAN-006/TASK-38 — runbook: try the result on phones, time the alert, deploy to production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-006): the Outputs table is filled in; 10 of 10 rests on each phone alert at most 2 seconds after the end; logging one exercise with 3 sets takes at most 45 seconds, the rests left out; the daily AWS costs show no new service and no rise that would take the product over $10 a month; TC-8.1.2 is green in the production run.

## Steps
1. **Builds for the phones:** install builds of this Brief's branch that talk to dev on the Samsung and the iPhone.
2. **Demo on dev**, on both phones and in a desktop browser. Turn "Rest timer" on, continue after the explanation and allow notifications. On the Samsung also choose "Allow alerts on time" if the line is shown. Finish a set of Back Squat: 3:00 runs. Try "−15", "+15", restart and skip, change the rest time to 2:00, and see it in the browser with the same account.
3. **With the app open:** let a rest of 0:15 end. The row flashes, the phone vibrates once, no sound. Then on Calendar: "Rest over" is there and opens the workout.
4. **Ten rests on each phone (TC-5.1.1):** set the rest time of Back Squat to 1:00. Finish a set, lock the phone, and film it next to a clock with seconds until the alert comes. Ten times on the Samsung, ten times on the iPhone, with the checklist `tests/acceptance/src/manual/TC-5.1.1.md`. Tap one alert on each phone, once with Fiare closed: the workout opens.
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
| Demo on dev, Samsung, iPhone and browser | date, findings, to fill in | this table |
| Ten rests on the Samsung | delays in seconds, Android version, to fill in | tests/acceptance/src/manual/TC-5.1.1.md |
| Ten rests on the iPhone | delays in seconds, iOS version, to fill in | tests/acceptance/src/manual/TC-5.1.1.md |
| Times of logging 3 sets | three times in seconds, phone, to fill in | this table |
| Real workout with the timer | date, findings, to fill in | this table |
| Screen-reader pass | date, findings, to fill in | this table |
| Production deployment | run and date, to fill in | this table |
| New test builds | version numbers, to fill in | TestFlight, Play testing |
| AWS costs since the first deployment to dev | daily average before and after, new services, to fill in | this table |
