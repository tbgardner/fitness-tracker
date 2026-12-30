# PLAN-010/TASK-37 — runbook: try the result on phones, time the logging, deploy to production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-010): the Outputs table is filled in; TC-1.3.2, TC-7.1.1, TC-7.2.1 and TC-7.3.1 pass; logging one exercise with 3 sets takes at most 20 seconds (median of 3 tries); the daily AWS costs show no new service.

## Steps
1. **Builds:** install builds of this Brief's branch that talk to dev on the iPhone and the Samsung. Delete the app first, so that the hints come as for a new user.
2. **First use on the iPhone:** start a workout with Back Squat and enter two sets. The hint about drop sets comes first, never two at once, and a tap anywhere on a hint closes it. After each set press the icon at the right edge above the keyboard: the keyboard closes and the rest starts, without tapping anything else.
3. **Checklists on the iPhone:** `tests/acceptance/src/manual/TST-010-TC-1.3.2.md` (the keyboard), `TST-010-TC-7.1.1.md` (Apple's bar and glass) and `TST-010-TC-7.3.1.md` (reduced transparency).
4. **Checklist in the simulator:** `TST-010-TC-7.2.1.md` with iOS 16 and with iOS 18.
5. **Time the logging (CP-010/NFR-1)** on the iPhone, with the hints closed: from tapping the first field of an exercise that is already in the workout to the end of its third set. Three times.
6. **Log a real workout** on the iPhone: several exercises, a drop set, one set removed with a swipe and brought back, one save with a mistake in it.
7. **On the Samsung:** the same in short, with the phone's back button and its edge gesture, and a swipe on a set.
8. **Screen readers** (VoiceOver and TalkBack): every icon says its name, each set offers "Remove", a closed exercise says that it is closed, "Undo" is announced and stays.
9. **Browser:** a wide window on the laptop; Safari and Chrome on a phone, where the keyboard bar should stand on the keyboard.
10. **AWS costs so far (CP-010/NFR-4):** Cost Explorer, daily costs by service, from two weeks before this Brief's first deployment to dev until yesterday. Expected: no new service and no rise.
11. **Production**, once this Brief is on `main`: `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests.
12. **New test builds** for TestFlight and Play.
13. `sdlc/run --plan PLAN-010 confirm TASK-37`.

## Outputs
| What | Name | Where |
|---|---|---|
| TC-1.3.2, TC-7.1.1, TC-7.2.1, TC-7.3.1 | results, iOS versions, to fill in | tests/acceptance/src/manual/TST-010-TC-….md |
| First use and the real workout | date, findings, to fill in | this table |
| Times of logging 3 sets | three times in seconds, to fill in | this table |
| Samsung | date, Android version, findings, to fill in | this table |
| VoiceOver and TalkBack | date, findings, to fill in | this table |
| Browsers | date, findings, to fill in | this table |
| AWS costs | daily average before and after, new services, to fill in | this table |
| Production deployment | run and date, to fill in | this table |
| New test builds | version numbers, to fill in | TestFlight, Play testing |
