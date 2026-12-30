# PLAN-009/TASK-31 — runbook: try the result on phones, deploy to production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment. Steps 2 to 7 take about 45 minutes, without the waiting of step 6.
Definition of done (PLAN-009): the Outputs table is filled in; the eleven manual cases pass; 10 of 10 rests on each phone are at most 1 second apart from the app; the daily AWS costs show no new service.

The checklists are `tests/acceptance/src/manual/TST-009-TC-….md`.

## Steps
1. **Builds:** install builds of this Brief's branch that talk to dev on the iPhone and the Samsung.
2. **Ten rests on each phone (TC-2.1.1)**, rest time 1:00: the exercise, the next set and the time are right on the locked phone.
3. **iPhone, the end of a rest with Fiare closed (TC-2.2.2)**, with 1:00 and 3:00: the alert is on time, the card is lime at most 2 minutes later.
4. **iPhone, buttons and Dynamic Island:** TC-3.1.2, TC-3.2.2 and TC-1.5.1. Tap the card outside its buttons: the workout opens. In a simulator with iOS 16: TC-3.3.2.
5. **Going away:** TC-4.1.2 on both phones, ten workouts each. On the iPhone TC-5.2.3 (swiping) and TC-5.1.2 (turned off in Settings; turn it on again).
6. **Left open:** TC-4.3.4 on the Samsung (look after an hour) and TC-4.4.2 on the iPhone (after 65 minutes, and the next morning).
7. **Reading it:** VoiceOver on the iPhone and TalkBack on the Samsung read the exercise, the set, the time left and the names of the buttons. Then the largest text: the set and the time are still there.
8. **Log a real workout** with the phone locked between sets.
9. **AWS costs so far (CP-009/NFR-6):** Cost Explorer, daily costs by service, from two weeks before this Brief's first deployment to dev until yesterday. Expected: no new service and no rise.
10. **Production**, once this Brief is on `main`: `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests.
11. **New test builds** for TestFlight and Play. This is the first build with the second profile: if TestFlight refuses it, tell Claude the message.
12. `sdlc/run --plan PLAN-009 confirm TASK-31`.

## Outputs
| What | Name | Where |
|---|---|---|
| The eleven manual cases | results, iOS, Android and One UI versions, to fill in | tests/acceptance/src/manual/TST-009-TC-….md |
| Real workout | date, findings, to fill in | this table |
| VoiceOver, TalkBack and larger text | date, findings, to fill in | this table |
| AWS costs | daily average before and after, new services, to fill in | this table |
| Production deployment | run and date, to fill in | this table |
| New test builds | version numbers, to fill in | TestFlight, Play testing |
